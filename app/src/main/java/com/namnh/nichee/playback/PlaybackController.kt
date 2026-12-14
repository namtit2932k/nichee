package com.namnh.nichee.playback

import android.content.ComponentName
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.library.LastPlaybackSnapshot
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

data class PlaybackPositionState(
    val positionMs: Long = 0L,
    val updatedAtElapsedMs: Long = 0L,
    val durationMs: Long = 0L,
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
class PlaybackController(
    private val context: Context,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var connectJob: Job? = null
    private var queueBuildJob: Job? = null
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

    init {
        ensureConnected()
        observeDiagnostics()
        startSmartPositionTicker()
    }

    private fun ensureConnected() {
        if (controller != null || connectJob?.isActive == true) return
        connectJob = scope.launch {
            try {
                val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                val mediaController = MediaController.Builder(context, token).buildAsync().await()
                controller = mediaController
                mediaController.addListener(controllerListener)
                syncFromController(checkQueueItems = true)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to connect MediaController", e)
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
                            val now = SystemClock.elapsedRealtime()
                            val trackDuration = _state.value.currentTrack?.durationMs?.takeIf { d -> d > 0L }
                                ?: c.duration.takeIf { d -> d > 0L }
                                ?: 0L
                            _positionState.value = PlaybackPositionState(
                                positionMs = c.currentPosition.coerceAtLeast(0L),
                                updatedAtElapsedMs = now,
                                durationMs = trackDuration,
                            )
                        }
                        delay(POSITION_POLL_MS)
                    }
                }
        }
    }

    fun updateTrackCatalog(tracks: List<Track>) {
        scope.launch {
            val map = withContext(defaultDispatcher) { tracks.associateBy { it.id } }
            tracksById = map
            catalogVersion++
            syncFromController(checkQueueItems = true)
        }
    }

    fun restoreLastSessionIfEmpty(snapshot: LastPlaybackSnapshot, tracks: List<Track>) {
        if (hasRestoredSession || tracks.isEmpty() || snapshot.queueTrackIds.isEmpty()) return
        val c = controller ?: run {
            ensureConnected()
            return
        }
        if (c.mediaItemCount > 0) {
            hasRestoredSession = true
            return
        }
        hasRestoredSession = true
        scope.launch {
            val prepared = withContext(defaultDispatcher) {
                val map = tracksById.ifEmpty { tracks.associateBy { it.id } }
                val resolvedQueue = snapshot.queueTrackIds.mapNotNull { map[it] }
                if (resolvedQueue.isEmpty()) {
                    null
                } else {
                    Triple(
                        map,
                        resolvedQueue,
                        resolvedQueue.map(PlaybackMediaItemMapper::toMediaItem),
                    )
                }
            } ?: return@launch

            val activeController = controller ?: return@launch
            if (activeController.mediaItemCount > 0) return@launch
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

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
    ) {
        if (tracks.isEmpty()) return
        if (controller == null) {
            ensureConnected()
            return
        }
        queueBuildJob?.cancel()
        queueBuildJob = scope.launch {
            val prepared = withContext(defaultDispatcher) {
                val mergedMap = LinkedHashMap<Long, Track>(tracksById.size + tracks.size)
                mergedMap.putAll(tracksById)
                tracks.forEach { mergedMap[it.id] = it }
                val items = tracks.map(PlaybackMediaItemMapper::toMediaItem)
                mergedMap to items
            }
            val activeController = controller ?: return@launch
            tracksById = prepared.first
            catalogVersion++
            val safeIndex = if (shuffle) tracks.indices.random() else startIndex.coerceIn(0, tracks.lastIndex)
            activeController.shuffleModeEnabled = shuffle
            activeController.setMediaItems(prepared.second, safeIndex, 0L)
            activeController.prepare()
            activeController.play()
            hasRestoredSession = true
        }
    }

    fun togglePlayPause() {
        val c = controller ?: run {
            ensureConnected()
            return
        }
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0) {
                c.prepare()
            }
            c.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        c.seekTo(clamped)
        val now = SystemClock.elapsedRealtime()
        val duration = _state.value.durationMs.takeIf { it > 0L } ?: _positionState.value.durationMs
        _positionState.value = PlaybackPositionState(
            positionMs = clamped,
            updatedAtElapsedMs = now,
            durationMs = duration,
        )
    }

    fun skipNext() {
        val c = controller ?: return
        if (c.hasNextMediaItem()) c.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val c = controller ?: return
        if (c.currentPosition > RESTART_THRESHOLD_MS) {
            seekTo(0L)
        } else if (c.hasPreviousMediaItem()) {
            c.seekToPreviousMediaItem()
        } else {
            seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
        syncFromController(checkQueueItems = false)
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromController(checkQueueItems = false)
    }

    fun playQueueIndex(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            c.seekToDefaultPosition(index)
            c.play()
        }
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            c.removeMediaItem(index)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val c = controller ?: return
        if (fromIndex in 0 until c.mediaItemCount && toIndex in 0 until c.mediaItemCount) {
            c.moveMediaItem(fromIndex, toIndex)
        }
    }

    private val controllerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            val timelineChanged = events.contains(Player.EVENT_TIMELINE_CHANGED)
            syncFromController(checkQueueItems = timelineChanged)
        }
    }

    private fun syncFromController(checkQueueItems: Boolean = true) {
        val c = controller ?: return
        val count = c.mediaItemCount
        val mustInspect = count != cachedTimelineCount ||
            cachedCatalogVersion != catalogVersion ||
            checkQueueItems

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
        val activeMediaId = c.currentMediaItem?.mediaId?.toLongOrNull()
        val rawIdx = c.currentMediaItemIndex
        val currentIdx = when {
            rawIdx in queueTracks.indices && (activeMediaId == null || queueTracks[rawIdx].id == activeMediaId) -> rawIdx
            activeMediaId != null -> queueTracks.indexOfFirst { it.id == activeMediaId }
            else -> -1
        }
        val currentTrack = currentIdx.takeIf { it >= 0 }?.let { queueTracks[it] }
            ?: activeMediaId?.let { tracksById[it] }

        // Prefer the Track model's known duration so track switches NEVER flash the previous track's duration
        val duration = currentTrack?.durationMs?.takeIf { it > 0L }
            ?: c.duration.takeIf { it > 0L }
            ?: 0L
        // Keep Play/Pause state steady across transient STATE_BUFFERING frames during Next/Prev
        val effectivelyPlaying = c.isPlaying ||
            (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING)
        val now = SystemClock.elapsedRealtime()
        val prevState = _state.value
        val trackChanged = currentTrack?.id != prevState.currentTrack?.id
        val rawPos = c.currentPosition.coerceAtLeast(0L)
        val cleanPos = if (trackChanged && c.playbackState == Player.STATE_BUFFERING && rawPos > 500L) {
            0L
        } else {
            rawPos
        }
        _positionState.value = PlaybackPositionState(
            positionMs = cleanPos,
            updatedAtElapsedMs = now,
            durationMs = duration,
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
    }

    companion object {
        private const val TAG = "PlaybackController"
        private const val POSITION_POLL_MS = 250L
        private const val RESTART_THRESHOLD_MS = 3_000L
    }
}
