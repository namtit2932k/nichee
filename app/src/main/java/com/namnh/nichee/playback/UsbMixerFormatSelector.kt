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
 * 1. True MIXER_BEHAVIOR_BIT_PERFECT ONLY when source is 16-bit, sample rate is known (> 0) and
 *    matches exactly, and the hardware exposes a PCM 16-bit bit-perfect mixer candidate.
 *    (Media3 DefaultAudioSink routes 24/32-bit integer PCM through ToInt16PcmAudioProcessor when
 *    enableFloatOutput=false, so 24/32-bit sources must keep float output instead of disabling it.
 *    Note: 32-bit integer sources sent through 32-bit float are not bit-exact due to 24-bit mantissa;
 *    native 24/32-bit integer AudioSink output is tracked as a separate future proposal.)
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
        allowBitPerfect: Boolean = true,
    ): UsbMixerSelection? {
        if (candidates.isEmpty() || targetSampleRateHz <= 0) return null

        // Strict BIT_PERFECT gate: only 16-bit source + exact known sample rate + PCM 16-bit BP candidate,
        // and skipped when integer-PCM AudioSink creation already failed and fell back to float.
        if (allowBitPerfect && targetBitDepth == 16) {
            val exactBitPerfect16 = candidates.firstOrNull { candidate ->
                candidate.isBitPerfect &&
                    candidate.sampleRateHz == targetSampleRateHz &&
                    candidate.encodingId == ENC_PCM_16BIT
            }
            if (exactBitPerfect16 != null) {
                return UsbMixerSelection(
                    candidate = exactBitPerfect16,
                    mode = UsbMixerMode.BIT_PERFECT,
                    requiresIntegerPcm = true,
                )
            }
        }

        // Try exact sample-rate non-bit-perfect USB mixer (e.g. hifi_playback) while keeping float output.
        val exactRateMixer = candidates.filter { !it.isBitPerfect && it.sampleRateHz == targetSampleRateHz }
        val picked = pickByPreferredEncoding(exactRateMixer, targetBitDepth)
        if (picked != null) {
            return UsbMixerSelection(
                candidate = picked,
                mode = UsbMixerMode.HIFI_NATIVE_RATE,
                requiresIntegerPcm = false,
            )
        }

        return null
    }

    private fun pickByPreferredEncoding(
        pool: List<UsbMixerCandidate>,
        targetBitDepth: Int,
    ): UsbMixerCandidate? {
        if (pool.isEmpty()) return null

        val preferredEncodings = when {
            targetBitDepth >= 32 -> listOf(ENC_PCM_32BIT, ENC_PCM_FLOAT, ENC_PCM_24BIT_PACKED, ENC_PCM_16BIT)
            targetBitDepth >= 24 -> listOf(ENC_PCM_24BIT_PACKED, ENC_PCM_32BIT, ENC_PCM_FLOAT, ENC_PCM_16BIT)
            else -> listOf(ENC_PCM_16BIT, ENC_PCM_24BIT_PACKED, ENC_PCM_32BIT, ENC_PCM_FLOAT)
        }

        for (enc in preferredEncodings) {
            val match = pool.firstOrNull { it.encodingId == enc }
            if (match != null) return match
        }
        return pool.firstOrNull()
    }
}
