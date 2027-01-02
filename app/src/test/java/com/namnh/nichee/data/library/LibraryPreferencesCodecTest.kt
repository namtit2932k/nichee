package com.namnh.nichee.data.library

import com.namnh.nichee.domain.BiquadFilterType
import com.namnh.nichee.domain.EqualizerBand
import com.namnh.nichee.domain.EqualizerMode
import com.namnh.nichee.domain.EqualizerPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryPreferencesCodecTest {

    @Test
    fun `trimQueueWindow bounds large queues centered around currentIndex across start, middle, and tail`() {
        val ids = (1L..2_000L).toList()

        // Start boundary
        val (startSlice, startIdx) = LibraryPreferences.trimQueueWindow(ids, currentIndex = 5, maxWindowSize = 500)
        assertEquals(500, startSlice.size)
        assertEquals(1L, startSlice.first())
        assertEquals(6L, startSlice[startIdx])

        // Middle window centered on index 1000
        val (midSlice, midIdx) = LibraryPreferences.trimQueueWindow(ids, currentIndex = 1_000, maxWindowSize = 500)
        assertEquals(500, midSlice.size)
        assertEquals(ids[1_000], midSlice[midIdx])
        assertEquals(250, midIdx)

        // Tail boundary
        val (tailSlice, tailIdx) = LibraryPreferences.trimQueueWindow(ids, currentIndex = 1_995, maxWindowSize = 500)
        assertEquals(500, tailSlice.size)
        assertEquals(2_000L, tailSlice.last())
        assertEquals(ids[1_995], tailSlice[tailIdx])

        // Empty list & out-of-bounds clamp
        assertEquals(emptyList<Long>() to 0, LibraryPreferences.trimQueueWindow(emptyList(), currentIndex = 10))
    }

    @Test
    fun `parametric bands and custom EQ preset codecs round-trip cleanly and skip malformed entries`() {
        val bands = listOf(
            EqualizerBand(frequencyHz = 105.0, gainDb = 2.5f, q = 0.71, type = BiquadFilterType.LOW_SHELF),
            EqualizerBand(frequencyHz = 3200.0, gainDb = -1.8f, q = 2.40, type = BiquadFilterType.PEAKING),
            EqualizerBand(frequencyHz = 10_000.0, gainDb = 1.2f, q = 0.707, type = BiquadFilterType.HIGH_SHELF),
        )
        val encodedBands = LibraryPreferences.encodeParametricBands(bands)
        val decodedBands = LibraryPreferences.decodeParametricBands("$encodedBands;BROKEN_ENTRY")
        assertEquals(3, decodedBands.size)
        assertEquals(BiquadFilterType.LOW_SHELF, decodedBands[0].type)
        assertEquals(105.0, decodedBands[0].frequencyHz, 0.01)
        assertEquals(2.5f, decodedBands[0].gainDb, 0.01f)
        assertEquals(0.71, decodedBands[0].q, 0.001)

        val preset = EqualizerPreset(
            id = "custom_1",
            name = "Warm | Vocal",
            isBuiltIn = false,
            mode = EqualizerMode.GRAPHIC_10_BAND,
            preampDb = -2.4f,
            bandGainsDb = listOf(2.0f, 1.5f, 0.5f, 0f, 0f, 0.5f, 1.0f, 1.5f, 0.5f, -0.5f),
        )
        val encodedPreset = LibraryPreferences.encodeCustomPreset(preset)
        val decodedPreset = LibraryPreferences.decodeCustomPreset(encodedPreset)
        assertNotNull(decodedPreset)
        assertEquals("custom_1", decodedPreset!!.id)
        assertEquals("Warm   Vocal", decodedPreset.name)
        assertEquals(-2.4f, decodedPreset.preampDb, 0.01f)
        assertEquals(preset.bandGainsDb, decodedPreset.bandGainsDb)

        assertNull(LibraryPreferences.decodeCustomPreset("malformed|only_two"))
        assertTrue(LibraryPreferences.decodeParametricBands("").isEmpty())
    }
}
