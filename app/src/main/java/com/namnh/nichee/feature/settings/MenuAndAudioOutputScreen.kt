package com.namnh.nichee.feature.settings

import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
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
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.FolderExclusionHelper
import com.namnh.nichee.domain.FolderFilterNode
import com.namnh.nichee.domain.FolderSelectionState
import com.namnh.nichee.playback.ActualOutputFormat
import com.namnh.nichee.playback.AudioOutputInfo
import com.namnh.nichee.playback.AudioRouteType
import com.namnh.nichee.playback.PlaybackUiState
import com.namnh.nichee.playback.SupportedMixerFormat
import com.namnh.nichee.playback.UsbMixerMode

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MenuAndAudioOutputScreen(
    settingsState: SettingsUiState,
    playbackState: PlaybackUiState,
    onSelectRootFolder: (String) -> Unit,
    onRescanLibrary: () -> Unit,
    onSelectReplayGain: (ReplayGainMode) -> Unit,
    onToggleBitPerfect: (Boolean) -> Unit,
    onToggleOnlineLyrics: (Boolean) -> Unit = {},
    onToggleNeteaseLyrics: (Boolean) -> Unit = {},
    onSelectThemeMode: (AppThemeMode) -> Unit = {},
    onToggleFolderIncluded: (String) -> Unit = {},
    onClearExcludedFolders: () -> Unit = {},
    currentLanguage: AppLanguage = AppLanguage.ENGLISH,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val outputInfo = playbackState.audioOutputInfo
    val currentTrack = playbackState.currentTrack
    var showFolderPicker by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
        Text(
            text = stringResource(R.string.menu_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )

        // Theme selector (Dark OLED / Light / Follow device)
        SectionCard(title = stringResource(R.string.menu_theme_section)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val themeOptions = listOf(
                    AppThemeMode.DARK to R.string.theme_dark_oled,
                    AppThemeMode.LIGHT to R.string.theme_light,
                    AppThemeMode.SYSTEM to R.string.theme_system,
                )
                themeOptions.forEach { (mode, labelRes) ->
                    FilterChip(
                        selected = settingsState.themeMode == mode,
                        onClick = { onSelectThemeMode(mode) },
                        label = { Text(text = stringResource(labelRes)) },
                    )
                }
            }
        }

        // Language selector (English default / Tiếng Việt)
        SectionCard(title = stringResource(R.string.menu_language_section)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = currentLanguage == AppLanguage.ENGLISH,
                    onClick = { onSelectLanguage(AppLanguage.ENGLISH) },
                    label = { Text(text = stringResource(R.string.language_english)) },
                )
                FilterChip(
                    selected = currentLanguage == AppLanguage.VIETNAMESE,
                    onClick = { onSelectLanguage(AppLanguage.VIETNAMESE) },
                    label = { Text(text = stringResource(R.string.language_vietnamese)) },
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
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha),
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { showFolderPicker = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.menu_music_folders_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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

        // Section 2: ReplayGain
        SectionCard(title = stringResource(R.string.menu_replaygain_section)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = listOf(
                    ReplayGainMode.OFF to R.string.menu_replaygain_off,
                    ReplayGainMode.TRACK to R.string.menu_replaygain_track,
                    ReplayGainMode.ALBUM to R.string.menu_replaygain_album,
                )
                options.forEach { (mode, labelRes) ->
                    FilterChip(
                        selected = settingsState.replayGainMode == mode,
                        onClick = { onSelectReplayGain(mode) },
                        enabled = !settingsState.bitPerfectEnabled,
                        label = { Text(text = stringResource(labelRes)) },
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

        // Section 3: Audio Output Path & Bit-perfect USB DAC (Android 14+)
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
                outputInfo.usbMixerMode == UsbMixerMode.BIT_PERFECT -> stringResource(R.string.output_bit_perfect_active)
                outputInfo.usbMixerMode == UsbMixerMode.HIFI_NATIVE_RATE -> stringResource(R.string.output_hifi_native_rate_active)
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

            if (outputInfo.routeType == AudioRouteType.BLUETOOTH) {
                Text(
                    text = stringResource(R.string.output_bluetooth_note),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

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
                            Text(
                                text = "• ${fmt.encodingLabel} · ${AudioTextFormatter.formatSampleRateKhz(fmt.sampleRateHz)} ($modeTag)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Section 4: Lyrics sources & offline mode control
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

        AppAboutFooter()
        }
    }

    if (showFolderPicker) {
        MusicFoldersPickerSheet(
            rootFolder = settingsState.rootFolder,
            availableRootFolders = settingsState.availableRootFolders,
            nodes = settingsState.folderFilterNodes,
            excludedFolders = settingsState.excludedFolders,
            totalIncludedTracks = settingsState.totalTrackCount,
            onSelectRootFolder = onSelectRootFolder,
            onToggleFolderIncluded = onToggleFolderIncluded,
            onResetAll = onClearExcludedFolders,
            onDismiss = { showFolderPicker = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MusicFoldersPickerSheet(
    rootFolder: String,
    availableRootFolders: List<String>,
    nodes: List<FolderFilterNode>,
    excludedFolders: Set<String>,
    totalIncludedTracks: Int,
    onSelectRootFolder: (String) -> Unit,
    onToggleFolderIncluded: (String) -> Unit,
    onResetAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var expandedPaths by remember(rootFolder) { mutableStateOf(emptySet<String>()) }

    // Only display root-level children + descendants whose ancestors are all expanded
    val visibleNodes = remember(nodes, expandedPaths) {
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
                    ancestor = nodes.firstOrNull { it.path == ancestor }?.parentPath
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
                        text = stringResource(R.string.library_track_count, totalIncludedTracks),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (excludedFolders.isNotEmpty()) {
                    TextButton(onClick = onResetAll) {
                        Text(text = stringResource(R.string.folder_picker_select_all))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.action_done))
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.menu_root_folder),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
            ) {
                availableRootFolders.forEach { folder ->
                    val label = folder.ifBlank { stringResource(R.string.root_folder_all) }
                    FilterChip(
                        selected = folder.equals(rootFolder, ignoreCase = true),
                        onClick = { onSelectRootFolder(folder) },
                        label = { Text(text = label) },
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
                    items(visibleNodes, key = { it.path }) { node ->
                        val state = FolderExclusionHelper.selectionStateFor(
                            nodePath = node.path,
                            allNodes = nodes,
                            excludedPaths = excludedFolders,
                        )
                        val toggleState = when (state) {
                            FolderSelectionState.INCLUDED -> ToggleableState.On
                            FolderSelectionState.PARTIAL -> ToggleableState.Indeterminate
                            FolderSelectionState.EXCLUDED -> ToggleableState.Off
                        }
                        val isExpanded = node.path in expandedPaths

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
                                        onToggleFolderIncluded(node.path)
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
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isExpanded) {
                                            Icons.Rounded.ExpandLess
                                        } else {
                                            Icons.Rounded.ExpandMore
                                        },
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.width(34.dp))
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
                                onClick = { onToggleFolderIncluded(node.path) },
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
private fun nicheeSwitchColors(): SwitchColors {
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
                    color = MaterialTheme.colorScheme.primary,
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
                    bitPerfectActive = false,
                    supportedUsbMixerFormats = listOf(
                        SupportedMixerFormat("PCM 24-bit", 44_100, true),
                        SupportedMixerFormat("PCM 24-bit", 96_000, true),
                    ),
                ),
            ),
            onSelectRootFolder = {},
            onRescanLibrary = {},
            onSelectReplayGain = {},
            onToggleBitPerfect = {},
        )
    }
}
