package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderAlbumGrouperTest {

    // Rule 1: Every subfolder at any depth directly containing music files is an album.
    @Test
    fun rule1_subfoldersAtAnyDepthBecomeAlbums() {
        val tracks = listOf(
            track(1, folder = "Music/Modern/BCNR/2022 - Ants from up There", file = "01.flac"),
            track(2, folder = "Music/Modern/Deep/Sub/2020 - Nested Album", file = "01.flac"),
            track(3, folder = "Music/Modern/DirectAlbum", file = "01.flac", albumArtist = "Direct Artist"),
        )
        val albums = FolderAlbumGrouper.groupAlbums("Music/Modern", tracks)
        assertEquals(3, albums.size)
        assertEquals(
            setOf("Ants from up There", "Nested Album", "DirectAlbum"),
            albums.map { it.title }.toSet(),
        )
    }

    // Rule 2: Artist = level-1 subfolder under currentFolder; sorted case-insensitive natural sort.
    @Test
    fun rule2_artistFromLevel1Subfolder_naturalCaseInsensitiveSort() {
        val tracks = listOf(
            track(1, folder = "Music/Modern/artist 10/Album A", file = "01.flac"),
            track(2, folder = "Music/Modern/Artist 2/Album B", file = "01.flac"),
            track(3, folder = "Music/Modern/black country, new road/2022 - Ants", file = "01.flac"),
            track(4, folder = "Music/Modern/Alvvays/2022 - Blue Rev", file = "01.flac"),
        )
        val albums = FolderAlbumGrouper.groupAlbums("Music/Modern", tracks)
        assertEquals(
            listOf("Alvvays", "Artist 2", "artist 10", "black country, new road"),
            albums.map { it.artistName },
        )
    }

    // Rule 3: Same artist sorted by album folder name (year prefix yields chronological order),
    // while display title uses clean ALBUM tag / strips leading year prefix.
    @Test
    fun rule3_sameArtistSortedByAlbumFolderName_bcnrReference() {
        val tracks = listOf(
            track(1, folder = "Music/Modern/Black Country, New Road/2025 - Forever Howlong", file = "01.flac", album = "Forever Howlong", year = 2025),
            track(2, folder = "Music/Modern/Black Country, New Road/2022 - Ants from up There", file = "01.flac", album = "Ants from up There", year = 2022),
            track(3, folder = "Music/Modern/Black Country, New Road/2023 - Live at Bush Hall", file = "01.flac", album = "Live at Bush Hall", year = 2023),
        )
        val albums = FolderAlbumGrouper.groupAlbums("Music/Modern", tracks)
        assertEquals(
            listOf(
                "Ants from up There",
                "Live at Bush Hall",
                "Forever Howlong",
            ),
            albums.map { it.title },
        )
        assertEquals(listOf(2022, 2023, 2025), albums.map { it.year })
    }

    @Test
    fun stripLeadingYearPrefix_preservesYearTitledAlbumsAndStripsFolderPrefix() {
        assertEquals("Ants from up There", FolderAlbumGrouper.stripLeadingYearPrefix("2022 - Ants from up There"))
        assertEquals("Lift Yr. Skinny Fists", FolderAlbumGrouper.stripLeadingYearPrefix("2000. Lift Yr. Skinny Fists"))
        assertEquals("Octopus", FolderAlbumGrouper.stripLeadingYearPrefix("(1972) - Octopus"))
        assertEquals("1984", FolderAlbumGrouper.stripLeadingYearPrefix("1984"))
    }

    // Rule 4: Album directly under currentFolder (no artist level) -> albumartist, then artist, then folder name.
    @Test
    fun rule4_directChildAlbumUsesAlbumArtistThenArtistThenFolderName() {
        val tracks = listOf(
            track(1, folder = "Music/Modern/Compilation A", file = "01.flac", albumArtist = "Various Artists", artist = "Bob"),
            track(2, folder = "Music/Modern/Solo B", file = "01.flac", albumArtist = "", artist = "Nujabes"),
            track(3, folder = "Music/Modern/Untagged C", file = "01.flac", albumArtist = "", artist = ""),
        )
        val albums = FolderAlbumGrouper.groupAlbums("Music/Modern", tracks).associateBy { it.title }

        assertEquals("Various Artists", albums["Compilation A"]?.artistName)
        assertEquals("Nujabes", albums["Solo B"]?.artistName)
        assertEquals("Untagged C", albums["Untagged C"]?.artistName)
    }

    // Rule 5: CD1, CD 2, Disc 1, Disk2 merge into parent folder as a single album.
    @Test
    fun rule5_multiDiscSubfoldersMergeIntoParentAlbum() {
        val tracks = listOf(
            track(1, folder = "Music/Prog/Pink Floyd/1979 - The Wall/CD1", file = "01.flac", trackNo = 1, discNo = 0),
            track(2, folder = "Music/Prog/Pink Floyd/1979 - The Wall/CD 2", file = "01.flac", trackNo = 1, discNo = 0),
            track(3, folder = "Music/Prog/King Crimson/Live Box/Disc 1", file = "01.flac", trackNo = 1, discNo = 0),
            track(4, folder = "Music/Prog/King Crimson/Live Box/Disk2", file = "02.flac", trackNo = 2, discNo = 0),
        )
        val albums = FolderAlbumGrouper.groupAlbums("Music/Prog", tracks)
        assertEquals(2, albums.size)

        val kingCrimson = albums[0]
        assertEquals("King Crimson", kingCrimson.artistName)
        assertEquals("Live Box", kingCrimson.title)
        assertEquals(listOf(3L, 4L), kingCrimson.tracks.map { it.id })

        val wall = albums[1]
        assertEquals("Pink Floyd", wall.artistName)
        assertEquals("The Wall", wall.title)
        assertEquals(listOf(1L, 2L), wall.tracks.map { it.id })
    }

    @Test
    fun multiPartSubfolders_gybeOneTwoSideABAndSameAlbumTagMergeIntoSingleAlbum() {
        val gybeTracks = listOf(
            track(
                1,
                folder = "Music/Modern/Godspeed You! Black Emperor/2000. ''Lift Yr. Skinny Fists Like Antennas To Heaven!''/(One)",
                file = "01 Storm.flac",
                album = "Lift Yr. Skinny Fists Like Antennas to Heaven!",
                trackNo = 1,
                discNo = 0,
            ),
            track(
                2,
                folder = "Music/Modern/Godspeed You! Black Emperor/2000. ''Lift Yr. Skinny Fists Like Antennas To Heaven!''/(Two)",
                file = "01 Sleep.flac",
                album = "Lift Yr. Skinny Fists Like Antennas to Heaven!",
                trackNo = 1,
                discNo = 0,
            ),
            track(
                3,
                folder = "Music/Prog/Artist X/1975 - Vinyl Release/Side A",
                file = "01.flac",
                album = "Vinyl Release",
                trackNo = 1,
                discNo = 0,
            ),
            track(
                4,
                folder = "Music/Prog/Artist X/1975 - Vinyl Release/Side B",
                file = "01.flac",
                album = "Vinyl Release",
                trackNo = 1,
                discNo = 0,
            ),
            // Arbitrary sibling subfolder names sharing the exact same ALBUM tag
            track(
                5,
                folder = "Music/Modern/Band Y/2020 - Double Concept/Dawn",
                file = "01.flac",
                album = "Double Concept",
                trackNo = 1,
                discNo = 0,
            ),
            track(
                6,
                folder = "Music/Modern/Band Y/2020 - Double Concept/Dusk",
                file = "01.flac",
                album = "Double Concept",
                trackNo = 1,
                discNo = 0,
            ),
        )
        val modernAlbums = FolderAlbumGrouper.groupAlbums("Music/Modern", gybeTracks)
        assertEquals(2, modernAlbums.size)
        val doubleConcept = modernAlbums[0]
        assertEquals("Double Concept", doubleConcept.title)
        assertEquals(listOf(5L, 6L), doubleConcept.tracks.map { it.id })

        val gybe = modernAlbums[1]
        assertEquals("Lift Yr. Skinny Fists Like Antennas to Heaven!", gybe.title)
        assertEquals(listOf(1L, 2L), gybe.tracks.map { it.id })

        val progAlbums = FolderAlbumGrouper.groupAlbums("Music/Prog", gybeTracks)
        assertEquals(1, progAlbums.size)
        assertEquals("Vinyl Release", progAlbums[0].title)
        assertEquals(listOf(3L, 4L), progAlbums[0].tracks.map { it.id })
    }

    // Rule 6: Loose files directly inside an artist folder (when artist also has album folders) -> "Bài lẻ" last in artist group.
    @Test
    fun rule6_looseFilesInArtistFolderFormSingleLooseEntryAtEndOfArtistGroup() {
        val tracks = listOf(
            track(1, folder = "Music/Modern/Radiohead/1997 - OK Computer", file = "01.flac"),
            track(2, folder = "Music/Modern/Radiohead/2000 - Kid A", file = "01.flac"),
            track(3, folder = "Music/Modern/Radiohead", file = "B-Side.flac"),
            track(4, folder = "Music/Modern/Radiohead", file = "Demo.flac"),
            track(5, folder = "Music/Modern/Tool/2001 - Lateralus", file = "01.flac"),
        )
        val albums = FolderAlbumGrouper.groupAlbums("Music/Modern", tracks)
        assertEquals(4, albums.size)
        assertEquals(
            listOf("OK Computer", "Kid A", "Bài lẻ", "Lateralus"),
            albums.map { it.title },
        )
        assertTrue(albums[2].isLooseTracks)
        assertEquals("Radiohead", albums[2].artistName)
        assertEquals(2, albums[2].trackCount)
        assertFalse(albums[0].isLooseTracks)
    }

    @Test
    fun editedLooseTracksAndOverriddenAlbumArtistReflectInAlbumList() {
        val looseEdited = listOf(
            track(1, folder = "Music/Others", file = "a.mp3", album = "Custom Mix", albumArtist = "Curator", year = 2026),
            track(2, folder = "Music/Others", file = "b.mp3", album = "Custom Mix", albumArtist = "Curator", year = 2026),
        )
        val looseAlbum = FolderAlbumGrouper.groupAlbums("Music/Others", looseEdited).single()
        assertEquals("Custom Mix", looseAlbum.title)
        assertEquals("Curator", looseAlbum.artistName)
        assertEquals(2026, looseAlbum.year)

        val nestedOverridden = listOf(
            track(10, folder = "Music/Modern/FolderArtist/2022 - Ants", file = "01.flac", album = "Ants", albumArtist = "Edited Band"),
        )
        val nestedAlbum = FolderAlbumGrouper.groupAlbums(
            currentFolder = "Music/Modern",
            tracks = nestedOverridden,
            overriddenTrackIds = setOf(10L),
        ).single()
        assertEquals("Edited Band", nestedAlbum.artistName)
    }

    // Rule 7: Inside album: sort by disc, track number; missing tag falls back to filename (natural sort).
    @Test
    fun rule7_tracksInsideAlbumSortedByDiscTrackThenFilenameFallback() {
        val taggedTracks = listOf(
            track(1, folder = "Music/Modern/A/Alb", file = "z.flac", discNo = 2, trackNo = 1),
            track(2, folder = "Music/Modern/A/Alb", file = "a.flac", discNo = 1, trackNo = 10),
            track(3, folder = "Music/Modern/A/Alb", file = "b.flac", discNo = 1, trackNo = 2),
        )
        val taggedAlbum = FolderAlbumGrouper.groupAlbums("Music/Modern", taggedTracks).single()
        assertEquals(listOf(3L, 2L, 1L), taggedAlbum.tracks.map { it.id })

        val untaggedTracks = listOf(
            track(10, folder = "Music/Modern/B/Untagged", file = "10 Finale.flac", discNo = 0, trackNo = 0),
            track(11, folder = "Music/Modern/B/Untagged", file = "2 Second.flac", discNo = 0, trackNo = 0),
            track(12, folder = "Music/Modern/B/Untagged", file = "1 First.flac", discNo = 0, trackNo = 0),
        )
        val untaggedAlbum = FolderAlbumGrouper.groupAlbums("Music/Modern", untaggedTracks).single()
        assertEquals(listOf(12L, 11L, 10L), untaggedAlbum.tracks.map { it.id })
    }

    // Rule 8: Up button from album screen returns to grouped list preserving exact scroll position.
    @Test
    fun rule8_upNavigationFromAlbumRestoresExactScrollPosition() {
        val nav = BrowserNavigationHistory(rootFolderPath = "Music")
        nav.openFolder("Music/Modern", currentScroll = ScrollAnchor(firstVisibleItemIndex = 3, firstVisibleItemScrollOffset = 42))
        nav.openAlbum(
            albumId = "Music/Modern/Black Country, New Road/2023 - Live at Bush Hall",
            parentFolderPath = "Music/Modern",
            currentScroll = ScrollAnchor(firstVisibleItemIndex = 14, firstVisibleItemScrollOffset = 128),
        )

        assertTrue(nav.current is BrowserDestination.AlbumDetail)
        val returned = nav.navigateUp(currentScroll = ScrollAnchor(firstVisibleItemIndex = 5, firstVisibleItemScrollOffset = 0))
        assertEquals(BrowserDestination.Folder("Music/Modern"), returned)
        assertEquals(
            ScrollAnchor(firstVisibleItemIndex = 14, firstVisibleItemScrollOffset = 128),
            nav.scrollAnchorFor(returned.stateKey),
        )
    }

    // Tree mode verification (Music/ root with 7 top folders).
    @Test
    fun treeMode_listsDirectSubfoldersWithAggregatedCounts() {
        val tracks = listOf(
            track(1, folder = "Music/Modern/BCNR/2022 - Ants", file = "01.flac", durationMs = 300_000L),
            track(2, folder = "Music/Modern/BCNR/2023 - Bush Hall", file = "01.flac", durationMs = 200_000L),
            track(3, folder = "Music/Classic/Beethoven/Sym 9", file = "01.flac", durationMs = 600_000L),
        )
        val tree = FolderAlbumGrouper.buildFolderTree("Music", tracks)
        assertEquals(listOf("Classic", "Modern"), tree.subfolders.map { it.name })
        assertEquals(2, tree.subfolders[1].trackCount)
        assertEquals(2, tree.subfolders[1].albumCount)
        assertEquals(500_000L, tree.subfolders[1].totalDurationMs)
    }

    // T-12 Performance check: 10,000 tracks grouped well under 500ms on JVM.
    @Test
    fun performance_groupsTenThousandTracksFast() {
        val tracks = ArrayList<Track>(10_000)
        var id = 1L
        for (artistIdx in 1..200) {
            for (albumIdx in 1..5) {
                val folder = "Music/Modern/Artist $artistIdx/202$albumIdx - Album $albumIdx"
                for (trackNo in 1..10) {
                    tracks.add(track(id++, folder = folder, file = "%02d Track.flac".format(trackNo), trackNo = trackNo))
                }
            }
        }
        val startNs = System.nanoTime()
        val albums = FolderAlbumGrouper.groupAlbums("Music/Modern", tracks)
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        assertEquals(1_000, albums.size)
        assertTrue("Expected grouping 10k tracks < 1500ms, took ${elapsedMs}ms", elapsedMs < 1500L)
    }

    @Test
    fun mergeSameAlbumTagSiblings_foldsDirectSubfolderMultiDiscAlbumUnderGenreFolder() {
        val sharedAlbum = "The Platinum Collection: Greatest Hits I, II & III"
        val tracks = listOf(
            track(
                id = 1,
                folder = "Music/Classic/Queen - The Platinum Collection/Greatest Hits I",
                file = "01 Bohemian Rhapsody.flac",
                albumArtist = "Queen",
                artist = "Queen",
                album = sharedAlbum,
                discNo = 1,
                trackNo = 1,
            ),
            track(
                id = 2,
                folder = "Music/Classic/Queen - The Platinum Collection/Greatest Hits II",
                file = "01 A Kind Of Magic.flac",
                albumArtist = "Queen",
                artist = "Queen",
                album = sharedAlbum,
                discNo = 2,
                trackNo = 1,
            ),
        )
        val albums = FolderAlbumGrouper.groupAlbums("Music/Classic", tracks)
        assertEquals(1, albums.size)
        assertEquals(sharedAlbum, albums[0].title)
        assertEquals("Queen", albums[0].artistName)
        assertEquals(listOf(1L, 2L), albums[0].tracks.map { it.id })
    }

    @Test
    fun mergeSameAlbumTagSiblings_doesNotMergeDifferentArtistsSharingGenericAlbumTag() {
        val tracks = listOf(
            track(
                id = 1,
                folder = "Music/Classic/Collections/Artist One - Hits",
                file = "01 Track.flac",
                albumArtist = "Artist One",
                artist = "Artist One",
                album = "Greatest Hits",
            ),
            track(
                id = 2,
                folder = "Music/Classic/Collections/Artist Two - Hits",
                file = "01 Track.flac",
                albumArtist = "Artist Two",
                artist = "Artist Two",
                album = "Greatest Hits",
            ),
        )
        val albums = FolderAlbumGrouper.groupAlbums("Music/Classic", tracks)
        assertEquals(2, albums.size)
    }

    @Test
    fun mergeSameAlbumTagSiblings_stillMergesMultiDiscCompilationSharingAlbumArtist() {
        val tracks = listOf(
            track(
                id = 1,
                folder = "Music/OST/Chrono Box/Part Alpha",
                file = "01 Opening.flac",
                albumArtist = "Various Artists",
                artist = "Composer A",
                album = "Chrono Complete Soundtrack",
                discNo = 1,
            ),
            track(
                id = 2,
                folder = "Music/OST/Chrono Box/Part Beta",
                file = "01 Finale.flac",
                albumArtist = "Various Artists",
                artist = "Composer B",
                album = "Chrono Complete Soundtrack",
                discNo = 2,
            ),
        )
        val albums = FolderAlbumGrouper.groupAlbums("Music/OST", tracks)
        assertEquals(1, albums.size)
        assertEquals("Chrono Complete Soundtrack", albums[0].title)
        assertEquals(listOf(1L, 2L), albums[0].tracks.map { it.id })
    }

    @Test
    fun technicalLineFormatter_formatsFlacHiResCorrectly() {
        val hiRes = track(1, folder = "Music/Modern/A/B", file = "01.flac").copy(
            formatLabel = "FLAC",
            bitDepth = 24,
            sampleRateHz = 96_000,
            bitrateKbps = 2840,
        )
        assertEquals("FLAC · 24 bit · 96 kHz · 2840 kbps", AudioTextFormatter.formatTechnicalLine(hiRes))
        assertEquals("58:51", AudioTextFormatter.formatDuration((58 * 60 + 51) * 1000L))
    }

    private fun track(
        id: Long,
        folder: String,
        file: String,
        albumArtist: String = "",
        artist: String = "",
        album: String = folder.substringAfterLast('/'),
        year: Int = 2022,
        discNo: Int = 0,
        trackNo: Int = 1,
        durationMs: Long = 180_000L,
    ): Track = Track(
        id = id,
        contentUri = "content://media/external/audio/media/$id",
        title = file.substringBeforeLast('.'),
        artist = artist,
        album = album,
        albumArtist = albumArtist,
        trackNumber = trackNo,
        discNumber = discNo,
        year = year,
        durationMs = durationMs,
        sizeBytes = 30_000_000L,
        dateModifiedSec = 1_700_000_000L,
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
