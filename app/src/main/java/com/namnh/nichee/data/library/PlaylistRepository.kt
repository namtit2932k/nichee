package com.namnh.nichee.data.library

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.albumCoverCacheKey
import com.namnh.nichee.data.db.PlaylistDao
import com.namnh.nichee.data.db.PlaylistEntity
import com.namnh.nichee.data.db.PlaylistTrackEntity
import com.namnh.nichee.domain.CueSheetParser
import com.namnh.nichee.domain.M3uEntry
import com.namnh.nichee.domain.M3uPlaylistParser
import com.namnh.nichee.domain.PlaylistAssembler
import com.namnh.nichee.domain.PlaylistSummary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.withContext

data class M3uImportOutcome(
    val playlistName: String,
    val playlistId: Long?,
    val matchedCount: Int,
    val missingEntries: List<M3uEntry>,
    val errorMessage: String? = null,
)

class PlaylistRepository(
    private val context: Context,
    private val playlistDao: PlaylistDao,
    private val libraryRepository: LibraryRepository,
    private val repoScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    val playlistsFlow: Flow<List<PlaylistSummary>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllPlaylistTracks(),
        libraryRepository.allTracksFlow,
    ) { playlists, entries, tracks ->
        PlaylistAssembler.assemble(
            playlists = playlists,
            entries = entries,
            tracks = tracks,
            coverCacheKeyProvider = { it.albumCoverCacheKey() },
        )
    }
        .flowOn(defaultDispatcher)
        .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    suspend fun createPlaylist(name: String, initialTracks: List<Track> = emptyList()): Long? {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return null
        return withContext(ioDispatcher) {
            val now = System.currentTimeMillis()
            val playlistId = playlistDao.insertPlaylist(
                PlaylistEntity(
                    name = cleanName,
                    createdAtMs = now,
                    updatedAtMs = now,
                ),
            )
            if (initialTracks.isNotEmpty()) {
                val items = initialTracks.mapIndexed { idx, track ->
                    PlaylistTrackEntity(
                        playlistId = playlistId,
                        stableKey = track.stableKey,
                        displayTitle = track.title,
                        displaySubtitle = track.effectiveArtist,
                        position = idx,
                        addedAtMs = now,
                    )
                }
                playlistDao.insertPlaylistTracks(items)
            }
            playlistId
        }
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        withContext(ioDispatcher) {
            playlistDao.renamePlaylist(playlistId, clean, System.currentTimeMillis())
        }
    }

    suspend fun deletePlaylist(playlistId: Long) {
        withContext(ioDispatcher) {
            playlistDao.deletePlaylist(playlistId)
        }
    }

    suspend fun addTracksToPlaylist(playlistId: Long, tracks: List<Track>) {
        if (tracks.isEmpty()) return
        withContext(ioDispatcher) {
            val now = System.currentTimeMillis()
            val startPos = (playlistDao.getMaxPosition(playlistId) ?: -1) + 1
            val entities = tracks.mapIndexed { idx, track ->
                PlaylistTrackEntity(
                    playlistId = playlistId,
                    stableKey = track.stableKey,
                    displayTitle = track.title,
                    displaySubtitle = track.effectiveArtist,
                    position = startPos + idx,
                    addedAtMs = now,
                )
            }
            playlistDao.insertPlaylistTracks(entities)
            playlistDao.touchPlaylist(playlistId, now)
        }
    }

    suspend fun removePlaylistTrack(playlistId: Long, entryId: Long) {
        withContext(ioDispatcher) {
            playlistDao.deletePlaylistTrack(entryId)
            playlistDao.touchPlaylist(playlistId, System.currentTimeMillis())
        }
    }

    suspend fun removePlaylistTracks(playlistId: Long, entryIds: List<Long>) {
        if (entryIds.isEmpty()) return
        withContext(ioDispatcher) {
            entryIds.chunked(500).forEach { chunk ->
                playlistDao.deletePlaylistTracksByIds(chunk)
            }
            playlistDao.touchPlaylist(playlistId, System.currentTimeMillis())
        }
    }

    /**
     * Read-only import of a user-picked `.m3u` / `.m3u8` file via SAF (`ACTION_OPEN_DOCUMENT`).
     * Never writes to or modifies the source file. Returns both matched count and explicit missing entries.
     */
    suspend fun importM3u(uri: Uri, fallbackName: String): M3uImportOutcome = withContext(ioDispatcher) {
        val rawName = resolveDisplayName(uri)
            ?.substringBeforeLast('.')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: fallbackName

        val text = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readNBytesBounded(MAX_M3U_BYTES)
                CueSheetParser.decodeCueBytes(bytes)
            }
        } catch (e: Exception) {
            return@withContext M3uImportOutcome(
                playlistName = rawName,
                playlistId = null,
                matchedCount = 0,
                missingEntries = emptyList(),
                errorMessage = e.message ?: "Could not read playlist file",
            )
        } ?: return@withContext M3uImportOutcome(
            playlistName = rawName,
            playlistId = null,
            matchedCount = 0,
            missingEntries = emptyList(),
            errorMessage = "Could not open playlist file",
        )

        val entries = M3uPlaylistParser.parse(text)
        if (entries.isEmpty()) {
            return@withContext M3uImportOutcome(
                playlistName = rawName,
                playlistId = null,
                matchedCount = 0,
                missingEntries = emptyList(),
                errorMessage = "No track entries found in playlist file",
            )
        }

        val allTracks = libraryRepository.allTracksFlow.first()
        val rootFolder = libraryRepository.rootFolderFlow.first()
        val matchResult = M3uPlaylistParser.matchEntries(
            entries = entries,
            tracks = allTracks,
            rootFolder = rootFolder,
        )

        val createdId = if (matchResult.matchedTracks.isNotEmpty()) {
            createPlaylist(rawName, matchResult.matchedTracks)
        } else {
            null
        }
        M3uImportOutcome(
            playlistName = rawName,
            playlistId = createdId,
            matchedCount = matchResult.matchedTracks.size,
            missingEntries = matchResult.missingEntries,
        )
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun java.io.InputStream.readNBytesBounded(maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (total < maxBytes) {
            val read = read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    companion object {
        private const val MAX_M3U_BYTES = 2 * 1024 * 1024 // 2 MB cap
    }
}
