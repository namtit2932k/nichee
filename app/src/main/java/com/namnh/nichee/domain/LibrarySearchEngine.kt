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
 * Pure-Kotlin local search engine across tracks and grouped albums.
 * Uses Unicode diacritic folding so Vietnamese Telex / accented and unaccented queries both match.
 * Caps UI result lists so 10,000+ track libraries stay instant.
 */
object LibrarySearchEngine {

    private const val MAX_ALBUMS = 40
    private const val MAX_TRACKS = 100
    private val COMBINING_MARKS_REGEX = Regex("\\p{Mn}+")

    fun search(
        query: String,
        rootFolder: String,
        tracks: List<Track>,
        looseTracksLabel: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    ): LibrarySearchResult {
        val tokens = normalizeForSearch(query).split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return LibrarySearchResult(query = query)

        val matchedTracks = ArrayList<Track>()
        for (track in tracks) {
            if (matchesAllTokens(trackSearchBlob(track), tokens)) {
                matchedTracks.add(track)
                if (matchedTracks.size >= MAX_TRACKS) break
            }
        }

        val allAlbums = FolderAlbumGrouper.groupAlbums(rootFolder, tracks, looseTracksLabel)
        val matchedAlbums = ArrayList<Album>()
        for (album in allAlbums) {
            val blob = normalizeForSearch("${album.title} ${album.artistName} ${album.folderPath}")
            if (matchesAllTokens(blob, tokens)) {
                matchedAlbums.add(album)
                if (matchedAlbums.size >= MAX_ALBUMS) break
            }
        }

        return LibrarySearchResult(
            query = query,
            albums = matchedAlbums,
            tracks = matchedTracks,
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
