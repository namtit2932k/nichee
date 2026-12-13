package com.namnh.nichee.feature.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.namnh.nichee.R
import com.namnh.nichee.core.ui.TrackArtwork
import com.namnh.nichee.data.library.FolderViewMode
import com.namnh.nichee.domain.AudioTextFormatter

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
    onOpenSearch: () -> Unit,
    onToggleSelect: () -> Unit,
    onToggleViewMode: () -> Unit,
    onRescan: () -> Unit,
    modifier: Modifier = Modifier,
    compactLandscape: Boolean = false,
) {
    var menuExpanded by remember { mutableStateOf(false) }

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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.canNavigateUp) {
                    HeaderChip(onClick = onNavigateUp) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = stringResource(R.string.action_up),
                            tint = MaterialTheme.colorScheme.primary,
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
                } else {
                    HeaderChip(onClick = null) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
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

                ActionIconPill(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.action_shuffle),
                    onClick = onShuffleAll,
                    highlighted = true,
                )
                ActionIconPill(
                    icon = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.action_play),
                    onClick = onPlayAll,
                    highlighted = true,
                )
                ActionIconPill(
                    icon = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.action_search),
                    onClick = onOpenSearch,
                )
                HeaderChip(
                    onClick = onToggleSelect,
                    containerColor = if (state.isSelectionMode) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckBox,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_select),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.action_more),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (state.canToggleViewMode) {
                            val targetLabel = if (state.currentFolderViewMode == FolderViewMode.GROUPED_ALBUMS) {
                                stringResource(R.string.view_mode_tree)
                            } else {
                                stringResource(R.string.view_mode_grouped)
                            }
                            DropdownMenuItem(
                                text = { Text(text = targetLabel) },
                                onClick = {
                                    menuExpanded = false
                                    onToggleViewMode()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.scan_library)) },
                            onClick = {
                                menuExpanded = false
                                onRescan()
                            },
                        )
                    }
                }
            }
        }
        return
    }

    val bgColor = MaterialTheme.colorScheme.background
    val surfaceColor = MaterialTheme.colorScheme.surface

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
        Box(
            modifier = Modifier
                .matchParentSize()
                .graphicsLayer {
                    val f = collapseFractionProvider().coerceIn(0f, 1f)
                    alpha = (1f - f * 1.15f).coerceIn(0f, 1f)
                    translationY = -f * 42f
                },
        ) {
            TrackArtwork(
                trackUri = state.headerCoverUri,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(0.dp),
                iconSize = 64.dp,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                bgColor.copy(alpha = 0.52f),
                                bgColor.copy(alpha = 0.72f),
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
                    HeaderChip(onClick = onNavigateUp) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = stringResource(R.string.action_up),
                            tint = MaterialTheme.colorScheme.primary,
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
                } else {
                    HeaderChip(onClick = null) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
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
                        .padding(start = 10.dp)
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
                HeaderChip(onClick = null) {
                    Text(
                        text = state.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                HeaderChip(onClick = null) {
                    Text(
                        text = stringResource(
                            R.string.folder_summary_stats,
                            state.trackCount,
                            AudioTextFormatter.formatDuration(state.totalDurationMs),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // 3. Bottom Action row (always rides smoothly at the bottom edge of header)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ActionIconPill(
                    icon = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.action_shuffle),
                    onClick = onShuffleAll,
                    highlighted = true,
                )
                ActionIconPill(
                    icon = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.action_play),
                    onClick = onPlayAll,
                    highlighted = true,
                )
                ActionIconPill(
                    icon = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.action_search),
                    onClick = onOpenSearch,
                )
                Spacer(modifier = Modifier.weight(1f))
                HeaderChip(
                    onClick = onToggleSelect,
                    containerColor = if (state.isSelectionMode) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckBox,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.action_select),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }

                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.action_more),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        if (state.canToggleViewMode) {
                            val targetLabel = if (state.currentFolderViewMode == FolderViewMode.GROUPED_ALBUMS) {
                                stringResource(R.string.view_mode_tree)
                            } else {
                                stringResource(R.string.view_mode_grouped)
                            }
                            DropdownMenuItem(
                                text = { Text(text = targetLabel) },
                                onClick = {
                                    menuExpanded = false
                                    onToggleViewMode()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(text = stringResource(R.string.scan_library)) },
                            onClick = {
                                menuExpanded = false
                                onRescan()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeaderChip(
    onClick: (() -> Unit)?,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        modifier = if (onClick != null) {
            Modifier
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onClick)
        } else {
            Modifier
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    }
}

@Composable
private fun ActionIconPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
) {
    Surface(
        shape = CircleShape,
        color = if (highlighted) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)
        },
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (highlighted) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onBackground
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
