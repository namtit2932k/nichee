package com.namnh.nichee.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumAmbientColorExtractorTest {

    @Test
    fun `extractDominantAccentArgb picks vibrant dominant hue over dark or neutral backgrounds`() {
        // 70% dark charcoal background + 30% rich emerald green artwork subject
        val darkBg = 0xFF141414.toInt()
        val emerald = 0xFF1FA866.toInt()
        val pixels = IntArray(1000) { idx -> if (idx < 700) darkBg else emerald }

        val extracted = AlbumAmbientColorExtractor.extractDominantAccentArgb(pixels)
        assertNotNull(extracted)
        val (h, s, _) = AlbumAmbientColorExtractor.rgbToHsv(extracted!!)
        // Emerald hue is around 150 degrees
        assertTrue("Expected green hue around 150 deg, got $h", h in 130.0..170.0)
        assertTrue("Expected vibrant saturation, got $s", s > 0.5)
    }

    @Test
    fun `extractDominantAccentArgb returns null for monochrome, near-black, or empty artwork`() {
        assertNull(AlbumAmbientColorExtractor.extractDominantAccentArgb(IntArray(0)))
        // Pure B&W cover (e.g. black & white minimalist album art)
        val bwPixels = IntArray(500) { idx -> if (idx % 2 == 0) 0xFF101010.toInt() else 0xFFE8E8E8.toInt() }
        assertNull(AlbumAmbientColorExtractor.extractDominantAccentArgb(bwPixels))
        // Mostly gray with tiny 1% red speck below threshold
        val mostlyGray = IntArray(1000) { idx -> if (idx < 10) 0xFFFF0000.toInt() else 0xFF777777.toInt() }
        assertNull(AlbumAmbientColorExtractor.extractDominantAccentArgb(mostlyGray))
    }

    @Test
    fun `shapeForTheme constrains brightness and saturation safely for both Dark and Light surfaces`() {
        val neonCyan = 0xFF00FFFF.toInt()

        val darkPalette = AlbumAmbientColorExtractor.shapeForTheme(neonCyan, isDarkTheme = true)
        val (dh, ds, dv) = AlbumAmbientColorExtractor.rgbToHsv(darkPalette.primaryGlowArgb)
        val (_, _, dsv) = AlbumAmbientColorExtractor.rgbToHsv(darkPalette.secondaryGlowArgb)
        assertEquals(180.0, dh, 2.0)
        assertTrue("Dark primary saturation should stay balanced, got $ds", ds in 0.40..0.78)
        assertTrue("Dark primary value must stay moody for white text readability, got $dv", dv in 0.32..0.52)
        assertTrue("Secondary glow should be deeper than primary", dsv < dv)

        val lightPalette = AlbumAmbientColorExtractor.shapeForTheme(neonCyan, isDarkTheme = false)
        val (lh, ls, lv) = AlbumAmbientColorExtractor.rgbToHsv(lightPalette.primaryGlowArgb)
        assertEquals(180.0, lh, 2.0)
        assertTrue("Light primary saturation must stay soft pastel, got $ls", ls in 0.16..0.40)
        assertTrue("Light primary value must stay bright for dark text readability, got $lv", lv >= 0.90)
    }
}
