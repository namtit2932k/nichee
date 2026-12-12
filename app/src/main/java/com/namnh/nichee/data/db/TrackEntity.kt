package com.namnh.nichee.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.namnh.nichee.core.model.Track

@Entity(
    tableName = "tracks",
    indices = [
        Index(value = ["relativeFolderPath"]),
        Index(value = ["title"]),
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
    )
}

fun Track.toEntity(): TrackEntity = TrackEntity(
    id = id,
    contentUri = contentUri,
    title = title,
    artist = artist,
    album = album,
    albumArtist = albumArtist,
    trackNumber = trackNumber,
    discNumber = discNumber,
    year = year,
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
)
