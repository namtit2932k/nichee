package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderExclusionHelperTest {

    private fun fakeTrack(id: Long, folder: String): Track = Track(
        id = id,
        contentUri = "content://media/$id",
        title = "Track $id",
        artist = "Artist",
        album = "Album",
        albumArtist = "Artist",
        trackNumber = id.toInt(),
        discNumber = 1,
        year = 2024,
        durationMs = 180_000L,
        sizeBytes = 10_000_000L,
        dateModifiedSec = 0L,
        relativeFolderPath = folder,
        fileName = "$id.flac",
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

    private val sampleTracks = listOf(
        fakeTrack(1, "Music/Modern/BCNR/Ants"),
        fakeTrack(2, "Music/Modern/BCNR/Bush"),
        fakeTrack(3, "Music/Modern/GYBE/Skinny"),
        fakeTrack(4, "Music/Classic/ACDC/BackInBlack"),
        fakeTrack(5, "Download/Podcast"),
    )

    @Test
    fun `filterTracks excludes folder and all nested subfolders`() {
        val filtered = FolderExclusionHelper.filterTracks(
            tracks = sampleTracks,
            rootFolder = "Music",
            excludedPaths = setOf("Music/Modern/BCNR"),
        )
        assertEquals(listOf(3L, 4L), filtered.map { it.id })
    }

    @Test
    fun `buildFolderTreeNodes creates sorted hierarchy with accurate counts`() {
        val nodes = FolderExclusionHelper.buildFolderTreeNodes(sampleTracks, "Music")
        assertEquals(
            listOf(
                "Music/Classic" to 0,
                "Music/Classic/ACDC" to 1,
                "Music/Classic/ACDC/BackInBlack" to 2,
                "Music/Modern" to 0,
                "Music/Modern/BCNR" to 1,
                "Music/Modern/BCNR/Ants" to 2,
                "Music/Modern/BCNR/Bush" to 2,
                "Music/Modern/GYBE" to 1,
                "Music/Modern/GYBE/Skinny" to 2,
            ),
            nodes.map { it.path to it.depth },
        )
        val modern = nodes.first { it.path == "Music/Modern" }
        assertEquals(3, modern.totalTrackCount)
        assertTrue(modern.hasChildren)
    }

    @Test
    fun `selectionStateFor returns PARTIAL when only one child is excluded`() {
        val nodes = FolderExclusionHelper.buildFolderTreeNodes(sampleTracks, "Music")
        val excluded = setOf("Music/Modern/BCNR")

        assertEquals(
            FolderSelectionState.PARTIAL,
            FolderExclusionHelper.selectionStateFor("Music/Modern", nodes, excluded),
        )
        assertEquals(
            FolderSelectionState.EXCLUDED,
            FolderExclusionHelper.selectionStateFor("Music/Modern/BCNR/Ants", nodes, excluded),
        )
        assertEquals(
            FolderSelectionState.INCLUDED,
            FolderExclusionHelper.selectionStateFor("Music/Modern/GYBE", nodes, excluded),
        )
    }

    @Test
    fun `toggleFolder splits ancestor exclusion when re-enabling a single subfolder`() {
        val nodes = FolderExclusionHelper.buildFolderTreeNodes(sampleTracks, "Music")
        // Exclude entire Modern folder first
        val step1 = FolderExclusionHelper.toggleFolder("Music/Modern", nodes, emptySet())
        assertEquals(setOf("Music/Modern"), step1)

        // Now re-enable ONLY Music/Modern/BCNR/Ants
        val step2 = FolderExclusionHelper.toggleFolder("Music/Modern/BCNR/Ants", nodes, step1)
        assertFalse(FolderExclusionHelper.isPathExcluded("Music/Modern/BCNR/Ants", step2))
        assertTrue(FolderExclusionHelper.isPathExcluded("Music/Modern/BCNR/Bush", step2))
        assertTrue(FolderExclusionHelper.isPathExcluded("Music/Modern/GYBE/Skinny", step2))
        assertFalse(FolderExclusionHelper.isPathExcluded("Music/Classic/ACDC/BackInBlack", step2))
    }

    @Test
    fun `computeSelectionStates returns PARTIAL when folder has direct loose tracks and all subfolders excluded`() {
        val tracks = listOf(
            fakeTrack(1, "Music/LooseMix"),
            fakeTrack(2, "Music/LooseMix/SubAlbum"),
        )
        val nodes = FolderExclusionHelper.buildFolderTreeNodes(tracks, "Music")
        val excluded = setOf("Music/LooseMix/SubAlbum")
        val states = FolderExclusionHelper.computeSelectionStates(nodes, excluded)

        assertEquals(FolderSelectionState.PARTIAL, states["Music/LooseMix"])
        assertEquals(FolderSelectionState.EXCLUDED, states["Music/LooseMix/SubAlbum"])
        assertEquals(
            FolderSelectionState.PARTIAL,
            FolderExclusionHelper.selectionStateFor("Music/LooseMix", nodes, excluded),
        )
    }
}
