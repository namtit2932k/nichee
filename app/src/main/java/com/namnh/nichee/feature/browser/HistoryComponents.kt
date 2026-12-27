package com.namnh.nichee.feature.browser

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.namnh.nichee.R
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.HistoryTab
import com.namnh.nichee.domain.ListeningStatsSummary
import com.namnh.nichee.domain.LiveListeningSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Composable
fun HistoryHeaderPanel(
    stats: ListeningStatsSummary,
    activeTab: HistoryTab,
    onSelectTab: (HistoryTab) -> Unit,
    onRequestClearHistory: () -> Unit,
    liveListeningSessionFlow: StateFlow<LiveListeningSession> = DEFAULT_LIVE_SESSION_FLOW,
    inFlightListeningDeltaFlow: StateFlow<Long> = DEFAULT_IN_FLIGHT_FLOW,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primary = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 880.dp)
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 16.dp),
        ) {
            // 1. Borderless warm-gradient 3-column stats card with live Now Playing listening-time sync
            HistoryStatsRowCard(
                stats = stats,
                isDark = isDark,
                primary = primary,
                liveListeningSessionFlow = liveListeningSessionFlow,
                inFlightListeningDeltaFlow = inFlightListeningDeltaFlow,
                modifier = Modifier.padding(horizontal = 16.dp),
            )

            Spacer(modifier = Modifier.height(22.dp))

            // 2. Quick filters header (+ unobtrusive clear-history action)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = stringResource(R.string.history_quick_filters),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (stats.totalPlays > 0) {
                    IconButton(
                        onClick = onRequestClearHistory,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.history_clear_title),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 3. Solid-accent pill filter bar
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(HISTORY_TAB_ITEMS, key = { it.tab.name }) { item ->
                    HistoryFilterPill(
                        label = stringResource(item.labelRes),
                        icon = item.icon,
                        selected = item.tab == activeTab,
                        onClick = { if (item.tab != activeTab) onSelectTab(item.tab) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryStatsRowCard(
    stats: ListeningStatsSummary,
    isDark: Boolean,
    primary: Color,
    liveListeningSessionFlow: StateFlow<LiveListeningSession>,
    inFlightListeningDeltaFlow: StateFlow<Long>,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val surfaceVariant = MaterialTheme.colorScheme.surfaceVariant
    val dividerColor = if (isDark) {
        Color.White.copy(alpha = 0.09f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .drawWithCache {
                val gradientBrush = if (isDark) {
                    // Warm ember-to-obsidian gradient with proportional top-center glow across phones & tablets
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF28160F),
                            Color(0xFF1F120D),
                            Color(0xFF140D0B),
                        ),
                        start = Offset(size.width * 0.22f, 0f),
                        end = Offset(size.width * 0.88f, size.height),
                    )
                } else {
                    Brush.linearGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.14f),
                            primary.copy(alpha = 0.06f),
                            surfaceVariant,
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width * 0.88f, size.height),
                    )
                }
                val ambientGlowBrush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = if (isDark) 0.18f else 0.10f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.15f),
                    radius = (size.width * 0.55f).coerceAtLeast(1f),
                )
                onDrawBehind {
                    drawRect(brush = gradientBrush)
                    drawRect(brush = ambientGlowBrush)
                }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 18.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatMetricColumn(
                icon = Icons.Rounded.PlayArrow,
                value = stats.totalPlays.toString(),
                label = stringResource(R.string.history_stats_plays),
                iconTint = primary,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(42.dp)
                    .background(dividerColor),
            )
            StatMetricColumn(
                icon = Icons.Rounded.GraphicEq,
                value = stats.uniqueTracksPlayed.toString(),
                label = stringResource(R.string.history_stats_tracks),
                iconTint = primary,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(42.dp)
                    .background(dividerColor),
            )
            LiveListeningTimeColumn(
                persistedListeningMs = stats.totalListeningMs,
                liveListeningSessionFlow = liveListeningSessionFlow,
                inFlightListeningDeltaFlow = inFlightListeningDeltaFlow,
                iconTint = primary,
                modifier = Modifier.weight(1.15f),
            )
        }
    }
}

/**
 * Isolated composable collecting the live playback session so ticking once per second while
 * Now Playing is active recomposes ONLY this text node (zero recompositions on track rows).
 */
@Composable
private fun LiveListeningTimeColumn(
    persistedListeningMs: Long,
    liveListeningSessionFlow: StateFlow<LiveListeningSession>,
    inFlightListeningDeltaFlow: StateFlow<Long>,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    val liveSession by liveListeningSessionFlow.collectAsStateWithLifecycle()
    val inFlightMs by inFlightListeningDeltaFlow.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }

    LaunchedEffect(
        liveSession.isPlaying,
        liveSession.startedAtElapsedMs,
        persistedListeningMs,
        inFlightMs,
        lifecycleOwner,
    ) {
        nowElapsedMs = SystemClock.elapsedRealtime()
        if (!liveSession.isPlaying) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            nowElapsedMs = SystemClock.elapsedRealtime()
            while (true) {
                val currentTotal = persistedListeningMs + inFlightMs + liveSession.currentUncommittedMs(nowElapsedMs)
                val delayToNextSec = (1_000L - (currentTotal % 1_000L)).coerceIn(100L, 1_000L)
                delay(delayToNextSec)
                nowElapsedMs = SystemClock.elapsedRealtime()
            }
        }
    }

    val liveTotalMs = persistedListeningMs + inFlightMs + liveSession.currentUncommittedMs(nowElapsedMs)
    StatMetricColumn(
        icon = Icons.Rounded.Schedule,
        value = AudioTextFormatter.formatDuration(liveTotalMs),
        label = stringResource(R.string.history_stats_time),
        iconTint = iconTint,
        modifier = modifier,
    )
}

@Composable
private fun StatMetricColumn(
    icon: ImageVector,
    value: String,
    label: String,
    iconTint: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HistoryFilterPill(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        animationSpec = tween(durationMillis = 160),
        label = "history_pill_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 160),
        label = "history_pill_fg",
    )
    val border = if (selected) {
        null
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = border,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ClearListeningHistoryDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.history_clear_title)) },
        text = { Text(text = stringResource(R.string.history_clear_confirm_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.history_clear_action),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

private data class HistoryTabChipSpec(val tab: HistoryTab, val labelRes: Int, val icon: ImageVector)

private val HISTORY_TAB_ITEMS = listOf(
    HistoryTabChipSpec(HistoryTab.RECENTLY_PLAYED, R.string.history_tab_recently_played, Icons.Rounded.Schedule),
    HistoryTabChipSpec(HistoryTab.MOST_PLAYED, R.string.history_tab_most_played, Icons.Rounded.BarChart),
    HistoryTabChipSpec(HistoryTab.RECENTLY_ADDED, R.string.history_tab_recently_added, Icons.Rounded.Add),
)

private val DEFAULT_LIVE_SESSION_FLOW: StateFlow<LiveListeningSession> =
    MutableStateFlow(LiveListeningSession())

private val DEFAULT_IN_FLIGHT_FLOW: StateFlow<Long> = MutableStateFlow(0L)
