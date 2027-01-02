package com.namnh.nichee.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

enum class BiquadFilterType {
    PEAKING,
    LOW_SHELF,
    HIGH_SHELF,
}

enum class EqualizerMode {
    GRAPHIC_10_BAND,
    PARAMETRIC,
}

data class EqualizerBand(
    val frequencyHz: Double,
    val gainDb: Float,
    val q: Double = EqualizerDefaults.GRAPHIC_Q,
    val type: BiquadFilterType = BiquadFilterType.PEAKING,
)

data class EqualizerPreset(
    val id: String,
    val name: String,
    val isBuiltIn: Boolean = true,
    val mode: EqualizerMode = EqualizerMode.GRAPHIC_10_BAND,
    val preampDb: Float = 0f,
    val bandGainsDb: List<Float> = EqualizerDefaults.FLAT_BANDS,
    val parametricBands: List<EqualizerBand> = emptyList(),
)

data class EqualizerConfig(
    val enabled: Boolean = false,
    val mode: EqualizerMode = EqualizerMode.GRAPHIC_10_BAND,
    val preampDb: Float = 0f,
    val bandGainsDb: List<Float> = EqualizerDefaults.FLAT_BANDS,
    val activePresetId: String = EqualizerPresets.FLAT_ID,
    val parametricProfileName: String = "",
    val parametricPreampDb: Float = 0f,
    val parametricBands: List<EqualizerBand> = emptyList(),
    val balance: Float = 0f,
    val monoEnabled: Boolean = false,
) {
    val normalizedBalance: Float
        get() = balance.coerceIn(-1f, 1f).let { if (abs(it) < 0.005f) 0f else it }

    val hasChannelDsp: Boolean
        get() = monoEnabled || abs(normalizedBalance) >= 0.005f

    val hasToneDsp: Boolean
        get() = enabled && (abs(activePreampDb) >= 0.05f || activeBands().any { abs(it.gainDb) >= 0.05f })
    val activePreampDb: Float
        get() = when (mode) {
            EqualizerMode.GRAPHIC_10_BAND -> preampDb.coerceIn(
                EqualizerDefaults.MIN_GAIN_DB,
                EqualizerDefaults.MAX_GAIN_DB,
            )
            EqualizerMode.PARAMETRIC -> parametricPreampDb.coerceIn(
                EqualizerDefaults.PARAMETRIC_MIN_PREAMP_DB,
                EqualizerDefaults.MAX_GAIN_DB,
            )
        }

    fun activeBands(): List<EqualizerBand> = when (mode) {
        EqualizerMode.GRAPHIC_10_BAND -> EqualizerDefaults.GRAPHIC_FREQUENCIES_HZ.mapIndexed { idx, freq ->
            val filterType = when (idx) {
                0 -> BiquadFilterType.LOW_SHELF
                EqualizerDefaults.GRAPHIC_FREQUENCIES_HZ.lastIndex -> BiquadFilterType.HIGH_SHELF
                else -> BiquadFilterType.PEAKING
            }
            EqualizerBand(
                frequencyHz = freq,
                gainDb = (bandGainsDb.getOrNull(idx) ?: 0f)
                    .coerceIn(EqualizerDefaults.MIN_GAIN_DB, EqualizerDefaults.MAX_GAIN_DB),
                q = if (filterType == BiquadFilterType.PEAKING) {
                    EqualizerDefaults.GRAPHIC_Q
                } else {
                    EqualizerDefaults.SHELF_Q
                },
                type = filterType,
            )
        }

        EqualizerMode.PARAMETRIC -> parametricBands
    }

    /**
     * True when EQ, L/R Balance, and Mono all have zero net effect and can be bypassed with
     * 0 CPU overhead and 100% bit-exact pass-through.
     */
    fun isEffectivelyFlat(): Boolean = !hasToneDsp && !hasChannelDsp
}

object EqualizerDefaults {
    const val MIN_GAIN_DB = -12f
    const val MAX_GAIN_DB = 12f
    const val PARAMETRIC_MIN_PREAMP_DB = -20f
    const val GRAPHIC_Q = 1.414
    const val SHELF_Q = 0.707

