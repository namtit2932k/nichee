package com.namnh.nichee.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.namnh.nichee.app.MainActivity
import com.namnh.nichee.app.NicheeApplication
import com.namnh.nichee.data.library.LastPlaybackSnapshot
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.domain.EqualizerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground media playback service powered by Media3 MediaSessionService.
 * Keeps foreground alive briefly when paused (~10 min per Android 17 guidance),
 * applies ReplayGain via player volume, and aligns AudioSink float/integer PCM mode
 * with Android 14+ USB DAC bit-perfect mixer attributes when enabled.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null
    private var activeFloatOutputEnabled = true

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pauseTimeoutJob: Job? = null
    private var btAutoResumeJob: Job? = null

    private lateinit var audioOutputInspector: AudioOutputInspector
    private lateinit var audioManager: AudioManager

    private var currentActualOutput = ActualOutputFormat()
    private var currentReplayGainMode = ReplayGainMode.OFF
    private var currentBitPerfect = false
    private var currentBluetoothAutoResume = false
    private var currentEqualizerConfig = EqualizerConfig()
    private val equalizerSinkController: EqualizerSinkController
        get() = (application as NicheeApplication).container.equalizerSinkController
    private var lastAppliedUsbMixerKey = ""
    private var lastActiveRouteType: AudioRouteType? = null

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            handleAudioRouteChanged()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            handleAudioRouteChanged()
        }
    }

    private val mediaSessionCallback = object : MediaSession.Callback {
        @OptIn(UnstableApi::class)
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = serviceScope.future {
            resolvePlaybackResumptionItems()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        audioOutputInspector = AudioOutputInspector(this)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, Handler(Looper.getMainLooper()))

        val exoPlayer = buildConfiguredPlayer(enableFloatOutput = true)
        player = exoPlayer

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(mediaSessionCallback)
            .build()

        val prefs = (application as NicheeApplication).container.libraryPreferences
        serviceScope.launch {
            combine(
                prefs.replayGainMode,
                prefs.bitPerfectEnabled,
                prefs.bluetoothAutoResumeEnabled,
            ) { rgMode, bitPerfect, btAutoResume ->
                ServiceAudioPrefs(rgMode, bitPerfect, btAutoResume)
            }.collect { (rgMode, bitPerfect, btAutoResume) ->
                val bitPerfectChanged = currentBitPerfect != bitPerfect
                currentReplayGainMode = rgMode
                currentBitPerfect = bitPerfect
                currentBluetoothAutoResume = btAutoResume
                applyCurrentTrackReplayGain()
                val info = refreshAudioOutputAndAlignSink(recreateOnMixerChange = bitPerfectChanged)
                syncEqualizerSinkState(info)
            }
        }
        serviceScope.launch {
            prefs.equalizerConfig.collect { eqConfig ->
                currentEqualizerConfig = eqConfig
                equalizerSinkController.updateConfig(eqConfig)
            }
        }

        lastActiveRouteType = refreshAudioOutputAndAlignSink().routeType
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val activePlayer = player
        if (activePlayer == null || !activePlayer.playWhenReady || activePlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        persistPlaybackSnapshot()
        pauseTimeoutJob?.cancel()
        btAutoResumeJob?.cancel()
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        mediaSession?.run {
            player.removeListener(playerListener)
            player.release()
            release()
        }
        mediaSession = null
        player = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun buildConfiguredPlayer(enableFloatOutput: Boolean): ExoPlayer {
        activeFloatOutputEnabled = enableFloatOutput
        return PlayerFactory.create(
            context = this,
            enableFloatOutput = enableFloatOutput,
            equalizerController = equalizerSinkController,
        ) { actualFormat ->
            currentActualOutput = actualFormat
            val info = audioOutputInspector.inspect(
                actualOutput = currentActualOutput,
                bitPerfectRequested = currentBitPerfect,
                targetSampleRateHz = currentTrackSampleRate(),
                targetBitDepth = currentTrackBitDepth(),
            )
            PlaybackDiagnosticsStore.update(info)
        }.apply {
            addListener(playerListener)
        }
    }

    /**
     * Rebuilds ExoPlayer and swaps it into MediaSession when switching between float PCM
     * and integer PCM for Android 14+ USB DAC bit-perfect playback, preserving queue and position.
     */
    @OptIn(UnstableApi::class)
    private fun recreatePlayerWithFloatMode(
        enableFloatOutput: Boolean,
        forceRecreate: Boolean = false,
    ) {
        val oldPlayer = player ?: return
        val session = mediaSession ?: return
        if (!forceRecreate && activeFloatOutputEnabled == enableFloatOutput) return

        val items = (0 until oldPlayer.mediaItemCount).map { oldPlayer.getMediaItemAt(it) }
        val currentIndex = oldPlayer.currentMediaItemIndex.coerceAtLeast(0)
        val positionMs = oldPlayer.currentPosition.coerceAtLeast(0L)
        val playWhenReady = oldPlayer.playWhenReady
        val shuffleEnabled = oldPlayer.shuffleModeEnabled
        val repeatMode = oldPlayer.repeatMode

        oldPlayer.removeListener(playerListener)
        val newPlayer = buildConfiguredPlayer(enableFloatOutput = enableFloatOutput)
        newPlayer.shuffleModeEnabled = shuffleEnabled
        newPlayer.repeatMode = repeatMode
        if (items.isNotEmpty()) {
            newPlayer.setMediaItems(items, currentIndex.coerceIn(0, items.lastIndex), positionMs)
            newPlayer.prepare()
            newPlayer.playWhenReady = playWhenReady
        }
        player = newPlayer
        session.player = newPlayer
        applyCurrentTrackReplayGain()
        oldPlayer.release()
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                pauseTimeoutJob?.cancel()
                pauseTimeoutJob = null
            } else {
                persistPlaybackSnapshot()
                schedulePauseStop()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            applyCurrentTrackReplayGain()
            refreshAudioOutputAndAlignSink()
            persistPlaybackSnapshot()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            persistPlaybackSnapshot()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            persistPlaybackSnapshot()
        }
    }

    private fun schedulePauseStop() {
        pauseTimeoutJob?.cancel()
        pauseTimeoutJob = serviceScope.launch {
            delay(PAUSE_KEEP_ALIVE_MS)
            val p = player
            if (p != null && !p.isPlaying) {
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }
    }

    private fun applyCurrentTrackReplayGain() {
        val activePlayer = player ?: return
        val extras = activePlayer.currentMediaItem?.mediaMetadata?.extras
        val trackGain = extras?.takeIf { it.containsKey(EXTRA_RG_TRACK_GAIN) }?.getFloat(EXTRA_RG_TRACK_GAIN)
        val albumGain = extras?.takeIf { it.containsKey(EXTRA_RG_ALBUM_GAIN) }?.getFloat(EXTRA_RG_ALBUM_GAIN)
        val trackPeak = extras?.takeIf { it.containsKey(EXTRA_RG_TRACK_PEAK) }?.getFloat(EXTRA_RG_TRACK_PEAK)
        val albumPeak = extras?.takeIf { it.containsKey(EXTRA_RG_ALBUM_PEAK) }?.getFloat(EXTRA_RG_ALBUM_PEAK)

        val volume = ReplayGainCalculator.computeVolume(
            mode = currentReplayGainMode,
            bitPerfectEnabled = currentBitPerfect,
            trackGainDb = trackGain,
            albumGainDb = albumGain,
            trackPeak = trackPeak,
            albumPeak = albumPeak,
        )
        activePlayer.volume = volume
    }

    private fun handleAudioRouteChanged() {
        val previousRoute = lastActiveRouteType
        val info = refreshAudioOutputAndAlignSink()
        val currentRoute = info.routeType
        lastActiveRouteType = currentRoute

        val activePlayer = player ?: return
        if (BluetoothAudioPolicy.shouldPauseOnRouteChange(
                previousRoute = previousRoute,
                currentRoute = currentRoute,
                isPlaying = activePlayer.isPlaying,
            )
        ) {
            btAutoResumeJob?.cancel()
            btAutoResumeJob = null
            activePlayer.pause()
            return
        }

        if (BluetoothAudioPolicy.shouldAutoResumeOnRouteChange(
                previousRoute = previousRoute,
                currentRoute = currentRoute,
                autoResumeEnabled = currentBluetoothAutoResume,
                isPlaying = activePlayer.isPlaying || activePlayer.playWhenReady,
            )
        ) {
            scheduleBluetoothAutoResume()
        } else if (currentRoute != AudioRouteType.BLUETOOTH) {
            btAutoResumeJob?.cancel()
            btAutoResumeJob = null
        }
    }

    private fun scheduleBluetoothAutoResume() {
        btAutoResumeJob?.cancel()
        btAutoResumeJob = serviceScope.launch {
            // Wait briefly for the Bluetooth A2DP/LE Audio patch to stabilize so the first second doesn't clip.
            delay(BT_RESUME_SETTLE_MS)
            val activePlayer = player ?: return@launch
            if (lastActiveRouteType != AudioRouteType.BLUETOOTH || activePlayer.isPlaying) return@launch

            if (activePlayer.mediaItemCount == 0) {
                val restored = loadResumptionState() ?: return@launch
                activePlayer.shuffleModeEnabled = restored.shuffleEnabled
                activePlayer.repeatMode = restored.repeatMode
                activePlayer.setMediaItems(restored.mediaItems, restored.startIndex, restored.startPositionMs)
            }
            if (activePlayer.mediaItemCount > 0) {
                if (activePlayer.playbackState == Player.STATE_IDLE) {
                    activePlayer.prepare()
                }
                activePlayer.play()
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun resolvePlaybackResumptionItems(): MediaSession.MediaItemsWithStartPosition {
        val activePlayer = player
        if (activePlayer != null && activePlayer.mediaItemCount > 0) {
            val items = (0 until activePlayer.mediaItemCount).map { activePlayer.getMediaItemAt(it) }
            val safeIndex = activePlayer.currentMediaItemIndex.coerceIn(0, items.lastIndex)
            return MediaSession.MediaItemsWithStartPosition(
                items,
                safeIndex,
                activePlayer.currentPosition.coerceAtLeast(0L),
            )
        }

        val restored = loadResumptionState()
        if (restored != null) {
            activePlayer?.let { p ->
                p.shuffleModeEnabled = restored.shuffleEnabled
                p.repeatMode = restored.repeatMode
            }
            return MediaSession.MediaItemsWithStartPosition(
                restored.mediaItems,
                restored.startIndex,
                restored.startPositionMs,
            )
        }
        return MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
    }

    private data class RestoredPlaybackState(
        val mediaItems: List<MediaItem>,
        val startIndex: Int,
        val startPositionMs: Long,
        val shuffleEnabled: Boolean,
        val repeatMode: Int,
    )

    private suspend fun loadResumptionState(): RestoredPlaybackState? {
        return try {
            val container = (application as NicheeApplication).container
            withContext(Dispatchers.IO) {
                val snapshot = container.libraryPreferences.lastPlaybackSnapshot.first()
                val allTracks = container.libraryRepository.allTracksFlow.first()
                if (allTracks.isEmpty()) return@withContext null

                val byId = allTracks.associateBy { it.id }
                val resolvedTracks = snapshot.queueTrackIds.mapNotNull { byId[it] }
                val queue = resolvedTracks.ifEmpty { allTracks }
                val startIndex = if (resolvedTracks.isNotEmpty()) {
                    snapshot.currentIndex.coerceIn(0, queue.lastIndex)
                } else {
                    0
                }
                val startPositionMs = if (resolvedTracks.isNotEmpty()) {
                    snapshot.positionMs.coerceAtLeast(0L)
                } else {
                    0L
                }
                RestoredPlaybackState(
                    mediaItems = queue.map(PlaybackMediaItemMapper::toMediaItem),
                    startIndex = startIndex,
                    startPositionMs = startPositionMs,
                    shuffleEnabled = snapshot.shuffleEnabled,
                    repeatMode = snapshot.repeatMode,
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to restore last playback session for resumption", e)
            null
        }
    }

    private fun refreshAudioOutputAndAlignSink(recreateOnMixerChange: Boolean = false): AudioOutputInfo {
        val info = audioOutputInspector.inspect(
            actualOutput = currentActualOutput,
            bitPerfectRequested = currentBitPerfect,
            targetSampleRateHz = currentTrackSampleRate(),
            targetBitDepth = currentTrackBitDepth(),
        )
        PlaybackDiagnosticsStore.update(info)

        val mixerKey = "${info.usbMixerMode}:${info.appliedUsbSampleRateHz}:${info.requiresIntegerPcmForUsb}"
        val mixerChanged = mixerKey != lastAppliedUsbMixerKey
        lastAppliedUsbMixerKey = mixerKey

        val desiredFloatOutput = !info.requiresIntegerPcmForUsb
        val needFloatModeSwitch = desiredFloatOutput != activeFloatOutputEnabled
        val needReopenForMixer = recreateOnMixerChange && mixerChanged && (player?.mediaItemCount ?: 0) > 0
        if (needFloatModeSwitch || needReopenForMixer) {
            recreatePlayerWithFloatMode(
                enableFloatOutput = desiredFloatOutput,
                forceRecreate = needReopenForMixer,
            )
        }
        syncEqualizerSinkState(info)
        return info
    }

    private fun syncEqualizerSinkState(info: AudioOutputInfo) {
        val bypassedByBitPerfect = currentBitPerfect &&
            info.routeType == AudioRouteType.USB_DAC &&
            info.usbMixerMode != UsbMixerMode.SYSTEM_DEFAULT
        equalizerSinkController.updateBitPerfectBypass(bypassedByBitPerfect)
    }

    private data class ServiceAudioPrefs(
        val replayGainMode: ReplayGainMode,
        val bitPerfect: Boolean,
        val bluetoothAutoResume: Boolean,
    )

    private fun currentTrackSampleRate(): Int =
        player?.currentMediaItem?.mediaMetadata?.extras?.getInt(EXTRA_SAMPLE_RATE, 0) ?: 0

    private fun currentTrackBitDepth(): Int =
        player?.currentMediaItem?.mediaMetadata?.extras?.getInt(EXTRA_BIT_DEPTH, 0) ?: 0

    private fun persistPlaybackSnapshot() {
        val p = player ?: return
        if (p.mediaItemCount == 0) return
        val ids = (0 until p.mediaItemCount).mapNotNull { i ->
            p.getMediaItemAt(i).mediaId.toLongOrNull()
        }
        val snapshot = LastPlaybackSnapshot(
            queueTrackIds = ids,
            currentIndex = p.currentMediaItemIndex.coerceAtLeast(0),
            positionMs = p.currentPosition.coerceAtLeast(0L),
            shuffleEnabled = p.shuffleModeEnabled,
            repeatMode = p.repeatMode,
        )
        val prefs = (application as NicheeApplication).container.libraryPreferences
        serviceScope.launch {
            prefs.savePlaybackSnapshot(snapshot)
        }
    }

    companion object {
        private const val TAG = "PlaybackService"
        private const val PAUSE_KEEP_ALIVE_MS = 10 * 60 * 1000L
        private const val BT_RESUME_SETTLE_MS = 800L

        const val EXTRA_RG_TRACK_GAIN = "rg_track_gain"
        const val EXTRA_RG_ALBUM_GAIN = "rg_album_gain"
        const val EXTRA_RG_TRACK_PEAK = "rg_track_peak"
        const val EXTRA_RG_ALBUM_PEAK = "rg_album_peak"
        const val EXTRA_SAMPLE_RATE = "sample_rate"
        const val EXTRA_BIT_DEPTH = "bit_depth"
    }
}
