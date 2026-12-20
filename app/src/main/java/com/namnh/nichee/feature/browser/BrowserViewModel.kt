package com.namnh.nichee.feature.browser

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.albumCoverCacheKey
import com.namnh.nichee.data.db.PlayHistoryEntity
import com.namnh.nichee.data.library.FolderViewMode
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.data.library.LibraryRepository
import com.namnh.nichee.data.library.M3uImportOutcome
import com.namnh.nichee.data.library.PlayHistoryRepository
import com.namnh.nichee.data.library.PlaylistRepository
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
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowserLocalizedLabels(
    val looseTracks: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    val playlists: String = "Playlists",
    val history: String = "History",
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
    private val playlistRepository: PlaylistRepository? = null,
    private val playHistoryRepository: PlayHistoryRepository? = null,
    initialLabels: BrowserLocalizedLabels = BrowserLocalizedLabels(),
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val labelsFlow = MutableStateFlow(initialLabels)
    private val navStateFlow = MutableStateFlow(BrowserNavState())
    private val selectionState = MutableStateFlow(SelectionState())
    private val lastM3uImportOutcomeFlow = MutableStateFlow<M3uImportOutcome?>(null)

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    @Volatile
    private var cachedTracks: List<Track> = emptyList()

    @Volatile
    private var latestPersistedSortModes: Map<LibrarySortScope, LibrarySortMode> = emptyMap()

    init {
        viewModelScope.launch {
            val overridesFlow = combine(
                libraryRepository.folderAliasesFlow,
                libraryRepository.overriddenTrackIdsFlow,
                libraryRepository.sortModesByScopeFlow,
            ) { aliases, overriddenIds, sortModes ->
                Triple(aliases, overriddenIds, sortModes)
            }

            val playlistsFlow = playlistRepository?.playlistsFlow ?: flowOf(emptyList())
            val historyFlow = playHistoryRepository?.entriesFlow ?: flowOf(emptyList())
            val playlistsAndHistoryFlow = combine(playlistsFlow, historyFlow) { p, h -> p to h }

            // Heavy grouping / sorting pipeline runs off Main and never re-runs on selection or scan ticks.
            val contentFlow = combine(
                libraryRepository.libraryTracksFlow,
                libraryRepository.rootFolderFlow,
                libraryRepository.groupSubfoldersAsAlbumsFlow,
                navStateFlow,
                labelsFlow,
                overridesFlow,
                playlistsAndHistoryFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val tracks = values[0] as List<Track>
                val rootFolder = values[1] as String
                val groupSubfoldersAsAlbums = values[2] as Boolean
                val rawNav = values[3] as BrowserNavState
                val labels = values[4] as BrowserLocalizedLabels
                @Suppress("UNCHECKED_CAST")
                val overrides = values[5] as Triple<Map<String, String>, Set<Long>, Map<LibrarySortScope, LibrarySortMode>>
                @Suppress("UNCHECKED_CAST")
                val playlistsAndHistory = values[6] as Pair<List<PlaylistSummary>, List<PlayHistoryEntity>>
                val playlists = playlistsAndHistory.first
                val historyRows = playlistsAndHistory.second

                cachedTracks = tracks
                latestPersistedSortModes = overrides.third

                val nav = if (!rawNav.rootFolder.equals(rootFolder, ignoreCase = true)) {
                    val resetNav = rawNav.resetForRoot(rootFolder)
                    navStateFlow.compareAndSet(rawNav, resetNav)
                    resetNav
                } else {
                    rawNav
                }

                val sortScope = nav.activeSortScope()
                val effectiveSortMode = nav.optimisticSortModes[sortScope]
                    ?: overrides.third[sortScope]
                    ?: LibrarySortMode.DEFAULT

                computeContentState(
                    tracks = tracks,
                    rootFolder = rootFolder,
                    groupSubfoldersAsAlbums = groupSubfoldersAsAlbums,
                    nav = nav,
                    labels = labels,
                    sortMode = effectiveSortMode,
                    folderAliases = overrides.first,
                    overriddenTrackIds = overrides.second,
                    playlists = playlists,
                    historyRows = historyRows,
                ).let { state ->
                    if (state.playlists.isEmpty() && playlists.isNotEmpty()) {
                        state.copy(playlists = playlists)
                    } else {
                        state
                    }
                }
            }.flowOn(defaultDispatcher)

            combine(
                contentFlow,
                selectionState,
                libraryRepository.scanProgress,
                lastM3uImportOutcomeFlow,
            ) { content, selection, scanProgress, m3uOutcome ->
                content.copy(
                    isSelectionMode = selection.active,
                    selectedKeys = selection.keys,
                    scanProgress = scanProgress,
                    lastM3uImportOutcome = m3uOutcome,
                )
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun updateLabels(newLabels: BrowserLocalizedLabels) {
        if (labelsFlow.value != newLabels) {
            labelsFlow.value = newLabels
        }
    }

    fun selectSortMode(mode: LibrarySortMode) {
        val nav = navStateFlow.value
        val activeScope = nav.activeSortScope()
        val currentEffective = nav.optimisticSortModes[activeScope]
            ?: latestPersistedSortModes[activeScope]
            ?: LibrarySortMode.DEFAULT
        if (currentEffective == mode) return
        navStateFlow.update { current ->
            current.copy(
                sortGeneration = current.sortGeneration + 1,
                optimisticSortModes = current.optimisticSortModes + (activeScope to mode),
            )
        }
        viewModelScope.launch {
            libraryRepository.setSortMode(activeScope, mode)
        }
    }

    fun selectBrowseMode(mode: LibraryBrowseMode) {
        val current = navStateFlow.value
        if (current.browseMode == mode &&
            current.activeCategoryGroupId == null &&
            current.activeCategoryAlbumId == null &&
            current.activePlaylistId == null
        ) {
            return
        }
        clearSelection()
        navStateFlow.update { state ->
            val updatedStack = if (mode == LibraryBrowseMode.FOLDERS) {
                listOf(BrowserDestination.Folder(state.rootFolder))
            } else {
                state.backStack
            }
            val updatedAnchors = if (mode == LibraryBrowseMode.FOLDERS) emptyMap() else state.scrollAnchors
            state.copy(
                browseMode = mode,
                activeCategoryGroupId = null,
                activeCategoryAlbumId = null,
                activePlaylistId = null,
                backStack = updatedStack,
                scrollAnchors = updatedAnchors,
            )
        }
    }

    /**
     * Returns directly to the root Folders browse mode, clearing any nested folder/album stack or selection.
     */
    fun resetToFoldersRoot() {
        clearSelection()
        navStateFlow.update { state ->
            val rootStack = listOf(BrowserDestination.Folder(state.rootFolder))
            if (state.browseMode == LibraryBrowseMode.FOLDERS &&
                state.activeCategoryGroupId == null &&
                state.activeCategoryAlbumId == null &&
                state.activePlaylistId == null &&
                state.backStack == rootStack
            ) {
                return@update state
            }
            state.copy(
                browseMode = LibraryBrowseMode.FOLDERS,
                activeCategoryGroupId = null,
                activeCategoryAlbumId = null,
                activePlaylistId = null,
                backStack = rootStack,
                scrollAnchors = emptyMap(),
            )
        }
    }

    fun activePlaylistIdIfInDetail(): Long? =
        _uiState.value.takeIf { it.screenMode == BrowserScreenMode.PLAYLIST_DETAIL }?.activePlaylist?.id

    fun openPlaylist(playlistId: Long, currentScroll: ScrollAnchor) {
        clearSelection()
        navStateFlow.update { state ->
            state.copy(
                browseMode = LibraryBrowseMode.PLAYLISTS,
                categoryScrollAnchors = state.categoryScrollAnchors + ("cat:PLAYLISTS" to currentScroll),
                activePlaylistId = playlistId,
                activeCategoryGroupId = null,
                activeCategoryAlbumId = null,
            )
        }
    }

    fun createPlaylist(name: String, initialTracks: List<Track> = emptyList()) {
        val repo = playlistRepository ?: return
        viewModelScope.launch {
            repo.createPlaylist(name, initialTracks)
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        val repo = playlistRepository ?: return
        viewModelScope.launch {
            repo.renamePlaylist(playlistId, newName)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        val repo = playlistRepository ?: return
        if (navStateFlow.value.activePlaylistId == playlistId) {
            navStateFlow.update { it.copy(activePlaylistId = null) }
        }
        viewModelScope.launch {
            repo.deletePlaylist(playlistId)
        }
    }

    fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        val repo = playlistRepository ?: return
        viewModelScope.launch {
            repo.addTracksToPlaylist(playlistId, tracks)
        }
    }

    fun removePlaylistTrack(playlistId: Long, entryId: Long) {
        val repo = playlistRepository ?: return
        viewModelScope.launch {
            repo.removePlaylistTrack(playlistId, entryId)
        }
    }

    fun removeSelectedPlaylistEntries() {
        val repo = playlistRepository ?: return
        val state = _uiState.value
        val activePlaylist = state.activePlaylist ?: return
        val keys = state.selectedKeys
        val entryIds = activePlaylist.items
            .filter { "pitem:${it.entryId}" in keys }
            .map { it.entryId }
        if (entryIds.isEmpty()) return
        clearSelection()
        viewModelScope.launch {
            repo.removePlaylistTracks(activePlaylist.id, entryIds)
        }
    }

    fun importM3u(uri: Uri, fallbackName: String) {
        val repo = playlistRepository ?: return
        viewModelScope.launch {
            val outcome = repo.importM3u(uri, fallbackName)
            lastM3uImportOutcomeFlow.value = outcome
        }
    }

    fun dismissM3uImportOutcome() {
        lastM3uImportOutcomeFlow.value = null
    }

    fun openCategoryGroup(group: LibraryCategoryGroup, currentScroll: ScrollAnchor) {
        clearSelection()
        navStateFlow.update { state ->
            state.copy(
                categoryScrollAnchors = state.categoryScrollAnchors + ("cat:${state.browseMode.name}" to currentScroll),
                activeCategoryGroupId = group.id,
                activeCategoryAlbumId = null,
            )
        }
    }

    fun openFolder(folderPath: String, currentScroll: ScrollAnchor) {
        clearSelection()
        navStateFlow.update { state ->
            state.copy(
                browseMode = LibraryBrowseMode.FOLDERS,
                scrollAnchors = state.scrollAnchors + (state.currentDestination.stateKey to currentScroll),
                backStack = state.backStack + BrowserDestination.Folder(folderPath),
            )
        }
    }

    fun openAlbum(album: Album, currentScroll: ScrollAnchor) {
        clearSelection()
        navStateFlow.update { state ->
            if (state.browseMode != LibraryBrowseMode.FOLDERS) {
                val anchorKey = state.activeCategoryGroupId ?: "cat:${state.browseMode.name}"
                state.copy(
                    categoryScrollAnchors = state.categoryScrollAnchors + (anchorKey to currentScroll),
                    activeCategoryAlbumId = album.id,
                )
            } else {
                val parentPath = (state.currentDestination as? BrowserDestination.Folder)?.path
                    ?: state.rootFolder
                state.copy(
                    scrollAnchors = state.scrollAnchors + (state.currentDestination.stateKey to currentScroll),
                    backStack = state.backStack + BrowserDestination.AlbumDetail(
                        albumId = album.id,
                        parentFolderPath = parentPath,
                    ),
                )
            }
        }
    }

    fun openAlbumDirectly(album: Album, currentScroll: ScrollAnchor) {
        clearSelection()
        navStateFlow.update { state ->
            val parentPath = album.folderPath.substringBeforeLast('/', state.rootFolder)
            val newStack = buildList {
                add(BrowserDestination.Folder(state.rootFolder))
                if (!parentPath.equals(state.rootFolder, ignoreCase = true)) {
                    add(BrowserDestination.Folder(parentPath))
                }
                add(BrowserDestination.AlbumDetail(albumId = album.id, parentFolderPath = parentPath))
            }
            state.copy(
                browseMode = LibraryBrowseMode.FOLDERS,
                activeCategoryGroupId = null,
                activeCategoryAlbumId = null,
                backStack = newStack,
                scrollAnchors = state.scrollAnchors + (state.currentDestination.stateKey to currentScroll),
            )
        }
    }

    /**
     * Jumps from Now Playing directly to the Artist category page for [track].
     */
    fun openArtistForTrack(track: Track) {
        val artistGroupId = LibraryCategoryBuilder.artistGroupIdFor(track)
        clearSelection()
        navStateFlow.update { state ->
            state.copy(
                browseMode = LibraryBrowseMode.ARTISTS,
                activeCategoryGroupId = artistGroupId,
                activeCategoryAlbumId = null,
            )
        }
    }

    /**
     * Jumps from Now Playing directly to the Album detail page containing [track].
     */
    fun openAlbumForTrack(track: Track) {
        val tracks = cachedTracks
        if (tracks.isEmpty()) return
        val nav = navStateFlow.value
        val grouped = FolderAlbumGrouper.groupAlbums(
            currentFolder = nav.rootFolder,
            tracks = tracks,
            looseTracksLabel = labelsFlow.value.looseTracks,
            overriddenTrackIds = _uiState.value.overriddenTrackIds,
        )
        val matched = grouped.firstOrNull { album -> album.tracks.any { it.id == track.id } } ?: return
        clearSelection()
        navStateFlow.update { state ->
            state.copy(
                browseMode = LibraryBrowseMode.ALBUMS,
                activeCategoryGroupId = null,
                activeCategoryAlbumId = matched.id,
            )
        }
    }

    fun navigateUp(currentScroll: ScrollAnchor): Boolean {
        val snapshot = navStateFlow.value
        if (snapshot.browseMode != LibraryBrowseMode.FOLDERS) {
            clearSelection()
            if (snapshot.activePlaylistId != null) {
                navStateFlow.update { it.copy(activePlaylistId = null) }
                return true
            }
            if (snapshot.activeCategoryAlbumId != null) {
                navStateFlow.update { it.copy(activeCategoryAlbumId = null) }
                return true
            }
            if (snapshot.activeCategoryGroupId != null) {
                navStateFlow.update { it.copy(activeCategoryGroupId = null) }
                return true
            }
            return false
        }
        if (snapshot.backStack.size <= 1) return false
        clearSelection()
        navStateFlow.update { state ->
            if (state.backStack.size <= 1) {
                state
            } else {
                state.copy(
                    scrollAnchors = state.scrollAnchors + (state.currentDestination.stateKey to currentScroll),
                    backStack = state.backStack.dropLast(1),
                )
            }
        }
        return true
    }

    fun toggleFolderViewMode() {
        val state = navStateFlow.value
        val currentFolder = (state.currentDestination as? BrowserDestination.Folder)?.path ?: return
        if (currentFolder.equals(state.rootFolder, ignoreCase = true)) return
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

    fun selectHistoryTab(tab: HistoryTab) {
        clearSelection()
        navStateFlow.update { current ->
            if (current.activeHistoryTab == tab) current else current.copy(activeHistoryTab = tab)
        }
    }

    fun clearListeningHistory() {
        val repo = playHistoryRepository ?: return
        viewModelScope.launch {
            repo.clearHistory()
        }
    }

    fun resolveTracksForCurrentScope(): List<Track> {
        val state = _uiState.value
        val looseTracksLabel = labelsFlow.value.looseTracks
        return when (state.screenMode) {
            BrowserScreenMode.ALBUM_DETAIL -> state.activeAlbum?.tracks.orEmpty()
            BrowserScreenMode.GROUPED_ALBUMS -> state.albums.flatMap { it.tracks }
            BrowserScreenMode.ALL_TRACKS -> state.flatTracks
            BrowserScreenMode.CATEGORY_GROUPS -> state.categoryGroups.flatMap { it.tracks }
            BrowserScreenMode.PLAYLISTS -> state.playlists.flatMap { it.availableTracks }
            BrowserScreenMode.PLAYLIST_DETAIL -> state.activePlaylist?.availableTracks.orEmpty()
            BrowserScreenMode.HISTORY -> state.flatTracks
            BrowserScreenMode.TREE -> {
                val folder = state.currentFolderPath
                val scoped = FolderAlbumGrouper.groupAlbums(
                    currentFolder = folder,
                    tracks = cachedTracks,
                    looseTracksLabel = looseTracksLabel,
                    overriddenTrackIds = state.overriddenTrackIds,
                )
                scoped.flatMap { it.tracks }
            }
        }
    }

    fun resolveSelectedTracks(): List<Track> {
        val state = _uiState.value
        val keys = state.selectedKeys
        if (keys.isEmpty()) return emptyList()
        val looseTracksLabel = labelsFlow.value.looseTracks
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
            BrowserScreenMode.PLAYLISTS -> {
                state.playlists.filter { "playlist:${it.id}" in keys }.flatMap { it.availableTracks }
            }
            BrowserScreenMode.PLAYLIST_DETAIL -> {
                state.activePlaylist?.items.orEmpty()
                    .filter { "pitem:${it.entryId}" in keys }
                    .mapNotNull { it.track }
            }
            BrowserScreenMode.HISTORY -> {
                state.flatTracks.filter { "track:${it.id}" in keys }
            }
            BrowserScreenMode.TREE -> {
                val tracks = ArrayList<Track>()
                state.treeContent?.subfolders.orEmpty()
                    .filter { "folder:${it.path}" in keys }
                    .forEach { folder ->
                        tracks.addAll(
                            FolderAlbumGrouper.groupAlbums(
                                currentFolder = folder.path,
                                tracks = cachedTracks,
                                looseTracksLabel = looseTracksLabel,
                                overriddenTrackIds = state.overriddenTrackIds,
                            ).flatMap { it.tracks },
                        )
                    }
                state.treeContent?.directTracks.orEmpty()
                    .filter { "track:${it.id}" in keys }
                    .let { tracks.addAll(it) }
                tracks
            }
        }
    }

    private fun computeContentState(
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
                    canToggleViewMode = false,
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
                val mode = if (isRoot || !groupSubfoldersAsAlbums) {
                    FolderViewMode.FOLDER_TREE
                } else {
                    FolderViewMode.GROUPED_ALBUMS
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
                    val coverKey = if (tree.subfolders.any { it.coverTrackUri != null }) {
                        null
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
                        canToggleViewMode = !isRoot,
                        currentFolderViewMode = FolderViewMode.FOLDER_TREE,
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
                        canToggleViewMode = !isRoot,
                        currentFolderViewMode = FolderViewMode.GROUPED_ALBUMS,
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
    ): BrowserUiState {
        val browseMode = nav.browseMode
        val looseTracksLabel = labels.looseTracks
        val modeTitle = when (browseMode) {
            LibraryBrowseMode.PLAYLISTS -> labels.playlists
            LibraryBrowseMode.HISTORY -> labels.history
            LibraryBrowseMode.ALL_TRACKS -> labels.allTracks
            LibraryBrowseMode.ALBUMS -> labels.albums
            LibraryBrowseMode.ARTISTS -> labels.artists
            LibraryBrowseMode.GENRES -> labels.genres
            LibraryBrowseMode.YEARS -> labels.years
            LibraryBrowseMode.FOLDERS -> folderDisplayName(rootFolder, folderAliases)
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
                canToggleViewMode = false,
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
                    canToggleViewMode = false,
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
                canToggleViewMode = false,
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

        // Level 3: Album detail inside a category mode (Albums / Artist / Genre / Year)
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
                canToggleViewMode = false,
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

        // Level 2: Inside a specific Artist / Genre / Year group -> show its albums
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
                canToggleViewMode = false,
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

        // Level 1: Root of the selected browse mode
        val rootAnchor = nav.categoryScrollAnchors["cat:${browseMode.name}"] ?: ScrollAnchor()
        return when (browseMode) {
            LibraryBrowseMode.ALL_TRACKS -> {
                val sorted = if (sortMode == LibrarySortMode.DEFAULT) {
                    LibraryCategoryBuilder.buildAllTracks(tracks)
                } else {
                    LibrarySorter.sortTracks(tracks, sortMode)
                }
                val firstTrack = sorted.firstOrNull()
                BrowserUiState(
                    destinationKey = "cat:ALL_TRACKS",
                    browseMode = browseMode,
                    showBrowseModeBar = true,
                    screenMode = BrowserScreenMode.ALL_TRACKS,
                    title = modeTitle,
                    currentFolderPath = rootFolder,
                    canNavigateUp = false,
                    canToggleViewMode = false,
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
                BrowserUiState(
                    destinationKey = "cat:ALBUMS",
                    browseMode = browseMode,
                    showBrowseModeBar = true,
                    screenMode = BrowserScreenMode.GROUPED_ALBUMS,
                    title = modeTitle,
                    currentFolderPath = rootFolder,
                    canNavigateUp = false,
                    canToggleViewMode = false,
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
                BrowserUiState(
                    destinationKey = "cat:${browseMode.name}",
                    browseMode = browseMode,
                    showBrowseModeBar = true,
                    screenMode = BrowserScreenMode.CATEGORY_GROUPS,
                    title = modeTitle,
                    currentFolderPath = rootFolder,
                    canNavigateUp = false,
                    canToggleViewMode = false,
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
                )
            }

            LibraryBrowseMode.FOLDERS,
            LibraryBrowseMode.PLAYLISTS,
            LibraryBrowseMode.HISTORY,
            -> BrowserUiState()
        }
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

    private data class BrowserNavState(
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
        val optimisticSortModes: Map<LibrarySortScope, LibrarySortMode> = emptyMap(),
    ) {
        val currentDestination: BrowserDestination
            get() = backStack.last()

        val parentDestination: BrowserDestination?
            get() = if (backStack.size >= 2) backStack[backStack.size - 2] else null

        val canNavigateUp: Boolean
            get() = backStack.size > 1

        fun activeSortScope(): LibrarySortScope {
            val isAlbumDetail = (browseMode == LibraryBrowseMode.FOLDERS && currentDestination is BrowserDestination.AlbumDetail) ||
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

    private data class SelectionState(
        val active: Boolean = false,
        val keys: Set<String> = emptySet(),
    )
}
