package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.PlayHistoryEntity

enum class HistoryTab {
    RECENTLY_PLAYED,
    MOST_PLAYED,
    RECENTLY_ADDED,
}

data class PlayedTrackEntry(
    val track: Track,
    val playCount: Int,
    val lastPlayedAtMs: Long,
    val totalPlayedMs: Long,
)

data class ListeningStatsSummary(
    val totalPlays: Int = 0,
    val uniqueTracksPlayed: Int = 0,
    val totalListeningMs: Long = 0L,
)

/**
 * Pure-Kotlin aggregator turning offline Room [PlayHistoryEntity] rows + current library [Track]s
 * into Recently Played, Most Played, Recently Added, and summary counters.
 */
object ListeningStatsAssembler {

    const val DEFAULT_LIMIT: Int = 100

    fun recentlyPlayed(
        tracks: List<Track>,
        history: List<PlayHistoryEntity>,
        limit: Int = DEFAULT_LIMIT,
    ): List<PlayedTrackEntry> {
        if (tracks.isEmpty() || history.isEmpty() || limit <= 0) return emptyList()
        val tracksByKey = tracks.associateBy { it.stableKey }
        return history
            .asSequence()
            .filter { it.playCount > 0 && it.lastPlayedAtMs > 0L }
            .sortedByDescending { it.lastPlayedAtMs }
            .mapNotNull { row ->
                val track = tracksByKey[row.stableKey] ?: return@mapNotNull null
                PlayedTrackEntry(
                    track = track,
                    playCount = row.playCount,
                    lastPlayedAtMs = row.lastPlayedAtMs,
                    totalPlayedMs = row.totalPlayedMs,
                )
            }
            .take(limit)
            .toList()
    }

    fun mostPlayed(
        tracks: List<Track>,
        history: List<PlayHistoryEntity>,
        limit: Int = DEFAULT_LIMIT,
    ): List<PlayedTrackEntry> {
        if (tracks.isEmpty() || history.isEmpty() || limit <= 0) return emptyList()
        val tracksByKey = tracks.associateBy { it.stableKey }
        return history
            .asSequence()
            .filter { it.playCount > 0 }
            .sortedWith(
                compareByDescending<PlayHistoryEntity> { it.playCount }
                    .thenByDescending { it.lastPlayedAtMs },
            )
            .mapNotNull { row ->
                val track = tracksByKey[row.stableKey] ?: return@mapNotNull null
                PlayedTrackEntry(
                    track = track,
                    playCount = row.playCount,
                    lastPlayedAtMs = row.lastPlayedAtMs,
                    totalPlayedMs = row.totalPlayedMs,
                )
            }
            .take(limit)
            .toList()
    }

    fun recentlyAdded(
        tracks: List<Track>,
        limit: Int = DEFAULT_LIMIT,
    ): List<Track> {
        if (tracks.isEmpty() || limit <= 0) return emptyList()
        return tracks
            .sortedWith(
                compareByDescending<Track> { it.dateModifiedSec }
                    .thenByDescending { it.id },
            )
            .take(limit)
    }

    fun summarize(history: List<PlayHistoryEntity>): ListeningStatsSummary {
        if (history.isEmpty()) return ListeningStatsSummary()
        var totalPlays = 0
        var uniqueTracks = 0
        var totalMs = 0L
        for (row in history) {
            if (row.playCount > 0) {
                totalPlays += row.playCount
                uniqueTracks += 1
                totalMs += row.totalPlayedMs.coerceAtLeast(0L)
            }
        }
        return ListeningStatsSummary(
            totalPlays = totalPlays,
            uniqueTracksPlayed = uniqueTracks,
            totalListeningMs = totalMs,
        )
    }
}
