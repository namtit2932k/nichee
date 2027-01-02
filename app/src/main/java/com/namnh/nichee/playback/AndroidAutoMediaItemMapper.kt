package com.namnh.nichee.playback

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.namnh.nichee.domain.AutoBrowseNode
import com.namnh.nichee.domain.AutoNodeKind

/**
 * Converts pure-Kotlin [AutoBrowseNode] entries into Media3 [MediaItem]s with Android Auto
 * content-style hints and MediaMetadata types.
 */
object AndroidAutoMediaItemMapper {

    // Standard Android Auto content-style extras (from androidx.media.utils.MediaConstants).
    const val EXTRA_CONTENT_STYLE_SUPPORTED: String = "android.media.browse.CONTENT_STYLE_SUPPORTED"
    const val EXTRA_CONTENT_STYLE_BROWSABLE: String = "android.media.browse.CONTENT_STYLE_BROWSABLE_HINT"
    const val EXTRA_CONTENT_STYLE_PLAYABLE: String = "android.media.browse.CONTENT_STYLE_PLAYABLE_HINT"
    const val CONTENT_STYLE_LIST: Int = 1
    const val CONTENT_STYLE_GRID: Int = 2

    fun rootExtras(): Bundle = Bundle().apply {
        putBoolean(EXTRA_CONTENT_STYLE_SUPPORTED, true)
        putInt(EXTRA_CONTENT_STYLE_BROWSABLE, CONTENT_STYLE_LIST)
        putInt(EXTRA_CONTENT_STYLE_PLAYABLE, CONTENT_STYLE_LIST)
    }

    fun toLibraryMediaItem(node: AutoBrowseNode): MediaItem {
        val mediaType = when (node.kind) {
            AutoNodeKind.ROOT_RECENT -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
            AutoNodeKind.ROOT_FAVORITES -> MediaMetadata.MEDIA_TYPE_PLAYLIST
            AutoNodeKind.ROOT_FOLDERS -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
            AutoNodeKind.ROOT_ALBUMS -> MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS
            AutoNodeKind.ROOT_PLAYLISTS -> MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS
            AutoNodeKind.FOLDER -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
            AutoNodeKind.ALBUM -> MediaMetadata.MEDIA_TYPE_ALBUM
            AutoNodeKind.PLAYLIST -> MediaMetadata.MEDIA_TYPE_PLAYLIST
            AutoNodeKind.TRACK -> MediaMetadata.MEDIA_TYPE_MUSIC
        }

        val extras = Bundle().apply {
            if (node.kind == AutoNodeKind.ROOT_ALBUMS) {
                putInt(EXTRA_CONTENT_STYLE_BROWSABLE, CONTENT_STYLE_GRID)
            } else if (node.isBrowsable) {
                putInt(EXTRA_CONTENT_STYLE_BROWSABLE, CONTENT_STYLE_LIST)
            }
            putInt(EXTRA_CONTENT_STYLE_PLAYABLE, CONTENT_STYLE_LIST)
        }

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(node.title)
            .setIsBrowsable(node.isBrowsable)
            .setIsPlayable(node.isPlayable)
            .setMediaType(mediaType)
            .setExtras(extras)

        if (node.subtitle.isNotBlank()) {
            metadataBuilder.setSubtitle(node.subtitle)
            if (node.kind == AutoNodeKind.TRACK || node.kind == AutoNodeKind.ALBUM) {
                metadataBuilder.setArtist(node.subtitle)
            }
        }
        val track = node.track
        if (track != null && node.kind == AutoNodeKind.TRACK) {
            metadataBuilder.setAlbumTitle(track.album)
            if (track.durationMs > 0L) {
                metadataBuilder.setDurationMs(track.durationMs)
            }
        }

        return MediaItem.Builder()
            .setMediaId(node.mediaId)
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }
}
