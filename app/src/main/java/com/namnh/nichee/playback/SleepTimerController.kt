package com.namnh.nichee.playback

import android.os.SystemClock
import com.namnh.nichee.domain.SleepTimerEngine
import com.namnh.nichee.domain.SleepTimerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-scoped holder bridging UI sleep timer selection and [PlaybackService].
 * Because countdown and track-end listeners execute inside [PlaybackService], the timer
 * keeps running reliably even if the screen turns off or the Activity is closed.
 */
class SleepTimerController(
    private val clockElapsedMs: () -> Long = { SystemClock.elapsedRealtime() },
) {
    private val _state = MutableStateFlow(SleepTimerState())
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()

    fun nowElapsedMs(): Long = clockElapsedMs()

    fun startCountdown(minutes: Int) {
        _state.value = SleepTimerEngine.startCountdown(minutes = minutes, nowElapsedMs = clockElapsedMs())
    }

    fun startCountdownSeconds(totalSeconds: Int) {
        _state.value = SleepTimerEngine.startCountdownSeconds(
            totalSeconds = totalSeconds,
            nowElapsedMs = clockElapsedMs(),
        )
    }

    fun startEndOfTrack() {
        _state.value = SleepTimerEngine.startEndOfTrack()
    }

    fun cancel() {
        if (_state.value.isActive) {
            _state.value = SleepTimerState()
        }
    }

    fun remainingMs(): Long = SleepTimerEngine.remainingMs(_state.value, clockElapsedMs())
}
