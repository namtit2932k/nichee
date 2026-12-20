package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySearchEngineTest {

    @Test
    fun search_matchesMultiTokenAcrossTitleArtistAlbumAndFolder() {
        val tracks = listOf(
            sampleTrack(
                1,
                "Concorde",
                "Black Country, New Road",
                "Ants from up There",
                "Music/Modern/Black Country, New Road/2022 - Ants from up There",
            ),
            sampleTrack(
                2,
                "Turbines/Pigs",
                "Black Country, New Road",
                "Live at Bush Hall",
                "Music/Modern/Black Country, New Road/2023 - Live at Bush Hall",
            ),
            sampleTrack(3, "Starless", "King Crimson", "Red", "Music/Prog/King Crimson/1974 - Red"),
        )

        val bcnrResult = LibrarySearchEngine.search("black bush", "Music/Modern", tracks)
        assertEquals(listOf(2L), bcnrResult.tracks.map { it.id })
        assertEquals(listOf("Live at Bush Hall"), bcnrResult.albums.map { it.title })

        val blankResult = LibrarySearchEngine.search("   ", "Music", tracks)
        assertTrue(blankResult.tracks.isEmpty())
        assertTrue(blankResult.albums.isEmpty())
    }

    @Test
    fun search_isDiacriticInsensitiveForVietnameseAndUnicodeQueries() {
        val tracks = listOf(
            sampleTrack(
                1,
                "Svefn-g-englar",
                "Sigur Rós",
                "Ágætis byrjun",
                "Music/Modern/Sigur Rós/1999 - Ágætis byrjun",
            ),
            sampleTrack(2, "Đêm Nằm Mơ Phố", "Thu Phương", "Nhạc Việt", "Music/Others/Thu Phương/Nhạc Việt"),
        )

        val unicodeResult = LibrarySearchEngine.search("sigur ros", "Music/Modern", tracks)
        assertEquals(listOf("Ágætis byrjun"), unicodeResult.albums.map { it.title })

        val unaccentedViet = LibrarySearchEngine.search("dem nam mo pho", "Music", tracks)
        assertEquals(listOf(2L), unaccentedViet.tracks.map { it.id })
    }

    @Test
    fun search_tenThousandTracksCompletesQuicklyAndCapsResults() {
        val tracks = List(10_000) { idx ->
            sampleTrack(
                id = idx.toLong() + 1,
                title = "Track $idx Symphony",
                artist = "Artist ${idx % 100}",
                album = "Album ${idx % 500}",
                folder = "Music/Classic/Artist ${idx % 100}/Album ${idx % 500}",
            )
        }
        val startNs = System.nanoTime()
        val result = LibrarySearchEngine.search("symphony artist 5", "Music", tracks)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        assertTrue(result.tracks.isNotEmpty())
        assertTrue(result.tracks.size <= 100)
        assertTrue("Expected search over 10k tracks < 1500ms, took ${elapsedMs}ms", elapsedMs < 1500L)
    }

    @Test
    fun buildIndex_and_searchIndex_matchesDirectSearchAndReusesNormalizedTokens() {
        val tracks = listOf(
            sampleTrack(
                1,
                "Svefn-g-englar",
                "Sigur Rós",
                "Ágætis byrjun",
                "Music/Modern/Sigur Rós/1999 - Ágætis byrjun",
            ),
            sampleTrack(2, "Đêm Nằm Mơ Phố", "Thu Phương", "Nhạc Việt", "Music/Others/Thu Phương/Nhạc Việt"),
            sampleTrack(3, "Starless", "King Crimson", "Red", "Music/Prog/King Crimson/1974 - Red"),
        )
        val index = LibrarySearchEngine.buildIndex(rootFolder = "Music", tracks = tracks)
        val r1 = LibrarySearchEngine.searchIndex("sigur ros", index)
        val r2 = LibrarySearchEngine.searchIndex("dem nam mo", index)
        val r3 = LibrarySearchEngine.searchIndex("crimson red", index)

        assertEquals(listOf(1L), r1.tracks.map { it.id })
        assertEquals(listOf("Ágætis byrjun"), r1.albums.map { it.title })
        assertEquals(listOf(2L), r2.tracks.map { it.id })
        assertEquals(listOf(3L), r3.tracks.map { it.id })
    }

    private fun sampleTrack(id: Long, title: String, artist: String, album: String, folder: String): Track = Track(
        id = id,
        contentUri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        albumArtist = artist,
        trackNumber = 1,
        discNumber = 1,
        year = 2022,
        durationMs = 240_000L,
        sizeBytes = 30_000_000L,
        dateModifiedSec = 0L,
        relativeFolderPath = folder,
        fileName = "01.flac",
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
