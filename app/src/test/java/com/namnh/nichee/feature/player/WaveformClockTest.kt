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
            isExplicitSeek = true,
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
    fun crossfadeAudioTrackPrimingLagAtTwoSecondsNeverSnapsBackward() {
        // Reproduces exact crossfade startup lag: visual clock at 2.125s while AudioTrack's first
        // calibrated report arrives 425ms behind (1.700s). Must keep moving strictly forward and
        // smoothly phase-lock instead of flipping "0:02" back to "0:01".
        var pos = 2_125.0
        val frameDeltaMs = 8.333
        val audioOffsetMs = -425.0

        for (frame in 1..300) {
            val wallElapsedMs = (frame * frameDeltaMs).toLong()
            val realAudioPosMs = (2_125.0 + audioOffsetMs + wallElapsedMs).toLong()
            val next = advanceSmoothPlaybackPositionMs(
                currentPosMs = pos,
                dtMs = frameDeltaMs,
                reportedPosMs = realAudioPosMs,
                reportedAtElapsedMs = 10_000L + wallElapsedMs,
                nowElapsedMs = 10_000L + wallElapsedMs,
                durationMs = 180_000L,
                isPlaying = true,
                isExplicitSeek = false,
            )
            assertTrue("Clock must never jump backward on AudioTrack lag: prev=$pos next=$next", next > pos)
            pos = next
        }
        // After ~2.5s of smooth monotonic trim, visual clock should be tightly phase-locked (< 20ms error)
        val finalRealAudio = 2_125.0 + audioOffsetMs + (300 * frameDeltaMs)
        val finalDiff = kotlin.math.abs(pos - finalRealAudio)
        assertTrue("Expected smooth convergence within 20ms, got diff=$finalDiff", finalDiff < 20.0)
    }

    @Test
    fun explicitSeekToZeroSnapsImmediately() {
        val next = advanceSmoothPlaybackPositionMs(
            currentPosMs = 2_500.0,
            dtMs = 8.333,
            reportedPosMs = 0L,
            reportedAtElapsedMs = 5_000L,
            nowElapsedMs = 5_000L,
            durationMs = 180_000L,
            isPlaying = true,
            isExplicitSeek = true,
        )
        assertEquals(0.0, next, 0.01)
    }
}
