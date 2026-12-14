package com.namnh.nichee.core.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubleTapTrackerTest {

    @Test
    fun `single tap never fires and rapid second tap on same key fires once`() {
        var now = 1_000L
        val tracker = DoubleTapTracker<String>(windowMs = 350L, nowMs = { now })

        assertFalse(tracker.registerTap("all_tracks"))
        now += 180L
        assertTrue(tracker.registerTap("all_tracks"))

        // Triple-tap right after firing starts a fresh cycle instead of firing twice.
        now += 100L
        assertFalse(tracker.registerTap("all_tracks"))
        now += 150L
        assertTrue(tracker.registerTap("all_tracks"))
    }

    @Test
    fun `second tap outside window does not fire`() {
        var now = 1_000L
        val tracker = DoubleTapTracker<String>(windowMs = 350L, nowMs = { now })

        assertFalse(tracker.registerTap("folders"))
        now += 351L
        assertFalse(tracker.registerTap("folders"))
        now += 200L
        assertTrue(tracker.registerTap("folders"))
    }

    @Test
    fun `tapping a different key or calling reset cancels pending first tap`() {
        var now = 1_000L
        val tracker = DoubleTapTracker<String>(windowMs = 350L, nowMs = { now })

        assertFalse(tracker.registerTap("folders"))
        now += 100L
        assertFalse(tracker.registerTap("albums"))

        tracker.reset()
        now += 100L
        assertFalse(tracker.registerTap("albums"))
    }
}
