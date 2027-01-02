package com.namnh.nichee.playback

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.library.LastPlaybackSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Minimal transport abstraction over Media3 [MediaController] so queue/connection logic
 * can be unit-tested on the JVM without Android IPC.
 */
internal interface PlaybackTransport {
    val mediaItemCount: Int
    val currentMediaItem: MediaItem?
    val currentMediaItemIndex: Int
    val currentPosition: Long
    val duration: Long
    val isPlaying: Boolean
    val playWhenReady: Boolean
    val playbackState: Int
    var shuffleModeEnabled: Boolean
    var repeatMode: Int

    fun addListener(listener: Player.Listener)
    fun getMediaItemAt(index: Int): MediaItem
    fun setMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long)
    fun addMediaItems(mediaItems: List<MediaItem>)
    fun addMediaItems(index: Int, mediaItems: List<MediaItem>)
    fun prepare()
    fun play()
    fun pause()
    fun seekTo(positionMs: Long)
    fun hasNextMediaItem(): Boolean
    fun seekToNextMediaItem()
    fun hasPreviousMediaItem(): Boolean
    fun seekToPreviousMediaItem()
    fun seekToDefaultPosition(mediaItemIndex: Int)
    fun removeMediaItem(index: Int)
    fun moveMediaItem(currentIndex: Int, newIndex: Int)
    fun release() {}
}

private class MediaControllerTransport(private val delegate: MediaController) : PlaybackTransport {
    override val mediaItemCount: Int get() = delegate.mediaItemCount
    override val currentMediaItem: MediaItem? get() = delegate.currentMediaItem
    override val currentMediaItemIndex: Int get() = delegate.currentMediaItemIndex
    override val currentPosition: Long get() = delegate.currentPosition
    override val duration: Long get() = delegate.duration
    override val isPlaying: Boolean get() = delegate.isPlaying
    override val playWhenReady: Boolean get() = delegate.playWhenReady
    override val playbackState: Int get() = delegate.playbackState
    override var shuffleModeEnabled: Boolean
        get() = delegate.shuffleModeEnabled
        set(value) {
            delegate.shuffleModeEnabled = value
        }
    override var repeatMode: Int
        get() = delegate.repeatMode
        set(value) {
            delegate.repeatMode = value
        }

    override fun addListener(listener: Player.Listener) = delegate.addListener(listener)
    override fun getMediaItemAt(index: Int): MediaItem = delegate.getMediaItemAt(index)
    override fun setMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) =
        delegate.setMediaItems(mediaItems, startIndex, startPositionMs)
    override fun addMediaItems(mediaItems: List<MediaItem>) = delegate.addMediaItems(mediaItems)
    override fun addMediaItems(index: Int, mediaItems: List<MediaItem>) = delegate.addMediaItems(index, mediaItems)
    override fun prepare() = delegate.prepare()
    override fun play() = delegate.play()
    override fun pause() = delegate.pause()
    override fun seekTo(positionMs: Long) = delegate.seekTo(positionMs)
    override fun hasNextMediaItem(): Boolean = delegate.hasNextMediaItem()
    override fun seekToNextMediaItem() = delegate.seekToNextMediaItem()
    override fun hasPreviousMediaItem(): Boolean = delegate.hasPreviousMediaItem()
    override fun seekToPreviousMediaItem() = delegate.seekToPreviousMediaItem()
    override fun seekToDefaultPosition(mediaItemIndex: Int) = delegate.seekToDefaultPosition(mediaItemIndex)
    override fun removeMediaItem(index: Int) = delegate.removeMediaItem(index)
    override fun moveMediaItem(currentIndex: Int, newIndex: Int) = delegate.moveMediaItem(currentIndex, newIndex)
    override fun release() = delegate.release()
}

data class PlaybackPositionState(
    val trackId: Long = -1L,
    val positionMs: Long = 0L,
    val updatedAtElapsedMs: Long = 0L,
    val durationMs: Long = 0L,
    val seekNonce: Long = 0L,
)

