package com.namnh.nichee.app

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import com.namnh.nichee.core.ui.AudioCoverArtKeyer
import com.namnh.nichee.core.ui.EmbeddedCoverArtFetcher
import okio.Path.Companion.toOkioPath

class NicheeApplication : Application(), SingletonImageLoader.Factory {
    val container: AppContainer by lazy { AppContainer(appContext = this) }

    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("cover_art_cache").toOkioPath())
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(AudioCoverArtKeyer())
                add(EmbeddedCoverArtFetcher.Factory(context))
            }
            .build()
}
