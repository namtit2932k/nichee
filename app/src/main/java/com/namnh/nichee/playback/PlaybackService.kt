package com.namnh.nichee.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.namnh.nichee.R
import com.namnh.nichee.app.MainActivity
import com.namnh.nichee.app.NicheeApplication
import com.namnh.nichee.data.library.LastPlaybackSnapshot
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.domain.AutoLibrarySnapshot
import com.namnh.nichee.domain.AutoTreeLabels
import com.namnh.nichee.domain.DiagnosticsLogBuffer
import com.namnh.nichee.domain.SleepTimerEngine
import com.namnh.nichee.domain.SleepTimerMode
import com.namnh.nichee.widget.NicheeMusicWidgetProvider
import com.namnh.nichee.widget.WidgetStateStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground media playback & browse service powered by Media3 [MediaLibraryService].
 * Delegates external browsing/access gating to [PlaybackLibraryCallback], sleep timer countdown &
 * fade-out to [PlaybackSleepTimerBridge], and listening history tracking to [PlaybackHistoryBridge].
 */
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private var player: ExoPlayer? = null
    private var activeCrossfadeRamp: CrossfadeRampController = CrossfadeRampController()
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var recreateCoordinator: PlayerRecreateCoordinator<ExoPlayer, MediaItem>
    private lateinit var sleepTimerBridge: PlaybackSleepTimerBridge
    private lateinit var historyBridge: PlaybackHistoryBridge
    private lateinit var crossfadeBridge: PlaybackCrossfadeBridge

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pauseTimeoutJob: Job? = null
    private var btAutoResumeJob: Job? = null
    private var snapshotPersistJob: Job? = null
    private var outputRefreshJob: Job? = null
    private var isServiceDestroyed: Boolean = false
    private var cachedSnapshotQueueIds: List<Long> = emptyList()
    private var cachedSnapshotFirstId: Long = -1L
    private var cachedSnapshotLastId: Long = -1L

    private lateinit var audioOutputInspector: AudioOutputInspector
    private lateinit var audioManager: AudioManager

    private var currentActualOutput = ActualOutputFormat()
    private var currentReplayGainMode = ReplayGainMode.OFF
    private var currentCrossfadeSeconds = 0
    private var currentBitPerfect = false
    private var currentBluetoothAutoResume = false
    private val equalizerSinkController: EqualizerSinkController
        get() = (application as NicheeApplication).container.equalizerSinkController
    private val sleepTimerController: SleepTimerController
        get() = (application as NicheeApplication).container.sleepTimerController
    private var lastAppliedUsbMixerKey = ""
    private var lastActiveRouteType: AudioRouteType? = null
    private var lastAudioOutputInfo: AudioOutputInfo? = null

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            handleAudioRouteChanged()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            handleAudioRouteChanged()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        audioOutputInspector = AudioOutputInspector(this)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)

        val container = (application as NicheeApplication).container
        sleepTimerBridge = PlaybackSleepTimerBridge(
            sleepTimerController = sleepTimerController,
            scope = serviceScope,
            isOriginalQualityBypassActive = {
                lastAudioOutputInfo?.isOriginalQualityBypassActive(currentBitPerfect) == true
            },
            onFadeMultiplierChanged = { applyCurrentTrackReplayGain() },
            onPausePlayback = { player?.pause() },
        )
        historyBridge = PlaybackHistoryBridge(
            scope = serviceScope,
            nowElapsedMs = { SystemClock.elapsedRealtime() },
            nowWallMs = { System.currentTimeMillis() },
            onCommitEvent = { event ->
                container.playHistoryRepository.commitEventAsync(container.appScope, event)
            },
            onLiveSessionChanged = { liveSession ->
                container.playHistoryRepository.updateLiveSession(liveSession)
            },
        )
        crossfadeBridge = PlaybackCrossfadeBridge(
            scope = serviceScope,
            nowElapsedMs = { SystemClock.elapsedRealtime() },
            isOriginalQualityBypassActive = {
                lastAudioOutputInfo?.isOriginalQualityBypassActive(currentBitPerfect) == true
            },
            isEndOfTrackSleepTimerActive = {
                sleepTimerController.state.value.mode == SleepTimerMode.END_OF_TRACK
            },
            isPlaying = { player?.isPlaying == true },
            isPlayWhenReady = { player?.playWhenReady == true },
            hasNextTrack = { player?.hasNextMediaItem() == true },
            isRepeatOne = { player?.repeatMode == Player.REPEAT_MODE_ONE },
            currentPositionMs = { player?.currentPosition?.coerceAtLeast(0L) ?: 0L },
            currentDurationMs = {
                player?.let { active -> extractTrackHistoryInfo(active.currentMediaItem, active).second } ?: 0L
            },
            nextDurationMs = {
                player?.let { active ->
                    val nextIdx = active.nextMediaItemIndex
                    if (nextIdx != C.INDEX_UNSET && nextIdx in 0 until active.mediaItemCount) {
                        active.getMediaItemAt(nextIdx).mediaMetadata.extras?.getLong(EXTRA_DURATION_MS, 0L) ?: 0L
                    } else {
                        0L
                    }
                } ?: 0L
            },
            isUserScrubbing = { container.userScrubbingFlow.value },
            prepareIncomingDeck = ::prepareIncomingCrossfadeDeck,
            promoteIncomingDeck = ::promoteIncomingCrossfadeDeck,
            onResetIncomingRamp = { activeCrossfadeRamp.reset() },
        )

        recreateCoordinator = PlayerRecreateCoordinator(
            adapter = createRecreateAdapter(),
            postToMain = { runnable -> mainHandler.post(runnable) },
            initialFloatOutputEnabled = true,
        )

        val initialRamp = CrossfadeRampController()
        activeCrossfadeRamp = initialRamp
        val exoPlayer = buildConfiguredPlayer(
            enableFloatOutput = true,
            crossfadeRampController = initialRamp,
        )
        player = exoPlayer
        recreateCoordinator.activePlayer = exoPlayer

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val libraryCallback = PlaybackLibraryCallback(
            scope = serviceScope,
            labelsProvider = ::autoTreeLabels,
            loadAutoLibrarySnapshot = ::loadAutoLibrarySnapshot,
            onWidgetResumeLast = ::resumeLastSessionIfEmpty,
            onPlaybackResumptionRequest = ::resolvePlaybackResumptionItems,
        )
        mediaSession = MediaLibrarySession.Builder(this, exoPlayer, libraryCallback)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        val prefs = container.libraryPreferences
        serviceScope.launch {
            combine(
                prefs.replayGainMode,
                prefs.crossfadeSeconds,
                prefs.bitPerfectEnabled,
                prefs.bluetoothAutoResumeEnabled,
            ) { rgMode, crossfadeSec, bitPerfect, btAutoResume ->
                ServiceAudioPrefs(rgMode, crossfadeSec, bitPerfect, btAutoResume)
            }.collect { (rgMode, crossfadeSec, bitPerfect, btAutoResume) ->
                val bitPerfectChanged = currentBitPerfect != bitPerfect
                if (!bitPerfect) {
                    recreateCoordinator.resetIntegerOutputFallback()
                }
                currentReplayGainMode = rgMode
                currentCrossfadeSeconds = crossfadeSec
                currentBitPerfect = bitPerfect
                currentBluetoothAutoResume = btAutoResume
                crossfadeBridge.updateConfiguredSeconds(crossfadeSec)
                refreshAudioOutputAndAlignSink(recreateOnMixerChange = bitPerfectChanged)
            }
        }
        // Load persisted EQ once at service startup if UI hasn't already pushed a live config;
        // live EQ changes are driven directly via the shared AppContainer.equalizerSinkController.
        serviceScope.launch {
            val persistedEq = prefs.equalizerConfig.first()
            equalizerSinkController.updateConfigIfUninitialized(persistedEq)
        }

        // Observe sleep timer inside the service so countdown + fade-out keep running when UI is closed.
        sleepTimerBridge.startObserving()
        serviceScope.launch {
            sleepTimerController.state
                .map { it.mode == SleepTimerMode.END_OF_TRACK }
                .distinctUntilChanged()
                .collect { endOfTrackActive ->
                    crossfadeBridge.onEndOfTrackSleepTimerChanged(endOfTrackActive)
                }
        }
        serviceScope.launch {
            container.userScrubbingFlow.collect { scrubbing ->
                crossfadeBridge.onUserScrubbingChanged(scrubbing)
            }
        }

        lastActiveRouteType = refreshAudioOutputAndAlignSink().routeType
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val activePlayer = player
        if (activePlayer == null || !activePlayer.playWhenReady || activePlayer.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        isServiceDestroyed = true
        recreateCoordinator.cancel()
        snapshotPersistJob?.cancel()
        outputRefreshJob?.cancel()
        persistPlaybackSnapshot(immediate = true)
        syncWidget(isPlayingOverride = false)
        pauseTimeoutJob?.cancel()
        btAutoResumeJob?.cancel()
        crossfadeBridge.release()
        sleepTimerBridge.stop()
        historyBridge.cancel()
        historyBridge.onPlaybackPaused()
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        val activePlayer = player
        player = null
        recreateCoordinator.activePlayer = null
        activePlayer?.removeListener(playerListener)
        activePlayer?.release()
        mediaSession?.release()
        mediaSession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun autoTreeLabels(): AutoTreeLabels = AutoTreeLabels(
        rootTitle = getString(R.string.app_name),
        recent = getString(R.string.auto_tab_recent),
        favorites = getString(R.string.browse_mode_favorites),
        folders = getString(R.string.browse_mode_folders),
        albums = getString(R.string.browse_mode_albums),
        playlists = getString(R.string.browse_mode_playlists),
        looseTracks = getString(R.string.loose_tracks_label),
        unknownArtist = getString(R.string.unknown_artist),
    )

    private suspend fun loadAutoLibrarySnapshot(): AutoLibrarySnapshot {
        val container = (application as NicheeApplication).container
        return withContext(Dispatchers.IO) {
            val tracks = container.libraryRepository.libraryTracksFlow.first()
            val rootFolder = container.libraryRepository.rootFolderFlow.first()
            val aliases = container.libraryRepository.folderAliasesFlow.first()
            val overriddenIds = container.libraryRepository.overriddenTrackIdsFlow.first()
            val playlists = container.playlistRepository.playlistsFlow.first()
            val history = container.playHistoryRepository.entriesFlow.first()
            val favorites = container.favoritesRepository.entriesFlow.first()
            AutoLibrarySnapshot(
                tracks = tracks,
                rootFolder = rootFolder,
                folderAliases = aliases,
                overriddenTrackIds = overriddenIds,
                playlists = playlists,
                playHistory = history,
                favorites = favorites,
            )
        }
    }

    private fun buildConfiguredPlayer(
        enableFloatOutput: Boolean,
        crossfadeRampController: CrossfadeRampController,
        handleAudioFocus: Boolean = true,
        handleAudioBecomingNoisy: Boolean = true,
        attachListener: Boolean = true,
    ): ExoPlayer = PlayerFactory.create(
        context = this,
        enableFloatOutput = enableFloatOutput,
        equalizerController = equalizerSinkController,
        crossfadeRampController = crossfadeRampController,
        handleAudioFocus = handleAudioFocus,
        handleAudioBecomingNoisy = handleAudioBecomingNoisy,
    ) { actualFormat ->
        currentActualOutput = actualFormat
        val existing = lastAudioOutputInfo
        val info = if (existing != null) {
            existing.copy(actualOutput = actualFormat)
        } else {
            audioOutputInspector.inspect(
                actualOutput = currentActualOutput,
                bitPerfectRequested = currentBitPerfect,
                targetSampleRateHz = currentTrackSampleRate(),
                targetBitDepth = currentTrackBitDepth(),
                allowBitPerfect = !recreateCoordinator.integerOutputDisabledAfterFailure,
            )
        }
        lastAudioOutputInfo = info
        PlaybackDiagnosticsStore.update(info)
    }.apply {
        if (attachListener) {
            addListener(playerListener)
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun prepareIncomingCrossfadeDeck(): IncomingCrossfadeDeckHandle? {
        val activePlayer = player ?: return null
        val itemCount = activePlayer.mediaItemCount
        if (itemCount <= 0) return null
        val expectedCurrentMediaId = activePlayer.currentMediaItem?.mediaId ?: return null
        val nextIndex = activePlayer.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET || nextIndex !in 0 until itemCount) return null

        val nextItem = activePlayer.getMediaItemAt(nextIndex)
        val expectedNextMediaId = nextItem.mediaId
        val itemsBefore = (0 until nextIndex).map { activePlayer.getMediaItemAt(it) }
        val itemsAfter = ((nextIndex + 1) until itemCount).map { activePlayer.getMediaItemAt(it) }
        val repeatMode = activePlayer.repeatMode
        val shuffleEnabled = activePlayer.shuffleModeEnabled
        val shuffleIndices = if (shuffleEnabled) captureShuffleOrder(activePlayer.currentTimeline) else null

        val incomingRamp = CrossfadeRampController().apply { holdSilence() }
        val incomingPlayer = buildConfiguredPlayer(
            enableFloatOutput = recreateCoordinator.activeFloatOutputEnabled,
            crossfadeRampController = incomingRamp,
            handleAudioFocus = false,
            handleAudioBecomingNoisy = false,
            attachListener = false,
        )
        try {
            // Prepare ONLY the single incoming track first (< 2 ms on Main thread) so decoding begins
            // immediately with zero stutter on the active 120fps waveform!
            incomingPlayer.volume = computeBaseVolumeForItem(nextItem)
            incomingPlayer.repeatMode = repeatMode
            incomingPlayer.shuffleModeEnabled = shuffleEnabled
            incomingPlayer.setMediaItem(nextItem, 0L)
            incomingPlayer.prepare()

            // Construct surrounding MediaSources off the Main thread so large libraries (3,500-20,000 tracks)
            // never block Main Looper running DefaultMediaSourceFactory.createMediaSource() thousands of times.
            val (sourcesBefore, sourcesAfter) = if (itemsBefore.isNotEmpty() || itemsAfter.isNotEmpty()) {
                withContext(Dispatchers.Default) {
                    val factory = DefaultMediaSourceFactory(applicationContext)
                    val before = itemsBefore.map { factory.createMediaSource(it) }
                    val after = itemsAfter.map { factory.createMediaSource(it) }
                    before to after
                }
            } else {
                emptyList<androidx.media3.exoplayer.source.MediaSource>() to
                    emptyList<androidx.media3.exoplayer.source.MediaSource>()
            }

            // Abort cleanly if the active track or next item changed while building sources off-Main.
            val liveAfterBuild = player
            val liveNextIdx = liveAfterBuild?.nextMediaItemIndex ?: C.INDEX_UNSET
            val stillValid = liveAfterBuild === activePlayer &&
                liveAfterBuild.currentMediaItem?.mediaId == expectedCurrentMediaId &&
                liveNextIdx != C.INDEX_UNSET &&
                liveNextIdx in 0 until liveAfterBuild.mediaItemCount &&
                liveAfterBuild.getMediaItemAt(liveNextIdx).mediaId == expectedNextMediaId
            if (!stillValid) {
                incomingPlayer.pause()
                incomingPlayer.release()
                return null
            }

            if (sourcesBefore.isNotEmpty()) {
                delay(16L)
                incomingPlayer.addMediaSources(0, sourcesBefore)
            }
            if (sourcesAfter.isNotEmpty()) {
                delay(16L)
                incomingPlayer.addMediaSources(sourcesAfter)
            }
            if (shuffleIndices != null && shuffleIndices.size == itemCount) {
                delay(16L)
                incomingPlayer.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(shuffleIndices, System.nanoTime()))
            }
            return ExoIncomingCrossfadeDeckHandle(
                deckPlayer = incomingPlayer,
                rampController = incomingRamp,
                expectedCurrentMediaId = expectedCurrentMediaId,
                expectedNextMediaId = expectedNextMediaId,
            )
        } catch (e: CancellationException) {
            incomingPlayer.pause()
            incomingPlayer.release()
            throw e
        } catch (e: Exception) {
            incomingPlayer.pause()
            incomingPlayer.release()
            throw e
        }
    }

    @OptIn(UnstableApi::class)
    private fun promoteIncomingCrossfadeDeck(
        handle: IncomingCrossfadeDeckHandle,
        fadeDurationMs: Long,
    ): OutgoingCrossfadeDeckHandle? {
        val incomingHandle = handle as? ExoIncomingCrossfadeDeckHandle ?: return null
        val outgoingPlayer = player ?: return null
        val liveNextIdx = outgoingPlayer.nextMediaItemIndex
        val matchesExpected = outgoingPlayer.currentMediaItem?.mediaId == incomingHandle.expectedCurrentMediaId &&
            liveNextIdx != C.INDEX_UNSET &&
            liveNextIdx in 0 until outgoingPlayer.mediaItemCount &&
            outgoingPlayer.getMediaItemAt(liveNextIdx).mediaId == incomingHandle.expectedNextMediaId
        if (!matchesExpected) {
            return null
        }
        val outgoingRamp = activeCrossfadeRamp
        val incomingPlayer = incomingHandle.deckPlayer
        val incomingRamp = incomingHandle.rampController

        // 1. Detach main listener from outgoingPlayer and arm O(1) pauseAtEndOfMediaItems so it
        //    NEVER advances into or double-plays any next track (even with Shuffle or Repeat All)
        //    and incurs zero Main-thread timeline mutation cost at transition start.
        outgoingPlayer.removeListener(playerListener)
        outgoingPlayer.pauseAtEndOfMediaItems = true
        outgoingPlayer.repeatMode = Player.REPEAT_MODE_OFF

        // 2. Keep audio focus untouched on outgoingPlayer during the blend (zero Android AudioPolicy
        //    focus dip at crossfade start!), while watching ONLY for genuine OS focus loss or
        //    headphone unplug — NEVER pause Track B when outgoingPlayer hits END_OF_MEDIA_ITEM!
        val focusLossWatcher = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (shouldForwardOutgoingPauseToActivePlayer(playWhenReady, reason)) {
                    player?.pause()
                }
            }
        }
        outgoingPlayer.addListener(focusLossWatcher)

        // 3. Arm sample-accurate 64-bit audio-thread ramps on BOTH EqualizerAudioSinks simultaneously.
        outgoingRamp.startFadeOut(fadeDurationMs)
        incomingRamp.startFadeIn(fadeDurationMs)
        incomingPlayer.play()

        // 4. Promote incomingPlayer to live MediaSession ownership immediately.
        incomingPlayer.addListener(playerListener)
        player = incomingPlayer
        activeCrossfadeRamp = incomingRamp
        recreateCoordinator.activePlayer = incomingPlayer
        mediaSession?.player = incomingPlayer
        applyCurrentTrackReplayGain()

        val nextMediaItem = incomingPlayer.currentMediaItem
        val (stableKey, durationMs) = extractTrackHistoryInfo(nextMediaItem, incomingPlayer)
        historyBridge.onTrackTransition(
            stableKey = stableKey,
            durationMs = durationMs,
            isCurrentlyPlaying = true,
            forceReset = false,
        )
        sleepTimerBridge.onTrackTransition(isAutoTransition = true)
        syncWidget(isPlayingOverride = true)
        if (lastActiveRouteType == AudioRouteType.USB_DAC) {
            outputRefreshJob?.cancel()
            outputRefreshJob = serviceScope.launch {
                delay(650L)
                refreshAudioOutputAndAlignSink()
            }
        }
        persistPlaybackSnapshot(immediate = false)
        return ExoOutgoingCrossfadeDeckHandle(
            deckPlayer = outgoingPlayer,
            focusLossWatcher = focusLossWatcher,
            releaseScope = serviceScope,
            isServiceDestroyed = { isServiceDestroyed },
            onTransferAudioFocusToActive = {
                val live = player
                if (!isServiceDestroyed && live != null && live !== outgoingPlayer) {
                    live.setAudioAttributes(PlayerFactory.MEDIA_AUDIO_ATTRIBUTES, true)
                    live.setHandleAudioBecomingNoisy(true)
                }
            },
        )
    }

    private fun captureShuffleOrder(timeline: Timeline): IntArray? {
        val count = timeline.windowCount
        if (count <= 0) return null
        val order = IntArray(count)
        var idx = timeline.getFirstWindowIndex(true)
        var written = 0
        while (idx != C.INDEX_UNSET && written < count) {
            order[written++] = idx
            idx = timeline.getNextWindowIndex(idx, Player.REPEAT_MODE_OFF, true)
        }
        return if (written == count) order else null
    }

    /**
     * Schedules ExoPlayer recreation off active Player.Listener callbacks (posted onto MainLooper
     * and coalesced) when switching between float PCM and integer PCM for Android 14+ USB DAC playback.
     */
    private fun recreatePlayerWithFloatMode(enableFloatOutput: Boolean, forceRecreate: Boolean = false) {
        if (mediaSession == null) return
        recreateCoordinator.scheduleRecreate(
            enableFloatOutput = enableFloatOutput,
            forceRecreate = forceRecreate,
        )
    }

    @OptIn(UnstableApi::class)
    private fun createRecreateAdapter(): RecreatablePlayerAdapter<ExoPlayer, MediaItem> =
        object : RecreatablePlayerAdapter<ExoPlayer, MediaItem> {
            override fun captureSnapshot(player: ExoPlayer): RecreatePlayerSnapshot<MediaItem> = RecreatePlayerSnapshot(
                items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) },
                currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
                positionMs = player.currentPosition.coerceAtLeast(0L),
                playWhenReady = player.playWhenReady,
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode,
                shuffleOrderIndices = if (player.shuffleModeEnabled) {
                    captureShuffleOrder(player.currentTimeline)
                } else {
                    null
                },
            )

            override fun detachAndRelease(player: ExoPlayer) {
                crossfadeBridge.cancelActiveCrossfade()
                player.removeListener(playerListener)
                player.pause()
                player.release()
            }

            override fun createPlayer(enableFloatOutput: Boolean): ExoPlayer {
                val ramp = CrossfadeRampController()
                activeCrossfadeRamp = ramp
                return buildConfiguredPlayer(
                    enableFloatOutput = enableFloatOutput,
                    crossfadeRampController = ramp,
                )
            }

            override fun restoreSnapshot(player: ExoPlayer, snapshot: RecreatePlayerSnapshot<MediaItem>) {
                // Expose the new player before setMediaItems() so synchronous Player.Listener
                // callbacks (e.g. onMediaItemTransition -> USB DAC mixer alignment) see the live
                // player and its restored track metadata instead of null / 0 Hz.
                this@PlaybackService.player = player
                player.shuffleModeEnabled = snapshot.shuffleEnabled
                player.repeatMode = snapshot.repeatMode
                if (snapshot.items.isNotEmpty()) {
                    player.setMediaItems(
                        snapshot.items,
                        snapshot.currentIndex.coerceIn(0, snapshot.items.lastIndex),
                        snapshot.positionMs,
                    )
                    val shuffleOrder = snapshot.shuffleOrderIndices
                    if (snapshot.shuffleEnabled && shuffleOrder != null && shuffleOrder.size == snapshot.items.size) {
                        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(shuffleOrder, System.nanoTime()))
                    }
                    player.prepare()
                    player.playWhenReady = snapshot.playWhenReady
                }
            }

            override fun attachToSession(player: ExoPlayer) {
                this@PlaybackService.player = player
                mediaSession?.player = player
                applyCurrentTrackReplayGain()
            }

            override fun onPlayerCleared() {
                this@PlaybackService.player = null
            }

            override fun onRecreateFailed(error: Throwable) {
                Log.e(TAG, "Failed to recreate ExoPlayer (including float fallback); stopping service", error)
                this@PlaybackService.player = null
                stopSelf()
            }

            override fun onIntegerModeFallbackToFloat(primaryError: Throwable) {
                Log.w(
                    TAG,
                    "Integer PCM ExoPlayer creation failed; keeping float output and downgrading USB mixer",
                    primaryError,
                )
                DiagnosticsLogBuffer.record("PLAYER_INTEGER_FALLBACK", "err=${primaryError.javaClass.simpleName}")
                refreshAudioOutputAndAlignSink()
            }
        }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                pauseTimeoutJob?.cancel()
                pauseTimeoutJob = null
                val activePlayer = player
                if (activePlayer != null) {
                    val (stableKey, durationMs) = extractTrackHistoryInfo(activePlayer.currentMediaItem, activePlayer)
                    historyBridge.onPlaybackResumed(stableKey, durationMs)
                }
                crossfadeBridge.onPlaybackResumed()
            } else {
                historyBridge.onPlaybackPaused()
                crossfadeBridge.onPlaybackPaused()
                persistPlaybackSnapshot(immediate = true)
                schedulePauseStop()
            }
            syncWidget(isPlayingOverride = isPlaying)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val isAutoTransition = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            val activePlayer = player
            val (stableKey, durationMs) = extractTrackHistoryInfo(mediaItem, activePlayer)
            historyBridge.onTrackTransition(
                stableKey = stableKey,
                durationMs = durationMs,
                isCurrentlyPlaying = activePlayer?.isPlaying == true,
                forceReset = reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
            )
            sleepTimerBridge.onTrackTransition(isAutoTransition)
            crossfadeBridge.onTrackTransition()
            applyCurrentTrackReplayGain()
            syncWidget()
            // Align USB DAC mixer immediately only when bit-perfect USB DAC is active;
            // otherwise defer AudioManager Binder IPC past the 120fps cover glide so Next/Prev never hitches.
            if (currentBitPerfect && lastActiveRouteType == AudioRouteType.USB_DAC) {
                outputRefreshJob?.cancel()
                refreshAudioOutputAndAlignSink(
                    recreateOnMixerChange = true,
                    mediaItemOverride = mediaItem,
                )
            } else {
                outputRefreshJob?.cancel()
                outputRefreshJob = serviceScope.launch {
                    delay(650L)
                    refreshAudioOutputAndAlignSink()
                }
            }
            persistPlaybackSnapshot(immediate = false)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT
            ) {
                crossfadeBridge.onManualSeek()
            }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            cachedSnapshotQueueIds = emptyList()
            crossfadeBridge.rescheduleIfEligible()
            persistPlaybackSnapshot(immediate = false)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            crossfadeBridge.rescheduleIfEligible()
            persistPlaybackSnapshot(immediate = false)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            crossfadeBridge.rescheduleIfEligible()
            persistPlaybackSnapshot(immediate = false)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            when (playbackState) {
                Player.STATE_READY -> crossfadeBridge.rescheduleIfEligible()
                Player.STATE_ENDED -> {
                    crossfadeBridge.cancelActiveCrossfade()
                    historyBridge.onPlaybackPaused()
                    sleepTimerBridge.onPlaybackEnded()
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            DiagnosticsLogBuffer.record("PLAYBACK_ERROR", "code=${error.errorCodeName}")
            crossfadeBridge.cancelActiveCrossfade()
        }
    }

    private fun extractTrackHistoryInfo(mediaItem: MediaItem?, activePlayer: ExoPlayer?): Pair<String?, Long> {
        val extras = mediaItem?.mediaMetadata?.extras
        val stableKey = extras?.getString(EXTRA_STABLE_KEY)
        val durationMs = extras?.getLong(EXTRA_DURATION_MS, 0L)?.takeIf { it > 0L }
            ?: activePlayer?.duration?.takeIf { it > 0L }
            ?: 0L
        return stableKey to durationMs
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

    private fun computeBaseVolumeForItem(mediaItem: MediaItem?): Float {
        val extras = mediaItem?.mediaMetadata?.extras
        val trackGain = extras?.takeIf { it.containsKey(EXTRA_RG_TRACK_GAIN) }?.getFloat(EXTRA_RG_TRACK_GAIN)
        val albumGain = extras?.takeIf { it.containsKey(EXTRA_RG_ALBUM_GAIN) }?.getFloat(EXTRA_RG_ALBUM_GAIN)
        val trackPeak = extras?.takeIf { it.containsKey(EXTRA_RG_TRACK_PEAK) }?.getFloat(EXTRA_RG_TRACK_PEAK)
        val albumPeak = extras?.takeIf { it.containsKey(EXTRA_RG_ALBUM_PEAK) }?.getFloat(EXTRA_RG_ALBUM_PEAK)

        return ReplayGainCalculator.computeVolumeForOutput(
            mode = currentReplayGainMode,
            originalQualitySettingEnabled = currentBitPerfect,
            outputInfo = lastAudioOutputInfo,
            trackGainDb = trackGain,
            albumGainDb = albumGain,
            trackPeak = trackPeak,
            albumPeak = albumPeak,
        )
    }

    private fun applyCurrentTrackReplayGain() {
        val activePlayer = player ?: return
        val baseVolume = computeBaseVolumeForItem(activePlayer.currentMediaItem)
        activePlayer.volume = SleepTimerEngine.effectiveVolume(baseVolume, sleepTimerBridge.currentFadeMultiplier)
    }

    private fun handleAudioRouteChanged() {
        val previousRoute = lastActiveRouteType
        val info = refreshAudioOutputAndAlignSink(recreateOnMixerChange = currentBitPerfect)
        val currentRoute = info.routeType
        if (currentRoute != AudioRouteType.USB_DAC && recreateCoordinator.integerOutputDisabledAfterFailure) {
            recreateCoordinator.resetIntegerOutputFallback()
        }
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
                val currentPlayer = player ?: return@launch
                if (lastActiveRouteType != AudioRouteType.BLUETOOTH ||
                    currentPlayer.mediaItemCount > 0 ||
                    currentPlayer.isPlaying
                ) {
                    return@launch
                }
                currentPlayer.shuffleModeEnabled = restored.shuffleEnabled
                currentPlayer.repeatMode = restored.repeatMode
                currentPlayer.setMediaItems(restored.mediaItems, restored.startIndex, restored.startPositionMs)
                if (currentPlayer.playbackState == Player.STATE_IDLE) {
                    currentPlayer.prepare()
                }
                currentPlayer.play()
                return@launch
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
                val libraryTracks = container.libraryRepository.libraryTracksFlow.first()
                if (libraryTracks.isEmpty()) return@withContext null

                val byId = libraryTracks.associateBy { it.id }
                val resolvedTracks = snapshot.queueTrackIds.mapNotNull { byId[it] }
                val queue = resolvedTracks.ifEmpty { libraryTracks }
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to restore last playback session for resumption", e)
            null
        }
    }

    private fun refreshAudioOutputAndAlignSink(
        recreateOnMixerChange: Boolean = false,
        mediaItemOverride: MediaItem? = null,
    ): AudioOutputInfo {
        val activeItem = mediaItemOverride ?: player?.currentMediaItem
        val info = audioOutputInspector.inspect(
            actualOutput = currentActualOutput,
            bitPerfectRequested = currentBitPerfect,
            targetSampleRateHz = trackSampleRate(activeItem),
            targetBitDepth = trackBitDepth(activeItem),
            allowBitPerfect = !recreateCoordinator.integerOutputDisabledAfterFailure,
        )
        lastAudioOutputInfo = info
        PlaybackDiagnosticsStore.update(info)

        val mixerKey = "${info.usbMixerMode}:${info.appliedUsbSampleRateHz}:${info.requiresIntegerPcmForUsb}"
        val mixerChanged = mixerKey != lastAppliedUsbMixerKey
        lastAppliedUsbMixerKey = mixerKey

        val desiredFloatOutput = !info.requiresIntegerPcmForUsb
        val needFloatModeSwitch = desiredFloatOutput != recreateCoordinator.activeFloatOutputEnabled
        val needReopenForMixer = recreateOnMixerChange && mixerChanged && (player?.mediaItemCount ?: 0) > 0
        if (needFloatModeSwitch || needReopenForMixer) {
            recreatePlayerWithFloatMode(
                enableFloatOutput = desiredFloatOutput,
                forceRecreate = needReopenForMixer,
            )
        }
        syncEqualizerSinkState(info)
        applyCurrentTrackReplayGain()
        return info
    }

    private fun syncEqualizerSinkState(info: AudioOutputInfo) {
        val bypassedByOriginalQuality = info.isOriginalQualityBypassActive(currentBitPerfect)
        equalizerSinkController.updateOriginalQualityBypass(bypassedByOriginalQuality)
        crossfadeBridge.onOriginalQualityBypassChanged(bypassedByOriginalQuality)
    }

    private data class ServiceAudioPrefs(
        val replayGainMode: ReplayGainMode,
        val crossfadeSeconds: Int,
        val bitPerfect: Boolean,
        val bluetoothAutoResume: Boolean,
    )

    private class ExoIncomingCrossfadeDeckHandle(
        val deckPlayer: ExoPlayer,
        val rampController: CrossfadeRampController,
        val expectedCurrentMediaId: String,
        val expectedNextMediaId: String,
    ) : IncomingCrossfadeDeckHandle {
        override fun isReady(): Boolean = deckPlayer.playbackState == Player.STATE_READY

        override fun hasFailed(): Boolean = deckPlayer.playerError != null

        override fun release() {
            deckPlayer.pause()
            deckPlayer.release()
        }
    }

    private class ExoOutgoingCrossfadeDeckHandle(
        private val deckPlayer: ExoPlayer,
        private val focusLossWatcher: Player.Listener,
        private val releaseScope: CoroutineScope,
        private val isServiceDestroyed: () -> Boolean,
        private val onTransferAudioFocusToActive: () -> Unit,
    ) : OutgoingCrossfadeDeckHandle {
        private var released = false

        override fun release(abortedEarly: Boolean) {
            if (released) return
            released = true
            deckPlayer.removeListener(focusLossWatcher)
            deckPlayer.setAudioAttributes(PlayerFactory.MEDIA_AUDIO_ATTRIBUTES, false)
            deckPlayer.setHandleAudioBecomingNoisy(false)
            // Non-blocking stop lets ExoPlayer's playback thread close codec + AudioTrack off the
            // UI Main thread before release() joins it, eliminating the 40-250 ms waveform stutter.
            deckPlayer.stop()
            onTransferAudioFocusToActive()
            if (isServiceDestroyed()) {
                deckPlayer.release()
            } else {
                releaseScope.launch {
                    delay(ASYNC_DECK_RELEASE_DELAY_MS)
                    deckPlayer.release()
                }
            }
        }
    }

    private fun currentTrackSampleRate(): Int = trackSampleRate(player?.currentMediaItem)

    private fun currentTrackBitDepth(): Int = trackBitDepth(player?.currentMediaItem)

    private fun trackSampleRate(mediaItem: MediaItem?): Int =
        mediaItem?.mediaMetadata?.extras?.getInt(EXTRA_SAMPLE_RATE, 0) ?: 0

    private fun trackBitDepth(mediaItem: MediaItem?): Int =
        mediaItem?.mediaMetadata?.extras?.getInt(EXTRA_BIT_DEPTH, 0) ?: 0

    private suspend fun resumeLastSessionIfEmpty() {
        val activePlayer = player ?: return
        if (activePlayer.mediaItemCount == 0) {
            val restored = loadResumptionState() ?: return
            val currentPlayer = player ?: return
            if (currentPlayer.mediaItemCount == 0) {
                currentPlayer.shuffleModeEnabled = restored.shuffleEnabled
                currentPlayer.repeatMode = restored.repeatMode
                currentPlayer.setMediaItems(restored.mediaItems, restored.startIndex, restored.startPositionMs)
            }
        }
        val currentPlayer = player ?: return
        if (currentPlayer.mediaItemCount > 0) {
            if (currentPlayer.playbackState == Player.STATE_IDLE) {
                currentPlayer.prepare()
            }
            currentPlayer.play()
        }
    }

    private fun syncWidget(isPlayingOverride: Boolean? = null) {
        val activePlayer = player
        val item = activePlayer?.currentMediaItem
        if (item != null) {
            NicheeMusicWidgetProvider.updateFromPlayback(
                context = this,
                title = item.mediaMetadata.title?.toString().orEmpty(),
                artist = item.mediaMetadata.artist?.toString().orEmpty(),
                contentUri = item.localConfiguration?.uri?.toString().orEmpty(),
                isPlaying = isPlayingOverride ?: activePlayer.isPlaying,
            )
        } else if (isPlayingOverride == false) {
            val prev = WidgetStateStore.load(this)
            if (prev.isPlaying) {
                NicheeMusicWidgetProvider.updateFromPlayback(
                    context = this,
                    title = prev.title,
                    artist = prev.artist,
                    contentUri = prev.contentUri,
                    isPlaying = false,
                )
            }
        }
    }

    private fun persistPlaybackSnapshot(immediate: Boolean = false) {
        val p = player ?: return
        val count = p.mediaItemCount
        if (count == 0) return

        val executeSave: () -> Unit = {
            val activePlayer = player
            if (activePlayer != null && activePlayer.mediaItemCount > 0) {
                val n = activePlayer.mediaItemCount
                val firstId = activePlayer.getMediaItemAt(0).mediaId.toLongOrNull() ?: -1L
                val lastId = activePlayer.getMediaItemAt(n - 1).mediaId.toLongOrNull() ?: -1L
                val ids = if (n == cachedSnapshotQueueIds.size &&
                    firstId == cachedSnapshotFirstId &&
                    lastId == cachedSnapshotLastId
                ) {
                    cachedSnapshotQueueIds
                } else {
                    (0 until n).mapNotNull { i ->
                        activePlayer.getMediaItemAt(i).mediaId.toLongOrNull()
                    }.also {
                        cachedSnapshotQueueIds = it
                        cachedSnapshotFirstId = firstId
                        cachedSnapshotLastId = lastId
                    }
                }
                val snapshot = LastPlaybackSnapshot(
                    queueTrackIds = ids,
                    currentIndex = activePlayer.currentMediaItemIndex.coerceAtLeast(0),
                    positionMs = activePlayer.currentPosition.coerceAtLeast(0L),
                    shuffleEnabled = activePlayer.shuffleModeEnabled,
                    repeatMode = activePlayer.repeatMode,
                )
                val container = (application as NicheeApplication).container
                val prefs = container.libraryPreferences
                // Launch on appScope so onDestroy()'s serviceScope.cancel() never aborts the final save.
                container.appScope.launch(Dispatchers.IO) {
                    prefs.savePlaybackSnapshot(snapshot)
                }
            }
        }

        snapshotPersistJob?.cancel()
        if (immediate) {
            executeSave()
        } else {
            snapshotPersistJob = serviceScope.launch {
                delay(900L)
                executeSave()
            }
        }
    }

    companion object {
        private const val TAG = "PlaybackService"
        private const val PAUSE_KEEP_ALIVE_MS = 10 * 60 * 1000L
        private const val BT_RESUME_SETTLE_MS = 800L
        private const val ASYNC_DECK_RELEASE_DELAY_MS = 250L

        const val EXTRA_RG_TRACK_GAIN = "rg_track_gain"
        const val EXTRA_RG_ALBUM_GAIN = "rg_album_gain"
        const val EXTRA_RG_TRACK_PEAK = "rg_track_peak"
        const val EXTRA_RG_ALBUM_PEAK = "rg_album_peak"
        const val EXTRA_SAMPLE_RATE = "sample_rate"
        const val EXTRA_BIT_DEPTH = "bit_depth"
        const val EXTRA_STABLE_KEY = "stable_key"
        const val EXTRA_DURATION_MS = "duration_ms"
        const val COMMAND_WIDGET_RESUME_LAST = "com.namnh.nichee.COMMAND_WIDGET_RESUME_LAST"
        internal fun shouldForwardOutgoingPauseToActivePlayer(playWhenReady: Boolean, reason: Int): Boolean =
            !playWhenReady &&
                (
                    reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS ||
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                    )
    }
}
