package com.namnh.nichee.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import org.w3c.dom.Node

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

    @Test
    fun `values-vi strings xml only uses syntax supported by the fallback parser`() {
        val viFile = locateProjectFile("src/main/res/values-vi/strings.xml")
        assertTrue("Expected values-vi/strings.xml at ${viFile.absolutePath}", viFile.isFile)

        val doc = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }.newDocumentBuilder().parse(viFile)
        val root = doc.documentElement
        assertEquals("resources", root.tagName)

        val unicodeEscapeRegex = Regex("""\\u[0-9a-fA-F]{4}""")
        val parsed = LinkedHashMap<String, String>()
        val children = root.childNodes
        for (i in 0 until children.length) {
            val node = children.item(i)
            if (node.nodeType != Node.ELEMENT_NODE) continue
            val elem = node as Element
            assertEquals(
                "Unsupported resource tag <${elem.tagName}> in values-vi/strings.xml; " +
                    "AppLocaleManager fallback only supports flat <string> entries",
                "string",
                elem.tagName,
            )

            val name = elem.getAttribute("name")
            assertTrue("Missing name attribute on <string> in values-vi/strings.xml", name.isNotBlank())

            // Reject nested elements like <xliff:g> or inline HTML tags that XmlPullParser.nextText() cannot read.
            val grandChildren = elem.childNodes
            for (j in 0 until grandChildren.length) {
                val child = grandChildren.item(j)
                assertFalse(
                    "Nested element <${child.nodeName}> inside <string name=\"$name\"> is unsupported by fallback parser",
                    child.nodeType == Node.ELEMENT_NODE,
                )
            }

            val raw = elem.textContent.orEmpty()
            assertFalse(
                "Unsupported \\uXXXX unicode escape in <string name=\"$name\">; use literal UTF-8 characters instead",
                unicodeEscapeRegex.containsMatchIn(raw),
            )
            parsed[name] = AppLocaleManager.unescapeAndroidString(raw)
        }

        assertTrue("Expected at least 50 Vietnamese strings, found ${parsed.size}", parsed.size >= 50)
        assertEquals("Thư viện", parsed["nav_library"])
        assertEquals("Cài đặt", parsed["nav_menu"])
    }

    private fun locateProjectFile(relativeToAppModule: String): File {
        val direct = File(relativeToAppModule)
        if (direct.isFile) return direct
        return File("app", relativeToAppModule)
    }
}
