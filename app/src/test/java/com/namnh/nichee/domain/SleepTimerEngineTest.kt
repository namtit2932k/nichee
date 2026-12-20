package com.namnh.nichee.domain

import com.namnh.nichee.playback.SleepTimerController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerEngineTest {

    @Test
    fun `countdown ticks down with fake clock and fades smoothly over final 5 seconds`() {
        var fakeNow = 100_000L
        val controller = SleepTimerController(clockElapsedMs = { fakeNow })

        controller.startCountdown(minutes = 15)
        val state = controller.state.value
        assertEquals(SleepTimerMode.COUNTDOWN, state.mode)
        assertEquals(15, state.durationMinutes)
        assertEquals(900, state.durationSeconds)
        assertEquals(900_000L, controller.remainingMs())
        assertFalse(SleepTimerEngine.isExpired(state, fakeNow))
        assertEquals(1.0f, SleepTimerEngine.fadeMultiplier(state, fakeNow, bypassFadeOut = false), 1e-4f)

        // Advance to 5 seconds remaining: fade begins at 1.0
        fakeNow = state.endElapsedMs - 5_000L
        assertEquals(1.0f, SleepTimerEngine.fadeMultiplier(state, fakeNow, bypassFadeOut = false), 1e-4f)

        // Advance to 2.5 seconds remaining: halfway fade (0.5) multiplied cleanly with ReplayGain volume
        fakeNow = state.endElapsedMs - 2_500L
        val multHalf = SleepTimerEngine.fadeMultiplier(state, fakeNow, bypassFadeOut = false)
        assertEquals(0.5f, multHalf, 1e-3f)
        val rgBaseVolume = 0.6f
        assertEquals(0.3f, SleepTimerEngine.effectiveVolume(rgBaseVolume, multHalf), 1e-3f)

        // At exact expiry: multiplier is 0 and isExpired is true
        fakeNow = state.endElapsedMs
        assertTrue(SleepTimerEngine.isExpired(state, fakeNow))
        assertEquals(0.0f, SleepTimerEngine.fadeMultiplier(state, fakeNow, bypassFadeOut = false), 1e-4f)

        // Cancel restores full base ReplayGain volume (1.0 multiplier)
        controller.cancel()
        assertFalse(controller.state.value.isActive)
        assertEquals(
            1.0f,
            SleepTimerEngine.fadeMultiplier(controller.state.value, fakeNow, bypassFadeOut = false),
            1e-4f,
        )
        assertEquals(rgBaseVolume, SleepTimerEngine.effectiveVolume(rgBaseVolume, 1.0f), 1e-4f)
    }

    @Test
    fun `USB DAC original quality bypass skips digital fade-out until exact stop time`() {
        val state = SleepTimerEngine.startCountdown(minutes = 15, nowElapsedMs = 1_000L)
        val twoSecondsBeforeEnd = state.endElapsedMs - 2_000L
        assertEquals(
            1.0f,
            SleepTimerEngine.fadeMultiplier(state, twoSecondsBeforeEnd, bypassFadeOut = true),
            1e-4f,
        )
        assertFalse(SleepTimerEngine.isExpired(state, twoSecondsBeforeEnd))
        assertTrue(SleepTimerEngine.isExpired(state, state.endElapsedMs))
    }

    @Test
    fun `end of track stops only on automatic track transitions`() {
        val endTrack = SleepTimerEngine.startEndOfTrack()
        assertFalse(SleepTimerEngine.shouldStopOnTrackTransition(endTrack, isAutoTransition = false))
        assertTrue(SleepTimerEngine.shouldStopOnTrackTransition(endTrack, isAutoTransition = true))
        assertTrue(SleepTimerEngine.shouldStopOnPlaybackEnded(endTrack))

        val countdown = SleepTimerEngine.startCountdownSeconds(totalSeconds = 90, nowElapsedMs = 0L)
        assertFalse(SleepTimerEngine.shouldStopOnTrackTransition(countdown, isAutoTransition = true))
        assertFalse(SleepTimerEngine.shouldStopOnPlaybackEnded(countdown))
    }

    @Test
    fun `custom HH MM SS conversions and preset detection work accurately`() {
        val total = SleepTimerEngine.toTotalSeconds(hours = 1, minutes = 25, seconds = 30)
        assertEquals(5_130, total)
        assertEquals(Triple(1, 25, 30), SleepTimerEngine.toHoursMinutesSeconds(total))

        val customState = SleepTimerEngine.startCountdownSeconds(totalSeconds = total, nowElapsedMs = 10_000L)
        assertTrue(SleepTimerEngine.isCustomCountdown(customState))
        assertEquals("1:25:30", SleepTimerEngine.formatDurationLabel(customState.durationSeconds))
        assertEquals(5_130_000L, SleepTimerEngine.remainingMs(customState, 10_000L))

        // Exact 30:00 via wheel matches the 30-minute preset cleanly
        val thirtyMinState = SleepTimerEngine.startCountdownSeconds(totalSeconds = 30 * 60, nowElapsedMs = 0L)
        assertTrue(SleepTimerEngine.isPresetMinutes(thirtyMinState, 30))
        assertFalse(SleepTimerEngine.isCustomCountdown(thirtyMinState))

        // 15:01 is NOT the 15-minute preset -> treated as Custom
        val fifteenPlusOne = SleepTimerEngine.startCountdownSeconds(totalSeconds = 15 * 60 + 1, nowElapsedMs = 0L)
        assertFalse(SleepTimerEngine.isPresetMinutes(fifteenPlusOne, 15))
        assertTrue(SleepTimerEngine.isCustomCountdown(fifteenPlusOne))
    }

    @Test
    fun `formatCountdown displays mm ss and h mm ss cleanly`() {
        assertEquals("0:00", SleepTimerEngine.formatCountdown(0L))
        assertEquals("0:05", SleepTimerEngine.formatCountdown(4_200L))
        assertEquals("15:00", SleepTimerEngine.formatCountdown(15 * 60_000L))
        assertEquals("1:00:00", SleepTimerEngine.formatCountdown(60 * 60_000L))
    }
}
