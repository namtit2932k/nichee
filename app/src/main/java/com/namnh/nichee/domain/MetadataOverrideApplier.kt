package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.TrackOverrideEntity
import com.namnh.nichee.data.scanner.PathNormalizer

/**
 * Pure-Kotlin merger for local display-only track & folder metadata overrides.
 */
object MetadataOverrideApplier {

    fun applyTrackOverrides(
        tracks: List<Track>,
        overrides: Map<String, TrackOverrideEntity>,
    ): List<Track> {
        if (overrides.isEmpty()) return tracks
        return tracks.map { track ->
            val ov = overrides[track.stableKey] ?: return@map track
            track.copy(
                title = ov.title?.takeIf { it.isNotBlank() } ?: track.title,
                artist = ov.artist ?: track.artist,
                album = ov.album ?: track.album,
                albumArtist = ov.albumArtist ?: track.albumArtist,
                genre = ov.genre ?: track.genre,
                year = ov.year ?: track.year,
                trackNumber = ov.trackNumber ?: track.trackNumber,
            )
        }
    }

    fun resolveFolderName(
        folderPath: String,
        aliases: Map<String, String>,
        fallback: String = "Music",
    ): String {
        val norm = PathNormalizer.normalizeRelativePath(folderPath)
        val custom = aliases[norm]
            ?: aliases.entries.firstOrNull { it.key.equals(norm, ignoreCase = true) }?.value
        if (!custom.isNullOrBlank()) return custom
        return norm.substringAfterLast('/').ifBlank { fallback }
    }
}
