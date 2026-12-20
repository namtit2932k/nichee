package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryCategoryBuilderTest {

    @Test
    fun buildsArtistsGenresAndYearsSortedCleanlyWithUnknownLast() {
        val tracks = listOf(
            sampleTrack(
                1,
                "Think of Me with Kindness",
                "Gentle Giant",
                "Octopus",
                1972,
                "Progressive Rock; Art Rock",
                "Music/Prog/Gentle Giant/1972 - Octopus",
            ),
            sampleTrack(
                2,
                "Concorde",
                "Black Country, New Road",
                "Ants from up There",
                2022,
                "Post-Rock / Indie Rock",
                "Music/Modern/BCNR/2022 - Ants from up There",
            ),
            sampleTrack(
                3,
                "Chaos Space Marine",
                "Black Country, New Road",
                "Ants from up There",
                2022,
                "Post-Rock",
                "Music/Modern/BCNR/2022 - Ants from up There",
            ),
            sampleTrack(4, "Mystery Track", "", "Unknown Album", 0, "", "Music/Others/Mystery"),
        )

        val allTracks = LibraryCategoryBuilder.buildAllTracks(tracks)
        assertEquals(
            listOf("Chaos Space Marine", "Concorde", "Mystery Track", "Think of Me with Kindness"),
            allTracks.map {
                it.title
            },
        )

        val artists = LibraryCategoryBuilder.buildArtists(tracks)
        assertEquals(listOf("Black Country, New Road", "Gentle Giant", "Chưa rõ nghệ sĩ"), artists.map { it.title })
        assertEquals(2, artists[0].trackCount)

        val genres = LibraryCategoryBuilder.buildGenres(tracks)
        assertEquals(
            listOf("Art Rock", "Indie Rock", "Post-Rock", "Progressive Rock", "Chưa rõ thể loại"),
            genres.map {
                it.title
            },
        )
        assertEquals(2, genres.first { it.title == "Post-Rock" }.trackCount)

        val years = LibraryCategoryBuilder.buildYears(tracks)
        assertEquals(listOf("2022", "1972", "Chưa rõ năm"), years.map { it.title })
        assertEquals(2, years[0].trackCount)
    }

    private fun sampleTrack(
        id: Long,
        title: String,
        artist: String,
        album: String,
        year: Int,
        genre: String,
        folder: String,
    ): Track = Track(
        id = id,
        contentUri = "content://media/external/audio/media/$id",
        title = title,
        artist = artist,
        album = album,
        albumArtist = artist,
        trackNumber = id.toInt(),
        discNumber = 1,
        year = year,
        genre = genre,
        durationMs = 200_000L,
        sizeBytes = 25_000_000L,
        dateModifiedSec = 0L,
        relativeFolderPath = folder,
        fileName = "0$id.flac",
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
    )
}
