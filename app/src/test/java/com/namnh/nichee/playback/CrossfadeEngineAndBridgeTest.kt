package com.namnh.nichee.playback

import androidx.media3.common.Player
import com.namnh.nichee.core.ui.selectDisplayedIndices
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

        // Short incoming interlude (< 6s) bypasses crossfade; 12s incoming track caps to 1/3 (4s)
        assertEquals(0L, CrossfadeEngine.effectiveCrossfadeMs(6, 180_000L, nextTrackDurationMs = 5_000L))
        assertEquals(4_000L, CrossfadeEngine.effectiveCrossfadeMs(6, 180_000L, nextTrackDurationMs = 12_000L))
    }

    @Test
    fun `equalPowerGains uses asymmetric perceptual curve so incoming track never overpowers outgoing outro`() {
        val (startOut, startIn) = CrossfadeEngine.equalPowerGains(0f)
        assertEquals(1f, startOut, 0.001f)
        assertEquals(0f, startIn, 0.001f)

        // At 25%, incoming track whispers softly (~-20 dB) under outgoing track
        val (qOut, qIn) = CrossfadeEngine.equalPowerGains(0.25f)
        assertTrue("Expected soft incoming entry at 25% (<= 0.12), got $qIn", qIn <= 0.12f)
        assertTrue("Expected outgoing still warm at 25% (>= 0.85), got $qOut", qOut >= 0.85f)

        // At 50%, outgoing (~-4.8 dB) stays slightly above incoming (~-7.2 dB)
        val (midOut, midIn) = CrossfadeEngine.equalPowerGains(0.5f)
        assertTrue("Expected midOut in 0.54..0.60, got $midOut", midOut in 0.54f..0.60f)
        assertTrue("Expected midIn in 0.40..0.47, got $midIn", midIn in 0.40f..0.47f)
        assertTrue("Incoming track must stay gentler than outgoing at midpoint", midIn < midOut)

        val (endOut, endIn) = CrossfadeEngine.equalPowerGains(1f)
        assertEquals(0f, endOut, 0.001f)
        assertEquals(1f, endIn, 0.001f)
    }

    @Test
    fun `audio-thread LUT gains match exact perceptual curve within 0_0005 and stay monotonic`() {
        var prevOut = 1.0
        var prevIn = 0.0
        for (step in 0..100) {
            val p = step / 100.0
            val outLut = CrossfadeEngine.fadeOutGain(p)
            val inLut = CrossfadeEngine.fadeInGain(p)
            val expectedOut = Math.pow(kotlin.math.cos(p * (Math.PI / 2.0)), 1.6)
            val expectedIn = Math.pow(kotlin.math.sin(p * (Math.PI / 2.0)), 2.4)
            assertEquals("fadeOut LUT mismatch at p=$p", expectedOut, outLut, 0.0005)
            assertEquals("fadeIn LUT mismatch at p=$p", expectedIn, inLut, 0.0005)
            assertTrue("fadeOut must decrease monotonically at p=$p", outLut <= prevOut + 1e-9)
            assertTrue("fadeIn must increase monotonically at p=$p", inLut >= prevIn - 1e-9)
            prevOut = outLut
            prevIn = inLut
        }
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
            4_800L,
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
    fun `bridge pre-rolls next deck, promotes with fade duration, waits drain margin, and releases cleanly`() =
        runTest {
            val durationMs = 20_000L
            var trackStartVirtualMs = 0L
            var currentIndex = 0
            var resetCalls = 0
            val preparedDecks = mutableListOf<FakeIncomingDeck>()
            val outgoingDecks = mutableListOf<FakeOutgoingDeck>()
            val fadeDurationsPassed = mutableListOf<Long>()

            val bridge = PlaybackCrossfadeBridge(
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
                prepareIncomingDeck = { FakeIncomingDeck(ready = true).also { preparedDecks.add(it) } },
                promoteIncomingDeck = { _, fadeMs ->
                    fadeDurationsPassed.add(fadeMs)
                    currentIndex = 1
                    trackStartVirtualMs = testScheduler.currentTime
                    FakeOutgoingDeck().also { outgoingDecks.add(it) }
                },
                onResetIncomingRamp = { resetCalls++ },
            )

            bridge.updateConfiguredSeconds(4)
            advanceTimeBy(14_700L)
            runCurrent()
            assertTrue(preparedDecks.isEmpty())
            assertEquals(0, currentIndex)

            // At 15_200ms (past 14_800ms pre-roll), deck is pre-rolled silently waiting for trigger at 16_000ms.
            advanceTimeBy(500L)
            runCurrent()
            assertEquals(1, preparedDecks.size)
            assertEquals(0, currentIndex)
            assertTrue(outgoingDecks.isEmpty())

            // At 18_000ms (midpoint of 4s blend), Track B is promoted & outgoing deck stays alive for tail
            advanceTimeBy(2_800L)
            runCurrent()
            assertEquals(1, currentIndex)
            assertEquals(1, outgoingDecks.size)
            assertEquals(4_000L, fadeDurationsPassed.single())
            assertFalse(outgoingDecks.single().released)

            // Complete the full 4s crossfade + AudioTrack drain margin
            advanceTimeBy(2_500L)
            runCurrent()
            val outgoing = outgoingDecks.single()
            assertTrue(outgoing.released)
            assertFalse(outgoing.abortedEarly)
            assertEquals(0, resetCalls)

            bridge.release()
        }

    @Test
    fun `bridge tolerates transient startup isPlaying=false while playWhenReady=true, but aborts on real pause`() =
        runTest {
            var playWhenReady = true
            var isPlaying = true
            var resetCalls = 0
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
                prepareIncomingDeck = { FakeIncomingDeck(ready = true) },
                promoteIncomingDeck = { _, _ -> FakeOutgoingDeck().also { outgoingDecks.add(it) } },
                onResetIncomingRamp = { resetCalls++ },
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

            // Genuine user pause (playWhenReady=false) MUST immediately cancel & reset incoming ramp
            playWhenReady = false
            bridge.onPlaybackPaused()
            runCurrent()
            assertTrue(outgoingDecks.single().released)
            assertTrue(outgoingDecks.single().abortedEarly)
            assertTrue(resetCalls >= 1)

            bridge.release()
        }

    @Test
    fun `bridge immediately cancels crossfade when USB DAC original quality activates mid-fade`() = runTest {
        var bypassed = false
        var resetCalls = 0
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
            prepareIncomingDeck = { FakeIncomingDeck(ready = true) },
            promoteIncomingDeck = { _, _ -> FakeOutgoingDeck().also { outgoingDecks.add(it) } },
            onResetIncomingRamp = { resetCalls++ },
        )

        bridge.updateConfiguredSeconds(4)
        advanceTimeBy(17_000L)
        runCurrent()
        assertEquals(1, outgoingDecks.size)
        assertFalse(outgoingDecks.single().released)

        bypassed = true
        bridge.onOriginalQualityBypassChanged(true)
        runCurrent()

        assertTrue(outgoingDecks.single().released)
        assertTrue(outgoingDecks.single().abortedEarly)
        assertTrue(resetCalls >= 1)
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
            prepareIncomingDeck = { FakeIncomingDeck(ready = true).also { preparedDecks.add(it) } },
            promoteIncomingDeck = { _, _ -> FakeOutgoingDeck() },
            onResetIncomingRamp = {},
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

    @Test
    fun `manual seek into final crossfade window suppresses tail hijack, and seeking earlier re-arms`() = runTest {
        var posMs = 10_000L
        val durationMs = 20_000L
        val preparedDecks = mutableListOf<FakeIncomingDeck>()
        val promotedDecks = mutableListOf<FakeOutgoingDeck>()

        val bridge = PlaybackCrossfadeBridge(
            scope = this,
            nowElapsedMs = { testScheduler.currentTime },
            isOriginalQualityBypassActive = { false },
            isEndOfTrackSleepTimerActive = { false },
            isPlaying = { true },
            isPlayWhenReady = { true },
            hasNextTrack = { true },
            isRepeatOne = { false },
            currentPositionMs = { posMs },
            currentDurationMs = { durationMs },
            prepareIncomingDeck = { FakeIncomingDeck(ready = true).also { preparedDecks.add(it) } },
            promoteIncomingDeck = { _, _ -> FakeOutgoingDeck().also { promotedDecks.add(it) } },
            onResetIncomingRamp = {},
        )

        bridge.updateConfiguredSeconds(4)
        // User manually seeks into the final 4s window (17s / 20s): must NOT immediately jump to Track B
        posMs = 17_000L
        bridge.onManualSeek()
        advanceTimeBy(3_000L)
        runCurrent()
        assertTrue("Seek into tail must not hijack track into crossfade", preparedDecks.isEmpty())
        assertTrue(promotedDecks.isEmpty())

        // User seeks back before the crossfade window (10s / 20s): crossfade re-arms cleanly
        posMs = 10_000L
        bridge.onManualSeek()
        advanceTimeBy(5_000L)
        posMs = 16_100L
        advanceTimeBy(500L)
        runCurrent()
        assertEquals(1, preparedDecks.size)
        assertEquals(1, promotedDecks.size)

        bridge.release()
    }

    @Test
    fun `live user scrubbing near trigger holds off crossfade promotion until finger lifts`() = runTest {
        var scrubbing = false
        val durationMs = 20_000L
        val preparedDecks = mutableListOf<FakeIncomingDeck>()
        val promotedDecks = mutableListOf<FakeOutgoingDeck>()

        val bridge = PlaybackCrossfadeBridge(
            scope = this,
            nowElapsedMs = { testScheduler.currentTime },
            isOriginalQualityBypassActive = { false },
            isEndOfTrackSleepTimerActive = { false },
            isPlaying = { true },
            isPlayWhenReady = { true },
            hasNextTrack = { true },
            isRepeatOne = { false },
            currentPositionMs = { testScheduler.currentTime },
            currentDurationMs = { durationMs },
            isUserScrubbing = { scrubbing },
            prepareIncomingDeck = { FakeIncomingDeck(ready = true).also { preparedDecks.add(it) } },
            promoteIncomingDeck = { _, _ -> FakeOutgoingDeck().also { promotedDecks.add(it) } },
            onResetIncomingRamp = {},
        )

        bridge.updateConfiguredSeconds(4)
        advanceTimeBy(15_200L)
        runCurrent()
        assertEquals(1, preparedDecks.size)
        assertTrue(promotedDecks.isEmpty())

        // User starts dragging seekbar right before the 16s trigger -> pending pre-roll cancelled, never hijacks
        scrubbing = true
        bridge.onUserScrubbingChanged(true)
        advanceTimeBy(2_000L)
        runCurrent()
        assertTrue(preparedDecks.single().released)
        assertTrue("Crossfade must never promote while user is actively dragging", promotedDecks.isEmpty())

        // User cancels drag -> crossfade resumes cleanly
        scrubbing = false
        bridge.onUserScrubbingChanged(false)
        advanceTimeBy(500L)
        runCurrent()
        assertEquals(1, promotedDecks.size)

        bridge.release()
    }

    @Test
    fun `manual seek mid-crossfade immediately aborts outgoing deck and resets incoming ramp`() = runTest {
        var resetCalls = 0
        val outgoingDecks = mutableListOf<FakeOutgoingDeck>()

        val bridge = PlaybackCrossfadeBridge(
            scope = this,
            nowElapsedMs = { testScheduler.currentTime },
            isOriginalQualityBypassActive = { false },
            isEndOfTrackSleepTimerActive = { false },
            isPlaying = { true },
            isPlayWhenReady = { true },
            hasNextTrack = { true },
            isRepeatOne = { false },
            currentPositionMs = { testScheduler.currentTime },
            currentDurationMs = { 20_000L },
            prepareIncomingDeck = { FakeIncomingDeck(ready = true) },
            promoteIncomingDeck = { _, _ -> FakeOutgoingDeck().also { outgoingDecks.add(it) } },
            onResetIncomingRamp = { resetCalls++ },
        )

        bridge.updateConfiguredSeconds(4)
        advanceTimeBy(17_000L)
        runCurrent()
        assertEquals(1, outgoingDecks.size)
        assertFalse(outgoingDecks.single().released)

        bridge.onManualSeek()
        runCurrent()
        assertTrue(outgoingDecks.single().released)
        assertTrue(outgoingDecks.single().abortedEarly)
        assertTrue(resetCalls >= 1)

        bridge.release()
    }

    @Test
    fun `failed incoming deck aborts pre-roll immediately without waiting full timeout`() = runTest {
        val failedDeck = FakeIncomingDeck(ready = false, failed = true)
        var promoteCount = 0

        val bridge = PlaybackCrossfadeBridge(
            scope = this,
            nowElapsedMs = { testScheduler.currentTime },
            isOriginalQualityBypassActive = { false },
            isEndOfTrackSleepTimerActive = { false },
            isPlaying = { true },
            isPlayWhenReady = { true },
            hasNextTrack = { true },
            isRepeatOne = { false },
            currentPositionMs = { testScheduler.currentTime },
            currentDurationMs = { 20_000L },
            prepareIncomingDeck = { failedDeck },
            promoteIncomingDeck = { _, _ ->
                promoteCount++
                FakeOutgoingDeck()
            },
            onResetIncomingRamp = {},
        )

        bridge.updateConfiguredSeconds(4)
        advanceTimeBy(15_000L)
        runCurrent()
        assertTrue("Failed incoming deck must release immediately", failedDeck.released)
        assertEquals(0, promoteCount)

        bridge.release()
    }

    @Test
    fun `outgoing deck focus watcher ignores END_OF_MEDIA_ITEM and only pauses live track on focus loss or noisy`() {
        assertFalse(
            PlaybackService.shouldForwardOutgoingPauseToActivePlayer(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM,
            ),
        )
        assertFalse(
            PlaybackService.shouldForwardOutgoingPauseToActivePlayer(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
            ),
        )
        assertTrue(
            PlaybackService.shouldForwardOutgoingPauseToActivePlayer(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
            ),
        )
        assertTrue(
            PlaybackService.shouldForwardOutgoingPauseToActivePlayer(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY,
            ),
        )
        assertFalse(
            PlaybackService.shouldForwardOutgoingPauseToActivePlayer(
                playWhenReady = true,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS,
            ),
        )
    }

    @Test
    fun `selectDisplayedIndices keeps landscape A-Z scroller bounded with first and last letters`() {
        val compact = selectDisplayedIndices(totalCount = 27, maxSlots = 12)
        assertEquals(12, compact.size)
        assertEquals(0, compact.first())
        assertEquals(26, compact.last())
        assertEquals(compact, compact.distinct().sorted())

        val portrait = selectDisplayedIndices(totalCount = 27, maxSlots = 40)
        assertEquals(27, portrait.size)
        assertEquals((0..26).toList(), portrait)
    }

    private class FakeIncomingDeck(private val ready: Boolean, private val failed: Boolean = false) :
        IncomingCrossfadeDeckHandle {
        var released = false
        override fun isReady(): Boolean = ready
        override fun hasFailed(): Boolean = failed
        override fun release() {
            released = true
        }
    }

    private class FakeOutgoingDeck : OutgoingCrossfadeDeckHandle {
        var released = false
        var abortedEarly = false
        override fun release(abortedEarly: Boolean) {
            this.abortedEarly = abortedEarly
            released = true
        }
    }
}
