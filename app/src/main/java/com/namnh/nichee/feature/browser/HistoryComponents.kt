package com.namnh.nichee.feature.browser

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.namnh.nichee.R
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.HistoryTab
import com.namnh.nichee.domain.ListeningStatsSummary

@Composable
fun HistoryHeaderPanel(
    stats: ListeningStatsSummary,
    activeTab: HistoryTab,
    onSelectTab: (HistoryTab) -> Unit,
    onRequestClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val cardBorder = if (isDark) {
        primary.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 10.dp),
    ) {
        // 1. Celebratory vinyl hero card ("Your listening journey")
        HistoryJourneyHeroCard(
            isDark = isDark,
            primary = primary,
            surface = surface,
            borderColor = cardBorder,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Spacer(modifier = Modifier.height(12.dp))

        // 2. Three-column offline stats card with icon accents and hairline dividers
        HistoryStatsRowCard(
            stats = stats,
            isDark = isDark,
            primary = primary,
            surface = surface,
            borderColor = cardBorder,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 3. Quick filters header (+ unobtrusive clear-history action) + solid-accent pill strip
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
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.history_clear_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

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

@Composable
private fun HistoryJourneyHeroCard(
    isDark: Boolean,
    primary: Color,
    surface: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val baseStart = if (isDark) Color(0xFF150E0B) else surface
    val baseEnd = if (isDark) Color(0xFF23130B) else primary.copy(alpha = 0.08f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(138.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(baseStart, baseEnd),
                    start = Offset.Zero,
                    end = Offset(900f, 320f),
                ),
            )
            .border(1.dp, borderColor, shape),
    ) {
        // Pure-Canvas glowing vinyl disc artwork peeking off the right edge (0 KB asset footprint)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val discRadius = size.height * 0.72f
            val center = Offset(x = size.width * 0.84f, y = size.height * 0.52f)

            // Warm ambient glow behind the left rim of the vinyl
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = if (isDark) 0.50f else 0.28f),
                        primary.copy(alpha = if (isDark) 0.14f else 0.08f),
                        Color.Transparent,
                    ),
                    center = Offset(center.x - discRadius * 0.42f, center.y - discRadius * 0.12f),
                    radius = discRadius * 1.15f,
                ),
                radius = discRadius * 1.15f,
                center = Offset(center.x - discRadius * 0.42f, center.y - discRadius * 0.12f),
            )

            // Outer vinyl disc body
            val vinylDark = if (isDark) Color(0xFF0A0807) else Color(0xFF1E1A18)
            val vinylMid = if (isDark) Color(0xFF1D1714) else Color(0xFF332A25)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(vinylMid, vinylDark, Color(0xFF050404)),
                    center = center,
                    radius = discRadius,
                ),
                radius = discRadius,
                center = center,
            )

            // Diagonal warm specular sheen across the grooves
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = if (isDark) 0.13f else 0.18f),
                        primary.copy(alpha = if (isDark) 0.22f else 0.20f),
                        Color.Transparent,
                    ),
                    start = Offset(center.x - discRadius, center.y - discRadius * 0.8f),
                    end = Offset(center.x + discRadius * 0.7f, center.y + discRadius),
                ),
                radius = discRadius,
                center = center,
            )

            // Subtle concentric vinyl grooves
            val grooveSteps = 8
            for (i in 1..grooveSteps) {
                val frac = 0.36f + (i.toFloat() / grooveSteps) * 0.58f
                val alpha = if (i % 2 == 0) 0.12f else 0.06f
                drawCircle(
                    color = Color.White.copy(alpha = alpha),
                    radius = discRadius * frac,
                    center = center,
                    style = Stroke(width = 0.85.dp.toPx()),
                )
            }

            // Outer warm highlight rim
            drawCircle(
                color = primary.copy(alpha = if (isDark) 0.35f else 0.25f),
                radius = discRadius,
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )

            // Center vinyl label + spindle hole
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.85f),
                        primary.copy(alpha = 0.35f),
                    ),
                    center = center,
                    radius = discRadius * 0.27f,
                ),
                radius = discRadius * 0.27f,
                center = center,
            )
            drawCircle(
                color = vinylDark,
                radius = discRadius * 0.065f,
                center = center,
            )
        }

        // Left-side text column
        Column(
            modifier = Modifier
                .fillMaxWidth(0.64f)
                .align(Alignment.CenterStart)
                .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.history_hero_title),
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    lineHeight = 27.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.history_hero_subtitle),
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HistoryStatsRowCard(
    stats: ListeningStatsSummary,
    isDark: Boolean,
    primary: Color,
    surface: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val cardBg = if (isDark) Color(0xFF1A120E) else surface
    val dividerColor = if (isDark) {
        Color.White.copy(alpha = 0.09f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardBg)
            .border(1.dp, borderColor, shape)
            .padding(vertical = 14.dp, horizontal = 8.dp),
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
        StatMetricColumn(
            icon = Icons.Rounded.Schedule,
            value = AudioTextFormatter.formatDuration(stats.totalListeningMs),
            label = stringResource(R.string.history_stats_time),
            iconTint = primary,
            modifier = Modifier.weight(1.15f),
        )
    }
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
        verticalArrangement = Arrangement.spacedBy(3.dp),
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
private fun HistoryFilterPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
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
fun ClearListeningHistoryDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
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

private data class HistoryTabChipSpec(
    val tab: HistoryTab,
    val labelRes: Int,
    val icon: ImageVector,
)

private val HISTORY_TAB_ITEMS = listOf(
    HistoryTabChipSpec(HistoryTab.RECENTLY_PLAYED, R.string.history_tab_recently_played, Icons.Rounded.Schedule),
    HistoryTabChipSpec(HistoryTab.MOST_PLAYED, R.string.history_tab_most_played, Icons.Rounded.BarChart),
    HistoryTabChipSpec(HistoryTab.RECENTLY_ADDED, R.string.history_tab_recently_added, Icons.Rounded.Add),
)
