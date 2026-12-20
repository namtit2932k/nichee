package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderNode
import com.namnh.nichee.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySortModeTest {

    private fun track(id: Long, title: String, year: Int, durationMs: Long) = Track(
        id = id,
        contentUri = "content://t/$id",
        title = title,
        artist = "Artist",
        album = "Album",
        albumArtist = "Artist",
        trackNumber = id.toInt(),
        discNumber = 1,
        year = year,
        durationMs = durationMs,
        sizeBytes = 1_000L,
        dateModifiedSec = 0L,
        relativeFolderPath = "Music/Test",
        fileName = "$id.flac",
        mimeType = "audio/flac",
        formatLabel = "FLAC",
        sampleRateHz = 44100,
        bitDepth = 16,
        bitrateKbps = 900,
        channels = 2,
        replayGainTrackDb = null,
        replayGainAlbumDb = null,
        replayGainTrackPeak = null,
        replayGainAlbumPeak = null,
    )

    @Test
    fun sortAlbumsByYearAndDurationAndName() {
        val a = Album("1", "Zebra", "A", "Music/A", "", listOf(track(1, "T1", 2020, 120_000L)), year = 2020)
        val b = Album(
            "2",
            "Alpha",
            "B",
            "Music/B",
            "",
            listOf(track(2, "T2", 2024, 60_000L), track(3, "T3", 2024, 60_000L)),
            year = 2024,
        )
        val c = Album("3", "Middle", "C", "Music/C", "", listOf(track(4, "T4", 0, 300_000L)), year = 0)

        assertEquals(
            listOf("Alpha", "Middle", "Zebra"),
            LibrarySorter.sortAlbums(listOf(a, b, c), LibrarySortMode.NAME_ASC).map {
                it.title
            },
        )
        assertEquals(
            listOf("Zebra", "Middle", "Alpha"),
            LibrarySorter.sortAlbums(listOf(a, b, c), LibrarySortMode.NAME_DESC).map {
                it.title
            },
        )
        assertEquals(
            listOf("Alpha", "Zebra", "Middle"),
            LibrarySorter.sortAlbums(listOf(a, b, c), LibrarySortMode.YEAR_DESC).map {
                it.title
            },
        )
        assertEquals(
            listOf("Zebra", "Alpha", "Middle"),
            LibrarySorter.sortAlbums(listOf(a, b, c), LibrarySortMode.YEAR_ASC).map {
                it.title
            },
        )
        assertEquals(
            listOf("Middle", "Alpha", "Zebra"),
            LibrarySorter.sortAlbums(listOf(a, b, c), LibrarySortMode.DURATION_DESC).map {
                it.title
            },
        )
        assertEquals(
            listOf("Alpha", "Middle", "Zebra"),
            LibrarySorter.sortAlbums(listOf(a, b, c), LibrarySortMode.TRACK_COUNT_DESC).map {
                it.title
            },
        )
    }

    @Test
    fun sortFoldersByTrackCountAndDuration() {
        val f1 = FolderNode(
            "Music/A",
            "Classic",
            albumCount = 5,
            trackCount = 50,
            totalDurationMs = 100_000L,
            coverTrackUri = null,
        )
        val f2 = FolderNode(
            "Music/B",
            "Prog",
            albumCount = 2,
            trackCount = 200,
            totalDurationMs = 500_000L,
            coverTrackUri = null,
        )

        assertEquals(
            listOf("Prog", "Classic"),
            LibrarySorter.sortFolders(listOf(f1, f2), LibrarySortMode.TRACK_COUNT_DESC).map {
                it.name
            },
        )
        assertEquals(
            listOf("Prog", "Classic"),
            LibrarySorter.sortFolders(listOf(f1, f2), LibrarySortMode.DURATION_DESC).map {
                it.name
            },
        )
        assertEquals(
            listOf("Prog", "Classic"),
            LibrarySorter.sortFolders(listOf(f1, f2), LibrarySortMode.NAME_DESC).map {
                it.name
            },
        )
    }
}
