package com.namnh.nichee.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UsbMixerFormatSelectorTest {

    @Test
    fun selectsExactBitPerfect24Bit96kHzAndRequiresIntegerPcm() {
        val candidates = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 44_100, true, false),
            UsbMixerCandidate(1, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 44_100, true, false),
            UsbMixerCandidate(2, UsbMixerFormatSelector.ENC_PCM_24BIT_PACKED, "PCM 24-bit", 96_000, true, false),
            UsbMixerCandidate(3, UsbMixerFormatSelector.ENC_PCM_32BIT, "PCM 32-bit", 192_000, true, false),
        )

        val picked = UsbMixerFormatSelector.selectBest(candidates, targetSampleRateHz = 96_000, targetBitDepth = 24)
        assertNotNull(picked)
        picked!!
        assertEquals(UsbMixerMode.BIT_PERFECT, picked.mode)
        assertEquals(2, picked.candidate.index)
        assertEquals(96_000, picked.candidate.sampleRateHz)
        assertTrue(picked.requiresIntegerPcm)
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
        // Mirrors Xiaomi 17T Pro hifi_playback port (mixerBehaviors: 0, dynamic sample rates).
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
        // Mirrors EPZ TP35 Pro on Xiaomi 17T Pro (16/24/32-bit x 44.1..192 kHz, mixer-only).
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
    fun returnsNullWhenEmptyOrNoMatchingDynamicRate() {
        assertNull(UsbMixerFormatSelector.selectBest(emptyList(), 96_000, 24))

        val mixerOnly48k = listOf(
            UsbMixerCandidate(0, UsbMixerFormatSelector.ENC_PCM_16BIT, "PCM 16-bit", 48_000, false, false),
        )
        assertNull(UsbMixerFormatSelector.selectBest(mixerOnly48k, targetSampleRateHz = 96_000, targetBitDepth = 24))
    }
}
