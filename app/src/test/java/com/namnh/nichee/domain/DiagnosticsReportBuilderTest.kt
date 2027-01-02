package com.namnh.nichee.domain

import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.playback.ActualOutputFormat
import com.namnh.nichee.playback.AudioRouteType
import com.namnh.nichee.playback.SupportedMixerFormat
import com.namnh.nichee.playback.UsbMixerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DiagnosticsReportBuilderTest {

    @Before
    fun setUp() {
        DiagnosticsLogBuffer.clear()
    }

    @Test
    fun `buildPlainText includes audio, USB DAC, DSP, crossfade, and omits all device identifiers`() {
        val snapshot = DiagnosticsSnapshot(
            appVersionName = "1.12.4",
            appVersionCode = 61L,
            androidApiLevel = 37,
            generatedAtEpochMs = 1_767_350_400_000L,
            libraryTrackCount = 3550,
            playlistCount = 4,
            favoriteCount = 42,
            excludedFolderCount = 2,
            customRootFolderActive = false,
            audioRouteType = AudioRouteType.USB_DAC,
            actualOutput = ActualOutputFormat("PCM 32-bit float", 96_000, 2, true),
            bitPerfectSettingEnabled = true,
            bitPerfectApiSupported = true,
            bitPerfectDeviceSupported = true,
            usbMixerMode = UsbMixerMode.HIFI_NATIVE_RATE,
            appliedUsbSampleRateHz = 96_000,
            requiresIntegerPcmForUsb = false,
            supportedUsbMixerFormats = listOf(
                SupportedMixerFormat("PCM 24-bit", 48_000, true),
                SupportedMixerFormat("PCM 32-bit float", 96_000, false),
            ),
            equalizerEnabled = true,
            equalizerBypassedByDac = true,
            equalizerMode = EqualizerMode.PARAMETRIC,
            equalizerPreampDb = -3.5f,
            parametricBandCount = 10,
            channelBalance = -0.15f,
            monoEnabled = false,
            replayGainMode = ReplayGainMode.ALBUM,
            crossfadeSeconds = 4,
            bluetoothAutoResumeEnabled = true,
            onlineLyricsEnabled = true,
            neteaseLyricsEnabled = false,
            themeMode = AppThemeMode.MIDNIGHT_BLUE,
            dynamicAmbientColorEnabled = true,
            hapticFeedbackEnabled = true,
            recentErrors = listOf(
                DiagnosticErrorEntry("2027-01-02T12:00:00Z", "METADATA_FLAC", "ext=.flac err=EOFException"),
            ),
        )

        val report = DiagnosticsReportBuilder.buildPlainText(snapshot)

        assertTrue(report.contains("1.12.4 (code 61)"))
        assertTrue(report.contains("API 37"))
        assertTrue(report.contains("route_type       : USB_DAC"))
        assertTrue(report.contains("PCM 32-bit float @ 96000 Hz"))
        assertTrue(report.contains("usb_mixer_mode   : HIFI_NATIVE_RATE"))
        assertTrue(report.contains("eq_dac_bypassed  : true"))
        assertTrue(report.contains("crossfade_sec    : 4s"))
        assertTrue(report.contains("[METADATA_FLAC] ext=.flac err=EOFException"))

        // Privacy checks: no device-identifying keys or raw paths
        val lower = report.lowercase()
        assertFalse(lower.contains("manufacturer"))
        assertFalse(lower.contains("fingerprint"))
        assertFalse(lower.contains("android_id"))
        assertFalse(lower.contains("device_name"))
        assertFalse(lower.contains("/storage/"))
    }

    @Test
    fun `log buffer scrubs personal file paths and caps history at 25 entries`() {
        val scrubbed = DiagnosticsLogBuffer.sanitizeDetail(
            "Failed reading /storage/emulated/0/Music/SecretAlbum/01.flac and content://media/external/audio/42",
        )
        assertFalse(scrubbed.contains("/storage/"))
        assertFalse(scrubbed.contains("SecretAlbum"))
        assertFalse(scrubbed.contains("content://"))
        assertTrue(scrubbed.contains("<redacted-path>"))

        for (i in 1..30) {
            DiagnosticsLogBuffer.record("TEST", "event #$i", nowEpochMs = 1_000L * i)
        }
        val items = DiagnosticsLogBuffer.snapshot()
        assertEquals(DiagnosticsLogBuffer.MAX_ENTRIES, items.size)
        assertEquals("event #6", items.first().detail)
        assertEquals("event #30", items.last().detail)
    }

    @Test
    fun `defaultFileName produces clean txt filename`() {
        val name = DiagnosticsReportBuilder.defaultFileName(1_767_350_400_000L)
        assertTrue(name.startsWith("nichee-diagnostics-"))
        assertTrue(name.endsWith(".txt"))
    }
}
