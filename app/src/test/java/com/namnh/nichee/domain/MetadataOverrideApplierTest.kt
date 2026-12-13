package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.TrackOverrideEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class MetadataOverrideApplierTest {

    private fun baseTrack(id: Long = 1L): Track = Track(
        id = id,
        contentUri = "content://media/$id",
        title = "Original Title",
        artist = "Original Artist",
        album = "Original Album",
        albumArtist = "Original Album Artist",
        trackNumber = 3,
        discNumber = 1,
        year = 2020,
        durationMs = 200_000L,
        sizeBytes = 10_000_000L,
        dateModifiedSec = 0L,
        relativeFolderPath = "Music/Modern/2020 - Test",
        fileName = "03.flac",
        mimeType = "audio/flac",
        formatLabel = "FLAC",
        sampleRateHz = 44_100,
        bitDepth = 16,
        bitrateKbps = 900,
        channels = 2,
        replayGainTrackDb = null,
        replayGainAlbumDb = null,
        replayGainTrackPeak = null,
        replayGainAlbumPeak = null,
        genre = "Rock",
    )

    @Test
    fun `applyTrackOverrides updates only specified fields and preserves untouched metadata`() {
        val track = baseTrack(10L)
        val override = TrackOverrideEntity(
            trackId = 10L,
            title = "Edited Title",
            album = "Edited Album",
            year = 2022,
            updatedAtMs = 1000L,
        )
        val merged = MetadataOverrideApplier.applyTrackOverrides(listOf(track), mapOf(10L to override)).single()
        assertEquals("Edited Title", merged.title)
        assertEquals("Original Artist", merged.artist)
        assertEquals("Edited Album", merged.album)
        assertEquals(2022, merged.year)
        assertEquals("Rock", merged.genre)
        assertEquals(3, merged.trackNumber)
    }

    @Test
    fun `resolveFolderName prefers alias case-insensitively and falls back to leaf folder name`() {
        val aliases = mapOf("Music/Modern" to "Indie & Modern")
        assertEquals(
            "Indie & Modern",
            MetadataOverrideApplier.resolveFolderName("music/modern/", aliases),
        )
        assertEquals(
            "Classic",
            MetadataOverrideApplier.resolveFolderName("Music/Classic", aliases),
        )
    }
}
