package com.namnh.nichee.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import coil3.SingletonImageLoader
import kotlin.math.max
import kotlin.math.min

/**
 * Lightweight persisted snapshot rendered by [NicheeMusicWidgetProvider] without waking or keeping
 * [com.namnh.nichee.playback.PlaybackService] alive when playback is idle.
 */
data class WidgetPlaybackSnapshot(
    val title: String = "",
    val artist: String = "",
    val contentUri: String = "",
    val isPlaying: Boolean = false,
) {
    val hasTrack: Boolean
        get() = title.isNotBlank() || contentUri.isNotBlank()
}

/**
 * Pure-Kotlin artwork downsampling policy keeping widget RemoteViews bitmaps strictly bounded
 * well below Android's 1 MB Binder IPC transaction limit (144x144 ARGB_8888 ~= 82 KB).
 */
object WidgetArtworkPolicy {
    const val MAX_ARTWORK_PX: Int = 144

    fun computeInSampleSize(srcWidth: Int, srcHeight: Int, maxDimensionPx: Int = MAX_ARTWORK_PX): Int {
        if (srcWidth <= 0 || srcHeight <= 0 || maxDimensionPx <= 0) return 1
        var sample = 1
        var halfW = srcWidth / 2
        var halfH = srcHeight / 2
        while (halfW / sample >= maxDimensionPx && halfH / sample >= maxDimensionPx) {
            sample *= 2
        }
        return sample.coerceAtLeast(1)
    }

    fun computeTargetDimensions(srcWidth: Int, srcHeight: Int, maxDimensionPx: Int = MAX_ARTWORK_PX): Pair<Int, Int> {
        if (srcWidth <= 0 || srcHeight <= 0 || maxDimensionPx <= 0) {
            return maxDimensionPx.coerceAtLeast(1) to maxDimensionPx.coerceAtLeast(1)
        }
        val maxSide = max(srcWidth, srcHeight)
        if (maxSide <= maxDimensionPx) {
            return srcWidth to srcHeight
        }
        val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
        val targetW = (srcWidth * scale).toInt().coerceAtLeast(1)
        val targetH = (srcHeight * scale).toInt().coerceAtLeast(1)
        return targetW to targetH
    }
}

object WidgetStateStore {
    private const val PREFS_NAME = "nichee_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_CONTENT_URI = "content_uri"
    private const val KEY_IS_PLAYING = "is_playing"

    fun load(context: Context): WidgetPlaybackSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return WidgetPlaybackSnapshot(
            title = prefs.getString(KEY_TITLE, "").orEmpty(),
            artist = prefs.getString(KEY_ARTIST, "").orEmpty(),
            contentUri = prefs.getString(KEY_CONTENT_URI, "").orEmpty(),
            isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false),
        )
    }

    fun save(context: Context, snapshot: WidgetPlaybackSnapshot) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_TITLE, snapshot.title)
            .putString(KEY_ARTIST, snapshot.artist)
            .putString(KEY_CONTENT_URI, snapshot.contentUri)
            .putBoolean(KEY_IS_PLAYING, snapshot.isPlaying)
            .apply()
    }
}

object WidgetArtworkLoader {
    private val cache = LruCache<String, Bitmap>(2)

    fun loadRoundedThumbnail(
        context: Context,
        contentUri: String,
        maxDimensionPx: Int = WidgetArtworkPolicy.MAX_ARTWORK_PX,
        cacheKey: String? = null,
    ): Bitmap? {
        if (contentUri.isBlank()) return null
        val effectiveKey = cacheKey?.takeIf { it.isNotBlank() } ?: contentUri
        synchronized(cache) {
            cache.get(effectiveKey)?.takeIf { !it.isRecycled }?.let { return it }
        }
        val rawBytes = readFromCoilDiskCache(context, effectiveKey)
            ?: extractEmbeddedArtBytes(context, contentUri)
        val decoded = if (rawBytes != null) {
            decodeDownsampledSquare(rawBytes, maxDimensionPx)
        } else {
            loadSystemThumbnailSquare(context, contentUri, maxDimensionPx)
        } ?: return null
        val rounded = roundBitmapCorners(decoded, radiusPx = (maxDimensionPx * 0.16f))
        if (rounded !== decoded) {
            decoded.recycle()
        }
        synchronized(cache) {
            cache.put(effectiveKey, rounded)
        }
        return rounded
    }

    private fun readFromCoilDiskCache(context: Context, effectiveKey: String): ByteArray? = runCatching {
        val diskCache = SingletonImageLoader.get(context.applicationContext).diskCache ?: return null
        diskCache.openSnapshot("embedded_art:$effectiveKey")?.use { snapshot ->
            diskCache.fileSystem.read(snapshot.data) { readByteArray() }
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    private fun extractEmbeddedArtBytes(context: Context, contentUri: String): ByteArray? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context.applicationContext, Uri.parse(contentUri))
            retriever.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
                // Ignore release errors on malformed files
            }
        }
    }

    private fun loadSystemThumbnailSquare(context: Context, contentUri: String, maxDimensionPx: Int): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val thumb = try {
            context.applicationContext.contentResolver.loadThumbnail(
                Uri.parse(contentUri),
                Size(maxDimensionPx, maxDimensionPx),
                null,
            )
        } catch (_: Exception) {
            null
        } ?: return null
        return centerCropAndScale(thumb, maxDimensionPx)
    }

    private fun decodeDownsampledSquare(bytes: ByteArray, maxDimensionPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = WidgetArtworkPolicy.computeInSampleSize(srcW, srcH, maxDimensionPx)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val sampled = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        return centerCropAndScale(sampled, maxDimensionPx)
    }

    private fun centerCropAndScale(source: Bitmap, maxDimensionPx: Int): Bitmap {
        val side = min(source.width, source.height)
        val xOffset = (source.width - side) / 2
        val yOffset = (source.height - side) / 2
        val cropped = if (source.width != source.height) {
            Bitmap.createBitmap(source, xOffset, yOffset, side, side).also { source.recycle() }
        } else {
            source
        }
        val (targetW, targetH) = WidgetArtworkPolicy.computeTargetDimensions(
            srcWidth = cropped.width,
            srcHeight = cropped.height,
            maxDimensionPx = maxDimensionPx,
        )
        return if (cropped.width != targetW || cropped.height != targetH) {
            Bitmap.createScaledBitmap(cropped, targetW, targetH, true).also { cropped.recycle() }
        } else {
            cropped
        }
    }

    private fun roundBitmapCorners(source: Bitmap, radiusPx: Float): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = Rect(0, 0, source.width, source.height)
        canvas.drawRoundRect(RectF(rect), radiusPx, radiusPx, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(source, rect, rect, paint)
        return out
    }
}
