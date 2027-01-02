package com.namnh.nichee.playback

import androidx.media3.common.MediaItem
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.domain.AutoLibrarySnapshot
import com.namnh.nichee.domain.AutoTreeLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackLibraryCallbackTest {

    @Test
    fun `resolveExternalItemsById drops unknown items and resolves strictly from local library`() {
        val localTrack = Track(
            id = 42L,
            contentUri = "content://media/external/audio/media/42",
            title = "Lossless Track",
            artist = "Artist",
            album = "Album",
            albumArtist = "Artist",
            trackNumber = 1,
            discNumber = 1,
            year = 2024,
            durationMs = 210_000L,
            sizeBytes = 25_000_000L,
            dateModifiedSec = 100L,
            relativeFolderPath = "Music/Album",
            fileName = "01.flac",
            mimeType = "audio/flac",
            formatLabel = "FLAC",
            sampleRateHz = 96_000,
            bitDepth = 24,
            bitrateKbps = 2_800,
            channels = 2,
            replayGainTrackDb = null,
            replayGainAlbumDb = null,
            replayGainTrackPeak = null,
            replayGainAlbumPeak = null,
        )
        val snapshot = AutoLibrarySnapshot(tracks = listOf(localTrack), rootFolder = "Music")
        val labels = AutoTreeLabels()
        val mappedTracks = mutableListOf<Track>()

        val injectedExternal = MediaItem.Builder()
            .setMediaId("evil-arbitrary-id")
            .build()
        val spoofedExistingId = MediaItem.Builder()
            .setMediaId("auto:play:track:42")
            .build()

        val resolved = PlaybackLibraryCallback.resolveExternalItemsById(
            requested = listOf(injectedExternal, spoofedExistingId),
            snapshot = snapshot,
            labels = labels,
            mediaItemMapper = { track ->
                mappedTracks.add(track)
                MediaItem.Builder().setMediaId(track.id.toString()).build()
            },
        )

        assertEquals(1, resolved.size)
        assertEquals("42", resolved.single().mediaId)
        assertNotSame(spoofedExistingId, resolved.single())
        assertEquals(listOf(localTrack), mappedTracks)
    }

    @Test
    fun `resolveExternalItemsById returns empty list when all requested items are outside library`() {
        val snapshot = AutoLibrarySnapshot(tracks = emptyList(), rootFolder = "Music")
        val labels = AutoTreeLabels()
        val injected = MediaItem.Builder()
            .setMediaId("content://malicious/item")
            .build()

        val resolved = PlaybackLibraryCallback.resolveExternalItemsById(
            requested = listOf(injected),
            snapshot = snapshot,
            labels = labels,
            mediaItemMapper = { track -> MediaItem.Builder().setMediaId(track.id.toString()).build() },
        )
        assertTrue(resolved.isEmpty())
    }
}
