package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track

enum class LibraryBrowseMode {
    FOLDERS,
    ALL_TRACKS,
    ALBUMS,
    ARTISTS,
    GENRES,
    YEARS,
}

data class LibraryCategoryGroup(
    val id: String,
    val title: String,
    val albumCount: Int,
    val trackCount: Int,
    val totalDurationMs: Long,
    val coverTrackUri: String?,
    val tracks: List<Track>,
    val sortYear: Int = 0,
)

/**
 * Pure-Kotlin aggregators for additional library browse modes
 * (All Tracks, Albums, Artists, Genres, Years), complementing FolderAlbumGrouper.
 */
object LibraryCategoryBuilder {

    fun buildAllTracks(tracks: List<Track>): List<Track> =
        tracks.sortedWith(
            Comparator { a, b ->
                val titleCmp = NaturalSort.compare(a.title, b.title)
                if (titleCmp != 0) return@Comparator titleCmp
                val artistCmp = NaturalSort.compare(a.effectiveArtist, b.effectiveArtist)
                if (artistCmp != 0) return@Comparator artistCmp
                a.id.compareTo(b.id)
            },
        )

    fun buildAllAlbums(
        tracks: List<Track>,
        rootFolder: String,
        looseTracksLabel: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    ): List<Album> {
        val grouped = FolderAlbumGrouper.groupAlbums(rootFolder, tracks, looseTracksLabel)
        return grouped.sortedWith(
            Comparator { a, b ->
                val looseCmp = a.isLooseTracks.compareTo(b.isLooseTracks)
                if (looseCmp != 0) return@Comparator looseCmp
                val titleCmp = NaturalSort.compare(a.title, b.title)
                if (titleCmp != 0) return@Comparator titleCmp
                NaturalSort.compare(a.artistName, b.artistName)
            },
        )
    }

    fun buildArtists(
        tracks: List<Track>,
        unknownLabel: String = "Chưa rõ nghệ sĩ",
    ): List<LibraryCategoryGroup> {
        val buckets = LinkedHashMap<String, MutableList<Track>>()
        val displayNames = HashMap<String, String>()
        for (track in tracks) {
            val raw = track.effectiveArtist.trim()
            val key = if (raw.isEmpty()) UNKNOWN_KEY else raw.lowercase()
            displayNames.putIfAbsent(key, raw.ifEmpty { unknownLabel })
            buckets.getOrPut(key) { ArrayList() }.add(track)
        }
        return buckets.entries.map { (key, list) ->
            toCategoryGroup(
                id = "artist:$key",
                title = displayNames[key] ?: unknownLabel,
                tracks = list,
            )
        }.sortedWith(
            Comparator { a, b ->
                val aUnknown = a.id == "artist:$UNKNOWN_KEY"
                val bUnknown = b.id == "artist:$UNKNOWN_KEY"
                if (aUnknown != bUnknown) return@Comparator if (aUnknown) 1 else -1
                NaturalSort.compare(a.title, b.title)
            },
        )
    }

    fun buildGenres(
        tracks: List<Track>,
        unknownLabel: String = "Chưa rõ thể loại",
    ): List<LibraryCategoryGroup> {
        val buckets = LinkedHashMap<String, MutableList<Track>>()
        val displayNames = HashMap<String, String>()
        for (track in tracks) {
            val genres = splitGenres(track.genre)
            if (genres.isEmpty()) {
                displayNames.putIfAbsent(UNKNOWN_KEY, unknownLabel)
                buckets.getOrPut(UNKNOWN_KEY) { ArrayList() }.add(track)
            } else {
                for (g in genres) {
                    val key = g.lowercase()
                    displayNames.putIfAbsent(key, g)
                    buckets.getOrPut(key) { ArrayList() }.add(track)
                }
            }
        }
        return buckets.entries.map { (key, list) ->
            toCategoryGroup(
                id = "genre:$key",
                title = displayNames[key] ?: unknownLabel,
                tracks = list,
            )
        }.sortedWith(
            Comparator { a, b ->
                val aUnknown = a.id == "genre:$UNKNOWN_KEY"
                val bUnknown = b.id == "genre:$UNKNOWN_KEY"
                if (aUnknown != bUnknown) return@Comparator if (aUnknown) 1 else -1
                NaturalSort.compare(a.title, b.title)
            },
        )
    }

    fun buildYears(
        tracks: List<Track>,
        unknownLabel: String = "Chưa rõ năm",
    ): List<LibraryCategoryGroup> {
        val buckets = LinkedHashMap<Int, MutableList<Track>>()
        for (track in tracks) {
            val y = if (track.year in 1900..2099) track.year else 0
            buckets.getOrPut(y) { ArrayList() }.add(track)
        }
        return buckets.entries.map { (year, list) ->
            toCategoryGroup(
                id = "year:$year",
                title = if (year > 0) year.toString() else unknownLabel,
                tracks = list,
                sortYear = year,
            )
        }.sortedWith(
            Comparator { a, b ->
                val aUnknown = a.sortYear == 0
                val bUnknown = b.sortYear == 0
                if (aUnknown != bUnknown) return@Comparator if (aUnknown) 1 else -1
                // Newest years first (2025 -> 2023 -> 1972)
                b.sortYear.compareTo(a.sortYear)
            },
        )
    }

    fun buildAlbumsForGroup(
        groupTracks: List<Track>,
        rootFolder: String,
        looseTracksLabel: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    ): List<Album> = FolderAlbumGrouper.groupAlbums(rootFolder, groupTracks, looseTracksLabel)

    fun splitGenres(rawGenre: String): List<String> {
        val trimmed = rawGenre.trim()
        if (trimmed.isEmpty()) return emptyList()
        return trimmed.split(';', '/', '|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    private fun toCategoryGroup(
        id: String,
        title: String,
        tracks: List<Track>,
        sortYear: Int = 0,
    ): LibraryCategoryGroup {
        val distinctAlbums = tracks.mapTo(HashSet()) { it.relativeFolderPath.lowercase() }.size
        val duration = tracks.sumOf { it.durationMs }
        return LibraryCategoryGroup(
            id = id,
            title = title,
            albumCount = distinctAlbums,
            trackCount = tracks.size,
            totalDurationMs = duration,
            coverTrackUri = tracks.firstOrNull()?.contentUri,
            tracks = tracks,
            sortYear = sortYear,
        )
    }

    private const val UNKNOWN_KEY = "__unknown__"
}
