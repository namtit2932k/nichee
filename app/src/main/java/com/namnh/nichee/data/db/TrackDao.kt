package com.namnh.nichee.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class TrackCacheSnapshot(
    val id: Long,
    val dateModifiedSec: Long,
    val sizeBytes: Long,
)

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY relativeFolderPath ASC, discNumber ASC, trackNumber ASC, fileName ASC")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("SELECT id, dateModifiedSec, sizeBytes FROM tracks")
    suspend fun getAllCacheSnapshots(): List<TrackCacheSnapshot>

    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun count(): Int
}
