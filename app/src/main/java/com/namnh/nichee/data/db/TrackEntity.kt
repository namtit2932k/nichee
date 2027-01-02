package com.namnh.nichee.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.scanner.PathNormalizer

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["relativeFolderPath", "discNumber", "trackNumber", "fileName"]),
        Index(value = ["stableKey"]),
    ],
)
data class TrackEntity(
    @PrimaryKey val id: Long,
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
    val volumeName: String = "",
    val stableKey: String = PathNormalizer.buildTrackStableKey(relativeFolderPath, fileName, volumeName),
    val sourceMediaId: Long = 0L,
    val clipStartMs: Long = 0L,
    val clipEndMs: Long = 0L,
) {
    fun toDomain(): Track = Track(
        id = id,
        contentUri = contentUri,
        title = title,
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        trackNumber = trackNumber,
        discNumber = discNumber,
        year = year,
        genre = genre,
        durationMs = durationMs,
        sizeBytes = sizeBytes,
        dateModifiedSec = dateModifiedSec,
        relativeFolderPath = relativeFolderPath,
        fileName = fileName,
        mimeType = mimeType,
        formatLabel = formatLabel,
        sampleRateHz = sampleRateHz,
        bitDepth = bitDepth,
        bitrateKbps = bitrateKbps,
        channels = channels,
        replayGainTrackDb = replayGainTrackDb,
        replayGainAlbumDb = replayGainAlbumDb,
        replayGainTrackPeak = replayGainTrackPeak,
        replayGainAlbumPeak = replayGainAlbumPeak,
        stableKey = stableKey.ifBlank {
            PathNormalizer.buildTrackStableKey(relativeFolderPath, fileName, volumeName)
        },
        sourceMediaId = sourceMediaId,
        clipStartMs = clipStartMs,
        clipEndMs = clipEndMs,
        volumeName = volumeName,
    )
}
