package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track

data class LibrarySearchResult(
    val query: String = "",
    val albums: List<Album> = emptyList(),
    val tracks: List<Track> = emptyList(),
)

/**
 * Pure-Kotlin local search engine across tracks and grouped albums.
 * Caps UI result lists so 10,000+ track libraries stay instant.
 */
object LibrarySearchEngine {

    private const val MAX_ALBUMS = 40
    private const val MAX_TRACKS = 100

    fun search(
        query: String,
        rootFolder: String,
        tracks: List<Track>,
        looseTracksLabel: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    ): LibrarySearchResult {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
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
            val blob = "${album.title} ${album.artistName} ${album.folderPath}".lowercase()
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

    private fun trackSearchBlob(track: Track): String =
        "${track.title} ${track.artist} ${track.albumArtist} ${track.album} ${track.relativeFolderPath}".lowercase()

    private fun matchesAllTokens(haystack: String, tokens: List<String>): Boolean =
        tokens.all { token -> haystack.contains(token) }
}
