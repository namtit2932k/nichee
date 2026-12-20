package com.namnh.nichee.domain

sealed interface PlayCommitEvent {
    data class RecordPlay(
        val stableKey: String,
        val playedAtMs: Long,
        val deltaPlayedMs: Long,
    ) : PlayCommitEvent

    data class AddListeningTime(
        val stableKey: String,
        val deltaPlayedMs: Long,
    ) : PlayCommitEvent
}

/**
 * Lightweight live snapshot of uncommitted listening time for the currently active track so
 * the History screen's Listening Time counter ticks in real-time sync with Now Playing.
 */
data class LiveListeningSession(
    val isPlaying: Boolean = false,
    val uncommittedBaseMs: Long = 0L,
    val startedAtElapsedMs: Long = 0L,
) {
    fun currentUncommittedMs(nowElapsedMs: Long): Long {
        val base = uncommittedBaseMs.coerceAtLeast(0L)
        if (!isPlaying) return base
        return base + (nowElapsedMs - startedAtElapsedMs).coerceAtLeast(0L)
    }
}

/**
 * Pure-Kotlin state machine tracking actual elapsed playback time for the active track.
 *
 * Qualification rule: a track is counted as played once real accumulated playback time reaches
 * `min(15 seconds, 50% of track duration)` (with a 1-second floor for ultra-short clips).
 * Seeking through a song does NOT advance elapsed time and therefore never triggers false plays.
 */
class PlayHistoryTracker {

    private var activeStableKey: String? = null
    private var activeDurationMs: Long = 0L
    private var accumulatedPlayedMs: Long = 0L
    private var committedPlayedMs: Long = 0L
    private var playingSinceElapsedMs: Long? = null
    private var hasRecordedPlay: Boolean = false

    val currentStableKey: String?
        get() = activeStableKey

    /**
     * Switches the tracked item (or resets when [forceReset] is true, such as repeat-one restart).
     * Returns any pending listening time commit for the previous track before switching.
     */
    fun onTrackChanged(
        stableKey: String?,
        durationMs: Long,
        isCurrentlyPlaying: Boolean,
        nowElapsedMs: Long,
        nowWallMs: Long,
        forceReset: Boolean = false,
    ): PlayCommitEvent? {
        val normalizedKey = stableKey?.trim()?.takeIf { it.isNotEmpty() }
        if (!forceReset && normalizedKey == activeStableKey) {
            if (durationMs > 0L && activeDurationMs <= 0L) {
                activeDurationMs = durationMs
            }
            return if (isCurrentlyPlaying) {
                onPlayingStarted(nowElapsedMs, nowWallMs)
            } else {
                onPlayingPaused(nowElapsedMs, nowWallMs)
            }
        }

        val previousEvent = flushCurrent(nowElapsedMs, nowWallMs)
        activeStableKey = normalizedKey
        activeDurationMs = durationMs.coerceAtLeast(0L)
        accumulatedPlayedMs = 0L
        committedPlayedMs = 0L
        hasRecordedPlay = false
        playingSinceElapsedMs = if (normalizedKey != null && isCurrentlyPlaying) nowElapsedMs else null
        return previousEvent
    }

    fun onPlayingStarted(nowElapsedMs: Long, nowWallMs: Long): PlayCommitEvent? {
        if (activeStableKey == null) return null
        if (playingSinceElapsedMs == null) {
            playingSinceElapsedMs = nowElapsedMs
        }
        return evaluateQualification(nowElapsedMs, nowWallMs)
    }

    fun onPlayingPaused(nowElapsedMs: Long, nowWallMs: Long): PlayCommitEvent? {
        return flushCurrent(nowElapsedMs, nowWallMs)
    }

    /**
     * Called when the one-shot qualification timer fires while playback is still running.
     */
    fun onTimerCheckpoint(nowElapsedMs: Long, nowWallMs: Long): PlayCommitEvent? {
        if (activeStableKey == null || playingSinceElapsedMs == null) return null
        return evaluateQualification(nowElapsedMs, nowWallMs)
    }

