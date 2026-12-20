package com.namnh.nichee.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface PlayHistoryDao {
    @Query("SELECT * FROM play_history ORDER BY lastPlayedAtMs DESC")
    fun observeAll(): Flow<List<PlayHistoryEntity>>

    @Query("SELECT * FROM play_history ORDER BY lastPlayedAtMs DESC")
    suspend fun getAllOnce(): List<PlayHistoryEntity>

    @Query("SELECT * FROM play_history WHERE stableKey = :stableKey LIMIT 1")
    suspend fun getByStableKey(stableKey: String): PlayHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PlayHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<PlayHistoryEntity>)

    /**
     * API 24-safe atomic play increment (avoids SQLite 3.24+ UPSERT syntax unsupported on API 24-29).
     */
    @Transaction
    suspend fun recordPlay(
        stableKey: String,
        playedAtMs: Long,
        deltaPlayedMs: Long,
    ) {
        if (stableKey.isBlank()) return
        val safeDelta = deltaPlayedMs.coerceAtLeast(0L)
        val existing = getByStableKey(stableKey)
        if (existing == null) {
            upsert(
                PlayHistoryEntity(
                    stableKey = stableKey,
                    playCount = 1,
                    lastPlayedAtMs = playedAtMs,
                    totalPlayedMs = safeDelta,
                ),
            )
        } else {
            upsert(
                existing.copy(
                    playCount = existing.playCount + 1,
                    lastPlayedAtMs = maxOf(existing.lastPlayedAtMs, playedAtMs),
                    totalPlayedMs = existing.totalPlayedMs + safeDelta,
                ),
            )
        }
    }

    @Transaction
    suspend fun addListeningTime(
        stableKey: String,
        deltaPlayedMs: Long,
    ) {
        if (stableKey.isBlank() || deltaPlayedMs <= 0L) return
        val existing = getByStableKey(stableKey) ?: return
        upsert(
            existing.copy(
                totalPlayedMs = existing.totalPlayedMs + deltaPlayedMs,
            ),
        )
    }

    @Query("DELETE FROM play_history")
    suspend fun clearAll(): Int
}
