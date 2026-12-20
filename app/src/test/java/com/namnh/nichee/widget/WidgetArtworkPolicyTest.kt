package com.namnh.nichee.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetArtworkPolicyTest {

    @Test
    fun `large embedded FLAC covers are aggressively downsampled well below Binder limits`() {
        // 3000 / 16 = 187 (>= 144), while 3000 / 32 = 93 (< 144), so optimal power-of-2 sample size is 16.
        val sample = WidgetArtworkPolicy.computeInSampleSize(srcWidth = 3000, srcHeight = 3000)
        assertEquals(16, sample)
        assertTrue(3000 / sample >= WidgetArtworkPolicy.MAX_ARTWORK_PX)
        assertTrue(3000 / (sample * 2) < WidgetArtworkPolicy.MAX_ARTWORK_PX)

        val (targetW, targetH) = WidgetArtworkPolicy.computeTargetDimensions(srcWidth = 187, srcHeight = 187)
        assertEquals(WidgetArtworkPolicy.MAX_ARTWORK_PX, targetW)
        assertEquals(WidgetArtworkPolicy.MAX_ARTWORK_PX, targetH)
        // ARGB_8888 payload must stay far under Android's 1 MB Binder IPC transaction limit
        val payloadBytes = targetW * targetH * 4
        assertTrue("Expected < 128 KB, got $payloadBytes", payloadBytes < 128 * 1024)
    }

    @Test
    fun `small artwork preserves native size without upscaling`() {
        assertEquals(1, WidgetArtworkPolicy.computeInSampleSize(srcWidth = 100, srcHeight = 100))
        assertEquals(100 to 100, WidgetArtworkPolicy.computeTargetDimensions(srcWidth = 100, srcHeight = 100))
    }

    @Test
    fun `snapshot hasTrack reflects idle vs active track cleanly`() {
        assertFalse(WidgetPlaybackSnapshot().hasTrack)
        assertTrue(WidgetPlaybackSnapshot(title = "Let It Rock", artist = "Bon Jovi").hasTrack)
    }
}
