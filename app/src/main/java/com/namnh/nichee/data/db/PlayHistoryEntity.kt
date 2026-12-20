package com.namnh.nichee.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 100% offline listening history and playback counter keyed by [stableKey] so counts and
 * last-played timestamps survive MediaStore ID rescans and support virtual CUE tracks.
 */
@Entity(
    tableName = "play_history",
    indices = [
        Index(value = ["lastPlayedAtMs"]),
        Index(value = ["playCount", "lastPlayedAtMs"]),
    ],
)
data class PlayHistoryEntity(
    @PrimaryKey val stableKey: String,
    val playCount: Int,
    val lastPlayedAtMs: Long,
    val totalPlayedMs: Long,
)
