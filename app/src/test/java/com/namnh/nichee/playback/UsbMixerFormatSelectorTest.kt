package com.namnh.nichee.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbMixerFormatSelectorTest {

    @Test
    fun doesNotSelectBitPerfectOrDisableFloatFor24Bit96kHzSource() {
        // Media3 DefaultAudioSink routes 24/32-bit integer PCM through ToInt16PcmAudioProcessor when
        // enableFloatOutput=false, so 24-bit sources must NEVER disable float output or claim BIT_PERFECT.
        val candidates = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 44_100, true, false),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 44_100, true, false),
            UsbMixerCandidate(2, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 96_000, true, false),
            UsbMixerCandidate(3, UsbMixerFormatSelector.ENC_PCM_32BIT, "PCM 32-bit", 192_000, true, false),
        )

        val picked = UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 96_000, targetBitDepth = 24)
        assertNull(picked)
    }

    @Test
    fun selectsHifiNativeRateFor24BitWhenBitPerfectAndDefaultBothExist() {
        val candidates = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 96_000, true, false),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 96_000, false, false),
        )

        val picked = UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 96_000, targetBitDepth = 24)
        assertNotNull(picked)
        picked!!
        assertEquals(UsbMixerMode.HIFI_NATIVE_RATE, picked.mode)
        assertEquals(1, picked.candidate.index)
        assertFalse(picked.requiresIntegerPcm)
    }

    @Test
    fun rejectsBitPerfectWhenSampleRateDoesNotMatchAndFallsBackToExactRateHifiMixer() {
        val bpOnlyWrongRate = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 48_000, true, false),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 96_000, true, false),
        )
        assertNull(
            UsbMixerFormatSelector.selectBest(bpOnlyWrongRate, targetSampleRateHz = 44_100, targetBitDepth = 16),
        )

        val bpWrongRatePlusDefaultExact = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 48_000, true, false),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 44_100, false, false),
        )
        val picked = UsbMixerFormatSelector.selectBest(
            bpWrongRatePlusDefaultExact,
            targetSampleRateHz = 44_100,
            targetBitDepth = 16,
        )
        assertNotNull(picked)
        picked!!
        assertEquals(UsbMixerMode.HIFI_NATIVE_RATE, picked.mode)
        assertEquals(1, picked.candidate.index)
        assertFalse(picked.requiresIntegerPcm)
    }

    @Test
    fun rejectsBitPerfectWhenSampleRateOrBitDepthIsUnknown() {
        val candidates = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 44_100, true, false),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 48_000, true, false),
        )
        assertNull(UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 0, targetBitDepth = 16))
        assertNull(UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 44_100, targetBitDepth = 0))
        assertNull(UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 0, targetBitDepth = 0))
    }

    @Test
    fun rejectsBitPerfectWhen16BitSourceOnlyHas24BitBitPerfectCandidate() {
        val candidates = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 44_100, true, false),
        )
        assertNull(UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 44_100, targetBitDepth = 16))
    }

    @Test
    fun selectsExactBitPerfect16Bit44100Hz() {
        val candidates = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 44_100, true, false),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 96_000, true, false),
        )

        val picked = UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 44_100, targetBitDepth = 16)
        assertNotNull(picked)
        picked!!
        assertEquals(UsbMixerMode.BIT_PERFECT, picked.mode)
        assertEquals(0, picked.candidate.index)
        assertTrue(picked.requiresIntegerPcm)
    }

    @Test
    fun fallsBackToHifiNativeRateMixerWhenHalHasNoBitPerfectBehavior() {
        // Mirrors a USB hifi_playback port with mixerBehaviors = 0 and dynamic sample rates.
        val candidates = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_FLOAT, "PCM 32-bit float", 44_100, false, true),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 96_000, false, false),
            UsbMixerCandidate(2, UsbMixerFormatSelector.ENC_PCM_32BIT, "PCM 32-bit", 192_000, false, false),
        )

        val picked = UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 96_000, targetBitDepth = 24)
        assertNotNull(picked)
        picked!!
        assertEquals(UsbMixerMode.HIFI_NATIVE_RATE, picked.mode)
        assertEquals(1, picked.candidate.index)
        assertFalse(picked.requiresIntegerPcm)
    }

    @Test
    fun fallsBackToHifiNativeRate44100HzFor16BitFlacOnMixerOnlyUsbDac() {
        // Mirrors a USB-C DAC exposing 16/24/32-bit x 44.1..192 kHz with mixer-only behavior.
        val candidates = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 44_100, false, false),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 48_000, false, false),
            UsbMixerCandidate(2, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 44_100, false, false),
            UsbMixerCandidate(3, UsbMixerFormatSelector.ENC_PCM_32BIT, "PCM 32-bit", 192_000, false, false),
        )

        val picked = UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 44_100, targetBitDepth = 16)
        assertNotNull(picked)
        picked!!
        assertEquals(UsbMixerMode.HIFI_NATIVE_RATE, picked.mode)
        assertEquals(0, picked.candidate.index)
        assertEquals(44_100, picked.candidate.sampleRateHz)
        assertFalse(picked.requiresIntegerPcm)
    }

    @Test
    fun downgradesFromBitPerfectToHifiNativeRateOrDefaultWhenBitPerfectDisallowed() {
        val bpAndHifi = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 44_100, true, false),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 44_100, false, false),
        )
        val downgraded = UsbMixerFormatSelector.selectBest(
            candidates = bpAndHifi,
            targetSampleRateHz = 44_100,
            targetBitDepth = 16,
            allowBitPerfect = false,
        )
        assertNotNull(downgraded)
        downgraded!!
        assertEquals(UsbMixerMode.HIFI_NATIVE_RATE, downgraded.mode)
        assertEquals(1, downgraded.candidate.index)
        assertFalse(downgraded.requiresIntegerPcm)

        val bpOnly = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 44_100, true, false),
        )
        assertNull(
            UsbMixerFormatSelector.selectBest(
                candidates = bpOnly,
                targetSampleRateHz = 44_100,
                targetBitDepth = 16,
                allowBitPerfect = false,
            ),
        )
    }

    @Test
    fun returnsNullWhenEmptyOrNoMatchingDynamicRate() {
        assertNull(UsbMixerFormatSelector.selectBest(emptyList(), 96_000, 24))

        val mixerOnly48k = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 48_000, false, false),
        )
        assertNull(UsbMixerFormatSelector.selectBest(mixerOnly48k, targetSampleRateHz = 96_000, targetBitDepth = 24))
    }
}
