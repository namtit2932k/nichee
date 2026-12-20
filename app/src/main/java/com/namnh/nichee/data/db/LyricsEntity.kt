package com.namnh.nichee.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert

@Entity(tableName = "lyrics")
data class LyricsEntity(
    @PrimaryKey val stableKey: String,
    val rawContent: String,
    val format: String,
    val source: String,
    val fetchedAtMs: Long,
)

@Dao
interface LyricsDao {
    @Query("SELECT * FROM lyrics WHERE stableKey = :stableKey LIMIT 1")
    suspend fun getByStableKey(stableKey: String): LyricsEntity?

    @Upsert
    suspend fun upsert(entity: LyricsEntity)

    @Query("DELETE FROM lyrics WHERE stableKey = :stableKey")
    suspend fun deleteByStableKey(stableKey: String)
}
