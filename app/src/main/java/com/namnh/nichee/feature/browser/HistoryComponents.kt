package com.namnh.nichee.feature.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.ui.nicheeFilterChipBorder
import com.namnh.nichee.core.ui.nicheeFilterChipColors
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 6.dp),
    ) {
        if (stats.totalPlays > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatMetricItem(
                    value = stats.totalPlays.toString(),
                    label = stringResource(R.string.history_stats_plays),
                    modifier = Modifier.weight(1f),
                )
                StatMetricItem(
                    value = stats.uniqueTracksPlayed.toString(),
                    label = stringResource(R.string.history_stats_tracks),
                    modifier = Modifier.weight(1f),
                )
                StatMetricItem(
                    value = AudioTextFormatter.formatDuration(stats.totalListeningMs),
                    label = stringResource(R.string.history_stats_time),
                    modifier = Modifier.weight(1.25f),
                )
                IconButton(
                    onClick = onRequestClearHistory,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.history_clear_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(HISTORY_TAB_ITEMS, key = { it.first.name }) { (tab, labelRes) ->
                val selected = tab == activeTab
                FilterChip(
                    selected = selected,
                    onClick = { if (!selected) onSelectTab(tab) },
                    label = {
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    },
                    colors = nicheeFilterChipColors(),
                    border = nicheeFilterChipBorder(selected = selected),
                )
            }
        }
    }
}

@Composable
private fun StatMetricItem(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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

private val HISTORY_TAB_ITEMS = listOf(
    HistoryTab.RECENTLY_PLAYED to R.string.history_tab_recently_played,
    HistoryTab.MOST_PLAYED to R.string.history_tab_most_played,
    HistoryTab.RECENTLY_ADDED to R.string.history_tab_recently_added,
)
