package com.namnh.nichee.playback

import com.namnh.nichee.domain.LiveListeningSession
import com.namnh.nichee.domain.PlayCommitEvent
import com.namnh.nichee.domain.PlayHistoryTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Bridges playback transitions, pause/resume events, and the 15-second qualification timer
 * into [PlayHistoryTracker] commits and live listening session updates.
 */
internal class PlaybackHistoryBridge(
    private val scope: CoroutineScope,
    private val nowElapsedMs: () -> Long,
    private val nowWallMs: () -> Long,
    private val onCommitEvent: (PlayCommitEvent) -> Unit,
    private val onLiveSessionChanged: (LiveListeningSession) -> Unit,
) {
    private val tracker = PlayHistoryTracker()
    private var checkpointJob: Job? = null

    fun onTrackTransition(stableKey: String?, durationMs: Long, isCurrentlyPlaying: Boolean, forceReset: Boolean) {
        checkpointJob?.cancel()
        checkpointJob = null
        val nowElapsed = nowElapsedMs()
        val event = tracker.onTrackChanged(
            stableKey = stableKey,
            durationMs = durationMs,
            isCurrentlyPlaying = isCurrentlyPlaying,
            nowElapsedMs = nowElapsed,
            nowWallMs = nowWallMs(),
            forceReset = forceReset,
        )
        if (event != null) {
            onCommitEvent(event)
        }
        onLiveSessionChanged(tracker.liveSessionSnapshot(nowElapsed))
        scheduleCheckpointIfNeeded()
    }

    fun onPlaybackResumed(stableKey: String?, durationMs: Long) {
        val nowElapsed = nowElapsedMs()
        val nowWall = nowWallMs()
        val event = if (tracker.currentStableKey == null && !stableKey.isNullOrBlank()) {
            tracker.onTrackChanged(
                stableKey = stableKey,
                durationMs = durationMs,
                isCurrentlyPlaying = true,
                nowElapsedMs = nowElapsed,
                nowWallMs = nowWall,
            )
        } else {
            tracker.onPlayingStarted(nowElapsed, nowWall)
        }
        if (event != null) {
            onCommitEvent(event)
        }
        onLiveSessionChanged(tracker.liveSessionSnapshot(nowElapsed))
        scheduleCheckpointIfNeeded()
    }

    fun onPlaybackPaused() {
        checkpointJob?.cancel()
        checkpointJob = null
        val nowElapsed = nowElapsedMs()
        val event = tracker.onPlayingPaused(
            nowElapsedMs = nowElapsed,
            nowWallMs = nowWallMs(),
        )
        if (event != null) {
            onCommitEvent(event)
        }
        onLiveSessionChanged(tracker.liveSessionSnapshot(nowElapsed))
    }

    fun cancel() {
        checkpointJob?.cancel()
        checkpointJob = null
    }

    private fun scheduleCheckpointIfNeeded() {
        checkpointJob?.cancel()
        checkpointJob = null
        val remainingMs = tracker.remainingUntilQualificationMs(nowElapsedMs()) ?: return
        checkpointJob = scope.launch {
            if (remainingMs > 0L) {
                delay(remainingMs)
            }
            val nowElapsed = nowElapsedMs()
            val event = tracker.onTimerCheckpoint(
                nowElapsedMs = nowElapsed,
                nowWallMs = nowWallMs(),
            )
            if (event != null) {
                onCommitEvent(event)
            }
            onLiveSessionChanged(tracker.liveSessionSnapshot(nowElapsed))
        }
    }
}
