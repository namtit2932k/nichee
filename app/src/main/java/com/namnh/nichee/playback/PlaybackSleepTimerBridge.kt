package com.namnh.nichee.playback

import com.namnh.nichee.domain.SleepTimerEngine
import com.namnh.nichee.domain.SleepTimerMode
import com.namnh.nichee.domain.SleepTimerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Bridges [SleepTimerController] state into active playback inside [PlaybackService]:
 * runs the zero-wakeup countdown / 5-second fade-out loop, handles end-of-track stops,
 * and restores the volume multiplier cleanly on pause or cancellation.
 */
internal class PlaybackSleepTimerBridge(
    private val sleepTimerController: SleepTimerController,
    private val scope: CoroutineScope,
    private val isOriginalQualityBypassActive: () -> Boolean,
    private val onFadeMultiplierChanged: (Float) -> Unit,
    private val onPausePlayback: () -> Unit,
) {
    private var observeJob: Job? = null
    private var countdownJob: Job? = null

    var currentFadeMultiplier: Float = 1.0f
        private set

    fun startObserving() {
        observeJob?.cancel()
        observeJob = scope.launch {
            sleepTimerController.state.collect { timerState ->
                handleStateChanged(timerState)
            }
        }
    }

    fun onTrackTransition(isAutoTransition: Boolean) {
        if (SleepTimerEngine.shouldStopOnTrackTransition(
                state = sleepTimerController.state.value,
                isAutoTransition = isAutoTransition,
            )
        ) {
            pauseAndReset()
        }
    }

    fun onPlaybackEnded() {
        if (SleepTimerEngine.shouldStopOnPlaybackEnded(sleepTimerController.state.value)) {
            sleepTimerController.cancel()
        }
    }

    fun stop() {
        observeJob?.cancel()
        observeJob = null
        countdownJob?.cancel()
        countdownJob = null
    }

    private fun handleStateChanged(timerState: SleepTimerState) {
        countdownJob?.cancel()
        countdownJob = null
        if (timerState.mode != SleepTimerMode.COUNTDOWN) {
            if (currentFadeMultiplier != 1.0f) {
                currentFadeMultiplier = 1.0f
                onFadeMultiplierChanged(1.0f)
            }
            return
        }

        countdownJob = scope.launch {
            while (true) {
                val now = sleepTimerController.nowElapsedMs()
                val remaining = SleepTimerEngine.remainingMs(timerState, now)
                if (remaining <= 0L) {
                    pauseAndReset()
                    break
                }
                val bypassFade = isOriginalQualityBypassActive()
                val multiplier = SleepTimerEngine.fadeMultiplier(
                    state = timerState,
                    nowElapsedMs = now,
                    bypassFadeOut = bypassFade,
                )
                if (multiplier != currentFadeMultiplier) {
                    currentFadeMultiplier = multiplier
                    onFadeMultiplierChanged(multiplier)
                }
                val nextDelayMs = when {
                    remaining <= SleepTimerEngine.FADE_OUT_DURATION_MS + 150L -> 80L
                    // Always wake once at the 5-second fade boundary (0 periodic wakeups) so unplugging
                    // a USB DAC mid-countdown still gets a smooth speaker/Bluetooth fade-out.
                    else -> (remaining - SleepTimerEngine.FADE_OUT_DURATION_MS).coerceAtLeast(100L)
                }
                delay(nextDelayMs)
            }
        }
    }

    private fun pauseAndReset() {
        countdownJob?.cancel()
        countdownJob = null
        onPausePlayback()
        sleepTimerController.cancel()
        currentFadeMultiplier = 1.0f
        onFadeMultiplierChanged(1.0f)
    }
}
