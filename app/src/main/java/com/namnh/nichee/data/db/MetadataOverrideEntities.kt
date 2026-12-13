package com.namnh.nichee.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Local display-only alias for a folder path (never renames the user's real directory on storage).
 */
@Entity(tableName = "folder_aliases")
data class FolderAliasEntity(
    @PrimaryKey val folderPath: String,
    val displayName: String,
    val updatedAtMs: Long,
)

/**
 * Local display-only metadata overrides for a track (never mutates the user's original audio file).
 * Null fields inherit the scanned value from the original file.
 */
@Entity(tableName = "track_overrides")
data class TrackOverrideEntity(
    @PrimaryKey val trackId: Long,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val updatedAtMs: Long,
)

@Dao
interface MetadataOverrideDao {
    @Query("SELECT * FROM folder_aliases")
    fun observeFolderAliases(): Flow<List<FolderAliasEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolderAlias(entity: FolderAliasEntity)

    @Query("DELETE FROM folder_aliases WHERE folderPath = :folderPath")
    suspend fun deleteFolderAlias(folderPath: String)

    @Query("SELECT * FROM track_overrides")
    fun observeTrackOverrides(): Flow<List<TrackOverrideEntity>>

    @Query("SELECT * FROM track_overrides WHERE trackId IN (:trackIds)")
    suspend fun findTrackOverrides(trackIds: List<Long>): List<TrackOverrideEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackOverride(entity: TrackOverrideEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrackOverrides(entities: List<TrackOverrideEntity>)

    @Query("DELETE FROM track_overrides WHERE trackId = :trackId")
    suspend fun deleteTrackOverride(trackId: Long)

    @Query("DELETE FROM track_overrides WHERE trackId IN (:trackIds)")
    suspend fun deleteTrackOverrides(trackIds: List<Long>)
}
