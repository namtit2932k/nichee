package com.namnh.nichee.feature.browser

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.albumCoverCacheKey
import com.namnh.nichee.data.db.FavoriteTrackEntity
import com.namnh.nichee.data.db.PlayHistoryEntity
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.data.scanner.PathNormalizer
import com.namnh.nichee.domain.AlphabetIndex
import com.namnh.nichee.domain.AlphabetIndexBuilder
import com.namnh.nichee.domain.BrowserDestination
import com.namnh.nichee.domain.FolderAlbumGrouper
import com.namnh.nichee.domain.HistoryTab
import com.namnh.nichee.domain.LibraryBrowseMode
import com.namnh.nichee.domain.LibraryCategoryBuilder
import com.namnh.nichee.domain.LibraryCategoryGroup
import com.namnh.nichee.domain.LibrarySortMode
import com.namnh.nichee.domain.LibrarySortScope
import com.namnh.nichee.domain.LibrarySorter
import com.namnh.nichee.domain.ListeningStatsAssembler
import com.namnh.nichee.domain.MetadataOverrideApplier
import com.namnh.nichee.domain.PlaylistSummary
import com.namnh.nichee.domain.ScrollAnchor

internal data class BrowserNavState(
    val rootFolder: String = LibraryPreferences.DEFAULT_ROOT_FOLDER,
    val backStack: List<BrowserDestination> = listOf(BrowserDestination.Folder(LibraryPreferences.DEFAULT_ROOT_FOLDER)),
    val scrollAnchors: Map<String, ScrollAnchor> = emptyMap(),
    val browseMode: LibraryBrowseMode = LibraryBrowseMode.FOLDERS,
    val activeCategoryGroupId: String? = null,
    val activeCategoryAlbumId: String? = null,
    val activePlaylistId: Long? = null,
    val activeHistoryTab: HistoryTab = HistoryTab.RECENTLY_PLAYED,
    val categoryScrollAnchors: Map<String, ScrollAnchor> = emptyMap(),
    val sortGeneration: Int = 0,
) {
    val currentDestination: BrowserDestination
        get() = backStack.last()

    val parentDestination: BrowserDestination?
        get() = if (backStack.size >= 2) backStack[backStack.size - 2] else null

    val canNavigateUp: Boolean
        get() = backStack.size > 1

    fun activeSortScope(): LibrarySortScope {
        val isAlbumDetail =
            (browseMode == LibraryBrowseMode.FOLDERS && currentDestination is BrowserDestination.AlbumDetail) ||
                (browseMode != LibraryBrowseMode.FOLDERS && activeCategoryAlbumId != null)
        return if (isAlbumDetail) {
            LibrarySortScope.ALBUM_DETAIL
        } else {
            LibrarySortScope.fromBrowseMode(browseMode)
        }
    }

    fun scrollAnchorFor(key: String): ScrollAnchor = scrollAnchors[key] ?: ScrollAnchor()

    fun resetForRoot(newRoot: String): BrowserNavState = copy(
        rootFolder = newRoot,
        backStack = listOf(BrowserDestination.Folder(newRoot)),
        scrollAnchors = emptyMap(),
        activeCategoryGroupId = null,
        activeCategoryAlbumId = null,
        activePlaylistId = null,
        categoryScrollAnchors = emptyMap(),
    )
}

/**
 * Pure-Kotlin state assembler extracted from [BrowserViewModel] (M15 H-01 / 5.5).
 * Deterministic and 100% JVM unit-testable with zero Android framework imports.
 */
internal object BrowserContentAssembler {

