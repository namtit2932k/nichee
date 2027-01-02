package com.namnh.nichee.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * 100% offline favorited tracks keyed by [stableKey] so favorites survive MediaStore ID rescans,
 * support virtual CUE tracks, and distinguish internal storage from removable SD cards.
 */
@Entity(
    tableName = "favorite_tracks",
    indices = [
        Index(value = ["addedAtMs"]),
    ],
)
data class FavoriteTrackEntity(@PrimaryKey val stableKey: String, val addedAtMs: Long)

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorite_tracks ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<FavoriteTrackEntity>>

    @Query("SELECT * FROM favorite_tracks ORDER BY addedAtMs DESC")
    suspend fun getAllOnce(): List<FavoriteTrackEntity>

    @Query("SELECT COUNT(*) FROM favorite_tracks")
    suspend fun count(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_tracks WHERE stableKey = :stableKey)")
    suspend fun isFavorite(stableKey: String): Boolean

    @Upsert
    suspend fun upsert(entity: FavoriteTrackEntity)

    @Upsert
    suspend fun upsertAll(entities: List<FavoriteTrackEntity>)

    @Query("DELETE FROM favorite_tracks WHERE stableKey = :stableKey")
    suspend fun deleteByStableKey(stableKey: String): Int

    @Query("DELETE FROM favorite_tracks")
    suspend fun clearAll(): Int
}
