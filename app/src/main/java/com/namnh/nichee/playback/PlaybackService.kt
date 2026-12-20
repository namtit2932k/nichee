package com.namnh.nichee.playback

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.namnh.nichee.R
import com.namnh.nichee.app.MainActivity
import com.namnh.nichee.app.NicheeApplication
import com.namnh.nichee.data.library.LastPlaybackSnapshot
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.domain.AndroidAutoLibraryTree
import com.namnh.nichee.domain.AutoLibrarySnapshot
import com.namnh.nichee.domain.AutoTreeLabels
import com.namnh.nichee.domain.PlayCommitEvent
import com.namnh.nichee.domain.PlayHistoryTracker
import com.namnh.nichee.domain.SleepTimerEngine
import com.namnh.nichee.domain.SleepTimerMode
import com.namnh.nichee.domain.SleepTimerState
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground media playback & browse service powered by Media3 [MediaLibraryService].
 * Supports Android Auto / external MediaBrowser browsing & voice search, keeps foreground alive
 * briefly when paused (~10 min per Android 17 guidance), applies ReplayGain via player volume,
 * and aligns AudioSink float/integer PCM mode with Android 14+ USB DAC mixer attributes.
 */
class PlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private var player: ExoPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var recreateCoordinator: PlayerRecreateCoordinator<ExoPlayer, MediaItem>

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pauseTimeoutJob: Job? = null
    private var btAutoResumeJob: Job? = null
    private var snapshotPersistJob: Job? = null
    private var outputRefreshJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var playHistoryJob: Job? = null
    private val playHistoryTracker = PlayHistoryTracker()
    private var currentSleepFadeMultiplier: Float = 1.0f
    private var cachedSnapshotQueueIds: List<Long> = emptyList()
    private var cachedSnapshotFirstId: Long = -1L
    private var cachedSnapshotLastId: Long = -1L

    private lateinit var audioOutputInspector: AudioOutputInspector
    private lateinit var audioManager: AudioManager

    private var currentActualOutput = ActualOutputFormat()
    private var currentReplayGainMode = ReplayGainMode.OFF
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
    private fun classifyCaller(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaCallerTrust = MediaCallerAccessPolicy.classifyCaller(
        callerUid = controller.uid,
        myUid = Process.myUid(),
        isMediaNotificationController = session.isMediaNotificationController(controller),
        isAutomotiveController = session.isAutomotiveController(controller),
        isAutoCompanionController = session.isAutoCompanionController(controller),
        isPlatformTrusted = controller.isTrusted,
    )

    private val mediaSessionCallback = object : MediaLibrarySession.Callback {
        @OptIn(UnstableApi::class)
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val trust = classifyCaller(session, controller)
            val sessionCommands = when (trust) {
                MediaCallerTrust.SELF -> MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(COMMAND_WIDGET_RESUME_LAST, Bundle.EMPTY))
                    .build()

                MediaCallerTrust.TRUSTED_SYSTEM_OR_AUTO ->
                    MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS

                // Untrusted external callers keep basic transport controls without library browse access (S-02).
                MediaCallerTrust.UNTRUSTED ->
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
            }
            return MediaSession.ConnectionResult.accept(
                sessionCommands,
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS,
            )
        }

        @OptIn(UnstableApi::class)
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == COMMAND_WIDGET_RESUME_LAST) {
                val trust = classifyCaller(session, controller)
                if (!MediaCallerAccessPolicy.canUseInternalWidgetCommands(trust)) {
                    return serviceScope.future { SessionResult(SessionError.ERROR_PERMISSION_DENIED) }
                }
                return serviceScope.future {
                    resumeLastSessionIfEmpty()
                    SessionResult(SessionResult.RESULT_SUCCESS)
                }
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        @OptIn(UnstableApi::class)
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = serviceScope.future {
            resolvePlaybackResumptionItems()
        }

        @OptIn(UnstableApi::class)
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future {
            if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
                return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
            }
            val labels = autoTreeLabels()
            val rootNode = if (params?.isRecent == true) {
                AndroidAutoLibraryTree.getChildren(
                    parentId = AndroidAutoLibraryTree.ROOT_ID,
                    snapshot = AutoLibrarySnapshot(emptyList(), ""),
                    labels = labels,
                ).first { it.mediaId == AndroidAutoLibraryTree.RECENT_ID }
            } else {
                AndroidAutoLibraryTree.rootNode(labels)
            }
            val resultParams = LibraryParams.Builder()
                .setExtras(AndroidAutoMediaItemMapper.rootExtras())
                .build()
            LibraryResult.ofItem(AndroidAutoMediaItemMapper.toLibraryMediaItem(rootNode), resultParams)
        }

        @OptIn(UnstableApi::class)
        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
            if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
                return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
            }
            if (parentId == AndroidAutoLibraryTree.ROOT_ID) {
                val rootChildren = AndroidAutoLibraryTree.getChildren(
                    parentId = parentId,
                    snapshot = AutoLibrarySnapshot(emptyList(), ""),
                    labels = autoTreeLabels(),
                    page = page,
                    pageSize = pageSize,
                )
                val items = ImmutableList.copyOf(rootChildren.map(AndroidAutoMediaItemMapper::toLibraryMediaItem))
                return@future LibraryResult.ofItemList(items, params)
            }
            val snapshot = loadAutoLibrarySnapshot()
            val nodes = withContext(Dispatchers.Default) {
                AndroidAutoLibraryTree.getChildren(
                    parentId = parentId,
                    snapshot = snapshot,
                    labels = autoTreeLabels(),
                    page = page,
                    pageSize = pageSize,
                )
            }
            val items = ImmutableList.copyOf(nodes.map(AndroidAutoMediaItemMapper::toLibraryMediaItem))
            LibraryResult.ofItemList(items, params)
        }

        @OptIn(UnstableApi::class)
        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = serviceScope.future {
            if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
                return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
            }
            val snapshot = loadAutoLibrarySnapshot()
            val node = withContext(Dispatchers.Default) {
                AndroidAutoLibraryTree.getItem(mediaId, snapshot, autoTreeLabels())
            }
            if (node == null) {
                LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
            } else {
                LibraryResult.ofItem(AndroidAutoMediaItemMapper.toLibraryMediaItem(node), null)
            }
        }

        @OptIn(UnstableApi::class)
        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = serviceScope.future {
            if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
                return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
            }
            val snapshot = loadAutoLibrarySnapshot()
            val matches = withContext(Dispatchers.Default) {
                AndroidAutoLibraryTree.search(query, snapshot, autoTreeLabels())
            }
            session.notifySearchResultChanged(browser, query, matches.size, params)
            LibraryResult.ofVoid()
        }

        @OptIn(UnstableApi::class)
        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = serviceScope.future {
            if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
                return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
            }
            val snapshot = loadAutoLibrarySnapshot()
            val nodes = withContext(Dispatchers.Default) {
                AndroidAutoLibraryTree.search(query, snapshot, autoTreeLabels(), page, pageSize)
            }
            val items = ImmutableList.copyOf(nodes.map(AndroidAutoMediaItemMapper::toLibraryMediaItem))
            LibraryResult.ofItemList(items, params)
        }

        @OptIn(UnstableApi::class)
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val trust = classifyCaller(mediaSession, controller)
            // Only the app's own PlaybackController may supply direct playable URIs; external
            // callers must resolve strictly through our local library tree (prevents arbitrary URI injection).
            if (MediaCallerAccessPolicy.canPassDirectMediaUris(trust) && mediaItems.all { it.localConfiguration != null }) {
                return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            }
            if (!MediaCallerAccessPolicy.canBrowseLibrary(trust)) {
                return serviceScope.future {
                    MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
                }
            }
            return serviceScope.future {
                resolveExternalMediaItems(mediaItems, startIndex, startPositionMs)
            }
        }

        @OptIn(UnstableApi::class)
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> {
            val trust = classifyCaller(mediaSession, controller)
            if (MediaCallerAccessPolicy.canPassDirectMediaUris(trust) && mediaItems.all { it.localConfiguration != null }) {
                return super.onAddMediaItems(mediaSession, controller, mediaItems)
            }
            if (!MediaCallerAccessPolicy.canBrowseLibrary(trust)) {
                return serviceScope.future { mutableListOf() }
            }
            return serviceScope.future {
                val resolved = resolveExternalMediaItems(mediaItems, 0, 0L)
                resolved.mediaItems.toMutableList()
            }
        }
    }

    private fun autoTreeLabels(): AutoTreeLabels = AutoTreeLabels(
        rootTitle = getString(R.string.app_name),
        recent = getString(R.string.auto_tab_recent),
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
            AutoLibrarySnapshot(
                tracks = tracks,
                rootFolder = rootFolder,
                folderAliases = aliases,
                overriddenTrackIds = overriddenIds,
                playlists = playlists,
                playHistory = history,
            )
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun resolveExternalMediaItems(
        requested: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): MediaSession.MediaItemsWithStartPosition {
        val snapshot = loadAutoLibrarySnapshot()
        val labels = autoTreeLabels()

        // Single playable item selected in Android Auto -> expand its surrounding album/playlist/folder queue.
        if (requested.size == 1 && requested[0].localConfiguration == null) {
            val single = requested[0]
            val queue = withContext(Dispatchers.Default) {
                val query = single.requestMetadata.searchQuery
                if (!query.isNullOrBlank()) {
                    val matches = AndroidAutoLibraryTree.search(query, snapshot, labels)
                    val matchedTracks = matches.mapNotNull { it.track }
                    if (matchedTracks.isNotEmpty()) {
                        com.namnh.nichee.domain.AutoResolvedQueue(matchedTracks, 0)
                    } else {
                        null
                    }
                } else {
                    AndroidAutoLibraryTree.resolveQueue(single.mediaId, snapshot, labels)
                }
            }
            if (queue != null && queue.tracks.isNotEmpty()) {
                return MediaSession.MediaItemsWithStartPosition(
                    queue.tracks.map(PlaybackMediaItemMapper::toMediaItem),
                    queue.startIndex.coerceIn(0, queue.tracks.lastIndex),
                    startPositionMs.coerceAtLeast(0L),
                )
            }
        }

        val resolvedItems = withContext(Dispatchers.Default) {
            requested.mapNotNull { item ->
                if (item.localConfiguration != null) {
                    item
                } else {
                    val queue = AndroidAutoLibraryTree.resolveQueue(item.mediaId, snapshot, labels)
                    queue?.tracks?.getOrNull(queue.startIndex)?.let(PlaybackMediaItemMapper::toMediaItem)
                }
            }
        }
        val safeStart = if (resolvedItems.isEmpty()) 0 else startIndex.coerceIn(0, resolvedItems.lastIndex)
        return MediaSession.MediaItemsWithStartPosition(
            resolvedItems,
            safeStart,
            startPositionMs.coerceAtLeast(0L),
        )
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        audioOutputInspector = AudioOutputInspector(this)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        audioManager.registerAudioDeviceCallback(audioDeviceCallback, mainHandler)

        recreateCoordinator = PlayerRecreateCoordinator(
            adapter = createRecreateAdapter(),
            postToMain = { runnable -> mainHandler.post(runnable) },
            initialFloatOutputEnabled = true,
        )

        val exoPlayer = buildConfiguredPlayer(enableFloatOutput = true)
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

        mediaSession = MediaLibrarySession.Builder(this, exoPlayer, mediaSessionCallback)
            .setSessionActivity(sessionActivityPendingIntent)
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
                if (!bitPerfect) {
                    recreateCoordinator.resetIntegerOutputFallback()
                }
                currentReplayGainMode = rgMode
                currentBitPerfect = bitPerfect
                currentBluetoothAutoResume = btAutoResume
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
        serviceScope.launch {
            sleepTimerController.state.collect { timerState ->
                handleSleepTimerStateChanged(timerState)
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
        recreateCoordinator.cancel()
        snapshotPersistJob?.cancel()
        outputRefreshJob?.cancel()
        persistPlaybackSnapshot(immediate = true)
        syncWidget(isPlayingOverride = false)
        pauseTimeoutJob?.cancel()
        btAutoResumeJob?.cancel()
        sleepTimerJob?.cancel()
        playHistoryJob?.cancel()
        flushPlayHistoryOnPause()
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

    private fun buildConfiguredPlayer(enableFloatOutput: Boolean): ExoPlayer {
        return PlayerFactory.create(
            context = this,
            enableFloatOutput = enableFloatOutput,
            equalizerController = equalizerSinkController,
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
            addListener(playerListener)
        }
    }

    /**
     * Schedules ExoPlayer recreation off active Player.Listener callbacks (posted onto MainLooper
     * and coalesced) when switching between float PCM and integer PCM for Android 14+ USB DAC playback.
     */
    private fun recreatePlayerWithFloatMode(
        enableFloatOutput: Boolean,
        forceRecreate: Boolean = false,
    ) {
        if (mediaSession == null) return
        recreateCoordinator.scheduleRecreate(
            enableFloatOutput = enableFloatOutput,
            forceRecreate = forceRecreate,
        )
    }

    @OptIn(UnstableApi::class)
    private fun createRecreateAdapter(): RecreatablePlayerAdapter<ExoPlayer, MediaItem> =
        object : RecreatablePlayerAdapter<ExoPlayer, MediaItem> {
            override fun captureSnapshot(player: ExoPlayer): RecreatePlayerSnapshot<MediaItem> =
                RecreatePlayerSnapshot(
                    items = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) },
                    currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    playWhenReady = player.playWhenReady,
                    shuffleEnabled = player.shuffleModeEnabled,
                    repeatMode = player.repeatMode,
                )

            override fun detachAndRelease(player: ExoPlayer) {
                player.removeListener(playerListener)
                player.pause()
                player.release()
            }

            override fun createPlayer(enableFloatOutput: Boolean): ExoPlayer =
                buildConfiguredPlayer(enableFloatOutput = enableFloatOutput)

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
                refreshAudioOutputAndAlignSink()
            }
        }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                pauseTimeoutJob?.cancel()
                pauseTimeoutJob = null
                handlePlayHistoryResumed()
            } else {
                flushPlayHistoryOnPause()
                persistPlaybackSnapshot(immediate = true)
                schedulePauseStop()
            }
            syncWidget(isPlayingOverride = isPlaying)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val isAutoTransition = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            handlePlayHistoryTransition(
                mediaItem = mediaItem,
                forceReset = reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT,
            )
            if (SleepTimerEngine.shouldStopOnTrackTransition(
                    state = sleepTimerController.state.value,
                    isAutoTransition = isAutoTransition,
                )
            ) {
                pauseForSleepTimer()
            }
            applyCurrentTrackReplayGain()
            syncWidget()
            // Align USB DAC mixer immediately only when bit-perfect USB DAC is active;
            // otherwise defer AudioManager Binder IPC past the 120fps cover glide so Next/Prev never hitches.
            if (currentBitPerfect && lastActiveRouteType == AudioRouteType.USB_DAC) {
                outputRefreshJob?.cancel()
                refreshAudioOutputAndAlignSink(mediaItemOverride = mediaItem)
            } else {
                outputRefreshJob?.cancel()
                outputRefreshJob = serviceScope.launch {
                    delay(650L)
                    refreshAudioOutputAndAlignSink()
                }
            }
            persistPlaybackSnapshot(immediate = false)
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            cachedSnapshotQueueIds = emptyList()
            persistPlaybackSnapshot(immediate = false)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            persistPlaybackSnapshot(immediate = false)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            persistPlaybackSnapshot(immediate = false)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                flushPlayHistoryOnPause()
                if (SleepTimerEngine.shouldStopOnPlaybackEnded(sleepTimerController.state.value)) {
                    sleepTimerController.cancel()
                }
            }
        }
    }

    private fun handlePlayHistoryTransition(mediaItem: MediaItem?, forceReset: Boolean) {
        playHistoryJob?.cancel()
        playHistoryJob = null
        val activePlayer = player
        val extras = mediaItem?.mediaMetadata?.extras
        val stableKey = extras?.getString(EXTRA_STABLE_KEY)
        val durationMs = extras?.getLong(EXTRA_DURATION_MS, 0L)?.takeIf { it > 0L }
            ?: activePlayer?.duration?.takeIf { it > 0L }
            ?: 0L
        val nowElapsed = SystemClock.elapsedRealtime()
        val event = playHistoryTracker.onTrackChanged(
            stableKey = stableKey,
            durationMs = durationMs,
            isCurrentlyPlaying = activePlayer?.isPlaying == true,
            nowElapsedMs = nowElapsed,
            nowWallMs = System.currentTimeMillis(),
            forceReset = forceReset,
        )
        commitPlayHistoryEvent(event)
        syncLiveListeningSession(nowElapsed)
        schedulePlayHistoryCheckpointIfNeeded()
    }

    private fun handlePlayHistoryResumed() {
        val activePlayer = player ?: return
        val currentItem = activePlayer.currentMediaItem
        val extras = currentItem?.mediaMetadata?.extras
        val stableKey = extras?.getString(EXTRA_STABLE_KEY)
        val durationMs = extras?.getLong(EXTRA_DURATION_MS, 0L)?.takeIf { it > 0L }
            ?: activePlayer.duration.takeIf { it > 0L }
            ?: 0L
        val nowElapsed = SystemClock.elapsedRealtime()
        val nowWall = System.currentTimeMillis()
        val event = if (playHistoryTracker.currentStableKey == null && !stableKey.isNullOrBlank()) {
            playHistoryTracker.onTrackChanged(
                stableKey = stableKey,
                durationMs = durationMs,
                isCurrentlyPlaying = true,
                nowElapsedMs = nowElapsed,
                nowWallMs = nowWall,
            )
        } else {
            playHistoryTracker.onPlayingStarted(nowElapsed, nowWall)
        }
        commitPlayHistoryEvent(event)
        syncLiveListeningSession(nowElapsed)
        schedulePlayHistoryCheckpointIfNeeded()
    }

    private fun flushPlayHistoryOnPause() {
        playHistoryJob?.cancel()
        playHistoryJob = null
        val nowElapsed = SystemClock.elapsedRealtime()
        val event = playHistoryTracker.onPlayingPaused(
            nowElapsedMs = nowElapsed,
            nowWallMs = System.currentTimeMillis(),
        )
        commitPlayHistoryEvent(event)
        syncLiveListeningSession(nowElapsed)
    }

    private fun schedulePlayHistoryCheckpointIfNeeded() {
        playHistoryJob?.cancel()
        playHistoryJob = null
        val remainingMs = playHistoryTracker.remainingUntilQualificationMs(SystemClock.elapsedRealtime()) ?: return
        playHistoryJob = serviceScope.launch {
            if (remainingMs > 0L) {
                delay(remainingMs)
            }
            val nowElapsed = SystemClock.elapsedRealtime()
            val event = playHistoryTracker.onTimerCheckpoint(
                nowElapsedMs = nowElapsed,
                nowWallMs = System.currentTimeMillis(),
            )
            commitPlayHistoryEvent(event)
            syncLiveListeningSession(nowElapsed)
        }
    }

    private fun syncLiveListeningSession(nowElapsedMs: Long) {
        val container = (application as NicheeApplication).container
        container.playHistoryRepository.updateLiveSession(
            playHistoryTracker.liveSessionSnapshot(nowElapsedMs),
        )
    }

    private fun commitPlayHistoryEvent(event: PlayCommitEvent?) {
        if (event == null) return
        val container = (application as NicheeApplication).container
        container.playHistoryRepository.commitEventAsync(container.appScope, event)
    }

    private fun handleSleepTimerStateChanged(timerState: SleepTimerState) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (timerState.mode != SleepTimerMode.COUNTDOWN) {
            if (currentSleepFadeMultiplier != 1.0f) {
                currentSleepFadeMultiplier = 1.0f
                applyCurrentTrackReplayGain()
            }
            return
        }

        sleepTimerJob = serviceScope.launch {
            while (true) {
                val now = sleepTimerController.nowElapsedMs()
                val remaining = SleepTimerEngine.remainingMs(timerState, now)
                if (remaining <= 0L) {
                    pauseForSleepTimer()
                    break
                }
                val bypassFade = lastAudioOutputInfo?.isOriginalQualityBypassActive(currentBitPerfect) == true
                val multiplier = SleepTimerEngine.fadeMultiplier(
                    state = timerState,
                    nowElapsedMs = now,
                    bypassFadeOut = bypassFade,
                )
                if (multiplier != currentSleepFadeMultiplier) {
                    currentSleepFadeMultiplier = multiplier
                    applyCurrentTrackReplayGain()
                }
                val nextDelayMs = when {
                    bypassFade -> remaining.coerceAtLeast(100L)
                    remaining <= SleepTimerEngine.FADE_OUT_DURATION_MS + 150L -> 80L
                    // Suspend directly until the 5-second fade window begins (0 periodic wakeups while counting down, H-08).
                    else -> (remaining - SleepTimerEngine.FADE_OUT_DURATION_MS).coerceAtLeast(100L)
                }
                delay(nextDelayMs)
            }
        }
    }

    private fun pauseForSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        player?.pause()
        sleepTimerController.cancel()
        currentSleepFadeMultiplier = 1.0f
        applyCurrentTrackReplayGain()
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

        val baseVolume = ReplayGainCalculator.computeVolumeForOutput(
            mode = currentReplayGainMode,
            originalQualitySettingEnabled = currentBitPerfect,
            outputInfo = lastAudioOutputInfo,
            trackGainDb = trackGain,
            albumGainDb = albumGain,
            trackPeak = trackPeak,
            albumPeak = albumPeak,
        )
        activePlayer.volume = SleepTimerEngine.effectiveVolume(baseVolume, currentSleepFadeMultiplier)
    }

    private fun handleAudioRouteChanged() {
        val previousRoute = lastActiveRouteType
        val info = refreshAudioOutputAndAlignSink()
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
    }

    private data class ServiceAudioPrefs(
        val replayGainMode: ReplayGainMode,
        val bitPerfect: Boolean,
        val bluetoothAutoResume: Boolean,
    )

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

        const val EXTRA_RG_TRACK_GAIN = "rg_track_gain"
        const val EXTRA_RG_ALBUM_GAIN = "rg_album_gain"
        const val EXTRA_RG_TRACK_PEAK = "rg_track_peak"
        const val EXTRA_RG_ALBUM_PEAK = "rg_album_peak"
        const val EXTRA_SAMPLE_RATE = "sample_rate"
        const val EXTRA_BIT_DEPTH = "bit_depth"
        const val EXTRA_STABLE_KEY = "stable_key"
        const val EXTRA_DURATION_MS = "duration_ms"
        const val COMMAND_WIDGET_RESUME_LAST = "com.namnh.nichee.COMMAND_WIDGET_RESUME_LAST"
    }
}
