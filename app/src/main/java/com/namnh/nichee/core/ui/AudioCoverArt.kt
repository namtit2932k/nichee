package com.namnh.nichee.core.ui

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Size as CoilSize
import coil3.toBitmap
import com.namnh.nichee.core.ui.theme.NicheeDimens
import com.namnh.nichee.domain.AlbumAmbientColorExtractor
import com.namnh.nichee.domain.FolderCoverMatcher
import com.namnh.nichee.widget.WidgetArtworkPolicy
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem

data class AudioCoverArt(val trackUri: String, val cacheKey: String? = null)

/**
 * Shared cache key for tracks in the same album folder so pressing Next/Prev or scrolling an album
 * reuses one decoded cover bitmap in RAM instead of re-opening MediaMetadataRetriever per track.
 */
fun com.namnh.nichee.core.model.Track.albumCoverCacheKey(): String? = if (album.isNotBlank()) {
    "${relativeFolderPath.lowercase()}|${album.lowercase()}"
} else {
    null
}

class AudioCoverArtKeyer : Keyer<AudioCoverArt> {
    override fun key(data: AudioCoverArt, options: Options): String {
        val base = data.cacheKey?.takeIf { it.isNotBlank() } ?: data.trackUri
        return "embedded_art:$base"
    }
}

/**
 * Coil 3 read-only Fetcher resolving album cover art in three tiers and persisting extracted bytes
 * into Coil's [DiskCache] under the shared album key so subsequent scrolls and launches decode
 * from disk/RAM cache at 120fps without re-opening native extractors or querying MediaStore:
 *
 * 1. Embedded artwork inside the audio container via [MediaMetadataRetriever.getEmbeddedPicture].
 * 2. System folder/album thumbnail via [android.content.ContentResolver.loadThumbnail] (API 29+,
 *    zero extra storage permissions).
 * 3. Explicit folder cover image lookup (`cover.*`, `folder.*`, `front.*`, `*_cover.*`, including
 *    parent album folder for multi-disc subfolders like `CD1/` or `DISC 01/`) via [FolderCoverMatcher].
 */
