package com.namnh.nichee.domain

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Pure-Kotlin timing and perceptual power-curve gain calculations for track-to-track Crossfade (0-8s).
 */
object CrossfadeEngine {

    const val MIN_SECONDS: Int = 0
    const val MAX_SECONDS: Int = 8
    const val DEFAULT_ENABLED_SECONDS: Int = 4
    const val MIN_TRACK_DURATION_MS: Long = 6_000L
    const val PRE_ROLL_MS: Long = 900L

    /**
     * Exponent `1.35` yields ~`-4.1 dB` at midpoint (`0.625` each) instead of `-3.0 dB`, preventing
     * loudness spikes or muddiness when two dense mastered FLAC tracks overlap while keeping a
     * gentle, musical fade slope from start to finish.
     */
    const val BLEND_CURVE_EXPONENT: Double = 1.35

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
     * Smooth perceptual crossfade curve `(outgoingGain, incomingGain)` for normalized [progress] in `0f..1f`.
     */
    fun equalPowerGains(progress: Float): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f).toDouble()
        return fadeOutGain(p).toFloat().coerceIn(0f, 1f) to fadeInGain(p).toFloat().coerceIn(0f, 1f)
    }

    fun fadeOutGain(progress: Double): Double {
        val p = progress.coerceIn(0.0, 1.0)
        return cos(p * (PI / 2.0)).coerceAtLeast(0.0).pow(BLEND_CURVE_EXPONENT)
    }

    fun fadeInGain(progress: Double): Double {
        val p = progress.coerceIn(0.0, 1.0)
        return sin(p * (PI / 2.0)).coerceAtLeast(0.0).pow(BLEND_CURVE_EXPONENT)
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