    fun computeContentState(
        tracks: List<Track>,
        rootFolder: String,
        groupSubfoldersAsAlbums: Boolean,
        nav: BrowserNavState,
        labels: BrowserLocalizedLabels,
        sortMode: LibrarySortMode,
        folderAliases: Map<String, String>,
        overriddenTrackIds: Set<Long>,
        playlists: List<PlaylistSummary>,
        historyRows: List<PlayHistoryEntity>,
        favoriteRows: List<FavoriteTrackEntity> = emptyList(),
    ): BrowserUiState {
        val looseTracksLabel = labels.looseTracks
        if (nav.browseMode != LibraryBrowseMode.FOLDERS) {
            return computeCategoryModeUiState(
                tracks = tracks,
                rootFolder = rootFolder,
                nav = nav,
                labels = labels,
                sortMode = sortMode,
                folderAliases = folderAliases,
                overriddenTrackIds = overriddenTrackIds,
                playlists = playlists,
                historyRows = historyRows,
                favoriteRows = favoriteRows,
            )
        }
        val destination = nav.currentDestination
        val parentLabel = when (val parent = nav.parentDestination) {
            is BrowserDestination.Folder -> folderDisplayName(parent.path, folderAliases)
            is BrowserDestination.AlbumDetail -> folderDisplayName(parent.parentFolderPath, folderAliases)
            null -> null
        }

        return when (destination) {
            is BrowserDestination.AlbumDetail -> {
                val grouped = FolderAlbumGrouper.groupAlbums(
                    currentFolder = destination.parentFolderPath,
                    tracks = tracks,
                    looseTracksLabel = looseTracksLabel,
                    overriddenTrackIds = overriddenTrackIds,
                )
                val rawAlbum = grouped.firstOrNull { it.id == destination.albumId }
                    ?: FolderAlbumGrouper.groupAlbums(rootFolder, tracks, looseTracksLabel, overriddenTrackIds)
                        .firstOrNull { it.id == destination.albumId }
                val album = rawAlbum?.copy(tracks = LibrarySorter.sortTracks(rawAlbum.tracks, sortMode))

                BrowserUiState(
                    destinationKey = destination.stateKey,
                    browseMode = LibraryBrowseMode.FOLDERS,
                    showBrowseModeBar = false,
                    screenMode = BrowserScreenMode.ALBUM_DETAIL,
                    title = album?.title ?: folderDisplayName(destination.albumId, folderAliases),
                    parentTitle = parentLabel ?: folderDisplayName(destination.parentFolderPath, folderAliases),
                    currentFolderPath = album?.folderPath ?: destination.parentFolderPath,
                    canNavigateUp = nav.canNavigateUp,
                    headerCoverUri = album?.coverTrackUri,
                    headerCoverCacheKey = album?.tracks?.firstOrNull()?.albumCoverCacheKey(),
                    trackCount = album?.trackCount ?: 0,
                    totalDurationMs = album?.totalDurationMs ?: 0L,
                    activeAlbum = album,
                    pendingScrollAnchor = nav.scrollAnchorFor(destination.stateKey),
                    folderAliases = folderAliases,
                    overriddenTrackIds = overriddenTrackIds,
                    sortMode = sortMode,
                    sortGeneration = nav.sortGeneration,
                )
            }

            is BrowserDestination.Folder -> {
                val isRoot = destination.path.equals(rootFolder, ignoreCase = true)
                val showAsTree = isRoot || !groupSubfoldersAsAlbums

                if (showAsTree) {
                    val rawTree = FolderAlbumGrouper.buildFolderTree(destination.path, tracks)
                    val renamedSubfolders = rawTree.subfolders.map { node ->
                        node.copy(name = folderDisplayName(node.path, folderAliases))
                    }
                    val tree = rawTree.copy(
                        subfolders = LibrarySorter.sortFolders(renamedSubfolders, sortMode),
                        directTracks = LibrarySorter.sortTracks(rawTree.directTracks, sortMode),
                    )
                    val coverFolder = tree.subfolders.firstOrNull { it.coverTrackUri != null }
                    val cover = coverFolder?.coverTrackUri
                        ?: tree.directTracks.firstOrNull()?.contentUri
                    val coverKey = if (coverFolder != null) {
                        coverFolder.coverCacheKey
                    } else {
                        tree.directTracks.firstOrNull()?.albumCoverCacheKey()
                    }
                    BrowserUiState(
                        destinationKey = destination.stateKey,
                        browseMode = LibraryBrowseMode.FOLDERS,
                        showBrowseModeBar = isRoot,
                        screenMode = BrowserScreenMode.TREE,
                        title = folderDisplayName(destination.path, folderAliases),
                        parentTitle = parentLabel,
                        currentFolderPath = destination.path,
                        canNavigateUp = nav.canNavigateUp,
                        headerCoverUri = cover,
                        headerCoverCacheKey = coverKey,
                        trackCount = tree.totalTrackCount,
                        totalDurationMs = tree.totalDurationMs,
                        treeContent = tree,
                        pendingScrollAnchor = nav.scrollAnchorFor(destination.stateKey),
                        folderAliases = folderAliases,
                        overriddenTrackIds = overriddenTrackIds,
                        sortMode = sortMode,
                        sortGeneration = nav.sortGeneration,
                    )
                } else {
                    val albums = LibrarySorter.sortAlbums(
                        FolderAlbumGrouper.groupAlbums(
                            currentFolder = destination.path,
                            tracks = tracks,
                            looseTracksLabel = looseTracksLabel,
                            overriddenTrackIds = overriddenTrackIds,
                        ),
                        sortMode,
                    )
                    val totalTracks = albums.sumOf { it.trackCount }
                    val totalDuration = albums.sumOf { it.totalDurationMs }
                    val coverAlbum = albums.firstOrNull { it.coverTrackUri != null }
                    BrowserUiState(
                        destinationKey = destination.stateKey,
                        browseMode = LibraryBrowseMode.FOLDERS,
                        showBrowseModeBar = isRoot,
                        screenMode = BrowserScreenMode.GROUPED_ALBUMS,
                        title = folderDisplayName(destination.path, folderAliases),
                        parentTitle = parentLabel,
                        currentFolderPath = destination.path,
                        canNavigateUp = nav.canNavigateUp,
                        headerCoverUri = coverAlbum?.coverTrackUri,
                        headerCoverCacheKey = coverAlbum?.tracks?.firstOrNull()?.albumCoverCacheKey(),
                        trackCount = totalTracks,
                        totalDurationMs = totalDuration,
                        albums = albums,
                        pendingScrollAnchor = nav.scrollAnchorFor(destination.stateKey),
                        folderAliases = folderAliases,
                        overriddenTrackIds = overriddenTrackIds,
                        sortMode = sortMode,
                        sortGeneration = nav.sortGeneration,
                    )
                }
            }
        }
    }

