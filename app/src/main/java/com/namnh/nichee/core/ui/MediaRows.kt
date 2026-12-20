package com.namnh.nichee.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens
import com.namnh.nichee.domain.AudioTextFormatter

/**
 * Shared row container for Library, Search, and Queue lists: handles selection checkbox,
 * active highlight background, click / long-click, leading artwork, content column, and trailing slot.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaListRow(
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    backgroundColor: Color = Color.Transparent,
    leadingSpacing: Dp = 14.dp,
    verticalPadding: Dp = 10.dp,
    contentSpacing: Dp = 4.dp,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interactionModifier = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (backgroundColor != Color.Transparent) Modifier.background(backgroundColor) else Modifier)
            .then(interactionModifier)
            .padding(horizontal = 16.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isSelectionMode) {
            Checkbox(checked = isSelected, onCheckedChange = { onClick() })
            Spacer(modifier = Modifier.width(4.dp))
        }
        leading()
        Spacer(modifier = Modifier.width(leadingSpacing))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(contentSpacing),
            content = content,
        )
        if (trailing != null) {
            Spacer(modifier = Modifier.width(10.dp))
            trailing()
        }
    }
}

/**
 * Shared Album row used in both Library and Search so visuals and formatting never diverge.
 */
@Composable
fun AlbumRow(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    MediaListRow(
        modifier = modifier,
        onClick = onClick,
        onLongClick = onLongClick,
        isSelectionMode = isSelectionMode,
        isSelected = isSelected,
        leading = {
            TrackArtwork(
                trackUri = album.coverTrackUri,
                cacheKey = album.tracks.firstOrNull()?.albumCoverCacheKey(),
                contentDescription = album.title,
                size = 66.dp,
                iconSize = 26.dp,
            )
        },
    ) {
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = album.artistName.ifBlank { stringResource(R.string.unknown_artist) },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val statsText = stringResource(
            R.string.folder_summary_stats,
            album.trackCount,
            AudioTextFormatter.formatDuration(album.totalDurationMs),
        )
        Text(
            text = if (album.year > 0) "${album.year} · $statsText" else statsText,
            style = MaterialTheme.typography.labelMedium,
            color = LocalNicheeThemeTokens.current.staticMetaColor
                ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
        )
    }
}

/**
 * Shared Track row used in Library and Search with edge-to-edge active tint and live equalizer bars.
 */
@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    trailingBadge: String? = null,
) {
    val highlightBg = if (isCurrent) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)
    } else {
        Color.Transparent
    }
    MediaListRow(
        modifier = modifier,
        onClick = onClick,
        onLongClick = onLongClick,
        isSelectionMode = isSelectionMode,
        isSelected = isSelected,
        backgroundColor = highlightBg,
        leadingSpacing = 14.dp,
        leading = {
            TrackArtwork(
                trackUri = track.contentUri,
                contentDescription = track.title,
                size = 62.dp,
                iconSize = 24.dp,
                cacheKey = track.albumCoverCacheKey(),
            )
        },
        trailing = if (isCurrent || !trailingBadge.isNullOrBlank()) {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!trailingBadge.isNullOrBlank()) {
                        Text(
                            text = trailingBadge,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .background(
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(999.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    if (isCurrent) {
                        PlayingEqualizerBars(isPlaying = isPlaying)
                    }
                }
            }
        } else {
            null
        },
    ) {
        Text(
            text = track.title,
            style = if (isCurrent) {
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            } else {
                MaterialTheme.typography.titleMedium
            },
            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = AudioTextFormatter.formatTrackSubtitle(
                track = track,
                unknownArtist = stringResource(R.string.unknown_artist),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isCurrent) {
                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.80f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val inactiveMetaColor = LocalNicheeThemeTokens.current.staticMetaColor
            ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
        Text(
            text = stringResource(
                R.string.track_row_meta,
                AudioTextFormatter.formatDuration(track.durationMs),
                AudioTextFormatter.formatTrackFormatBadge(track),
            ),
            style = MaterialTheme.typography.labelMedium,
            color = if (isCurrent) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.95f)
            } else {
                inactiveMetaColor
            },
        )
    }
}
