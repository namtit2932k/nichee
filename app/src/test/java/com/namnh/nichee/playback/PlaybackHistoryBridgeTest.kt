package com.namnh.nichee.playback

import com.namnh.nichee.domain.LiveListeningSession
import com.namnh.nichee.domain.PlayCommitEvent
import com.namnh.nichee.domain.PlayHistoryTracker
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackHistoryBridgeTest {

    @Test
    fun `commits play count automatically at qualification checkpoint while playing`() = runTest {
        val commits = mutableListOf<PlayCommitEvent>()
        var latestLive = LiveListeningSession()
        val bridge = PlaybackHistoryBridge(
            scope = backgroundScope,
            nowElapsedMs = { testScheduler.currentTime },
            nowWallMs = { 1_000_000L + testScheduler.currentTime },
            onCommitEvent = { commits.add(it) },
            onLiveSessionChanged = { latestLive = it },
        )

        bridge.onTrackTransition(
            stableKey = "music/album/01.flac",
            durationMs = 240_000L,
            isCurrentlyPlaying = true,
            forceReset = false,
        )
        assertTrue(commits.isEmpty())
        assertTrue(latestLive.isPlaying)

        // Just before 15s threshold -> no commit yet
        advanceTimeBy(PlayHistoryTracker.DEFAULT_THRESHOLD_MS - 1_000L)
        runCurrent()
        assertTrue(commits.isEmpty())

        // Crossing 15s -> automatic checkpoint emits RecordPlay
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals(1, commits.size)
        val first = commits[0] as PlayCommitEvent.RecordPlay
        assertEquals("music/album/01.flac", first.stableKey)
        assertEquals(PlayHistoryTracker.DEFAULT_THRESHOLD_MS, first.deltaPlayedMs)

        // Pausing after another 5s flushes only AddListeningTime without double-counting plays
        advanceTimeBy(5_000L)
        bridge.onPlaybackPaused()
        assertEquals(2, commits.size)
        val second = commits[1] as PlayCommitEvent.AddListeningTime
        assertEquals("music/album/01.flac", second.stableKey)
        assertEquals(5_000L, second.deltaPlayedMs)
        assertFalse(latestLive.isPlaying)

        bridge.cancel()
    }

    @Test
    fun `pause before threshold cancels checkpoint and resume completes remaining time`() = runTest {
        val commits = mutableListOf<PlayCommitEvent>()
        val bridge = PlaybackHistoryBridge(
            scope = backgroundScope,
            nowElapsedMs = { testScheduler.currentTime },
            nowWallMs = { 2_000_000L + testScheduler.currentTime },
            onCommitEvent = { commits.add(it) },
            onLiveSessionChanged = {},
        )

        bridge.onPlaybackResumed(stableKey = "music/album/02.flac", durationMs = 200_000L)
        advanceTimeBy(8_000L)
        bridge.onPlaybackPaused()

        // Remaining idle for a minute while paused must not fire any checkpoint
        advanceTimeBy(60_000L)
        runCurrent()
        assertTrue(commits.isEmpty())

        // Resuming for the remaining 7s triggers the single RecordPlay commit
        bridge.onPlaybackResumed(stableKey = "music/album/02.flac", durationMs = 200_000L)
        advanceTimeBy(7_000L)
        runCurrent()
        assertEquals(1, commits.size)
        val recorded = commits[0] as PlayCommitEvent.RecordPlay
        assertEquals("music/album/02.flac", recorded.stableKey)
        assertEquals(PlayHistoryTracker.DEFAULT_THRESHOLD_MS, recorded.deltaPlayedMs)

        bridge.cancel()
    }

    @Test
    fun `repeat transition with forceReset counts a fresh play for the same track`() = runTest {
        val commits = mutableListOf<PlayCommitEvent>()
        val bridge = PlaybackHistoryBridge(
            scope = backgroundScope,
            nowElapsedMs = { testScheduler.currentTime },
            nowWallMs = { 3_000_000L + testScheduler.currentTime },
            onCommitEvent = { commits.add(it) },
            onLiveSessionChanged = {},
        )

        bridge.onTrackTransition("music/album/loop.flac", 180_000L, isCurrentlyPlaying = true, forceReset = false)
        advanceTimeBy(PlayHistoryTracker.DEFAULT_THRESHOLD_MS)
        runCurrent()
        assertEquals(1, commits.count { it is PlayCommitEvent.RecordPlay })

        // Repeat One restarts same track -> forceReset qualifies a second play after 15s
        bridge.onTrackTransition("music/album/loop.flac", 180_000L, isCurrentlyPlaying = true, forceReset = true)
        advanceTimeBy(PlayHistoryTracker.DEFAULT_THRESHOLD_MS)
        runCurrent()
        assertEquals(2, commits.count { it is PlayCommitEvent.RecordPlay })

        bridge.cancel()
    }
}
