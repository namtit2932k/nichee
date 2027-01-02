package com.namnh.nichee.feature.settings

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.app.AppLanguage
import com.namnh.nichee.core.ui.EmptyStateMessage
import com.namnh.nichee.core.ui.NicheePillButton
import com.namnh.nichee.core.ui.SleepTimerSheet
import com.namnh.nichee.core.ui.nicheeAmbientBackdrop
import com.namnh.nichee.core.ui.nicheeFilterChipBorder
import com.namnh.nichee.core.ui.nicheeFilterChipColors
import com.namnh.nichee.core.ui.rememberSleepTimerSummary
import com.namnh.nichee.core.ui.theme.ForestGreenBackground
import com.namnh.nichee.core.ui.theme.ForestGreenPrimary
import com.namnh.nichee.core.ui.theme.LightBackground
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens
import com.namnh.nichee.core.ui.theme.MidnightBlueBackground
import com.namnh.nichee.core.ui.theme.MidnightBluePrimary
import com.namnh.nichee.core.ui.theme.NicheeDimens
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.core.ui.theme.OledBackground
import com.namnh.nichee.core.ui.theme.OrangeDarkBackground
import com.namnh.nichee.core.ui.theme.OrangeDarkPrimary
import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.CrossfadeEngine
import com.namnh.nichee.domain.DiagnosticsReportBuilder
import com.namnh.nichee.domain.FolderExclusionHelper
import com.namnh.nichee.domain.FolderFilterNode
import com.namnh.nichee.domain.FolderSelectionState
import com.namnh.nichee.domain.SleepTimerState
import com.namnh.nichee.feature.browser.ClearListeningHistoryDialog
import com.namnh.nichee.playback.ActualOutputFormat
import com.namnh.nichee.playback.AudioOutputInfo
import com.namnh.nichee.playback.AudioRouteType
import com.namnh.nichee.playback.PlaybackUiState
import com.namnh.nichee.playback.SupportedMixerFormat
import com.namnh.nichee.playback.UsbMixerMode
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MenuAndAudioOutputScreen(
    settingsState: SettingsUiState,
    playbackState: PlaybackUiState,
    onRescanLibrary: () -> Unit,
    onSelectReplayGain: (ReplayGainMode) -> Unit,
    onToggleCrossfade: (Boolean) -> Unit = {},
    onSelectCrossfadeSeconds: (Int) -> Unit = {},
    onToggleBitPerfect: (Boolean) -> Unit,
    onToggleBluetoothAutoResume: (Boolean) -> Unit = {},
    onToggleOnlineLyrics: (Boolean) -> Unit = {},
    onToggleNeteaseLyrics: (Boolean) -> Unit = {},
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    onToggleDynamicAmbientColor: (Boolean) -> Unit = {},
    onToggleGroupSubfoldersAsAlbums: (Boolean) -> Unit = {},
    onToggleHapticFeedback: (Boolean) -> Unit = {},
    channelBalance: Float = 0f,
    monoAudioEnabled: Boolean = false,
    onChangeChannelBalance: (Float) -> Unit = {},
    onToggleMonoAudio: (Boolean) -> Unit = {},
    onPreviewRootFolder: (String?) -> Unit = {},
    onSaveFolderSelection: (String, Set<String>) -> Unit = { _, _ -> },
    currentLanguage: AppLanguage = AppLanguage.ENGLISH,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    sleepTimerState: SleepTimerState = SleepTimerState(),
    sleepTimerRemainingMsProvider: () -> Long = { 0L },
    onSelectSleepTimerMinutes: (Int) -> Unit = {},
    onSelectSleepTimerSeconds: (Int) -> Unit = {},
    onSelectSleepTimerEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onClearListeningHistory: () -> Unit = {},
    onExportBackup: (Uri) -> Unit = {},
    onImportBackup: (Uri) -> Unit = {},
    onDismissBackupFeedback: () -> Unit = {},
    onExportDiagnostics: (Uri) -> Unit = {},
    onDismissDiagnosticsFeedback: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val outputInfo = playbackState.audioOutputInfo
    val currentTrack = playbackState.currentTrack
    var showFolderPicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showBackupSheet by remember { mutableStateOf(false) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            showBackupSheet = false
            onExportBackup(uri)
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            showBackupSheet = false
            pendingRestoreUri = uri
        }
    }
    val exportDiagnosticsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            onExportDiagnostics(uri)
        }
    }
    val themeLabelRes = when (settingsState.themeMode) {
        AppThemeMode.ORANGE_DARK -> R.string.theme_orange_dark
        AppThemeMode.MIDNIGHT_BLUE -> R.string.theme_midnight_blue
        AppThemeMode.FOREST_GREEN -> R.string.theme_forest_green
        AppThemeMode.DYNAMIC_COLOR -> R.string.theme_dynamic_color
        AppThemeMode.DARK -> R.string.theme_dark_oled
        AppThemeMode.LIGHT -> R.string.theme_light
        AppThemeMode.SYSTEM -> R.string.theme_system
    }
    val languageLabelRes = when (currentLanguage) {
        AppLanguage.ENGLISH -> R.string.language_english
        AppLanguage.VIETNAMESE -> R.string.language_vietnamese
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .nicheeAmbientBackdrop()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        val useTwoColumnSettings = maxWidth >= 1040.dp

        val primarySettingsCards: @Composable () -> Unit = {
            // Compact Display & Language card (scales cleanly to many themes & languages via bottom sheets)
            SectionCard(title = stringResource(R.string.menu_display_language_section)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SettingsPickerRow(
                        icon = Icons.Rounded.Palette,
                        title = stringResource(R.string.menu_theme_section),
                        summary = stringResource(themeLabelRes),
                        onClick = { showThemePicker = true },
                    )
                    SettingsPickerRow(
                        icon = Icons.Rounded.Language,
                        title = stringResource(R.string.menu_language_section),
                        summary = stringResource(languageLabelRes),
                        onClick = { showLanguagePicker = true },
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                    SettingSwitchRow(
                        title = stringResource(R.string.menu_dynamic_ambient_title),
                        subtitle = stringResource(R.string.menu_dynamic_ambient_subtitle),
                        checked = settingsState.dynamicAmbientColorEnabled,
                        onCheckedChange = onToggleDynamicAmbientColor,
                    )
                }
            }

            // Section 1: Music library with compact inline Rescan button
            SectionCard(
                title = stringResource(R.string.menu_library_section),
                headerAction = {
                    val rescanEnabled = !settingsState.scanProgress.isScanning
                    val contentAlpha = if (rescanEnabled) 1f else 0.45f
                    NicheePillButton(
                        onClick = onRescanLibrary,
                        enabled = rescanEnabled,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = (
                                LocalNicheeThemeTokens.current.sectionTitleColor
                                    ?: MaterialTheme.colorScheme.primary
                                ).copy(alpha = contentAlpha),
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.action_rescan),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = contentAlpha),
                        )
                    }
                },
            ) {
                val rootDisplay = settingsState.rootFolder.ifBlank { stringResource(R.string.root_folder_all) }
                val hiddenCount = settingsState.excludedFolders.size
                val summaryText = if (hiddenCount > 0) {
                    stringResource(
                        R.string.menu_folders_summary_excluded,
                        rootDisplay,
                        hiddenCount,
                        settingsState.totalTrackCount,
                    )
                } else {
                    stringResource(
                        R.string.menu_folders_summary,
                        rootDisplay,
                        settingsState.totalTrackCount,
                    )
                }
                SettingsPickerRow(
                    icon = Icons.Rounded.Folder,
                    title = summaryText,
                    summary = null,
                    onClick = { showFolderPicker = true },
                )
                if (settingsState.scanProgress.isScanning) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(
                            R.string.scanning_progress,
                            settingsState.scanProgress.scannedCount,
                            settingsState.scanProgress.totalCount,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }

            // Section 2: Audio Output Path, Bluetooth & Bit-perfect USB DAC (Android 14+)
            SectionCard(title = stringResource(R.string.menu_audio_output_section)) {
                val routeLabel = when (outputInfo.routeType) {
                    AudioRouteType.USB_DAC -> stringResource(R.string.output_route_usb)
                    AudioRouteType.WIRED_HEADSET -> stringResource(R.string.output_route_wired)
                    AudioRouteType.BLUETOOTH -> stringResource(R.string.output_route_bluetooth)
                    AudioRouteType.SPEAKER -> stringResource(R.string.output_route_speaker)
                    AudioRouteType.OTHER -> stringResource(R.string.output_route_other)
                }
                val routeFull = if (outputInfo.deviceName.isNotBlank()) {
                    "$routeLabel · ${outputInfo.deviceName}"
                } else {
                    routeLabel
                }

                InfoRow(label = stringResource(R.string.output_route_label), value = routeFull)
                InfoRow(
                    label = stringResource(R.string.output_source_format),
                    value = currentTrack?.let { AudioTextFormatter.formatTechnicalLine(it) }
                        ?.ifBlank { stringResource(R.string.output_not_playing) }
                        ?: stringResource(R.string.output_not_playing),
                )
                val actual = outputInfo.actualOutput
                val actualText = if (actual.sampleRateHz > 0) {
                    "${actual.encodingLabel} · ${AudioTextFormatter.formatSampleRateKhz(actual.sampleRateHz)}"
                } else {
                    stringResource(R.string.output_not_playing)
                }
                InfoRow(label = stringResource(R.string.output_actual_format), value = actualText)

                if (outputInfo.routeType == AudioRouteType.BLUETOOTH) {
                    Text(
                        text = stringResource(R.string.output_bluetooth_note),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 10.dp),
                )

                SettingSwitchRow(
                    title = stringResource(R.string.output_bt_auto_resume_title),
                    subtitle = stringResource(R.string.output_bt_auto_resume_subtitle),
                    checked = settingsState.bluetoothAutoResumeEnabled,
                    onCheckedChange = onToggleBluetoothAutoResume,
                )

                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 10.dp),
                )

                SettingSwitchRow(
                    title = stringResource(R.string.output_bit_perfect_title),
                    subtitle = stringResource(R.string.output_bit_perfect_subtitle),
                    checked = settingsState.bitPerfectEnabled,
                    onCheckedChange = onToggleBitPerfect,
                    enabled = outputInfo.bitPerfectApiSupported,
                )

                val bitPerfectStatus = when {
                    !outputInfo.bitPerfectApiSupported -> stringResource(R.string.output_bit_perfect_old_api)
                    outputInfo.usbMixerMode == UsbMixerMode.BIT_PERFECT ->
                        stringResource(R.string.output_bit_perfect_active)
                    outputInfo.usbMixerMode == UsbMixerMode.HIFI_NATIVE_RATE ->
                        stringResource(R.string.output_hifi_native_rate_active)
                    outputInfo.bitPerfectSupportedByDevice -> stringResource(R.string.output_bit_perfect_supported)
                    else -> stringResource(R.string.output_bit_perfect_unsupported)
                }
                Text(
                    text = bitPerfectStatus,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (outputInfo.usbMixerMode != UsbMixerMode.SYSTEM_DEFAULT) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(top = 6.dp),
                )

                if (outputInfo.supportedUsbMixerFormats.isNotEmpty()) {
                    var showTechFormats by remember { mutableStateOf(false) }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (showTechFormats) {
                            stringResource(R.string.output_usb_formats_hide)
                        } else {
                            stringResource(R.string.output_usb_formats_show, outputInfo.supportedUsbMixerFormats.size)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { showTechFormats = !showTechFormats }
                            .padding(vertical = 4.dp),
                    )
                    AnimatedVisibility(visible = showTechFormats) {
                        Column {
                            outputInfo.supportedUsbMixerFormats.forEach { fmt ->
                                val modeTag = if (fmt.isBitPerfect) "Bit-perfect" else "Hi-Res"
                                val rateLabel = AudioTextFormatter.formatSampleRateKhz(fmt.sampleRateHz)
                                Text(
                                    text = "• ${fmt.encodingLabel} · $rateLabel ($modeTag)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        val secondarySettingsCards: @Composable () -> Unit = {
            // Section 3: ReplayGain (Volume leveling)
            SectionCard(title = stringResource(R.string.menu_replaygain_section)) {
                val replayGainBypassed = outputInfo.isOriginalQualityBypassActive(settingsState.bitPerfectEnabled)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val options = listOf(
                        ReplayGainMode.OFF to R.string.menu_replaygain_off,
                        ReplayGainMode.TRACK to R.string.menu_replaygain_track,
                        ReplayGainMode.ALBUM to R.string.menu_replaygain_album,
                    )
                    options.forEach { (mode, labelRes) ->
                        val isSelected = settingsState.replayGainMode == mode
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectReplayGain(mode) },
                            enabled = !replayGainBypassed,
                            label = { Text(text = stringResource(labelRes)) },
                            colors = nicheeFilterChipColors(),
                            border = nicheeFilterChipBorder(selected = isSelected),
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.menu_replaygain_note),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            // Section 3b: Smooth dual-deck Crossfade (toggle + sleek tick slider & stepper)
            val crossfadeBypassed = outputInfo.isOriginalQualityBypassActive(settingsState.bitPerfectEnabled)
            val crossfadeInteractive = !crossfadeBypassed
            val crossfadeEnabled = settingsState.crossfadeSeconds > 0
            val activeCrossfadeSec = settingsState.crossfadeSeconds
                .takeIf { it > 0 }
                ?: CrossfadeEngine.DEFAULT_ENABLED_SECONDS
            val crossfadeAccent = LocalNicheeThemeTokens.current.sectionTitleColor
                ?: MaterialTheme.colorScheme.primary
            val crossfadeHaptic = LocalHapticFeedback.current
            SectionCard(title = stringResource(R.string.menu_crossfade_section)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (crossfadeInteractive) 1f else 0.45f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SettingSwitchRow(
                        title = stringResource(R.string.menu_crossfade_toggle_title),
                        subtitle = stringResource(R.string.menu_crossfade_toggle_subtitle),
                        checked = crossfadeEnabled,
                        onCheckedChange = onToggleCrossfade,
                        enabled = crossfadeInteractive,
                    )
                    AnimatedVisibility(visible = crossfadeEnabled) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.menu_crossfade_duration_label),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.menu_crossfade_seconds, activeCrossfadeSec),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = crossfadeAccent,
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val canDecrease = crossfadeInteractive && activeCrossfadeSec > 1
                                val canIncrease = crossfadeInteractive &&
                                    activeCrossfadeSec < CrossfadeEngine.MAX_SECONDS
                                IconButton(
                                    onClick = {
                                        crossfadeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectCrossfadeSeconds(activeCrossfadeSec - 1)
                                    },
                                    enabled = canDecrease,
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Remove,
                                            contentDescription = stringResource(R.string.cd_decrease_crossfade),
                                            tint = MaterialTheme.colorScheme.onBackground.copy(
                                                alpha = if (canDecrease) 0.92f else 0.32f,
                                            ),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                CrossfadeDurationSlider(
                                    seconds = activeCrossfadeSec,
                                    enabled = crossfadeInteractive,
                                    onSecondsChange = onSelectCrossfadeSeconds,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp),
                                )
                                IconButton(
                                    onClick = {
                                        crossfadeHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectCrossfadeSeconds(activeCrossfadeSec + 1)
                                    },
                                    enabled = canIncrease,
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = stringResource(R.string.cd_increase_crossfade),
                                            tint = MaterialTheme.colorScheme.onBackground.copy(
                                                alpha = if (canIncrease) 0.92f else 0.32f,
                                            ),
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 46.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = stringResource(R.string.menu_crossfade_seconds_short, 1),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.menu_crossfade_seconds_short,
                                        CrossfadeEngine.MAX_SECONDS,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                    if (crossfadeBypassed) {
                        Text(
                            text = stringResource(R.string.menu_crossfade_note),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Section 4: Channel balance (L/R) & Mono downmix (64-bit DSP, placed above Lyrics)
            val bypassedByOriginalQuality = outputInfo.isOriginalQualityBypassActive(settingsState.bitPerfectEnabled)
            val channelInteractive = !bypassedByOriginalQuality
            val balancePct = (channelBalance.coerceIn(-1f, 1f) * 100f).roundToInt()
            val balanceLabel = when {
                balancePct < 0 -> stringResource(R.string.eq_balance_left, -balancePct)
                balancePct > 0 -> stringResource(R.string.eq_balance_right, balancePct)
                else -> stringResource(R.string.eq_balance_center)
            }
            val sectionTitleColor = LocalNicheeThemeTokens.current.sectionTitleColor
                ?: MaterialTheme.colorScheme.primary
            SectionCard(title = stringResource(R.string.eq_channel_section_title)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (channelInteractive) 1f else 0.45f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.eq_balance_label),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(enabled = channelInteractive && balancePct != 0) {
                                    onChangeChannelBalance(0f)
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = balanceLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (balancePct != 0) {
                                    sectionTitleColor
                                } else {
                                    MaterialTheme.colorScheme.onBackground
                                },
                            )
                        }
                    }
                    HorizontalBalanceSlider(
                        balance = channelBalance,
                        enabled = channelInteractive,
                        onBalanceChange = onChangeChannelBalance,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "L",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                        Text(
                            text = stringResource(R.string.eq_balance_center),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                        Text(
                            text = "R",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        )
                    }
                    Text(
                        text = stringResource(R.string.eq_balance_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                    SettingSwitchRow(
                        title = stringResource(R.string.eq_mono_title),
                        subtitle = stringResource(R.string.eq_mono_subtitle),
                        checked = monoAudioEnabled,
                        onCheckedChange = onToggleMonoAudio,
                        enabled = channelInteractive,
                    )
                    if (bypassedByOriginalQuality) {
                        Text(
                            text = stringResource(R.string.eq_bit_perfect_bypass_note),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Section 5: Lyrics sources & offline mode control
            SectionCard(title = stringResource(R.string.menu_lyrics_section)) {
                SettingSwitchRow(
                    title = stringResource(R.string.menu_lyrics_online_title),
                    subtitle = stringResource(R.string.menu_lyrics_online_subtitle),
                    checked = settingsState.onlineLyricsEnabled,
                    onCheckedChange = onToggleOnlineLyrics,
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
                SettingSwitchRow(
                    title = stringResource(R.string.menu_lyrics_netease_title),
                    subtitle = stringResource(R.string.menu_lyrics_netease_subtitle),
                    checked = settingsState.neteaseLyricsEnabled,
                    onCheckedChange = onToggleNeteaseLyrics,
                    enabled = settingsState.onlineLyricsEnabled,
                )
            }

            // Section 5: Misc (Sleep timer, listening history, folder grouping, and global haptic feedback)
            SectionCard(title = stringResource(R.string.menu_misc_section)) {
                SleepTimerSettingsRow(
                    sleepTimerState = sleepTimerState,
                    remainingMsProvider = sleepTimerRemainingMsProvider,
                    onClick = { showSleepTimer = true },
                )
                Spacer(modifier = Modifier.height(8.dp))
                val historySummary = if (settingsState.listeningStats.totalPlays > 0) {
                    stringResource(
                        R.string.history_summary_counts,
                        settingsState.listeningStats.totalPlays,
                        settingsState.listeningStats.uniqueTracksPlayed,
                    )
                } else {
                    stringResource(R.string.history_summary_empty)
                }
                SettingsPickerRow(
                    icon = Icons.Rounded.History,
                    title = stringResource(R.string.history_clear_title),
                    summary = historySummary,
                    onClick = {
                        if (settingsState.listeningStats.totalPlays > 0) {
                            showClearHistoryDialog = true
                        }
                    },
                )
                Spacer(modifier = Modifier.height(8.dp))
                SettingsPickerRow(
                    icon = Icons.Rounded.SaveAlt,
                    title = stringResource(R.string.backup_title),
                    summary = stringResource(R.string.backup_row_subtitle),
                    onClick = { showBackupSheet = true },
                )
                Spacer(modifier = Modifier.height(8.dp))
                SettingsPickerRow(
                    icon = Icons.Rounded.Description,
                    title = stringResource(R.string.diagnostics_export_title),
                    summary = stringResource(R.string.diagnostics_export_subtitle),
                    onClick = { exportDiagnosticsLauncher.launch(DiagnosticsReportBuilder.defaultFileName()) },
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
                SettingSwitchRow(
                    title = stringResource(R.string.menu_misc_group_albums_title),
                    subtitle = stringResource(R.string.menu_misc_group_albums_subtitle),
                    checked = settingsState.groupSubfoldersAsAlbums,
                    onCheckedChange = onToggleGroupSubfoldersAsAlbums,
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 10.dp),
                )
                SettingSwitchRow(
                    title = stringResource(R.string.menu_misc_haptic_title),
                    subtitle = stringResource(R.string.menu_misc_haptic_subtitle),
                    checked = settingsState.hapticFeedbackEnabled,
                    onCheckedChange = onToggleHapticFeedback,
                )
            }
        }

        Column(
            modifier = Modifier
                .widthIn(max = if (useTwoColumnSettings) 1160.dp else 720.dp)
                .fillMaxWidth()
                .padding(
                    horizontal = if (useTwoColumnSettings) 24.dp else 16.dp,
                    vertical = if (useTwoColumnSettings) 16.dp else 14.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.menu_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            if (useTwoColumnSettings) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        primarySettingsCards()
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        secondarySettingsCards()
                    }
                }
            } else {
                primarySettingsCards()
                secondarySettingsCards()
            }

            AppAboutFooter()
        }
    }

    if (showFolderPicker) {
        MusicFoldersPickerSheet(
            rootFolder = settingsState.rootFolder,
            availableRootFolders = settingsState.availableRootFolders,
            nodes = settingsState.folderFilterNodes,
            rootDirectTrackCount = settingsState.previewRootDirectTrackCount,
            excludedFolders = settingsState.excludedFolders,
            onPreviewRootFolder = onPreviewRootFolder,
            onSave = { nextRoot, nextExcluded ->
                onSaveFolderSelection(nextRoot, nextExcluded)
                showFolderPicker = false
            },
            onDismiss = {
                onPreviewRootFolder(null)
                showFolderPicker = false
            },
        )
    }

    if (showThemePicker) {
        ThemePickerSheet(
            selectedMode = settingsState.themeMode,
            onSelectMode = { mode ->
                onSelectThemeMode(mode)
                showThemePicker = false
            },
            onDismiss = { showThemePicker = false },
        )
    }

    if (showLanguagePicker) {
        LanguagePickerSheet(
            selectedLanguage = currentLanguage,
            onSelectLanguage = { language ->
                onSelectLanguage(language)
                showLanguagePicker = false
            },
            onDismiss = { showLanguagePicker = false },
        )
    }

    if (showSleepTimer) {
        SleepTimerSheet(
            state = sleepTimerState,
            remainingMsProvider = sleepTimerRemainingMsProvider,
            onSelectMinutes = onSelectSleepTimerMinutes,
            onSelectSeconds = onSelectSleepTimerSeconds,
            onSelectEndOfTrack = onSelectSleepTimerEndOfTrack,
            onCancelTimer = onCancelSleepTimer,
            onDismiss = { showSleepTimer = false },
        )
    }

    if (showClearHistoryDialog) {
        ClearListeningHistoryDialog(
            onConfirm = {
                onClearListeningHistory()
                showClearHistoryDialog = false
            },
            onDismiss = { showClearHistoryDialog = false },
        )
    }

    if (showBackupSheet) {
        BackupRestoreSheet(
            busy = settingsState.backupBusy,
            onExportClick = { exportBackupLauncher.launch(defaultBackupFileName()) },
            onRestoreClick = {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onDismiss = { showBackupSheet = false },
        )
    }

    val restoreUri = pendingRestoreUri
    if (restoreUri != null) {
        RestoreBackupConfirmDialog(
            onConfirm = {
                pendingRestoreUri = null
                onImportBackup(restoreUri)
            },
            onDismiss = { pendingRestoreUri = null },
        )
    }

    val backupFeedback = settingsState.backupFeedback
    if (backupFeedback != null) {
        BackupFeedbackDialog(
            feedback = backupFeedback,
            onDismiss = onDismissBackupFeedback,
        )
    }

    val diagnosticsFeedback = settingsState.diagnosticsFeedback
    if (diagnosticsFeedback != null) {
        DiagnosticsFeedbackDialog(
            feedback = diagnosticsFeedback,
            onDismiss = onDismissDiagnosticsFeedback,
        )
    }
}

@Composable
private fun DiagnosticsFeedbackDialog(feedback: DiagnosticsExportFeedback, onDismiss: () -> Unit) {
    val (title, body) = when (feedback) {
        is DiagnosticsExportFeedback.Success ->
            stringResource(R.string.diagnostics_export_success_title) to
                stringResource(R.string.diagnostics_export_success_body)

        is DiagnosticsExportFeedback.Failure ->
            stringResource(R.string.diagnostics_export_failed_title) to
                feedback.reason.ifBlank { stringResource(R.string.backup_generic_error) }
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = { Text(text = body) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun SettingsPickerRow(icon: ImageVector, title: String, summary: String? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LocalNicheeThemeTokens.current.sectionTitleColor
                ?: MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private data class ThemeOptionItem(
    val mode: AppThemeMode,
    val labelRes: Int,
    val firstHalf: Color,
    val secondHalf: Color,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemePickerSheet(selectedMode: AppThemeMode, onSelectMode: (AppThemeMode) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val options = remember(context) {
        buildList {
            add(
                ThemeOptionItem(
                    AppThemeMode.ORANGE_DARK,
                    R.string.theme_orange_dark,
                    OrangeDarkBackground,
                    OrangeDarkPrimary,
                ),
            )
            add(
                ThemeOptionItem(
                    AppThemeMode.MIDNIGHT_BLUE,
                    R.string.theme_midnight_blue,
                    MidnightBlueBackground,
                    MidnightBluePrimary,
                ),
            )
            add(
                ThemeOptionItem(
                    AppThemeMode.FOREST_GREEN,
                    R.string.theme_forest_green,
                    ForestGreenBackground,
                    ForestGreenPrimary,
                ),
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val dynamicScheme = dynamicDarkColorScheme(context)
                add(
                    ThemeOptionItem(
                        AppThemeMode.DYNAMIC_COLOR,
                        R.string.theme_dynamic_color,
                        dynamicScheme.primary,
                        dynamicScheme.tertiary,
                    ),
                )
            }
            add(ThemeOptionItem(AppThemeMode.DARK, R.string.theme_dark_oled, OledBackground, OledBackground))
            add(ThemeOptionItem(AppThemeMode.LIGHT, R.string.theme_light, LightBackground, LightBackground))
            add(ThemeOptionItem(AppThemeMode.SYSTEM, R.string.theme_system, OledBackground, LightBackground))
        }
    }
    SettingsOptionPickerSheet(
        title = stringResource(R.string.menu_theme_section),
        options = options,
        key = { it.mode.name },
        isSelected = { it.mode == selectedMode },
        label = { stringResource(it.labelRes) },
        leading = { option ->
            val borderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            Canvas(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .border(1.25.dp, borderColor, CircleShape),
            ) {
                if (option.firstHalf == option.secondHalf) {
                    drawRect(color = option.firstHalf)
                } else {
                    drawArc(
                        color = option.firstHalf,
                        startAngle = 135f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height),
                    )
                    drawArc(
                        color = option.secondHalf,
                        startAngle = -45f,
                        sweepAngle = 180f,
                        useCenter = true,
                        topLeft = Offset.Zero,
                        size = Size(size.width, size.height),
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        },
        onSelect = { onSelectMode(it.mode) },
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanguagePickerSheet(
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = remember {
        listOf(
            AppLanguage.ENGLISH to R.string.language_english,
            AppLanguage.VIETNAMESE to R.string.language_vietnamese,
        )
    }
    SettingsOptionPickerSheet(
        title = stringResource(R.string.menu_language_section),
        options = options,
        key = { it.first.name },
        isSelected = { it.first == selectedLanguage },
        label = { stringResource(it.second) },
        onSelect = { onSelectLanguage(it.first) },
        onDismiss = onDismiss,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> SettingsOptionPickerSheet(
    title: String,
    options: List<T>,
    key: (T) -> Any,
    isSelected: (T) -> Boolean,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    leading: (@Composable (T) -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp)
                .heightIn(max = 460.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(options, key = key) { option ->
                    val selected = isSelected(option)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = if (selected) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(option) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            leading?.invoke(option)
                            Text(
                                text = label(option),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onBackground
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MusicFoldersPickerSheet(
    rootFolder: String,
    availableRootFolders: List<String>,
    nodes: List<FolderFilterNode>,
    rootDirectTrackCount: Int,
    excludedFolders: Set<String>,
    onPreviewRootFolder: (String) -> Unit,
    onSave: (String, Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draftRootFolder by remember { mutableStateOf(rootFolder) }
    var draftExcludedFolders by remember { mutableStateOf(excludedFolders) }
    var expandedPaths by remember(draftRootFolder) { mutableStateOf(emptySet<String>()) }

    // Precompute O(1) parent lookup + O(M + E) selection states & live draft track count
    val nodeByPath = remember(nodes) { nodes.associateBy { it.path } }
    val selectionStates = remember(nodes, draftExcludedFolders) {
        FolderExclusionHelper.computeSelectionStates(nodes, draftExcludedFolders)
    }
    val previewIncludedTracks = remember(nodes, rootDirectTrackCount, draftExcludedFolders) {
        rootDirectTrackCount + nodes.sumOf { node ->
            if (!FolderExclusionHelper.isPathExcluded(node.path, draftExcludedFolders)) {
                node.directTrackCount
            } else {
                0
            }
        }
    }

    // Only display root-level children + descendants whose ancestors are all expanded (O(M * D))
    val visibleNodes = remember(nodes, nodeByPath, expandedPaths) {
        val visible = ArrayList<FolderFilterNode>()
        nodes.forEach { node ->
            if (node.depth == 0) {
                visible.add(node)
            } else {
                var ancestor = node.parentPath
                var allAncestorsExpanded = true
                while (ancestor != null) {
                    if (ancestor !in expandedPaths) {
                        allAncestorsExpanded = false
                        break
                    }
                    ancestor = nodeByPath[ancestor]?.parentPath
                }
                if (allAncestorsExpanded) visible.add(node)
            }
        }
        visible
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .heightIn(max = 580.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.menu_music_folders_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.library_track_count, previewIncludedTracks),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (draftExcludedFolders.isNotEmpty()) {
                    TextButton(onClick = { draftExcludedFolders = emptySet() }) {
                        Text(text = stringResource(R.string.folder_picker_select_all))
                    }
                }
                TextButton(onClick = { onSave(draftRootFolder, draftExcludedFolders) }) {
                    Text(text = stringResource(R.string.action_save))
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
            ) {
                availableRootFolders.forEach { folder ->
                    val label = folder.ifBlank { stringResource(R.string.root_folder_all) }
                    val isSelected = folder.equals(draftRootFolder, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            if (!isSelected) {
                                draftRootFolder = folder
                                onPreviewRootFolder(folder)
                            }
                        },
                        label = { Text(text = label) },
                        colors = nicheeFilterChipColors(),
                        border = nicheeFilterChipBorder(selected = isSelected),
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            if (visibleNodes.isEmpty()) {
                EmptyStateMessage(
                    text = stringResource(R.string.folder_picker_empty),
                    fillMaxSize = false,
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(vertical = 6.dp),
                ) {
                    items(visibleNodes, key = { it.path }, contentType = { "folder_node" }) { node ->
                        val state = selectionStates[node.path] ?: FolderSelectionState.INCLUDED
                        val toggleState = when (state) {
                            FolderSelectionState.INCLUDED -> ToggleableState.On
                            FolderSelectionState.PARTIAL -> ToggleableState.Indeterminate
                            FolderSelectionState.EXCLUDED -> ToggleableState.Off
                        }
                        val isExpanded = node.path in expandedPaths
                        val toggleDraftFolder = {
                            draftExcludedFolders = FolderExclusionHelper.toggleFolder(
                                targetPath = node.path,
                                allNodes = nodes,
                                currentExcluded = draftExcludedFolders,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (node.hasChildren) {
                                        expandedPaths = if (isExpanded) {
                                            expandedPaths - node.path
                                        } else {
                                            expandedPaths + node.path
                                        }
                                    } else {
                                        toggleDraftFolder()
                                    }
                                }
                                .padding(
                                    start = (node.depth * 18).dp,
                                    end = 4.dp,
                                    top = 2.dp,
                                    bottom = 2.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (node.hasChildren) {
                                IconButton(
                                    onClick = {
                                        expandedPaths = if (isExpanded) {
                                            expandedPaths - node.path
                                        } else {
                                            expandedPaths + node.path
                                        }
                                    },
                                    modifier = Modifier.size(NicheeDimens.MinTouchTarget),
                                ) {
                                    Icon(
                                        imageVector = if (isExpanded) {
                                            Icons.Rounded.ExpandLess
                                        } else {
                                            Icons.Rounded.ExpandMore
                                        },
                                        contentDescription = stringResource(
                                            if (isExpanded) R.string.cd_collapse_folder else R.string.cd_expand_folder,
                                            node.name,
                                        ),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(NicheeDimens.MinTouchTarget))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = node.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (state == FolderSelectionState.EXCLUDED) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onBackground
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.library_track_count, node.totalTrackCount),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            TriStateCheckbox(
                                state = toggleState,
                                onClick = toggleDraftFolder,
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = nicheeSwitchColors(),
        )
    }
}

@Composable
internal fun nicheeSwitchColors(): SwitchColors {
    val cs = MaterialTheme.colorScheme
    return SwitchDefaults.colors(
        checkedThumbColor = cs.onPrimary,
        checkedTrackColor = cs.primary,
        checkedBorderColor = cs.primary,
        uncheckedThumbColor = cs.onSurfaceVariant,
        uncheckedTrackColor = cs.surfaceVariant,
        uncheckedBorderColor = cs.outline,
        disabledCheckedThumbColor = cs.onPrimary.copy(alpha = 0.5f),
        disabledCheckedTrackColor = cs.primary.copy(alpha = 0.35f),
        disabledUncheckedThumbColor = cs.onSurfaceVariant.copy(alpha = 0.45f),
        disabledUncheckedTrackColor = cs.surfaceVariant.copy(alpha = 0.5f),
        disabledUncheckedBorderColor = cs.outline.copy(alpha = 0.4f),
    )
}

@Composable
private fun AppAboutFooter() {
    val context = LocalContext.current
    val versionName = remember(context) {
        try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName.orEmpty().ifBlank { "1.0" }
        } catch (_: Exception) {
            "1.0"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = stringResource(R.string.about_app_version, stringResource(R.string.app_name), versionName),
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(R.string.about_developer, DEVELOPER_HANDLE),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        )
    }
}

private const val DEVELOPER_HANDLE = "sickyturtlez"

@Composable
private fun SectionCard(
    title: String,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = LocalNicheeThemeTokens.current.sectionTitleColor
                        ?: MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (headerAction != null) {
                    headerAction()
                }
            }
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun CrossfadeDurationSlider(
    seconds: Int,
    enabled: Boolean,
    onSecondsChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColor = LocalNicheeThemeTokens.current.sectionTitleColor
        ?: MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val thumbCoreColor = MaterialTheme.colorScheme.onPrimary
    val haptic = LocalHapticFeedback.current
    val latestOnChange by rememberUpdatedState(onSecondsChange)
    val clamped = CrossfadeEngine.clampEnabledSeconds(seconds)
    val latestSeconds by rememberUpdatedState(clamped)

    Canvas(
        modifier = modifier.pointerInput(enabled) {
            if (!enabled) return@pointerInput
            val minSec = 1
            val maxSec = CrossfadeEngine.MAX_SECONDS
            val span = (maxSec - minSec).toFloat()
            val padPx = 11.dp.toPx()

            fun xToSeconds(x: Float): Int {
                val usable = (size.width - padPx * 2f).coerceAtLeast(1f)
                val fraction = ((x - padPx) / usable).coerceIn(0f, 1f)
                return (minSec + (fraction * span).roundToInt()).coerceIn(minSec, maxSec)
            }

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startX = down.position.x
                val startY = down.position.y
                val touchSlop = viewConfiguration.touchSlop
                var lastStep = latestSeconds
                var dragMode = 0 // 0 = undecided, 1 = horizontal scrub, -1 = vertical scroll

                fun applyAtX(x: Float) {
                    val next = xToSeconds(x)
                    if (next != lastStep) {
                        lastStep = next
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestOnChange(next)
                    }
                }

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        // Clean tap without scrolling updates duration; vertical scroll never touches it.
                        if (dragMode == 0) {
                            applyAtX(change.position.x)
                        }
                        break
                    }
                    if (dragMode == 0) {
                        val dx = abs(change.position.x - startX)
                        val dy = abs(change.position.y - startY)
                        if (dy > touchSlop && dy > dx) {
                            dragMode = -1
                            break
                        }
                        if (dx > touchSlop && dx > dy * 1.25f) {
                            dragMode = 1
                            change.consume()
                            applyAtX(change.position.x)
                        }
                    } else if (dragMode == 1) {
                        change.consume()
                        applyAtX(change.position.x)
                    }
                }
            }
        },
    ) {
        val minSec = 1
        val maxSec = CrossfadeEngine.MAX_SECONDS
        val pad = 11.dp.toPx()
        val usableWidth = (size.width - pad * 2f).coerceAtLeast(1f)
        val centerY = size.height / 2f
        val trackHeight = 5.dp.toPx()
        val fraction = ((clamped - minSec).toFloat() / (maxSec - minSec).toFloat()).coerceIn(0f, 1f)
        val thumbX = pad + fraction * usableWidth

        // Inactive rail
        drawRoundRect(
            color = trackColor.copy(alpha = 0.7f),
            topLeft = Offset(pad, centerY - trackHeight / 2f),
            size = Size(usableWidth, trackHeight),
            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
        )

        // Subtle ambient glow under active fill
        val activeWidth = (thumbX - pad).coerceAtLeast(0f)
        if (activeWidth > 0f) {
            drawRoundRect(
                color = activeColor.copy(alpha = 0.22f),
                topLeft = Offset(pad, centerY - trackHeight * 1.15f),
                size = Size(activeWidth, trackHeight * 2.3f),
                cornerRadius = CornerRadius(trackHeight, trackHeight),
            )
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(pad, centerY - trackHeight / 2f),
                size = Size(activeWidth, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
            )
        }

        // Crisp discrete tick dots for 1s..8s
        val dotRadius = 2.dp.toPx()
        for (step in minSec..maxSec) {
            val stepFraction = (step - minSec).toFloat() / (maxSec - minSec).toFloat()
            val dotX = pad + stepFraction * usableWidth
            if (abs(dotX - thumbX) < 10.dp.toPx()) continue
            val isCovered = step <= clamped
            drawCircle(
                color = if (isCovered) {
                    thumbCoreColor.copy(alpha = 0.55f)
                } else {
                    trackColor.copy(alpha = 0.95f)
                },
                radius = dotRadius,
                center = Offset(dotX, centerY),
            )
        }

        // Tactile circular thumb with soft outer halo & crisp inner highlight
        drawCircle(
            color = activeColor.copy(alpha = 0.24f),
            radius = 12.dp.toPx(),
            center = Offset(thumbX, centerY),
        )
        drawCircle(
            color = activeColor,
            radius = 8.5.dp.toPx(),
            center = Offset(thumbX, centerY),
        )
        drawCircle(
            color = thumbCoreColor.copy(alpha = 0.92f),
            radius = 3.dp.toPx(),
            center = Offset(thumbX, centerY),
        )
    }
}

@Composable
private fun SleepTimerSettingsRow(
    sleepTimerState: SleepTimerState,
    remainingMsProvider: () -> Long,
    onClick: () -> Unit,
) {
    val summary = rememberSleepTimerSummary(
        state = sleepTimerState,
        remainingMsProvider = remainingMsProvider,
    )
    SettingsPickerRow(
        icon = Icons.Rounded.Bedtime,
        title = stringResource(R.string.sleep_timer_title),
        summary = summary,
        onClick = onClick,
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun MenuAndAudioOutputPreview() {
    NicheeTheme {
        MenuAndAudioOutputScreen(
            settingsState = SettingsUiState(
                rootFolder = "Music",
                availableRootFolders = listOf("", "Music", "Download"),
                totalTrackCount = 3044,
                replayGainMode = ReplayGainMode.ALBUM,
                bitPerfectEnabled = false,
            ),
            playbackState = PlaybackUiState(
                audioOutputInfo = AudioOutputInfo(
                    routeType = AudioRouteType.USB_DAC,
                    deviceName = "USB-C Hi-Res DAC",
                    actualOutput = ActualOutputFormat("PCM 32-bit float", 96_000, 2, true),
                    bitPerfectApiSupported = true,
                    bitPerfectSupportedByDevice = true,
                    supportedUsbMixerFormats = listOf(
                        SupportedMixerFormat("PCM 24-bit", 44_100, true),
                        SupportedMixerFormat("PCM 24-bit", 96_000, true),
                    ),
                ),
            ),
            onRescanLibrary = {},
            onSelectReplayGain = {},
            onToggleBitPerfect = {},
        )
    }
}