    /**
     * Resolves tracks inside [folderPaths] in album-grouped order while scanning [allTracks]
     * only ONCE (turns O(K * N) multi-folder selection into O(N) on 20k-track libraries).
     */
    fun resolveFolderTracksFast(
        folderPaths: List<String>,
        allTracks: List<Track>,
        looseTracksLabel: String,
        overriddenTrackIds: Set<Long>,
    ): List<Track> {
        if (folderPaths.isEmpty() || allTracks.isEmpty()) return emptyList()
        val normalizedFolders = folderPaths.map { PathNormalizer.normalizeRelativePath(it) }
        val buckets = Array(normalizedFolders.size) { ArrayList<Track>() }
        val folderMatchCache = HashMap<String, IntArray>(256)

        for (track in allTracks) {
            val matchedIndices = folderMatchCache.getOrPut(track.relativeFolderPath) {
                val normTrack = PathNormalizer.normalizeRelativePath(track.relativeFolderPath)
                val hits = ArrayList<Int>(1)
                for (i in normalizedFolders.indices) {
                    if (PathNormalizer.isUnderNormalizedRoot(normTrack, normalizedFolders[i])) {
                        hits.add(i)
                    }
                }
                hits.toIntArray()
            }
            for (idx in matchedIndices) {
                buckets[idx].add(track)
            }
        }

        val out = ArrayList<Track>()
        for (i in folderPaths.indices) {
            val subset = buckets[i]
            if (subset.isEmpty()) continue
            out.addAll(
                FolderAlbumGrouper.groupAlbums(
                    currentFolder = folderPaths[i],
                    tracks = subset,
                    looseTracksLabel = looseTracksLabel,
                    overriddenTrackIds = overriddenTrackIds,
                ).flatMap { it.tracks },
            )
        }
        return out
    }