class EmbeddedCoverArtFetcher(
    private val context: Context,
    private val data: AudioCoverArt,
    private val options: Options,
    private val diskCache: DiskCache?,
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(retrieverDispatcher) {
        val diskKey = "embedded_art:${data.cacheKey?.takeIf { it.isNotBlank() } ?: data.trackUri}"

        // 1. Check Coil disk cache first when reading from disk cache is enabled.
        if (options.diskCachePolicy.readEnabled && diskCache != null) {
            val snapshot = runCatching { diskCache.openSnapshot(diskKey) }.getOrNull()
            if (snapshot != null) {
                return@withContext SourceFetchResult(
                    source = ImageSource(
                        file = snapshot.data,
                        fileSystem = diskCache.fileSystem,
                        diskCacheKey = diskKey,
                        closeable = snapshot,
                    ),
                    mimeType = null,
                    dataSource = DataSource.DISK,
                )
            }
        }

        // 2. Skip albums/tracks already known to have neither embedded nor folder artwork.
        if (hasKnownMiss(diskKey)) return@withContext null

        try {
            val uri = Uri.parse(data.trackUri)
            val bytes = extractEmbeddedPicture(uri)?.let(::downsampleEmbeddedBytesIfNeeded)
                ?: loadSystemThumbnailBytes(uri)
                ?: loadFolderCoverBytes(uri)

            if (bytes == null || bytes.isEmpty()) {
                recordMiss(diskKey)
                return@withContext null
            }

            // 3. Persist resolved bytes into Coil's disk cache under the shared album key.
            persistAndBuildResult(diskKey, bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "No artwork for ${data.trackUri}: ${e.message}")
            null
        }
    }

    private fun downsampleEmbeddedBytesIfNeeded(rawBytes: ByteArray): ByteArray {
        if (rawBytes.size <= MAX_EMBEDDED_DISK_BYTES) return rawBytes
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return rawBytes

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = WidgetArtworkPolicy.computeInSampleSize(srcW, srcH, EMBEDDED_ART_MAX_PX)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val sampled = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return rawBytes
            val (targetW, targetH) = WidgetArtworkPolicy.computeTargetDimensions(
                srcWidth = sampled.width,
                srcHeight = sampled.height,
                maxDimensionPx = EMBEDDED_ART_MAX_PX,
            )
            val scaled = if (sampled.width != targetW || sampled.height != targetH) {
                Bitmap.createScaledBitmap(sampled, targetW, targetH, true).also { sampled.recycle() }
            } else {
                sampled
            }
            try {
                val out = ByteArrayOutputStream(minOf(rawBytes.size / 2, 256 * 1024))
                if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    rawBytes
                } else {
                    val compressed = out.toByteArray()
                    if (compressed.isNotEmpty() && compressed.size < rawBytes.size) compressed else rawBytes
                }
            } finally {
                scaled.recycle()
            }
        }.getOrDefault(rawBytes)
    }

    private fun extractEmbeddedPicture(uri: Uri): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.embeddedPicture?.takeIf { it.isNotEmpty() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release errors
            }
        }
    }

    private fun loadSystemThumbnailBytes(uri: Uri): ByteArray? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val bitmap = try {
            context.contentResolver.loadThumbnail(
                uri,
                Size(FOLDER_ART_TARGET_PX, FOLDER_ART_TARGET_PX),
                null,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null

        return try {
            if (bitmap.width <= 0 || bitmap.height <= 0) return null
            val out = ByteArrayOutputStream()
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) return null
            val encoded = out.toByteArray()
            if (encoded.isNotEmpty()) {
                Log.d(TAG, "Resolved folder art via loadThumbnail (${bitmap.width}x${bitmap.height}) for $uri")
                encoded
            } else {
                null
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun loadFolderCoverBytes(audioUri: Uri): ByteArray? {
        val trackFolder = resolveTrackFolder(audioUri) ?: return null
        val candidateFolders = buildList {
            if (!FolderCoverMatcher.isHiddenFolderPath(trackFolder)) {
                add(trackFolder)
            }
            FolderCoverMatcher.parentFolderIfDiscSubfolder(trackFolder)?.let { parent ->
                if (!FolderCoverMatcher.isHiddenFolderPath(parent)) {
                    add(parent)
                }
            }
        }
        for (folder in candidateFolders) {
            val coverSource = resolveFolderCoverSource(folder) ?: continue
            val bytes = decodeDownsampledJpeg(coverSource)
            if (bytes != null && bytes.isNotEmpty()) {
                Log.d(TAG, "Resolved folder art via folder matcher ($folder -> $coverSource)")
                return bytes
            }
        }
        return null
    }

    private fun resolveTrackFolder(audioUri: Uri): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val projection = arrayOf(MediaStore.Audio.Media.RELATIVE_PATH)
            return runCatching {
                context.contentResolver.query(audioUri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.trim()?.trim('/')?.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                }
            }.getOrNull()
        } else {
            @Suppress("DEPRECATION")
            val projection = arrayOf(MediaStore.Audio.Media.DATA)
            return runCatching {
                context.contentResolver.query(audioUri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val path = cursor.getString(0)
                        if (!path.isNullOrBlank()) File(path).parent else null
                    } else {
                        null
                    }
                }
            }.getOrNull()
        }
    }

    private fun resolveFolderCoverSource(folderKey: String): String? {
        synchronized(folderCoverCache) {
            if (folderCoverCache.containsKey(folderKey)) {
                return folderCoverCache[folderKey]?.takeIf { it.isNotEmpty() }
            }
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            findFolderCoverViaMediaStore(folderKey)
        } else {
            findFolderCoverViaFileSystem(folderKey)
        }
        synchronized(folderCoverCache) {
            folderCoverCache[folderKey] = resolved.orEmpty()
        }
        return resolved
    }

    private fun findFolderCoverViaMediaStore(relativeFolder: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val filesUri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
        )
        val relPathWithSlash = "${relativeFolder.trim('/')}/"
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val selectionArgs = arrayOf(relPathWithSlash)

        val candidates = LinkedHashMap<String, Long>()
        try {
            context.contentResolver.query(filesUri, projection, selection, selectionArgs, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameIdx) ?: continue
                    if (FolderCoverMatcher.isSupportedCoverImage(name)) {
                        candidates.putIfAbsent(name, cursor.getLong(idIdx))
                    }
                }
            }
        } catch (_: Exception) {
            return null
        }
        val winnerName = FolderCoverMatcher.selectBestCoverFile(candidates.keys) ?: return null
        val winnerId = candidates[winnerName] ?: return null
        return ContentUris.withAppendedId(filesUri, winnerId).toString()
    }

    private fun findFolderCoverViaFileSystem(absoluteDirPath: String): String? {
        val dir = File(absoluteDirPath)
        if (!dir.isDirectory) return null
        val names = dir.listFiles()?.mapNotNull { file ->
            file.name.takeIf { file.isFile && FolderCoverMatcher.isSupportedCoverImage(it) }
        }.orEmpty()
        val winnerName = FolderCoverMatcher.selectBestCoverFile(names) ?: return null
        return File(dir, winnerName).absolutePath
    }

    private fun openCoverStream(source: String): InputStream? = runCatching {
        if (source.startsWith("content://")) {
            context.contentResolver.openInputStream(Uri.parse(source))
        } else {
            FileInputStream(File(source))
        }
    }.getOrNull()

    private fun decodeDownsampledJpeg(source: String): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openCoverStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = WidgetArtworkPolicy.computeInSampleSize(srcW, srcH, FOLDER_ART_MAX_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = openCoverStream(source)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
            ?: return null

        val (targetW, targetH) = WidgetArtworkPolicy.computeTargetDimensions(
            srcWidth = sampled.width,
            srcHeight = sampled.height,
            maxDimensionPx = FOLDER_ART_MAX_PX,
        )
        val scaled = if (sampled.width != targetW || sampled.height != targetH) {
            Bitmap.createScaledBitmap(sampled, targetW, targetH, true).also { sampled.recycle() }
        } else {
            sampled
        }
        return try {
            val out = ByteArrayOutputStream()
            if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) return null
            out.toByteArray()
        } finally {
            scaled.recycle()
        }
    }

    private fun persistAndBuildResult(diskKey: String, bytes: ByteArray): FetchResult {
        val cache = diskCache
        if (options.diskCachePolicy.writeEnabled && cache != null) {
            val editor = runCatching { cache.openEditor(diskKey) }.getOrNull()
            if (editor != null) {
                try {
                    cache.fileSystem.write(editor.data) {
                        write(bytes)
                    }
                    val committed = editor.commitAndOpenSnapshot()
                    if (committed != null) {
                        return SourceFetchResult(
                            source = ImageSource(
                                file = committed.data,
                                fileSystem = cache.fileSystem,
                                diskCacheKey = diskKey,
                                closeable = committed,
                            ),
                            mimeType = null,
                            dataSource = DataSource.DISK,
                        )
                    }
                } catch (e: CancellationException) {
                    try {
                        editor.abort()
                    } catch (_: Exception) {
                        // Ignore abort errors on cancellation
                    }
                    throw e
                } catch (_: Exception) {
                    try {
                        editor.abort()
                    } catch (_: Exception) {
                        // Ignore abort errors
                    }
                }
            }
        }

        val buffer = Buffer().write(bytes)
        return SourceFetchResult(
            source = ImageSource(source = buffer, fileSystem = FileSystem.SYSTEM),
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<AudioCoverArt> {
        override fun create(data: AudioCoverArt, options: Options, imageLoader: ImageLoader): Fetcher =
            EmbeddedCoverArtFetcher(
                context = context.applicationContext,
                data = data,
                options = options,
                diskCache = imageLoader.diskCache,
            )
    }

    companion object {
        private const val TAG = "EmbeddedCoverArtFetcher"
        private const val MAX_MISS_CACHE_SIZE = 4096
        private const val MAX_FOLDER_CACHE_SIZE = 512
        private const val FOLDER_ART_TARGET_PX = 640
        private const val FOLDER_ART_MAX_PX = 768
        private const val EMBEDDED_ART_MAX_PX = 1024
        private const val MAX_EMBEDDED_DISK_BYTES = 256 * 1024
        private const val JPEG_QUALITY = 90

        @OptIn(ExperimentalCoroutinesApi::class)
        private val retrieverDispatcher = Dispatchers.IO.limitedParallelism(3)

        private val noArtworkCache = object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
                size > MAX_MISS_CACHE_SIZE
        }

        private val folderCoverCache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
                size > MAX_FOLDER_CACHE_SIZE
        }

        private fun hasKnownMiss(trackUri: String): Boolean = synchronized(noArtworkCache) {
            noArtworkCache.containsKey(trackUri)
        }

        private fun recordMiss(trackUri: String) {
            synchronized(noArtworkCache) {
                noArtworkCache[trackUri] = true
            }
        }

        fun clearNegativeCaches() {
            synchronized(noArtworkCache) {
                noArtworkCache.clear()
            }
            synchronized(folderCoverCache) {
                folderCoverCache.clear()
            }
        }
    }
}

