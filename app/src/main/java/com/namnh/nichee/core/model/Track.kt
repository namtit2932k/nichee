package com.namnh.nichee.core.model

import com.namnh.nichee.data.scanner.PathNormalizer

data class Track(
    val id: Long,
    val contentUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val trackNumber: Int,
    val discNumber: Int,
    val year: Int,
    val genre: String = "",
    val durationMs: Long,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val relativeFolderPath: String,
    val fileName: String,
    val mimeType: String,
    val formatLabel: String,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val bitrateKbps: Int,
    val channels: Int,
    val replayGainTrackDb: Float?,
    val replayGainAlbumDb: Float?,
    val replayGainTrackPeak: Float?,
    val replayGainAlbumPeak: Float?,
    val stableKey: String = PathNormalizer.buildTrackStableKey(relativeFolderPath, fileName),
    val sourceMediaId: Long = 0L,
    val clipStartMs: Long = 0L,
    val clipEndMs: Long = 0L,
    val volumeName: String = "",
) {
    val effectiveArtist: String
        get() = albumArtist.ifBlank { artist }

    val isCueTrack: Boolean
        get() = sourceMediaId > 0L || clipStartMs > 0L || clipEndMs > 0L
}
