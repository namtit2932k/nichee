package com.namnh.nichee.feature.browser

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.FavoriteTrackEntity
import com.namnh.nichee.data.db.PlayHistoryEntity
import com.namnh.nichee.data.library.FavoritesRepository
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
import com.namnh.nichee.domain.PlaylistSummary
import com.namnh.nichee.domain.ScrollAnchor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BrowserLocalizedLabels(
    val looseTracks: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    val favorites: String = "Favorites",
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

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModel(
    private val libraryRepository: LibraryRepository,
    private val playlistRepository: PlaylistRepository? = null,
    private val playHistoryRepository: PlayHistoryRepository? = null,
    private val favoritesRepository: FavoritesRepository? = null,
    initialLabels: BrowserLocalizedLabels = BrowserLocalizedLabels(),
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val labelsFlow = MutableStateFlow(initialLabels)
    private val navStateFlow = MutableStateFlow(BrowserNavState())
    private val optimisticSortModesFlow = MutableStateFlow<Map<LibrarySortScope, LibrarySortMode>>(emptyMap())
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
            // Resolve effective sortMode upstream with distinctUntilChanged so clearing an optimistic
            // override after DataStore catches up NEVER triggers a redundant 2nd/3rd 20k-track re-sort.
            val navAndSortFlow = combine(
                navStateFlow,
                libraryRepository.sortModesByScopeFlow,
                optimisticSortModesFlow,
            ) { nav, persistedModes, optimisticModes ->
                latestPersistedSortModes = persistedModes
                if (optimisticModes.isNotEmpty()) {
                    val remaining = optimisticModes.filter { (scope, optMode) ->
                        (persistedModes[scope] ?: LibrarySortMode.DEFAULT) != optMode
                    }
                    if (remaining.size != optimisticModes.size) {
                        optimisticSortModesFlow.compareAndSet(optimisticModes, remaining)
                    }
                }
                val sortScope = nav.activeSortScope()
                val effectiveSortMode = optimisticModes[sortScope]
                    ?: persistedModes[sortScope]
                    ?: LibrarySortMode.DEFAULT
                nav to effectiveSortMode
            }.distinctUntilChanged()

            val overridesFlow = combine(
                libraryRepository.folderAliasesFlow,
                libraryRepository.overriddenTrackIdsFlow,
            ) { aliases, overriddenIds ->
                aliases to overriddenIds
            }

            val playlistsFlow = playlistRepository?.playlistsFlow ?: flowOf(emptyList())
            val historyFlow = playHistoryRepository?.entriesFlow ?: flowOf(emptyList())
            val favoritesFlow = favoritesRepository?.entriesFlow ?: flowOf(emptyList())
            val favoriteKeysFlow = favoritesRepository?.favoriteKeysFlow ?: flowOf(emptySet())

            // H-01: Only feed play-history, playlist & favorite emissions into the heavy library-grouping
            // pipeline while viewing History / Playlists / Favorites so background writes NEVER re-group
            // or re-sort the entire library on Folders / Albums / All tracks / Artists / Genres / Years.
            val activeModeFlow = navStateFlow.map { it.browseMode }.distinctUntilChanged()
            val scopedPlaylistsFlow = activeModeFlow
                .flatMapLatest { mode ->
                    if (mode == LibraryBrowseMode.PLAYLISTS) playlistsFlow else flowOf(emptyList())
                }
                .distinctUntilChanged()
            val scopedHistoryFlow = activeModeFlow
                .flatMapLatest { mode ->
                    if (mode == LibraryBrowseMode.HISTORY) historyFlow else flowOf(emptyList())
                }
                .distinctUntilChanged()
            val scopedFavoritesFlow = activeModeFlow
                .flatMapLatest { mode ->
                    if (mode == LibraryBrowseMode.FAVORITES) favoritesFlow else flowOf(emptyList())
                }
                .distinctUntilChanged()
            val scopedAuxFlow = combine(
                scopedPlaylistsFlow,
                scopedHistoryFlow,
                scopedFavoritesFlow,
            ) { p, h, f -> Triple(p, h, f) }

            // Heavy grouping / sorting pipeline runs off Main and never re-runs on selection, scan ticks,
            // or background play-history/favorite writes outside their respective tabs.
            val contentFlow = combine(
                libraryRepository.libraryTracksFlow,
                libraryRepository.rootFolderFlow,
                libraryRepository.groupSubfoldersAsAlbumsFlow,
                navAndSortFlow,
                labelsFlow,
                overridesFlow,
                scopedAuxFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val tracks = values[0] as List<Track>
                val rootFolder = values[1] as String
                val groupSubfoldersAsAlbums = values[2] as Boolean

                @Suppress("UNCHECKED_CAST")
                val navAndSort = values[3] as Pair<BrowserNavState, LibrarySortMode>
                val rawNav = navAndSort.first
                val effectiveSortMode = navAndSort.second
                val labels = values[4] as BrowserLocalizedLabels

                @Suppress("UNCHECKED_CAST")
                val overrides = values[5] as Pair<Map<String, String>, Set<Long>>

                @Suppress("UNCHECKED_CAST")
                val aux = values[6] as Triple<
                    List<PlaylistSummary>,
                    List<PlayHistoryEntity>,
                    List<FavoriteTrackEntity>,
                    >
                val playlists = aux.first
                val historyRows = aux.second
                val favoriteRows = aux.third

                cachedTracks = tracks

                val nav = if (!rawNav.rootFolder.equals(rootFolder, ignoreCase = true)) {
                    val resetNav = rawNav.resetForRoot(rootFolder)
                    navStateFlow.compareAndSet(rawNav, resetNav)
                    resetNav
                } else {
                    rawNav
                }

                BrowserContentAssembler.computeContentState(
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
                    favoriteRows = favoriteRows,
                )
            }.flowOn(defaultDispatcher)

            val outerAuxFlow = combine(
                playlistsFlow,
                favoriteKeysFlow,
                selectionState,
                libraryRepository.scanProgress,
                lastM3uImportOutcomeFlow,
            ) { allPlaylists, favoriteKeys, selection, scanProgress, m3uOutcome ->
                OuterBrowserAux(
                    allPlaylists = allPlaylists,
                    favoriteKeys = favoriteKeys,
                    selection = selection,
                    scanProgress = scanProgress,
                    m3uOutcome = m3uOutcome,
                )
            }

            combine(contentFlow, outerAuxFlow) { content, aux ->
                content.copy(
                    playlists = if (content.browseMode == LibraryBrowseMode.PLAYLISTS) {
                        content.playlists
                    } else {
                        aux.allPlaylists
                    },
                    favoriteStableKeys = aux.favoriteKeys,
                    isSelectionMode = aux.selection.active,
                    selectedKeys = aux.selection.keys,
                    scanProgress = aux.scanProgress,
                    lastM3uImportOutcome = aux.m3uOutcome,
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
        val currentEffective = optimisticSortModesFlow.value[activeScope]
            ?: latestPersistedSortModes[activeScope]
            ?: LibrarySortMode.DEFAULT
        if (currentEffective == mode) return
        optimisticSortModesFlow.update { it + (activeScope to mode) }
        navStateFlow.update { current ->
            current.copy(sortGeneration = current.sortGeneration + 1)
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
     * Resolves off the Main thread using a folder-narrowed fast path for 20k-track libraries.
     */
    fun openAlbumForTrack(track: Track) {
        val tracks = cachedTracks
        if (tracks.isEmpty()) return
        val rootFolder = navStateFlow.value.rootFolder
        val looseTracksLabel = labelsFlow.value.looseTracks
        val overriddenIds = _uiState.value.overriddenTrackIds
        viewModelScope.launch {
            val matchedAlbumId = withContext(defaultDispatcher) {
                BrowserContentAssembler.findAlbumIdForTrack(
                    track = track,
                    rootFolder = rootFolder,
                    allTracks = tracks,
                    looseTracksLabel = looseTracksLabel,
                    overriddenTrackIds = overriddenIds,
                )
            } ?: return@launch
            clearSelection()
            navStateFlow.update { state ->
                state.copy(
                    browseMode = LibraryBrowseMode.ALBUMS,
                    activeCategoryGroupId = null,
                    activeCategoryAlbumId = matchedAlbumId,
                )
            }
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

    fun saveAlbumMetadata(trackIds: List<Long>, albumTitle: String, albumArtist: String, year: Int, genre: String) {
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

    fun toggleFavorite(stableKey: String) {
        val repo = favoritesRepository ?: return
        viewModelScope.launch {
            repo.toggleFavorite(stableKey)
        }
    }

    fun resolveFolderTracks(folderPath: String): List<Track> = BrowserContentAssembler.resolveFolderTracksFast(
        folderPaths = listOf(folderPath),
        allTracks = cachedTracks,
        looseTracksLabel = labelsFlow.value.looseTracks,
        overriddenTrackIds = _uiState.value.overriddenTrackIds,
    )

    fun resolveFolderTracksAsync(folderPath: String, onResolved: (List<Track>) -> Unit) {
        val tracksSnapshot = cachedTracks
        val looseLabel = labelsFlow.value.looseTracks
        val overriddenIds = _uiState.value.overriddenTrackIds
        viewModelScope.launch {
            val resolved = withContext(defaultDispatcher) {
                BrowserContentAssembler.resolveFolderTracksFast(
                    folderPaths = listOf(folderPath),
                    allTracks = tracksSnapshot,
                    looseTracksLabel = looseLabel,
                    overriddenTrackIds = overriddenIds,
                )
            }
            onResolved(resolved)
        }
    }

    fun resolveTracksForCurrentScopeAsync(onResolved: (List<Track>, Long?) -> Unit) {
        val state = _uiState.value
        val playlistId = activePlaylistIdIfInDetail()
        if (state.screenMode != BrowserScreenMode.TREE) {
            onResolved(resolveTracksForCurrentScope(), playlistId)
            return
        }
        val tracksSnapshot = cachedTracks
        val looseLabel = labelsFlow.value.looseTracks
        viewModelScope.launch {
            val resolved = withContext(defaultDispatcher) {
                BrowserContentAssembler.resolveFolderTracksFast(
                    folderPaths = listOf(state.currentFolderPath),
                    allTracks = tracksSnapshot,
                    looseTracksLabel = looseLabel,
                    overriddenTrackIds = state.overriddenTrackIds,
                )
            }
            onResolved(resolved, playlistId)
        }
    }

    fun resolveSelectedTracksAsync(onResolved: (List<Track>) -> Unit) {
        val state = _uiState.value
        if (state.selectedKeys.isEmpty()) {
            onResolved(emptyList())
            return
        }
        if (state.screenMode != BrowserScreenMode.TREE) {
            onResolved(resolveSelectedTracks())
            return
        }
        val tracksSnapshot = cachedTracks
        val looseLabel = labelsFlow.value.looseTracks
        val keys = state.selectedKeys
        viewModelScope.launch {
            val resolved = withContext(defaultDispatcher) {
                val selectedFolders = state.treeContent?.subfolders.orEmpty()
                    .filter { "folder:${it.path}" in keys }
                    .map { it.path }
                val tracks = ArrayList<Track>(
                    BrowserContentAssembler.resolveFolderTracksFast(
                        folderPaths = selectedFolders,
                        allTracks = tracksSnapshot,
                        looseTracksLabel = looseLabel,
                        overriddenTrackIds = state.overriddenTrackIds,
                    ),
                )
                state.treeContent?.directTracks.orEmpty()
                    .filter { "track:${it.id}" in keys }
                    .let { tracks.addAll(it) }
                tracks
            }
            onResolved(resolved)
        }
    }

    fun resolveTracksForCurrentScope(): List<Track> {
        val state = _uiState.value
        val looseTracksLabel = labelsFlow.value.looseTracks
        return when (state.screenMode) {
            BrowserScreenMode.ALBUM_DETAIL -> state.activeAlbum?.tracks.orEmpty()
            BrowserScreenMode.GROUPED_ALBUMS -> state.albums.flatMap { it.tracks }
            BrowserScreenMode.ALL_TRACKS,
            BrowserScreenMode.FAVORITES,
            -> state.flatTracks
            BrowserScreenMode.CATEGORY_GROUPS -> state.categoryGroups.flatMap { it.tracks }
            BrowserScreenMode.PLAYLISTS -> state.playlists.flatMap { it.availableTracks }
            BrowserScreenMode.PLAYLIST_DETAIL -> state.activePlaylist?.availableTracks.orEmpty()
            BrowserScreenMode.HISTORY -> state.flatTracks
            BrowserScreenMode.TREE -> BrowserContentAssembler.resolveFolderTracksFast(
                folderPaths = listOf(state.currentFolderPath),
                allTracks = cachedTracks,
                looseTracksLabel = looseTracksLabel,
                overriddenTrackIds = state.overriddenTrackIds,
            )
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
            BrowserScreenMode.ALL_TRACKS,
            BrowserScreenMode.FAVORITES,
            -> {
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
                val selectedFolders = state.treeContent?.subfolders.orEmpty()
                    .filter { "folder:${it.path}" in keys }
                    .map { it.path }
                val tracks = ArrayList<Track>(
                    BrowserContentAssembler.resolveFolderTracksFast(
                        folderPaths = selectedFolders,
                        allTracks = cachedTracks,
                        looseTracksLabel = looseTracksLabel,
                        overriddenTrackIds = state.overriddenTrackIds,
                    ),
                )
                state.treeContent?.directTracks.orEmpty()
                    .filter { "track:${it.id}" in keys }
                    .let { tracks.addAll(it) }
                tracks
            }
        }
    }

    private data class SelectionState(val active: Boolean = false, val keys: Set<String> = emptySet())

    private data class OuterBrowserAux(
        val allPlaylists: List<PlaylistSummary>,
        val favoriteKeys: Set<String>,
        val selection: SelectionState,
        val scanProgress: com.namnh.nichee.core.model.ScanProgress,
        val m3uOutcome: M3uImportOutcome?,
    )
}