/**
 * High-performance embedded artwork composable using lightweight AsyncImage (no subcomposition)
 * with resolution-matched downsampling and optional album-level memory cache sharing.
 */
@Composable
fun TrackArtwork(
    trackUri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp? = null,
    shape: Shape = NicheeDimens.ArtworkShape,
    iconSize: Dp = 24.dp,
    cacheKey: String? = null,
    crossfadeMs: Int = 120,
    decodePxOverride: Int? = null,
) {
    val sizedModifier = if (size != null) modifier.size(size) else modifier
    val context = LocalContext.current
    val density = LocalDensity.current
    val decodePx = decodePxOverride ?: when {
        size == null -> 900
        size <= 80.dp -> 256
        else -> with(density) { size.toPx().roundToInt().coerceIn(96, 1024) }
    }

    Box(
        modifier = sizedModifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        // Static fallback sits cheaply behind AsyncImage (eliminates heavy SubcomposeAsyncImage!)
        Icon(
            imageVector = Icons.Rounded.Album,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
            modifier = Modifier.size(iconSize),
        )
        if (!trackUri.isNullOrBlank()) {
            val request = remember(context, trackUri, cacheKey, decodePx, crossfadeMs) {
                ImageRequest.Builder(context)
                    .data(AudioCoverArt(trackUri = trackUri, cacheKey = cacheKey))
                    .size(CoilSize(decodePx, decodePx))
                    .precision(Precision.INEXACT)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(crossfadeMs)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private const val AMBIENT_SAMPLE_PX = 36
private const val AMBIENT_CACHE_MAX_ENTRIES = 128

private val ambientAccentCache = object : LinkedHashMap<String, Int>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>?): Boolean =
        size > AMBIENT_CACHE_MAX_ENTRIES
}

/**
 * O(1) synchronous cache check for an already-extracted album ambient accent color so
 * NowPlayingScreen can render the album's glow on Frame 0 with zero theme-color flash.
 */
fun peekCachedAlbumAmbientAccentArgb(trackUri: String, cacheKey: String?): Int? {
    if (trackUri.isBlank()) return null
    val key = cacheKey?.takeIf { it.isNotBlank() } ?: trackUri
    synchronized(ambientAccentCache) {
        return ambientAccentCache[key]?.takeIf { it != 0 }
    }
}

/**
 * Extracts and caches the dominant vibrant ARGB accent color for [trackUri] by sampling a tiny
 * 36×36 bitmap straight from Coil's existing RAM/disk cache (zero duplicate audio-file I/O).
 * Returns `null` for monochrome/missing covers so callers fall back cleanly to theme glow.
 */
suspend fun resolveAlbumAmbientAccentArgb(context: Context, trackUri: String, cacheKey: String?): Int? {
    if (trackUri.isBlank()) return null
    val key = cacheKey?.takeIf { it.isNotBlank() } ?: trackUri
    synchronized(ambientAccentCache) {
        if (ambientAccentCache.containsKey(key)) {
            return ambientAccentCache[key]?.takeIf { it != 0 }
        }
    }
    return withContext(Dispatchers.Default) {
        val result = runCatching {
            val loader = SingletonImageLoader.get(context.applicationContext)
            val request = ImageRequest.Builder(context.applicationContext)
                .data(AudioCoverArt(trackUri = trackUri, cacheKey = cacheKey))
                .size(CoilSize(AMBIENT_SAMPLE_PX, AMBIENT_SAMPLE_PX))
                .precision(Precision.INEXACT)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            val outcome = loader.execute(request) as? SuccessResult ?: return@runCatching null
            val bitmap = outcome.image.toBitmap(
                width = outcome.image.width.coerceIn(1, AMBIENT_SAMPLE_PX),
                height = outcome.image.height.coerceIn(1, AMBIENT_SAMPLE_PX),
            )
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            AlbumAmbientColorExtractor.extractDominantAccentArgb(pixels)
        }.getOrNull()

        synchronized(ambientAccentCache) {
            ambientAccentCache[key] = result ?: 0
        }
        result
    }
}
