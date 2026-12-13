package com.namnh.nichee.feature.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingResponsiveTest {

    @Test
    fun `small 16-by-9 phone shrinks artwork so controls always fit`() {
        val metrics = computeNowPlayingLayoutMetrics(contentWidthDp = 360f, contentHeightDp = 520f)
        assertFalse(metrics.isWide)
        assertTrue(metrics.compactControls)
        assertTrue("Artwork should leave >= 236dp for controls", 520f - metrics.artworkSizeDp >= 236f)
        assertTrue(metrics.artworkSizeDp >= 140f)
    }

    @Test
    fun `19-5-by-9 phone reserves full breathing room for controls`() {
        val metrics = computeNowPlayingLayoutMetrics(contentWidthDp = 412f, contentHeightDp = 700f)
        assertFalse(metrics.isWide)
        assertFalse(metrics.compactControls)
        assertTrue("Artwork must not exceed width", metrics.artworkSizeDp <= 412f)
        assertTrue("Controls must retain >= 284dp", 700f - metrics.artworkSizeDp >= 284f)
    }

    @Test
    fun `landscape phone caps artwork width to 44 percent and enables compact controls`() {
        val metrics = computeNowPlayingLayoutMetrics(contentWidthDp = 820f, contentHeightDp = 340f)
        assertTrue(metrics.isWide)
        assertTrue(metrics.compactControls)
        assertTrue(metrics.artworkSizeDp <= 820f * 0.44f + 0.1f)
        assertTrue(metrics.artworkSizeDp <= 340f * 0.80f + 0.1f)
    }

    @Test
    fun `portrait tablet stays vertical with generous centered artwork instead of cramped side-by-side`() {
        val metrics = computeNowPlayingLayoutMetrics(contentWidthDp = 800f, contentHeightDp = 1150f)
        assertFalse(metrics.isWide)
        assertFalse(metrics.compactControls)
        assertTrue(metrics.artworkSizeDp in 440f..520f)
    }

    @Test
    fun `landscape tablet layout uses side-by-side wide mode with full controls`() {
        val metrics = computeNowPlayingLayoutMetrics(contentWidthDp = 1024f, contentHeightDp = 660f)
        assertTrue(metrics.isWide)
        assertFalse(metrics.compactControls)
        assertTrue(metrics.artworkSizeDp <= 1024f * 0.44f + 0.1f)
    }
}