data class PlaybackUiState(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val positionUpdatedAtElapsedMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val audioOutputInfo: AudioOutputInfo = AudioOutputInfo(),
) {
    fun toPositionState(): PlaybackPositionState = PlaybackPositionState(
        trackId = currentTrack?.id ?: -1L,
        positionMs = positionMs,
        updatedAtElapsedMs = positionUpdatedAtElapsedMs,
        durationMs = durationMs,
    )
}

/**
 * UI-facing bridge to PlaybackService via Media3 MediaController.
 * Keeps UI decoupled from ExoPlayer, prepares large MediaItem queues off the Main thread,
 * and stops the 250ms ticker completely whenever paused or backgrounded with no UI subscribers.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackController internal constructor(
    private val transportConnector: suspend (onDisconnected: () -> Unit) -> PlaybackTransport,
    mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
    private val mediaItemMapper: (Track) -> MediaItem = PlaybackMediaItemMapper::toMediaItem,
    private val backgroundUnbindDelayMs: Long = BACKGROUND_UNBIND_DELAY_MS,
) {
    internal constructor(
        transportConnector: suspend () -> PlaybackTransport,
        mainDispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
        defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
        elapsedRealtimeMs: () -> Long = { SystemClock.elapsedRealtime() },
        mediaItemMapper: (Track) -> MediaItem = PlaybackMediaItemMapper::toMediaItem,
    ) : this(
        transportConnector = { _ -> transportConnector() },
        mainDispatcher = mainDispatcher,
        defaultDispatcher = defaultDispatcher,
        elapsedRealtimeMs = elapsedRealtimeMs,
        mediaItemMapper = mediaItemMapper,
    )

    constructor(
        context: Context,
        defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    ) : this(
        transportConnector = { onDisconnected ->
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val mediaController = MediaController.Builder(context, token)
                .setListener(
                    object : MediaController.Listener {
                        override fun onDisconnected(controller: MediaController) {
                            onDisconnected()
                        }
                    },
                )
                .buildAsync()
                .await()
            MediaControllerTransport(mediaController)
        },
        defaultDispatcher = defaultDispatcher,
    )

    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private var controller: PlaybackTransport? = null
    private var connectJob: Job? = null
    private var backgroundUnbindJob: Job? = null
    private var isUiInForeground: Boolean = true
    private var catalogJob: Job? = null
    private var queueBuildJob: Job? = null
    private var queueEpoch: Long = 0L
    private var seekNonce: Long = 0L
    private var restoreJob: Job? = null
    private var pendingPlayRequest: PendingPlayRequest? = null
    private var pendingTransportAction: ((PlaybackTransport) -> Unit)? = null

    @Volatile
    private var activeSourcePlaylistId: Long? = null

    @Volatile
    private var tracksById: Map<Long, Track> = emptyMap()
    private var cachedQueueIds: List<Long> = emptyList()
    private var cachedQueueTracks: List<Track> = emptyList()
    private var cachedTimelineCount: Int = -1
    private var catalogVersion: Long = 0L
    private var cachedCatalogVersion: Long = -1L

    @Volatile
    var hasRestoredSession: Boolean = false
        private set

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    // High-frequency position stream isolated from PlaybackUiState so 250ms ticks NEVER trigger
    // full-app recompositions across Library, NowPlaying, or cover-art pager animations.
    private val _positionState = MutableStateFlow(PlaybackPositionState())
    val positionState: StateFlow<PlaybackPositionState> = _positionState.asStateFlow()

    private val controllerListener = object : Player.Listener {
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT ||
                reason == Player.DISCONTINUITY_REASON_SKIP ||
                reason == Player.DISCONTINUITY_REASON_REMOVE
            ) {
                seekNonce++
            }
        }

        override fun onEvents(player: Player, events: Player.Events) {
            val timelineChanged = events.contains(Player.EVENT_TIMELINE_CHANGED)
            syncFromController(checkQueueItems = timelineChanged)
        }
    }

    init {
        ensureConnected()
        observeDiagnostics()
        startSmartPositionTicker()
    }

    private fun ensureConnected() {
        backgroundUnbindJob?.cancel()
        backgroundUnbindJob = null
        if (controller != null || connectJob?.isActive == true) return
        connectJob = scope.launch {
            try {
                lateinit var boundTransport: PlaybackTransport
                boundTransport = transportConnector {
                    scope.launch {
                        if (controller === boundTransport) {
                            handleTransportDisconnected()
                        }
                    }
                }
                controller = boundTransport
                boundTransport.addListener(controllerListener)
                val pending = pendingPlayRequest
                pendingPlayRequest = null
                val pendingAction = pendingTransportAction
                pendingTransportAction = null
                if (pending != null) {
                    playQueue(
                        tracks = pending.tracks,
                        startIndex = pending.startIndex,
                        shuffle = pending.shuffle,
                        sourcePlaylistId = pending.sourcePlaylistId,
                    )
                } else if (pendingAction != null) {
                    pendingAction(boundTransport)
                }
                syncFromController(checkQueueItems = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val hadPending = pendingPlayRequest != null
                pendingPlayRequest = null
                pendingTransportAction = null
                logError(
                    if (hadPending) {
                        "Failed to connect MediaController; dropped pending playQueue request"
                    } else {
                        "Failed to connect MediaController"
                    },
                    e,
                )
            }
        }
    }

    /**
     * Ties MediaController binding to UI foreground state so an idle paused service can actually
     * tear down via `stopSelf()` in the background while reconnecting seamlessly on resume.
     */
    fun onAppForegroundChanged(inForeground: Boolean) {
        scope.launch {
            isUiInForeground = inForeground
            if (inForeground) {
                backgroundUnbindJob?.cancel()
                backgroundUnbindJob = null
                ensureConnected()
            } else {
                maybeScheduleBackgroundUnbind()
            }
        }
    }

    private fun maybeScheduleBackgroundUnbind() {
        if (isUiInForeground || _state.value.isPlaying) {
            backgroundUnbindJob?.cancel()
            backgroundUnbindJob = null
            return
        }
        if (controller == null || backgroundUnbindJob?.isActive == true) return
        backgroundUnbindJob = scope.launch {
            delay(backgroundUnbindDelayMs)
            if (!isUiInForeground && !_state.value.isPlaying) {
                val active = controller ?: return@launch
                handleTransportDisconnected()
                try {
                    active.release()
                } catch (_: Exception) {
                    // Best-effort release on background teardown
                }
            }
        }
    }

    private fun handleTransportDisconnected() {
        backgroundUnbindJob?.cancel()
        backgroundUnbindJob = null
        controller = null
        hasRestoredSession = false
        _state.update { prev ->
            if (!prev.isConnected && !prev.isPlaying) {
                prev
            } else {
                prev.copy(isConnected = false, isPlaying = false)
            }
        }
    }

    private fun observeDiagnostics() {
        scope.launch {
            PlaybackDiagnosticsStore.audioOutputInfo.collect { info ->
                _state.update { if (it.audioOutputInfo == info) it else it.copy(audioOutputInfo = info) }
            }
        }
    }

    /**
     * Polls ExoPlayer position at 250ms ONLY while actively playing AND at least one UI leaf
     * is observing [positionState]. Uses 0 CPU / 0 Main-looper wakeups when paused or screen-off.
     */
    private fun startSmartPositionTicker() {
        scope.launch {
            combine(
                _state.map { it.isPlaying }.distinctUntilChanged(),
                _positionState.subscriptionCount.map { it > 0 }.distinctUntilChanged(),
            ) { playing, hasSubscribers ->
                playing && hasSubscribers
            }
                .distinctUntilChanged()
                .collectLatest { shouldPoll ->
                    if (!shouldPoll) return@collectLatest
                    while (isActive) {
                        val c = controller
                        if (c != null && c.isPlaying) {
                            val activeTrack = _state.value.currentTrack
                            val liveMediaId = c.currentMediaItem?.mediaId?.toLongOrNull()
                            if (activeTrack == null || liveMediaId == null || liveMediaId == activeTrack.id) {
                                val now = elapsedRealtimeMs()
                                val trackDuration = activeTrack?.durationMs?.takeIf { d -> d > 0L }
                                    ?: c.duration.takeIf { d -> d > 0L }
                                    ?: 0L
                                _positionState.value = PlaybackPositionState(
                                    trackId = liveMediaId ?: activeTrack?.id ?: -1L,
                                    positionMs = c.currentPosition.coerceAtLeast(0L),
                                    updatedAtElapsedMs = now,
                                    durationMs = trackDuration,
                                    seekNonce = seekNonce,
                                )
                            }
                        }
                        delay(POSITION_POLL_MS)
                    }
                }
        }
    }

    fun updateTrackCatalog(tracks: List<Track>) {
        catalogJob?.cancel()
        catalogJob = scope.launch {
            val map = withContext(defaultDispatcher) { tracks.associateBy { it.id } }
            tracksById = map
            catalogVersion++
            syncFromController(checkQueueItems = true)
        }
    }

    fun restoreLastSessionIfEmpty(snapshot: LastPlaybackSnapshot, tracks: List<Track>) {
        if (hasRestoredSession ||
            pendingPlayRequest != null ||
            queueBuildJob?.isActive == true ||
            tracks.isEmpty() ||
            snapshot.queueTrackIds.isEmpty()
        ) {
            return
        }
        val c = controller ?: run {
            ensureConnected()
            return
        }
        if (c.mediaItemCount > 0) {
            hasRestoredSession = true
            return
        }
        hasRestoredSession = true
        restoreJob?.cancel()
        restoreJob = scope.launch {
            val prepared = withContext(defaultDispatcher) {
                val map = tracksById.ifEmpty { tracks.associateBy { it.id } }
                val resolvedQueue = snapshot.queueTrackIds.mapNotNull { map[it] }
                if (resolvedQueue.isEmpty()) {
                    null
                } else {
                    Triple(
                        map,
                        resolvedQueue,
                        resolvedQueue.map(mediaItemMapper),
                    )
                }
            } ?: return@launch

            val activeController = controller ?: return@launch
            if (pendingPlayRequest != null || activeController.mediaItemCount > 0) return@launch
            val (map, resolvedQueue, mediaItems) = prepared
            if (tracksById.isEmpty()) {
                tracksById = map
                catalogVersion++
            }
            val safeIndex = snapshot.currentIndex.coerceIn(0, resolvedQueue.lastIndex)
            activeController.shuffleModeEnabled = snapshot.shuffleEnabled
            activeController.repeatMode = snapshot.repeatMode
            activeController.setMediaItems(mediaItems, safeIndex, snapshot.positionMs.coerceAtLeast(0L))
            activeController.prepare()
            // Never auto-start playback on app relaunch; leave ready to resume.
            activeController.pause()
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false, sourcePlaylistId: Long? = null) {
        if (tracks.isEmpty()) return
        restoreJob?.cancel()
        activeSourcePlaylistId = sourcePlaylistId
        if (controller == null) {
            pendingPlayRequest = PendingPlayRequest(
                tracks = tracks,
                startIndex = startIndex,
                shuffle = shuffle,
                sourcePlaylistId = sourcePlaylistId,
            )
            ensureConnected()
            return
        }
        pendingPlayRequest = null
        pendingTransportAction = null
        hasRestoredSession = true
        val epoch = ++queueEpoch
        queueBuildJob?.cancel()
        queueBuildJob = scope.launch {
            val items = withContext(defaultDispatcher) {
                tracks.map(mediaItemMapper)
            }
            if (epoch != queueEpoch) return@launch
            val activeController = controller ?: return@launch
            mergeTracksIntoCatalogOnMain(tracks)
            val safeIndex = if (shuffle) tracks.indices.random() else startIndex.coerceIn(0, tracks.lastIndex)
            activeController.shuffleModeEnabled = shuffle
            activeController.setMediaItems(items, safeIndex, 0L)
            activeController.prepare()
            activeController.play()
        }
    }

    private fun mergeTracksIntoCatalogOnMain(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val merged = LinkedHashMap<Long, Track>(tracksById.size + tracks.size)
        merged.putAll(tracksById)
        tracks.forEach { merged[it.id] = it }
        tracksById = merged
        catalogVersion++
    }

    private fun withConnectedTransport(action: (PlaybackTransport) -> Unit) {
        val c = controller
        if (c != null) {
            action(c)
        } else {
            pendingTransportAction = action
            ensureConnected()
        }
    }

    fun isPlayingPlaylist(playlistId: Long): Boolean = activeSourcePlaylistId == playlistId

    /**
     * Inserts [tracks] immediately after the currently playing item so they play next.
     * If nothing is queued yet, starts playing [tracks] immediately.
     */
    fun enqueuePlayNext(tracks: List<Track>) {
        enqueueTracks(tracks = tracks, insertNext = true)
    }

    /**
     * Appends [tracks] to the end of the active playback queue without interrupting playback.
     * If nothing is queued yet, starts playing [tracks] immediately.
     */
    fun enqueueAtEnd(tracks: List<Track>) {
        enqueueTracks(tracks = tracks, insertNext = false)
    }

    private fun enqueueTracks(tracks: List<Track>, insertNext: Boolean) {
        if (tracks.isEmpty()) return
        val active = controller
        if (active == null || (active.mediaItemCount == 0 && queueBuildJob?.isActive != true)) {
            playQueue(tracks = tracks, startIndex = 0, shuffle = false)
            return
        }
        val prevJob = queueBuildJob
        val epoch = queueEpoch
        queueBuildJob = scope.launch {
            prevJob?.join()
            if (epoch != queueEpoch) return@launch
            val liveController = controller ?: run {
                playQueue(tracks = tracks, startIndex = 0, shuffle = false)
                return@launch
            }
            val items = withContext(defaultDispatcher) {
                tracks.map(mediaItemMapper)
            }
            if (epoch != queueEpoch) return@launch
            mergeTracksIntoCatalogOnMain(tracks)
            val count = liveController.mediaItemCount
            if (count == 0) {
                liveController.setMediaItems(items, 0, 0L)
                liveController.prepare()
                liveController.play()
            } else if (insertNext) {
                val insertIndex = (liveController.currentMediaItemIndex + 1).coerceIn(0, count)
                liveController.addMediaItems(insertIndex, items)
            } else {
                liveController.addMediaItems(items)
            }
            syncFromController(checkQueueItems = true)
        }
    }

    /**
     * Appends newly added tracks to the live queue without interrupting playback when the user
     * adds songs to the exact playlist currently being played.
     */
    fun appendTracksIfPlayingPlaylist(playlistId: Long, addedTracks: List<Track>) {
        if (addedTracks.isEmpty() || activeSourcePlaylistId != playlistId) return
        val pending = pendingPlayRequest
        if (controller == null) {
            if (pending != null && pending.sourcePlaylistId == playlistId) {
                pendingPlayRequest = pending.copy(tracks = pending.tracks + addedTracks)
            }
            return
        }
        val prevJob = queueBuildJob
        val epoch = queueEpoch
        queueBuildJob = scope.launch {
            prevJob?.join()
            if (epoch != queueEpoch || activeSourcePlaylistId != playlistId) return@launch
            val activeController = controller ?: return@launch
            if (activeController.mediaItemCount == 0) return@launch
            val items = withContext(defaultDispatcher) {
                addedTracks.map(mediaItemMapper)
            }
            if (epoch != queueEpoch || activeSourcePlaylistId != playlistId) return@launch
            mergeTracksIntoCatalogOnMain(addedTracks)
            activeController.addMediaItems(items)
            syncFromController(checkQueueItems = true)
        }
    }

    fun togglePlayPause() {
        withConnectedTransport { c ->
            if (c.isPlaying) {
                c.pause()
            } else if (c.mediaItemCount > 0) {
                if (c.playbackState == Player.STATE_IDLE) {
                    c.prepare()
                }
                c.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        withConnectedTransport { c ->
            val clamped = positionMs.coerceAtLeast(0L)
            seekNonce++
            c.seekTo(clamped)
            val now = elapsedRealtimeMs()
            val duration = _state.value.durationMs.takeIf { it > 0L } ?: _positionState.value.durationMs
            val activeId = _state.value.currentTrack?.id ?: _positionState.value.trackId
            _positionState.value = PlaybackPositionState(
                trackId = activeId,
                positionMs = clamped,
                updatedAtElapsedMs = now,
                durationMs = duration,
                seekNonce = seekNonce,
            )
        }
    }

    fun skipNext() {
        withConnectedTransport { c ->
            if (c.hasNextMediaItem()) c.seekToNextMediaItem()
        }
    }

    fun skipPrevious() {
        withConnectedTransport { c ->
            if (c.currentPosition > RESTART_THRESHOLD_MS) {
                seekTo(0L)
            } else if (c.hasPreviousMediaItem()) {
                c.seekToPreviousMediaItem()
            } else {
                seekTo(0L)
            }
        }
    }

    fun toggleShuffle() {
        withConnectedTransport { c ->
            c.shuffleModeEnabled = !c.shuffleModeEnabled
            syncFromController(checkQueueItems = false)
        }
    }

    fun cycleRepeatMode() {
        withConnectedTransport { c ->
            c.repeatMode = when (c.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            syncFromController(checkQueueItems = false)
        }
    }

    fun playQueueIndex(index: Int) {
        withConnectedTransport { c ->
            if (index in 0 until c.mediaItemCount) {
                c.seekToDefaultPosition(index)
                c.play()
            }
        }
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            cachedTimelineCount = -1
            c.removeMediaItem(index)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val c = controller ?: return
        if (fromIndex in 0 until c.mediaItemCount && toIndex in 0 until c.mediaItemCount) {
            cachedTimelineCount = -1
            c.moveMediaItem(fromIndex, toIndex)
        }
    }

    internal fun syncForTest(checkQueueItems: Boolean = false) {
        syncFromController(checkQueueItems = checkQueueItems)
    }

    private fun syncFromController(checkQueueItems: Boolean = true) {
        val c = controller ?: return
        val count = c.mediaItemCount
        val activeMediaId = c.currentMediaItem?.mediaId?.toLongOrNull()
        val rawIdx = c.currentMediaItemIndex
        val sameCachedQueue = count == cachedTimelineCount &&
            cachedCatalogVersion == catalogVersion &&
            count == cachedQueueIds.size &&
            (
                count == 0 ||
                    (
                        c.getMediaItemAt(0).mediaId.toLongOrNull() == cachedQueueIds.firstOrNull() &&
                            c.getMediaItemAt(count - 1).mediaId.toLongOrNull() == cachedQueueIds.lastOrNull() &&
                            (activeMediaId == null || cachedQueueIds.getOrNull(rawIdx) == activeMediaId)
                        )
                )
        val mustInspect = !sameCachedQueue &&
            (
                count != cachedTimelineCount ||
                    cachedCatalogVersion != catalogVersion ||
                    checkQueueItems
                )

        val queueTracks = if (mustInspect) {
            // Single pass: extract IDs and check against previous cache simultaneously
            val ids = ArrayList<Long>(count)
            val resolved = ArrayList<Track>(count)
            var changed = count != cachedTimelineCount || cachedCatalogVersion != catalogVersion
            val map = tracksById
            for (idx in 0 until count) {
                val id = c.getMediaItemAt(idx).mediaId.toLongOrNull() ?: continue
                val track = map[id] ?: continue
                if (!changed && cachedQueueIds.getOrNull(ids.size) != id) {
                    changed = true
                }
                ids.add(id)
                resolved.add(track)
            }
            if (changed || ids.size != cachedQueueIds.size) {
                cachedQueueIds = ids
                cachedQueueTracks = resolved
                cachedTimelineCount = count
                cachedCatalogVersion = catalogVersion
                resolved
            } else {
                cachedTimelineCount = count
                cachedQueueTracks
            }
        } else {
            cachedQueueTracks
        }

        // Resolve currentTrack by mediaId first so missing catalog items never shift the displayed song
        val currentIdx = when {
            rawIdx in queueTracks.indices &&
                (activeMediaId == null || queueTracks[rawIdx].id == activeMediaId) -> rawIdx
            activeMediaId != null -> queueTracks.indexOfFirst { it.id == activeMediaId }
            else -> -1
        }
        val currentTrack = currentIdx.takeIf { it >= 0 }?.let { queueTracks[it] }
            ?: activeMediaId?.let { tracksById[it] }

        // Prefer the Track model's known duration so track switches NEVER flash the previous track's duration
        val duration = currentTrack?.durationMs?.takeIf { it > 0L }
            ?: c.duration.takeIf { it > 0L }
            ?: 0L
        // Keep Play/Pause state steady across transient AudioTrack startup & buffering frames during
        // Next/Prev and dual-deck crossfade promotion so the 120fps waveform never pauses for a frame.
        val effectivelyPlaying = c.isPlaying ||
            (c.playWhenReady && (c.playbackState == Player.STATE_BUFFERING || c.playbackState == Player.STATE_READY))
        val now = elapsedRealtimeMs()
        val prevState = _state.value
        val trackChanged = currentTrack?.id != prevState.currentTrack?.id
        val rawPos = c.currentPosition.coerceAtLeast(0L)
        // Both gapless and pre-rolled crossfade transitions arrive in STATE_READY (not STATE_BUFFERING),
        // so clear any stale previous-track tail position whenever transitioning between live tracks
        // (while still preserving restored session position when prevState.currentTrack == null).
        val cleanPos = if (trackChanged && prevState.currentTrack != null && rawPos > 500L) {
            0L
        } else {
            rawPos
        }
        val activeTrackId = currentTrack?.id ?: activeMediaId ?: -1L
        _positionState.value = PlaybackPositionState(
            trackId = activeTrackId,
            positionMs = cleanPos,
            updatedAtElapsedMs = now,
            durationMs = duration,
            seekNonce = seekNonce,
        )
        _state.update { prev ->
            val shouldUpdatePos = trackChanged ||
                prev.isPlaying != effectivelyPlaying ||
                (!effectivelyPlaying && prev.positionMs != cleanPos)
            prev.copy(
                isConnected = true,
                isPlaying = effectivelyPlaying,
                currentTrack = currentTrack,
                queue = queueTracks,
                currentIndex = currentIdx,
                positionMs = if (shouldUpdatePos) cleanPos else prev.positionMs,
                positionUpdatedAtElapsedMs = if (shouldUpdatePos) now else prev.positionUpdatedAtElapsedMs,
                durationMs = duration,
                shuffleEnabled = c.shuffleModeEnabled,
                repeatMode = c.repeatMode,
            )
        }
        maybeScheduleBackgroundUnbind()
    }

    private fun logError(message: String, error: Throwable) {
        try {
            Log.e(TAG, message, error)
        } catch (_: RuntimeException) {
            // Pure-JVM unit tests without Android Log stub
        }
    }

    private data class PendingPlayRequest(
        val tracks: List<Track>,
        val startIndex: Int,
        val shuffle: Boolean,
        val sourcePlaylistId: Long? = null,
    )

    companion object {
        private const val TAG = "PlaybackController"
        private const val POSITION_POLL_MS = 250L
        private const val RESTART_THRESHOLD_MS = 3_000L
        private const val BACKGROUND_UNBIND_DELAY_MS = 5_000L
    }
}
