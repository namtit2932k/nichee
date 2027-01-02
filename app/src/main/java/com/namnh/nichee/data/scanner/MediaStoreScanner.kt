package com.namnh.nichee.data.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.data.db.TrackCacheSnapshot
import com.namnh.nichee.data.db.TrackDao
import com.namnh.nichee.data.db.TrackEntity
import com.namnh.nichee.data.library.MediaStoreSyncStamp
import com.namnh.nichee.domain.CueSheet
import com.namnh.nichee.domain.CueSheetParser
import java.io.ByteArrayOutputStream
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Scans device audio files through MediaStore (read-only) and caches parsed metadata into Room.
 * Uses incremental change detection (DATE_MODIFIED + SIZE) to skip unchanged files and expands
 * single-file FLAC/audio albums carrying embedded `CUESHEET` or sidecar `.cue` files into
 * clipped virtual tracks without ever modifying the source audio file.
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
            val allSnapshots = trackDao.getAllCacheSnapshots()
            val snapshotsByMediaId = HashMap<Long, MutableList<TrackCacheSnapshot>>(allSnapshots.size)
            for (snap in allSnapshots) {
                val physicalId = if (snap.sourceMediaId > 0L) snap.sourceMediaId else snap.id
                snapshotsByMediaId.getOrPut(physicalId) { ArrayList(1) }.add(snap)
            }

            val showProgress = showProgressWhenUnchanged || allSnapshots.isEmpty()
            if (showProgress) {
                onProgress(ScanProgress(isScanning = true))
            }
            val rawItems = queryMediaStore()
            val sidecarCuesByFolder = querySidecarCueFiles()
            val cueTextCache = HashMap<Long, String>()
            val parsedCueCache = HashMap<Long, CueSheet?>()

            val total = rawItems.size
            if (showProgress) {
                onProgress(ScanProgress(isScanning = true, scannedCount = 0, totalCount = total))
            }

            val seenMediaIds = HashSet<Long>(total)
            val changedItems = ArrayList<Pair<RawMediaItem, SidecarCueFile?>>()

            for (item in rawItems) {
                seenMediaIds.add(item.id)
                val matchingCue = findMatchingSidecarCue(
                    item = item,
                    folderCues = sidecarCuesByFolder[item.volumeName to item.relativeFolderPath].orEmpty(),
                    cueTextCache = cueTextCache,
                    parsedCueCache = parsedCueCache,
                )
                val effectiveModSec = maxOf(item.dateModifiedSec, matchingCue?.dateModifiedSec ?: 0L)
                val cachedRows = snapshotsByMediaId[item.id].orEmpty()
                val isUnchanged = isTrackUnchanged(
                    cachedRows = cachedRows,
                    effectiveModSec = effectiveModSec,
                    sizeBytes = item.sizeBytes,
                    volumeName = item.volumeName,
                    hasMatchingMultiTrackSidecarCue = matchingCue != null,
                    isFlac = item.fileName.endsWith(".flac", ignoreCase = true) ||
                        item.mimeType.contains("flac", ignoreCase = true),
                    forceMetadataRefresh = forceMetadataRefresh,
                )
                if (!isUnchanged) {
                    changedItems.add(item to matchingCue)
                }
            }

            val deletedIds = ArrayList<Long>()
            for ((physicalId, snaps) in snapshotsByMediaId) {
                if (physicalId !in seenMediaIds) {
                    snaps.forEach { deletedIds.add(it.id) }
                }
            }

            if (changedItems.isEmpty() && deletedIds.isEmpty()) {
                if (showProgress) {
                    onProgress(ScanProgress(isScanning = false, scannedCount = total, totalCount = total))
                }
                return@runCatching allSnapshots.size.coerceAtLeast(total)
            }

            val allToUpsert = ArrayList<TrackEntity>(changedItems.size)
            val primaryStableKeys = HashSet<String>(rawItems.size)
            for (raw in rawItems) {
                if (raw.volumeName.isEmpty()) {
                    primaryStableKeys.add(
                        PathNormalizer.buildTrackStableKey(raw.relativeFolderPath, raw.fileName, ""),
                    )
                }
            }
            val stableKeyRenames = ArrayList<Pair<String, String>>()
            var processed = 0
            val progressTarget = if (showProgress) total else changedItems.size
            val emitChangedProgress = showProgress || changedItems.size >= SILENT_CHANGE_THRESHOLD
            if (emitChangedProgress) {
                onProgress(ScanProgress(isScanning = true, scannedCount = 0, totalCount = progressTarget))
            }

            for ((item, matchingCue) in changedItems) {
                coroutineContext.ensureActive()
                val cueText = matchingCue?.let { readSidecarCueText(it, cueTextCache) }
                val entities = buildTrackEntities(item, matchingCue, cueText)
                if (entities.isNotEmpty()) {
                    val newById = entities.associateBy { it.id }
                    snapshotsByMediaId[item.id]?.forEach { oldSnap ->
                        val updated = newById[oldSnap.id]
                        if (updated == null) {
                            deletedIds.add(oldSnap.id)
                        } else if (
                            oldSnap.volumeName.isEmpty() &&
                            updated.volumeName.isNotEmpty() &&
                            oldSnap.stableKey.isNotBlank() &&
                            oldSnap.stableKey != updated.stableKey &&
                            oldSnap.stableKey !in primaryStableKeys
                        ) {
                            stableKeyRenames.add(oldSnap.stableKey to updated.stableKey)
                        }
                    }
                    allToUpsert.addAll(entities)
                }
                processed++
                if (emitChangedProgress && (processed % PROGRESS_STEP == 0 || processed == changedItems.size)) {
                    val countToReport = if (showProgress) total - changedItems.size + processed else processed
                    onProgress(
                        ScanProgress(
                            isScanning = true,
                            scannedCount = countToReport,
                            totalCount = progressTarget,
                        ),
                    )
                }
            }

            if (allToUpsert.isNotEmpty() || deletedIds.isNotEmpty() || stableKeyRenames.isNotEmpty()) {
                trackDao.applyScanChanges(
                    upserts = allToUpsert,
                    deleteIds = deletedIds,
                    upsertChunkSize = BATCH_SIZE,
                    deleteChunkSize = DELETE_CHUNK_SIZE,
                    stableKeyRenames = stableKeyRenames,
                )
            }

            val finalCount = trackDao.count()
            if (emitChangedProgress) {
                onProgress(ScanProgress(isScanning = false, scannedCount = progressTarget, totalCount = progressTarget))
            }
            finalCount
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.e(TAG, "Library scan failed", err)
            onProgress(ScanProgress(isScanning = false, errorMessage = err.message))
        }
    }

    private fun querySidecarCueFiles(): Map<Pair<String, String>, List<SidecarCueFile>> {
        val result = HashMap<Pair<String, String>, MutableList<SidecarCueFile>>()
        val filesUri = MediaStore.Files.getContentUri("external")
        val projection = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.DISPLAY_NAME)
            add(MediaStore.Files.FileColumns.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Files.FileColumns.RELATIVE_PATH)
                add(MediaStore.Files.FileColumns.VOLUME_NAME)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.Files.FileColumns.DATA)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%.cue")

        runCatching {
            context.contentResolver.query(
                filesUri,
                projection,
                selection,
                selectionArgs,
                null,
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val modIdx = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val relIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else {
                    -1
                }
                val volIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.VOLUME_NAME)
                } else {
                    -1
                }

                @Suppress("DEPRECATION")
                val dataIdx = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idIdx)
                    val displayName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                    val modSec = if (modIdx >= 0) cursor.getLong(modIdx).coerceAtLeast(0L) else 0L
                    val volumeName: String
                    val folderPath: String
                    val resolvedName: String
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val rel = if (relIdx >= 0) cursor.getString(relIdx) else null
                        val vol = if (volIdx >= 0) cursor.getString(volIdx) else null
                        volumeName = PathNormalizer.normalizeVolumeName(vol)
                        folderPath = PathNormalizer.normalizeRelativePath(rel)
                        resolvedName = displayName
                    } else {
                        val raw = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                        val (dir, nameFromData) = PathNormalizer.parseLegacyFilePath(raw)
                        volumeName = PathNormalizer.extractLegacyVolumeId(raw)
                        folderPath = dir
                        resolvedName = displayName.ifBlank { nameFromData }
                    }
                    if (!resolvedName.endsWith(".cue", ignoreCase = true)) continue
                    val uri = ContentUris.withAppendedId(filesUri, id)
                    result.getOrPut(volumeName to folderPath) { ArrayList(1) }.add(
                        SidecarCueFile(
                            id = id,
                            uri = uri,
                            fileName = resolvedName,
                            dateModifiedSec = modSec,
                        ),
                    )
                }
            }
        }.onFailure { err ->
            Log.w(TAG, "Sidecar .cue query skipped: ${err.message}")
        }
        return result
    }

    private fun findMatchingSidecarCue(
        item: RawMediaItem,
        folderCues: List<SidecarCueFile>,
        cueTextCache: HashMap<Long, String>,
        parsedCueCache: HashMap<Long, CueSheet?>,
    ): SidecarCueFile? {
        if (folderCues.isEmpty()) return null
        val audioStem = item.fileName.substringBeforeLast('.', item.fileName)

        fun cueSplitsFileIntoMultipleTracks(cue: SidecarCueFile): Boolean {
            val parsed = parsedCueCache.getOrPut(cue.id) {
                readSidecarCueText(cue, cueTextCache)?.let { CueSheetParser.parse(it) }
            } ?: return false
            val matchingCount = parsed.tracks.count {
                it.fileNameRef.isBlank() || CueSheetParser.matchesAudioFileName(it.fileNameRef, item.fileName)
            }
            return matchingCount >= 2
        }

        // Fast path: exact stem match (e.g. "Album.cue" <-> "Album.flac") that actually splits into >= 2 tracks
        folderCues.firstOrNull { cue ->
            cue.fileName.substringBeforeLast('.', cue.fileName).equals(audioStem, ignoreCase = true) &&
                cueSplitsFileIntoMultipleTracks(cue)
        }?.let { return it }

        // Fallback: inspect cached parsed CUE sheets in the same folder (O(1) per cue, skips EAC 1-track-per-file cues)
        for (cue in folderCues) {
            if (cueSplitsFileIntoMultipleTracks(cue)) {
                return cue
            }
        }
        return null
    }

    private fun readSidecarCueText(cue: SidecarCueFile, cache: HashMap<Long, String>): String? {
        cache[cue.id]?.let { return it }
        val bytes = runCatching {
            context.contentResolver.openInputStream(cue.uri)?.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var total = 0
                while (total < MAX_CUE_FILE_BYTES) {
                    val read = stream.read(buf, 0, minOf(buf.size, MAX_CUE_FILE_BYTES - total))
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    total += read
                }
                out.toByteArray()
            }
        }.getOrNull() ?: return null
        val decoded = CueSheetParser.decodeCueBytes(bytes).takeIf { it.isNotBlank() } ?: return null
        cache[cue.id] = decoded
        return decoded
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
                add(MediaStore.Audio.Media.VOLUME_NAME)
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
            val volumeIdx = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.VOLUME_NAME)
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

                val volumeName: String
                val folderPath: String
                val resolvedName: String
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val rel = if (relPathIdx >= 0) cursor.getString(relPathIdx) else null
                    val vol = if (volumeIdx >= 0) cursor.getString(volumeIdx) else null
                    volumeName = PathNormalizer.normalizeVolumeName(vol)
                    folderPath = PathNormalizer.normalizeRelativePath(rel)
                    resolvedName = displayName
                } else {
                    val rawPath = if (dataIdx >= 0) cursor.getString(dataIdx) else null
                    val (dir, nameFromData) = PathNormalizer.parseLegacyFilePath(rawPath)
                    volumeName = PathNormalizer.extractLegacyVolumeId(rawPath)
                    folderPath = dir
                    resolvedName = displayName.ifBlank { nameFromData }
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
                        volumeName = volumeName,
                    ),
                )
            }
        }
        return items
    }

    private suspend fun buildTrackEntities(
        item: RawMediaItem,
        matchingCue: SidecarCueFile?,
        sidecarCueText: String?,
    ): List<TrackEntity> = try {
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
        val effectiveModSec = maxOf(item.dateModifiedSec, matchingCue?.dateModifiedSec ?: 0L)
        val baseEntity = TrackEntity(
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
            dateModifiedSec = effectiveModSec,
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
            volumeName = item.volumeName,
            stableKey = PathNormalizer.buildTrackStableKey(
                relativeFolderPath = item.relativeFolderPath,
                fileName = item.fileName,
                volumeName = item.volumeName,
            ),
        )

        val resolvedCue = resolveCueSheet(
            base = baseEntity,
            tech = tech,
            sidecarCueText = sidecarCueText,
        )
        if (resolvedCue != null && resolvedCue.tracks.size >= 2) {
            expandCueVirtualTracks(base = baseEntity, cue = resolvedCue)
        } else {
            listOf(baseEntity)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Skipping unreadable audio file: ${item.fileName}", e)
        emptyList()
    }

    private fun cleanUnknown(raw: String?): String {
        val value = raw?.trim().orEmpty()
        return if (value.equals("<unknown>", ignoreCase = true)) "" else value
    }

    private data class SidecarCueFile(val id: Long, val uri: Uri, val fileName: String, val dateModifiedSec: Long)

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
        val volumeName: String,
    )

    companion object {
        private const val TAG = "MediaStoreScanner"
        private const val BATCH_SIZE = 1000
        private const val DELETE_CHUNK_SIZE = 500
        private const val PROGRESS_STEP = 50
        private const val SILENT_CHANGE_THRESHOLD = 10
        private const val MAX_CUE_FILE_BYTES = 256 * 1024

        /**
         * Determines whether a physical MediaStore audio item can skip metadata re-parsing cleanly.
         * Allows embedded-CUE FLAC files (`hasMatchingMultiTrackSidecarCue == false`, `hasVirtualRows == true`,
         * `isFlac == true`) to stabilize without infinite rescans, while ensuring newly added or removed
         * sidecar `.cue` sheets still trigger re-expansion/collapse.
         */
        internal fun isTrackUnchanged(
            cachedRows: List<TrackCacheSnapshot>,
            effectiveModSec: Long,
            sizeBytes: Long,
            volumeName: String,
            hasMatchingMultiTrackSidecarCue: Boolean,
            isFlac: Boolean,
            forceMetadataRefresh: Boolean,
        ): Boolean {
            if (forceMetadataRefresh || cachedRows.isEmpty()) return false
            val statsMatch = cachedRows.all {
                it.dateModifiedSec == effectiveModSec &&
                    it.sizeBytes == sizeBytes &&
                    it.volumeName == volumeName
            }
            if (!statsMatch) return false
            val hasVirtualRows = cachedRows.any { it.sourceMediaId > 0L }
            return when {
                hasMatchingMultiTrackSidecarCue -> hasVirtualRows
                hasVirtualRows -> isFlac
                else -> true
            }
        }

        /**
         * Resolves CUE metadata with clear priority:
         * 1. Embedded FLAC Vorbis `CUESHEET` text tag (richest metadata, no extra permissions)
         * 2. Sidecar `.cue` text file in the same folder (full track titles & performers)
         * 3. Binary FLAC `METADATA_BLOCK_CUESHEET` offsets (fallback when no text CUE exists)
         */
        internal fun resolveCueSheet(
            base: TrackEntity,
            tech: AudioTechnicalMetadata,
            sidecarCueText: String?,
        ): CueSheet? {
            tech.embeddedCueSheetText?.let { embedded ->
                CueSheetParser.parse(
                    rawCueText = embedded,
                    audioDurationMs = base.durationMs,
                    targetFileName = base.fileName,
                )?.takeIf { it.tracks.size >= 2 }?.let { return it }
            }
            if (!sidecarCueText.isNullOrBlank()) {
                CueSheetParser.parse(
                    rawCueText = sidecarCueText,
                    audioDurationMs = base.durationMs,
                    targetFileName = base.fileName,
                )?.takeIf { it.tracks.size >= 2 }?.let { return it }
            }
            if (tech.binaryCueTrackOffsetsMs.size >= 2) {
                CueSheetParser.fromBinaryFlacOffsets(
                    trackOffsetsMs = tech.binaryCueTrackOffsetsMs,
                    audioDurationMs = base.durationMs,
                    albumTitle = base.album.ifBlank { base.title },
                    albumArtist = base.albumArtist.ifBlank { base.artist },
                    genre = base.genre,
                    year = base.year,
                    discNumber = base.discNumber,
                )?.let { return it }
            }
            return null
        }

        /**
         * Expands a single-file album entity into virtual clipped [TrackEntity] rows inheriting
         * album ReplayGain, cover art URI, and technical audio info without modifying the source file.
         */
        internal fun expandCueVirtualTracks(base: TrackEntity, cue: CueSheet): List<TrackEntity> {
            val resolvedAlbum = cue.albumTitle.ifBlank { base.album.ifBlank { base.title } }
            val resolvedAlbumArtist = cue.albumPerformer.ifBlank { base.albumArtist.ifBlank { base.artist } }
            val resolvedGenre = cue.genre.ifBlank { base.genre }
            val resolvedYear = if (cue.year > 0) cue.year else base.year
            val resolvedDisc = if (cue.discNumber > 0) cue.discNumber else base.discNumber
            val albumGainDb = cue.replayGainAlbumDb ?: base.replayGainAlbumDb
            val albumPeak = cue.replayGainAlbumPeak ?: base.replayGainAlbumPeak

            return cue.tracks.map { entry ->
                val effectiveDuration = if (entry.durationMs > 0L) {
                    entry.durationMs
                } else {
                    (base.durationMs - entry.startMs).coerceAtLeast(0L)
                }
                base.copy(
                    id = PathNormalizer.buildCueVirtualTrackId(base.id, entry.trackNumber),
                    title = entry.title,
                    artist = entry.performer.ifBlank { resolvedAlbumArtist },
                    album = resolvedAlbum,
                    albumArtist = resolvedAlbumArtist,
                    trackNumber = entry.trackNumber,
                    discNumber = resolvedDisc,
                    year = resolvedYear,
                    genre = resolvedGenre,
                    durationMs = effectiveDuration,
                    // Preserve album ReplayGain across all virtual tracks of the single-file image.
                    replayGainAlbumDb = albumGainDb,
                    replayGainAlbumPeak = albumPeak,
                    replayGainTrackDb = entry.replayGainTrackDb ?: albumGainDb ?: base.replayGainTrackDb,
                    replayGainTrackPeak = entry.replayGainTrackPeak ?: albumPeak ?: base.replayGainTrackPeak,
                    stableKey = PathNormalizer.buildCueTrackStableKey(
                        relativeFolderPath = base.relativeFolderPath,
                        fileName = base.fileName,
                        cueTrackNumber = entry.trackNumber,
                        volumeName = base.volumeName,
                    ),
                    sourceMediaId = base.id,
                    clipStartMs = entry.startMs,
                    clipEndMs = entry.endMs,
                )
            }
        }
    }
}
