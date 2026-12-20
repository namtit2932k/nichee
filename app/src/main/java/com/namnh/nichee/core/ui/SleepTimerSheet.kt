package com.namnh.nichee.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.namnh.nichee.R
import com.namnh.nichee.domain.SleepTimerEngine
import com.namnh.nichee.domain.SleepTimerMode
import com.namnh.nichee.domain.SleepTimerState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs

private sealed interface SleepTimerOption {
    val key: String

    data object Off : SleepTimerOption {
        override val key: String = "off"
    }

    data class Minutes(val minutes: Int) : SleepTimerOption {
        override val key: String = "min_$minutes"
    }

    data object EndOfTrack : SleepTimerOption {
        override val key: String = "end_track"
    }

    data object Custom : SleepTimerOption {
        override val key: String = "custom"
    }
}

@Composable
fun rememberSleepTimerSummary(
    state: SleepTimerState,
    remainingMsProvider: () -> Long,
): String {
    var remainingMs by remember(state) { mutableLongStateOf(remainingMsProvider()) }
    LaunchedEffect(state) {
        if (state.mode == SleepTimerMode.COUNTDOWN) {
            while (true) {
                remainingMs = remainingMsProvider()
                if (remainingMs <= 0L) break
                delay(1_000L)
            }
        }
    }
    return when (state.mode) {
        SleepTimerMode.OFF -> stringResource(R.string.sleep_timer_off)
        SleepTimerMode.COUNTDOWN -> stringResource(
            R.string.sleep_timer_remaining,
            SleepTimerEngine.formatCountdown(remainingMs),
        )
        SleepTimerMode.END_OF_TRACK -> stringResource(R.string.sleep_timer_end_of_track)
    }
}

/**
 * Compact live badge text (e.g. "14:59", "1:05:30", or "1 song") displayed smoothly beside
 * the Sleep Timer moon icon in the Now Playing top bar while a timer is active.
 */