    /**
     * Finds the album ID containing [track] by first narrowing to the track's own folder/parent
     * (fast O(album) path) before falling back to full root grouping for cross-folder merges.
     */
    fun findAlbumIdForTrack(
        track: Track,
        rootFolder: String,
        allTracks: List<Track>,
        looseTracksLabel: String,
        overriddenTrackIds: Set<Long>,
    ): String? {
        if (allTracks.isEmpty()) return null
        val normTrackFolder = PathNormalizer.normalizeRelativePath(track.relativeFolderPath)
        val parentFolder = normTrackFolder.substringBeforeLast('/', "")
        val narrowRoot = if (
            parentFolder.isNotEmpty() &&
            PathNormalizer.isUnderRoot(parentFolder, rootFolder)
        ) {
            parentFolder
        } else {
            normTrackFolder
        }
        val narrowSubset = allTracks.filter {
            PathNormalizer.isUnderNormalizedRoot(
                PathNormalizer.normalizeRelativePath(it.relativeFolderPath),
                narrowRoot,
            )
        }
        if (narrowSubset.isNotEmpty()) {
            val narrowMatch = FolderAlbumGrouper.groupAlbums(
                currentFolder = rootFolder,
                tracks = narrowSubset,
                looseTracksLabel = looseTracksLabel,
                overriddenTrackIds = overriddenTrackIds,
            ).firstOrNull { album -> album.tracks.any { it.id == track.id } }
            if (narrowMatch != null) return narrowMatch.id
        }
        return FolderAlbumGrouper.groupAlbums(
            currentFolder = rootFolder,
            tracks = allTracks,
            looseTracksLabel = looseTracksLabel,
            overriddenTrackIds = overriddenTrackIds,
        ).firstOrNull { album -> album.tracks.any { it.id == track.id } }?.id
    }

