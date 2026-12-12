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
import com.namnh.nichee.domain.ScrollAnchor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

class BrowserViewModel(
    private val libraryRepository: LibraryRepository,
    private val looseTracksLabel: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val history = BrowserNavigationHistory(LibraryPreferences.DEFAULT_ROOT_FOLDER)
    private var lastKnownRoot = LibraryPreferences.DEFAULT_ROOT_FOLDER
    private var scrollToken = 0

    private val navTrigger = MutableStateFlow(0)
    private val selectionState = MutableStateFlow(SelectionState())

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private var cachedTracks: List<Track> = emptyList()

    init {
        viewModelScope.launch {
            combine(
                libraryRepository.libraryTracksFlow,
                libraryRepository.rootFolderFlow,
                libraryRepository.folderViewModesFlow,
                libraryRepository.scanProgress,
                navTrigger,
                selectionState,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val tracks = values[0] as List<Track>
                val rootFolder = values[1] as String
                @Suppress("UNCHECKED_CAST")
                val viewModes = values[2] as Map<String, FolderViewMode>
                val scanProgress = values[3] as com.namnh.nichee.core.model.ScanProgress
                val selection = values[5] as SelectionState

                cachedTracks = tracks
                if (rootFolder != lastKnownRoot) {
                    lastKnownRoot = rootFolder
                    history.resetToRoot(rootFolder)
                    scrollToken++
                }

                computeUiState(
                    tracks = tracks,
                    rootFolder = rootFolder,
                    viewModes = viewModes,
                    scanProgress = scanProgress,
                    selection = selection,
                )
            }
                .flowOn(defaultDispatcher)
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    fun openFolder(folderPath: String, currentScroll: ScrollAnchor) {
        clearSelection()
        history.openFolder(folderPath, currentScroll)
        scrollToken++
        navTrigger.value++
    }

    fun openAlbum(album: Album, currentScroll: ScrollAnchor) {
        clearSelection()
        val parentPath = (history.current as? BrowserDestination.Folder)?.path ?: lastKnownRoot
        history.openAlbum(albumId = album.id, parentFolderPath = parentPath, currentScroll = currentScroll)
        scrollToken++
        navTrigger.value++
    }

    fun openAlbumDirectly(album: Album, currentScroll: ScrollAnchor) {
        clearSelection()
        val parentPath = album.folderPath.substringBeforeLast('/', lastKnownRoot)
        history.openAlbum(albumId = album.id, parentFolderPath = parentPath, currentScroll = currentScroll)
        scrollToken++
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
        history.resetToRoot(lastKnownRoot)
        if (!targetParent.equals(lastKnownRoot, ignoreCase = true)) {
            history.openFolder(targetParent, ScrollAnchor())
        }
        history.openAlbum(albumId = matched.id, parentFolderPath = targetParent, currentScroll = ScrollAnchor())
        scrollToken++
        navTrigger.value++
    }

    fun navigateUp(currentScroll: ScrollAnchor): Boolean {
        if (!history.canNavigateUp) return false
        clearSelection()
        history.navigateUp(currentScroll)
        scrollToken++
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
            BrowserScreenMode.GROUPED_ALBUMS -> {
                state.albums.filter { "album:${it.id}" in keys }.flatMap { it.tracks }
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
    ): BrowserUiState {
        val destination = history.current
        val parentLabel = when (val parent = history.parent) {
            is BrowserDestination.Folder -> folderDisplayName(parent.path)
            is BrowserDestination.AlbumDetail -> folderDisplayName(parent.parentFolderPath)
            null -> null
        }

        return when (destination) {
            is BrowserDestination.AlbumDetail -> {
                val grouped = FolderAlbumGrouper.groupAlbums(
                    currentFolder = destination.parentFolderPath,
                    tracks = tracks,
                    looseTracksLabel = looseTracksLabel,
                )
                val album = grouped.firstOrNull { it.id == destination.albumId }
                    ?: FolderAlbumGrouper.groupAlbums(rootFolder, tracks, looseTracksLabel)
                        .firstOrNull { it.id == destination.albumId }

                BrowserUiState(
                    destinationKey = destination.stateKey,
                    screenMode = BrowserScreenMode.ALBUM_DETAIL,
                    title = album?.title ?: folderDisplayName(destination.albumId),
                    parentTitle = parentLabel ?: folderDisplayName(destination.parentFolderPath),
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
                    scrollRestoreToken = scrollToken,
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
                    val tree = FolderAlbumGrouper.buildFolderTree(destination.path, tracks)
                    val cover = tree.subfolders.firstOrNull { it.coverTrackUri != null }?.coverTrackUri
                        ?: tree.directTracks.firstOrNull()?.contentUri
                    BrowserUiState(
                        destinationKey = destination.stateKey,
                        screenMode = BrowserScreenMode.TREE,
                        title = folderDisplayName(destination.path),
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
                        scrollRestoreToken = scrollToken,
                    )
                } else {
                    val albums = FolderAlbumGrouper.groupAlbums(destination.path, tracks, looseTracksLabel)
                    val totalTracks = albums.sumOf { it.trackCount }
                    val totalDuration = albums.sumOf { it.totalDurationMs }
                    val cover = albums.firstOrNull { it.coverTrackUri != null }?.coverTrackUri
                    BrowserUiState(
                        destinationKey = destination.stateKey,
                        screenMode = BrowserScreenMode.GROUPED_ALBUMS,
                        title = folderDisplayName(destination.path),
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
                        scrollRestoreToken = scrollToken,
                    )
                }
            }
        }
    }

    private fun folderDisplayName(path: String): String =
        path.substringAfterLast('/').ifBlank { "Music" }

    private data class SelectionState(
        val active: Boolean = false,
        val keys: Set<String> = emptySet(),
    )
}
