package com.namnh.nichee.data.scanner

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.data.db.TrackDao
import com.namnh.nichee.data.db.TrackEntity
import com.namnh.nichee.data.library.MediaStoreSyncStamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Scans device audio files through MediaStore (read-only) and caches parsed metadata into Room.
 * Uses incremental change detection (DATE_MODIFIED + SIZE) to skip unchanged files.
 */
class MediaStoreScanner(
    private val context: Context,
    private val trackDao: TrackDao,
    private val metadataReader: AudioMetadataReader,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    suspend fun readMediaStoreSyncStamp(): MediaStoreSyncStamp = withContext(ioDispatcher) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStoreSyncStamp(
                    version = MediaStore.getVersion(context),
                    generation = MediaStore.getGeneration(context, MediaStore.VOLUME_EXTERNAL),
                )
            }.getOrDefault(MediaStoreSyncStamp())
        } else {
            MediaStoreSyncStamp()
        }
    }

    suspend fun scan(
        showProgressWhenUnchanged: Boolean = false,
        forceMetadataRefresh: Boolean = false,
        onProgress: (ScanProgress) -> Unit,
    ): Result<Int> = withContext(ioDispatcher) {
        runCatching {
            val existingSnapshots = trackDao.getAllCacheSnapshots().associateBy { it.id }
            val showProgress = showProgressWhenUnchanged || existingSnapshots.isEmpty()
            if (showProgress) {
                onProgress(ScanProgress(isScanning = true))
            }
            val rawItems = queryMediaStore()
            val total = rawItems.size
            if (showProgress) {
                onProgress(ScanProgress(isScanning = true, scannedCount = 0, totalCount = total))
            }

            val seenIds = HashSet<Long>(total)
            val changedItems = ArrayList<RawMediaItem>()
            for (item in rawItems) {
                seenIds.add(item.id)
                val cached = existingSnapshots[item.id]
                val isUnchanged = !forceMetadataRefresh &&
                    cached != null &&
                    cached.dateModifiedSec == item.dateModifiedSec &&
                    cached.sizeBytes == item.sizeBytes
                if (!isUnchanged) {
                    changedItems.add(item)
                }
            }

            val deletedIds = existingSnapshots.keys.filter { it !in seenIds }
            if (changedItems.isEmpty() && deletedIds.isEmpty()) {
                if (showProgress) {
                    onProgress(ScanProgress(isScanning = false, scannedCount = total, totalCount = total))
                }
                return@runCatching total
            }

            val toUpsert = ArrayList<TrackEntity>(BATCH_SIZE)
            var processed = 0
            val progressTarget = if (showProgress) total else changedItems.size
            val emitChangedProgress = showProgress || changedItems.size >= SILENT_CHANGE_THRESHOLD
            if (emitChangedProgress) {
                onProgress(ScanProgress(isScanning = true, scannedCount = 0, totalCount = progressTarget))
            }

            for (item in changedItems) {
                val entity = buildTrackEntity(item)
                if (entity != null) {
                    toUpsert.add(entity)
                    if (toUpsert.size >= BATCH_SIZE) {
                        trackDao.upsertAll(toUpsert)
                        toUpsert.clear()
                    }
                }
                processed++
                if (emitChangedProgress && (processed % PROGRESS_STEP == 0 || processed == changedItems.size)) {
                    val countToReport = if (showProgress) total - changedItems.size + processed else processed
                    onProgress(ScanProgress(isScanning = true, scannedCount = countToReport, totalCount = progressTarget))
                }
            }

            if (toUpsert.isNotEmpty()) {
                trackDao.upsertAll(toUpsert)
                toUpsert.clear()
            }

            if (deletedIds.isNotEmpty()) {
                deletedIds.chunked(DELETE_CHUNK_SIZE).forEach { chunk ->
                    trackDao.deleteByIds(chunk)
                }
            }

            if (emitChangedProgress) {
                onProgress(ScanProgress(isScanning = false, scannedCount = progressTarget, totalCount = progressTarget))
            }
            total
        }.onFailure { err ->
            Log.e(TAG, "Library scan failed", err)
            onProgress(ScanProgress(isScanning = false, errorMessage = err.message))
        }
    }

    private fun queryMediaStore(): List<RawMediaItem> {
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.MIME_TYPE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Audio.Media.DATA)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.ALBUM_ARTIST)
                add(MediaStore.Audio.Media.DISC_NUMBER)
                add(MediaStore.Audio.Media.BITRATE)
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.SIZE} > 0"
        val items = ArrayList<RawMediaItem>()

        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            "${MediaStore.Audio.Media._ID} ASC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleIdx = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumIdx = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val trackIdx = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val yearIdx = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
            val durationIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val sizeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val modIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
            val nameIdx = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)

            val relPathIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                -1
            }
            @Suppress("DEPRECATION")
            val dataIdx = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            } else {
                -1
            }
            val albumArtistIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
            } else {
                -1
            }
            val discIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.DISC_NUMBER)
            } else {
                -1
            }
            val bitrateIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
            } else {
                -1
            }
            val genreIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIdx)
                val mimeType = if (mimeIdx >= 0) cursor.getString(mimeIdx).orEmpty() else ""
                val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""

                val (folderPath, resolvedName) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val rel = if (relPathIdx >= 0) cursor.getString(relPathIdx) else null
                    PathNormalizer.normalizeRelativePath(rel) to displayName
                } else {
                    val rawPath = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                    val (dir, nameFromData) = PathNormalizer.parseLegacyFilePath(rawPath)
                    dir to displayName.ifBlank { nameFromData }
                }

                if (!PathNormalizer.isSupportedAudioFile(resolvedName, mimeType)) continue

                val rawTrack = if (trackIdx >= 0) cursor.getInt(trackIdx) else 0
                val trackNumber = if (rawTrack >= 1000) rawTrack % 1000 else rawTrack
                val discFromTrack = if (rawTrack >= 1000) rawTrack / 1000 else 0
                val discFromColumn = if (discIdx >= 0) {
                    FlacHeaderParser.parseNumberPrefix(cursor.getString(discIdx)) ?: 0
                } else {
                    0
                }

                items.add(
                    RawMediaItem(
                        id = id,
                        title = if (titleIdx >= 0) cursor.getString(titleIdx).orEmpty() else "",
                        artist = cleanUnknown(if (artistIdx >= 0) cursor.getString(artistIdx) else null),
                        album = cleanUnknown(if (albumIdx >= 0) cursor.getString(albumIdx) else null),
                        albumArtist = cleanUnknown(if (albumArtistIdx >= 0) cursor.getString(albumArtistIdx) else null),
                        trackNumber = trackNumber.coerceAtLeast(0),
                        discNumber = if (discFromColumn > 0) discFromColumn else discFromTrack,
                        year = if (yearIdx >= 0) cursor.getInt(yearIdx).coerceAtLeast(0) else 0,
                        genre = cleanUnknown(if (genreIdx >= 0) cursor.getString(genreIdx) else null),
                        durationMs = if (durationIdx >= 0) cursor.getLong(durationIdx).coerceAtLeast(0L) else 0L,
                        sizeBytes = if (sizeIdx >= 0) cursor.getLong(sizeIdx).coerceAtLeast(0L) else 0L,
                        dateModifiedSec = if (modIdx >= 0) cursor.getLong(modIdx).coerceAtLeast(0L) else 0L,
                        relativeFolderPath = folderPath,
                        fileName = resolvedName,
                        mimeType = mimeType,
                        bitrateKbps = if (bitrateIdx >= 0) (cursor.getInt(bitrateIdx) / 1000).coerceAtLeast(0) else 0,
                    ),
                )
            }
        }
        return items
    }

    private suspend fun buildTrackEntity(item: RawMediaItem): TrackEntity? =
        try {
            val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, item.id)
            val tech = metadataReader.read(
                contentUri = uri,
                fileName = item.fileName,
                mimeType = item.mimeType,
                fileSizeBytes = item.sizeBytes,
            )
            val fallbackTitle = item.fileName.substringBeforeLast('.').ifBlank { item.fileName }
            val resolvedDuration = if (item.durationMs > 0L) item.durationMs else tech.durationMs
            val resolvedBitrate = when {
                tech.bitrateKbps > 0 -> tech.bitrateKbps
                item.bitrateKbps > 0 -> item.bitrateKbps
                item.sizeBytes > 0L && resolvedDuration > 0L -> ((item.sizeBytes * 8L) / resolvedDuration).toInt()
                else -> 0
            }
            TrackEntity(
                id = item.id,
                contentUri = uri.toString(),
                title = (tech.title ?: item.title).ifBlank { fallbackTitle },
                artist = (tech.artist ?: item.artist).ifBlank { "" },
                album = (tech.album ?: item.album).ifBlank { "" },
                albumArtist = (tech.albumArtist ?: item.albumArtist).ifBlank { "" },
                trackNumber = tech.trackNumber ?: item.trackNumber,
                discNumber = tech.discNumber ?: item.discNumber,
                year = tech.year ?: item.year,
                genre = (tech.genre ?: item.genre).ifBlank { "" },
                durationMs = resolvedDuration,
                sizeBytes = item.sizeBytes,
                dateModifiedSec = item.dateModifiedSec,
                relativeFolderPath = item.relativeFolderPath,
                fileName = item.fileName,
                mimeType = item.mimeType,
                formatLabel = PathNormalizer.formatLabel(item.fileName, item.mimeType),
                sampleRateHz = tech.sampleRateHz,
                bitDepth = tech.bitDepth,
                bitrateKbps = resolvedBitrate,
                channels = tech.channels,
                replayGainTrackDb = tech.replayGainTrackDb,
                replayGainAlbumDb = tech.replayGainAlbumDb,
                replayGainTrackPeak = tech.replayGainTrackPeak,
                replayGainAlbumPeak = tech.replayGainAlbumPeak,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Skipping unreadable audio file: ${item.fileName}", e)
            null
        }

    private fun cleanUnknown(raw: String?): String {
        val value = raw?.trim().orEmpty()
        return if (value.equals("<unknown>", ignoreCase = true)) "" else value
    }

    private data class RawMediaItem(
        val id: Long,
        val title: String,
        val artist: String,
        val album: String,
        val albumArtist: String,
        val trackNumber: Int,
        val discNumber: Int,
        val year: Int,
        val genre: String,
        val durationMs: Long,
        val sizeBytes: Long,
        val dateModifiedSec: Long,
        val relativeFolderPath: String,
        val fileName: String,
        val mimeType: String,
        val bitrateKbps: Int,
    )

    companion object {
        private const val TAG = "MediaStoreScanner"
        private const val BATCH_SIZE = 1000
        private const val DELETE_CHUNK_SIZE = 500
        private const val PROGRESS_STEP = 50
        private const val SILENT_CHANGE_THRESHOLD = 10
    }
}
