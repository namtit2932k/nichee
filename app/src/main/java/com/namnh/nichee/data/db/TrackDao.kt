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
)

data class TrackIdAndStableKey(val id: Long, val stableKey: String)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY relativeFolderPath ASC, discNumber ASC, trackNumber ASC, fileName ASC")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("SELECT id, sourceMediaId, dateModifiedSec, sizeBytes, volumeName FROM tracks")
    suspend fun getAllCacheSnapshots(): List<TrackCacheSnapshot>

    @Query("SELECT stableKey FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getStableKeyById(id: Long): String?

    @Query("SELECT id, stableKey FROM tracks WHERE id IN (:ids)")
    suspend fun getStableKeysByIds(ids: List<Long>): List<TrackIdAndStableKey>

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    /**
     * Applies all scanned track upserts and deletions inside a single SQLite transaction so
     * [observeAll] emits ONCE per scan instead of once per batch (M15 H-02) and CUE physical-to-virtual
     * replacements can never leave duplicate rows if interrupted.
     */
    @Transaction
    suspend fun applyScanChanges(
        upserts: List<TrackEntity>,
        deleteIds: List<Long>,
        upsertChunkSize: Int = 1_000,
        deleteChunkSize: Int = 500,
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
    }

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun count(): Int
}
