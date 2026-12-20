package com.namnh.nichee.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLocaleManagerTest {

    @Test
    fun `unescapeAndroidString decodes apostrophes quotes newlines and backslashes`() {
        assertEquals(
            "Keeps your song's original quality\nNext line",
            AppLocaleManager.unescapeAndroidString("Keeps your song\\'s original quality\\nNext line"),
        )
        assertEquals(
            "Hide \"Others\"?",
            AppLocaleManager.unescapeAndroidString("Hide \\\"Others\\\"?"),
        )
        assertEquals(
            "Quoted value",
            AppLocaleManager.unescapeAndroidString("\"Quoted value\""),
        )
    }
}
