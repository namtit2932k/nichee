package com.namnh.nichee.playback

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackSleepTimerBridgeTest {

    @Test
    fun `countdown sleeps until fade window then fades out and pauses cleanly`() = runTest {
        val controller = SleepTimerController(clockElapsedMs = { testScheduler.currentTime })
        val observedMultipliers = mutableListOf<Float>()
        var pauseCalls = 0
        val bridge = PlaybackSleepTimerBridge(
            sleepTimerController = controller,
            scope = backgroundScope,
            isOriginalQualityBypassActive = { false },
            onFadeMultiplierChanged = { observedMultipliers.add(it) },
            onPausePlayback = { pauseCalls++ },
        )
        bridge.startObserving()
        runCurrent()

        controller.startCountdownSeconds(totalSeconds = 60)
        runCurrent()

        // 50 seconds in: still outside the 5s fade window -> multiplier untouched, 0 pauses
        advanceTimeBy(50_000L)
        runCurrent()
        assertEquals(0, pauseCalls)
        assertTrue(observedMultipliers.isEmpty())
        assertEquals(1.0f, bridge.currentFadeMultiplier, 1e-4f)

        // Advance into the 5s fade window (at t=57s -> 3s left)
        advanceTimeBy(7_000L)
        runCurrent()
        assertEquals(0, pauseCalls)
        assertTrue("Expected fade multiplier below 1.0 during fade window", bridge.currentFadeMultiplier < 0.9f)
        assertTrue(observedMultipliers.any { it in 0.1f..0.9f })

        // Advance past expiration (t=60.5s) -> pauses once, cancels controller, restores multiplier to 1.0
        advanceTimeBy(3_500L)
        runCurrent()
        assertEquals(1, pauseCalls)
        assertFalse(controller.state.value.isActive)
        assertEquals(1.0f, bridge.currentFadeMultiplier, 1e-4f)
        assertEquals(1.0f, observedMultipliers.last(), 1e-4f)

        bridge.stop()
    }

    @Test
    fun `USB DAC original quality bypass skips digital fade and pauses at exact expiry`() = runTest {
        val controller = SleepTimerController(clockElapsedMs = { testScheduler.currentTime })
        val observedMultipliers = mutableListOf<Float>()
        var pauseCalls = 0
        val bridge = PlaybackSleepTimerBridge(
            sleepTimerController = controller,
            scope = backgroundScope,
            isOriginalQualityBypassActive = { true },
            onFadeMultiplierChanged = { observedMultipliers.add(it) },
            onPausePlayback = { pauseCalls++ },
        )
        bridge.startObserving()
        runCurrent()

        controller.startCountdownSeconds(totalSeconds = 30)
        runCurrent()

        // Even inside final 5 seconds, fade multiplier must stay strictly 1.0
        advanceTimeBy(28_000L)
        runCurrent()
        assertEquals(0, pauseCalls)
        assertTrue(observedMultipliers.isEmpty())
        assertEquals(1.0f, bridge.currentFadeMultiplier, 1e-4f)

        // Expire at 30s -> pause directly without ever applying < 1.0 digital attenuation
        advanceTimeBy(2_500L)
        runCurrent()
        assertEquals(1, pauseCalls)
        assertFalse(controller.state.value.isActive)
        assertTrue(observedMultipliers.all { it == 1.0f })

        bridge.stop()
    }

    @Test
    fun `unplugging USB DAC mid-countdown still fades out smoothly during final 5 seconds`() = runTest {
        val controller = SleepTimerController(clockElapsedMs = { testScheduler.currentTime })
        val observedMultipliers = mutableListOf<Float>()
        var bypassActive = true
        var pauseCalls = 0
        val bridge = PlaybackSleepTimerBridge(
            sleepTimerController = controller,
            scope = backgroundScope,
            isOriginalQualityBypassActive = { bypassActive },
            onFadeMultiplierChanged = { observedMultipliers.add(it) },
            onPausePlayback = { pauseCalls++ },
        )
        bridge.startObserving()
        runCurrent()

        controller.startCountdownSeconds(totalSeconds = 30)
        runCurrent()

        // At t=15s user unplugs USB DAC -> speaker/BT playback resumes; fade window at t=25s must still engage
        advanceTimeBy(15_000L)
        bypassActive = false
        runCurrent()

        advanceTimeBy(12_000L) // t=27s (3s remaining)
        runCurrent()
        assertEquals(0, pauseCalls)
        assertTrue("Expected smooth fade after USB DAC unplug", bridge.currentFadeMultiplier < 0.9f)

        advanceTimeBy(3_500L)
        runCurrent()
        assertEquals(1, pauseCalls)
        assertEquals(1.0f, bridge.currentFadeMultiplier, 1e-4f)

        bridge.stop()
    }

    @Test
    fun `cancelling mid-fade restores full volume multiplier immediately`() = runTest {
        val controller = SleepTimerController(clockElapsedMs = { testScheduler.currentTime })
        val observedMultipliers = mutableListOf<Float>()
        var pauseCalls = 0
        val bridge = PlaybackSleepTimerBridge(
            sleepTimerController = controller,
            scope = backgroundScope,
            isOriginalQualityBypassActive = { false },
            onFadeMultiplierChanged = { observedMultipliers.add(it) },
            onPausePlayback = { pauseCalls++ },
        )
        bridge.startObserving()
        runCurrent()

        controller.startCountdownSeconds(totalSeconds = 10)
        runCurrent()
        advanceTimeBy(7_000L)
        runCurrent()
        assertTrue(bridge.currentFadeMultiplier < 1.0f)

        controller.cancel()
        runCurrent()
        assertEquals(0, pauseCalls)
        assertEquals(1.0f, bridge.currentFadeMultiplier, 1e-4f)
        assertEquals(1.0f, observedMultipliers.last(), 1e-4f)

        bridge.stop()
    }

    @Test
    fun `end of track pauses only on auto transition and cancels on playback ended`() = runTest {
        val controller = SleepTimerController(clockElapsedMs = { testScheduler.currentTime })
        var pauseCalls = 0
        val bridge = PlaybackSleepTimerBridge(
            sleepTimerController = controller,
            scope = backgroundScope,
            isOriginalQualityBypassActive = { false },
            onFadeMultiplierChanged = {},
            onPausePlayback = { pauseCalls++ },
        )
        bridge.startObserving()
        runCurrent()

        controller.startEndOfTrack()
        runCurrent()

        // Manual skip must not trigger sleep stop
        bridge.onTrackTransition(isAutoTransition = false)
        assertEquals(0, pauseCalls)
        assertTrue(controller.state.value.isActive)

        // Auto transition pauses and cancels timer
        bridge.onTrackTransition(isAutoTransition = true)
        assertEquals(1, pauseCalls)
        assertFalse(controller.state.value.isActive)

        // Ending the queue directly also clears END_OF_TRACK timer
        controller.startEndOfTrack()
        runCurrent()
        bridge.onPlaybackEnded()
        assertFalse(controller.state.value.isActive)

        bridge.stop()
    }
}
