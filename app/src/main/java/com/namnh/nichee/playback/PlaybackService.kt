package com.namnh.nichee.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.namnh.nichee.app.MainActivity
import com.namnh.nichee.app.NicheeApplication
import com.namnh.nichee.data.library.LastPlaybackSnapshot
import com.namnh.nichee.data.library.ReplayGainMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground media playback service powered by Media3 MediaSessionService.
 * Keeps foreground alive briefly when paused (~10 min per Android 17 guidance),
 * applies ReplayGain via player volume, and tracks actual audio output routing.
 */
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private var player: ExoPlayer? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pauseTimeoutJob: Job? = null

    private lateinit var audioOutputInspector: AudioOutputInspector
    private lateinit var audioManager: AudioManager

    private var currentActualOutput = ActualOutputFormat()
    private var currentReplayGainMode = ReplayGainMode.OFF
    private var currentBitPerfect = false

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            // Never auto-play on plug-in; only refresh output route info.
            refreshAudioOutput()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            refreshAudioOutput()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        audioOutputInspector = AudioOutputInspector(this)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, Handler(Looper.getMainLooper()))

        val exoPlayer = PlayerFactory.create(this) { actualFormat ->
            currentActualOutput = actualFormat
            refreshAudioOutput()
        }
        exoPlayer.addListener(playerListener)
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
            .build()

        val prefs = (application as NicheeApplication).container.libraryPreferences
        serviceScope.launch {
            combine(prefs.replayGainMode, prefs.bitPerfectEnabled) { rgMode, bitPerfect ->
                rgMode to bitPerfect
            }.collect { (rgMode, bitPerfect) ->
                currentReplayGainMode = rgMode
                currentBitPerfect = bitPerfect
                applyCurrentTrackReplayGain()
                refreshAudioOutput()
            }
        }

        refreshAudioOutput()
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
            refreshAudioOutput()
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

    private fun refreshAudioOutput() {
        val extras = player?.currentMediaItem?.mediaMetadata?.extras
        val sampleRate = extras?.getInt(EXTRA_SAMPLE_RATE, 0) ?: 0
        val bitDepth = extras?.getInt(EXTRA_BIT_DEPTH, 0) ?: 0
        val info = audioOutputInspector.inspect(
            actualOutput = currentActualOutput,
            bitPerfectRequested = currentBitPerfect,
            targetSampleRateHz = sampleRate,
            targetBitDepth = bitDepth,
        )
        PlaybackDiagnosticsStore.update(info)
    }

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
        private const val PAUSE_KEEP_ALIVE_MS = 10 * 60 * 1000L

        const val EXTRA_RG_TRACK_GAIN = "rg_track_gain"
        const val EXTRA_RG_ALBUM_GAIN = "rg_album_gain"
        const val EXTRA_RG_TRACK_PEAK = "rg_track_peak"
        const val EXTRA_RG_ALBUM_PEAK = "rg_album_peak"
        const val EXTRA_SAMPLE_RATE = "sample_rate"
        const val EXTRA_BIT_DEPTH = "bit_depth"
    }
}
