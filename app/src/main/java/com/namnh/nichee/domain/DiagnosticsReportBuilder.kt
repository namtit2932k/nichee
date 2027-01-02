package com.namnh.nichee.domain

import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.playback.ActualOutputFormat
import com.namnh.nichee.playback.AudioRouteType
import com.namnh.nichee.playback.SupportedMixerFormat
import com.namnh.nichee.playback.UsbMixerMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DiagnosticErrorEntry(val timestampUtc: String, val category: String, val detail: String)

data class DiagnosticsSnapshot(
    val appVersionName: String,
    val appVersionCode: Long,
    val androidApiLevel: Int,
    val generatedAtEpochMs: Long,
    val libraryTrackCount: Int,
    val playlistCount: Int,
    val favoriteCount: Int,
    val excludedFolderCount: Int,
    val customRootFolderActive: Boolean,
    val audioRouteType: AudioRouteType,
    val actualOutput: ActualOutputFormat,
    val bitPerfectSettingEnabled: Boolean,
    val bitPerfectApiSupported: Boolean,
    val bitPerfectDeviceSupported: Boolean,
    val usbMixerMode: UsbMixerMode,
    val appliedUsbSampleRateHz: Int,
    val requiresIntegerPcmForUsb: Boolean,
    val supportedUsbMixerFormats: List<SupportedMixerFormat>,
    val equalizerEnabled: Boolean,
    val equalizerBypassedByDac: Boolean,
    val equalizerMode: EqualizerMode,
    val equalizerPreampDb: Float,
    val parametricBandCount: Int,
    val channelBalance: Float,
    val monoEnabled: Boolean,
    val replayGainMode: ReplayGainMode,
    val crossfadeSeconds: Int,
    val bluetoothAutoResumeEnabled: Boolean,
    val onlineLyricsEnabled: Boolean,
    val neteaseLyricsEnabled: Boolean,
    val themeMode: AppThemeMode,
    val dynamicAmbientColorEnabled: Boolean,
    val hapticFeedbackEnabled: Boolean,
    val recentErrors: List<DiagnosticErrorEntry>,
)

/**
 * In-memory ring buffer storing the last 25 sanitized runtime/audio/scanner errors so users
 * can export a helpful offline diagnostics report without ever writing personal file paths,
 * song names, or device identifiers.
 */
object DiagnosticsLogBuffer {
    const val MAX_ENTRIES: Int = 25
    private const val MAX_DETAIL_LENGTH: Int = 160

    private val lock = Any()
    private val entries = ArrayDeque<DiagnosticErrorEntry>(MAX_ENTRIES)

    private val pathScrubRegex = Regex(
        """(?i)(content://\S+|file://\S+|/(storage|sdcard|mnt|data|emulated)/\S+|[A-Za-z]:\\\S+)""",
    )

    fun record(category: String, detail: String, nowEpochMs: Long = System.currentTimeMillis()) {
        val cleanCategory = category.trim().ifBlank { "GENERAL" }.take(32)
        val cleanDetail = sanitizeDetail(detail)
        val entry = DiagnosticErrorEntry(
            timestampUtc = formatUtcTimestamp(nowEpochMs),
            category = cleanCategory,
            detail = cleanDetail,
        )
        synchronized(lock) {
            if (entries.size >= MAX_ENTRIES) {
                entries.removeFirst()
            }
            entries.addLast(entry)
        }
    }

    fun snapshot(): List<DiagnosticErrorEntry> = synchronized(lock) {
        entries.toList()
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
        }
    }

    internal fun sanitizeDetail(raw: String): String {
        val singleLine = raw.replace('\r', ' ').replace('\n', ' ').trim()
        val scrubbed = pathScrubRegex.replace(singleLine, "<redacted-path>")
        return scrubbed.take(MAX_DETAIL_LENGTH).ifBlank { "unknown" }
    }

    internal fun formatUtcTimestamp(epochMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(epochMs.coerceAtLeast(0L)))
    }
}

/**
 * Pure-Kotlin plain-text formatter for 100% offline local diagnostics.
 *
 * Strict privacy guarantees:
 * - Never includes device model, manufacturer, brand, serial, ROM build, or Android ID.
 * - Never includes raw Bluetooth/USB hardware product names (only generic [AudioRouteType]).
 * - Never includes user folder paths, track titles, or personal filenames.
 */
object DiagnosticsReportBuilder {