    val GRAPHIC_FREQUENCIES_HZ = doubleArrayOf(
        31.0,
        62.0,
        125.0,
        250.0,
        500.0,
        1_000.0,
        2_000.0,
        4_000.0,
        8_000.0,
        16_000.0,
    )

    val GRAPHIC_LABELS = listOf(
        "31",
        "62",
        "125",
        "250",
        "500",
        "1k",
        "2k",
        "4k",
        "8k",
        "16k",
    )

    val FLAT_BANDS = List(GRAPHIC_FREQUENCIES_HZ.size) { 0f }

    /**
     * Parses a user-typed dB string (accepts both '.' and ',' decimals and optional leading '+').
     * Returns null when empty, malformed, or outside [[minDb], [maxDb]] so callers revert to the old value.
     */
    fun parseGainInput(raw: String, minDb: Float = MIN_GAIN_DB, maxDb: Float = MAX_GAIN_DB): Float? {
        val normalized = raw.trim().replace(',', '.')
        if (normalized.isEmpty()) return null
        val parsed = normalized.toFloatOrNull() ?: return null
        if (!parsed.isFinite()) return null
        if (parsed < minDb - 0.0001f || parsed > maxDb + 0.0001f) return null
        val rounded = kotlin.math.round(parsed * 10f) / 10f
        return if (abs(rounded) < 0.05f) 0f else rounded.coerceIn(minDb, maxDb)
    }
}

object EqualizerPresets {
    const val FLAT_ID = "builtin_flat"
    const val CUSTOM_ID = "custom"

    val builtIn: List<EqualizerPreset> = listOf(
        EqualizerPreset(
            id = FLAT_ID,
            name = "Flat",
            preampDb = 0f,
            bandGainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        ),
        EqualizerPreset(
            id = "builtin_bass_boost",
            name = "Bass Boost",
            preampDb = -3.0f,
            bandGainsDb = listOf(4.5f, 3.5f, 2.0f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0f),
        ),
        EqualizerPreset(
            id = "builtin_vocal",
            name = "Vocal",
            preampDb = -2.5f,
            bandGainsDb = listOf(-1.5f, -1.0f, 0f, 1.5f, 3.0f, 3.5f, 2.5f, 1.0f, 0f, -0.5f),
        ),
        EqualizerPreset(
            id = "builtin_acoustic",
            name = "Acoustic",
            preampDb = -1.5f,
            bandGainsDb = listOf(1.5f, 1.0f, 0.5f, 0f, 0.5f, 1.5f, 2.0f, 2.5f, 2.0f, 1.0f),
        ),
        EqualizerPreset(
            id = "builtin_rock",
            name = "Rock",
            preampDb = -2.5f,
            bandGainsDb = listOf(3.0f, 2.0f, 0.5f, -1.0f, -0.5f, 0.5f, 2.0f, 3.0f, 2.5f, 1.5f),
        ),
        EqualizerPreset(
            id = "builtin_classical",
            name = "Classical",
            preampDb = -1.5f,
            bandGainsDb = listOf(1.0f, 0.5f, 0f, 0f, 0f, 0f, 0.5f, 1.5f, 2.5f, 2.0f),
        ),
        EqualizerPreset(
            id = "builtin_electronic",
            name = "Electronic",
            preampDb = -3.0f,
            bandGainsDb = listOf(4.0f, 3.0f, 1.0f, -0.5f, -1.0f, 0f, 1.5f, 2.5f, 3.0f, 2.0f),
        ),
        EqualizerPreset(
            id = "builtin_late_night",
            name = "Late Night",
            preampDb = -1.0f,
            bandGainsDb = listOf(2.0f, 1.5f, 0.5f, 0f, 0f, 0f, -0.5f, -1.5f, -2.5f, -3.5f),
        ),
    )
}

/**
 * Normalized 2nd-order IIR biquad coefficients (RBJ Audio EQ Cookbook) computed in 64-bit Double
 * precision so low-frequency filters (31-62 Hz) remain numerically rock-solid even at 192 kHz.
 */