    private fun computeCategoryModeUiState(
        tracks: List<Track>,
        rootFolder: String,
        nav: BrowserNavState,
        labels: BrowserLocalizedLabels,
        sortMode: LibrarySortMode,
        folderAliases: Map<String, String>,
        overriddenTrackIds: Set<Long>,
        playlists: List<PlaylistSummary>,
        historyRows: List<PlayHistoryEntity>,
        favoriteRows: List<FavoriteTrackEntity>,
    ): BrowserUiState {
        val browseMode = nav.browseMode
        val looseTracksLabel = labels.looseTracks
        val modeTitle = when (browseMode) {
            LibraryBrowseMode.FAVORITES -> labels.favorites
            LibraryBrowseMode.PLAYLISTS -> labels.playlists
            LibraryBrowseMode.HISTORY -> labels.history
            LibraryBrowseMode.ALL_TRACKS -> labels.allTracks
            LibraryBrowseMode.ALBUMS -> labels.albums
            LibraryBrowseMode.ARTISTS -> labels.artists
            LibraryBrowseMode.GENRES -> labels.genres
            LibraryBrowseMode.YEARS -> labels.years
            LibraryBrowseMode.FOLDERS -> folderDisplayName(rootFolder, folderAliases)
        }

        if (browseMode == LibraryBrowseMode.FAVORITES) {
            val resolvedFavorites = resolveFavoriteTracks(tracks, favoriteRows)
            val displayedTracks = if (sortMode == LibrarySortMode.DEFAULT) {
                resolvedFavorites
            } else {
                LibrarySorter.sortTracks(resolvedFavorites, sortMode)
            }
            val firstTrack = displayedTracks.firstOrNull()
            val rootAnchor = nav.categoryScrollAnchors["cat:FAVORITES"] ?: ScrollAnchor()
            return BrowserUiState(
                destinationKey = "cat:FAVORITES",
                browseMode = browseMode,
                showBrowseModeBar = true,
                screenMode = BrowserScreenMode.FAVORITES,
                title = modeTitle,
                currentFolderPath = rootFolder,
                canNavigateUp = false,
                headerCoverUri = firstTrack?.contentUri,
                headerCoverCacheKey = firstTrack?.albumCoverCacheKey(),
                trackCount = displayedTracks.size,
                totalDurationMs = displayedTracks.sumOf { it.durationMs },
                flatTracks = displayedTracks,
                pendingScrollAnchor = rootAnchor,
                folderAliases = folderAliases,
                overriddenTrackIds = overriddenTrackIds,
                sortMode = sortMode,
                sortGeneration = nav.sortGeneration,
            )
        }

        if (browseMode == LibraryBrowseMode.HISTORY) {
            val stats = ListeningStatsAssembler.summarize(historyRows)
            val activeTab = nav.activeHistoryTab
            val historyEntries = when (activeTab) {
                HistoryTab.RECENTLY_PLAYED -> ListeningStatsAssembler.recentlyPlayed(tracks, historyRows)
                HistoryTab.MOST_PLAYED -> ListeningStatsAssembler.mostPlayed(tracks, historyRows)
                HistoryTab.RECENTLY_ADDED -> emptyList()
            }
            val displayedTracks = when (activeTab) {
                HistoryTab.RECENTLY_PLAYED,
                HistoryTab.MOST_PLAYED,
                -> historyEntries.map { it.track }
                HistoryTab.RECENTLY_ADDED -> ListeningStatsAssembler.recentlyAdded(tracks)
            }
            val firstTrack = displayedTracks.firstOrNull()
            val rootAnchor = nav.categoryScrollAnchors["cat:HISTORY"] ?: ScrollAnchor()
            return BrowserUiState(
                destinationKey = "cat:HISTORY",
                browseMode = browseMode,
                showBrowseModeBar = true,
                screenMode = BrowserScreenMode.HISTORY,
                title = modeTitle,
                currentFolderPath = rootFolder,
                canNavigateUp = false,
                headerCoverUri = firstTrack?.contentUri,
                headerCoverCacheKey = firstTrack?.albumCoverCacheKey(),
                trackCount = displayedTracks.size,
                totalDurationMs = displayedTracks.sumOf { it.durationMs },
                flatTracks = displayedTracks,
                activeHistoryTab = activeTab,
                historyStats = stats,
                historyEntries = historyEntries,
                pendingScrollAnchor = rootAnchor,
                folderAliases = folderAliases,
                overriddenTrackIds = overriddenTrackIds,
                sortMode = LibrarySortMode.DEFAULT,
                sortGeneration = nav.sortGeneration,
            )
        }

        if (browseMode == LibraryBrowseMode.PLAYLISTS) {
            val activePlaylistId = nav.activePlaylistId
            if (activePlaylistId != null) {
                val activePlaylist = playlists.firstOrNull { it.id == activePlaylistId }
                return BrowserUiState(
                    destinationKey = "playlist:$activePlaylistId",
                    browseMode = browseMode,
                    showBrowseModeBar = false,
                    screenMode = BrowserScreenMode.PLAYLIST_DETAIL,
                    title = activePlaylist?.name ?: labels.playlists,
                    parentTitle = labels.playlists,
                    currentFolderPath = rootFolder,
                    canNavigateUp = true,
                    headerCoverUri = activePlaylist?.coverTrackUri,
                    headerCoverCacheKey = activePlaylist?.coverCacheKey,
                    trackCount = activePlaylist?.availableTracks?.size ?: 0,
                    totalDurationMs = activePlaylist?.totalDurationMs ?: 0L,
                    playlists = playlists,
                    activePlaylist = activePlaylist,
                    pendingScrollAnchor = ScrollAnchor(),
                    folderAliases = folderAliases,
                    overriddenTrackIds = overriddenTrackIds,
                    sortMode = LibrarySortMode.DEFAULT,
                    sortGeneration = nav.sortGeneration,
                )
            }

            val sortedPlaylists = LibrarySorter.sortPlaylists(playlists, sortMode)
            val coverPlaylist = sortedPlaylists.firstOrNull { it.coverTrackUri != null }
            val rootAnchor = nav.categoryScrollAnchors["cat:PLAYLISTS"] ?: ScrollAnchor()
            return BrowserUiState(
                destinationKey = "cat:PLAYLISTS",
                browseMode = browseMode,
                showBrowseModeBar = true,
                screenMode = BrowserScreenMode.PLAYLISTS,
                title = modeTitle,
                currentFolderPath = rootFolder,
                canNavigateUp = false,
                headerCoverUri = coverPlaylist?.coverTrackUri,
                headerCoverCacheKey = coverPlaylist?.coverCacheKey,
                trackCount = sortedPlaylists.sumOf { it.availableTracks.size },
                totalDurationMs = sortedPlaylists.sumOf { it.totalDurationMs },
                playlists = sortedPlaylists,
                pendingScrollAnchor = rootAnchor,
                folderAliases = folderAliases,
                overriddenTrackIds = overriddenTrackIds,
                sortMode = sortMode,
                sortGeneration = nav.sortGeneration,
            )
        }

        val albumId = nav.activeCategoryAlbumId
        if (albumId != null) {
            val activeGroup = nav.activeCategoryGroupId?.let { grpId ->
                findCategoryGroups(browseMode, tracks, labels).firstOrNull { it.id == grpId }
            }
            val scopedAlbums = if (activeGroup != null) {
                LibraryCategoryBuilder.buildAlbumsForGroup(
                    groupTracks = activeGroup.tracks,
                    rootFolder = rootFolder,
                    looseTracksLabel = looseTracksLabel,
                    overriddenTrackIds = overriddenTrackIds,
                )
            } else {
                FolderAlbumGrouper.groupAlbums(
                    currentFolder = rootFolder,
                    tracks = tracks,
                    looseTracksLabel = looseTracksLabel,
                    overriddenTrackIds = overriddenTrackIds,
                )
            }
            val rawAlbum = scopedAlbums.firstOrNull { it.id == albumId }
            val album = rawAlbum?.copy(tracks = LibrarySorter.sortTracks(rawAlbum.tracks, sortMode))
            val parentTitle = activeGroup?.title ?: modeTitle
            return BrowserUiState(
                destinationKey = "cat_album:$albumId",
                browseMode = browseMode,
                showBrowseModeBar = false,
                screenMode = BrowserScreenMode.ALBUM_DETAIL,
                title = album?.title ?: modeTitle,
                parentTitle = parentTitle,
                currentFolderPath = album?.folderPath ?: rootFolder,
                canNavigateUp = true,
                headerCoverUri = album?.coverTrackUri,
                headerCoverCacheKey = album?.tracks?.firstOrNull()?.albumCoverCacheKey(),
                trackCount = album?.trackCount ?: 0,
                totalDurationMs = album?.totalDurationMs ?: 0L,
                activeAlbum = album,
                pendingScrollAnchor = ScrollAnchor(),
                folderAliases = folderAliases,
                overriddenTrackIds = overriddenTrackIds,
                sortMode = sortMode,
                sortGeneration = nav.sortGeneration,
            )
        }

        val groupId = nav.activeCategoryGroupId
        if (groupId != null) {
            val group = findCategoryGroups(browseMode, tracks, labels).firstOrNull { it.id == groupId }
            val albums = if (group != null) {
                LibrarySorter.sortAlbums(
                    LibraryCategoryBuilder.buildAlbumsForGroup(
                        groupTracks = group.tracks,
                        rootFolder = rootFolder,
                        looseTracksLabel = looseTracksLabel,
                        overriddenTrackIds = overriddenTrackIds,
                    ),
                    sortMode,
                )
            } else {
                emptyList()
            }
            return BrowserUiState(
                destinationKey = "cat_group:$groupId",
                browseMode = browseMode,
                showBrowseModeBar = false,
                screenMode = BrowserScreenMode.GROUPED_ALBUMS,
                title = group?.title ?: modeTitle,
                parentTitle = modeTitle,
                currentFolderPath = rootFolder,
                canNavigateUp = true,
                headerCoverUri = group?.coverTrackUri,
                headerCoverCacheKey = group?.tracks?.firstOrNull()?.albumCoverCacheKey(),
                trackCount = group?.trackCount ?: 0,
                totalDurationMs = group?.totalDurationMs ?: 0L,
                albums = albums,
                pendingScrollAnchor = nav.categoryScrollAnchors[groupId] ?: ScrollAnchor(),
                folderAliases = folderAliases,
                overriddenTrackIds = overriddenTrackIds,
                sortMode = sortMode,
                sortGeneration = nav.sortGeneration,
            )
        }

        val isAlphaSortableMode = sortMode == LibrarySortMode.DEFAULT ||
            sortMode == LibrarySortMode.NAME_ASC ||
            sortMode == LibrarySortMode.NAME_DESC
        val rootAnchor = nav.categoryScrollAnchors["cat:${browseMode.name}"] ?: ScrollAnchor()
        return when (browseMode) {
            LibraryBrowseMode.ALL_TRACKS -> {
                val sorted = if (sortMode == LibrarySortMode.DEFAULT) {
                    LibraryCategoryBuilder.buildAllTracks(tracks)
                } else {
                    LibrarySorter.sortTracks(tracks, sortMode)
                }
                val firstTrack = sorted.firstOrNull()
                val baseIndex = if (isAlphaSortableMode &&
                    sorted.size >= AlphabetIndexBuilder.MIN_ROWS_FOR_FAST_SCROLLER
                ) {
                    AlphabetIndexBuilder.build(sorted, columns = 1) { it.title }
                } else {
                    AlphabetIndex(emptyList())
                }
                BrowserUiState(
                    destinationKey = "cat:ALL_TRACKS",
                    browseMode = browseMode,
                    showBrowseModeBar = true,
                    screenMode = BrowserScreenMode.ALL_TRACKS,
                    title = modeTitle,
                    currentFolderPath = rootFolder,
                    canNavigateUp = false,
                    headerCoverUri = firstTrack?.contentUri,
                    headerCoverCacheKey = firstTrack?.albumCoverCacheKey(),
                    trackCount = sorted.size,
                    totalDurationMs = sorted.sumOf { it.durationMs },
                    flatTracks = sorted,
                    pendingScrollAnchor = rootAnchor,
                    folderAliases = folderAliases,
                    overriddenTrackIds = overriddenTrackIds,
                    sortMode = sortMode,
                    sortGeneration = nav.sortGeneration,
                    baseAlphabetIndex = baseIndex,
                )
            }

            LibraryBrowseMode.ALBUMS -> {
                val albums = LibrarySorter.sortAlbums(
                    LibraryCategoryBuilder.buildAllAlbums(
                        tracks = tracks,
                        rootFolder = rootFolder,
                        looseTracksLabel = looseTracksLabel,
                        overriddenTrackIds = overriddenTrackIds,
                        sortDefault = sortMode == LibrarySortMode.DEFAULT,
                    ),
                    sortMode,
                )
                val firstAlbum = albums.firstOrNull()
                val baseIndex = if (isAlphaSortableMode &&
                    albums.size >= AlphabetIndexBuilder.MIN_ROWS_FOR_FAST_SCROLLER
                ) {
                    AlphabetIndexBuilder.build(albums, columns = 1) { it.title }
                } else {
                    AlphabetIndex(emptyList())
                }
                BrowserUiState(
                    destinationKey = "cat:ALBUMS",
                    browseMode = browseMode,
                    showBrowseModeBar = true,
                    screenMode = BrowserScreenMode.GROUPED_ALBUMS,
                    title = modeTitle,
                    currentFolderPath = rootFolder,
                    canNavigateUp = false,
                    headerCoverUri = firstAlbum?.coverTrackUri,
                    headerCoverCacheKey = firstAlbum?.tracks?.firstOrNull()?.albumCoverCacheKey(),
                    trackCount = albums.sumOf { it.trackCount },
                    totalDurationMs = albums.sumOf { it.totalDurationMs },
                    albums = albums,
                    pendingScrollAnchor = rootAnchor,
                    folderAliases = folderAliases,
                    overriddenTrackIds = overriddenTrackIds,
                    sortMode = sortMode,
                    sortGeneration = nav.sortGeneration,
                    baseAlphabetIndex = baseIndex,
                )
            }

            LibraryBrowseMode.ARTISTS,
            LibraryBrowseMode.GENRES,
            LibraryBrowseMode.YEARS,
            -> {
                val groups = LibrarySorter.sortCategoryGroups(
                    findCategoryGroups(browseMode, tracks, labels),
                    sortMode,
                )
                val coverGroup = groups.firstOrNull { it.coverTrackUri != null }
                val baseIndex = if (
                    browseMode == LibraryBrowseMode.ARTISTS &&
                    isAlphaSortableMode &&
                    groups.size >= AlphabetIndexBuilder.MIN_ROWS_FOR_FAST_SCROLLER
                ) {
                    AlphabetIndexBuilder.build(groups, columns = 1) { it.title }
                } else {
                    AlphabetIndex(emptyList())
                }
                BrowserUiState(
                    destinationKey = "cat:${browseMode.name}",
                    browseMode = browseMode,
                    showBrowseModeBar = true,
                    screenMode = BrowserScreenMode.CATEGORY_GROUPS,
                    title = modeTitle,
                    currentFolderPath = rootFolder,
                    canNavigateUp = false,
                    headerCoverUri = coverGroup?.coverTrackUri,
                    headerCoverCacheKey = coverGroup?.tracks?.firstOrNull()?.albumCoverCacheKey(),
                    trackCount = tracks.size,
                    totalDurationMs = tracks.sumOf { it.durationMs },
                    categoryGroups = groups,
                    pendingScrollAnchor = rootAnchor,
                    folderAliases = folderAliases,
                    overriddenTrackIds = overriddenTrackIds,
                    sortMode = sortMode,
                    sortGeneration = nav.sortGeneration,
                    baseAlphabetIndex = baseIndex,
                )
            }

            LibraryBrowseMode.FOLDERS,
            LibraryBrowseMode.FAVORITES,
            LibraryBrowseMode.PLAYLISTS,
            LibraryBrowseMode.HISTORY,
            -> BrowserUiState()
        }
    }

