package com.namnh.nichee.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.library.LastPlaybackSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
 * Keeps UI decoupled from ExoPlayer and pushes full queues for gapless playback.
 */
class PlaybackController(
    private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var tracksById: Map<Long, Track> = emptyMap()
    private var cachedQueueIds: List<Long> = emptyList()
    private var cachedQueueTracks: List<Track> = emptyList()
    private var catalogVersion: Long = 0L
    private var cachedCatalogVersion: Long = -1L
    private var hasRestoredSession = false

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    // High-frequency position stream isolated from PlaybackUiState so 250ms ticks NEVER trigger
    // full-app recompositions across Library, NowPlaying, or cover-art pager animations.
    private val _positionState = MutableStateFlow(PlaybackPositionState())
    val positionState: StateFlow<PlaybackPositionState> = _positionState.asStateFlow()

    init {
        connect()
        observeDiagnostics()
        startPositionTicker()
    }

    private fun connect() {
        scope.launch {
            try {
                val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                val mediaController = MediaController.Builder(context, token).buildAsync().await()
                controller = mediaController
                mediaController.addListener(controllerListener)
                syncFromController()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to connect MediaController", e)
            }
        }
    }

    private fun observeDiagnostics() {
        scope.launch {
            PlaybackDiagnosticsStore.audioOutputInfo.collect { info ->
                _state.update { it.copy(audioOutputInfo = info) }
            }
        }
    }

    private fun startPositionTicker() {
        scope.launch {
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

    fun updateTrackCatalog(tracks: List<Track>) {
        tracksById = tracks.associateBy { it.id }
        catalogVersion++
        syncFromController()
    }

    fun restoreLastSessionIfEmpty(snapshot: LastPlaybackSnapshot, tracks: List<Track>) {
        if (hasRestoredSession || tracks.isEmpty() || snapshot.queueTrackIds.isEmpty()) return
        val c = controller ?: return
        if (c.mediaItemCount > 0) {
            hasRestoredSession = true
            return
        }
        tracksById = tracks.associateBy { it.id }
        val resolvedQueue = snapshot.queueTrackIds.mapNotNull { tracksById[it] }
        if (resolvedQueue.isEmpty()) return

        hasRestoredSession = true
        val safeIndex = snapshot.currentIndex.coerceIn(0, resolvedQueue.lastIndex)
        c.shuffleModeEnabled = snapshot.shuffleEnabled
        c.repeatMode = snapshot.repeatMode
        c.setMediaItems(resolvedQueue.map { it.toMediaItem() }, safeIndex, snapshot.positionMs.coerceAtLeast(0L))
        c.prepare()
        // Never auto-start playback on app relaunch; leave ready to resume.
        c.pause()
        syncFromController()
    }

    fun playQueue(
        tracks: List<Track>,
        startIndex: Int = 0,
        shuffle: Boolean = false,
    ) {
        if (tracks.isEmpty()) return
        val c = controller ?: return
        val mutableMap = tracksById.toMutableMap()
        tracks.forEach { mutableMap[it.id] = it }
        tracksById = mutableMap
        catalogVersion++

        val safeIndex = if (shuffle) tracks.indices.random() else startIndex.coerceIn(0, tracks.lastIndex)
        c.shuffleModeEnabled = shuffle
        c.setMediaItems(tracks.map { it.toMediaItem() }, safeIndex, 0L)
        c.prepare()
        c.play()
        hasRestoredSession = true
        syncFromController()
    }

    fun togglePlayPause() {
        val c = controller ?: return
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
            c.seekTo(0L)
        } else if (c.hasPreviousMediaItem()) {
            c.seekToPreviousMediaItem()
        } else {
            c.seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
        syncFromController()
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncFromController()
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
            syncFromController()
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val c = controller ?: return
        if (fromIndex in 0 until c.mediaItemCount && toIndex in 0 until c.mediaItemCount) {
            c.moveMediaItem(fromIndex, toIndex)
            syncFromController()
        }
    }

    private val controllerListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            syncFromController()
        }
    }

    private fun syncFromController() {
        val c = controller ?: return
        val count = c.mediaItemCount
        val queueChanged = count != cachedQueueIds.size ||
            cachedCatalogVersion != catalogVersion ||
            (0 until count).any { idx ->
                c.getMediaItemAt(idx).mediaId.toLongOrNull() != cachedQueueIds.getOrNull(idx)
            }
        val queueTracks = if (queueChanged) {
            val ids = ArrayList<Long>(count)
            val resolved = ArrayList<Track>(count)
            for (idx in 0 until count) {
                val id = c.getMediaItemAt(idx).mediaId.toLongOrNull() ?: continue
                val track = tracksById[id] ?: continue
                ids.add(id)
                resolved.add(track)
            }
            cachedQueueIds = ids
            cachedQueueTracks = resolved
            cachedCatalogVersion = catalogVersion
            resolved
        } else {
            cachedQueueTracks
        }

        val currentIdx = c.currentMediaItemIndex.takeIf { it in queueTracks.indices } ?: -1
        val currentTrack = currentIdx.takeIf { it >= 0 }?.let { queueTracks[it] }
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
            // Keep positionMs stable inside PlaybackUiState unless track/state actually changed
            // so routine controller callbacks never trigger needless root recompositions.
            prev.copy(
                isConnected = true,
                isPlaying = effectivelyPlaying,
                currentTrack = currentTrack,
                queue = queueTracks,
                currentIndex = currentIdx,
                positionMs = if (trackChanged || !effectivelyPlaying) cleanPos else prev.positionMs,
                positionUpdatedAtElapsedMs = if (trackChanged || !effectivelyPlaying) now else prev.positionUpdatedAtElapsedMs,
                durationMs = duration,
                shuffleEnabled = c.shuffleModeEnabled,
                repeatMode = c.repeatMode,
            )
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val extras = Bundle().apply {
            replayGainTrackDb?.let { putFloat(PlaybackService.EXTRA_RG_TRACK_GAIN, it) }
            replayGainAlbumDb?.let { putFloat(PlaybackService.EXTRA_RG_ALBUM_GAIN, it) }
            replayGainTrackPeak?.let { putFloat(PlaybackService.EXTRA_RG_TRACK_PEAK, it) }
            replayGainAlbumPeak?.let { putFloat(PlaybackService.EXTRA_RG_ALBUM_PEAK, it) }
            putInt(PlaybackService.EXTRA_SAMPLE_RATE, sampleRateHz)
            putInt(PlaybackService.EXTRA_BIT_DEPTH, bitDepth)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(effectiveArtist)
            .setAlbumTitle(album)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(contentUri))
            .setMediaMetadata(metadata)
            .build()
    }

    companion object {
        private const val TAG = "PlaybackController"
        private const val POSITION_POLL_MS = 250L
        private const val RESTART_THRESHOLD_MS = 3_000L
    }
}