data class BiquadCoefficients(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
    /**
     * Evaluates the exact analytical magnitude response in dB at [frequencyHz] for [sampleRateHz].
     * Used for both the live EQ response curve UI and unit tests.
     */
    fun magnitudeDbAt(frequencyHz: Double, sampleRateHz: Int): Double {
        if (sampleRateHz <= 0 || frequencyHz <= 0.0) return 0.0
        val w = 2.0 * PI * frequencyHz / sampleRateHz.toDouble()
        return magnitudeDbAtTrig(
            cosW = cos(w),
            sinW = sin(w),
            cos2W = cos(2.0 * w),
            sin2W = sin(2.0 * w),
        )
    }

    /**
     * Fast overload using precomputed trig terms for repeated UI response curve rendering.
     */
    fun magnitudeDbAtTrig(cosW: Double, sinW: Double, cos2W: Double, sin2W: Double): Double {
        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -(b1 * sinW + b2 * sin2W)
        val denRe = 1.0 + a1 * cosW + a2 * cos2W
        val denIm = -(a1 * sinW + a2 * sin2W)

        val mag = hypot(numRe, numIm) / hypot(denRe, denIm).coerceAtLeast(1e-12)
        return 20.0 * log10(mag.coerceAtLeast(1e-12))
    }

    companion object {
        val IDENTITY = BiquadCoefficients(1.0, 0.0, 0.0, 0.0, 0.0)

        fun design(band: EqualizerBand, sampleRateHz: Int): BiquadCoefficients {
            if (sampleRateHz <= 0 || abs(band.gainDb) < 0.05f) return IDENTITY
            val nyquistSafe = sampleRateHz * 0.48
            val fc = band.frequencyHz.coerceIn(10.0, nyquistSafe)
            val q = band.q.coerceIn(0.1, 18.0)
            val gainDb = band.gainDb.toDouble().coerceIn(-24.0, 24.0)

            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * fc / sampleRateHz.toDouble()
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)

            val b0: Double
            val b1: Double
            val b2: Double
            val a0: Double
            val a1: Double
            val a2: Double

            when (band.type) {
                BiquadFilterType.PEAKING -> {
                    b0 = 1.0 + alpha * a
                    b1 = -2.0 * cosW0
                    b2 = 1.0 - alpha * a
                    a0 = 1.0 + alpha / a
                    a1 = -2.0 * cosW0
                    a2 = 1.0 - alpha / a
                }

                BiquadFilterType.LOW_SHELF -> {
                    val shelfAlpha = sinW0 / (2.0 * band.q.coerceIn(0.2, 4.0))
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * shelfAlpha
                    b0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
                    b2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
                    a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
                    a2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha
                }

                BiquadFilterType.HIGH_SHELF -> {
                    val shelfAlpha = sinW0 / (2.0 * band.q.coerceIn(0.2, 4.0))
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * shelfAlpha
                    b0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
                    b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
                    b2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
                    a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
                    a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
                    a2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha
                }
            }

            return BiquadCoefficients(
                b0 = b0 / a0,
                b1 = b1 / a0,
                b2 = b2 / a0,
                a1 = a1 / a0,
                a2 = a2 / a0,
            )
        }
    }
}

/**
 * Multi-channel 64-bit Double Direct Form II Transposed biquad filter cascade.
 * Zero allocations on the audio thread during [processSample].
 */
class EqualizerDspBank {
    private var sampleRateHz: Int = 48_000
    private var channelCount: Int = 2
    private var preampLinear: Double = 1.0
    private var targetPreampLinear: Double = 1.0
    private var preampStepPerFrame: Double = 0.0
    private var preampRampFramesRemaining: Int = 0
    private var leftGain: Double = 1.0
    private var targetLeftGain: Double = 1.0
    private var leftGainStep: Double = 0.0
    private var rightGain: Double = 1.0
    private var targetRightGain: Double = 1.0
    private var rightGainStep: Double = 0.0
    private var monoMix: Double = 0.0
    private var targetMonoMix: Double = 0.0
    private var monoMixStep: Double = 0.0
    private var channelRampFramesRemaining: Int = 0
    private var activeFilters: Array<BiquadCoefficients> = emptyArray()
    private var activeBandMask: BooleanArray = BooleanArray(0)
    private var z1: DoubleArray = DoubleArray(0)
    private var z2: DoubleArray = DoubleArray(0)

