package com.namnh.nichee.feature.browser

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderTreeContent
import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.library.M3uImportOutcome
import com.namnh.nichee.domain.AlphabetIndex
import com.namnh.nichee.domain.HistoryTab
import com.namnh.nichee.domain.LibraryBrowseMode
import com.namnh.nichee.domain.LibraryCategoryGroup
import com.namnh.nichee.domain.LibrarySortMode
import com.namnh.nichee.domain.ListeningStatsSummary
import com.namnh.nichee.domain.PlayedTrackEntry
import com.namnh.nichee.domain.PlaylistSummary
import com.namnh.nichee.domain.ScrollAnchor

enum class BrowserScreenMode {
    TREE,
    GROUPED_ALBUMS,
    ALBUM_DETAIL,
    ALL_TRACKS,
    FAVORITES,
    CATEGORY_GROUPS,
    PLAYLISTS,
    PLAYLIST_DETAIL,
    HISTORY,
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
    val headerCoverUri: String? = null,
    val headerCoverCacheKey: String? = null,
    val trackCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val treeContent: FolderTreeContent? = null,
    val albums: List<Album> = emptyList(),
    val activeAlbum: Album? = null,
    val flatTracks: List<Track> = emptyList(),
    val categoryGroups: List<LibraryCategoryGroup> = emptyList(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val activePlaylist: PlaylistSummary? = null,
    val lastM3uImportOutcome: M3uImportOutcome? = null,
    val activeHistoryTab: HistoryTab = HistoryTab.RECENTLY_PLAYED,
    val historyStats: ListeningStatsSummary = ListeningStatsSummary(),
    val historyEntries: List<PlayedTrackEntry> = emptyList(),
    val isSelectionMode: Boolean = false,
    val selectedKeys: Set<String> = emptySet(),
    val scanProgress: ScanProgress = ScanProgress(),
    val pendingScrollAnchor: ScrollAnchor = ScrollAnchor(),
    val folderAliases: Map<String, String> = emptyMap(),
    val overriddenTrackIds: Set<Long> = emptySet(),
    val favoriteStableKeys: Set<String> = emptySet(),
    val sortMode: LibrarySortMode = LibrarySortMode.DEFAULT,
    val sortGeneration: Int = 0,
    val baseAlphabetIndex: AlphabetIndex = AlphabetIndex(emptyList()),
)
