package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track
import java.text.Normalizer

data class LibrarySearchResult(
    val query: String = "",
    val albums: List<Album> = emptyList(),
    val tracks: List<Track> = emptyList(),
)

/**
 * Pre-normalized in-memory index built once per library snapshot so keystrokes match in <2ms
 * with zero per-keystroke Unicode normalization or album re-grouping.
 */
class LibrarySearchIndex(
    val trackEntries: List<IndexedTrack>,
    val albumEntries: List<IndexedAlbum>,
) {
    class IndexedTrack(val track: Track, val blob: String)
    class IndexedAlbum(val album: Album, val blob: String)
}

/**
 * Pure-Kotlin local search engine across tracks and grouped albums.
 * Uses Unicode diacritic folding so Vietnamese Telex / accented and unaccented queries both match.
 * Caps UI result lists so 10,000+ track libraries stay instant.
 */
object LibrarySearchEngine {

    private const val MAX_ALBUMS = 40
    private const val MAX_TRACKS = 100
    private val COMBINING_MARKS_REGEX = Regex("\\p{Mn}+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun buildIndex(
        rootFolder: String,
        tracks: List<Track>,
        looseTracksLabel: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
        overriddenTrackIds: Set<Long> = emptySet(),
    ): LibrarySearchIndex {
        val indexedTracks = tracks.map { track ->
            LibrarySearchIndex.IndexedTrack(
                track = track,
                blob = trackSearchBlob(track),
            )
        }
        val allAlbums = FolderAlbumGrouper.groupAlbums(
            currentFolder = rootFolder,
            tracks = tracks,
            looseTracksLabel = looseTracksLabel,
            overriddenTrackIds = overriddenTrackIds,
        )
        val indexedAlbums = allAlbums.map { album ->
            LibrarySearchIndex.IndexedAlbum(
                album = album,
                blob = normalizeForSearch("${album.title} ${album.artistName} ${album.folderPath}"),
            )
        }
        return LibrarySearchIndex(trackEntries = indexedTracks, albumEntries = indexedAlbums)
    }

    fun searchIndex(
        query: String,
        index: LibrarySearchIndex,
    ): LibrarySearchResult {
        val tokens = normalizeForSearch(query).split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return LibrarySearchResult(query = query)

        val matchedTracks = ArrayList<Track>()
        for (entry in index.trackEntries) {
            if (matchesAllTokens(entry.blob, tokens)) {
                matchedTracks.add(entry.track)
                if (matchedTracks.size >= MAX_TRACKS) break
            }
        }

        val matchedAlbums = ArrayList<Album>()
        for (entry in index.albumEntries) {
            if (matchesAllTokens(entry.blob, tokens)) {
                matchedAlbums.add(entry.album)
                if (matchedAlbums.size >= MAX_ALBUMS) break
            }
        }

        return LibrarySearchResult(
            query = query,
            albums = matchedAlbums,
            tracks = matchedTracks,
        )
    }

    fun search(
        query: String,
        rootFolder: String,
        tracks: List<Track>,
        looseTracksLabel: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
        overriddenTrackIds: Set<Long> = emptySet(),
    ): LibrarySearchResult {
        val tokens = normalizeForSearch(query).split(WHITESPACE_REGEX).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return LibrarySearchResult(query = query)
        return searchIndex(
            query = query,
            index = buildIndex(rootFolder, tracks, looseTracksLabel, overriddenTrackIds),
        )
    }

    internal fun normalizeForSearch(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        val decomposed = Normalizer.normalize(trimmed, Normalizer.Form.NFD)
        return COMBINING_MARKS_REGEX.replace(decomposed, "")
            .replace('đ', 'd')
            .replace('Đ', 'd')
            .lowercase()
    }

    private fun trackSearchBlob(track: Track): String =
        normalizeForSearch("${track.title} ${track.artist} ${track.albumArtist} ${track.album} ${track.relativeFolderPath}")

    private fun matchesAllTokens(haystack: String, tokens: List<String>): Boolean =
        tokens.all { token -> haystack.contains(token) }
}
