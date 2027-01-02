package com.namnh.nichee.playback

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
        assertEquals(1, CrossfadeEngine.clampEnabledSeconds(0))
        assertEquals(8, CrossfadeEngine.clampEnabledSeconds(12))

        // Disabled or < 6s tracks produce 0ms crossfade
        assertEquals(0L, CrossfadeEngine.effectiveCrossfadeMs(0, 180_000L))
        assertEquals(0L, CrossfadeEngine.effectiveCrossfadeMs(4, 5_999L))

        // 12s interlude caps 6s requested crossfade to 1/3 (4s)
        assertEquals(4_000L, CrossfadeEngine.effectiveCrossfadeMs(6, 12_000L))

        // Normal 3-minute track uses full requested duration
        assertEquals(6_000L, CrossfadeEngine.effectiveCrossfadeMs(6, 180_000L))
    }

    @Test
    fun `equalPowerGains uses smoothstep curve with constant loudness and gentle entry-exit`() {
        val (startOut, startIn) = CrossfadeEngine.equalPowerGains(0f)
        assertEquals(1f, startOut, 0.001f)
        assertEquals(0f, startIn, 0.001f)

        // Smoothstep eases gently out of 0 (much softer than linear/raw quarter-sine at 10%)
        val (earlyOut, earlyIn) = CrossfadeEngine.equalPowerGains(0.1f)
        assertTrue("Incoming gain at 10% should bloom gently (< 0.06)", earlyIn < 0.06f)
        assertEquals(1f, earlyOut * earlyOut + earlyIn * earlyIn, 0.001f)

        val (midOut, midIn) = CrossfadeEngine.equalPowerGains(0.5f)
        assertEquals(1f, midOut * midOut + midIn * midIn, 0.001f)
        assertEquals(0.7071f, midOut, 0.005f)
        assertEquals(0.7071f, midIn, 0.005f)

        val (lateOut, lateIn) = CrossfadeEngine.equalPowerGains(0.9f)
        assertTrue("Outgoing gain at 90% should taper gently (< 0.06)", lateOut < 0.06f)
        assertEquals(1f, lateOut * lateOut + lateIn * lateIn, 0.001f)

        val (endOut, endIn) = CrossfadeEngine.equalPowerGains(1f)
        assertEquals(0f, endOut, 0.001f)
        assertEquals(1f, endIn, 0.001f)
    }

    @Test
    fun `computeDelayUntilPrepareMs returns expected pre-roll trigger offset or null near end`() {
        assertNull(
            CrossfadeEngine.computeDelayUntilPrepareMs(
                positionMs = 179_600L,
                durationMs = 180_000L,
                crossfadeMs = 4_000L,
            ),
        )
        assertEquals(
            5_100L,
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
    fun `bridge pre-rolls next deck, promotes on trigger, ramps smoothly at 50Hz, and releases outgoing deck`() =
        runTest {
            val durationMs = 20_000L
            var trackStartVirtualMs = 0L
            var currentIndex = 0
            val preparedDecks = mutableListOf<FakeIncomingDeck>()
            val outgoingDecks = mutableListOf<FakeOutgoingDeck>()
            val incomingMultipliers = mutableListOf<Float>()

            lateinit var bridge: PlaybackCrossfadeBridge
            bridge = PlaybackCrossfadeBridge(
                scope = this,
                nowElapsedMs = { testScheduler.currentTime },
                isOriginalQualityBypassActive = { false },
                isEndOfTrackSleepTimerActive = { false },
                isPlaying = { true },
                isPlayWhenReady = { true },
                hasNextTrack = { currentIndex == 0 },
                isRepeatOne = { false },
                currentPositionMs = { (testScheduler.currentTime - trackStartVirtualMs).coerceAtLeast(0L) },
                currentDurationMs = { durationMs },
                currentBaseVolume = { 0.8f },
                prepareIncomingDeck = { FakeIncomingDeck(ready = true).also { preparedDecks.add(it) } },
                promoteIncomingDeck = {
                    currentIndex = 1
                    trackStartVirtualMs = testScheduler.currentTime
                    FakeOutgoingDeck().also { outgoingDecks.add(it) }
                },
                onIncomingMultiplierChanged = { incomingMultipliers.add(bridge.incomingFadeMultiplier) },
            )

            bridge.updateConfiguredSeconds(4)
            // Before 15_100ms (20s - 4s - 900ms), no incoming deck should be allocated yet.
            advanceTimeBy(15_000L)
            runCurrent()
            assertTrue(preparedDecks.isEmpty())
            assertEquals(0, currentIndex)

            // At 15_500ms, deck is pre-rolled silently waiting for trigger at 16_000ms.
            advanceTimeBy(500L)
            runCurrent()
            assertEquals(1, preparedDecks.size)
            assertEquals(0, currentIndex)
            assertTrue(outgoingDecks.isEmpty())

            // At 18_000ms (midpoint of 4s crossfade), Track B is promoted & both decks are blending!
            advanceTimeBy(2_500L)
            runCurrent()
            assertEquals(1, currentIndex)
            assertEquals(1, outgoingDecks.size)
            assertFalse(outgoingDecks.single().released)
            assertTrue("Midpoint incoming multiplier should be ~0.707", bridge.incomingFadeMultiplier in 0.65f..0.76f)

            // Complete the full 4s crossfade window
            advanceTimeBy(2_500L)
            runCurrent()
            val outgoing = outgoingDecks.single()
            assertTrue(outgoing.released)
            assertTrue("Expected ~200 smooth 20ms steps", outgoing.volumes.size >= 150)
            assertEquals(0f, outgoing.volumes.last(), 0.001f)
            assertEquals(0f, incomingMultipliers.first(), 0.001f)
            assertEquals(1f, bridge.incomingFadeMultiplier, 0.001f)

            bridge.release()
        }

    @Test
    fun `bridge tolerates transient startup isPlaying=false while playWhenReady=true, but aborts on real pause`() =
        runTest {
            var playWhenReady = true
            var isPlaying = true
            val outgoingDecks = mutableListOf<FakeOutgoingDeck>()

            val bridge = PlaybackCrossfadeBridge(
                scope = this,
                nowElapsedMs = { testScheduler.currentTime },
                isOriginalQualityBypassActive = { false },
                isEndOfTrackSleepTimerActive = { false },
                isPlaying = { isPlaying },
                isPlayWhenReady = { playWhenReady },
                hasNextTrack = { true },
                isRepeatOne = { false },
                currentPositionMs = { testScheduler.currentTime },
                currentDurationMs = { 20_000L },
                currentBaseVolume = { 1f },
                prepareIncomingDeck = { FakeIncomingDeck(ready = true) },
                promoteIncomingDeck = { FakeOutgoingDeck().also { outgoingDecks.add(it) } },
                onIncomingMultiplierChanged = {},
            )

            bridge.updateConfiguredSeconds(4)
            advanceTimeBy(17_000L)
            runCurrent()
            assertEquals(1, outgoingDecks.size)
            assertFalse(outgoingDecks.single().released)

            // Momentary AudioTrack startup blip (isPlaying=false, playWhenReady=true) must NOT cancel fade
            isPlaying = false
            bridge.onPlaybackPaused()
            runCurrent()
            assertFalse(outgoingDecks.single().released)

            // Genuine user pause (playWhenReady=false) MUST immediately cancel & release outgoing deck
            playWhenReady = false
            bridge.onPlaybackPaused()
            runCurrent()
            assertTrue(outgoingDecks.single().released)
            assertEquals(1f, bridge.incomingFadeMultiplier, 0.001f)

            bridge.release()
        }

    @Test
    fun `bridge immediately cancels crossfade when USB DAC original quality activates mid-fade`() = runTest {
        var bypassed = false
        val outgoingDecks = mutableListOf<FakeOutgoingDeck>()

        val bridge = PlaybackCrossfadeBridge(
            scope = this,
            nowElapsedMs = { testScheduler.currentTime },
            isOriginalQualityBypassActive = { bypassed },
            isEndOfTrackSleepTimerActive = { false },
            isPlaying = { true },
            isPlayWhenReady = { true },
            hasNextTrack = { true },
            isRepeatOne = { false },
            currentPositionMs = { testScheduler.currentTime },
            currentDurationMs = { 20_000L },
            currentBaseVolume = { 1f },
            prepareIncomingDeck = { FakeIncomingDeck(ready = true) },
            promoteIncomingDeck = { FakeOutgoingDeck().also { outgoingDecks.add(it) } },
            onIncomingMultiplierChanged = {},
        )

        bridge.updateConfiguredSeconds(4)
        advanceTimeBy(17_000L)
        runCurrent()
        assertEquals(1, outgoingDecks.size)
        assertFalse(outgoingDecks.single().released)
        assertTrue(bridge.incomingFadeMultiplier < 0.9f)

        bypassed = true
        bridge.onOriginalQualityBypassChanged(true)
        runCurrent()

        assertTrue(outgoingDecks.single().released)
        assertEquals(1f, bridge.incomingFadeMultiplier, 0.001f)
        bridge.release()
    }

    @Test
    fun `bridge skips crossfade when Repeat One or EndOfTrack sleep timer is active`() = runTest {
        var repeatOne = true
        var endOfTrackTimer = false
        val preparedDecks = mutableListOf<FakeIncomingDeck>()

        val bridge = PlaybackCrossfadeBridge(
            scope = this,
            nowElapsedMs = { testScheduler.currentTime },
            isOriginalQualityBypassActive = { false },
            isEndOfTrackSleepTimerActive = { endOfTrackTimer },
            isPlaying = { true },
            isPlayWhenReady = { true },
            hasNextTrack = { true },
            isRepeatOne = { repeatOne },
            currentPositionMs = { testScheduler.currentTime },
            currentDurationMs = { 20_000L },
            currentBaseVolume = { 1f },
            prepareIncomingDeck = { FakeIncomingDeck(ready = true).also { preparedDecks.add(it) } },
            promoteIncomingDeck = { FakeOutgoingDeck() },
            onIncomingMultiplierChanged = {},
        )

        bridge.updateConfiguredSeconds(4)
        advanceTimeBy(20_000L)
        runCurrent()
        assertTrue(preparedDecks.isEmpty())

        repeatOne = false
        endOfTrackTimer = true
        bridge.rescheduleIfEligible()
        advanceTimeBy(20_000L)
        runCurrent()
        assertTrue(preparedDecks.isEmpty())

        bridge.release()
    }

    private class FakeIncomingDeck(private val ready: Boolean) : IncomingCrossfadeDeckHandle {
        var released = false
        override fun isReady(): Boolean = ready
        override fun release() {
            released = true
        }
    }

    private class FakeOutgoingDeck : OutgoingCrossfadeDeckHandle {
        var released = false
        val volumes = mutableListOf<Float>()
        override fun setVolume(volume: Float) {
            volumes.add(volume)
        }

        override fun release() {
            released = true
        }
    }
}
