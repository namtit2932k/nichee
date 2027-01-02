package com.namnh.nichee.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
)

/**
 * References tracks strictly by [stableKey] (never volatile MediaStore ID) so playlists survive
 * rescans, storage remounts, and external tag edits. Fallback display metadata lets missing files
 * remain visibly labeled in the playlist without crashing.
 */
@Entity(
    tableName = "playlist_tracks",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["playlistId", "position"]),
        Index(value = ["stableKey"]),
    ],
)
data class PlaylistTrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playlistId: Long,
    val stableKey: String,
    val displayTitle: String,
    val displaySubtitle: String,
    val position: Int,
    val addedAtMs: Long,
)

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY updatedAtMs DESC, name COLLATE NOCASE ASC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query("SELECT * FROM playlists ORDER BY id ASC")
    suspend fun getAllPlaylistsOnce(): List<PlaylistEntity>

    @Query("SELECT COUNT(*) FROM playlists")
    suspend fun count(): Int

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId ASC, position ASC, id ASC")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks ORDER BY playlistId ASC, position ASC, id ASC")
    suspend fun getAllPlaylistTracksOnce(): List<PlaylistTrackEntity>

    @Query("DELETE FROM playlists")
    suspend fun clearAllPlaylists()

    @Insert
    suspend fun insertPlaylist(entity: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun renamePlaylist(id: Long, name: String, updatedAtMs: Long)

    @Query("UPDATE playlists SET updatedAtMs = :updatedAtMs WHERE id = :id")
    suspend fun touchPlaylist(id: Long, updatedAtMs: Long)

    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun deletePlaylist(id: Long)

    @Query("SELECT MAX(position) FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun getMaxPosition(playlistId: Long): Int?

    @Insert
    suspend fun insertPlaylistTracks(items: List<PlaylistTrackEntity>)

    @Query("DELETE FROM playlist_tracks WHERE id = :entryId")
    suspend fun deletePlaylistTrack(entryId: Long)

    @Query("DELETE FROM playlist_tracks WHERE id IN (:entryIds)")
    suspend fun deletePlaylistTracksByIds(entryIds: List<Long>)

    @Transaction
    suspend fun createPlaylistWithTracks(
        playlist: PlaylistEntity,
        buildTracks: (playlistId: Long) -> List<PlaylistTrackEntity>,
    ): Long {
        val id = insertPlaylist(playlist)
        val items = buildTracks(id)
        if (items.isNotEmpty()) {
            insertPlaylistTracks(items)
        }
        return id
    }

    @Transaction
    suspend fun appendTracksAndTouch(
        playlistId: Long,
        nowMs: Long,
        buildTracks: (startPosition: Int) -> List<PlaylistTrackEntity>,
    ) {
        val startPos = (getMaxPosition(playlistId) ?: -1) + 1
        val items = buildTracks(startPos)
        if (items.isNotEmpty()) {
            insertPlaylistTracks(items)
        }
        touchPlaylist(playlistId, nowMs)
    }

    @Transaction
    suspend fun deleteTrackAndTouch(playlistId: Long, entryId: Long, nowMs: Long) {
        deletePlaylistTrack(entryId)
        touchPlaylist(playlistId, nowMs)
    }

    @Transaction
    suspend fun deleteTracksAndTouch(playlistId: Long, entryIds: List<Long>, nowMs: Long) {
        entryIds.chunked(500).forEach { chunk ->
            deletePlaylistTracksByIds(chunk)
        }
        touchPlaylist(playlistId, nowMs)
    }
}
