package com.namnh.nichee.domain

enum class SleepTimerMode {
    OFF,
    COUNTDOWN,
    END_OF_TRACK,
}

data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val durationMinutes: Int = 0,
    val endElapsedMs: Long = 0L,
) {
    val isActive: Boolean
        get() = mode != SleepTimerMode.OFF
}

/**
 * Pure-Kotlin sleep timer state & fade-out calculator driven by a monotonic clock (elapsedRealtime)
 * so all countdown, custom duration validation, ReplayGain-aware fade-out, USB DAC bypass, and
 * end-of-track transitions can be verified deterministically with a fake clock.
 */
object SleepTimerEngine {
    const val FADE_OUT_DURATION_MS: Long = 5_000L
    const val MIN_CUSTOM_MINUTES: Int = 1
    const val MAX_CUSTOM_MINUTES: Int = 480

    val PRESET_MINUTES: List<Int> = listOf(15, 30, 45, 60)

    fun parseCustomMinutes(raw: String): Int? {
        val value = raw.trim().toIntOrNull() ?: return null
        return value.takeIf { it in MIN_CUSTOM_MINUTES..MAX_CUSTOM_MINUTES }
    }

    fun startCountdown(minutes: Int, nowElapsedMs: Long): SleepTimerState {
        val safeMinutes = minutes.coerceIn(MIN_CUSTOM_MINUTES, MAX_CUSTOM_MINUTES)
        return SleepTimerState(
            mode = SleepTimerMode.COUNTDOWN,
            durationMinutes = safeMinutes,
            endElapsedMs = nowElapsedMs + safeMinutes * 60_000L,
        )
    }

    fun startEndOfTrack(): SleepTimerState = SleepTimerState(
        mode = SleepTimerMode.END_OF_TRACK,
    )

    fun remainingMs(state: SleepTimerState, nowElapsedMs: Long): Long {
        if (state.mode != SleepTimerMode.COUNTDOWN) return 0L
        return (state.endElapsedMs - nowElapsedMs).coerceAtLeast(0L)
    }

    fun isExpired(state: SleepTimerState, nowElapsedMs: Long): Boolean =
        state.mode == SleepTimerMode.COUNTDOWN && nowElapsedMs >= state.endElapsedMs

    /**
     * Returns the linear fade-out multiplier in [0f..1f] during the final [fadeDurationMs].
     * Always returns 1f when [bypassFadeOut] is true (e.g. USB DAC Original quality mode per D-11)
     * so digital volume is never altered prior to stopping.
     */
    fun fadeMultiplier(
        state: SleepTimerState,
        nowElapsedMs: Long,
        bypassFadeOut: Boolean,
        fadeDurationMs: Long = FADE_OUT_DURATION_MS,
    ): Float {
        if (state.mode != SleepTimerMode.COUNTDOWN) return 1.0f
        if (bypassFadeOut || fadeDurationMs <= 0L) return 1.0f
        val remaining = remainingMs(state, nowElapsedMs)
        return when {
            remaining <= 0L -> 0.0f
            remaining >= fadeDurationMs -> 1.0f
            else -> (remaining.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
        }
    }

    /**
     * Combines ReplayGain base volume with sleep fade-out multiplier cleanly.
     */
    fun effectiveVolume(baseReplayGainVolume: Float, fadeMultiplier: Float): Float =
        (baseReplayGainVolume * fadeMultiplier).coerceIn(0f, 1f)

    /**
     * Evaluates whether an automatic track transition should pause playback immediately.
     * Manual skips (Next/Prev) do not trigger stop so the user can pick another song while armed.
     */
    fun shouldStopOnTrackTransition(
        state: SleepTimerState,
        isAutoTransition: Boolean,
    ): Boolean = isAutoTransition && state.mode == SleepTimerMode.END_OF_TRACK

    fun shouldStopOnPlaybackEnded(state: SleepTimerState): Boolean =
        state.mode == SleepTimerMode.END_OF_TRACK

    fun formatCountdown(remainingMs: Long): String {
        val totalSec = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}
