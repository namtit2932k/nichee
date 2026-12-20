package com.namnh.nichee.domain

enum class SleepTimerMode {
    OFF,
    COUNTDOWN,
    END_OF_TRACK,
}

data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    val durationSeconds: Int = 0,
    val endElapsedMs: Long = 0L,
) {
    val isActive: Boolean
        get() = mode != SleepTimerMode.OFF

    val durationMinutes: Int
        get() = durationSeconds / 60
}

/**
 * Pure-Kotlin sleep timer state & fade-out calculator driven by a monotonic clock (elapsedRealtime)
 * so all countdown, custom HH:MM:SS duration math, ReplayGain-aware fade-out, USB DAC bypass, and
 * end-of-track transitions can be verified deterministically with a fake clock.
 */
object SleepTimerEngine {
    const val FADE_OUT_DURATION_MS: Long = 5_000L
    const val MIN_DURATION_SECONDS: Int = 1
    const val MAX_DURATION_SECONDS: Int = 23 * 3600 + 59 * 60 + 59 // 23:59:59

    val PRESET_MINUTES: List<Int> = listOf(15, 30, 45, 60)

    fun toTotalSeconds(hours: Int, minutes: Int, seconds: Int): Int {
        val h = hours.coerceIn(0, 23)
        val m = minutes.coerceIn(0, 59)
        val s = seconds.coerceIn(0, 59)
        return h * 3600 + m * 60 + s
    }

    fun toHoursMinutesSeconds(totalSeconds: Int): Triple<Int, Int, Int> {
        val clamped = totalSeconds.coerceIn(0, MAX_DURATION_SECONDS)
        val hours = clamped / 3600
        val minutes = (clamped % 3600) / 60
        val seconds = clamped % 60
        return Triple(hours, minutes, seconds)
    }

    fun startCountdown(minutes: Int, nowElapsedMs: Long): SleepTimerState =
        startCountdownSeconds(totalSeconds = minutes * 60, nowElapsedMs = nowElapsedMs)

    fun startCountdownSeconds(totalSeconds: Int, nowElapsedMs: Long): SleepTimerState {
        val safeSeconds = totalSeconds.coerceIn(MIN_DURATION_SECONDS, MAX_DURATION_SECONDS)
        return SleepTimerState(
            mode = SleepTimerMode.COUNTDOWN,
            durationSeconds = safeSeconds,
            endElapsedMs = nowElapsedMs + safeSeconds * 1_000L,
        )
    }

    fun startEndOfTrack(): SleepTimerState = SleepTimerState(
        mode = SleepTimerMode.END_OF_TRACK,
    )

    fun isPresetMinutes(state: SleepTimerState, minutes: Int): Boolean =
        state.mode == SleepTimerMode.COUNTDOWN && state.durationSeconds == minutes * 60

    fun isCustomCountdown(state: SleepTimerState): Boolean =
        state.mode == SleepTimerMode.COUNTDOWN &&
            PRESET_MINUTES.none { state.durationSeconds == it * 60 }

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
        return formatDurationLabel(totalSec.toInt())
    }

    fun formatDurationLabel(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}
