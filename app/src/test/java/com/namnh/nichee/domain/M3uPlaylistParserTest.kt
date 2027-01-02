package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uPlaylistParserTest {

    @Test
    fun `parse reads UTF-8 BOM EXTINF titles relative and Windows absolute paths`() {
        val m3u = "\uFEFF#EXTM3U\r\n" +
            "#EXTINF:354,Queen - Bohemian Rhapsody\r\n" +
            "Classic/Queen/01 - Bohemian Rhapsody.flac\r\n" +
            "# Comment line\r\n" +
            "D:\\Music\\Modern\\BCNR\\2022 - Ants\\02 - Concorde.flac\r\n" +
            "\r\n" +
            "file:///storage/emulated/0/Music/Classic/Bon%20Jovi/1-Let%20It%20Rock.flac\r\n"

        val entries = M3uPlaylistParser.parse(m3u)
        assertEquals(3, entries.size)
        assertEquals("Classic/Queen/01 - Bohemian Rhapsody.flac", entries[0].rawPath)
        assertEquals("Queen - Bohemian Rhapsody", entries[0].extInfTitle)
        assertEquals("D:\\Music\\Modern\\BCNR\\2022 - Ants\\02 - Concorde.flac", entries[1].rawPath)
        assertEquals("02 - Concorde.flac", entries[1].displayLabel)
    }

    @Test
    fun `matchEntries resolves relative and absolute paths and lists missing entries explicitly`() {
        val t1 = sampleTrack(1L, "Music/Classic/Queen", "01 - Bohemian Rhapsody.flac")
        val t2 = sampleTrack(2L, "Music/Modern/BCNR/2022 - Ants", "02 - Concorde.flac")
        val t3 = sampleTrack(3L, "Music/Classic/Bon Jovi", "1-Let It Rock.flac")
        val t4 = sampleTrack(4L, "Music/V-Pop/Đen Vâu", "01 - Bài Này.flac")

        val m3u = """
            #EXTM3U
            #EXTINF:354,Bohemian Rhapsody
            Classic/Queen/01 - Bohemian Rhapsody.flac
            D:\Music\Modern\BCNR\2022 - Ants\02 - Concorde.flac
            /storage/emulated/0/Music/Classic/Bon Jovi/1-Let It Rock.flac
            C:\Users\listener\Audio\Music\V-Pop\Đen Vâu\01 - Bài Này.flac
            #EXTINF:200,Missing Track Title
            Classic/Unknown/99 - Does Not Exist.flac
            WrongFolder/01 - Bohemian Rhapsody.flac
        """.trimIndent()

        val entries = M3uPlaylistParser.parse(m3u)
        val result = M3uPlaylistParser.matchEntries(entries, listOf(t1, t2, t3, t4), rootFolder = "Music")

        assertEquals(listOf(1L, 2L, 3L, 4L), result.matchedTracks.map { it.id })
        assertEquals(2, result.missingEntries.size)
        assertEquals("Missing Track Title", result.missingEntries[0].displayLabel)
        assertTrue(result.missingEntries[1].rawPath.contains("WrongFolder"))
    }

    @Test
    fun `preserves plus signs in file URIs, handles mixed-case File prefix, and decodes ANSI m3u bytes`() {
        val tracks = listOf(
            sampleTrack(10L, "Music/Florence + The Machine", "01 - Dog Days.flac"),
            sampleTrack(11L, "Music/Radiohead", "2+2=5.flac"),
            sampleTrack(12L, "Music/Café", "01 - Été.flac"),
        )
        val m3uText = """
            #EXTM3U
            file:///storage/emulated/0/Music/Florence%20+%20The%20Machine/01%20-%20Dog%20Days.flac
            File:///storage/emulated/0/Music/Radiohead/2+2=5.flac
        """.trimIndent()
        val entries = M3uPlaylistParser.parse(m3uText)
        val matched = M3uPlaylistParser.matchEntries(entries, tracks, rootFolder = "Music")
        assertEquals(listOf(10L, 11L), matched.matchedTracks.map { it.id })
        assertTrue(matched.missingEntries.isEmpty())

        // Windows-1252 / ANSI encoded M3U bytes decode cleanly via shared CueSheetParser.decodeCueBytes
        val ansiBytes = "#EXTM3U\r\nMusic\\Caf\u00E9\\01 - \u00C9t\u00E9.flac\r\n".toByteArray(Charsets.ISO_8859_1)
        val decodedAnsi = CueSheetParser.decodeCueBytes(ansiBytes)
        val ansiMatch = M3uPlaylistParser.matchEntries(
            M3uPlaylistParser.parse(decodedAnsi),
            tracks,
            rootFolder = "Music",
        )
        assertEquals(listOf(12L), ansiMatch.matchedTracks.map { it.id })
    }

    @Test
    fun `matchEntries matches PC and root-relative M3U paths against removable SD-card tracks`() {
        val sdTrack = sampleTrack(77L, "Music/Prog/King Crimson", "01 - 21st Century Schizoid Man.flac").copy(
            volumeName = "1234-5678",
            stableKey = "vol:1234-5678://music/prog/king crimson/01 - 21st century schizoid man.flac",
        )
        val m3u = """
            #EXTM3U
            Prog/King Crimson/01 - 21st Century Schizoid Man.flac
            D:\Audio\Music\Prog\King Crimson\01 - 21st Century Schizoid Man.flac
        """.trimIndent()
        val result = M3uPlaylistParser.matchEntries(
            entries = M3uPlaylistParser.parse(m3u),
            tracks = listOf(sdTrack),
            rootFolder = "Music",
        )
        assertEquals(listOf(77L, 77L), result.matchedTracks.map { it.id })
        assertTrue(result.missingEntries.isEmpty())
    }

    private fun sampleTrack(id: Long, folder: String, file: String): Track = Track(
        id = id,
        contentUri = "content://media/$id",
        title = file.substringBeforeLast('.'),
        artist = "Artist",
        album = "Album",
        albumArtist = "Artist",
        trackNumber = 1,
        discNumber = 1,
        year = 2022,
        durationMs = 200_000L,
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
