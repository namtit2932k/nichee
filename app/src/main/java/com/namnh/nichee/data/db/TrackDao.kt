package com.namnh.nichee.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class TrackCacheSnapshot(
    val id: Long,
    val sourceMediaId: Long,
    val dateModifiedSec: Long,
    val sizeBytes: Long,
    val volumeName: String = "",
    val stableKey: String = "",
)

data class TrackIdAndStableKey(val id: Long, val stableKey: String)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY relativeFolderPath ASC, discNumber ASC, trackNumber ASC, fileName ASC")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("SELECT id, sourceMediaId, dateModifiedSec, sizeBytes, volumeName, stableKey FROM tracks")
    suspend fun getAllCacheSnapshots(): List<TrackCacheSnapshot>

    @Query("SELECT stableKey FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getStableKeyById(id: Long): String?

    @Query("SELECT id, stableKey FROM tracks WHERE id IN (:ids)")
    suspend fun getStableKeysByIds(ids: List<Long>): List<TrackIdAndStableKey>

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE playlist_tracks SET stableKey = :newKey WHERE stableKey = :oldKey")
    suspend fun rekeyPlaylistTracks(oldKey: String, newKey: String)

    @Query("UPDATE OR IGNORE track_overrides SET stableKey = :newKey WHERE stableKey = :oldKey")
    suspend fun rekeyTrackOverrides(oldKey: String, newKey: String)

    @Query("DELETE FROM track_overrides WHERE stableKey = :oldKey")
    suspend fun deleteTrackOverrideByKey(oldKey: String)

    @Query("UPDATE OR IGNORE play_history SET stableKey = :newKey WHERE stableKey = :oldKey")
    suspend fun rekeyPlayHistory(oldKey: String, newKey: String)

    @Query("DELETE FROM play_history WHERE stableKey = :oldKey")
    suspend fun deletePlayHistoryByKey(oldKey: String)

    @Query("UPDATE OR IGNORE lyrics SET stableKey = :newKey WHERE stableKey = :oldKey")
    suspend fun rekeyLyrics(oldKey: String, newKey: String)

    @Query("DELETE FROM lyrics WHERE stableKey = :oldKey")
    suspend fun deleteLyricsByKey(oldKey: String)

    @Query("UPDATE OR IGNORE favorite_tracks SET stableKey = :newKey WHERE stableKey = :oldKey")
    suspend fun rekeyFavoriteTracks(oldKey: String, newKey: String)

    @Query("DELETE FROM favorite_tracks WHERE stableKey = :oldKey")
    suspend fun deleteFavoriteTrackByKey(oldKey: String)

    /**
     * Applies all scanned track upserts, deletions, and SD-card volume stableKey re-keys inside a
     * single SQLite transaction so [observeAll] emits ONCE per scan (M15 H-02) and upgrading users
     * with removable SD cards keep their playlists, favorites, overrides, lyrics, and history intact.
     */
    @Transaction
    suspend fun applyScanChanges(
        upserts: List<TrackEntity>,
        deleteIds: List<Long>,
        upsertChunkSize: Int = 1_000,
        deleteChunkSize: Int = 500,
        stableKeyRenames: List<Pair<String, String>> = emptyList(),
    ) {
        if (upserts.isNotEmpty()) {
            upserts.chunked(upsertChunkSize).forEach { chunk ->
                upsertAll(chunk)
            }
        }
        if (deleteIds.isNotEmpty()) {
            deleteIds.distinct().chunked(deleteChunkSize).forEach { chunk ->
                deleteByIds(chunk)
            }
        }
        for ((oldKey, newKey) in stableKeyRenames) {
            if (oldKey.isNotBlank() && newKey.isNotBlank() && oldKey != newKey) {
                rekeyPlaylistTracks(oldKey, newKey)
                rekeyTrackOverrides(oldKey, newKey)
                deleteTrackOverrideByKey(oldKey)
                rekeyPlayHistory(oldKey, newKey)
                deletePlayHistoryByKey(oldKey)
                rekeyLyrics(oldKey, newKey)
                deleteLyricsByKey(oldKey)
                rekeyFavoriteTracks(oldKey, newKey)
                deleteFavoriteTrackByKey(oldKey)
            }
        }
    }

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun count(): Int
}
