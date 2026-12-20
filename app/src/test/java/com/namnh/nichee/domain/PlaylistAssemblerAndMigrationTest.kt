package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.PlaylistEntity
import com.namnh.nichee.data.db.PlaylistTrackEntity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistAssemblerAndMigrationTest {

    @Test
    fun `assemble resolves tracks by stableKey after MediaStore ID change and marks deleted files missing`() {
        val originalTrack1 = sampleTrack(10L, "Music/Classic/Queen", "01.flac", durationMs = 180_000L)
        val originalTrack2 = sampleTrack(20L, "Music/Classic/Queen", "02.flac", durationMs = 240_000L)

        val playlist = PlaylistEntity(id = 1L, name = "Favorites", createdAtMs = 100L, updatedAtMs = 200L)
        val entries = listOf(
            PlaylistTrackEntity(
                id = 100L,
                playlistId = 1L,
                stableKey = originalTrack1.stableKey,
                displayTitle = "Bohemian Rhapsody",
                displaySubtitle = "Queen",
                position = 0,
                addedAtMs = 100L,
            ),
            PlaylistTrackEntity(
                id = 101L,
                playlistId = 1L,
                stableKey = originalTrack2.stableKey,
                displayTitle = "Deleted Song",
                displaySubtitle = "Queen",
                position = 1,
                addedAtMs = 101L,
            ),
        )

        // Simulate MediaStore rescan: track1 gets a brand new ID (9999L), track2 was deleted outside the app.
        val rescannedTrack1 = originalTrack1.copy(id = 9999L, contentUri = "content://media/9999")
        val assembled = PlaylistAssembler.assemble(
            playlists = listOf(playlist),
            entries = entries,
            tracks = listOf(rescannedTrack1),
        ).single()

        assertEquals(2, assembled.totalItemCount)
        assertEquals(1, assembled.availableTracks.size)
        assertEquals(9999L, assembled.availableTracks.single().id)
        assertEquals(1, assembled.missingCount)
        assertEquals(180_000L, assembled.totalDurationMs)

        assertFalse(assembled.items[0].isMissing)
        assertEquals(9999L, assembled.items[0].track?.id)

        assertTrue(assembled.items[1].isMissing)
        assertNull(assembled.items[1].track)
        assertEquals("Deleted Song", assembled.items[1].fallbackTitle)
    }

    @Test
    fun `exported Room v6 schema json contains playlists and playlist_tracks tables with stableKey index`() {
        val direct = File("schemas/com.namnh.nichee.data.db.NicheeDatabase/6.json")
        val schemaFile = if (direct.isFile) {
            direct
        } else {
            File("app", "schemas/com.namnh.nichee.data.db.NicheeDatabase/6.json")
        }
        assertTrue("Expected exported Room v6 schema at ${schemaFile.absolutePath}", schemaFile.isFile)
        val json = schemaFile.readText()
        assertTrue(json.contains("\"version\": 6"))
        assertTrue(json.contains("\"tableName\": \"playlists\""))
        assertTrue(json.contains("\"tableName\": \"playlist_tracks\""))
        assertTrue(json.contains("\"name\": \"index_playlist_tracks_playlistId_position\""))
        assertTrue(json.contains("\"name\": \"index_playlist_tracks_stableKey\""))
    }

    private fun sampleTrack(id: Long, folder: String, file: String, durationMs: Long): Track = Track(
        id = id,
        contentUri = "content://media/$id",
        title = file.substringBeforeLast('.'),
        artist = "Queen",
        album = "Greatest Hits",
        albumArtist = "Queen",
        trackNumber = 1,
        discNumber = 1,
        year = 1975,
        durationMs = durationMs,
        sizeBytes = 10_000_000L,
        dateModifiedSec = 1L,
        relativeFolderPath = folder,
        fileName = file,
        mimeType = "audio/flac",
        formatLabel = "FLAC",
        sampleRateHz = 44_100,
        bitDepth = 16,
        bitrateKbps = 950,
        channels = 2,
        replayGainTrackDb = null,
        replayGainAlbumDb = null,
        replayGainTrackPeak = null,
        replayGainAlbumPeak = null,
    )
}
