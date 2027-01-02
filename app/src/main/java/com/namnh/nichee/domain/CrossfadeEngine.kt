package com.namnh.nichee.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure-Kotlin timing and smoothstep equal-power gain calculations for track-to-track Crossfade (0-8s).
 */
object CrossfadeEngine {

    const val MIN_SECONDS: Int = 0
    const val MAX_SECONDS: Int = 8
    const val DEFAULT_ENABLED_SECONDS: Int = 4
    const val MIN_TRACK_DURATION_MS: Long = 6_000L
    const val PRE_ROLL_MS: Long = 900L

    fun clampSeconds(seconds: Int): Int = seconds.coerceIn(MIN_SECONDS, MAX_SECONDS)

    fun clampEnabledSeconds(seconds: Int): Int = seconds.coerceIn(1, MAX_SECONDS)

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
     * Smoothstep equal-power crossfade curve `(outgoingGain, incomingGain)` for normalized
     * [progress] in `0f..1f`.
     *
     * Applying cubic smoothstep `u = p^2 * (3 - 2p)` before the equal-power quarter-sine gives:
     * - Zero slope at both `p = 0` and `p = 1` (silky gentle bloom-in and melt-out, zero hard edge).
     * - Exact constant perceived loudness (`out^2 + in^2 = 1`) across every point of the blend.
     */
    fun equalPowerGains(progress: Float): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f).toDouble()
        val smooth = p * p * (3.0 - 2.0 * p)
        val angle = smooth * (PI / 2.0)
        return cos(angle).toFloat().coerceIn(0f, 1f) to sin(angle).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Computes how long to wait from [positionMs] until pre-rolling the incoming track deck.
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
