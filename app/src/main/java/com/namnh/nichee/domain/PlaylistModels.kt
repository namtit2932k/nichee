package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.PlaylistEntity
import com.namnh.nichee.data.db.PlaylistTrackEntity

data class PlaylistItem(
    val entryId: Long,
    val stableKey: String,
    val track: Track?,
    val fallbackTitle: String,
    val fallbackSubtitle: String,
    val position: Int,
) {
    val isMissing: Boolean
        get() = track == null
}

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val items: List<PlaylistItem>,
    val availableTracks: List<Track>,
    val missingCount: Int,
    val totalDurationMs: Long,
    val coverTrackUri: String?,
    val coverCacheKey: String?,
    val updatedAtMs: Long,
) {
    val totalItemCount: Int
        get() = items.size
}

/**
 * Pure-Kotlin assembler resolving playlist track references against the live scanned library by
 * [Track.stableKey]. Deleted or moved files are surfaced as missing items instead of crashing or
 * vanishing silently.
 */
object PlaylistAssembler {
    fun assemble(
        playlists: List<PlaylistEntity>,
        entries: List<PlaylistTrackEntity>,
        tracks: List<Track>,
        coverCacheKeyProvider: (Track) -> String? = { "${it.relativeFolderPath}|${it.album}" },
    ): List<PlaylistSummary> {
        if (playlists.isEmpty()) return emptyList()
        val tracksByKey = HashMap<String, Track>(tracks.size)
        for (track in tracks) {
            tracksByKey.putIfAbsent(track.stableKey, track)
        }
        val entriesByPlaylist = entries.groupBy { it.playlistId }
        return playlists.map { playlist ->
            val rawEntries = entriesByPlaylist[playlist.id].orEmpty()
            val items = ArrayList<PlaylistItem>(rawEntries.size)
            val available = ArrayList<Track>(rawEntries.size)
            var missing = 0
            var durationMs = 0L
            for (entry in rawEntries) {
                val resolved = tracksByKey[entry.stableKey]
                if (resolved != null) {
                    available.add(resolved)
                    durationMs += resolved.durationMs
                } else {
                    missing++
                }
                items.add(
                    PlaylistItem(
                        entryId = entry.id,
                        stableKey = entry.stableKey,
                        track = resolved,
                        fallbackTitle = entry.displayTitle.ifBlank { entry.stableKey.substringAfterLast('/') },
                        fallbackSubtitle = entry.displaySubtitle,
                        position = entry.position,
                    ),
                )
            }
            val firstTrack = available.firstOrNull()
            PlaylistSummary(
                id = playlist.id,
                name = playlist.name,
                items = items,
                availableTracks = available,
                missingCount = missing,
                totalDurationMs = durationMs,
                coverTrackUri = firstTrack?.contentUri,
                coverCacheKey = firstTrack?.let(coverCacheKeyProvider),
                updatedAtMs = playlist.updatedAtMs,
            )
        }
    }
}
