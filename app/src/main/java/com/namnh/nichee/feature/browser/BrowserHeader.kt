package com.namnh.nichee.feature.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.ui.NicheeCircleIconButton
import com.namnh.nichee.core.ui.NicheePillButton
import com.namnh.nichee.core.ui.TrackArtwork
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.LibrarySortMode
import kotlin.math.roundToInt

object BrowserHeaderMetrics {
    val ExpandedContentHeight = 216.dp
    val CollapsedContentHeight = 104.dp
    val CollapsibleRange = ExpandedContentHeight - CollapsedContentHeight
}

/**
 * Pixel-continuous collapsing header driven directly by NestedScroll collapseFraction (0f..1f).
 * Eliminates binary layout jumps and glides 1:1 with finger scroll at 60/120fps.
 */
@Composable
fun BrowserHeader(
    state: BrowserUiState,
    collapseFractionProvider: () -> Float,
    onNavigateUp: () -> Unit,
    onShuffleAll: () -> Unit,
    onPlayAll: () -> Unit,
    onToggleSelect: () -> Unit,
    onPlaySelected: () -> Unit = {},
    onClearSelection: () -> Unit = onToggleSelect,
    onOpenSort: () -> Unit = {},
    onAddSelectedToPlaylist: (() -> Unit)? = null,
    onRemoveSelectedFromPlaylist: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    compactLandscape: Boolean = false,
) {
    if (compactLandscape) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.isSelectionMode) {
                    SelectionHeaderRowContent(
                        selectedCount = state.selectedKeys.size,
                        onCancel = onClearSelection,
                        onPlaySelected = onPlaySelected,
                        onAddSelectedToPlaylist = onAddSelectedToPlaylist,
                        onRemoveSelectedFromPlaylist = if (state.screenMode == BrowserScreenMode.PLAYLIST_DETAIL) {
                            onRemoveSelectedFromPlaylist
                        } else {
                            null
                        },
                    )
                } else {
                    if (state.canNavigateUp) {
                        NicheePillButton(onClick = onNavigateUp) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = stringResource(R.string.action_up),
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = state.parentTitle ?: stringResource(R.string.action_up),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                    ) {
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.folder_summary_stats,
                                state.trackCount,
                                AudioTextFormatter.formatDuration(state.totalDurationMs),
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    NicheeCircleIconButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.action_play),
                        onClick = onPlayAll,
                        accentFilled = true,
                    )
                    NicheeCircleIconButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.action_shuffle),
                        onClick = onShuffleAll,
                    )
                    SelectEnterChip(onClick = onToggleSelect)
                    if (state.screenMode != BrowserScreenMode.PLAYLIST_DETAIL &&
                        state.screenMode != BrowserScreenMode.HISTORY
                    ) {
                        SortModeTextButton(
                            sortMode = state.sortMode,
                            onClick = onOpenSort,
                        )
                    }
                }
            }
        }
        return
    }

    val bgColor = MaterialTheme.colorScheme.background
    val surfaceColor = MaterialTheme.colorScheme.surface
    val tokens = LocalNicheeThemeTokens.current
    val topScrimColor = if (tokens.screenTopGlow != androidx.compose.ui.graphics.Color.Transparent) {
        tokens.screenTopGlow.copy(alpha = 0.62f)
    } else {
        bgColor.copy(alpha = 0.52f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val f = collapseFractionProvider().coerceIn(0f, 1f)
                if (f > 0.001f) {
                    drawRect(color = surfaceColor.copy(alpha = f))
                }
            }
            .clipToBounds(),
    ) {
        // Artwork backdrop with zero-recomposition parallax fade-out (read strictly in graphicsLayer!)
        BoxWithConstraints(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val f = collapseFractionProvider().coerceIn(0f, 1f)
                    alpha = (1f - f * 1.15f).coerceIn(0f, 1f)
                    translationY = -f * 42f
                },
        ) {
            val headerDecodePx = if (maxWidth >= 600.dp) 1024 else 512
            TrackArtwork(
                trackUri = state.headerCoverUri,
                cacheKey = state.headerCoverCacheKey,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(0.dp),
                iconSize = 64.dp,
                decodePxOverride = headerDecodePx,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                topScrimColor,
                                bgColor.copy(alpha = 0.64f),
                                bgColor.copy(alpha = 0.88f),
                                bgColor,
                            ),
                        ),
                    ),
            )
        }

        // Fixed-frame smoothly interpolating content area sized in Layout phase (0 recompositions per scroll frame!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .layout { measurable, constraints ->
                    val f = collapseFractionProvider().coerceIn(0f, 1f)
                    val expandedPx = BrowserHeaderMetrics.ExpandedContentHeight.toPx()
                    val collapsedPx = BrowserHeaderMetrics.CollapsedContentHeight.toPx()
                    val targetHeight = (expandedPx + (collapsedPx - expandedPx) * f).roundToInt()
                    val placeable = measurable.measure(
                        constraints.copy(minHeight = targetHeight, maxHeight = targetHeight),
                    )
                    layout(placeable.width, targetHeight) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            // 1. Top row (always pinned at top): ↑ parent chip + fading-in compact title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.canNavigateUp) {
                    NicheePillButton(onClick = onNavigateUp) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = stringResource(R.string.action_up),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = state.parentTitle ?: stringResource(R.string.action_up),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = if (state.canNavigateUp) 10.dp else 0.dp)
                        .graphicsLayer {
                            val f = collapseFractionProvider().coerceIn(0f, 1f)
                            val titleAlpha = ((f - 0.52f) / 0.48f).coerceIn(0f, 1f)
                            alpha = titleAlpha
                            translationY = (1f - titleAlpha) * 10f
                        },
                )
            }

            // 2. Expanded Hero Title + Stats chips (glides gently up and fades out in graphicsLayer only)
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(top = 6.dp, bottom = 14.dp)
                    .graphicsLayer {
                        val f = collapseFractionProvider().coerceIn(0f, 1f)
                        alpha = (1f - f * 1.65f).coerceIn(0f, 1f)
                        translationY = -f * 34f
                    },
            ) {
                NicheePillButton(onClick = null) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NicheePillButton(onClick = null) {
                    Text(
                        text = stringResource(
                            R.string.folder_summary_stats,
                            state.trackCount,
                            AudioTextFormatter.formatDuration(state.totalDurationMs),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.staticMetaColor ?: MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // 3. Bottom Action row (transforms cleanly in-place into Selection controls)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.isSelectionMode) {
                    SelectionHeaderRowContent(
                        selectedCount = state.selectedKeys.size,
                        onCancel = onClearSelection,
                        onPlaySelected = onPlaySelected,
                        onAddSelectedToPlaylist = onAddSelectedToPlaylist,
                        onRemoveSelectedFromPlaylist = if (state.screenMode == BrowserScreenMode.PLAYLIST_DETAIL) {
                            onRemoveSelectedFromPlaylist
                        } else {
                            null
                        },
                    )
                } else {
                    NicheeCircleIconButton(
                        icon = Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.action_play),
                        onClick = onPlayAll,
                        accentFilled = true,
                    )
                    NicheeCircleIconButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.action_shuffle),
                        onClick = onShuffleAll,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    SelectEnterChip(onClick = onToggleSelect)
                    if (state.screenMode != BrowserScreenMode.PLAYLIST_DETAIL &&
                        state.screenMode != BrowserScreenMode.HISTORY
                    ) {
                        SortModeTextButton(
                            sortMode = state.sortMode,
                            onClick = onOpenSort,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact, pill-free inline sort direction label (e.g. "Default", "Name ↓", "Year ↑", "Duration ↓")
 * that opens the sort picker dialog on tap.
 */
@Composable
private fun SortModeTextButton(sortMode: LibrarySortMode, onClick: () -> Unit) {
    val labelRes = when (sortMode) {
        LibrarySortMode.DEFAULT -> R.string.sort_short_default
        LibrarySortMode.NAME_ASC -> R.string.sort_short_name_asc
        LibrarySortMode.NAME_DESC -> R.string.sort_short_name_desc
        LibrarySortMode.YEAR_DESC -> R.string.sort_short_year_desc
        LibrarySortMode.YEAR_ASC -> R.string.sort_short_year_asc
        LibrarySortMode.DURATION_DESC -> R.string.sort_short_duration_desc
        LibrarySortMode.TRACK_COUNT_DESC -> R.string.sort_short_track_count_desc
    }
    val isCustom = sortMode != LibrarySortMode.DEFAULT
    val tokens = LocalNicheeThemeTokens.current
    val textColor = if (isCustom) {
        tokens.sectionTitleColor ?: MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        text = stringResource(labelRes),
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = if (isCustom) FontWeight.SemiBold else FontWeight.Medium,
        ),
        color = textColor,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
    )
}

@Composable
private fun SelectEnterChip(onClick: () -> Unit) {
    NicheePillButton(onClick = onClick) {
        Icon(
            imageVector = Icons.Rounded.Checklist,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = stringResource(R.string.action_select),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

/**
 * Single-row selection bar integrated directly into the header action row:
 * [×]  "N selected"          [▶ Play]
 */
@Composable
private fun RowScope.SelectionHeaderRowContent(
    selectedCount: Int,
    onCancel: () -> Unit,
    onPlaySelected: () -> Unit,
    onAddSelectedToPlaylist: (() -> Unit)? = null,
    onRemoveSelectedFromPlaylist: (() -> Unit)? = null,
) {
    NicheeCircleIconButton(
        icon = Icons.Rounded.Close,
        contentDescription = stringResource(R.string.action_cancel),
        onClick = onCancel,
    )
    Spacer(modifier = Modifier.width(4.dp))
    Text(
        text = stringResource(R.string.selection_count, selectedCount),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
    )
    val enabled = selectedCount > 0
    if (onRemoveSelectedFromPlaylist != null && enabled) {
        NicheeCircleIconButton(
            icon = Icons.Rounded.DeleteOutline,
            contentDescription = stringResource(R.string.playlist_remove_from_action),
            onClick = onRemoveSelectedFromPlaylist,
        )
    }
    if (onAddSelectedToPlaylist != null && enabled) {
        NicheeCircleIconButton(
            icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
            contentDescription = stringResource(R.string.playlist_add_action),
            onClick = onAddSelectedToPlaylist,
        )
    }
    val playContainer = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }
    val playContent = if (enabled) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    }
    NicheePillButton(
        onClick = if (enabled) onPlaySelected else null,
        containerColor = playContainer,
    ) {
        Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = playContent,
            modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.action_play),
            style = MaterialTheme.typography.labelLarge,
            color = playContent,
        )
    }
}
