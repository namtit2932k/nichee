package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderNode
import com.namnh.nichee.core.model.Track

enum class LibrarySortMode {
    DEFAULT,
    NAME_ASC,
    NAME_DESC,
    YEAR_DESC,
    YEAR_ASC,
    DURATION_DESC,
    TRACK_COUNT_DESC,
}

object LibrarySorter {

    fun sortFolders(folders: List<FolderNode>, mode: LibrarySortMode): List<FolderNode> = when (mode) {
        LibrarySortMode.DEFAULT -> folders
        LibrarySortMode.NAME_ASC -> folders.sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }
        LibrarySortMode.NAME_DESC -> folders.sortedWith { a, b -> NaturalSort.compare(b.name, a.name) }
        LibrarySortMode.DURATION_DESC -> folders.sortedWith(
            compareByDescending<FolderNode> { it.totalDurationMs }
                .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) },
        )
        LibrarySortMode.TRACK_COUNT_DESC -> folders.sortedWith(
            compareByDescending<FolderNode> { it.trackCount }
                .thenComparator { a, b -> NaturalSort.compare(a.name, b.name) },
        )
        LibrarySortMode.YEAR_DESC, LibrarySortMode.YEAR_ASC -> folders
    }

    fun sortAlbums(albums: List<Album>, mode: LibrarySortMode): List<Album> = when (mode) {
        LibrarySortMode.DEFAULT -> albums
        LibrarySortMode.NAME_ASC -> albums.sortedWith { a, b -> NaturalSort.compare(a.title, b.title) }
        LibrarySortMode.NAME_DESC -> albums.sortedWith { a, b -> NaturalSort.compare(b.title, a.title) }
        LibrarySortMode.YEAR_DESC -> albums.sortedWith(
            compareByDescending<Album> { if (it.year > 0) it.year else Int.MIN_VALUE }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
        LibrarySortMode.YEAR_ASC -> albums.sortedWith(
            compareBy<Album> { if (it.year > 0) it.year else Int.MAX_VALUE }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
        LibrarySortMode.DURATION_DESC -> albums.sortedWith(
            compareByDescending<Album> { it.totalDurationMs }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
        LibrarySortMode.TRACK_COUNT_DESC -> albums.sortedWith(
            compareByDescending<Album> { it.trackCount }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
    }

    fun sortTracks(tracks: List<Track>, mode: LibrarySortMode): List<Track> = when (mode) {
        LibrarySortMode.DEFAULT -> tracks
        LibrarySortMode.NAME_ASC -> tracks.sortedWith { a, b -> NaturalSort.compare(a.title, b.title) }
        LibrarySortMode.NAME_DESC -> tracks.sortedWith { a, b -> NaturalSort.compare(b.title, a.title) }
        LibrarySortMode.YEAR_DESC -> tracks.sortedWith(
            compareByDescending<Track> { if (it.year > 0) it.year else Int.MIN_VALUE }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
        LibrarySortMode.YEAR_ASC -> tracks.sortedWith(
            compareBy<Track> { if (it.year > 0) it.year else Int.MAX_VALUE }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
        LibrarySortMode.DURATION_DESC, LibrarySortMode.TRACK_COUNT_DESC -> tracks.sortedWith(
            compareByDescending<Track> { it.durationMs }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
    }

    fun sortCategoryGroups(
        groups: List<LibraryCategoryGroup>,
        mode: LibrarySortMode,
    ): List<LibraryCategoryGroup> = when (mode) {
        LibrarySortMode.DEFAULT -> groups
        LibrarySortMode.NAME_ASC -> groups.sortedWith { a, b -> NaturalSort.compare(a.title, b.title) }
        LibrarySortMode.NAME_DESC -> groups.sortedWith { a, b -> NaturalSort.compare(b.title, a.title) }
        LibrarySortMode.DURATION_DESC -> groups.sortedWith(
            compareByDescending<LibraryCategoryGroup> { it.totalDurationMs }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
        LibrarySortMode.TRACK_COUNT_DESC -> groups.sortedWith(
            compareByDescending<LibraryCategoryGroup> { it.trackCount }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
        LibrarySortMode.YEAR_DESC -> groups.sortedWith(
            compareByDescending<LibraryCategoryGroup> { it.tracks.maxOfOrNull { t -> t.year } ?: 0 }
                .thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
        LibrarySortMode.YEAR_ASC -> groups.sortedWith(
            compareBy<LibraryCategoryGroup> { grp ->
                grp.tracks.mapNotNull { it.year.takeIf { y -> y > 0 } }.minOrNull() ?: Int.MAX_VALUE
            }.thenComparator { a, b -> NaturalSort.compare(a.title, b.title) },
        )
    }
}
