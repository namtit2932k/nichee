package com.namnh.nichee.feature.settings

import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.namnh.nichee.R
import com.namnh.nichee.core.ui.LocalHapticFeedbackEnabled
import com.namnh.nichee.core.ui.NicheePillButton
import com.namnh.nichee.core.ui.nicheeAmbientBackdrop
import com.namnh.nichee.core.ui.performNicheeHapticTick
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens
import com.namnh.nichee.domain.BiquadCoefficients
import com.namnh.nichee.domain.BiquadFilterType
import com.namnh.nichee.domain.EqualizerBand
import com.namnh.nichee.domain.EqualizerConfig
import com.namnh.nichee.domain.EqualizerDefaults
import com.namnh.nichee.domain.EqualizerMode
import com.namnh.nichee.domain.EqualizerPreset
import com.namnh.nichee.playback.AudioOutputInfo
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface GainEditTarget {
    val label: String
    val currentDb: Float

    data class Preamp(override val label: String, override val currentDb: Float) : GainEditTarget
    data class Band(val index: Int, override val label: String, override val currentDb: Float) : GainEditTarget
}

@Composable
fun EqualizerScreen(
    uiState: EqualizerUiState,
    audioOutputInfo: AudioOutputInfo,
    bitPerfectSettingEnabled: Boolean,
    isCompactHeight: Boolean = false,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectMode: (EqualizerMode) -> Unit,
    onChangePreamp: (Float) -> Unit,
    onChangeBandGain: (Int, Float) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onResetFlat: () -> Unit,
    onSaveCustomPreset: (String) -> Boolean,
    onDeleteCustomPreset: (String) -> Unit,
    onImportAutoEq: (String, String) -> Boolean,
    onChangeBalance: (Float) -> Unit = {},
    onToggleMono: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedPresetsRowState = rememberLazyListState()
    val config = uiState.config
    val bypassedByOriginalQuality = audioOutputInfo.isOriginalQualityBypassActive(bitPerfectSettingEnabled)

    var showSaveDialog by remember { mutableStateOf(false) }
    var deletePresetTarget by remember { mutableStateOf<EqualizerPreset?>(null) }
    var editGainTarget by remember { mutableStateOf<GainEditTarget?>(null) }

    val importFailedMsg = stringResource(R.string.eq_import_failed)
    val importSuccessMsg = stringResource(R.string.eq_import_success)
    val preampTitleLabel = stringResource(R.string.eq_preamp_label)

    val autoEqLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val rawText = readBoundedUtf8Uri(context, uri, MAX_AUTOEQ_FILE_BYTES)
                    val fileName = resolveDisplayName(context, uri)
                    rawText to fileName
                }.getOrNull()
            }
            val ok = if (loaded != null) onImportAutoEq(loaded.first, loaded.second) else false
            Toast.makeText(
                context,
                if (ok) importSuccessMsg else importFailedMsg,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val eqInteractive = config.enabled && !bypassedByOriginalQuality
    val controlsAlpha = if (eqInteractive) 1f else 0.45f
    val tokens = LocalNicheeThemeTokens.current
    val sectionTitleColor = tokens.sectionTitleColor ?: MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .nicheeAmbientBackdrop()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header row: Equalizer title + generous Reset pill + master Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.eq_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                NicheePillButton(
                    onClick = onResetFlat,
                    enabled = eqInteractive,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.alpha(controlsAlpha),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = sectionTitleColor,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_reset),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = nicheeSwitchColors(),
                )
            }

            if (bypassedByOriginalQuality) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.eq_bit_perfect_bypass_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            // Full-width segmented mode switcher (10-band | AutoEQ)
            SegmentedModeBar(
                selectedMode = config.mode,
                enabled = eqInteractive,
                onSelectMode = onSelectMode,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(controlsAlpha),
            )

            // Card 1: Live Frequency Response Curve
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EqualizerResponseCurve(
                        config = config,
                        active = config.enabled && !bypassedByOriginalQuality,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (isCompactHeight) 92.dp else 118.dp),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CURVE_AXIS_LABELS.forEach { label ->
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            )
                        }
                    }
                }
            }

            if (config.mode == EqualizerMode.GRAPHIC_10_BAND) {
                // Card 2: 10-Band Vertical Graphic Faders (aligned identically with Presets & Preamp)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(controlsAlpha),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.eq_bands_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = sectionTitleColor,
                            )
                            Text(
                                text = stringResource(R.string.eq_tap_value_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            EqualizerDefaults.GRAPHIC_LABELS.forEachIndexed { index, label ->
                                val gain = config.bandGainsDb.getOrElse(index) { 0f }
                                val freqText = if (label.endsWith("k")) "${label.dropLast(1)} kHz" else "$label Hz"
                                VerticalBandSlider(
                                    label = label,
                                    gainDb = gain,
                                    enabled = config.enabled && !bypassedByOriginalQuality,
                                    trackHeight = if (isCompactHeight) 144.dp else 184.dp,
                                    onGainChange = { newGain -> onChangeBandGain(index, newGain) },
                                    onTapValue = {
                                        editGainTarget = GainEditTarget.Band(
                                            index = index,
                                            label = freqText,
                                            currentDb = gain,
                                        )
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.eq_zone_bass),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                            )
                            Text(
                                text = stringResource(R.string.eq_zone_mid),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                            )
                            Text(
                                text = stringResource(R.string.eq_zone_treble),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                            )
                        }
                    }
                }

                // Card 3: Presets (aligned cleanly in its own card + dedicated visible Saved presets row)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(controlsAlpha),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.eq_presets_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = sectionTitleColor,
                            )
                            NicheePillButton(
                                onClick = { showSaveDialog = true },
                                enabled = eqInteractive,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = sectionTitleColor,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.eq_save_preset),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }

                        if (uiState.customPresets.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = stringResource(R.string.eq_saved_presets_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LazyRow(
                                    state = savedPresetsRowState,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    items(uiState.customPresets, key = { it.id }) { preset ->
                                        SavedPresetChip(
                                            preset = preset,
                                            selected = config.activePresetId == preset.id,
                                            enabled = eqInteractive,
                                            onSelect = { onSelectPreset(preset) },
                                            onDelete = { deletePresetTarget = preset },
                                            modifier = Modifier.animateItem(),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = stringResource(R.string.eq_builtin_presets_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(uiState.builtInPresets, key = { it.id }) { preset ->
                                BuiltInPresetChip(
                                    preset = preset,
                                    selected = config.activePresetId == preset.id,
                                    enabled = eqInteractive,
                                    onSelect = { onSelectPreset(preset) },
                                )
                            }
                        }
                    }
                }
            } else {
                // Parametric / AutoEQ Profile View
                ParametricProfileCard(
                    config = config,
                    enabled = eqInteractive,
                    activeAlpha = controlsAlpha,
                    onImportClick = { autoEqLauncher.launch(arrayOf("text/plain", "*/*")) },
                )
            }

            // Card 4: Preamp (same exact 16.dp alignment, spacious 42.dp slider)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(controlsAlpha),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.eq_preamp_label),
                            style = MaterialTheme.typography.titleSmall,
                            color = sectionTitleColor,
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(enabled = config.enabled && !bypassedByOriginalQuality) {
                                    editGainTarget = GainEditTarget.Preamp(
                                        label = preampTitleLabel,
                                        currentDb = config.activePreampDb,
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = formatDb(config.activePreampDb),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                    val preampMinDb = if (config.mode == EqualizerMode.PARAMETRIC) {
                        EqualizerDefaults.PARAMETRIC_MIN_PREAMP_DB
                    } else {
                        EqualizerDefaults.MIN_GAIN_DB
                    }
                    HorizontalGainSlider(
                        valueDb = config.activePreampDb,
                        enabled = config.enabled && !bypassedByOriginalQuality,
                        onValueChange = onChangePreamp,
                        minDb = preampMinDb,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(42.dp),
                    )
                    Text(
                        text = stringResource(R.string.eq_preamp_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Card 5: Channel Balance (L/R) & Mono Downmix (independent of 10-band EQ switch;
            // auto-bypassed only when USB-C DAC original quality mode is active).
            val channelInteractive = !bypassedByOriginalQuality
            val channelAlpha = if (channelInteractive) 1f else 0.45f
            val balancePct = (config.normalizedBalance * 100f).roundToInt()
            val balanceLabel = when {
                balancePct < 0 -> stringResource(R.string.eq_balance_left, -balancePct)
                balancePct > 0 -> stringResource(R.string.eq_balance_right, balancePct)
                else -> stringResource(R.string.eq_balance_center)
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(channelAlpha),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.eq_channel_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = sectionTitleColor,
                    )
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
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(enabled = channelInteractive && balancePct != 0) {
                                    onChangeBalance(0f)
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
                        balance = config.normalizedBalance,
                        enabled = channelInteractive,
                        onBalanceChange = onChangeBalance,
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.eq_mono_title),
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = stringResource(R.string.eq_mono_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = config.monoEnabled,
                            onCheckedChange = onToggleMono,
                            enabled = channelInteractive,
                            colors = nicheeSwitchColors(),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    if (showSaveDialog) {
        var presetName by remember { mutableStateOf("") }
        val savedToastText = stringResource(R.string.eq_preset_saved_toast, presetName.trim())
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(text = stringResource(R.string.eq_save_preset)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.eq_save_preset_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = presetName,
                        onValueChange = { presetName = it },
                        singleLine = true,
                        placeholder = { Text(text = stringResource(R.string.eq_preset_name_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = presetName.trim()
                        if (onSaveCustomPreset(trimmed)) {
                            Toast.makeText(
                                context,
                                savedToastText,
                                Toast.LENGTH_SHORT,
                            ).show()
                            if (savedPresetsRowState.firstVisibleItemIndex > 0) {
                                scope.launch { savedPresetsRowState.animateScrollToItem(0) }
                            }
                        }
                        showSaveDialog = false
                    },
                    enabled = presetName.isNotBlank(),
                ) {
                    Text(text = stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val deleteTarget = deletePresetTarget
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { deletePresetTarget = null },
            title = { Text(text = deleteTarget.name) },
            text = { Text(text = stringResource(R.string.eq_delete_preset_confirm, deleteTarget.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCustomPreset(deleteTarget.id)
                        deletePresetTarget = null
                    },
                ) {
                    Text(text = stringResource(R.string.eq_delete_preset_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletePresetTarget = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val activeGainEdit = editGainTarget
    if (activeGainEdit != null) {
        var inputText by remember(activeGainEdit) {
            mutableStateOf(String.format(Locale.US, "%.1f", activeGainEdit.currentDb))
        }
        val minEditableDb = if (activeGainEdit is GainEditTarget.Preamp && config.mode == EqualizerMode.PARAMETRIC) {
            EqualizerDefaults.PARAMETRIC_MIN_PREAMP_DB
        } else {
            EqualizerDefaults.MIN_GAIN_DB
        }
        val minDbLabel = String.format(Locale.US, "%.1f", minEditableDb)
        val maxDbLabel = String.format(Locale.US, "+%.1f", EqualizerDefaults.MAX_GAIN_DB)
        val editGainHint = stringResource(R.string.eq_edit_gain_hint, minDbLabel, maxDbLabel)
        val invalidGainMsg = stringResource(R.string.eq_invalid_gain_toast, minDbLabel, maxDbLabel)
        val submitGainInput: () -> Unit = {
            val parsed = EqualizerDefaults.parseGainInput(inputText, minDb = minEditableDb)
            if (parsed != null) {
                when (activeGainEdit) {
                    is GainEditTarget.Preamp -> onChangePreamp(parsed)
                    is GainEditTarget.Band -> onChangeBandGain(activeGainEdit.index, parsed)
                }
            } else {
                Toast.makeText(context, invalidGainMsg, Toast.LENGTH_SHORT).show()
            }
            editGainTarget = null
        }
        AlertDialog(
            onDismissRequest = { editGainTarget = null },
            title = { Text(text = activeGainEdit.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = editGainHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        singleLine = true,
                        suffix = { Text(text = "dB") },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitGainInput() }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = submitGainInput) {
                    Text(text = stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { editGainTarget = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SegmentedModeBar(
    selectedMode: EqualizerMode,
    enabled: Boolean,
    onSelectMode: (EqualizerMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SegmentItem(
                label = stringResource(R.string.eq_mode_graphic),
                selected = selectedMode == EqualizerMode.GRAPHIC_10_BAND,
                enabled = enabled,
                onClick = { onSelectMode(EqualizerMode.GRAPHIC_10_BAND) },
                modifier = Modifier.weight(1f),
            )
            SegmentItem(
                label = stringResource(R.string.eq_mode_parametric),
                selected = selectedMode == EqualizerMode.PARAMETRIC,
                enabled = enabled,
                onClick = { onSelectMode(EqualizerMode.PARAMETRIC) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SegmentItem(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else Color.Transparent

    Box(
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun BuiltInPresetChip(preset: EqualizerPreset, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onBackground
    val borderColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else Color.Transparent

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = preset.name,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
        )
    }
}

@Composable
private fun SavedPresetChip(
    preset: EqualizerPreset,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onBackground
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onSelect)
            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Bookmark,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = preset.name,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(enabled = enabled, onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.eq_delete_preset_action),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun EqualizerResponseCurve(config: EqualizerConfig, active: Boolean, modifier: Modifier = Modifier) {
    val tokens = LocalNicheeThemeTokens.current
    val primary = MaterialTheme.colorScheme.primary
    val strokeColors = if (tokens.progressGradient.size >= 2) {
        tokens.progressGradient
    } else {
        listOf(primary, primary)
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val zeroLineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val curveAlpha = if (active) 1f else 0.4f

    // Precompute biquad coefficients once per config change (65x faster than designing inside the 64-step draw loop)
    val curveBands = remember(config.mode, config.bandGainsDb, config.parametricBands) {
        config.activeBands()
            .filter { abs(it.gainDb) >= 0.05f }
            .map { BiquadCoefficients.design(it, CURVE_SAMPLE_RATE) }
    }
    val preampDb = config.activePreampDb.toDouble()
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    val fillBrush = remember(primary, curveAlpha) {
        Brush.verticalGradient(
            colors = listOf(
                primary.copy(alpha = 0.24f * curveAlpha),
                primary.copy(alpha = 0.04f * curveAlpha),
                primary.copy(alpha = 0.16f * curveAlpha),
            ),
        )
    }
    val strokeBrush = remember(strokeColors, curveAlpha) {
        Brush.horizontalGradient(
            colors = strokeColors.map { it.copy(alpha = curveAlpha) },
        )
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f
        val maxDbRange = 14f

        // Subtle horizontal +6 / 0 / -6 dB reference lines
        drawLine(
            color = gridColor.copy(alpha = 0.55f),
            start = Offset(0f, h * 0.25f),
            end = Offset(w, h * 0.25f),
            strokeWidth = 1f,
        )
        drawLine(
            color = zeroLineColor,
            start = Offset(0f, midY),
            end = Offset(w, midY),
            strokeWidth = 1.5f,
        )
        drawLine(
            color = gridColor.copy(alpha = 0.55f),
            start = Offset(0f, h * 0.75f),
            end = Offset(w, h * 0.75f),
            strokeWidth = 1f,
        )

        linePath.reset()
        fillPath.reset()

        for (i in CURVE_TRIG_TABLE.indices) {
            val sample = CURVE_TRIG_TABLE[i]
            var totalDb = preampDb
            for (b in curveBands.indices) {
                totalDb += curveBands[b].magnitudeDbAtTrig(
                    cosW = sample.cosW,
                    sinW = sample.sinW,
                    cos2W = sample.cos2W,
                    sin2W = sample.sin2W,
                )
            }
            val db = totalDb.toFloat().coerceIn(-maxDbRange, maxDbRange)
            val x = sample.t * w
            val y = (midY - (db / maxDbRange) * (h * 0.44f)).coerceIn(4f, h - 4f)
            if (i == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, midY)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, midY)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = fillBrush,
        )
        drawPath(
            path = linePath,
            brush = strokeBrush,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

@Composable
private fun HorizontalGainSlider(
    valueDb: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    minDb: Float = EqualizerDefaults.MIN_GAIN_DB,
    maxDb: Float = EqualizerDefaults.MAX_GAIN_DB,
) {
    val view = LocalView.current
    val latestHapticsEnabled by rememberUpdatedState(LocalHapticFeedbackEnabled.current)
    val primary = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val zeroTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val minorTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
    val thumbInner = MaterialTheme.colorScheme.onPrimary
    val latestValueDb by rememberUpdatedState(valueDb)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val minStep = (minDb * 10f).roundToInt()
    val maxStep = (maxDb * 10f).roundToInt()
    val totalRange = (maxDb - minDb).coerceAtLeast(1f)

    Box(
        modifier = modifier
            .pointerInput(enabled, minDb, maxDb) {
                if (!enabled) return@pointerInput
                val padPx = 12.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val usable = (size.width - padPx * 2f).coerceAtLeast(1f)
                    val startX = down.position.x
                    val startDb = latestValueDb
                    var lastStep = (startDb * 10f).roundToInt().coerceIn(minStep, maxStep)
                    var dragged = false
                    var cancelled = false
                    var lastHapticMs = 0L

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            cancelled = true
                            break
                        }
                        if (!change.pressed) {
                            if (!change.changedToUp()) cancelled = true
                            break
                        }
                        change.consume()
                        val dx = change.position.x - startX
                        if (!dragged && abs(dx) > 4f) dragged = true
                        if (dragged) {
                            val rawDb = startDb + (dx / usable) * totalRange * PRECISION_DRAG_SCALE
                            val step = (rawDb * 10f).roundToInt().coerceIn(minStep, maxStep)
                            if (step != lastStep) {
                                lastStep = step
                                val now = SystemClock.uptimeMillis()
                                if (now - lastHapticMs >= HAPTIC_MIN_INTERVAL_MS || step == 0) {
                                    performNicheeHapticTick(view, latestHapticsEnabled)
                                    lastHapticMs = now
                                }
                                latestOnValueChange(step / 10f)
                            }
                        }
                    }

                    if (!dragged && !cancelled) {
                        val frac = ((startX - padPx) / usable).coerceIn(0f, 1f)
                        val tappedDb = minDb + frac * totalRange
                        val step = (tappedDb * 10f).roundToInt().coerceIn(minStep, maxStep)
                        if (step != lastStep) {
                            performNicheeHapticTick(view, latestHapticsEnabled)
                            latestOnValueChange(step / 10f)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val padX = 12.dp.toPx()
            val leftX = padX
            val rightX = size.width - padX
            val usableW = (rightX - leftX).coerceAtLeast(1f)
            val zeroNorm = ((0f - minDb) / totalRange).coerceIn(0f, 1f)
            val zeroX = leftX + zeroNorm * usableW
            val trackH = 5.dp.toPx()

            drawRoundRect(
                color = trackColor,
                topLeft = Offset(leftX, cy - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
            )
            // Precision notch scale ticks every 3 dB (or 4 dB for wider AutoEQ preamp range)
            val tickStep = if (minDb <= -18f) 4 else 3
            val firstTick = ((minDb.toInt() / tickStep) * tickStep) + tickStep
            val lastTick = maxDb.toInt() - 1
            for (dbTick in firstTick..lastTick step tickStep) {
                if (dbTick == 0) continue
                val normTick = (dbTick - minDb) / totalRange
                val tx = leftX + normTick * usableW
                drawLine(
                    color = minorTickColor,
                    start = Offset(tx, cy - 5.dp.toPx()),
                    end = Offset(tx, cy + 5.dp.toPx()),
                    strokeWidth = 1.2f,
                )
            }
            drawLine(
                color = zeroTickColor,
                start = Offset(zeroX, cy - 8.dp.toPx()),
                end = Offset(zeroX, cy + 8.dp.toPx()),
                strokeWidth = 2f,
            )

            val norm = ((valueDb - minDb) / totalRange).coerceIn(0f, 1f)
            val thumbX = leftX + norm * usableW
            val fillLeft = minOf(zeroX, thumbX)
            val fillW = abs(thumbX - zeroX)
            if (fillW > 0.5f) {
                drawRoundRect(
                    color = primary,
                    topLeft = Offset(fillLeft, cy - trackH / 2f),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                )
            }
            drawCircle(color = primary, radius = 9.dp.toPx(), center = Offset(thumbX, cy))
            drawCircle(color = thumbInner, radius = 3.5.dp.toPx(), center = Offset(thumbX, cy))
        }
    }
}

/**
 * Custom horizontal L/R Balance slider (-1.0 full Left .. 0.0 Center .. +1.0 full Right)
 * with 5% haptic detents and magnetic center snap.
 */
@Composable
private fun HorizontalBalanceSlider(
    balance: Float,
    enabled: Boolean,
    onBalanceChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val latestHapticsEnabled by rememberUpdatedState(LocalHapticFeedbackEnabled.current)
    val primary = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val zeroTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
    val thumbInner = MaterialTheme.colorScheme.onPrimary
    val latestOnChange by rememberUpdatedState(onBalanceChange)

    Box(
        modifier = modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val padPx = 14.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val usable = (size.width - padPx * 2f).coerceAtLeast(1f)
                    var lastStep = (balance.coerceIn(-1f, 1f) * 20f).roundToInt()
                    var lastHapticMs = 0L

                    fun updateAtX(x: Float, forceHaptic: Boolean) {
                        val frac = ((x - padPx) / usable).coerceIn(0f, 1f)
                        val raw = (frac * 2f - 1f).coerceIn(-1f, 1f)
                        val step = if (abs(raw) < 0.03f) 0 else (raw * 20f).roundToInt().coerceIn(-20, 20)
                        if (step != lastStep) {
                            lastStep = step
                            val now = SystemClock.uptimeMillis()
                            if (forceHaptic || step == 0 || now - lastHapticMs >= HAPTIC_MIN_INTERVAL_MS) {
                                performNicheeHapticTick(view, latestHapticsEnabled)
                                lastHapticMs = now
                            }
                            latestOnChange(step / 20f)
                        }
                    }

                    updateAtX(down.position.x, forceHaptic = true)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed || change.changedToUp()) break
                        change.consume()
                        updateAtX(change.position.x, forceHaptic = false)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padX = 14.dp.toPx()
            val leftX = padX
            val rightX = size.width - padX
            val usableW = (rightX - leftX).coerceAtLeast(1f)
            val cy = size.height / 2f
            val trackH = 6.dp.toPx()
            val zeroX = leftX + usableW * 0.5f

            drawRoundRect(
                color = trackColor,
                topLeft = Offset(leftX, cy - trackH / 2f),
                size = Size(usableW, trackH),
                cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
            )
            drawLine(
                color = zeroTickColor,
                start = Offset(zeroX, cy - 8.dp.toPx()),
                end = Offset(zeroX, cy + 8.dp.toPx()),
                strokeWidth = 2f,
            )

            val norm = ((balance.coerceIn(-1f, 1f) + 1f) * 0.5f).coerceIn(0f, 1f)
            val thumbX = leftX + norm * usableW
            val fillLeft = minOf(zeroX, thumbX)
            val fillW = abs(thumbX - zeroX)
            if (fillW > 0.5f) {
                drawRoundRect(
                    color = primary,
                    topLeft = Offset(fillLeft, cy - trackH / 2f),
                    size = Size(fillW, trackH),
                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                )
            }
            drawCircle(color = primary, radius = 9.dp.toPx(), center = Offset(thumbX, cy))
            drawCircle(color = thumbInner, radius = 3.5.dp.toPx(), center = Offset(thumbX, cy))
        }
    }
}

@Composable
private fun VerticalBandSlider(
    label: String,
    gainDb: Float,
    enabled: Boolean,
    trackHeight: Dp,
    onGainChange: (Float) -> Unit,
    onTapValue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val latestHapticsEnabled by rememberUpdatedState(LocalHapticFeedbackEnabled.current)
    val primary = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val zeroTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val minorTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val thumbFill = MaterialTheme.colorScheme.primary
    val thumbInner = MaterialTheme.colorScheme.onPrimary
    val latestGainDb by rememberUpdatedState(gainDb)
    val latestOnGainChange by rememberUpdatedState(onGainChange)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(enabled = enabled, onClick = onTapValue)
                .padding(horizontal = 2.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = formatDb(gainDb, compact = true),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (abs(gainDb) >= 0.05f) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }

        Box(
            modifier = Modifier
                .width(34.dp)
                .height(trackHeight)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    val padPx = 12.dp.toPx()
                    val totalRange = EqualizerDefaults.MAX_GAIN_DB - EqualizerDefaults.MIN_GAIN_DB
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val usable = (size.height - padPx * 2f).coerceAtLeast(1f)
                        val startY = down.position.y
                        val startDb = latestGainDb
                        var lastStep = (startDb * 10f).roundToInt().coerceIn(-120, 120)
                        var dragged = false
                        var cancelled = false
                        var lastHapticMs = 0L

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null) {
                                cancelled = true
                                break
                            }
                            if (!change.pressed) {
                                if (!change.changedToUp()) cancelled = true
                                break
                            }
                            change.consume()
                            val dy = startY - change.position.y
                            if (!dragged && abs(dy) > 4f) dragged = true
                            if (dragged) {
                                val rawDb = startDb + (dy / usable) * totalRange * PRECISION_DRAG_SCALE
                                val step = (rawDb * 10f).roundToInt().coerceIn(-120, 120)
                                if (step != lastStep) {
                                    lastStep = step
                                    val now = SystemClock.uptimeMillis()
                                    if (now - lastHapticMs >= HAPTIC_MIN_INTERVAL_MS || step == 0) {
                                        performNicheeHapticTick(view, latestHapticsEnabled)
                                        lastHapticMs = now
                                    }
                                    latestOnGainChange(step / 10f)
                                }
                            }
                        }

                        if (!dragged && !cancelled) {
                            val frac = (1f - ((startY - padPx) / usable)).coerceIn(0f, 1f)
                            val tappedDb = EqualizerDefaults.MIN_GAIN_DB + frac * totalRange
                            val step = (tappedDb * 10f).roundToInt().coerceIn(-120, 120)
                            if (step != lastStep) {
                                performNicheeHapticTick(view, latestHapticsEnabled)
                                latestOnGainChange(step / 10f)
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val padY = 12.dp.toPx()
                val topY = padY
                val bottomY = size.height - padY
                val usableH = (bottomY - topY).coerceAtLeast(1f)
                val midY = topY + usableH / 2f
                val trackW = 5.dp.toPx()

                // Background rail
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(cx - trackW / 2f, topY),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
                )

                // Precision scale ticks every 3 dB
                for (dbTick in -9..9 step 3) {
                    if (dbTick == 0) continue
                    val normTick = (dbTick - EqualizerDefaults.MIN_GAIN_DB) /
                        (EqualizerDefaults.MAX_GAIN_DB - EqualizerDefaults.MIN_GAIN_DB)
                    val ty = bottomY - normTick * usableH
                    drawLine(
                        color = minorTickColor,
                        start = Offset(cx - 5.dp.toPx(), ty),
                        end = Offset(cx + 5.dp.toPx(), ty),
                        strokeWidth = 1.2f,
                    )
                }

                // Center 0 dB notch
                drawLine(
                    color = zeroTickColor,
                    start = Offset(cx - 7.dp.toPx(), midY),
                    end = Offset(cx + 7.dp.toPx(), midY),
                    strokeWidth = 2f,
                )

                val norm = (
                    (gainDb - EqualizerDefaults.MIN_GAIN_DB) /
                        (EqualizerDefaults.MAX_GAIN_DB - EqualizerDefaults.MIN_GAIN_DB)
                    ).coerceIn(0f, 1f)
                val thumbY = bottomY - norm * usableH

                // Active bar growing up or down from 0 dB center line
                val fillTop = minOf(midY, thumbY)
                val fillH = abs(thumbY - midY)
                if (fillH > 0.5f) {
                    drawRoundRect(
                        color = primary,
                        topLeft = Offset(cx - trackW / 2f, fillTop),
                        size = Size(trackW, fillH),
                        cornerRadius = CornerRadius(trackW / 2f, trackW / 2f),
                    )
                }

                // Substantial thumb dot
                drawCircle(color = thumbFill, radius = 8.5.dp.toPx(), center = Offset(cx, thumbY))
                drawCircle(color = thumbInner, radius = 3.dp.toPx(), center = Offset(cx, thumbY))
            }
        }

        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ParametricProfileCard(
    config: EqualizerConfig,
    enabled: Boolean,
    activeAlpha: Float,
    onImportClick: () -> Unit,
) {
    val tokens = LocalNicheeThemeTokens.current
    val sectionTitleColor = tokens.sectionTitleColor ?: MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .alpha(activeAlpha),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (config.parametricBands.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 22.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = sectionTitleColor,
                        modifier = Modifier.size(38.dp),
                    )
                    Text(
                        text = stringResource(R.string.eq_autoeq_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.eq_autoeq_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    NicheePillButton(
                        onClick = onImportClick,
                        enabled = enabled,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.eq_import_autoeq),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = config.parametricProfileName.ifBlank { "AutoEQ" },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.eq_autoeq_filter_summary,
                                config.parametricBands.size,
                                formatDb(config.parametricPreampDb),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    NicheePillButton(
                        onClick = onImportClick,
                        enabled = enabled,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileUpload,
                            contentDescription = null,
                            tint = sectionTitleColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.eq_import_autoeq),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
                config.parametricBands.forEachIndexed { idx, band ->
                    ParametricBandRow(index = idx + 1, band = band)
                }
            }
        }
    }
}

@Composable
private fun ParametricBandRow(index: Int, band: EqualizerBand) {
    val typeCode = when (band.type) {
        BiquadFilterType.PEAKING -> "PK"
        BiquadFilterType.LOW_SHELF -> "LSC"
        BiquadFilterType.HIGH_SHELF -> "HSC"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "#$index · $typeCode",
            style = MaterialTheme.typography.labelMedium,
            color = LocalNicheeThemeTokens.current.sectionTitleColor ?: MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "${band.frequencyHz.toInt()} Hz",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = formatDb(band.gainDb),
            style = MaterialTheme.typography.labelLarge,
            color = if (band.gainDb >=
                0f
            ) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        Text(
            text = String.format(Locale.US, "Q %.2f", band.q),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatDb(db: Float, compact: Boolean = false): String {
    val tenths = (db * 10f).roundToInt()
    if (tenths == 0) return if (compact) "0" else "0.0 dB"
    val absTenths = abs(tenths)
    val whole = absTenths / 10
    val frac = absTenths % 10
    return buildString(10) {
        append(if (tenths > 0) '+' else '-')
        append(whole)
        if (!compact || frac != 0) {
            append('.')
            append(frac)
        }
        if (!compact) {
            append(" dB")
        }
    }
}

private fun readBoundedUtf8Uri(context: android.content.Context, uri: Uri, maxBytes: Int): String {
    context.contentResolver.openInputStream(uri)?.use { stream ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }
    return ""
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String {
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val name = cursor.getString(0)
                if (!name.isNullOrBlank()) return name
            }
        }
    } catch (_: Exception) {
        // Fallback to URI last path segment
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "AutoEQ"
}

private data class CurveTrigSample(
    val t: Float,
    val cosW: Double,
    val sinW: Double,
    val cos2W: Double,
    val sin2W: Double,
)

private const val CURVE_SAMPLE_RATE = 48_000
private const val CURVE_STEPS = 64
private const val PRECISION_DRAG_SCALE = 0.68f
private const val HAPTIC_MIN_INTERVAL_MS = 18L
private const val MAX_AUTOEQ_FILE_BYTES = 256 * 1024

private val CURVE_AXIS_LABELS = listOf("31", "125", "500", "2k", "8k", "16k")

private val CURVE_TRIG_TABLE: Array<CurveTrigSample> = run {
    val minLog = ln(20.0)
    val maxLog = ln(20_000.0)
    Array(CURVE_STEPS + 1) { i ->
        val t = i.toFloat() / CURVE_STEPS.toFloat()
        val freq = exp(minLog + (maxLog - minLog) * t.toDouble())
        val w = 2.0 * PI * freq / CURVE_SAMPLE_RATE.toDouble()
        CurveTrigSample(
            t = t,
            cosW = cos(w),
            sinW = sin(w),
            cos2W = cos(2.0 * w),
            sin2W = sin(2.0 * w),
        )
    }
}
