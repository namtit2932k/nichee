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
        assertEquals(1.0f, SleepTimerEngine.fadeMultiplier(controller.state.value, fakeNow, bypassFadeOut = false), 1e-4f)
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
    fun `end of track and end of album stop only on automatic track transitions`() {
        val endTrack = SleepTimerEngine.startEndOfTrack()
        assertFalse(SleepTimerEngine.shouldStopOnTrackTransition(endTrack, "albumA", isAutoTransition = false))
        assertTrue(SleepTimerEngine.shouldStopOnTrackTransition(endTrack, "albumA", isAutoTransition = true))
        assertTrue(SleepTimerEngine.shouldStopOnPlaybackEnded(endTrack))

        val endAlbum = SleepTimerEngine.startEndOfAlbum("music/classic/queen|greatest hits")
        // Same album automatic next track -> keep playing
        assertFalse(
            SleepTimerEngine.shouldStopOnTrackTransition(
                state = endAlbum,
                newAlbumKey = "music/classic/queen|greatest hits",
                isAutoTransition = true,
            ),
        )
        // Different album on manual skip -> keep playing
        assertFalse(
            SleepTimerEngine.shouldStopOnTrackTransition(
                state = endAlbum,
                newAlbumKey = "music/classic/bowie|best of bowie",
                isAutoTransition = false,
            ),
        )
        // Different album on automatic transition -> pause cleanly
        assertTrue(
            SleepTimerEngine.shouldStopOnTrackTransition(
                state = endAlbum,
                newAlbumKey = "music/classic/bowie|best of bowie",
                isAutoTransition = true,
            ),
        )
        assertTrue(SleepTimerEngine.shouldStopOnPlaybackEnded(endAlbum))
    }

    @Test
    fun `formatCountdown displays mm ss and h mm ss cleanly`() {
        assertEquals("0:00", SleepTimerEngine.formatCountdown(0L))
        assertEquals("0:05", SleepTimerEngine.formatCountdown(4_200L))
        assertEquals("15:00", SleepTimerEngine.formatCountdown(15 * 60_000L))
        assertEquals("1:00:00", SleepTimerEngine.formatCountdown(60 * 60_000L))
    }
}
