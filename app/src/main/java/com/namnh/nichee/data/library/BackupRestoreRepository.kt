package com.namnh.nichee.data.library

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.namnh.nichee.data.db.NicheeDatabase
import com.namnh.nichee.data.db.PlaylistEntity
import com.namnh.nichee.data.db.PlaylistTrackEntity
import com.namnh.nichee.domain.BackupPayloadCodec
import com.namnh.nichee.domain.BackupPlaylist
import com.namnh.nichee.domain.BackupPlaylistTrack
import com.namnh.nichee.domain.BackupSummary
import com.namnh.nichee.domain.NicheeBackupPayload
import com.namnh.nichee.playback.EqualizerSinkController
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Handles 100% offline JSON export & atomic restore via Android SAF (`CreateDocument` / `OpenDocument`).
 * Never requests storage permissions, never touches user audio files, and never exports device info.
 */
class BackupRestoreRepository(
    private val context: Context,
    private val database: NicheeDatabase,
    private val preferences: LibraryPreferences,
    private val equalizerSinkController: EqualizerSinkController,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun exportToUri(uri: Uri): Result<BackupSummary> = withContext(ioDispatcher) {
        runCatching {
            val payload = buildCurrentPayload()
            val json = BackupPayloadCodec.encode(payload)
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: context.contentResolver.openOutputStream(uri)
                ?: throw IllegalStateException("Unable to open backup destination")
            stream.use { out ->
                out.write(json.toByteArray(StandardCharsets.UTF_8))
                out.flush()
            }
            payload.summarize()
        }.onFailure { if (it is CancellationException) throw it }
    }

    suspend fun importFromUri(uri: Uri): Result<BackupSummary> = withContext(ioDispatcher) {
        runCatching {
            val rawJson = readUtf8Bounded(uri)
            val payload = BackupPayloadCodec.decode(rawJson).getOrThrow()

            // Atomic Room replacement inside a single SQLite transaction: either everything lands
            // cleanly or nothing is modified.
            database.withTransaction {
                val overrideDao = database.metadataOverrideDao()
                val playlistDao = database.playlistDao()
                val historyDao = database.playHistoryDao()
                val favoriteDao = database.favoriteDao()

                overrideDao.clearAllFolderAliases()
                if (payload.folderAliases.isNotEmpty()) {
                    overrideDao.upsertFolderAliases(payload.folderAliases)
                }

                overrideDao.clearAllTrackOverrides()
                if (payload.trackOverrides.isNotEmpty()) {
                    overrideDao.upsertTrackOverrides(payload.trackOverrides)
                }

                // CASCADE foreign key automatically clears playlist_tracks when playlists are deleted.
                playlistDao.clearAllPlaylists()
                for (playlist in payload.playlists) {
                    val newPlaylistId = playlistDao.insertPlaylist(
                        PlaylistEntity(
                            name = playlist.name,
                            createdAtMs = playlist.createdAtMs,
                            updatedAtMs = playlist.updatedAtMs,
                        ),
                    )
                    if (playlist.tracks.isNotEmpty()) {
                        val entries = playlist.tracks.mapIndexed { idx, track ->
                            PlaylistTrackEntity(
                                playlistId = newPlaylistId,
                                stableKey = track.stableKey,
                                displayTitle = track.displayTitle,
                                displaySubtitle = track.displaySubtitle,
                                position = idx,
                                addedAtMs = track.addedAtMs,
                            )
                        }
                        playlistDao.insertPlaylistTracks(entries)
                    }
                }

                historyDao.clearAll()
                if (payload.playHistory.isNotEmpty()) {
                    historyDao.upsertAll(payload.playHistory)
                }

                favoriteDao.clearAll()
                if (payload.favorites.isNotEmpty()) {
                    favoriteDao.upsertAll(payload.favorites)
                }
            }

            // Single atomic DataStore edit + live DSP sync.
            preferences.restoreBackupSettingsAndEqualizer(
                settings = payload.settings,
                equalizer = payload.equalizer,
            )
            equalizerSinkController.updateConfig(payload.equalizer.config)

            payload.summarize()
        }.onFailure { if (it is CancellationException) throw it }
    }

    private suspend fun buildCurrentPayload(): NicheeBackupPayload {
        val (settings, equalizer) = preferences.readBackupSettingsAndEqualizer()
        return database.withTransaction {
            val folderAliases = database.metadataOverrideDao().getAllFolderAliasesOnce()
            val trackOverrides = database.metadataOverrideDao().getAllTrackOverridesOnce()
            val rawPlaylists = database.playlistDao().getAllPlaylistsOnce()
            val rawPlaylistTracks = database.playlistDao().getAllPlaylistTracksOnce()
            val tracksByPlaylistId = rawPlaylistTracks.groupBy { it.playlistId }
            val playlists = rawPlaylists.map { pl ->
                val items = tracksByPlaylistId[pl.id].orEmpty().mapIndexed { idx, item ->
                    BackupPlaylistTrack(
                        stableKey = item.stableKey,
                        displayTitle = item.displayTitle,
                        displaySubtitle = item.displaySubtitle,
                        position = idx,
                        addedAtMs = item.addedAtMs,
                    )
                }
                BackupPlaylist(
                    name = pl.name,
                    createdAtMs = pl.createdAtMs,
                    updatedAtMs = pl.updatedAtMs,
                    tracks = items,
                )
            }
            val playHistory = database.playHistoryDao().getAllOnce()
            val favorites = database.favoriteDao().getAllOnce()

            NicheeBackupPayload(
                schemaVersion = BackupPayloadCodec.CURRENT_SCHEMA_VERSION,
                exportedAtMs = System.currentTimeMillis(),
                settings = settings,
                equalizer = equalizer,
                folderAliases = folderAliases,
                trackOverrides = trackOverrides,
                playlists = playlists,
                playHistory = playHistory,
                favorites = favorites,
            )
        }
    }

    private fun readUtf8Bounded(uri: Uri): String {
        val stream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Unable to open backup file")
        val bytes = stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_BACKUP_FILE_BYTES) {
                    throw IllegalArgumentException("Backup file exceeds 32 MB safety limit")
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        }
        return String(bytes, StandardCharsets.UTF_8)
    }

    companion object {
        private const val MAX_BACKUP_FILE_BYTES = 32 * 1024 * 1024
    }
}
