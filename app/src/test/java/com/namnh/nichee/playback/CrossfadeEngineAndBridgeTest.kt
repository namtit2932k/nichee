package com.namnh.nichee.playback

import androidx.media3.common.MediaItem
import com.namnh.nichee.domain.CrossfadeEngine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CrossfadeEngineAndBridgeTest {

    @Test
    fun `clampSeconds and effectiveCrossfadeMs handle short tracks and bounds`() {
        assertEquals(0, CrossfadeEngine.clampSeconds(-3))
        assertEquals(0, CrossfadeEngine.clampSeconds(0))
        assertEquals(5, CrossfadeEngine.clampSeconds(5))
        assertEquals(8, CrossfadeEngine.clampSeconds(20))

        // Disabled or < 6s tracks produce 0ms crossfade
        assertEquals(0L, CrossfadeEngine.effectiveCrossfadeMs(0, 180_000L))
        assertEquals(0L, CrossfadeEngine.effectiveCrossfadeMs(4, 5_999L))

        // 12s interlude caps 6s requested crossfade to 1/3 (4s)
        assertEquals(4_000L, CrossfadeEngine.effectiveCrossfadeMs(6, 12_000L))

        // Normal 3-minute track uses full requested duration
        assertEquals(6_000L, CrossfadeEngine.effectiveCrossfadeMs(6, 180_000L))
    }

    @Test
    fun `equalPowerGains preserves constant power across transition`() {
        val (startOut, startIn) = CrossfadeEngine.equalPowerGains(0f)
        assertEquals(1f, startOut, 0.001f)
        assertEquals(0f, startIn, 0.001f)

        val (midOut, midIn) = CrossfadeEngine.equalPowerGains(0.5f)
        val midPower = midOut * midOut + midIn * midIn
        assertEquals(1f, midPower, 0.001f)
        assertEquals(0.7071f, midOut, 0.005f)
        assertEquals(0.7071f, midIn, 0.005f)

        val (endOut, endIn) = CrossfadeEngine.equalPowerGains(1f)
        assertEquals(0f, endOut, 0.001f)
        assertEquals(1f, endIn, 0.001f)
    }

    @Test
    fun `computeDelayUntilPrepareMs returns expected trigger offset or null near track end`() {
        assertNull(
            CrossfadeEngine.computeDelayUntilPrepareMs(
                positionMs = 179_600L,
                durationMs = 180_000L,
                crossfadeMs = 4_000L,
            ),
        )
        assertEquals(
            5_650L,
            CrossfadeEngine.computeDelayUntilPrepareMs(
                positionMs = 10_000L,
                durationMs = 20_000L,
                crossfadeMs = 4_000L,
            ),
        )
        assertEquals(
            0L,
            CrossfadeEngine.computeDelayUntilPrepareMs(
                positionMs = 17_000L,
                durationMs = 20_000L,
                crossfadeMs = 4_000L,
            ),
        )
    }

    @Test
    fun `bridge pre-rolls fade-out deck, advances track, ramps equal-power volumes, and releases deck`() = runTest {
        val trackA = MediaItem.Builder().setMediaId("1").build()
        val trackB = MediaItem.Builder().setMediaId("2").build()
        val durationMs = 20_000L
        var trackStartVirtualMs = 0L
        var currentIndex = 0
        var playing = true
        val decks = mutableListOf<FakeCrossfadeDeck>()
        val incomingMultipliers = mutableListOf<Float>()

        lateinit var bridge: PlaybackCrossfadeBridge
        bridge = PlaybackCrossfadeBridge(
            scope = this,
            isOriginalQualityBypassActive = { false },
            isEndOfTrackSleepTimerActive = { false },
            isPlaying = { playing },
            hasNextTrack = { currentIndex == 0 },
            isRepeatOne = { false },
            currentMediaItem = { if (currentIndex == 0) trackA else trackB },
            currentPositionMs = { (testScheduler.currentTime - trackStartVirtualMs).coerceAtLeast(0L) },
            currentDurationMs = { durationMs },
            currentBaseVolume = { 0.8f },
            onAdvanceToNextTrack = {
                currentIndex = 1
                trackStartVirtualMs = testScheduler.currentTime
                bridge.onTrackTransition()
            },
            onIncomingMultiplierChanged = { incomingMultipliers.add(bridge.incomingFadeMultiplier) },
            createFadeOutDeck = { FakeCrossfadeDeck().also { decks.add(it) } },
        )

        bridge.updateConfiguredSeconds(4)
        // Before 15_650ms (20s - 4s - 350ms), no fade-out deck should be allocated yet.
        advanceTimeBy(15_000L)
        runCurrent()
        assertTrue(decks.isEmpty())
        assertEquals(0, currentIndex)

        // Advance past trigger and full 4s crossfade window
        advanceTimeBy(6_000L)
        runCurrent()

        assertEquals(1, decks.size)
        val deck = decks.single()
        assertTrue(deck.prepared)
        assertTrue(deck.played)
        assertTrue(deck.released)
        assertEquals(1, currentIndex)
        assertTrue("Expected outgoing volume ramp down", deck.volumes.size > 10)
        assertTrue("Outgoing volume should drop near 0", deck.volumes.last() < 0.05f)
        assertTrue("Incoming multiplier should ramp from near 0 to 1", incomingMultipliers.first() < 0.05f)
        assertEquals(1f, bridge.incomingFadeMultiplier, 0.001f)

        bridge.release()
    }

    @Test
    fun `bridge immediately cancels crossfade and restores full volume when USB DAC original quality activates`() =
        runTest {
            val trackA = MediaItem.Builder().setMediaId("1").build()
            var bypassed = false
            val decks = mutableListOf<FakeCrossfadeDeck>()
            var advancedCount = 0

            val bridge = PlaybackCrossfadeBridge(
                scope = this,
                isOriginalQualityBypassActive = { bypassed },
                isEndOfTrackSleepTimerActive = { false },
                isPlaying = { true },
                hasNextTrack = { true },
                isRepeatOne = { false },
                currentMediaItem = { trackA },
                currentPositionMs = { testScheduler.currentTime },
                currentDurationMs = { 20_000L },
                currentBaseVolume = { 1f },
                onAdvanceToNextTrack = { advancedCount++ },
                onIncomingMultiplierChanged = {},
                createFadeOutDeck = { FakeCrossfadeDeck().also { decks.add(it) } },
            )

            bridge.updateConfiguredSeconds(4)
            // Enter mid-crossfade (trigger at 16s, check at 17s)
            advanceTimeBy(17_000L)
            runCurrent()
            assertEquals(1, decks.size)
            assertFalse(decks.single().released)
            assertTrue(bridge.incomingFadeMultiplier < 0.9f)

            // USB-C DAC original quality engages mid-crossfade -> instant bypass
            bypassed = true
            bridge.onOriginalQualityBypassChanged(true)
            runCurrent()

            assertTrue(decks.single().released)
            assertEquals(1f, bridge.incomingFadeMultiplier, 0.001f)
            assertEquals(1, advancedCount)
            bridge.release()
        }

    @Test
    fun `bridge skips crossfade when Repeat One or EndOfTrack sleep timer is active`() = runTest {
        val trackA = MediaItem.Builder().setMediaId("1").build()
        var repeatOne = true
        var endOfTrackTimer = false
        var advancedCount = 0
        val decks = mutableListOf<FakeCrossfadeDeck>()

        val bridge = PlaybackCrossfadeBridge(
            scope = this,
            isOriginalQualityBypassActive = { false },
            isEndOfTrackSleepTimerActive = { endOfTrackTimer },
            isPlaying = { true },
            hasNextTrack = { true },
            isRepeatOne = { repeatOne },
            currentMediaItem = { trackA },
            currentPositionMs = { testScheduler.currentTime },
            currentDurationMs = { 20_000L },
            currentBaseVolume = { 1f },
            onAdvanceToNextTrack = { advancedCount++ },
            onIncomingMultiplierChanged = {},
            createFadeOutDeck = { FakeCrossfadeDeck().also { decks.add(it) } },
        )

        bridge.updateConfiguredSeconds(4)
        advanceTimeBy(20_000L)
        runCurrent()
        assertEquals(0, advancedCount)
        assertTrue(decks.isEmpty())

        // Disable Repeat One, enable EndOfTrack Sleep Timer -> still must not crossfade
        repeatOne = false
        endOfTrackTimer = true
        bridge.rescheduleIfEligible()
        advanceTimeBy(20_000L)
        runCurrent()
        assertEquals(0, advancedCount)
        assertTrue(decks.isEmpty())

        bridge.release()
    }

    private class FakeCrossfadeDeck : CrossfadeDeckHandle {
        var prepared = false
        var played = false
        var released = false
        val volumes = mutableListOf<Float>()

        override fun prepareAt(item: MediaItem, positionMs: Long, initialVolume: Float) {
            prepared = true
            volumes.add(initialVolume)
        }

        override fun isReady(): Boolean = prepared

        override fun play() {
            played = true
        }

        override fun setVolume(volume: Float) {
            volumes.add(volume)
        }

        override fun release() {
            released = true
        }
    }
}
