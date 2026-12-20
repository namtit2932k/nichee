package com.namnh.nichee.playback

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.namnh.nichee.core.model.Track

/**
 * Shared Track -> Media3 MediaItem mapper used by PlaybackController and PlaybackService
 * (including Bluetooth/system playback resumption) so AVRCP, lockscreen, and queue metadata
 * stay complete and consistent.
 */
object PlaybackMediaItemMapper {

    fun toMediaItem(track: Track): MediaItem {
        val extras = Bundle().apply {
            track.replayGainTrackDb?.let { putFloat(PlaybackService.EXTRA_RG_TRACK_GAIN, it) }
            track.replayGainAlbumDb?.let { putFloat(PlaybackService.EXTRA_RG_ALBUM_GAIN, it) }
            track.replayGainTrackPeak?.let { putFloat(PlaybackService.EXTRA_RG_TRACK_PEAK, it) }
            track.replayGainAlbumPeak?.let { putFloat(PlaybackService.EXTRA_RG_ALBUM_PEAK, it) }
            putInt(PlaybackService.EXTRA_SAMPLE_RATE, track.sampleRateHz)
            putInt(PlaybackService.EXTRA_BIT_DEPTH, track.bitDepth)
            putString(PlaybackService.EXTRA_STABLE_KEY, track.stableKey)
            putLong(PlaybackService.EXTRA_DURATION_MS, track.durationMs)
        }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.effectiveArtist)
            .setAlbumTitle(track.album)
            .setAlbumArtist(track.albumArtist.ifBlank { track.artist })
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setExtras(extras)

        if (track.genre.isNotBlank()) {
            metadataBuilder.setGenre(track.genre)
        }
        if (track.trackNumber > 0) {
            metadataBuilder.setTrackNumber(track.trackNumber)
        }
        if (track.discNumber > 0) {
            metadataBuilder.setDiscNumber(track.discNumber)
        }
        if (track.year > 0) {
            metadataBuilder.setRecordingYear(track.year)
        }
        if (track.durationMs > 0L) {
            metadataBuilder.setDurationMs(track.durationMs)
        }

        val builder = MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(Uri.parse(track.contentUri))
            .setMediaMetadata(metadataBuilder.build())

        if (track.isCueTrack) {
            val clipping = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(track.clipStartMs.coerceAtLeast(0L))
                .apply {
                    if (track.clipEndMs > track.clipStartMs) {
                        setEndPositionMs(track.clipEndMs)
                    }
                }
                .setRelativeToDefaultPosition(false)
                .build()
            builder.setClippingConfiguration(clipping)
        }

        return builder.build()
    }
}
