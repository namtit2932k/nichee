package com.namnh.nichee.feature.browser

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderNode
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.AlbumGridCard
import com.namnh.nichee.core.ui.AlbumRow
import com.namnh.nichee.core.ui.AlphabetFastScroller
import com.namnh.nichee.core.ui.DoubleTapTracker
import com.namnh.nichee.core.ui.EmptyStateMessage
import com.namnh.nichee.core.ui.NicheeMotion
import com.namnh.nichee.core.ui.TrackRow
import com.namnh.nichee.core.ui.nicheeFilterChipBorder
import com.namnh.nichee.core.ui.nicheeFilterChipColors
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.domain.AlphabetIndex
import com.namnh.nichee.domain.AlphabetIndexBuilder
import com.namnh.nichee.domain.HistoryTab
import com.namnh.nichee.domain.LibraryBrowseMode
import com.namnh.nichee.domain.LibraryCategoryGroup
import com.namnh.nichee.domain.LibrarySortMode
import com.namnh.nichee.domain.LiveListeningSession
import com.namnh.nichee.domain.PlaylistSummary
import com.namnh.nichee.domain.ScrollAnchor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@Composable
fun BrowserScreen(
    state: BrowserUiState,
    activeTrackId: Long?,
    isPlaying: Boolean = false,
    isCompactHeight: Boolean = false,
    onOpenFolder: (String, ScrollAnchor) -> Unit,
    onOpenAlbum: (Album, ScrollAnchor) -> Unit,
    onNavigateUp: (ScrollAnchor) -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (List<Track>) -> Unit = {},
    onAddToQueue: (List<Track>) -> Unit = {},
    onToggleFavorite: (String) -> Unit = {},
    onResolveFolderTracks: (String) -> List<Track> = { emptyList() },
    onResolveFolderTracksAsync: (
        String,
        (List<Track>) -> Unit,
    ) -> Unit = { path, cb -> cb(onResolveFolderTracks(path)) },
    onShuffleAll: () -> Unit,
    onPlayAll: () -> Unit,
    onToggleSelectMode: () -> Unit,
    onToggleSelectKey: (String) -> Unit,
    onPlaySelected: () -> Unit,
    onClearSelection: () -> Unit,
    onSelectSortMode: (LibrarySortMode) -> Unit = {},
    onSelectBrowseMode: (LibraryBrowseMode) -> Unit = {},
    onOpenCategoryGroup: (LibraryCategoryGroup, ScrollAnchor) -> Unit = { _, _ -> },
    onExcludeFolder: (String) -> Unit = {},
    onRenameFolder: (String, String) -> Unit = { _, _ -> },
    onResetFolderName: (String) -> Unit = {},
    onSaveAlbumMetadata: (List<Long>, String, String, Int, String) -> Unit = { _, _, _, _, _ -> },
    onResetAlbumMetadata: (List<Long>) -> Unit = {},
    onSaveTrackMetadata: (Long, String, String, String, Int, String, Int) -> Unit = { _, _, _, _, _, _, _ -> },
    onResetTrackMetadata: (Long) -> Unit = {},
    onOpenPlaylist: (Long, ScrollAnchor) -> Unit = { _, _ -> },
    onPlayPlaylistTracks: (Long, List<Track>, Int) -> Unit = { _, tracks, idx -> onPlayTracks(tracks, idx, false) },
    onCreatePlaylist: (String, List<Track>) -> Unit = { _, _ -> },
    onRenamePlaylist: (Long, String) -> Unit = { _, _ -> },
    onDeletePlaylist: (Long) -> Unit = {},
    onAddTracksToPlaylist: (Long, List<Track>) -> Unit = { _, _ -> },
    onRemovePlaylistTrack: (Long, Long) -> Unit = { _, _ -> },
    onRemoveSelectedPlaylistEntries: () -> Unit = {},
    onResolveSelectedTracks: () -> List<Track> = { emptyList() },
    onResolveSelectedTracksAsync: ((List<Track>) -> Unit) -> Unit = { cb -> cb(onResolveSelectedTracks()) },
    onImportM3u: (Uri, String) -> Unit = { _, _ -> },
    onDismissM3uImportOutcome: () -> Unit = {},
    onSelectHistoryTab: (HistoryTab) -> Unit = {},
    onClearListeningHistory: () -> Unit = {},
    liveListeningSessionFlow: StateFlow<LiveListeningSession> = remember { MutableStateFlow(LiveListeningSession()) },
    inFlightListeningDeltaFlow: StateFlow<Long> = remember { MutableStateFlow(0L) },
    libraryResetNonce: Int = 0,
    modifier: Modifier = Modifier,
) {
    val collapsibleRangePx = if (isCompactHeight) {
        0f
    } else {
        with(LocalDensity.current) { BrowserHeaderMetrics.CollapsibleRange.toPx() }
    }
    val listStateCache = remember { LinkedHashMap<String, LazyListState>() }
    val headerOffsetCache = remember { LinkedHashMap<String, MutableFloatState>() }
    // Shared horizontal strip state keeps Browse Mode Strip scroll position when tapping Genres / Years.
    val browseModeStripState = remember { LazyListState() }
    val headerTransition = remember {
        HeaderTransitionTracker(
            lastDestinationKey = state.destinationKey,
            lastShowBrowseModeBar = state.showBrowseModeBar,
        )
    }
    val latestDestinationKey by rememberUpdatedState(state.destinationKey)
    var folderMenuTarget by remember { mutableStateOf<FolderNode?>(null) }
    var folderRenameTarget by remember { mutableStateOf<FolderNode?>(null) }
    var folderExcludeTarget by remember { mutableStateOf<FolderNode?>(null) }
    var albumMenuTarget by remember { mutableStateOf<Album?>(null) }
    var editAlbumTarget by remember { mutableStateOf<Album?>(null) }
    var trackMenuTarget by remember { mutableStateOf<Pair<Track, Long?>?>(null) }
    var editTrackTarget by remember { mutableStateOf<Track?>(null) }
    var playlistMenuTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    var playlistRenameTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    var playlistDeleteTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var tracksPendingPlaylistAdd by remember { mutableStateOf<List<Track>?>(null) }
    var showSortDialog by remember { mutableStateOf(false) }
    var playlistFeedbackMessage by remember { mutableStateOf<String?>(null) }
    var playlistFeedbackNonce by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val resources = LocalResources.current

    LaunchedEffect(playlistFeedbackNonce) {
        if (playlistFeedbackNonce > 0) {
            delay(2_200L)
            playlistFeedbackMessage = null
        }
    }
    val showPlaylistFeedback: (String) -> Unit = { msg ->
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        playlistFeedbackMessage = msg
        playlistFeedbackNonce++
    }

    val defaultImportedPlaylistName = stringResource(R.string.playlist_imported_default_name)
    val m3uPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onImportM3u(uri, defaultImportedPlaylistName)
        }
    }
    var chipScrollToTopNonce by remember { mutableIntStateOf(0) }
    val effectiveScrollToTopNonce = chipScrollToTopNonce + libraryResetNonce
    var lastHandledScrollNonce by remember { mutableIntStateOf(effectiveScrollToTopNonce) }
    var lastHandledLibraryResetNonce by remember { mutableIntStateOf(libraryResetNonce) }

    LaunchedEffect(libraryResetNonce) {
        if (libraryResetNonce == lastHandledLibraryResetNonce) return@LaunchedEffect
        lastHandledLibraryResetNonce = libraryResetNonce
        if (browseModeStripState.firstVisibleItemIndex > 0 || browseModeStripState.firstVisibleItemScrollOffset > 0) {
            browseModeStripState.animateScrollToItem(0)
        }
    }

    // Prepare header glide transition in a plain ref holder (zero Compose State mutations during composition).
    if (headerTransition.lastDestinationKey != state.destinationKey) {
        val outgoingOffset = headerOffsetCache[headerTransition.lastDestinationKey]?.floatValue ?: 0f
        val isFreshAlbum = state.screenMode == BrowserScreenMode.ALBUM_DETAIL &&
            state.pendingScrollAnchor.firstVisibleItemIndex == 0 &&
            state.pendingScrollAnchor.firstVisibleItemScrollOffset == 0
        if (isFreshAlbum) {
            listStateCache.remove(state.destinationKey)
            headerOffsetCache.remove(state.destinationKey)
            headerTransition.pendingHeaderGlide = null
        } else if (headerTransition.lastShowBrowseModeBar && state.showBrowseModeBar && collapsibleRangePx > 0f) {
            val targetState = headerOffsetCache[state.destinationKey]
            val targetOffset = targetState?.floatValue ?: 0f
            if (kotlin.math.abs(outgoingOffset - targetOffset) > 1f) {
                targetState?.floatValue = outgoingOffset
                headerTransition.pendingHeaderGlide = HeaderHeightGlide(
                    destinationKey = state.destinationKey,
                    fromOffset = outgoingOffset,
                    toOffset = targetOffset,
                )
            } else {
                headerTransition.pendingHeaderGlide = null
            }
        } else {
            headerTransition.pendingHeaderGlide = null
        }
        headerTransition.lastDestinationKey = state.destinationKey
        headerTransition.lastShowBrowseModeBar = state.showBrowseModeBar
    }

    val currentScrollAnchor: () -> ScrollAnchor = remember(listStateCache) {
        {
            val currentList = listStateCache[latestDestinationKey]
            ScrollAnchor(
                firstVisibleItemIndex = currentList?.firstVisibleItemIndex ?: 0,
                firstVisibleItemScrollOffset = currentList?.firstVisibleItemScrollOffset ?: 0,
            )
        }
    }

    BackHandler(enabled = state.isSelectionMode || state.canNavigateUp) {
        if (state.isSelectionMode) {
            onClearSelection()
        } else {
            onNavigateUp(currentScrollAnchor())
        }
    }

    // Entire page (header + chips + list) lives inside AnimatedContent so each level
    // carries its own opaque background, header height, and scroll state with zero jump.
    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = state,
            contentKey = { it.destinationKey },
            transitionSpec = { NicheeMotion.browserPageTransition() },
            label = "browser_level_transition",
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) { pageState ->
            val pageListState = remember(pageState.destinationKey) {
                listStateCache.getOrPut(pageState.destinationKey) {
                    val anchor = pageState.pendingScrollAnchor
                    LazyListState(
                        firstVisibleItemIndex = anchor.firstVisibleItemIndex.coerceAtLeast(0),
                        firstVisibleItemScrollOffset = anchor.firstVisibleItemScrollOffset.coerceAtLeast(0),
                    )
                }
            }
            val activeListStateHolder = remember(pageState.destinationKey) {
                mutableStateOf(pageListState)
            }
            val pageHeaderOffsetState = remember(pageState.destinationKey) {
                val startOffset = headerTransition.pendingHeaderGlide
                    ?.takeIf { it.destinationKey == pageState.destinationKey }
                    ?.fromOffset
                    ?: 0f
                headerOffsetCache.getOrPut(pageState.destinationKey) { mutableFloatStateOf(startOffset) }
            }
            val userScrolledHeaderRef = remember(pageState.destinationKey) { mutableStateOf(false) }
            val initialSortGeneration = remember(pageState.destinationKey) { pageState.sortGeneration }
            val currentSortGeneration = pageState.sortGeneration

            // Smoothly glide header height when switching between expanded and collapsed Browse Mode roots.
            LaunchedEffect(pageState.destinationKey) {
                val glide = headerTransition.pendingHeaderGlide
                if (glide != null && glide.destinationKey == pageState.destinationKey) {
                    headerTransition.pendingHeaderGlide = null
                    userScrolledHeaderRef.value = false
                    androidx.compose.animation.core.animate(
                        initialValue = glide.fromOffset,
                        targetValue = glide.toOffset,
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
                    ) { value, _ ->
                        if (!userScrolledHeaderRef.value) {
                            pageHeaderOffsetState.floatValue = value
                        }
                    }
                }
            }

            // Evict transient album-detail caches once their exit animation finishes, and bound
            // long-session folder/category scroll caches to 24 entries so memory never grows unbounded (H-04).
            DisposableEffect(pageState.destinationKey) {
                onDispose {
                    val key = pageState.destinationKey
                    if (key != latestDestinationKey && (key.startsWith("album:") || key.startsWith("cat_album:"))) {
                        listStateCache.remove(key)
                        headerOffsetCache.remove(key)
                    }
                    while (listStateCache.size > MAX_SCROLL_CACHE_ENTRIES) {
                        val oldestKey = listStateCache.keys.firstOrNull { it != latestDestinationKey } ?: break
                        listStateCache.remove(oldestKey)
                        headerOffsetCache.remove(oldestKey)
                    }
                }
            }

            // Smoothly expand header when Sort by changes on this page.
            LaunchedEffect(pageState.destinationKey, currentSortGeneration) {
                if (currentSortGeneration != initialSortGeneration && pageHeaderOffsetState.floatValue != 0f) {
                    androidx.compose.animation.core.animate(
                        initialValue = pageHeaderOffsetState.floatValue,
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                    ) { value, _ ->
                        pageHeaderOffsetState.floatValue = value
                    }
                }
            }

            // Smooth scroll-to-top + header expand on rapid double-tap of active browse mode chip or Library tab.
            LaunchedEffect(pageState.destinationKey, effectiveScrollToTopNonce) {
                if (effectiveScrollToTopNonce == lastHandledScrollNonce) return@LaunchedEffect
                if (pageState.destinationKey != latestDestinationKey) return@LaunchedEffect
                lastHandledScrollNonce = effectiveScrollToTopNonce
                val list = activeListStateHolder.value
                val needsListScroll = list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0
                val needsHeaderExpand = pageHeaderOffsetState.floatValue != 0f
                if (!needsListScroll && !needsHeaderExpand) return@LaunchedEffect
                if (needsHeaderExpand) {
                    launch {
                        androidx.compose.animation.core.animate(
                            initialValue = pageHeaderOffsetState.floatValue,
                            targetValue = 0f,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                        ) { value, _ ->
                            pageHeaderOffsetState.floatValue = value
                        }
                    }
                }
                if (needsListScroll) {
                    if (list.firstVisibleItemIndex > SCROLL_TO_TOP_PREJUMP_INDEX) {
                        list.scrollToItem(SCROLL_TO_TOP_PREJUMP_INDEX)
                    }
                    list.animateScrollToItem(0)
                }
            }
            val pageNestedScroll = remember(activeListStateHolder, pageHeaderOffsetState, collapsibleRangePx) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        val currentList = activeListStateHolder.value
                        val dy = available.y
                        val current = pageHeaderOffsetState.floatValue
                        if (dy < 0f &&
                            current > -collapsibleRangePx &&
                            (currentList.canScrollForward || currentList.canScrollBackward)
                        ) {
                            userScrolledHeaderRef.value = true
                            val next = (current + dy).coerceIn(-collapsibleRangePx, 0f)
                            pageHeaderOffsetState.floatValue = next
                            return Offset(0f, next - current)
                        }
                        if (dy > 0f &&
                            current < 0f &&
                            currentList.firstVisibleItemIndex == 0 &&
                            currentList.firstVisibleItemScrollOffset == 0
                        ) {
                            userScrolledHeaderRef.value = true
                            val next = (current + dy).coerceIn(-collapsibleRangePx, 0f)
                            pageHeaderOffsetState.floatValue = next
                            return Offset(0f, next - current)
                        }
                        return Offset.Zero
                    }

                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                        val dy = available.y
                        val current = pageHeaderOffsetState.floatValue
                        if (dy > 0f && current < 0f) {
                            userScrolledHeaderRef.value = true
                            val next = (current + dy).coerceIn(-collapsibleRangePx, 0f)
                            pageHeaderOffsetState.floatValue = next
                            return Offset(0f, next - current)
                        }
                        return Offset.Zero
                    }
                }
            }
            val pageCollapseFractionProvider: () -> Float = {
                if (collapsibleRangePx > 0f) {
                    (-pageHeaderOffsetState.floatValue / collapsibleRangePx).coerceIn(0f, 1f)
                } else {
                    0f
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .nestedScroll(pageNestedScroll),
            ) {
                BrowserHeader(
                    state = pageState,
                    collapseFractionProvider = pageCollapseFractionProvider,
                    compactLandscape = isCompactHeight,
                    onNavigateUp = { onNavigateUp(currentScrollAnchor()) },
                    onShuffleAll = onShuffleAll,
                    onPlayAll = onPlayAll,
                    onToggleSelect = onToggleSelectMode,
                    onPlaySelected = onPlaySelected,
                    onClearSelection = onClearSelection,
                    onOpenSort = { showSortDialog = true },
                    onAddSelectedToPlaylist = {
                        onResolveSelectedTracksAsync { picked ->
                            if (picked.isNotEmpty()) {
                                tracksPendingPlaylistAdd = picked
                            }
                        }
                    },
                    onRemoveSelectedFromPlaylist = onRemoveSelectedPlaylistEntries,
                )

                if (pageState.showBrowseModeBar) {
                    LibraryBrowseModeStrip(
                        selectedMode = pageState.browseMode,
                        listState = browseModeStripState,
                        onSelectMode = onSelectBrowseMode,
                        onDoubleTapSelectedMode = { chipScrollToTopNonce++ },
                        compact = isCompactHeight,
                    )
                }

                if (pageState.scanProgress.isScanning) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(
                            R.string.scanning_progress,
                            pageState.scanProgress.scannedCount,
                            pageState.scanProgress.totalCount,
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }

                val isCustomEmptyScreen = pageState.screenMode == BrowserScreenMode.PLAYLISTS ||
                    pageState.screenMode == BrowserScreenMode.PLAYLIST_DETAIL ||
                    pageState.screenMode == BrowserScreenMode.FAVORITES ||
                    pageState.screenMode == BrowserScreenMode.HISTORY
                if (!isCustomEmptyScreen && pageState.trackCount == 0 && !pageState.scanProgress.isScanning) {
                    EmptyStateMessage(text = stringResource(R.string.library_empty, pageState.title))
                } else {
                    AnimatedContent(
                        targetState = pageState,
                        contentKey = { it.sortGeneration },
                        transitionSpec = {
                            (
                                fadeIn(animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing)) +
                                    slideInVertically(
                                        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                                        initialOffsetY = { (it / 22).coerceAtMost(48) },
                                    )
                                ) togetherWith
                                (
                                    fadeOut(animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing)) +
                                        slideOutVertically(
                                            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                                            targetOffsetY = { -(it / 28).coerceAtMost(32) },
                                        )
                                    )
                        },
                        label = "library_sort_transition",
                        modifier = Modifier.fillMaxSize(),
                    ) { sortedPageState ->
                        val activeListState = remember(sortedPageState.destinationKey, sortedPageState.sortGeneration) {
                            if (sortedPageState.sortGeneration == initialSortGeneration) {
                                pageListState
                            } else {
                                LazyListState(0, 0)
                            }
                        }
                        val playableIndexByEntryId = remember(sortedPageState.activePlaylist) {
                            val itemsList = sortedPageState.activePlaylist?.items.orEmpty()
                            buildMap<Long, Int>(itemsList.size) {
                                var idx = 0
                                for (entry in itemsList) {
                                    if (!entry.isMissing) {
                                        put(entry.entryId, idx++)
                                    }
                                }
                            }
                        }
                        SideEffect {
                            if (sortedPageState.sortGeneration == currentSortGeneration) {
                                listStateCache[sortedPageState.destinationKey] = activeListState
                                activeListStateHolder.value = activeListState
                            }
                        }
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val rowGridColumns = when {
                                maxWidth >= 1100.dp -> 3
                                maxWidth >= 680.dp -> 2
                                else -> 1
                            }
                            val useAlbumGridCards = maxWidth >= 600.dp
                            val albumCardColumns = when {
                                maxWidth >= 1200.dp -> 6
                                maxWidth >= 960.dp -> 5
                                maxWidth >= 720.dp -> 4
                                else -> 3
                            }
                            val allTracksColumns = if (maxWidth >= 1040.dp) 2 else 1
                            val constrainLinearTracks = maxWidth >= 900.dp
                            // Remap off-Main precomputed A-Z index to current column count in O(27)
                            // (zero 20k-item title mapping or Unicode Normalizer work on the UI thread).
                            val alphabetIndex = remember(
                                sortedPageState.destinationKey,
                                sortedPageState.baseAlphabetIndex,
                                sortedPageState.flatTracks.size,
                                sortedPageState.albums.size,
                                sortedPageState.categoryGroups.size,
                                allTracksColumns,
                                albumCardColumns,
                                useAlbumGridCards,
                                rowGridColumns,
                            ) {
                                val base = sortedPageState.baseAlphabetIndex
                                if (base.sections.size < 2) {
                                    AlphabetIndex(emptyList())
                                } else {
                                    val (itemCount, cols) = when (sortedPageState.destinationKey) {
                                        "cat:ALL_TRACKS" -> sortedPageState.flatTracks.size to allTracksColumns
                                        "cat:ALBUMS" ->
                                            sortedPageState.albums.size to (
                                                if (useAlbumGridCards) albumCardColumns else 1
                                                )
                                        "cat:ARTISTS" -> sortedPageState.categoryGroups.size to rowGridColumns
                                        else -> 0 to 1
                                    }
                                    val rowCount = (itemCount + cols - 1) / cols.coerceAtLeast(1)
                                    if (rowCount >= AlphabetIndexBuilder.MIN_ROWS_FOR_FAST_SCROLLER) {
                                        base.forColumns(cols)
                                    } else {
                                        AlphabetIndex(emptyList())
                                    }
                                }
                            }
                            val showFastScroller = alphabetIndex.sections.size >= 2
                            LazyColumn(
                                state = activeListState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    top = 6.dp,
                                    bottom = 24.dp,
                                    end = if (showFastScroller) 22.dp else 0.dp,
                                ),
                            ) {
                                when (sortedPageState.screenMode) {
                                    BrowserScreenMode.TREE -> {
                                        val tree = sortedPageState.treeContent
                                        responsiveGridItems(
                                            items = tree?.subfolders.orEmpty(),
                                            columns = rowGridColumns,
                                            rowKeyPrefix = "folder_row",
                                            itemKey = { it.path },
                                        ) { folder ->
                                            val itemKey = "folder:${folder.path}"
                                            FolderRow(
                                                folder = folder,
                                                isSelectionMode = sortedPageState.isSelectionMode,
                                                isSelected = itemKey in sortedPageState.selectedKeys,
                                                onClick = {
                                                    if (sortedPageState.isSelectionMode) {
                                                        onToggleSelectKey(itemKey)
                                                    } else {
                                                        onOpenFolder(folder.path, currentScrollAnchor())
                                                    }
                                                },
                                                onLongClick = {
                                                    if (!sortedPageState.isSelectionMode) {
                                                        folderMenuTarget = folder
                                                    }
                                                },
                                            )
                                        }
                                        trackListItems(
                                            tracks = tree?.directTracks.orEmpty(),
                                            activeTrackId = activeTrackId,
                                            isPlaying = isPlaying,
                                            favoriteStableKeys = sortedPageState.favoriteStableKeys,
                                            isSelectionMode = sortedPageState.isSelectionMode,
                                            selectedKeys = sortedPageState.selectedKeys,
                                            onToggleSelectKey = onToggleSelectKey,
                                            onPlayTracks = onPlayTracks,
                                            onEditTrack = { trackMenuTarget = it to null },
                                            constrainWidth = constrainLinearTracks,
                                        )
                                    }

                                    BrowserScreenMode.GROUPED_ALBUMS -> {
                                        if (useAlbumGridCards) {
                                            responsiveGridItems(
                                                items = sortedPageState.albums,
                                                columns = albumCardColumns,
                                                rowKeyPrefix = "album_card",
                                                itemKey = { it.id },
                                                horizontalPadding = 12.dp,
                                                columnSpacing = 6.dp,
                                                rowBottomPadding = 8.dp,
                                            ) { album ->
                                                val itemKey = "album:${album.id}"
                                                AlbumGridCard(
                                                    album = album,
                                                    isSelectionMode = sortedPageState.isSelectionMode,
                                                    isSelected = itemKey in sortedPageState.selectedKeys,
                                                    onClick = {
                                                        if (sortedPageState.isSelectionMode) {
                                                            onToggleSelectKey(itemKey)
                                                        } else {
                                                            onOpenAlbum(album, currentScrollAnchor())
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (!sortedPageState.isSelectionMode) {
                                                            albumMenuTarget = album
                                                        }
                                                    },
                                                )
                                            }
                                        } else {
                                            responsiveGridItems(
                                                items = sortedPageState.albums,
                                                columns = 1,
                                                rowKeyPrefix = "album_row",
                                                itemKey = { it.id },
                                            ) { album ->
                                                val itemKey = "album:${album.id}"
                                                AlbumRow(
                                                    album = album,
                                                    isSelectionMode = sortedPageState.isSelectionMode,
                                                    isSelected = itemKey in sortedPageState.selectedKeys,
                                                    onClick = {
                                                        if (sortedPageState.isSelectionMode) {
                                                            onToggleSelectKey(itemKey)
                                                        } else {
                                                            onOpenAlbum(album, currentScrollAnchor())
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (!sortedPageState.isSelectionMode) {
                                                            albumMenuTarget = album
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }

                                    BrowserScreenMode.ALBUM_DETAIL -> {
                                        trackListItems(
                                            tracks = sortedPageState.activeAlbum?.tracks.orEmpty(),
                                            activeTrackId = activeTrackId,
                                            isPlaying = isPlaying,
                                            favoriteStableKeys = sortedPageState.favoriteStableKeys,
                                            isSelectionMode = sortedPageState.isSelectionMode,
                                            selectedKeys = sortedPageState.selectedKeys,
                                            onToggleSelectKey = onToggleSelectKey,
                                            onPlayTracks = onPlayTracks,
                                            onEditTrack = { trackMenuTarget = it to null },
                                            constrainWidth = constrainLinearTracks,
                                        )
                                    }

                                    BrowserScreenMode.ALL_TRACKS -> {
                                        trackListItems(
                                            tracks = sortedPageState.flatTracks,
                                            activeTrackId = activeTrackId,
                                            isPlaying = isPlaying,
                                            favoriteStableKeys = sortedPageState.favoriteStableKeys,
                                            isSelectionMode = sortedPageState.isSelectionMode,
                                            selectedKeys = sortedPageState.selectedKeys,
                                            onToggleSelectKey = onToggleSelectKey,
                                            onPlayTracks = onPlayTracks,
                                            onEditTrack = { trackMenuTarget = it to null },
                                            columns = allTracksColumns,
                                        )
                                    }

                                    BrowserScreenMode.FAVORITES -> {
                                        val favoriteTracks = sortedPageState.flatTracks
                                        if (favoriteTracks.isEmpty()) {
                                            item(key = "favorites_empty", contentType = "empty") {
                                                EmptyStateMessage(text = stringResource(R.string.favorites_empty_hint))
                                            }
                                        } else {
                                            trackListItems(
                                                tracks = favoriteTracks,
                                                activeTrackId = activeTrackId,
                                                isPlaying = isPlaying,
                                                favoriteStableKeys = sortedPageState.favoriteStableKeys,
                                                isSelectionMode = sortedPageState.isSelectionMode,
                                                selectedKeys = sortedPageState.selectedKeys,
                                                onToggleSelectKey = onToggleSelectKey,
                                                onPlayTracks = onPlayTracks,
                                                onEditTrack = { trackMenuTarget = it to null },
                                                constrainWidth = constrainLinearTracks,
                                            )
                                        }
                                    }

                                    BrowserScreenMode.CATEGORY_GROUPS -> {
                                        responsiveGridItems(
                                            items = sortedPageState.categoryGroups,
                                            columns = rowGridColumns,
                                            rowKeyPrefix = "group_row",
                                            itemKey = { it.id },
                                        ) { group ->
                                            val itemKey = "group:${group.id}"
                                            CategoryGroupRow(
                                                group = group,
                                                isSelectionMode = sortedPageState.isSelectionMode,
                                                isSelected = itemKey in sortedPageState.selectedKeys,
                                                onClick = {
                                                    if (sortedPageState.isSelectionMode) {
                                                        onToggleSelectKey(itemKey)
                                                    } else {
                                                        onOpenCategoryGroup(group, currentScrollAnchor())
                                                    }
                                                },
                                            )
                                        }
                                    }

                                    BrowserScreenMode.PLAYLISTS -> {
                                        item(key = "playlist_actions", contentType = "playlist_actions") {
                                            PlaylistActionBar(
                                                onCreatePlaylist = { showCreatePlaylistDialog = true },
                                                onImportM3u = {
                                                    m3uPickerLauncher.launch(
                                                        arrayOf(
                                                            "audio/x-mpegurl",
                                                            "application/vnd.apple.mpegurl",
                                                            "audio/mpegurl",
                                                            "text/plain",
                                                            "*/*",
                                                        ),
                                                    )
                                                },
                                            )
                                        }
                                        if (sortedPageState.playlists.isEmpty()) {
                                            item(key = "playlist_empty", contentType = "empty") {
                                                EmptyStateMessage(text = stringResource(R.string.playlist_empty_hint))
                                            }
                                        } else {
                                            responsiveGridItems(
                                                items = sortedPageState.playlists,
                                                columns = rowGridColumns,
                                                rowKeyPrefix = "playlist_row",
                                                itemKey = { "pl_${it.id}" },
                                            ) { playlist ->
                                                val itemKey = "playlist:${playlist.id}"
                                                PlaylistRow(
                                                    playlist = playlist,
                                                    isSelectionMode = sortedPageState.isSelectionMode,
                                                    isSelected = itemKey in sortedPageState.selectedKeys,
                                                    onClick = {
                                                        if (sortedPageState.isSelectionMode) {
                                                            onToggleSelectKey(itemKey)
                                                        } else {
                                                            onOpenPlaylist(playlist.id, currentScrollAnchor())
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (!sortedPageState.isSelectionMode) {
                                                            playlistMenuTarget = playlist
                                                        }
                                                    },
                                                )
                                            }
                                        }
                                    }

                                    BrowserScreenMode.PLAYLIST_DETAIL -> {
                                        val playlist = sortedPageState.activePlaylist
                                        val itemsList = playlist?.items.orEmpty()
                                        val playableTracks = playlist?.availableTracks.orEmpty()
                                        if (itemsList.isEmpty()) {
                                            item(key = "playlist_detail_empty", contentType = "empty") {
                                                EmptyStateMessage(
                                                    text = stringResource(R.string.playlist_detail_empty_hint),
                                                )
                                            }
                                        } else {
                                            items(
                                                items = itemsList,
                                                key = { "pitem_${it.entryId}" },
                                                contentType = { if (it.isMissing) "missing_track" else "track" },
                                            ) { item ->
                                                val selKey = "pitem:${item.entryId}"
                                                val track = item.track
                                                Box(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Box(
                                                        modifier = if (constrainLinearTracks) {
                                                            Modifier
                                                                .widthIn(max = 880.dp)
                                                                .fillMaxWidth()
                                                        } else {
                                                            Modifier.fillMaxWidth()
                                                        },
                                                    ) {
                                                        if (track == null) {
                                                            MissingPlaylistTrackRow(
                                                                item = item,
                                                                isSelectionMode = sortedPageState.isSelectionMode,
                                                                isSelected = selKey in sortedPageState.selectedKeys,
                                                                onToggleSelect = { onToggleSelectKey(selKey) },
                                                                onRemove = {
                                                                    if (playlist != null) {
                                                                        onRemovePlaylistTrack(playlist.id, item.entryId)
                                                                    }
                                                                },
                                                            )
                                                        } else {
                                                            val isCurrent = track.id == activeTrackId
                                                            TrackRow(
                                                                track = track,
                                                                isCurrent = isCurrent,
                                                                isPlaying = isCurrent && isPlaying,
                                                                isFavorite = track.stableKey in
                                                                    sortedPageState.favoriteStableKeys,
                                                                isSelectionMode = sortedPageState.isSelectionMode,
                                                                isSelected = selKey in sortedPageState.selectedKeys,
                                                                onClick = {
                                                                    if (sortedPageState.isSelectionMode) {
                                                                        onToggleSelectKey(selKey)
                                                                    } else {
                                                                        val playIdx =
                                                                            playableIndexByEntryId[item.entryId] ?: 0
                                                                        if (playlist != null) {
                                                                            onPlayPlaylistTracks(
                                                                                playlist.id,
                                                                                playableTracks,
                                                                                playIdx,
                                                                            )
                                                                        } else {
                                                                            onPlayTracks(playableTracks, playIdx, false)
                                                                        }
                                                                    }
                                                                },
                                                                onLongClick = {
                                                                    if (!sortedPageState.isSelectionMode) {
                                                                        trackMenuTarget = track to item.entryId
                                                                    }
                                                                },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    BrowserScreenMode.HISTORY -> {
                                        item(key = "history_header_panel", contentType = "history_header") {
                                            HistoryHeaderPanel(
                                                stats = sortedPageState.historyStats,
                                                activeTab = sortedPageState.activeHistoryTab,
                                                onSelectTab = onSelectHistoryTab,
                                                onRequestClearHistory = { showClearHistoryDialog = true },
                                                liveListeningSessionFlow = liveListeningSessionFlow,
                                                inFlightListeningDeltaFlow = inFlightListeningDeltaFlow,
                                            )
                                        }
                                        val historyTracks = sortedPageState.flatTracks
                                        if (historyTracks.isEmpty()) {
                                            val emptyRes = when (sortedPageState.activeHistoryTab) {
                                                HistoryTab.RECENTLY_PLAYED -> R.string.history_empty_recently_played
                                                HistoryTab.MOST_PLAYED -> R.string.history_empty_most_played
                                                HistoryTab.RECENTLY_ADDED -> R.string.history_empty_recently_added
                                            }
                                            item(
                                                key = "history_empty_${sortedPageState.activeHistoryTab.name}",
                                                contentType = "empty",
                                            ) {
                                                EmptyStateMessage(text = stringResource(emptyRes))
                                            }
                                        } else if (sortedPageState.activeHistoryTab == HistoryTab.MOST_PLAYED) {
                                            val entries = sortedPageState.historyEntries
                                            itemsIndexed(
                                                items = entries,
                                                key = { _, entry -> "hist_most:${entry.track.id}" },
                                                contentType = { _, _ -> "track_row" },
                                            ) { index, entry ->
                                                val track = entry.track
                                                val itemKey = "track:${track.id}"
                                                val isCurrent = track.id == activeTrackId
                                                Box(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Box(
                                                        modifier = if (constrainLinearTracks) {
                                                            Modifier
                                                                .widthIn(max = 880.dp)
                                                                .fillMaxWidth()
                                                        } else {
                                                            Modifier.fillMaxWidth()
                                                        },
                                                    ) {
                                                        TrackRow(
                                                            track = track,
                                                            isCurrent = isCurrent,
                                                            isPlaying = isCurrent && isPlaying,
                                                            isFavorite = track.stableKey in
                                                                sortedPageState.favoriteStableKeys,
                                                            isSelectionMode = sortedPageState.isSelectionMode,
                                                            isSelected = itemKey in sortedPageState.selectedKeys,
                                                            trailingBadge = stringResource(
                                                                R.string.history_play_count_badge,
                                                                entry.playCount,
                                                            ),
                                                            onClick = {
                                                                if (sortedPageState.isSelectionMode) {
                                                                    onToggleSelectKey(itemKey)
                                                                } else {
                                                                    onPlayTracks(historyTracks, index, false)
                                                                }
                                                            },
                                                            onLongClick = {
                                                                if (!sortedPageState.isSelectionMode) {
                                                                    trackMenuTarget = track to null
                                                                }
                                                            },
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            trackListItems(
                                                tracks = historyTracks,
                                                activeTrackId = activeTrackId,
                                                isPlaying = isPlaying,
                                                favoriteStableKeys = sortedPageState.favoriteStableKeys,
                                                isSelectionMode = sortedPageState.isSelectionMode,
                                                selectedKeys = sortedPageState.selectedKeys,
                                                onToggleSelectKey = onToggleSelectKey,
                                                onPlayTracks = onPlayTracks,
                                                onEditTrack = { trackMenuTarget = it to null },
                                                constrainWidth = constrainLinearTracks,
                                            )
                                        }
                                    }
                                }
                            }
                            if (showFastScroller) {
                                AlphabetFastScroller(
                                    index = alphabetIndex,
                                    listState = activeListState,
                                    modifier = Modifier.align(Alignment.CenterEnd),
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = playlistFeedbackMessage != null,
            enter = fadeIn(tween(180)) + slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            val message = playlistFeedbackMessage.orEmpty()
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                shadowElevation = 6.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    val targetFolderMenu = folderMenuTarget
    if (targetFolderMenu != null) {
        FolderActionsDialog(
            folder = targetFolderMenu,
            onPlayNextClick = {
                folderMenuTarget = null
                onResolveFolderTracksAsync(targetFolderMenu.path) { folderTracks ->
                    if (folderTracks.isNotEmpty()) {
                        onPlayNext(folderTracks)
                        val msg = if (folderTracks.size == 1) {
                            resources.getString(R.string.queue_feedback_play_next_single, folderTracks[0].title)
                        } else {
                            resources.getString(R.string.queue_feedback_play_next_multiple, folderTracks.size)
                        }
                        showPlaylistFeedback(msg)
                    }
                }
            },
            onAddToQueueClick = {
                folderMenuTarget = null
                onResolveFolderTracksAsync(targetFolderMenu.path) { folderTracks ->
                    if (folderTracks.isNotEmpty()) {
                        onAddToQueue(folderTracks)
                        val msg = if (folderTracks.size == 1) {
                            resources.getString(R.string.queue_feedback_added_single, folderTracks[0].title)
                        } else {
                            resources.getString(R.string.queue_feedback_added_multiple, folderTracks.size)
                        }
                        showPlaylistFeedback(msg)
                    }
                }
            },
            onAddToPlaylistClick = {
                folderMenuTarget = null
                onResolveFolderTracksAsync(targetFolderMenu.path) { folderTracks ->
                    if (folderTracks.isNotEmpty()) {
                        tracksPendingPlaylistAdd = folderTracks
                    }
                }
            },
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

    if (showSortDialog) {
        SortModeDialog(
            currentMode = state.sortMode,
            screenMode = state.screenMode,
            onSelectMode = { mode ->
                onSelectSortMode(mode)
                showSortDialog = false
            },
            onDismiss = { showSortDialog = false },
        )
    }

    val targetAlbumMenu = albumMenuTarget
    if (targetAlbumMenu != null) {
        AlbumActionsDialog(
            album = targetAlbumMenu,
            onPlayNext = {
                albumMenuTarget = null
                val albumTracks = targetAlbumMenu.tracks
                if (albumTracks.isNotEmpty()) {
                    onPlayNext(albumTracks)
                    val msg = if (albumTracks.size == 1) {
                        resources.getString(R.string.queue_feedback_play_next_single, albumTracks[0].title)
                    } else {
                        resources.getString(R.string.queue_feedback_play_next_multiple, albumTracks.size)
                    }
                    showPlaylistFeedback(msg)
                }
            },
            onAddToQueue = {
                albumMenuTarget = null
                val albumTracks = targetAlbumMenu.tracks
                if (albumTracks.isNotEmpty()) {
                    onAddToQueue(albumTracks)
                    val msg = if (albumTracks.size == 1) {
                        resources.getString(R.string.queue_feedback_added_single, albumTracks[0].title)
                    } else {
                        resources.getString(R.string.queue_feedback_added_multiple, albumTracks.size)
                    }
                    showPlaylistFeedback(msg)
                }
            },
            onAddToPlaylist = {
                albumMenuTarget = null
                tracksPendingPlaylistAdd = targetAlbumMenu.tracks
            },
            onEditInfo = {
                albumMenuTarget = null
                editAlbumTarget = targetAlbumMenu
            },
            onDismiss = { albumMenuTarget = null },
        )
    }

    val targetTrackMenu = trackMenuTarget
    if (targetTrackMenu != null) {
        val (menuTrack, playlistEntryId) = targetTrackMenu
        val activePlaylistId = state.activePlaylist?.id
        val isTrackFavorite = menuTrack.stableKey in state.favoriteStableKeys
        TrackActionsDialog(
            track = menuTrack,
            isFavorite = isTrackFavorite,
            showRemoveFromPlaylist = playlistEntryId != null && activePlaylistId != null,
            onPlayNext = {
                trackMenuTarget = null
                onPlayNext(listOf(menuTrack))
                showPlaylistFeedback(
                    resources.getString(R.string.queue_feedback_play_next_single, menuTrack.title),
                )
            },
            onAddToQueue = {
                trackMenuTarget = null
                onAddToQueue(listOf(menuTrack))
                showPlaylistFeedback(
                    resources.getString(R.string.queue_feedback_added_single, menuTrack.title),
                )
            },
            onToggleFavorite = {
                trackMenuTarget = null
                onToggleFavorite(menuTrack.stableKey)
                showPlaylistFeedback(
                    resources.getString(
                        if (isTrackFavorite) R.string.favorite_removed_feedback else R.string.favorite_added_feedback,
                    ),
                )
            },
            onAddToPlaylist = {
                trackMenuTarget = null
                tracksPendingPlaylistAdd = listOf(menuTrack)
            },
            onEditInfo = {
                trackMenuTarget = null
                editTrackTarget = menuTrack
            },
            onRemoveFromPlaylist = if (playlistEntryId != null && activePlaylistId != null) {
                {
                    trackMenuTarget = null
                    onRemovePlaylistTrack(activePlaylistId, playlistEntryId)
                }
            } else {
                null
            },
            onDismiss = { trackMenuTarget = null },
        )
    }

    if (showCreatePlaylistDialog) {
        CreateOrRenamePlaylistDialog(
            initialName = "",
            isRename = false,
            onConfirm = { newName -> onCreatePlaylist(newName, emptyList()) },
            onDismiss = { showCreatePlaylistDialog = false },
        )
    }

    val targetPlaylistMenu = playlistMenuTarget
    if (targetPlaylistMenu != null) {
        val playlistTracks = targetPlaylistMenu.availableTracks
        PlaylistActionsDialog(
            playlist = targetPlaylistMenu,
            onPlayNextClick = if (playlistTracks.isNotEmpty()) {
                {
                    playlistMenuTarget = null
                    onPlayNext(playlistTracks)
                    val msg = if (playlistTracks.size == 1) {
                        resources.getString(R.string.queue_feedback_play_next_single, playlistTracks[0].title)
                    } else {
                        resources.getString(R.string.queue_feedback_play_next_multiple, playlistTracks.size)
                    }
                    showPlaylistFeedback(msg)
                }
            } else {
                null
            },
            onAddToQueueClick = if (playlistTracks.isNotEmpty()) {
                {
                    playlistMenuTarget = null
                    onAddToQueue(playlistTracks)
                    val msg = if (playlistTracks.size == 1) {
                        resources.getString(R.string.queue_feedback_added_single, playlistTracks[0].title)
                    } else {
                        resources.getString(R.string.queue_feedback_added_multiple, playlistTracks.size)
                    }
                    showPlaylistFeedback(msg)
                }
            } else {
                null
            },
            onRenameClick = {
                playlistMenuTarget = null
                playlistRenameTarget = targetPlaylistMenu
            },
            onDeleteClick = {
                playlistMenuTarget = null
                playlistDeleteTarget = targetPlaylistMenu
            },
            onDismiss = { playlistMenuTarget = null },
        )
    }

    val targetPlaylistRename = playlistRenameTarget
    if (targetPlaylistRename != null) {
        CreateOrRenamePlaylistDialog(
            initialName = targetPlaylistRename.name,
            isRename = true,
            onConfirm = { newName -> onRenamePlaylist(targetPlaylistRename.id, newName) },
            onDismiss = { playlistRenameTarget = null },
        )
    }

    val targetPlaylistDelete = playlistDeleteTarget
    if (targetPlaylistDelete != null) {
        AlertDialog(
            onDismissRequest = { playlistDeleteTarget = null },
            title = { Text(text = targetPlaylistDelete.name) },
            text = {
                Text(
                    text = stringResource(R.string.playlist_delete_confirm_body, targetPlaylistDelete.name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlaylist(targetPlaylistDelete.id)
                        playlistDeleteTarget = null
                    },
                ) {
                    Text(
                        text = stringResource(R.string.playlist_action_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistDeleteTarget = null }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val pendingTracksToAdd = tracksPendingPlaylistAdd
    if (pendingTracksToAdd != null) {
        AddToPlaylistDialog(
            playlists = state.playlists,
            onSelectPlaylist = { playlistId ->
                onAddTracksToPlaylist(playlistId, pendingTracksToAdd)
                if (state.isSelectionMode) onClearSelection()
                val playlistName = state.playlists.firstOrNull { it.id == playlistId }?.name.orEmpty()
                if (playlistName.isNotBlank()) {
                    val msg = if (pendingTracksToAdd.size == 1) {
                        resources.getString(R.string.playlist_added_single, playlistName)
                    } else {
                        resources.getString(R.string.playlist_added_multiple, pendingTracksToAdd.size, playlistName)
                    }
                    showPlaylistFeedback(msg)
                }
            },
            onCreateNewWithTracks = { newName ->
                val cleanName = newName.trim()
                onCreatePlaylist(newName, pendingTracksToAdd)
                if (state.isSelectionMode) onClearSelection()
                if (cleanName.isNotBlank()) {
                    val msg = if (pendingTracksToAdd.size == 1) {
                        resources.getString(R.string.playlist_added_single, cleanName)
                    } else {
                        resources.getString(R.string.playlist_created_with_tracks, cleanName, pendingTracksToAdd.size)
                    }
                    showPlaylistFeedback(msg)
                }
            },
            onDismiss = { tracksPendingPlaylistAdd = null },
        )
    }

    if (showClearHistoryDialog) {
        ClearListeningHistoryDialog(
            onConfirm = {
                onClearListeningHistory()
                showClearHistoryDialog = false
            },
            onDismiss = { showClearHistoryDialog = false },
        )
    }

    val importOutcome = state.lastM3uImportOutcome
    if (importOutcome != null) {
        M3uImportResultDialog(
            outcome = importOutcome,
            onDismiss = onDismissM3uImportOutcome,
        )
    }
}

private fun <T> LazyListScope.responsiveGridItems(
    items: List<T>,
    columns: Int,
    rowKeyPrefix: String,
    itemKey: (T) -> String,
    horizontalPadding: Dp = 0.dp,
    columnSpacing: Dp = 0.dp,
    rowBottomPadding: Dp = 0.dp,
    itemContent: @Composable (T) -> Unit,
) {
    if (columns <= 1) {
        items(
            items = items,
            key = { "$rowKeyPrefix:${itemKey(it)}" },
            contentType = { rowKeyPrefix },
        ) { item ->
            itemContent(item)
        }
        return
    }
    val rowCount = (items.size + columns - 1) / columns
    items(
        count = rowCount,
        key = { rowIndex -> "$rowKeyPrefix:${itemKey(items[rowIndex * columns])}" },
        contentType = { "${rowKeyPrefix}_grid" },
    ) { rowIndex ->
        val start = rowIndex * columns
        val end = minOf(start + columns, items.size)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
                .padding(bottom = rowBottomPadding),
            horizontalArrangement = Arrangement.spacedBy(columnSpacing),
        ) {
            for (idx in start until end) {
                Box(modifier = Modifier.weight(1f)) {
                    itemContent(items[idx])
                }
            }
            repeat(columns - (end - start)) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

private fun LazyListScope.trackListItems(
    tracks: List<Track>,
    activeTrackId: Long?,
    isPlaying: Boolean,
    favoriteStableKeys: Set<String>,
    isSelectionMode: Boolean,
    selectedKeys: Set<String>,
    onToggleSelectKey: (String) -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onEditTrack: (Track) -> Unit,
    columns: Int = 1,
    constrainWidth: Boolean = false,
) {
    if (columns > 1) {
        val rowCount = (tracks.size + columns - 1) / columns
        items(
            count = rowCount,
            key = { rowIndex -> "track_grid:${tracks[rowIndex * columns].id}" },
            contentType = { "track_row_grid" },
        ) { rowIndex ->
            val start = rowIndex * columns
            val end = minOf(start + columns, tracks.size)
            Row(modifier = Modifier.fillMaxWidth()) {
                for (index in start until end) {
                    val track = tracks[index]
                    val itemKey = "track:${track.id}"
                    val isCurrent = track.id == activeTrackId
                    Box(modifier = Modifier.weight(1f)) {
                        TrackRow(
                            track = track,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isFavorite = track.stableKey in favoriteStableKeys,
                            isSelectionMode = isSelectionMode,
                            isSelected = itemKey in selectedKeys,
                            onClick = {
                                if (isSelectionMode) {
                                    onToggleSelectKey(itemKey)
                                } else {
                                    onPlayTracks(tracks, index, false)
                                }
                            },
                            onLongClick = {
                                if (!isSelectionMode) {
                                    onEditTrack(track)
                                }
                            },
                        )
                    }
                }
                repeat(columns - (end - start)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        return
    }
    itemsIndexed(
        items = tracks,
        key = { _, track -> "track:${track.id}" },
        contentType = { _, _ -> "track_row" },
    ) { index, track ->
        val itemKey = "track:${track.id}"
        val isCurrent = track.id == activeTrackId
        val rowContent: @Composable () -> Unit = {
            TrackRow(
                track = track,
                isCurrent = isCurrent,
                isPlaying = isCurrent && isPlaying,
                isFavorite = track.stableKey in favoriteStableKeys,
                isSelectionMode = isSelectionMode,
                isSelected = itemKey in selectedKeys,
                onClick = {
                    if (isSelectionMode) {
                        onToggleSelectKey(itemKey)
                    } else {
                        onPlayTracks(tracks, index, false)
                    }
                },
                onLongClick = {
                    if (!isSelectionMode) {
                        onEditTrack(track)
                    }
                },
            )
        }
        if (constrainWidth) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .widthIn(max = 880.dp)
                        .fillMaxWidth(),
                ) {
                    rowContent()
                }
            }
        } else {
            rowContent()
        }
    }
}

@Composable
private fun SortModeDialog(
    currentMode: LibrarySortMode,
    screenMode: BrowserScreenMode,
    onSelectMode: (LibrarySortMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = buildList {
        add(LibrarySortMode.DEFAULT to R.string.sort_default)
        add(LibrarySortMode.NAME_ASC to R.string.sort_name_asc)
        add(LibrarySortMode.NAME_DESC to R.string.sort_name_desc)
        if (screenMode != BrowserScreenMode.TREE && screenMode != BrowserScreenMode.PLAYLISTS) {
            add(LibrarySortMode.YEAR_DESC to R.string.sort_year_desc)
            add(LibrarySortMode.YEAR_ASC to R.string.sort_year_asc)
        }
        add(LibrarySortMode.DURATION_DESC to R.string.sort_duration_desc)
        if (screenMode == BrowserScreenMode.TREE ||
            screenMode == BrowserScreenMode.GROUPED_ALBUMS ||
            screenMode == BrowserScreenMode.CATEGORY_GROUPS ||
            screenMode == BrowserScreenMode.PLAYLISTS
        ) {
            add(LibrarySortMode.TRACK_COUNT_DESC to R.string.sort_track_count_desc)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.action_sort)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                options.forEach { (mode, labelRes) ->
                    val selected = mode == currentMode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelectMode(mode) },
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(labelRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onBackground
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun LibraryBrowseModeStrip(
    selectedMode: LibraryBrowseMode,
    listState: LazyListState,
    onSelectMode: (LibraryBrowseMode) -> Unit,
    onDoubleTapSelectedMode: () -> Unit = {},
    compact: Boolean = false,
) {
    val items = BROWSE_MODE_STRIP_ITEMS
    val doubleTapTracker = remember { DoubleTapTracker<LibraryBrowseMode>() }
    LazyRow(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 2.dp else 6.dp),
        contentPadding = PaddingValues(horizontal = if (compact) 12.dp else 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items, key = { it.first.name }, contentType = { "browse_chip" }) { (mode, labelRes) ->
            val isSelected = selectedMode == mode
            FilterChip(
                selected = isSelected,
                onClick = {
                    if (isSelected) {
                        if (doubleTapTracker.registerTap(mode)) {
                            onDoubleTapSelectedMode()
                        }
                    } else {
                        doubleTapTracker.reset()
                        onSelectMode(mode)
                    }
                },
                label = {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                colors = nicheeFilterChipColors(),
                border = nicheeFilterChipBorder(selected = isSelected),
            )
        }
    }
}

private data class HeaderHeightGlide(val destinationKey: String, val fromOffset: Float, val toOffset: Float)

private const val SCROLL_TO_TOP_PREJUMP_INDEX = 18

private val BROWSE_MODE_STRIP_ITEMS = listOf(
    LibraryBrowseMode.FOLDERS to R.string.browse_mode_folders,
    LibraryBrowseMode.FAVORITES to R.string.browse_mode_favorites,
    LibraryBrowseMode.PLAYLISTS to R.string.browse_mode_playlists,
    LibraryBrowseMode.ALL_TRACKS to R.string.browse_mode_all_tracks,
    LibraryBrowseMode.ALBUMS to R.string.browse_mode_albums,
    LibraryBrowseMode.ARTISTS to R.string.browse_mode_artists,
    LibraryBrowseMode.GENRES to R.string.browse_mode_genres,
    LibraryBrowseMode.YEARS to R.string.browse_mode_years,
    LibraryBrowseMode.HISTORY to R.string.browse_mode_history,
)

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
            onToggleSelectMode = {},
            onToggleSelectKey = {},
            onPlaySelected = {},
            onClearSelection = {},
        )
    }
}

private class HeaderTransitionTracker(
    var lastDestinationKey: String,
    var lastShowBrowseModeBar: Boolean,
    var pendingHeaderGlide: HeaderHeightGlide? = null,
)

private const val MAX_SCROLL_CACHE_ENTRIES = 24
