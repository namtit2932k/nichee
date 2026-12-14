package com.namnh.nichee.feature.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.library.FolderViewMode
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.data.library.LibraryRepository
import com.namnh.nichee.domain.BrowserDestination
import com.namnh.nichee.domain.BrowserNavigationHistory
import com.namnh.nichee.domain.FolderAlbumGrouper
import com.namnh.nichee.domain.LibraryBrowseMode
import com.namnh.nichee.domain.LibraryCategoryBuilder
import com.namnh.nichee.domain.LibraryCategoryGroup
import com.namnh.nichee.domain.LibrarySortMode
import com.namnh.nichee.domain.LibrarySorter
import com.namnh.nichee.domain.MetadataOverrideApplier
import com.namnh.nichee.domain.ScrollAnchor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

data class BrowserLocalizedLabels(
    val looseTracks: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    val allTracks: String = "All tracks",
    val albums: String = "Albums",
    val artists: String = "Artists",
    val genres: String = "Genres",
    val years: String = "Years",
    val unknownArtist: String = "Unknown artist",
    val unknownGenre: String = "Unknown genre",
    val unknownYear: String = "Unknown year",
)

class BrowserViewModel(
    private val libraryRepository: LibraryRepository,
    private val labels: BrowserLocalizedLabels = BrowserLocalizedLabels(),
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val looseTracksLabel: String
        get() = labels.looseTracks

    private val history = BrowserNavigationHistory(LibraryPreferences.DEFAULT_ROOT_FOLDER)
    private var lastKnownRoot = LibraryPreferences.DEFAULT_ROOT_FOLDER

    private var browseMode: LibraryBrowseMode = LibraryBrowseMode.FOLDERS
    private var sortModesByBrowseMode: Map<LibraryBrowseMode, LibrarySortMode> = emptyMap()
    private val sortMode: LibrarySortMode
        get() = sortModesByBrowseMode[browseMode] ?: LibrarySortMode.DEFAULT
    private var activeCategoryGroupId: String? = null
    private var activeCategoryAlbumId: String? = null
    private val categoryScrollAnchors = HashMap<String, ScrollAnchor>()

    private val navTrigger = MutableStateFlow(0)
    private val selectionState = MutableStateFlow(SelectionState())

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private var cachedTracks: List<Track> = emptyList()

    init {
        viewModelScope.launch {
            val overridesFlow = combine(
                libraryRepository.folderAliasesFlow,
                libraryRepository.overriddenTrackIdsFlow,
                libraryRepository.sortModesByBrowseModeFlow,
            ) { aliases, overriddenIds, sortModes ->
                Triple(aliases, overriddenIds, sortModes)
            }

            combine(
                libraryRepository.libraryTracksFlow,
                libraryRepository.rootFolderFlow,
                libraryRepository.folderViewModesFlow,
                libraryRepository.scanProgress,
                navTrigger,
                selectionState,
                overridesFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val tracks = values[0] as List<Track>
                val rootFolder = values[1] as String
                @Suppress("UNCHECKED_CAST")
                val viewModes = values[2] as Map<String, FolderViewMode>
                val scanProgress = values[3] as com.namnh.nichee.core.model.ScanProgress
                val selection = values[5] as SelectionState
                @Suppress("UNCHECKED_CAST")
                val overrides = values[6] as Triple<Map<String, String>, Set<Long>, Map<LibraryBrowseMode, LibrarySortMode>>

                cachedTracks = tracks
                sortModesByBrowseMode = overrides.third
                if (rootFolder != lastKnownRoot) {
                    lastKnownRoot = rootFolder
                    history.resetToRoot(rootFolder)
                }

                computeUiState(
                    tracks = tracks,
                    rootFolder = rootFolder,
                    viewModes = viewModes,
                    scanProgress = scanProgress,
                    selection = selection,
                    folderAliases = overrides.first,
                    overriddenTrackIds = overrides.second,
                )
            }
                .flowOn(defaultDispatcher)
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    fun selectSortMode(mode: LibrarySortMode) {
        val currentBrowseMode = browseMode
        if ((sortModesByBrowseMode[currentBrowseMode] ?: LibrarySortMode.DEFAULT) == mode) return
        sortModesByBrowseMode = sortModesByBrowseMode + (currentBrowseMode to mode)
        navTrigger.value++
        viewModelScope.launch {
            libraryRepository.setBrowseSortMode(currentBrowseMode, mode)
        }
    }

    fun selectBrowseMode(mode: LibraryBrowseMode) {
        if (browseMode == mode && activeCategoryGroupId == null && activeCategoryAlbumId == null) return
        clearSelection()
        browseMode = mode
        activeCategoryGroupId = null
        activeCategoryAlbumId = null
        if (mode == LibraryBrowseMode.FOLDERS) {
            history.resetToRoot(lastKnownRoot)
        }
        navTrigger.value++
    }

    fun openCategoryGroup(group: LibraryCategoryGroup, currentScroll: ScrollAnchor) {
        clearSelection()
        categoryScrollAnchors["cat:${browseMode.name}"] = currentScroll
        activeCategoryGroupId = group.id
        activeCategoryAlbumId = null
        navTrigger.value++
    }

    fun openFolder(folderPath: String, currentScroll: ScrollAnchor) {
        clearSelection()
        browseMode = LibraryBrowseMode.FOLDERS
        history.openFolder(folderPath, currentScroll)
        navTrigger.value++
    }

    fun openAlbum(album: Album, currentScroll: ScrollAnchor) {
        clearSelection()
        if (browseMode != LibraryBrowseMode.FOLDERS) {
            val anchorKey = activeCategoryGroupId ?: "cat:${browseMode.name}"
            categoryScrollAnchors[anchorKey] = currentScroll
            activeCategoryAlbumId = album.id
            navTrigger.value++
            return
        }
        val parentPath = (history.current as? BrowserDestination.Folder)?.path ?: lastKnownRoot
        history.openAlbum(albumId = album.id, parentFolderPath = parentPath, currentScroll = currentScroll)
        navTrigger.value++
    }

    fun openAlbumDirectly(album: Album, currentScroll: ScrollAnchor) {
        clearSelection()
        browseMode = LibraryBrowseMode.FOLDERS
        activeCategoryGroupId = null
        activeCategoryAlbumId = null
        val parentPath = album.folderPath.substringBeforeLast('/', lastKnownRoot)
        history.openAlbum(albumId = album.id, parentFolderPath = parentPath, currentScroll = currentScroll)
        navTrigger.value++
    }

    /**
     * Jumps directly from Now Playing to the album containing [track], setting the top-level
     * category folder (e.g. Music/Modern) as parent so pressing Up returns to its grouped list.
     */
    fun openAlbumForTrack(track: Track) {
        val tracks = cachedTracks
        if (tracks.isEmpty()) return

        val rootSegments = lastKnownRoot.split('/').filter { it.isNotBlank() }
        val trackSegments = track.relativeFolderPath.split('/').filter { it.isNotBlank() }
        val targetParent = if (trackSegments.size > rootSegments.size) {
            (rootSegments + trackSegments[rootSegments.size]).joinToString("/")
        } else {
            lastKnownRoot
        }

        val grouped = FolderAlbumGrouper.groupAlbums(targetParent, tracks, looseTracksLabel)
        val matched = grouped.firstOrNull { album -> album.tracks.any { it.id == track.id } }
            ?: FolderAlbumGrouper.groupAlbums(lastKnownRoot, tracks, looseTracksLabel)
                .firstOrNull { album -> album.tracks.any { it.id == track.id } }
            ?: return

        clearSelection()
        browseMode = LibraryBrowseMode.FOLDERS
        activeCategoryGroupId = null
        activeCategoryAlbumId = null
        history.resetToRoot(lastKnownRoot)
        if (!targetParent.equals(lastKnownRoot, ignoreCase = true)) {
            history.openFolder(targetParent, ScrollAnchor())
        }
        history.openAlbum(albumId = matched.id, parentFolderPath = targetParent, currentScroll = ScrollAnchor())
        navTrigger.value++
    }

    fun navigateUp(currentScroll: ScrollAnchor): Boolean {
        if (browseMode != LibraryBrowseMode.FOLDERS) {
            clearSelection()
            if (activeCategoryAlbumId != null) {
                activeCategoryAlbumId = null
                navTrigger.value++
                return true
            }
            if (activeCategoryGroupId != null) {
                activeCategoryGroupId = null
                navTrigger.value++
                return true
            }
            return false
        }
        if (!history.canNavigateUp) return false
        clearSelection()
        history.navigateUp(currentScroll)
        navTrigger.value++
        return true
    }

    fun toggleFolderViewMode() {
        val currentFolder = (history.current as? BrowserDestination.Folder)?.path ?: return
        if (currentFolder.equals(lastKnownRoot, ignoreCase = true)) return
        val nextMode = if (_uiState.value.currentFolderViewMode == FolderViewMode.GROUPED_ALBUMS) {
            FolderViewMode.FOLDER_TREE
        } else {
            FolderViewMode.GROUPED_ALBUMS
        }
        viewModelScope.launch {
            libraryRepository.setFolderViewMode(currentFolder, nextMode)
        }
    }

    fun rescanLibrary() {
        viewModelScope.launch {
            libraryRepository.scanLibrary()
        }
    }

    fun excludeFolder(folderPath: String) {
        viewModelScope.launch {
            libraryRepository.excludeFolder(folderPath)
        }
    }

    fun renameFolder(folderPath: String, newName: String) {
        viewModelScope.launch {
            libraryRepository.renameFolder(folderPath, newName)
        }
    }

    fun resetFolderName(folderPath: String) {
        viewModelScope.launch {
            libraryRepository.resetFolderName(folderPath)
        }
    }

    fun saveTrackMetadata(
        trackId: Long,
        title: String,
        artist: String,
        album: String,
        year: Int,
        genre: String,
        trackNumber: Int,
    ) {
        viewModelScope.launch {
            libraryRepository.saveTrackMetadata(
                trackId = trackId,
                title = title,
                artist = artist,
                album = album,
                year = year,
                genre = genre,
                trackNumber = trackNumber,
            )
        }
    }

    fun resetTrackMetadata(trackId: Long) {
        viewModelScope.launch {
            libraryRepository.resetTrackMetadata(trackId)
        }
    }

    fun saveAlbumMetadata(
        trackIds: List<Long>,
        albumTitle: String,
        albumArtist: String,
        year: Int,
        genre: String,
    ) {
        viewModelScope.launch {
            libraryRepository.saveAlbumMetadata(
                trackIds = trackIds,
                albumTitle = albumTitle,
                albumArtist = albumArtist,
                year = year,
                genre = genre,
            )
        }
    }

    fun resetAlbumMetadata(trackIds: List<Long>) {
        viewModelScope.launch {
            libraryRepository.resetAlbumMetadata(trackIds)
        }
    }

    fun toggleSelectionMode() {
        val current = selectionState.value
        selectionState.value = if (current.active) {
            SelectionState()
        } else {
            SelectionState(active = true, keys = emptySet())
        }
    }

    fun toggleSelectItem(key: String) {
        val current = selectionState.value
        val next = current.keys.toMutableSet()
        if (!next.add(key)) next.remove(key)
        selectionState.value = current.copy(active = true, keys = next)
    }

    fun clearSelection() {
        if (selectionState.value.active) {
            selectionState.value = SelectionState()
        }
    }

    fun resolveTracksForCurrentScope(): List<Track> {
        val state = _uiState.value
        return when (state.screenMode) {
            BrowserScreenMode.ALBUM_DETAIL -> state.activeAlbum?.tracks.orEmpty()
            BrowserScreenMode.GROUPED_ALBUMS -> state.albums.flatMap { it.tracks }
            BrowserScreenMode.ALL_TRACKS -> state.flatTracks
            BrowserScreenMode.CATEGORY_GROUPS -> state.categoryGroups.flatMap { it.tracks }
            BrowserScreenMode.TREE -> {
                val folder = state.currentFolderPath
                val scoped = FolderAlbumGrouper.groupAlbums(folder, cachedTracks, looseTracksLabel)
                scoped.flatMap { it.tracks }
            }
        }
    }

    fun resolveSelectedTracks(): List<Track> {
        val state = _uiState.value
        val keys = state.selectedKeys
        if (keys.isEmpty()) return emptyList()
        return when (state.screenMode) {
            BrowserScreenMode.ALBUM_DETAIL -> {
                state.activeAlbum?.tracks.orEmpty().filter { "track:${it.id}" in keys }
            }
            BrowserScreenMode.ALL_TRACKS -> {
                state.flatTracks.filter { "track:${it.id}" in keys }
            }
            BrowserScreenMode.GROUPED_ALBUMS -> {
                state.albums.filter { "album:${it.id}" in keys }.flatMap { it.tracks }
            }
            BrowserScreenMode.CATEGORY_GROUPS -> {
                state.categoryGroups.filter { "group:${it.id}" in keys }.flatMap { it.tracks }
            }
            BrowserScreenMode.TREE -> {
                val tracks = ArrayList<Track>()
                state.treeContent?.subfolders.orEmpty()
                    .filter { "folder:${it.path}" in keys }
                    .forEach { folder ->
                        tracks.addAll(
                            FolderAlbumGrouper.groupAlbums(folder.path, cachedTracks, looseTracksLabel)
                                .flatMap { it.tracks },
                        )
                    }
                state.treeContent?.directTracks.orEmpty()
                    .filter { "track:${it.id}" in keys }
                    .let { tracks.addAll(it) }
                tracks
            }
        }
    }

    private fun computeUiState(
        tracks: List<Track>,
        rootFolder: String,
        viewModes: Map<String, FolderViewMode>,
        scanProgress: com.namnh.nichee.core.model.ScanProgress,
        selection: SelectionState,
        folderAliases: Map<String, String>,
        overriddenTrackIds: Set<Long>,
    ): BrowserUiState {
        if (browseMode != LibraryBrowseMode.FOLDERS) {
            return computeCategoryModeUiState(
                tracks = tracks,
                rootFolder = rootFolder,
                scanProgress = scanProgress,
                selection = selection,
                folderAliases = folderAliases,
                overriddenTrackIds = overriddenTrackIds,
            )
        }
        val destination = history.current
        val parentLabel = when (val parent = history.parent) {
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
                    canNavigateUp = history.canNavigateUp,
                    canToggleViewMode = false,
                    headerCoverUri = album?.coverTrackUri,
                    trackCount = album?.trackCount ?: 0,
                    totalDurationMs = album?.totalDurationMs ?: 0L,
                    activeAlbum = album,
                    isSelectionMode = selection.active,
                    selectedKeys = selection.keys,
                    scanProgress = scanProgress,
                    pendingScrollAnchor = history.scrollAnchorFor(destination.stateKey),
                    folderAliases = folderAliases,
                    overriddenTrackIds = overriddenTrackIds,
                    sortMode = sortMode,
                )
            }

            is BrowserDestination.Folder -> {
                val isRoot = destination.path.equals(rootFolder, ignoreCase = true)
                val mode = if (isRoot) {
                    FolderViewMode.FOLDER_TREE
                } else {
                    viewModes[destination.path] ?: FolderViewMode.GROUPED_ALBUMS
                }

                if (mode == FolderViewMode.FOLDER_TREE) {
                    val rawTree = FolderAlbumGrouper.buildFolderTree(destination.path, tracks)
                    val renamedSubfolders = rawTree.subfolders.map { node ->
                        node.copy(name = folderDisplayName(node.path, folderAliases))
                    }
                    val tree = rawTree.copy(
                        subfolders = LibrarySorter.sortFolders(renamedSubfolders, sortMode),
                        directTracks = LibrarySorter.sortTracks(rawTree.directTracks, sortMode),
                    )
                    val cover = tree.subfolders.firstOrNull { it.coverTrackUri != null }?.coverTrackUri
                        ?: tree.directTracks.firstOrNull()?.contentUri
                    BrowserUiState(
                        destinationKey = destination.stateKey,
                        browseMode = LibraryBrowseMode.FOLDERS,
                        showBrowseModeBar = isRoot,
                        screenMode = BrowserScreenMode.TREE,
                        title = folderDisplayName(destination.path, folderAliases),
                        parentTitle = parentLabel,
                        currentFolderPath = destination.path,
                        canNavigateUp = history.canNavigateUp,
                        canToggleViewMode = !isRoot,
                        currentFolderViewMode = FolderViewMode.FOLDER_TREE,
                        headerCoverUri = cover,
                        trackCount = tree.totalTrackCount,
                        totalDurationMs = tree.totalDurationMs,
                        treeContent = tree,
                        isSelectionMode = selection.active,
                        selectedKeys = selection.keys,
                        scanProgress = scanProgress,
                        pendingScrollAnchor = history.scrollAnchorFor(destination.stateKey),
                        folderAliases = folderAliases,
                        overriddenTrackIds = overriddenTrackIds,
                        sortMode = sortMode,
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
                    val cover = albums.firstOrNull { it.coverTrackUri != null }?.coverTrackUri
                    BrowserUiState(
                        destinationKey = destination.stateKey,
                        browseMode = LibraryBrowseMode.FOLDERS,
                        showBrowseModeBar = isRoot,
                        screenMode = BrowserScreenMode.GROUPED_ALBUMS,
                        title = folderDisplayName(destination.path, folderAliases),
                        parentTitle = parentLabel,
                        currentFolderPath = destination.path,
                        canNavigateUp = history.canNavigateUp,
                        canToggleViewMode = !isRoot,
                        currentFolderViewMode = FolderViewMode.GROUPED_ALBUMS,
                        headerCoverUri = cover,
                        trackCount = totalTracks,
                        totalDurationMs = totalDuration,
                        albums = albums,
                        isSelectionMode = selection.active,
                        selectedKeys = selection.keys,
                        scanProgress = scanProgress,
                        pendingScrollAnchor = history.scrollAnchorFor(destination.stateKey),
                        folderAliases = folderAliases,
                        overriddenTrackIds = overriddenTrackIds,
                        sortMode = sortMode,
                    )
                }
            }
        }
    }

    private fun computeCategoryModeUiState(
        tracks: List<Track>,
        rootFolder: String,
        scanProgress: com.namnh.nichee.core.model.ScanProgress,
        selection: SelectionState,
        folderAliases: Map<String, String>,
        overriddenTrackIds: Set<Long>,
    ): BrowserUiState {
        val modeTitle = when (browseMode) {
            LibraryBrowseMode.ALL_TRACKS -> labels.allTracks
            LibraryBrowseMode.ALBUMS -> labels.albums
            LibraryBrowseMode.ARTISTS -> labels.artists
            LibraryBrowseMode.GENRES -> labels.genres
            LibraryBrowseMode.YEARS -> labels.years
            LibraryBrowseMode.FOLDERS -> folderDisplayName(rootFolder, folderAliases)
        }

        // Level 3: Album detail inside a category mode (Albums / Artist / Genre / Year)
        val albumId = activeCategoryAlbumId
        if (albumId != null) {
            val allAlbums = FolderAlbumGrouper.groupAlbums(rootFolder, tracks, looseTracksLabel)
            val rawAlbum = allAlbums.firstOrNull { it.id == albumId }
            val album = rawAlbum?.copy(tracks = LibrarySorter.sortTracks(rawAlbum.tracks, sortMode))
            val parentTitle = activeCategoryGroupId?.let { grpId ->
                findCategoryGroups(tracks).firstOrNull { it.id == grpId }?.title
            } ?: modeTitle
            return BrowserUiState(
                destinationKey = "cat_album:$albumId",
                browseMode = browseMode,
                showBrowseModeBar = false,
                screenMode = BrowserScreenMode.ALBUM_DETAIL,
                title = album?.title ?: modeTitle,
                parentTitle = parentTitle,
                currentFolderPath = album?.folderPath ?: rootFolder,
                canNavigateUp = true,
                canToggleViewMode = false,
                headerCoverUri = album?.coverTrackUri,
                trackCount = album?.trackCount ?: 0,
                totalDurationMs = album?.totalDurationMs ?: 0L,
                activeAlbum = album,
                isSelectionMode = selection.active,
                selectedKeys = selection.keys,
                scanProgress = scanProgress,
                pendingScrollAnchor = ScrollAnchor(),
                folderAliases = folderAliases,
                overriddenTrackIds = overriddenTrackIds,
                sortMode = sortMode,
            )
        }

        // Level 2: Inside a specific Artist / Genre / Year group -> show its albums
        val groupId = activeCategoryGroupId
        if (groupId != null) {
            val group = findCategoryGroups(tracks).firstOrNull { it.id == groupId }
            val albums = if (group != null) {
                LibrarySorter.sortAlbums(
                    LibraryCategoryBuilder.buildAlbumsForGroup(group.tracks, rootFolder, looseTracksLabel),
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
                canToggleViewMode = false,
                headerCoverUri = group?.coverTrackUri,
                trackCount = group?.trackCount ?: 0,
                totalDurationMs = group?.totalDurationMs ?: 0L,
                albums = albums,
                isSelectionMode = selection.active,
                selectedKeys = selection.keys,
                scanProgress = scanProgress,
                pendingScrollAnchor = categoryScrollAnchors[groupId] ?: ScrollAnchor(),
                folderAliases = folderAliases,
                overriddenTrackIds = overriddenTrackIds,
                sortMode = sortMode,
            )
        }

        // Level 1: Root of the selected browse mode
        val rootAnchor = categoryScrollAnchors["cat:${browseMode.name}"] ?: ScrollAnchor()
        return when (browseMode) {
            LibraryBrowseMode.ALL_TRACKS -> {
                val sorted = LibrarySorter.sortTracks(LibraryCategoryBuilder.buildAllTracks(tracks), sortMode)
                BrowserUiState(
                    destinationKey = "cat:ALL_TRACKS",
                    browseMode = browseMode,
                    showBrowseModeBar = true,
                    screenMode = BrowserScreenMode.ALL_TRACKS,
                    title = modeTitle,
                    currentFolderPath = rootFolder,
                    canNavigateUp = false,
                    canToggleViewMode = false,
                    headerCoverUri = sorted.firstOrNull()?.contentUri,
                    trackCount = sorted.size,
                    totalDurationMs = sorted.sumOf { it.durationMs },
                    flatTracks = sorted,
                    isSelectionMode = selection.active,
                    selectedKeys = selection.keys,
                    scanProgress = scanProgress,
                    pendingScrollAnchor = rootAnchor,
                    folderAliases = folderAliases,
                    overriddenTrackIds = overriddenTrackIds,
                    sortMode = sortMode,
                )
            }

            LibraryBrowseMode.ALBUMS -> {
                val albums = LibrarySorter.sortAlbums(
                    LibraryCategoryBuilder.buildAllAlbums(tracks, rootFolder, looseTracksLabel),
                    sortMode,
                )
                BrowserUiState(
                    destinationKey = "cat:ALBUMS",
                    browseMode = browseMode,
                    showBrowseModeBar = true,
                    screenMode = BrowserScreenMode.GROUPED_ALBUMS,
                    title = modeTitle,
                    currentFolderPath = rootFolder,
                    canNavigateUp = false,
                    canToggleViewMode = false,
                    headerCoverUri = albums.firstOrNull()?.coverTrackUri,
                    trackCount = albums.sumOf { it.trackCount },
                    totalDurationMs = albums.sumOf { it.totalDurationMs },
                    albums = albums,
                    isSelectionMode = selection.active,
                    selectedKeys = selection.keys,
                    scanProgress = scanProgress,
                    pendingScrollAnchor = rootAnchor,
                    folderAliases = folderAliases,
                    overriddenTrackIds = overriddenTrackIds,
                    sortMode = sortMode,
                )
            }

            LibraryBrowseMode.ARTISTS,
            LibraryBrowseMode.GENRES,
            LibraryBrowseMode.YEARS,
            -> {
                val groups = LibrarySorter.sortCategoryGroups(findCategoryGroups(tracks), sortMode)
                BrowserUiState(
                    destinationKey = "cat:${browseMode.name}",
                    browseMode = browseMode,
                    showBrowseModeBar = true,
                    screenMode = BrowserScreenMode.CATEGORY_GROUPS,
                    title = modeTitle,
                    currentFolderPath = rootFolder,
                    canNavigateUp = false,
                    canToggleViewMode = false,
                    headerCoverUri = groups.firstOrNull { it.coverTrackUri != null }?.coverTrackUri,
                    trackCount = tracks.size,
                    totalDurationMs = tracks.sumOf { it.durationMs },
                    categoryGroups = groups,
                    isSelectionMode = selection.active,
                    selectedKeys = selection.keys,
                    scanProgress = scanProgress,
                    pendingScrollAnchor = rootAnchor,
                    folderAliases = folderAliases,
                    overriddenTrackIds = overriddenTrackIds,
                    sortMode = sortMode,
                )
            }

            LibraryBrowseMode.FOLDERS -> BrowserUiState()
        }
    }

    private fun findCategoryGroups(tracks: List<Track>): List<LibraryCategoryGroup> = when (browseMode) {
        LibraryBrowseMode.ARTISTS -> LibraryCategoryBuilder.buildArtists(tracks, labels.unknownArtist)
        LibraryBrowseMode.GENRES -> LibraryCategoryBuilder.buildGenres(tracks, labels.unknownGenre)
        LibraryBrowseMode.YEARS -> LibraryCategoryBuilder.buildYears(tracks, labels.unknownYear)
        else -> emptyList()
    }

    private fun folderDisplayName(path: String, aliases: Map<String, String>): String =
        MetadataOverrideApplier.resolveFolderName(path, aliases, fallback = "Music")

    private data class SelectionState(
        val active: Boolean = false,
        val keys: Set<String> = emptySet(),
    )
}
