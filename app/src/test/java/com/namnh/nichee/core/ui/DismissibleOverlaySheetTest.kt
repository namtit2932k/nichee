package com.namnh.nichee.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DismissibleOverlaySheetTest {

    @Test
    fun `at rest returns full scale zero corner radius and full scrim`() {
        val transform = computeSheetDragTransform(
            offsetYPx = 0f,
            offsetXPx = 0f,
            dismissDownThresholdPx = 120f,
            edgeDismissThresholdPx = 88f,
        )

        assertEquals(0f, transform.progress, 0.0001f)
        assertEquals(1f, transform.scale, 0.0001f)
        assertEquals(0f, transform.cornerRadiusDp, 0.0001f)
        assertEquals(0.72f, transform.scrimAlpha, 0.0001f)
    }

    @Test
    fun `upward pull does not shrink or round the sheet`() {
        val transform = computeSheetDragTransform(
            offsetYPx = -180f,
            offsetXPx = 0f,
            dismissDownThresholdPx = 120f,
            edgeDismissThresholdPx = 88f,
        )

        assertEquals(0f, transform.progress, 0.0001f)
        assertEquals(1f, transform.scale, 0.0001f)
        assertEquals(0f, transform.cornerRadiusDp, 0.0001f)
        assertEquals(0.72f, transform.scrimAlpha, 0.0001f)
    }

    @Test
    fun `full downward drag clamps progress and reaches card target`() {
        val transform = computeSheetDragTransform(
            offsetYPx = 600f,
            offsetXPx = 0f,
            dismissDownThresholdPx = 120f,
            edgeDismissThresholdPx = 88f,
        )

        assertEquals(1f, transform.progress, 0.0001f)
        assertEquals(0.925f, transform.scale, 0.0001f)
        assertEquals(28f, transform.cornerRadiusDp, 0.0001f)
        assertEquals(0f, transform.scrimAlpha, 0.0001f)
    }

    @Test
    fun `horizontal edge drag uses the same curve as vertical drag`() {
        val halfSpan = 88f * 1.5f
        val transform = computeSheetDragTransform(
            offsetYPx = 0f,
            offsetXPx = halfSpan,
            dismissDownThresholdPx = 120f,
            edgeDismissThresholdPx = 88f,
        )

        assertEquals(0.5f, transform.progress, 0.0001f)
        assertEquals(0.9625f, transform.scale, 0.0001f)
        assertEquals(14f, transform.cornerRadiusDp, 0.0001f)
        assertEquals(0.36f, transform.scrimAlpha, 0.0001f)
    }
}