    fun configure(sampleRateHz: Int, channelCount: Int, config: EqualizerConfig, resetStates: Boolean) {
        val safeRate = sampleRateHz.coerceAtLeast(8_000)
        val safeChannels = channelCount.coerceIn(1, 8)
        // Keep every band pinned to its fixed slot index (0 dB -> IDENTITY) when EQ is enabled so
        // dragging a slider across 0 dB never shifts slot indices or resets active z1/z2 states.
        // When EQ is disabled (e.g. only Balance/Mono active), run zero tone filters at 0 dB preamp.
        val filters = if (config.enabled) {
            config.activeBands()
                .map { BiquadCoefficients.design(it, safeRate) }
                .toTypedArray()
        } else {
            emptyArray()
        }

        val layoutChanged = safeRate != this.sampleRateHz ||
            safeChannels != this.channelCount ||
            filters.size != activeFilters.size

        this.sampleRateHz = safeRate
        this.channelCount = safeChannels
        val desiredPreamp = if (config.enabled) {
            10.0.pow(config.activePreampDb.toDouble() / 20.0)
        } else {
            1.0
        }
        val bal = config.normalizedBalance.toDouble()
        val desiredLeftGain = if (bal > 0.0) (1.0 - bal).coerceIn(0.0, 1.0) else 1.0
        val desiredRightGain = if (bal < 0.0) (1.0 + bal).coerceIn(0.0, 1.0) else 1.0
        val desiredMonoMix = if (config.monoEnabled) 1.0 else 0.0
        this.activeFilters = filters
        this.activeBandMask = BooleanArray(filters.size) { i ->
            val c = filters[i]
            c.b0 != 1.0 || c.b1 != 0.0 || c.b2 != 0.0 || c.a1 != 0.0 || c.a2 != 0.0
        }

        if (layoutChanged || resetStates) {
            this.preampLinear = desiredPreamp
            this.targetPreampLinear = desiredPreamp
            this.preampStepPerFrame = 0.0
            this.preampRampFramesRemaining = 0
            this.leftGain = desiredLeftGain
            this.targetLeftGain = desiredLeftGain
            this.leftGainStep = 0.0
            this.rightGain = desiredRightGain
            this.targetRightGain = desiredRightGain
            this.rightGainStep = 0.0
            this.monoMix = desiredMonoMix
            this.targetMonoMix = desiredMonoMix
            this.monoMixStep = 0.0
            this.channelRampFramesRemaining = 0
            val totalSlots = filters.size * safeChannels
            z1 = DoubleArray(totalSlots)
            z2 = DoubleArray(totalSlots)
        } else {
            val rampFrames = (safeRate / 200).coerceIn(64, 1024)
            if (abs(desiredPreamp - this.preampLinear) > 1e-6) {
                // Smooth ~5 ms linear preamp slew on live preset/preamp changes to avoid audible step clicks.
                this.targetPreampLinear = desiredPreamp
                this.preampStepPerFrame = (desiredPreamp - this.preampLinear) / rampFrames.toDouble()
                this.preampRampFramesRemaining = rampFrames
            } else {
                this.preampLinear = desiredPreamp
                this.targetPreampLinear = desiredPreamp
                this.preampStepPerFrame = 0.0
                this.preampRampFramesRemaining = 0
            }

            val channelChanged = abs(desiredLeftGain - this.leftGain) > 1e-6 ||
                abs(desiredRightGain - this.rightGain) > 1e-6 ||
                abs(desiredMonoMix - this.monoMix) > 1e-6
            if (channelChanged) {
                this.targetLeftGain = desiredLeftGain
                this.targetRightGain = desiredRightGain
                this.targetMonoMix = desiredMonoMix
                this.leftGainStep = (desiredLeftGain - this.leftGain) / rampFrames.toDouble()
                this.rightGainStep = (desiredRightGain - this.rightGain) / rampFrames.toDouble()
                this.monoMixStep = (desiredMonoMix - this.monoMix) / rampFrames.toDouble()
                this.channelRampFramesRemaining = rampFrames
            } else {
                this.leftGain = desiredLeftGain
                this.targetLeftGain = desiredLeftGain
                this.rightGain = desiredRightGain
                this.targetRightGain = desiredRightGain
                this.monoMix = desiredMonoMix
                this.targetMonoMix = desiredMonoMix
                this.leftGainStep = 0.0
                this.rightGainStep = 0.0
                this.monoMixStep = 0.0
                this.channelRampFramesRemaining = 0
            }
        }
    }

