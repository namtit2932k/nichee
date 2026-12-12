package com.namnh.nichee.app

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import com.namnh.nichee.core.ui.AudioCoverArtKeyer
import com.namnh.nichee.core.ui.EmbeddedCoverArtFetcher

class NicheeApplication : Application(), SingletonImageLoader.Factory {
    val container: AppContainer by lazy { AppContainer(appContext = this) }

    override fun newImageLoader(context: Context): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(AudioCoverArtKeyer())
                add(EmbeddedCoverArtFetcher.Factory(context))
            }
            .build()
}
