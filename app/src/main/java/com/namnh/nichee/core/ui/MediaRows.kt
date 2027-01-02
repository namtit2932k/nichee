package com.namnh.nichee.core.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens
import com.namnh.nichee.core.ui.theme.NicheeDimens
import com.namnh.nichee.domain.AudioTextFormatter

/**
 * Single-source leading thumbnail for all standard Library/Search rows (`A-01`):
 * uniform 66 dp artwork with 26 dp fallback icon and shared 10 dp rounded corners.
 */
@Composable
fun MediaRowArtwork(
    trackUri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cacheKey: String? = null,
) {
    TrackArtwork(
        trackUri = trackUri,
        contentDescription = contentDescription,
        modifier = modifier.testTag(MEDIA_ROW_ARTWORK_TAG),
        size = NicheeDimens.MediaRowArtworkSize,
        shape = NicheeDimens.ArtworkShape,
        iconSize = NicheeDimens.MediaRowFallbackIconSize,
        cacheKey = cacheKey,
    )
}

internal const val MEDIA_ROW_ARTWORK_TAG = "media_row_artwork"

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
    leadingSpacing: Dp = NicheeDimens.MediaRowLeadingSpacing,
    verticalPadding: Dp = NicheeDimens.MediaRowVerticalPadding,
    contentSpacing: Dp = NicheeDimens.MediaRowContentSpacing,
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
            .padding(horizontal = NicheeDimens.ScreenHorizontalPadding, vertical = verticalPadding),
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
            MediaRowArtwork(
                trackUri = album.coverTrackUri,
                cacheKey = album.tracks.firstOrNull()?.albumCoverCacheKey(),
                contentDescription = album.title,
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

internal const val ALBUM_GRID_CARD_TAG = "album_grid_card"

/**
 * Tablet square-artwork album card (4 columns on portrait tablets, 5–6 on landscape tablets)
 * so large screens showcase album covers cleanly instead of stretching thin list rows.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumGridCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val interactionModifier = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(onClick = onClick)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(ALBUM_GRID_CARD_TAG)
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isSelected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                },
            )
            .then(interactionModifier)
            .padding(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            TrackArtwork(
                trackUri = album.coverTrackUri,
                cacheKey = album.tracks.firstOrNull()?.albumCoverCacheKey(),
                contentDescription = album.title,
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(12.dp),
                iconSize = 42.dp,
                decodePxOverride = 512,
            )
            if (isSelectionMode) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(28.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isSelected) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.RadioButtonUnchecked
                            },
                            contentDescription = null,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = album.artistName.ifBlank { stringResource(R.string.unknown_artist) },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val metaText = if (album.year > 0) {
            "${album.year} · ${AudioTextFormatter.formatDuration(album.totalDurationMs)}"
        } else {
            stringResource(
                R.string.folder_summary_stats,
                album.trackCount,
                AudioTextFormatter.formatDuration(album.totalDurationMs),
            )
        }
        Text(
            text = metaText,
            style = MaterialTheme.typography.labelSmall,
            color = LocalNicheeThemeTokens.current.staticMetaColor
                ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
    isFavorite: Boolean = false,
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
        leading = {
            MediaRowArtwork(
                trackUri = track.contentUri,
                contentDescription = track.title,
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isFavorite) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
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
