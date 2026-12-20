package com.namnh.nichee.playback

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCallerAccessPolicyTest {

    @Test
    fun `own app caller receives full trust including internal widget commands and direct URIs`() {
        val trust = MediaCallerAccessPolicy.classifyCaller(
            callerUid = 10234,
            myUid = 10234,
            isMediaNotificationController = false,
            isAutomotiveController = false,
            isAutoCompanionController = false,
            isPlatformTrusted = false,
        )
        assertEquals(MediaCallerTrust.SELF, trust)
        assertTrue(MediaCallerAccessPolicy.canBrowseLibrary(trust))
        assertTrue(MediaCallerAccessPolicy.canUseInternalWidgetCommands(trust))
        assertTrue(MediaCallerAccessPolicy.canPassDirectMediaUris(trust))
    }

    @Test
    fun `trusted system and Auto callers can browse library but not inject direct URIs or widget commands`() {
        val cases = listOf(
            MediaCallerAccessPolicy.classifyCaller(10001, 10234, true, false, false, false),
            MediaCallerAccessPolicy.classifyCaller(10002, 10234, false, true, false, false),
            MediaCallerAccessPolicy.classifyCaller(10003, 10234, false, false, true, false),
            MediaCallerAccessPolicy.classifyCaller(10004, 10234, false, false, false, true),
            MediaCallerAccessPolicy.classifyCaller(
                MediaCallerAccessPolicy.ANDROID_SYSTEM_UID,
                10234,
                false,
                false,
                false,
                false,
            ),
        )
        for (trust in cases) {
            assertEquals(MediaCallerTrust.TRUSTED_SYSTEM_OR_AUTO, trust)
            assertTrue(MediaCallerAccessPolicy.canBrowseLibrary(trust))
            assertFalse(MediaCallerAccessPolicy.canUseInternalWidgetCommands(trust))
            assertFalse(MediaCallerAccessPolicy.canPassDirectMediaUris(trust))
        }
    }

    @Test
    fun `untrusted third-party app is denied library browse, internal commands, and direct URIs`() {
        val trust = MediaCallerAccessPolicy.classifyCaller(
            callerUid = 10999,
            myUid = 10234,
            isMediaNotificationController = false,
            isAutomotiveController = false,
            isAutoCompanionController = false,
            isPlatformTrusted = false,
        )
        assertEquals(MediaCallerTrust.UNTRUSTED, trust)
        assertFalse(MediaCallerAccessPolicy.canBrowseLibrary(trust))
        assertFalse(MediaCallerAccessPolicy.canUseInternalWidgetCommands(trust))
        assertFalse(MediaCallerAccessPolicy.canPassDirectMediaUris(trust))
    }

    @Test
    fun `manifest keeps widget transport actions off exported provider and on non-exported receiver`() {
        val manifestFile = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        ).firstOrNull { it.exists() }
        assertTrue("AndroidManifest.xml should be readable from test working dir", manifestFile != null)
        val xml = manifestFile!!.readText()
        assertFalse(
            "Exported NicheeMusicWidgetProvider must not declare ACTION_PLAY_PAUSE",
            xml.contains("com.namnh.nichee.widget.ACTION_PLAY_PAUSE"),
        )
        assertFalse(
            "Exported NicheeMusicWidgetProvider must not declare ACTION_NEXT",
            xml.contains("com.namnh.nichee.widget.ACTION_NEXT"),
        )
        assertFalse(
            "Exported NicheeMusicWidgetProvider must not declare ACTION_PREV",
            xml.contains("com.namnh.nichee.widget.ACTION_PREV"),
        )
        assertTrue(
            "Internal NicheeWidgetActionReceiver must be registered as android:exported=\"false\"",
            xml.contains("NicheeWidgetActionReceiver") && xml.contains("android:exported=\"false\""),
        )
    }
}