    fun defaultFileName(nowEpochMs: Long = System.currentTimeMillis()): String {
        val fmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US)
        return "nichee-diagnostics-${fmt.format(Date(nowEpochMs.coerceAtLeast(0L)))}.txt"
    }

    fun buildPlainText(snapshot: DiagnosticsSnapshot): String = buildString {
        appendLine("nichee Diagnostics Report (100% offline)")
        appendLine("Privacy: No device model, serial, hardware product name, or personal file paths included.")
        appendLine("========================================================================")
        appendLine()

        appendLine("[App & Runtime]")
        appendLine("app_version      : ${snapshot.appVersionName} (code ${snapshot.appVersionCode})")
        appendLine("android_api      : API ${snapshot.androidApiLevel}")
        appendLine("generated_utc    : ${DiagnosticsLogBuffer.formatUtcTimestamp(snapshot.generatedAtEpochMs)}")
        appendLine()

        appendLine("[Library Summary]")
        appendLine("tracks           : ${snapshot.libraryTrackCount}")
        appendLine("playlists        : ${snapshot.playlistCount}")
        appendLine("favorites        : ${snapshot.favoriteCount}")
        appendLine("excluded_folders : ${snapshot.excludedFolderCount}")
        appendLine("custom_root      : ${snapshot.customRootFolderActive}")
        appendLine()

        appendLine("[Audio Output & USB DAC]")
        appendLine("route_type       : ${snapshot.audioRouteType.name}")
        val actual = snapshot.actualOutput
        val actualSummary = if (actual.sampleRateHz > 0) {
            "${actual.encodingLabel} @ ${actual.sampleRateHz} Hz (${actual.channelCount} ch, float=${actual.isFloatPcm})"
        } else {
            "idle / not playing"
        }
        appendLine("actual_output    : $actualSummary")
        appendLine("dac_orig_setting : ${snapshot.bitPerfectSettingEnabled}")
        appendLine("dac_api_34_plus  : ${snapshot.bitPerfectApiSupported}")
        appendLine("dac_bp_supported : ${snapshot.bitPerfectDeviceSupported}")
        appendLine("usb_mixer_mode   : ${snapshot.usbMixerMode.name}")
        val appliedRateText = if (snapshot.appliedUsbSampleRateHz > 0) {
            "${snapshot.appliedUsbSampleRateHz} Hz"
        } else {
            "n/a"
        }
        appendLine("usb_applied_rate : $appliedRateText")
        appendLine("usb_integer_pcm  : ${snapshot.requiresIntegerPcmForUsb}")
        if (snapshot.supportedUsbMixerFormats.isEmpty()) {
            appendLine("usb_mixer_caps   : none")
        } else {
            appendLine("usb_mixer_caps   : ${snapshot.supportedUsbMixerFormats.size} formats")
            snapshot.supportedUsbMixerFormats.forEach { fmt ->
                val tag = if (fmt.isBitPerfect) "BIT_PERFECT" else "HIFI"
                appendLine("  - ${fmt.encodingLabel} @ ${fmt.sampleRateHz} Hz [$tag]")
            }
        }
        appendLine()

        appendLine("[DSP, Equalizer & Playback]")
        appendLine("eq_enabled       : ${snapshot.equalizerEnabled}")
        appendLine("eq_dac_bypassed  : ${snapshot.equalizerBypassedByDac}")
        appendLine("eq_mode          : ${snapshot.equalizerMode.name}")
        appendLine("eq_preamp_db     : ${String.format(Locale.US, "%.1f", snapshot.equalizerPreampDb)} dB")
        appendLine("eq_peq_bands     : ${snapshot.parametricBandCount}")
        appendLine("channel_balance  : ${String.format(Locale.US, "%.2f", snapshot.channelBalance)}")
        appendLine("mono_audio       : ${snapshot.monoEnabled}")
        appendLine("replay_gain      : ${snapshot.replayGainMode.name}")
        appendLine("crossfade_sec    : ${snapshot.crossfadeSeconds}s")
        appendLine("bt_auto_resume   : ${snapshot.bluetoothAutoResumeEnabled}")
        appendLine()

        appendLine("[Preferences]")
        appendLine("theme_mode       : ${snapshot.themeMode.name}")
        appendLine("ambient_glow     : ${snapshot.dynamicAmbientColorEnabled}")
        appendLine("haptic_feedback  : ${snapshot.hapticFeedbackEnabled}")
        appendLine("online_lyrics    : ${snapshot.onlineLyricsEnabled}")
        appendLine("netease_lyrics   : ${snapshot.neteaseLyricsEnabled}")
        appendLine()

        appendLine("[Recent Sanitized Events (${snapshot.recentErrors.size}/${DiagnosticsLogBuffer.MAX_ENTRIES})]")
        if (snapshot.recentErrors.isEmpty()) {
            appendLine("No recent audio or file read errors recorded in this session.")
        } else {
            snapshot.recentErrors.forEach { entry ->
                appendLine("${entry.timestampUtc} [${entry.category}] ${entry.detail}")
            }
        }
    }
}
