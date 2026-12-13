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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.crossfade
import coil3.compose.SubcomposeAsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Buffer
import okio.FileSystem

data class AudioCoverArt(
    val trackUri: String,
)

class AudioCoverArtKeyer : Keyer<AudioCoverArt> {
    override fun key(data: AudioCoverArt, options: Options): String = "embedded_art:${data.trackUri}"
}

/**
 * Coil 3 read-only Fetcher that extracts embedded cover art from an audio file URI.
 * Never requests external image permissions and caches results via Coil memory/disk caches.
 */
class EmbeddedCoverArtFetcher(
    private val context: Context,
    private val data: AudioCoverArt,
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(data.trackUri))
            val bytes = retriever.embeddedPicture ?: return@withContext null
            if (bytes.isEmpty()) return@withContext null
            val buffer = Buffer().write(bytes)
            SourceFetchResult(
                source = ImageSource(source = buffer, fileSystem = FileSystem.SYSTEM),
                mimeType = null,
                dataSource = DataSource.DISK,
            )
        } catch (e: Exception) {
            Log.d(TAG, "No embedded artwork for ${data.trackUri}: ${e.message}")
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    class Factory(
        private val context: Context,
    ) : Fetcher.Factory<AudioCoverArt> {
        override fun create(
            data: AudioCoverArt,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher = EmbeddedCoverArtFetcher(context = context.applicationContext, data = data)
    }

    companion object {
        private const val TAG = "EmbeddedCoverArtFetcher"
    }
}

@Composable
fun TrackArtwork(
    trackUri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp? = null,
    shape: Shape = RoundedCornerShape(10.dp),
    iconSize: Dp = 24.dp,
) {
    val sizedModifier = if (size != null) modifier.size(size) else modifier
    val context = LocalContext.current

    Box(
        modifier = sizedModifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (trackUri.isNullOrBlank()) {
            ArtworkFallback(iconSize = iconSize)
        } else {
            val request = remember(context, trackUri) {
                ImageRequest.Builder(context)
                    .data(AudioCoverArt(trackUri))
                    .crossfade(160)
                    .build()
            }
            SubcomposeAsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { ArtworkFallback(iconSize = iconSize) },
                error = { ArtworkFallback(iconSize = iconSize) },
            )
        }
    }
}

@Composable
private fun ArtworkFallback(iconSize: Dp) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Album,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
            modifier = Modifier.size(iconSize),
        )
    }
}
