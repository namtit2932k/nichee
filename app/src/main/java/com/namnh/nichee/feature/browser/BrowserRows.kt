package com.namnh.nichee.feature.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.model.FolderNode
import com.namnh.nichee.core.ui.MediaListRow
import com.namnh.nichee.core.ui.MediaRowArtwork
import com.namnh.nichee.core.ui.albumCoverCacheKey
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens
import com.namnh.nichee.core.ui.theme.NicheeDimens
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.LibraryCategoryGroup

@Composable
fun FolderRow(
    folder: FolderNode,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    MediaListRow(
        onClick = onClick,
        onLongClick = onLongClick,
        isSelectionMode = isSelectionMode,
        isSelected = isSelected,
        leading = {
            if (folder.coverTrackUri != null) {
                MediaRowArtwork(
                    trackUri = folder.coverTrackUri,
                    cacheKey = folder.coverCacheKey,
                    contentDescription = folder.name,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(NicheeDimens.MediaRowArtworkSize)
                        .clip(NicheeDimens.ArtworkShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp),
                    )
                }
            }
        },
    ) {
        Text(
            text = folder.name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(R.string.folder_node_subtitle, folder.albumCount, folder.trackCount),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = AudioTextFormatter.formatDuration(folder.totalDurationMs),
            style = MaterialTheme.typography.labelMedium,
            color = LocalNicheeThemeTokens.current.staticMetaColor
                ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
        )
    }
}

@Composable
fun CategoryGroupRow(group: LibraryCategoryGroup, isSelectionMode: Boolean, isSelected: Boolean, onClick: () -> Unit) {
    MediaListRow(
        onClick = onClick,
        isSelectionMode = isSelectionMode,
        isSelected = isSelected,
        leading = {
            MediaRowArtwork(
                trackUri = group.coverTrackUri,
                cacheKey = group.tracks.firstOrNull()?.albumCoverCacheKey(),
                contentDescription = group.title,
            )
        },
    ) {
        Text(
            text = group.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(R.string.folder_node_subtitle, group.albumCount, group.trackCount),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = AudioTextFormatter.formatDuration(group.totalDurationMs),
            style = MaterialTheme.typography.labelMedium,
            color = LocalNicheeThemeTokens.current.staticMetaColor
                ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
        )
    }
}
