package com.namnh.nichee.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AutoEqParserTest {

    @Test
    fun `parses standard AutoEQ ParametricEQ txt file cleanly`() {
        val sample = """
            # Sample AutoEQ profile
            Preamp: -6.2 dB
            Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70
            Filter 2: ON PK Fc 195 Hz Gain -2.1 dB Q 1.40
            Filter 3: OFF PK Fc 500 Hz Gain 4.0 dB Q 1.00
            Filter 4: ON HSC Fc 10000 Hz Gain -1.8 dB Q 0.71
        """.trimIndent()

        val parsed = AutoEqParser.parse(sample, fallbackName = "Reference IEM ParametricEQ.txt")
        assertNotNull(parsed)
        assertEquals("Reference IEM", parsed!!.name)
        assertEquals(-6.2f, parsed.preampDb, 0.01f)
        assertEquals(3, parsed.bands.size)

        assertEquals(BiquadFilterType.LOW_SHELF, parsed.bands[0].type)
        assertEquals(105.0, parsed.bands[0].frequencyHz, 0.01)
        assertEquals(5.5f, parsed.bands[0].gainDb, 0.01f)
        assertEquals(0.70, parsed.bands[0].q, 0.01)

        assertEquals(BiquadFilterType.PEAKING, parsed.bands[1].type)
        assertEquals(195.0, parsed.bands[1].frequencyHz, 0.01)
        assertEquals(-2.1f, parsed.bands[1].gainDb, 0.01f)

        assertEquals(BiquadFilterType.HIGH_SHELF, parsed.bands[2].type)
        assertEquals(10_000.0, parsed.bands[2].frequencyHz, 0.01)
        assertEquals(-1.8f, parsed.bands[2].gainDb, 0.01f)
    }

    @Test
    fun `returns null for empty or invalid text`() {
        assertNull(AutoEqParser.parse(""))
        assertNull(AutoEqParser.parse("hello world\nno filters here"))
    }
}
