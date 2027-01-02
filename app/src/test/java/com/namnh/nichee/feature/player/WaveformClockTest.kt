package com.namnh.nichee.feature.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformClockTest {

    @Test
    fun monotonicForwardGlideUnderPeriodicIpcJitter() {
        var pos = 10_000.0
        val duration = 180_000L
        val frameDeltaMs = 8.333 // 120Hz frame interval

        // Simulate 120 frames (~1 second) where periodic 250ms IPC reports jitter +/- 60ms
        for (frame in 1..120) {
            val trueTime = 10_000L + (frame * frameDeltaMs).toLong()
            val jitter = if ((frame / 30) % 2 == 0) -45L else 50L
            val next = advanceSmoothPlaybackPositionMs(
                currentPosMs = pos,
                dtMs = frameDeltaMs,
                reportedPosMs = trueTime + jitter,
                reportedAtElapsedMs = 1_000L,
                nowElapsedMs = 1_000L,
                durationMs = duration,
                isPlaying = true,
            )
            assertTrue("Clock must never step backwards during jitter: prev=$pos next=$next", next > pos)
            val delta = next - pos
            assertTrue("Per-frame step must remain bounded near frameDeltaMs: delta=$delta", delta in 7.5..9.2)
            pos = next
        }
    }

    @Test
    fun hardResyncSnapsImmediatelyOnExplicitSeek() {
        val next = advanceSmoothPlaybackPositionMs(
            currentPosMs = 12_000.0,
            dtMs = 8.333,
            reportedPosMs = 65_000L,
            reportedAtElapsedMs = 5_000L,
            nowElapsedMs = 5_020L,
            durationMs = 180_000L,
            isPlaying = true,
        )
        assertEquals(65_020.0, next, 0.01)
    }

    @Test
    fun pausedPlaybackUsesExactReportedPosition() {
        val next = advanceSmoothPlaybackPositionMs(
            currentPosMs = 12_345.0,
            dtMs = 16.667,
            reportedPosMs = 12_100L,
            reportedAtElapsedMs = 5_000L,
            nowElapsedMs = 5_500L,
            durationMs = 180_000L,
            isPlaying = false,
        )
        assertEquals(12_100.0, next, 0.01)
    }

    @Test
    fun startupWarmupLagNearZeroDoesNotSnapPlayheadBackward() {
        // Track just started: visual clock glided to 420ms while AudioTrack still reports 0ms
        val next = advanceSmoothPlaybackPositionMs(
            currentPosMs = 420.0,
            dtMs = 8.333,
            reportedPosMs = 0L,
            reportedAtElapsedMs = 1_000L,
            nowElapsedMs = 1_000L,
            durationMs = 180_000L,
            isPlaying = true,
        )
        assertTrue("Startup warm-up lag must not snap backward to 0ms: got $next", next > 420.0)
    }

    @Test
    fun genuineSeekToZeroAfterStartupGuardStillSnapsImmediately() {
        // Past the 700ms startup guard, an explicit seek to 0ms snaps immediately
        val next = advanceSmoothPlaybackPositionMs(
            currentPosMs = 2_500.0,
            dtMs = 8.333,
            reportedPosMs = 0L,
            reportedAtElapsedMs = 5_000L,
            nowElapsedMs = 5_000L,
            durationMs = 180_000L,
            isPlaying = true,
        )
        assertEquals(0.0, next, 0.01)
    }
}
