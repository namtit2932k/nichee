package com.namnh.nichee.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.domain.SleepTimerEngine
import com.namnh.nichee.domain.SleepTimerMode
import com.namnh.nichee.domain.SleepTimerState
import kotlinx.coroutines.delay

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

@Suppress("DEPRECATION")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    state: SleepTimerState,
    remainingMsProvider: () -> Long,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val summary = rememberSleepTimerSummary(state = state, remainingMsProvider = remainingMsProvider)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCustomDialog by remember { mutableStateOf(false) }

    val isCustomActive = state.mode == SleepTimerMode.COUNTDOWN &&
        state.durationMinutes !in SleepTimerEngine.PRESET_MINUTES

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
                    is SleepTimerOption.Minutes ->
                        state.mode == SleepTimerMode.COUNTDOWN && state.durationMinutes == option.minutes
                    SleepTimerOption.EndOfTrack -> state.mode == SleepTimerMode.END_OF_TRACK
                    SleepTimerOption.Custom -> isCustomActive
                }
                val label = when (option) {
                    SleepTimerOption.Off -> stringResource(R.string.sleep_timer_off)
                    is SleepTimerOption.Minutes -> stringResource(R.string.sleep_timer_minutes, option.minutes)
                    SleepTimerOption.EndOfTrack -> stringResource(R.string.sleep_timer_end_of_track)
                    SleepTimerOption.Custom -> if (isCustomActive) {
                        stringResource(R.string.sleep_timer_custom_active, state.durationMinutes)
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
        CustomSleepTimerDialog(
            initialMinutes = if (isCustomActive) state.durationMinutes else null,
            onConfirm = { minutes ->
                showCustomDialog = false
                onSelectMinutes(minutes)
                onDismiss()
            },
            onDismiss = { showCustomDialog = false },
        )
    }
}

@Composable
private fun CustomSleepTimerDialog(
    initialMinutes: Int?,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var inputText by remember(initialMinutes) {
        mutableStateOf(initialMinutes?.toString().orEmpty())
    }
    var showError by remember { mutableStateOf(false) }

    val submit: () -> Unit = {
        val parsed = SleepTimerEngine.parseCustomMinutes(inputText)
        if (parsed != null) {
            onConfirm(parsed)
        } else {
            showError = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.sleep_timer_custom_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { next ->
                        val digitsOnly = next.filter { it.isDigit() }.take(3)
                        inputText = digitsOnly
                        if (showError) showError = false
                    },
                    label = { Text(text = stringResource(R.string.sleep_timer_custom_minutes_label)) },
                    singleLine = true,
                    isError = showError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showError) {
                    Text(
                        text = stringResource(R.string.sleep_timer_custom_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = submit) {
                Text(text = stringResource(R.string.action_set))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}
