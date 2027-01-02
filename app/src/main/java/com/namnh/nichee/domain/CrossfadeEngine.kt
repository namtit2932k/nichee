package com.namnh.nichee.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin timing and equal-power gain calculations for smooth track-to-track Crossfade (0-8s).
 */
object CrossfadeEngine {

    const val MIN_SECONDS: Int = 0
    const val MAX_SECONDS: Int = 8
    const val MIN_TRACK_DURATION_MS: Long = 6_000L
    const val PRE_ROLL_MS: Long = 350L

    fun clampSeconds(seconds: Int): Int = seconds.coerceIn(MIN_SECONDS, MAX_SECONDS)

    /**
     * Resolves effective overlap duration in milliseconds for a track of [trackDurationMs].
     * Returns `0L` when disabled or when the track is too short (< 6s); otherwise caps overlap
     * to at most 1/3 of the track so short interludes are never swallowed.
     */
    fun effectiveCrossfadeMs(configuredSeconds: Int, trackDurationMs: Long): Long {
        val sec = clampSeconds(configuredSeconds)
        if (sec <= 0 || trackDurationMs < MIN_TRACK_DURATION_MS) return 0L
        return minOf(sec * 1_000L, trackDurationMs / 3L)
    }

    /**
     * Equal-power crossfade curve `(outgoingGain, incomingGain)` for normalized [progress] in `0f..1f`.
     * Keeps perceived loudness constant (`out^2 + in^2 = 1`) across the transition with zero midpoint dip.
     */
    fun equalPowerGains(progress: Float): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f).toDouble()
        val angle = p * (PI / 2.0)
        return cos(angle).toFloat().coerceIn(0f, 1f) to sin(angle).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Computes how long to wait from [positionMs] until pre-rolling the fade-out deck.
     * Returns `null` when crossfade is disabled or the track is already too close to the end.
     */
    fun computeDelayUntilPrepareMs(
        positionMs: Long,
        durationMs: Long,
        crossfadeMs: Long,
        preRollMs: Long = PRE_ROLL_MS,
    ): Long? {
        if (crossfadeMs <= 0L || durationMs <= 0L) return null
        val remaining = durationMs - positionMs.coerceAtLeast(0L)
        if (remaining <= 500L) return null
        val triggerPos = (durationMs - crossfadeMs - preRollMs).coerceAtLeast(0L)
        return (triggerPos - positionMs.coerceAtLeast(0L)).coerceAtLeast(0L)
    }
}