    /**
     * Resolves favorited tracks in newest-first order ([FavoriteTrackEntity.addedAtMs] descending)
     * while skipping any favorited key whose underlying file is currently absent from the library.
     */
    fun resolveFavoriteTracks(tracks: List<Track>, favorites: List<FavoriteTrackEntity>): List<Track> {
        if (tracks.isEmpty() || favorites.isEmpty()) return emptyList()
        val byKey = tracks.associateBy { it.stableKey }
        return favorites
            .sortedByDescending { it.addedAtMs }
            .mapNotNull { byKey[it.stableKey] }
    }

    private fun findCategoryGroups(
        browseMode: LibraryBrowseMode,
        tracks: List<Track>,
        labels: BrowserLocalizedLabels,
    ): List<LibraryCategoryGroup> = when (browseMode) {
        LibraryBrowseMode.ARTISTS -> LibraryCategoryBuilder.buildArtists(tracks, labels.unknownArtist)
        LibraryBrowseMode.GENRES -> LibraryCategoryBuilder.buildGenres(tracks, labels.unknownGenre)
        LibraryBrowseMode.YEARS -> LibraryCategoryBuilder.buildYears(tracks, labels.unknownYear)
        else -> emptyList()
    }

    private fun folderDisplayName(path: String, aliases: Map<String, String>): String =
        MetadataOverrideApplier.resolveFolderName(path, aliases, fallback = "Music")
}