@Composable
fun rememberSleepTimerBadgeLabel(
    state: SleepTimerState,
    remainingMsProvider: () -> Long,
): String {
    var remainingMs by remember(state) { mutableLongStateOf(remainingMsProvider()) }
    LaunchedEffect(state) {
        if (state.mode == SleepTimerMode.COUNTDOWN) {
            while (true) {
                remainingMs = remainingMsProvider()
                if (remainingMs <= 0L) break
                delay(1_000L)
            }
        }
    }
    return when (state.mode) {
        SleepTimerMode.OFF -> ""
        SleepTimerMode.COUNTDOWN -> SleepTimerEngine.formatCountdown(remainingMs)
        SleepTimerMode.END_OF_TRACK -> stringResource(R.string.sleep_timer_end_short)
    }
}

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    state: SleepTimerState,
    remainingMsProvider: () -> Long,
    onSelectMinutes: (Int) -> Unit,
    onSelectSeconds: (Int) -> Unit = { seconds -> onSelectMinutes((seconds / 60).coerceAtLeast(1)) },
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val summary = rememberSleepTimerSummary(state = state, remainingMsProvider = remainingMsProvider)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCustomDialog by remember { mutableStateOf(false) }

    val isCustomActive = SleepTimerEngine.isCustomCountdown(state)

    val options = remember {
        buildList {
            add(SleepTimerOption.Off)
            SleepTimerEngine.PRESET_MINUTES.forEach { add(SleepTimerOption.Minutes(it)) }
            add(SleepTimerOption.EndOfTrack)
            add(SleepTimerOption.Custom)
        }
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) {
                Text(
                    text = stringResource(R.string.sleep_timer_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (state.isActive) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            options.forEach { option ->
                val selected = when (option) {
                    SleepTimerOption.Off -> state.mode == SleepTimerMode.OFF
                    is SleepTimerOption.Minutes -> SleepTimerEngine.isPresetMinutes(state, option.minutes)
                    SleepTimerOption.EndOfTrack -> state.mode == SleepTimerMode.END_OF_TRACK
                    SleepTimerOption.Custom -> isCustomActive
                }
                val label = when (option) {
                    SleepTimerOption.Off -> stringResource(R.string.sleep_timer_off)
                    is SleepTimerOption.Minutes -> stringResource(R.string.sleep_timer_minutes, option.minutes)
                    SleepTimerOption.EndOfTrack -> stringResource(R.string.sleep_timer_end_of_track)
                    SleepTimerOption.Custom -> if (isCustomActive) {
                        stringResource(
                            R.string.sleep_timer_custom_active,
                            SleepTimerEngine.formatDurationLabel(state.durationSeconds),
                        )
                    } else {
                        stringResource(R.string.sleep_timer_custom)
                    }
                }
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
                        .clickable {
                            when (option) {
                                SleepTimerOption.Off -> {
                                    onCancelTimer()
                                    onDismiss()
                                }
                                is SleepTimerOption.Minutes -> {
                                    onSelectMinutes(option.minutes)
                                    onDismiss()
                                }
                                SleepTimerOption.EndOfTrack -> {
                                    onSelectEndOfTrack()
                                    onDismiss()
                                }
                                SleepTimerOption.Custom -> {
                                    showCustomDialog = true
                                }
                            }
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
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

    if (showCustomDialog) {
        val initialSeconds = if (isCustomActive) state.durationSeconds else DEFAULT_CUSTOM_SECONDS
        CustomSleepTimerWheelDialog(
            initialTotalSeconds = initialSeconds,
            onConfirmSeconds = { totalSeconds ->
                showCustomDialog = false
                onSelectSeconds(totalSeconds)
                onDismiss()
            },
            onDismiss = { showCustomDialog = false },
        )
    }
}

private const val DEFAULT_CUSTOM_SECONDS = 20 * 60
private val WHEEL_ITEM_HEIGHT = 48.dp
private const val WHEEL_VISIBLE_COUNT = 5
private const val WHEEL_LOOP_MULTIPLIER = 400

@Composable
private fun CustomSleepTimerWheelDialog(
    initialTotalSeconds: Int,
    onConfirmSeconds: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val (initH, initM, initS) = remember(initialTotalSeconds) {
        SleepTimerEngine.toHoursMinutesSeconds(initialTotalSeconds)
    }
    var hours by remember(initialTotalSeconds) { mutableIntStateOf(initH) }
    var minutes by remember(initialTotalSeconds) { mutableIntStateOf(initM) }
    var seconds by remember(initialTotalSeconds) { mutableIntStateOf(initS) }
    val totalSeconds = SleepTimerEngine.toTotalSeconds(hours, minutes, seconds)
    val canConfirm = totalSeconds >= SleepTimerEngine.MIN_DURATION_SECONDS

    // Deep, clean surface without muddy tonal tint; matches both Dark/Orange and Light themes cleanly
    val dialogContainer = MaterialTheme.colorScheme.surfaceContainerLow
    val wheelHeight = WHEEL_ITEM_HEIGHT * WHEEL_VISIBLE_COUNT

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = dialogContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .padding(horizontal = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Header: Close (left), "Custom" + live duration subtitle (center), Check pill (right)
                Box(modifier = Modifier.fillMaxWidth()) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_cancel),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.sleep_timer_custom),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 18.sp,
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (canConfirm) {
                                stringResource(
                                    R.string.sleep_timer_stops_in,
                                    SleepTimerEngine.formatDurationLabel(totalSeconds),
                                )
                            } else {
                                stringResource(R.string.sleep_timer_off)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (canConfirm) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            },
                        )
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (canConfirm) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            Color.Transparent
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(40.dp),
                    ) {
                        IconButton(
                            onClick = { if (canConfirm) onConfirmSeconds(totalSeconds) },
                            enabled = canConfirm,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = stringResource(R.string.action_set),
                                tint = if (canConfirm) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                },
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Crisp column labels aligned directly over the 3 wheels
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.sleep_timer_unit_hours),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            letterSpacing = 0.4.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.sleep_timer_unit_minutes),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            letterSpacing = 0.4.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.sleep_timer_unit_seconds),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 12.sp,
                            letterSpacing = 0.4.sp,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // 3-column haptic snapping wheel picker with glass focus pill, colons, & soft edge fades
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(wheelHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    // Subtle elevated focus band highlighting the active HH : MM : SS row
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.055f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(WHEEL_ITEM_HEIGHT),
                    ) {}

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HapticWheelColumn(
                            count = 24,
                            initialValue = initH,
                            onValueChanged = { hours = it },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = ":",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(12.dp),
                        )
                        HapticWheelColumn(
                            count = 60,
                            initialValue = initM,
                            onValueChanged = { minutes = it },
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = ":",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(12.dp),
                        )
                        HapticWheelColumn(
                            count = 60,
                            initialValue = initS,
                            onValueChanged = { seconds = it },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    // Smooth top and bottom fade masks so numbers melt organically into the card
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(52.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(dialogContainer, dialogContainer.copy(alpha = 0f)),
                                ),
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(52.dp)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(dialogContainer.copy(alpha = 0f), dialogContainer),
                                ),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun HapticWheelColumn(
    count: Int,
    initialValue: Int,
    onValueChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalCount = count * WHEEL_LOOP_MULTIPLIER
    val startIndex = remember(count, initialValue) {
        val mid = totalCount / 2
        mid - (mid % count) + initialValue.coerceIn(0, count - 1)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startIndex)
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestOnValueChanged by rememberUpdatedState(onValueChanged)

    val centeredVirtualIndex by remember(listState) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visible = layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) {
                listState.firstVisibleItemIndex
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                visible.minByOrNull { item ->
                    abs((item.offset + item.size / 2) - viewportCenter)
                }?.index ?: listState.firstVisibleItemIndex
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { centeredVirtualIndex }
            .distinctUntilChanged()
            .drop(1)
            .collect { virtualIndex ->
                val value = ((virtualIndex % count) + count) % count
                latestOnValueChanged(value)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = WHEEL_ITEM_HEIGHT * (WHEEL_VISIBLE_COUNT / 2)),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.height(WHEEL_ITEM_HEIGHT * WHEEL_VISIBLE_COUNT),
    ) {
        items(count = totalCount, key = { it }) { virtualIndex ->
            val value = ((virtualIndex % count) + count) % count
            val isCentered = virtualIndex == centeredVirtualIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WHEEL_ITEM_HEIGHT)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (!isCentered) {
                            scope.launch { listState.animateScrollToItem(virtualIndex) }
                        }
                    }
                    .graphicsLayer {
                        val layoutInfo = listState.layoutInfo
                        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == virtualIndex }
                        if (itemInfo != null && itemInfo.size > 0) {
                            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                            val itemCenter = itemInfo.offset + itemInfo.size / 2f
                            val distance = abs(itemCenter - viewportCenter) / itemInfo.size.toFloat()
                            alpha = (1f - distance * 0.40f).coerceIn(0.18f, 1f)
                            val scale = (1f - distance * 0.16f).coerceIn(0.70f, 1f)
                            scaleX = scale
                            scaleY = scale
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "%02d".format(value),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 30.sp,
                        fontWeight = if (isCentered) FontWeight.SemiBold else FontWeight.Normal,
                        fontFeatureSettings = "tnum",
                    ),
                    color = if (isCentered) {
                        MaterialTheme.colorScheme.onBackground
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
