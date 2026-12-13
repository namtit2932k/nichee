package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioTextFormatterTest {

    private fun sampleTrack(
        artist: String = "Artist",
        album: String = "Album",
        formatLabel: String = "FLAC",
        bitDepth: Int = 24,
        sampleRateHz: Int = 96_000,
        bitrateKbps: Int = 2840,
    ) = Track(
        id = 1L,
        contentUri = "content://track/1",
        title = "Song",
        artist = artist,
        album = album,
        albumArtist = "",
        trackNumber = 1,
        discNumber = 1,
        year = 2024,
        durationMs = 185_000L,
        sizeBytes = 10_000_000L,
        dateModifiedSec = 0L,
        relativeFolderPath = "Music/Album",
        fileName = "01.flac",
        mimeType = "audio/flac",
        formatLabel = formatLabel,
        sampleRateHz = sampleRateHz,
        bitDepth = bitDepth,
        bitrateKbps = bitrateKbps,
        channels = 2,
        replayGainTrackDb = null,
        replayGainAlbumDb = null,
        replayGainTrackPeak = null,
        replayGainAlbumPeak = null,
    )

    @Test
    fun `formatTrackSubtitle joins artist and album and falls back when both blank`() {
        assertEquals(
            "Artist - Album",
            AudioTextFormatter.formatTrackSubtitle(sampleTrack(), unknownArtist = "Unknown"),
        )
        assertEquals(
            "Artist — Album",
            AudioTextFormatter.formatTrackSubtitle(sampleTrack(), unknownArtist = "Unknown", separator = " — "),
        )
        assertEquals(
            "Unknown",
            AudioTextFormatter.formatTrackSubtitle(sampleTrack(artist = "", album = ""), unknownArtist = "Unknown"),
        )
    }

    @Test
    fun `formatTrackFormatBadge includes bit depth only when present`() {
        assertEquals("FLAC · 24 bit", AudioTextFormatter.formatTrackFormatBadge(sampleTrack(bitDepth = 24)))
        assertEquals("MP3", AudioTextFormatter.formatTrackFormatBadge(sampleTrack(formatLabel = "MP3", bitDepth = 0)))
    }
}
