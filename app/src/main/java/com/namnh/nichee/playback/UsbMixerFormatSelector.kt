package com.namnh.nichee.playback

enum class UsbMixerMode {
    BIT_PERFECT,
    HIFI_NATIVE_RATE,
    SYSTEM_DEFAULT,
}

data class UsbMixerCandidate(
    val index: Int,
    val encodingId: Int,
    val encodingLabel: String,
    val sampleRateHz: Int,
    val isBitPerfect: Boolean,
    val isFloatPcm: Boolean,
)

data class UsbMixerSelection(
    val candidate: UsbMixerCandidate,
    val mode: UsbMixerMode,
    val requiresIntegerPcm: Boolean,
)

/**
 * Pure-Kotlin selector matching a track's sample rate & bit depth against Android 14+
 * AudioManager.getSupportedMixerAttributes candidates for a USB DAC.
 *
 * Priority:
 * 1. True MIXER_BEHAVIOR_BIT_PERFECT matching sample rate & preferred bit depth.
 * 2. Fallback to MIXER_BEHAVIOR_DEFAULT dynamic hi-res USB mixer (e.g. hifi_playback on Android 14+ AIDL HALs)
 *    matching exact sample rate to avoid 48 kHz resampling, clearly reported as HIFI_NATIVE_RATE.
 */
object UsbMixerFormatSelector {

    // Android AudioFormat encoding constants mirrored as plain ints for pure-JVM unit testing.
    const val ENC_PCM_16BIT = 2
    const val ENC_PCM_FLOAT = 4
    const val ENC_PCM_24BIT_PACKED = 21
    const val ENC_PCM_32BIT = 22

    fun selectBest(
        candidates: List<UsbMixerCandidate>,
        targetSampleRateHz: Int,
        targetBitDepth: Int,
    ): UsbMixerSelection? {
        if (candidates.isEmpty()) return null

        val bitPerfectPool = candidates.filter { it.isBitPerfect }
        if (bitPerfectPool.isNotEmpty()) {
            val picked = pickFromPool(bitPerfectPool, targetSampleRateHz, targetBitDepth)
            if (picked != null) {
                return UsbMixerSelection(
                    candidate = picked,
                    mode = UsbMixerMode.BIT_PERFECT,
                    requiresIntegerPcm = !picked.isFloatPcm,
                )
            }
        }

        // No hardware BIT_PERFECT available; try exact sample-rate hi-res USB mixer (e.g. hifi_playback).
        if (targetSampleRateHz > 0) {
            val exactRateMixer = candidates.filter { !it.isBitPerfect && it.sampleRateHz == targetSampleRateHz }
            val picked = pickFromPool(exactRateMixer, targetSampleRateHz, targetBitDepth)
            if (picked != null) {
                return UsbMixerSelection(
                    candidate = picked,
                    mode = UsbMixerMode.HIFI_NATIVE_RATE,
                    requiresIntegerPcm = false,
                )
            }
        }

        return null
    }

    private fun pickFromPool(
        pool: List<UsbMixerCandidate>,
        targetSampleRateHz: Int,
        targetBitDepth: Int,
    ): UsbMixerCandidate? {
        if (pool.isEmpty()) return null

        val rateMatched = if (targetSampleRateHz > 0) {
            pool.filter { it.sampleRateHz == targetSampleRateHz }.ifEmpty {
                // If exact sample rate isn't supported, prefer the lowest rate above target, else highest available.
                val higher = pool.filter { it.sampleRateHz > targetSampleRateHz }
                if (higher.isNotEmpty()) {
                    val minHigher = higher.minOf { it.sampleRateHz }
                    higher.filter { it.sampleRateHz == minHigher }
                } else {
                    val maxAvailable = pool.maxOf { it.sampleRateHz }
                    pool.filter { it.sampleRateHz == maxAvailable }
                }
            }
        } else {
            pool
        }

        val preferredEncodings = when {
            targetBitDepth >= 32 -> listOf(ENC_PCM_32BIT, ENC_PCM_FLOAT, ENC_PCM_24BIT_PACKED, ENC_PCM_16BIT)
            targetBitDepth >= 24 -> listOf(ENC_PCM_24BIT_PACKED, ENC_PCM_32BIT, ENC_PCM_FLOAT, ENC_PCM_16BIT)
            else -> listOf(ENC_PCM_16BIT, ENC_PCM_24BIT_PACKED, ENC_PCM_32BIT, ENC_PCM_FLOAT)
        }

        for (enc in preferredEncodings) {
            val match = rateMatched.firstOrNull { it.encodingId == enc }
            if (match != null) return match
        }
        return rateMatched.firstOrNull()
    }
}
