package com.namnh.nichee.feature.browser

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderNode
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.domain.LibraryBrowseMode
import com.namnh.nichee.domain.LibraryCategoryGroup
import com.namnh.nichee.domain.ScrollAnchor

@Composable
fun BrowserScreen(
    state: BrowserUiState,
    activeTrackId: Long?,
    onOpenFolder: (String, ScrollAnchor) -> Unit,
    onOpenAlbum: (Album, ScrollAnchor) -> Unit,
    onNavigateUp: (ScrollAnchor) -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onShuffleAll: () -> Unit,
    onPlayAll: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleSelectMode: () -> Unit,
    onToggleSelectKey: (String) -> Unit,
    onPlaySelected: () -> Unit,
    onClearSelection: () -> Unit,
    onToggleViewMode: () -> Unit,
    onRescan: () -> Unit,
    onSelectBrowseMode: (LibraryBrowseMode) -> Unit = {},
    onOpenCategoryGroup: (LibraryCategoryGroup, ScrollAnchor) -> Unit = { _, _ -> },
    onExcludeFolder: (String) -> Unit = {},
    onRenameFolder: (String, String) -> Unit = { _, _ -> },
    onResetFolderName: (String) -> Unit = {},
    onSaveAlbumMetadata: (List<Long>, String, String, Int, String) -> Unit = { _, _, _, _, _ -> },
    onResetAlbumMetadata: (List<Long>) -> Unit = {},
    onSaveTrackMetadata: (Long, String, String, String, Int, String, Int) -> Unit = { _, _, _, _, _, _, _ -> },
    onResetTrackMetadata: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val collapsibleRangePx = with(LocalDensity.current) { BrowserHeaderMetrics.CollapsibleRange.toPx() }
    val listStateCache = remember { HashMap<String, LazyListState>() }
    val headerOffsetCache = remember { HashMap<String, Float>() }
    val headerOffsetState = remember { mutableFloatStateOf(0f) }
    var lastDestinationKey by remember { mutableStateOf(state.destinationKey) }
    var folderMenuTarget by remember { mutableStateOf<FolderNode?>(null) }
    var folderRenameTarget by remember { mutableStateOf<FolderNode?>(null) }
    var folderExcludeTarget by remember { mutableStateOf<FolderNode?>(null) }
    var editAlbumTarget by remember { mutableStateOf<Album?>(null) }
    var editTrackTarget by remember { mutableStateOf<Track?>(null) }

    // Synchronously persist outgoing header offset & restore incoming destination's exact offset
    if (lastDestinationKey != state.destinationKey) {
        headerOffsetCache[lastDestinationKey] = headerOffsetState.floatValue
        val isFreshAlbum = state.screenMode == BrowserScreenMode.ALBUM_DETAIL &&
            state.pendingScrollAnchor.firstVisibleItemIndex == 0 &&
            state.pendingScrollAnchor.firstVisibleItemScrollOffset == 0
        if (isFreshAlbum) {
            listStateCache[state.destinationKey] = LazyListState(0, 0)
            headerOffsetState.floatValue = 0f
        } else {
            val savedOffset = headerOffsetCache[state.destinationKey]
            headerOffsetState.floatValue = savedOffset?.coerceIn(-collapsibleRangePx, 0f) ?: 0f
        }
        lastDestinationKey = state.destinationKey
    }

    val activeListState = listStateCache.getOrPut(state.destinationKey) {
        LazyListState(
            firstVisibleItemIndex = state.pendingScrollAnchor.firstVisibleItemIndex.coerceAtLeast(0),
            firstVisibleItemScrollOffset = state.pendingScrollAnchor.firstVisibleItemScrollOffset.coerceAtLeast(0),
        )
    }
    val latestActiveListState by rememberUpdatedState(activeListState)

    val currentScrollAnchor: () -> ScrollAnchor = {
        ScrollAnchor(
            firstVisibleItemIndex = latestActiveListState.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = latestActiveListState.firstVisibleItemScrollOffset,
        )
    }

    SideEffect {
        headerOffsetCache[state.destinationKey] = headerOffsetState.floatValue
    }

    val headerNestedScroll = remember(collapsibleRangePx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                val current = headerOffsetState.floatValue
                val list = latestActiveListState
                // Scrolling up: smoothly collapse header pixel-for-pixel before scrolling list
                if (dy < 0f && current > -collapsibleRangePx && (list.canScrollForward || list.canScrollBackward)) {
                    val next = (current + dy).coerceIn(-collapsibleRangePx, 0f)
                    headerOffsetState.floatValue = next
                    return Offset(0f, next - current)
                }
                // Pulling down at very top of list: smoothly expand header pixel-for-pixel
                if (dy > 0f &&
                    current < 0f &&
                    list.firstVisibleItemIndex == 0 &&
                    list.firstVisibleItemScrollOffset == 0
                ) {
                    val next = (current + dy).coerceIn(-collapsibleRangePx, 0f)
                    headerOffsetState.floatValue = next
                    return Offset(0f, next - current)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val dy = available.y
                val current = headerOffsetState.floatValue
                if (dy > 0f && current < 0f) {
                    val next = (current + dy).coerceIn(-collapsibleRangePx, 0f)
                    headerOffsetState.floatValue = next
                    return Offset(0f, next - current)
                }
                return Offset.Zero
            }
        }
    }

    val collapseFraction = if (collapsibleRangePx > 0f) {
        (-headerOffsetState.floatValue / collapsibleRangePx).coerceIn(0f, 1f)
    } else {
        0f
    }

    BackHandler(enabled = state.isSelectionMode || state.canNavigateUp) {
        if (state.isSelectionMode) {
            onClearSelection()
        } else {
            onNavigateUp(currentScrollAnchor())
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .nestedScroll(headerNestedScroll),
    ) {
        BrowserHeader(
            state = state,
            collapseFraction = collapseFraction,
            onNavigateUp = { onNavigateUp(currentScrollAnchor()) },
            onShuffleAll = onShuffleAll,
            onPlayAll = onPlayAll,
            onOpenSearch = onOpenSearch,
            onToggleSelect = onToggleSelectMode,
            onToggleViewMode = onToggleViewMode,
            onRescan = onRescan,
        )

        if (state.showBrowseModeBar) {
            LibraryBrowseModeStrip(
                selectedMode = state.browseMode,
                onSelectMode = onSelectBrowseMode,
            )
        }

        if (state.scanProgress.isScanning) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(
                    R.string.scanning_progress,
                    state.scanProgress.scannedCount,
                    state.scanProgress.totalCount,
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        if (state.isSelectionMode) {
            SelectionActionStrip(
                selectedCount = state.selectedKeys.size,
                onPlaySelected = onPlaySelected,
                onCancel = onClearSelection,
            )
        }

        if (state.trackCount == 0 && !state.scanProgress.isScanning) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.library_empty, state.title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            AnimatedContent(
                targetState = state,
                contentKey = { it.destinationKey },
                transitionSpec = {
                    (fadeIn(animationSpec = tween(180)) +
                        scaleIn(
                            initialScale = 0.965f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        ))
                        .togetherWith(
                            fadeOut(animationSpec = tween(130)) +
                                scaleOut(targetScale = 1.025f, animationSpec = tween(140)),
                        )
                },
                label = "browser_level_transition",
                modifier = Modifier.fillMaxSize(),
            ) { pageState ->
                val pageListState = remember(pageState.destinationKey) {
                    listStateCache.getOrPut(pageState.destinationKey) {
                        LazyListState(
                            firstVisibleItemIndex = pageState.pendingScrollAnchor.firstVisibleItemIndex.coerceAtLeast(0),
                            firstVisibleItemScrollOffset = pageState.pendingScrollAnchor.firstVisibleItemScrollOffset.coerceAtLeast(0),
                        )
                    }
                }
                LazyColumn(
                    state = pageListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
                ) {
                    when (pageState.screenMode) {
                        BrowserScreenMode.TREE -> {
                            val tree = pageState.treeContent
                            items(
                                items = tree?.subfolders.orEmpty(),
                                key = { "folder:${it.path}" },
                            ) { folder ->
                                val itemKey = "folder:${folder.path}"
                                FolderRow(
                                    folder = folder,
                                    isSelectionMode = pageState.isSelectionMode,
                                    isSelected = itemKey in pageState.selectedKeys,
                                    onClick = {
                                        if (pageState.isSelectionMode) {
                                            onToggleSelectKey(itemKey)
                                        } else {
                                            onOpenFolder(folder.path, currentScrollAnchor())
                                        }
                                    },
                                    onLongClick = {
                                        if (!pageState.isSelectionMode) {
                                            folderMenuTarget = folder
                                        }
                                    },
                                )
                            }
                            val directTracks = tree?.directTracks.orEmpty()
                            itemsIndexed(
                                items = directTracks,
                                key = { _, track -> "track:${track.id}" },
                            ) { index, track ->
                                val itemKey = "track:${track.id}"
                                TrackRow(
                                    track = track,
                                    isCurrent = track.id == activeTrackId,
                                    isSelectionMode = pageState.isSelectionMode,
                                    isSelected = itemKey in pageState.selectedKeys,
                                    onClick = {
                                        if (pageState.isSelectionMode) {
                                            onToggleSelectKey(itemKey)
                                        } else {
                                            onPlayTracks(directTracks, index, false)
                                        }
                                    },
                                    onLongClick = {
                                        if (!pageState.isSelectionMode) {
                                            editTrackTarget = track
                                        }
                                    },
                                )
                            }
                        }

                        BrowserScreenMode.GROUPED_ALBUMS -> {
                            items(
                                items = pageState.albums,
                                key = { "album:${it.id}" },
                            ) { album ->
                                val itemKey = "album:${album.id}"
                                AlbumRow(
                                    album = album,
                                    isSelectionMode = pageState.isSelectionMode,
                                    isSelected = itemKey in pageState.selectedKeys,
                                    onClick = {
                                        if (pageState.isSelectionMode) {
                                            onToggleSelectKey(itemKey)
                                        } else {
                                            onOpenAlbum(album, currentScrollAnchor())
                                        }
                                    },
                                    onLongClick = {
                                        if (!pageState.isSelectionMode) {
                                            editAlbumTarget = album
                                        }
                                    },
                                )
                            }
                        }

                        BrowserScreenMode.ALBUM_DETAIL -> {
                            val albumTracks = pageState.activeAlbum?.tracks.orEmpty()
                            itemsIndexed(
                                items = albumTracks,
                                key = { _, track -> "track:${track.id}" },
                            ) { index, track ->
                                val itemKey = "track:${track.id}"
                                TrackRow(
                                    track = track,
                                    isCurrent = track.id == activeTrackId,
                                    isSelectionMode = pageState.isSelectionMode,
                                    isSelected = itemKey in pageState.selectedKeys,
                                    onClick = {
                                        if (pageState.isSelectionMode) {
                                            onToggleSelectKey(itemKey)
                                        } else {
                                            onPlayTracks(albumTracks, index, false)
                                        }
                                    },
                                    onLongClick = {
                                        if (!pageState.isSelectionMode) {
                                            editTrackTarget = track
                                        }
                                    },
                                )
                            }
                        }

                        BrowserScreenMode.ALL_TRACKS -> {
                            val tracks = pageState.flatTracks
                            itemsIndexed(
                                items = tracks,
                                key = { _, track -> "track:${track.id}" },
                            ) { index, track ->
                                val itemKey = "track:${track.id}"
                                TrackRow(
                                    track = track,
                                    isCurrent = track.id == activeTrackId,
                                    isSelectionMode = pageState.isSelectionMode,
                                    isSelected = itemKey in pageState.selectedKeys,
                                    onClick = {
                                        if (pageState.isSelectionMode) {
                                            onToggleSelectKey(itemKey)
                                        } else {
                                            onPlayTracks(tracks, index, false)
                                        }
                                    },
                                    onLongClick = {
                                        if (!pageState.isSelectionMode) {
                                            editTrackTarget = track
                                        }
                                    },
                                )
                            }
                        }

                        BrowserScreenMode.CATEGORY_GROUPS -> {
                            items(
                                items = pageState.categoryGroups,
                                key = { "group:${it.id}" },
                            ) { group ->
                                val itemKey = "group:${group.id}"
                                CategoryGroupRow(
                                    group = group,
                                    isSelectionMode = pageState.isSelectionMode,
                                    isSelected = itemKey in pageState.selectedKeys,
                                    onClick = {
                                        if (pageState.isSelectionMode) {
                                            onToggleSelectKey(itemKey)
                                        } else {
                                            onOpenCategoryGroup(group, currentScrollAnchor())
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val targetFolderMenu = folderMenuTarget
    if (targetFolderMenu != null) {
        FolderActionsDialog(
            folder = targetFolderMenu,
            onRenameClick = {
                folderMenuTarget = null
                folderRenameTarget = targetFolderMenu
            },
            onExcludeClick = {
                folderMenuTarget = null
                folderExcludeTarget = targetFolderMenu
            },
            onDismiss = { folderMenuTarget = null },
        )
    }

    val targetRename = folderRenameTarget
    if (targetRename != null) {
        val hasAlias = state.folderAliases.keys.any { it.equals(targetRename.path, ignoreCase = true) }
        RenameFolderDialog(
            folder = targetRename,
            hasCustomAlias = hasAlias,
            onSave = { newName -> onRenameFolder(targetRename.path, newName) },
            onReset = { onResetFolderName(targetRename.path) },
            onDismiss = { folderRenameTarget = null },
        )
    }

    val targetExclude = folderExcludeTarget
    if (targetExclude != null) {
        AlertDialog(
            onDismissRequest = { folderExcludeTarget = null },
            title = { Text(text = targetExclude.name) },
            text = {
                Text(
                    text = stringResource(R.string.folder_exclude_confirm_body, targetExclude.path),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onExcludeFolder(targetExclude.path)
                        folderExcludeTarget = null
                    },
                ) {
                    Text(text = stringResource(R.string.folder_action_exclude))
                }
            },
            dismissButton = {
                TextButton(onClick = { folderExcludeTarget = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val targetAlbum = editAlbumTarget
    if (targetAlbum != null) {
        val trackIds = targetAlbum.tracks.map { it.id }
        val hasOverrides = trackIds.any { it in state.overriddenTrackIds }
        EditAlbumDialog(
            album = targetAlbum,
            hasOverrides = hasOverrides,
            onSave = { title, artist, year, genre ->
                onSaveAlbumMetadata(trackIds, title, artist, year, genre)
            },
            onReset = { onResetAlbumMetadata(trackIds) },
            onDismiss = { editAlbumTarget = null },
        )
    }

    val targetTrack = editTrackTarget
    if (targetTrack != null) {
        EditTrackDialog(
            track = targetTrack,
            hasOverride = targetTrack.id in state.overriddenTrackIds,
            onSave = { title, artist, album, year, genre, trackNumber ->
                onSaveTrackMetadata(targetTrack.id, title, artist, album, year, genre, trackNumber)
            },
            onReset = { onResetTrackMetadata(targetTrack.id) },
            onDismiss = { editTrackTarget = null },
        )
    }
}

@Composable
private fun LibraryBrowseModeStrip(
    selectedMode: LibraryBrowseMode,
    onSelectMode: (LibraryBrowseMode) -> Unit,
) {
    val items = listOf(
        LibraryBrowseMode.FOLDERS to R.string.browse_mode_folders,
        LibraryBrowseMode.ALL_TRACKS to R.string.browse_mode_all_tracks,
        LibraryBrowseMode.ALBUMS to R.string.browse_mode_albums,
        LibraryBrowseMode.ARTISTS to R.string.browse_mode_artists,
        LibraryBrowseMode.GENRES to R.string.browse_mode_genres,
        LibraryBrowseMode.YEARS to R.string.browse_mode_years,
    )
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.first.name }) { (mode, labelRes) ->
            FilterChip(
                selected = selectedMode == mode,
                onClick = { onSelectMode(mode) },
                label = {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            )
        }
    }
}

@Composable
private fun SelectionActionStrip(
    selectedCount: Int,
    onPlaySelected: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onCancel) {
                Text(text = stringResource(R.string.action_cancel))
            }
            Button(
                onClick = onPlaySelected,
                enabled = selectedCount > 0,
            ) {
                Text(text = stringResource(R.string.action_play_selected, selectedCount))
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(showBackground = true, name = "Tablet", widthDp = 1024, heightDp = 768)
@Composable
private fun BrowserScreenGroupedPreview() {
    val sampleTrack = Track(
        id = 1, contentUri = "", title = "Concorde", artist = "Black Country, New Road",
        album = "Ants from up There", albumArtist = "Black Country, New Road",
        trackNumber = 4, discNumber = 1, year = 2022, durationMs = 363_000L, sizeBytes = 40_000_000L,
        dateModifiedSec = 0L, relativeFolderPath = "Music/Modern/Black Country, New Road/2022 - Ants from up There",
        fileName = "04.flac", mimeType = "audio/flac", formatLabel = "FLAC",
        sampleRateHz = 96_000, bitDepth = 24, bitrateKbps = 2750, channels = 2,
        replayGainTrackDb = -6.5f, replayGainAlbumDb = -6.1f, replayGainTrackPeak = 0.99f, replayGainAlbumPeak = 0.99f,
    )
    val previewState = BrowserUiState(
        screenMode = BrowserScreenMode.GROUPED_ALBUMS,
        title = "Modern",
        parentTitle = "Music",
        canNavigateUp = true,
        canToggleViewMode = true,
        trackCount = 312,
        totalDurationMs = 21 * 3600_000L,
        albums = listOf(
            Album("1", "2022 - Ants from up There", "Black Country, New Road", "", "", List(10) { sampleTrack }),
            Album("2", "2023 - Live at Bush Hall", "Black Country, New Road", "", "", List(9) { sampleTrack }),
            Album("3", "2025 - Forever Howlong", "Black Country, New Road", "", "", List(11) { sampleTrack }),
        ),
    )
    NicheeTheme {
        BrowserScreen(
            state = previewState,
            activeTrackId = null,
            onOpenFolder = { _, _ -> },
            onOpenAlbum = { _, _ -> },
            onNavigateUp = {},
            onPlayTracks = { _, _, _ -> },
            onShuffleAll = {},
            onPlayAll = {},
            onOpenSearch = {},
            onToggleSelectMode = {},
            onToggleSelectKey = {},
            onPlaySelected = {},
            onClearSelection = {},
            onToggleViewMode = {},
            onRescan = {},
        )
    }
}
