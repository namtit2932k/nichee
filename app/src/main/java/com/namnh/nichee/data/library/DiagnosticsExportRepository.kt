package com.namnh.nichee.data.library

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.namnh.nichee.data.db.NicheeDatabase
import com.namnh.nichee.domain.DiagnosticsLogBuffer
import com.namnh.nichee.domain.DiagnosticsReportBuilder
import com.namnh.nichee.domain.DiagnosticsSnapshot
import com.namnh.nichee.playback.EqualizerSinkController
import com.namnh.nichee.playback.PlaybackDiagnosticsStore
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Exports a 100% offline plain-text diagnostics report via Android SAF (`CreateDocument`).
 * Never transmits data, never modifies music files, and omits all device/personal identifiers.
 */
class DiagnosticsExportRepository(
    private val context: Context,
    private val database: NicheeDatabase,
    private val preferences: LibraryPreferences,
    private val equalizerSinkController: EqualizerSinkController,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun exportToUri(uri: Uri): Result<Int> = withContext(ioDispatcher) {
        runCatching {
            val snapshot = captureSnapshot()
            val report = DiagnosticsReportBuilder.buildPlainText(snapshot)
            val bytes = report.toByteArray(StandardCharsets.UTF_8)
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Unable to open diagnostics destination")
            stream.use { out ->
                out.write(bytes)
                out.flush()
            }
            bytes.size
        }.onFailure { if (it is CancellationException) throw it }
    }

    private suspend fun captureSnapshot(): DiagnosticsSnapshot {
        val (versionName, versionCode) = readAppVersion()
        val (settings, equalizer) = preferences.readBackupSettingsAndEqualizer()
        val trackCount = database.trackDao().count()
        val playlistCount = database.playlistDao().getAllPlaylistsOnce().size
        val favoriteCount = database.favoriteDao().getAllOnce().size
        val audioInfo = PlaybackDiagnosticsStore.audioOutputInfo.value
        val eqSnapshot = equalizerSinkController.snapshot
        val activeEqConfig = if (eqSnapshot.configInitialized) eqSnapshot.config else equalizer.config

        return DiagnosticsSnapshot(
            appVersionName = versionName,
            appVersionCode = versionCode,
            androidApiLevel = Build.VERSION.SDK_INT,
            generatedAtEpochMs = System.currentTimeMillis(),
            libraryTrackCount = trackCount,
            playlistCount = playlistCount,
            favoriteCount = favoriteCount,
            excludedFolderCount = settings.excludedFolders.size,
            customRootFolderActive = settings.rootFolder != LibraryPreferences.DEFAULT_ROOT_FOLDER,
            audioRouteType = audioInfo.routeType,
            actualOutput = audioInfo.actualOutput,
            bitPerfectSettingEnabled = settings.bitPerfectEnabled,
            bitPerfectApiSupported = audioInfo.bitPerfectApiSupported,
            bitPerfectDeviceSupported = audioInfo.bitPerfectSupportedByDevice,
            usbMixerMode = audioInfo.usbMixerMode,
            appliedUsbSampleRateHz = audioInfo.appliedUsbSampleRateHz,
            requiresIntegerPcmForUsb = audioInfo.requiresIntegerPcmForUsb,
            supportedUsbMixerFormats = audioInfo.supportedUsbMixerFormats,
            equalizerEnabled = activeEqConfig.enabled,
            equalizerBypassedByDac = eqSnapshot.bypassedByOriginalQuality,
            equalizerMode = activeEqConfig.mode,
            equalizerPreampDb = activeEqConfig.preampDb,
            parametricBandCount = activeEqConfig.parametricBands.size,
            channelBalance = activeEqConfig.normalizedBalance,
            monoEnabled = activeEqConfig.monoEnabled,
            replayGainMode = settings.replayGainMode,
            crossfadeSeconds = settings.crossfadeSeconds,
            bluetoothAutoResumeEnabled = settings.bluetoothAutoResumeEnabled,
            onlineLyricsEnabled = settings.onlineLyricsEnabled,
            neteaseLyricsEnabled = settings.neteaseLyricsEnabled,
            themeMode = settings.themeMode,
            dynamicAmbientColorEnabled = settings.dynamicAmbientColorEnabled,
            hapticFeedbackEnabled = settings.hapticFeedbackEnabled,
            recentErrors = DiagnosticsLogBuffer.snapshot(),
        )
    }

    private fun readAppVersion(): Pair<String, Long> = try {
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        val name = pkgInfo.versionName.orEmpty().ifBlank { "unknown" }
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.versionCode.toLong()
        }
        name to code
    } catch (_: Exception) {
        "unknown" to 0L
    }
}