    /**
     * Returns remaining milliseconds until the current track qualifies for a play count, or null
     * if already recorded, paused, or no active track.
     */
    fun remainingUntilQualificationMs(nowElapsedMs: Long): Long? {
        if (activeStableKey == null || hasRecordedPlay || playingSinceElapsedMs == null) return null
        val total = totalAccumulatedMs(nowElapsedMs)
        val threshold = qualificationThresholdMs(activeDurationMs)
        return (threshold - total).coerceAtLeast(0L)
    }

    /**
     * Captures the live uncommitted listening delta for UI synchronization without mutating state.
     */
    fun liveSessionSnapshot(nowElapsedMs: Long): LiveListeningSession {
        if (activeStableKey == null) return LiveListeningSession()
        val isPlaying = playingSinceElapsedMs != null
        val uncommitted = (totalAccumulatedMs(nowElapsedMs) - committedPlayedMs).coerceAtLeast(0L)
        return LiveListeningSession(
            isPlaying = isPlaying,
            uncommittedBaseMs = uncommitted,
            startedAtElapsedMs = if (isPlaying) nowElapsedMs else 0L,
        )
    }

    private fun flushCurrent(nowElapsedMs: Long, nowWallMs: Long): PlayCommitEvent? {
        val key = activeStableKey ?: return null
        settleElapsed(nowElapsedMs)
        playingSinceElapsedMs = null

        val threshold = qualificationThresholdMs(activeDurationMs)
        if (!hasRecordedPlay && accumulatedPlayedMs >= threshold) {
            hasRecordedPlay = true
            val delta = (accumulatedPlayedMs - committedPlayedMs).coerceAtLeast(0L)
            committedPlayedMs = accumulatedPlayedMs
            return PlayCommitEvent.RecordPlay(
                stableKey = key,
                playedAtMs = nowWallMs,
                deltaPlayedMs = delta,
            )
        }
        if (hasRecordedPlay) {
            val extra = (accumulatedPlayedMs - committedPlayedMs).coerceAtLeast(0L)
            if (extra > 0L) {
                committedPlayedMs = accumulatedPlayedMs
                return PlayCommitEvent.AddListeningTime(
                    stableKey = key,
                    deltaPlayedMs = extra,
                )
            }
        }
        return null
    }

    private fun evaluateQualification(nowElapsedMs: Long, nowWallMs: Long): PlayCommitEvent? {
        val key = activeStableKey ?: return null
        if (hasRecordedPlay) return null
        settleElapsed(nowElapsedMs)
        val threshold = qualificationThresholdMs(activeDurationMs)
        if (accumulatedPlayedMs >= threshold) {
            hasRecordedPlay = true
            val delta = (accumulatedPlayedMs - committedPlayedMs).coerceAtLeast(0L)
            committedPlayedMs = accumulatedPlayedMs
            return PlayCommitEvent.RecordPlay(
                stableKey = key,
                playedAtMs = nowWallMs,
                deltaPlayedMs = delta,
            )
        }
        return null
    }

    private fun settleElapsed(nowElapsedMs: Long) {
        val started = playingSinceElapsedMs ?: return
        val delta = (nowElapsedMs - started).coerceAtLeast(0L)
        accumulatedPlayedMs += delta
        playingSinceElapsedMs = nowElapsedMs
    }

    private fun totalAccumulatedMs(nowElapsedMs: Long): Long {
        val started = playingSinceElapsedMs ?: return accumulatedPlayedMs
        return accumulatedPlayedMs + (nowElapsedMs - started).coerceAtLeast(0L)
    }

    companion object {
        const val DEFAULT_THRESHOLD_MS: Long = 15_000L
        const val MIN_THRESHOLD_MS: Long = 1_000L

        fun qualificationThresholdMs(durationMs: Long): Long {
            if (durationMs <= 0L) return DEFAULT_THRESHOLD_MS
            val half = durationMs / 2L
            val floor = minOf(MIN_THRESHOLD_MS, durationMs)
            return minOf(DEFAULT_THRESHOLD_MS, half).coerceAtLeast(floor)
        }
    }
}
