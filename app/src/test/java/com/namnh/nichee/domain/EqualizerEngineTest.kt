package com.namnh.nichee.domain

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerEngineTest {

    @Test
    fun `peaking filter achieves target dB gain at center frequency`() {
        val band = EqualizerBand(
            frequencyHz = 1_000.0,
            gainDb = 6.0f,
            q = 1.414,
            type = BiquadFilterType.PEAKING,
        )
        val coeffs = BiquadCoefficients.design(band, sampleRateHz = 48_000)
        assertEquals(6.0, coeffs.magnitudeDbAt(1_000.0, 48_000), 0.05)
        // Far away from center frequency stays near 0 dB
        assertEquals(0.0, coeffs.magnitudeDbAt(30.0, 48_000), 0.25)
    }

    @Test
    fun `low shelf and high shelf filters match expected shelving response`() {
        val lowShelf = BiquadCoefficients.design(
            EqualizerBand(frequencyHz = 100.0, gainDb = 6.0f, q = 0.707, type = BiquadFilterType.LOW_SHELF),
            sampleRateHz = 48_000,
        )
        assertTrue(lowShelf.magnitudeDbAt(20.0, 48_000) > 5.5)
        assertEquals(0.0, lowShelf.magnitudeDbAt(10_000.0, 48_000), 0.1)

        val highShelf = BiquadCoefficients.design(
            EqualizerBand(frequencyHz = 10_000.0, gainDb = -4.0f, q = 0.707, type = BiquadFilterType.HIGH_SHELF),
            sampleRateHz = 96_000,
        )
        assertTrue(highShelf.magnitudeDbAt(30_000.0, 96_000) < -3.5)
        assertEquals(0.0, highShelf.magnitudeDbAt(200.0, 96_000), 0.1)
    }

    @Test
    fun `64-bit biquad bank stays numerically stable at 31 Hz on 192 kHz Hi-Res stream`() {
        val bank = EqualizerDspBank()
        val config = EqualizerConfig(
            enabled = true,
            mode = EqualizerMode.GRAPHIC_10_BAND,
            preampDb = -3.0f,
            bandGainsDb = listOf(8.0f, 6.0f, 3.0f, 0f, -2.0f, 0f, 2.0f, 4.0f, 5.0f, 6.0f),
        )
        bank.configure(sampleRateHz = 192_000, channelCount = 2, config = config, resetStates = true)

        var maxAbs = 0.0
        for (i in 0 until 20_000) {
            val sample = 0.25 * sin(2.0 * PI * 31.0 * i / 192_000.0)
            val outL = bank.processSample(sample, channel = 0)
            val outR = bank.processSample(sample, channel = 1)
            assertFalse("Left output became NaN/Infinite at sample $i", outL.isNaN() || outL.isInfinite())
            assertFalse("Right output became NaN/Infinite at sample $i", outR.isNaN() || outR.isInfinite())
            maxAbs = maxOf(maxAbs, abs(outL), abs(outR))
        }
        assertTrue("Output must stay safely within [-1.0, 1.0], got $maxAbs", maxAbs <= 1.0)
        assertTrue("Signal must pass through non-zero, got $maxAbs", maxAbs > 0.1)
    }

    @Test
    fun `flat or disabled config reports isEffectivelyFlat for zero-overhead bypass`() {
        assertTrue(EqualizerConfig(enabled = false, preampDb = 6f).isEffectivelyFlat())
        assertTrue(
            EqualizerConfig(
                enabled = true,
                preampDb = 0f,
                bandGainsDb = EqualizerDefaults.FLAT_BANDS,
            ).isEffectivelyFlat(),
        )
        assertFalse(EqualizerConfig(enabled = true, preampDb = -2f).isEffectivelyFlat())
        assertFalse(
            EqualizerConfig(
                enabled = true,
                bandGainsDb = listOf(3f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            ).isEffectivelyFlat(),
        )
        // L/R Balance and Mono are active DSP even when 10-band EQ switch is OFF
        assertFalse(EqualizerConfig(enabled = false, balance = -0.35f).isEffectivelyFlat())
        assertFalse(EqualizerConfig(enabled = false, monoEnabled = true).isEffectivelyFlat())
    }

    @Test
    fun `graphic shelf bands use maximally flat Butterworth Q without undershoot dip`() {
        val bassBoost = EqualizerPresets.builtIn.first { it.id == "builtin_bass_boost" }
        val config = EqualizerConfig(
            enabled = true,
            mode = EqualizerMode.GRAPHIC_10_BAND,
            preampDb = bassBoost.preampDb,
            bandGainsDb = bassBoost.bandGainsDb,
        )
        val shelfBand = config.activeBands().first()
        assertEquals(EqualizerDefaults.SHELF_Q, shelfBand.q, 0.001)

        // Response between 31 Hz and 125 Hz must stay smoothly above the 125 Hz level (no resonant undershoot dip)
        val mag62 = EqualizerDspBank.combinedMagnitudeDb(config, 62.0, 48_000)
        val mag125 = EqualizerDspBank.combinedMagnitudeDb(config, 125.0, 48_000)
        val mag1k = EqualizerDspBank.combinedMagnitudeDb(config, 1_000.0, 48_000)
        assertTrue("Expected 62 Hz ($mag62 dB) > 125 Hz ($mag125 dB) without shelf dip", mag62 > mag125)
        assertTrue("Expected 125 Hz ($mag125 dB) > 1 kHz ($mag1k dB)", mag125 > mag1k)
    }

    @Test
    fun `parseGainInput validates decimal input and rejects out-of-range or invalid text`() {
        assertEquals(3.5f, EqualizerDefaults.parseGainInput("3.5")!!, 0.001f)
        assertEquals(-2.4f, EqualizerDefaults.parseGainInput(" -2,4 ")!!, 0.001f)
        assertEquals(12.0f, EqualizerDefaults.parseGainInput("+12")!!, 0.001f)
        assertEquals(-12.0f, EqualizerDefaults.parseGainInput("-12.0")!!, 0.001f)
        assertEquals(0.0f, EqualizerDefaults.parseGainInput("-0.0")!!, 0.001f)
        assertEquals(1.3f, EqualizerDefaults.parseGainInput("1.26")!!, 0.001f)

        // Invalid or out-of-range must return null so UI reverts to previous value
        assertEquals(null, EqualizerDefaults.parseGainInput(""))
        assertEquals(null, EqualizerDefaults.parseGainInput("   "))
        assertEquals(null, EqualizerDefaults.parseGainInput("abc"))
        assertEquals(null, EqualizerDefaults.parseGainInput("1.2.3"))
        assertEquals(null, EqualizerDefaults.parseGainInput("12.1"))
        assertEquals(null, EqualizerDefaults.parseGainInput("-15"))
        assertEquals(null, EqualizerDefaults.parseGainInput("NaN"))
    }

    @Test
    fun `parametric preamp allows AutoEQ negative headroom down to -20 dB without clamping to -12 dB`() {
        val config = EqualizerConfig(
            enabled = true,
            mode = EqualizerMode.PARAMETRIC,
            parametricPreampDb = -16.5f,
            parametricBands = listOf(EqualizerBand(frequencyHz = 100.0, gainDb = 8.0f, q = 1.0)),
        )
        assertEquals(-16.5f, config.activePreampDb, 0.001f)
        val minParametric = EqualizerDefaults.PARAMETRIC_MIN_PREAMP_DB
        assertEquals(-16.5f, EqualizerDefaults.parseGainInput("-16.5", minDb = minParametric)!!, 0.001f)
        assertEquals(null, EqualizerDefaults.parseGainInput("-20.5", minDb = minParametric))
    }

    @Test
    fun `crossing 0 dB on one band while another band is active produces no click jump`() {
        val sampleRate = 48_000
        val freqHz = 100.0
        val amplitude = 0.30
        val bank = EqualizerDspBank()

        // Band 1 (62 Hz) holds +6 dB (large filter state), band 5 (1 kHz) starts at +0.5 dB
        val beforeBands = EqualizerDefaults.FLAT_BANDS.toMutableList().apply {
            this[1] = 6.0f
            this[5] = 0.5f
        }
        val afterBands = EqualizerDefaults.FLAT_BANDS.toMutableList().apply {
            this[1] = 6.0f
            this[5] = 0.0f // Crosses 0 dB
        }

        bank.configure(
            sampleRateHz = sampleRate,
            channelCount = 2,
            config = EqualizerConfig(enabled = true, bandGainsDb = beforeBands),
            resetStates = true,
        )

        var prevOutL = 0.0
        var maxNormalJump = 0.0
        val preFrames = 2_400 // 50ms -> lands cleanly at steady-state non-zero wave phase
        for (i in 0 until preFrames) {
            val s = amplitude * sin(2.0 * PI * freqHz * i / sampleRate.toDouble())
            val outL = bank.processSample(s, 0)
            bank.processSample(s, 1)
            if (i > 600) {
                maxNormalJump = maxOf(maxNormalJump, abs(outL - prevOutL))
            }
            prevOutL = outL
        }

        // Now cross band 5 to 0.0 dB mid-stream without resetting active filter states
        bank.configure(
            sampleRateHz = sampleRate,
            channelCount = 2,
            config = EqualizerConfig(enabled = true, bandGainsDb = afterBands),
            resetStates = false,
        )

        var maxTransitionJump = 0.0
        for (i in preFrames until preFrames + 256) {
            val s = amplitude * sin(2.0 * PI * freqHz * i / sampleRate.toDouble())
            val outL = bank.processSample(s, 0)
            bank.processSample(s, 1)
            maxTransitionJump = maxOf(maxTransitionJump, abs(outL - prevOutL))
            prevOutL = outL
        }

        // Threshold: 3x normal 100 Hz steady-state sample step (~0.008 -> limit 0.025).
        // Dropping band 5 and resetting z1/z2 creates a > 0.15 step discontinuity.
        val maxAllowedJump = maxOf(maxNormalJump * 3.0, 0.025)
        assertTrue(
            "Click detected when crossing 0 dB: maxTransitionJump=$maxTransitionJump > allowed=$maxAllowedJump (normal=$maxNormalJump)",
            maxTransitionJump <= maxAllowedJump,
        )
    }
}
