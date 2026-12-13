package com.namnh.nichee.feature.browser

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderTreeContent
import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.library.FolderViewMode
import com.namnh.nichee.domain.LibraryBrowseMode
import com.namnh.nichee.domain.LibraryCategoryGroup
import com.namnh.nichee.domain.ScrollAnchor

enum class BrowserScreenMode {
    TREE,
    GROUPED_ALBUMS,
    ALBUM_DETAIL,
    ALL_TRACKS,
    CATEGORY_GROUPS,
}

data class BrowserUiState(
    val destinationKey: String = "folder:Music",
    val browseMode: LibraryBrowseMode = LibraryBrowseMode.FOLDERS,
    val showBrowseModeBar: Boolean = true,
    val screenMode: BrowserScreenMode = BrowserScreenMode.TREE,
    val title: String = "Music",
    val parentTitle: String? = null,
    val currentFolderPath: String = "Music",
    val canNavigateUp: Boolean = false,
    val canToggleViewMode: Boolean = false,
    val currentFolderViewMode: FolderViewMode = FolderViewMode.GROUPED_ALBUMS,
    val headerCoverUri: String? = null,
    val trackCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val treeContent: FolderTreeContent? = null,
    val albums: List<Album> = emptyList(),
    val activeAlbum: Album? = null,
    val flatTracks: List<Track> = emptyList(),
    val categoryGroups: List<LibraryCategoryGroup> = emptyList(),
    val isSelectionMode: Boolean = false,
    val selectedKeys: Set<String> = emptySet(),
    val scanProgress: ScanProgress = ScanProgress(),
    val pendingScrollAnchor: ScrollAnchor = ScrollAnchor(),
    val scrollRestoreToken: Int = 0,
    val folderAliases: Map<String, String> = emptyMap(),
    val overriddenTrackIds: Set<Long> = emptySet(),
) {
    val allVisibleTracks: List<Track>
        get() = when (screenMode) {
            BrowserScreenMode.ALBUM_DETAIL -> activeAlbum?.tracks.orEmpty()
            BrowserScreenMode.GROUPED_ALBUMS -> albums.flatMap { it.tracks }
            BrowserScreenMode.TREE -> treeContent?.directTracks.orEmpty()
            BrowserScreenMode.ALL_TRACKS -> flatTracks
            BrowserScreenMode.CATEGORY_GROUPS -> categoryGroups.flatMap { it.tracks }
        }
}