    fun resetState() {
        z1.fill(0.0)
        z2.fill(0.0)
        preampLinear = targetPreampLinear
        preampStepPerFrame = 0.0
        preampRampFramesRemaining = 0
        leftGain = targetLeftGain
        rightGain = targetRightGain
        monoMix = targetMonoMix
        leftGainStep = 0.0
        rightGainStep = 0.0
        monoMixStep = 0.0
        channelRampFramesRemaining = 0
    }

    private fun advanceFrameRamps() {
        if (preampRampFramesRemaining > 0) {
            preampRampFramesRemaining--
            preampLinear = if (preampRampFramesRemaining == 0) {
                targetPreampLinear
            } else {
                preampLinear + preampStepPerFrame
            }
        }
        if (channelRampFramesRemaining > 0) {
            channelRampFramesRemaining--
            if (channelRampFramesRemaining == 0) {
                leftGain = targetLeftGain
                rightGain = targetRightGain
                monoMix = targetMonoMix
            } else {
                leftGain += leftGainStep
                rightGain += rightGainStep
                monoMix += monoMixStep
            }
        }
    }

    /**
     * Processes a stereo frame `(inputL, inputR)` through 64-bit biquad tone filtering,
     * optional unity-gain Mono downmix (`0.5 * (L + R)`), and attenuation-only L/R Balance.
     * Writes `[outL, outR]` into [outPair] with zero heap allocations.
     */
    fun processStereoFrame(inputL: Double, inputR: Double, outPair: DoubleArray) {
        advanceFrameRamps()
        var outL = applyToneChain(inputL, channel = 0)
        var outR = applyToneChain(inputR, channel = 1)
        val m = monoMix
        if (m > 0.0) {
            val mid = 0.5 * (outL + outR)
            if (m >= 1.0) {
                outL = mid
                outR = mid
            } else {
                outL += (mid - outL) * m
                outR += (mid - outR) * m
            }
        }
        outPair[0] = outL * leftGain
        outPair[1] = outR * rightGain
    }

    fun processSample(input: Double, channel: Int): Double {
        if (channel == 0) {
            advanceFrameRamps()
        }
        val toned = applyToneChain(input, channel)
        return when {
            channelCount >= 2 && channel == 0 -> toned * leftGain
            channelCount >= 2 && channel == 1 -> toned * rightGain
            else -> toned
        }
    }

    private fun applyToneChain(input: Double, channel: Int): Double {
        val filters = activeFilters
        val mask = activeBandMask
        if (filters.isEmpty() && preampLinear == 1.0) return input
        var x = input * preampLinear
        val chCount = channelCount
        val ch = if (channel < chCount) channel else 0
        for (i in filters.indices) {
            if (!mask[i]) continue
            val c = filters[i]
            val slot = i * chCount + ch
            val y = c.b0 * x + z1[slot]
            z1[slot] = c.b1 * x - c.a1 * y + z2[slot]
            z2[slot] = c.b2 * x - c.a2 * y
            x = y
        }
        // Gentle transparent soft-knee limiter above ±0.985 to prevent harsh digital clipping on boosts
        return if (abs(x) <= SOFT_CLIP_KNEE) {
            x
        } else {
            val sign = if (x >= 0.0) 1.0 else -1.0
            val excess = (abs(x) - SOFT_CLIP_KNEE) / (1.0 - SOFT_CLIP_KNEE)
            sign * (SOFT_CLIP_KNEE + (1.0 - SOFT_CLIP_KNEE) * tanh(excess))
        }
    }

    companion object {
        private const val SOFT_CLIP_KNEE = 0.985

        /**
         * Computes the total combined frequency response (Preamp + all bands) in dB at [frequencyHz]
         * for drawing the live EQ curve in UI.
         */
        fun combinedMagnitudeDb(config: EqualizerConfig, frequencyHz: Double, sampleRateHz: Int = 48_000): Double {
            if (!config.enabled) return 0.0
            var totalDb = config.activePreampDb.toDouble()
            config.activeBands().forEach { band ->
                if (abs(band.gainDb) >= 0.05f) {
                    totalDb += BiquadCoefficients.design(band, sampleRateHz)
                        .magnitudeDbAt(frequencyHz, sampleRateHz)
                }
            }
            return totalDb
        }
    }
}
