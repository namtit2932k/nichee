package com.namnh.nichee.core.ui

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import coil3.request.crossfade
import coil3.size.Precision
import coil3.size.Size as CoilSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem
import kotlin.math.roundToInt

data class AudioCoverArt(
    val trackUri: String,
    val cacheKey: String? = null,
)

/**
 * Shared cache key for tracks in the same album folder so pressing Next/Prev or scrolling an album
 * reuses one decoded cover bitmap in RAM instead of re-opening MediaMetadataRetriever per track.
 */
fun com.namnh.nichee.core.model.Track.albumCoverCacheKey(): String? =
    if (album.isNotBlank()) {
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
 * Coil 3 read-only Fetcher that extracts embedded cover art from an audio file URI and persists
 * extracted bytes into Coil's [DiskCache] so subsequent launches and scrolls decode from fast disk
 * cache without re-opening native [MediaMetadataRetriever].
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

        // 2. Skip tracks already known to contain no embedded picture (keyed strictly by trackUri).
        if (hasKnownMiss(data.trackUri)) return@withContext null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(data.trackUri))
            val bytes = retriever.embeddedPicture
            if (bytes == null || bytes.isEmpty()) {
                recordMiss(data.trackUri)
                return@withContext null
            }

            // 3. Persist extracted bytes into Coil's disk cache so future reads skip MediaMetadataRetriever.
            if (options.diskCachePolicy.writeEnabled && diskCache != null) {
                val editor = runCatching { diskCache.openEditor(diskKey) }.getOrNull()
                if (editor != null) {
                    try {
                        diskCache.fileSystem.write(editor.data) {
                            write(bytes)
                        }
                        val committed = editor.commitAndOpenSnapshot()
                        if (committed != null) {
                            return@withContext SourceFetchResult(
                                source = ImageSource(
                                    file = committed.data,
                                    fileSystem = diskCache.fileSystem,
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
            SourceFetchResult(
                source = ImageSource(source = buffer, fileSystem = FileSystem.SYSTEM),
                mimeType = null,
                dataSource = DataSource.DISK,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "No embedded artwork for ${data.trackUri}: ${e.message}")
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release errors
            }
        }
    }

    class Factory(
        private val context: Context,
    ) : Fetcher.Factory<AudioCoverArt> {
        override fun create(
            data: AudioCoverArt,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = EmbeddedCoverArtFetcher(
            context = context.applicationContext,
            data = data,
            options = options,
            diskCache = imageLoader.diskCache,
        )
    }

    companion object {
        private const val TAG = "EmbeddedCoverArtFetcher"
        private const val MAX_MISS_CACHE_SIZE = 1024

        @OptIn(ExperimentalCoroutinesApi::class)
        private val retrieverDispatcher = Dispatchers.IO.limitedParallelism(3)

        private val noArtworkCache = object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
                size > MAX_MISS_CACHE_SIZE
        }

        private fun hasKnownMiss(trackUri: String): Boolean = synchronized(noArtworkCache) {
            noArtworkCache.containsKey(trackUri)
        }

        private fun recordMiss(trackUri: String) {
            synchronized(noArtworkCache) {
                noArtworkCache[trackUri] = true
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
    shape: Shape = RoundedCornerShape(10.dp),
    iconSize: Dp = 24.dp,
    cacheKey: String? = null,
    crossfadeMs: Int = 120,
) {
    val sizedModifier = if (size != null) modifier.size(size) else modifier
    val context = LocalContext.current
    val density = LocalDensity.current
    val decodePx = when {
        size == null -> 900
        size <= 80.dp -> 256
        else -> with(density) { size.toPx().roundToInt().coerceIn(96, 360) }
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
