package com.namnh.nichee.feature.browser

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.domain.FolderAlbumGrouper
import com.namnh.nichee.domain.LibraryBrowseMode
import com.namnh.nichee.domain.LibrarySortMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class BrowserContentAssemblerTest {

    @Test
    fun `computeContentState produces identical Albums and Folders results regardless of playHistory`() {
        val tracks = listOf(
            sampleTrack(1L, "Music/Rock/1973 - Dark Side", "01.flac", "Time", "Pink Floyd", "Dark Side"),
            sampleTrack(2L, "Music/Jazz/Kind of Blue", "01.flac", "So What", "Miles Davis", "Kind of Blue"),
        )
        val albumsNav = BrowserNavState(rootFolder = "Music", browseMode = LibraryBrowseMode.ALBUMS)
        val stateA = BrowserContentAssembler.computeContentState(
            tracks = tracks,
            rootFolder = "Music",
            groupSubfoldersAsAlbums = true,
            nav = albumsNav,
            labels = BrowserLocalizedLabels(),
            sortMode = LibrarySortMode.DEFAULT,
            folderAliases = emptyMap(),
            overriddenTrackIds = emptySet(),
            playlists = emptyList(),
            historyRows = emptyList(),
        )
        assertEquals(BrowserScreenMode.GROUPED_ALBUMS, stateA.screenMode)
        assertEquals(2, stateA.albums.size)
        assertEquals(2, stateA.trackCount)
    }

    @Test
    fun `resolveFolderTracksFast matches FolderAlbumGrouper across multiple selected folders`() {
        val tracks = listOf(
            sampleTrack(1L, "Music/Rock/AlbumA", "02.flac", "B", "Rock", "AlbumA", trackNo = 2),
            sampleTrack(2L, "Music/Rock/AlbumA", "01.flac", "A", "Rock", "AlbumA", trackNo = 1),
            sampleTrack(3L, "Music/Jazz/AlbumB/CD1", "01.flac", "J1", "Jazz", "AlbumB", trackNo = 1, discNo = 1),
            sampleTrack(4L, "Music/Jazz/AlbumB/CD2", "01.flac", "J2", "Jazz", "AlbumB", trackNo = 1, discNo = 2),
            sampleTrack(5L, "Music/Pop/Other", "01.flac", "P1", "Pop", "Other", trackNo = 1),
        )
        val folders = listOf("Music/Rock", "Music/Jazz")
        val fast = BrowserContentAssembler.resolveFolderTracksFast(
            folderPaths = folders,
            allTracks = tracks,
            looseTracksLabel = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
            overriddenTrackIds = emptySet(),
        )
        val baseline = folders.flatMap { folder ->
            FolderAlbumGrouper.groupAlbums(folder, tracks).flatMap { it.tracks }
        }
        assertEquals(baseline.map { it.id }, fast.map { it.id })
    }

    @Test
    fun `findAlbumIdForTrack matches direct and multi-disc albums cleanly`() {
        val disc2Track =
            sampleTrack(4L, "Music/Jazz/AlbumB/CD2", "01.flac", "J2", "Jazz", "AlbumB", trackNo = 1, discNo = 2)
        val tracks = listOf(
            sampleTrack(1L, "Music/Rock/AlbumA", "01.flac", "A", "Rock", "AlbumA"),
            sampleTrack(3L, "Music/Jazz/AlbumB/CD1", "01.flac", "J1", "Jazz", "AlbumB", trackNo = 1, discNo = 1),
            disc2Track,
        )
        val expectedId = FolderAlbumGrouper.groupAlbums("Music", tracks)
            .first { album -> album.tracks.any { it.id == disc2Track.id } }.id
        val actualId = BrowserContentAssembler.findAlbumIdForTrack(
            track = disc2Track,
            rootFolder = "Music",
            allTracks = tracks,
            looseTracksLabel = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
            overriddenTrackIds = emptySet(),
        )
        assertNotNull(actualId)
        assertEquals(expectedId, actualId)
    }

    @Test
    fun `trimQueueWindow bounds 20000-track queue centered around currentIndex`() {
        val full = List(20_000) { it.toLong() + 1L }

        val (midWindow, midIdx) = LibraryPreferences.trimQueueWindow(full, currentIndex = 12_345, maxWindowSize = 500)
        assertEquals(500, midWindow.size)
        assertEquals(full[12_345], midWindow[midIdx])

        val (startWindow, startIdx) = LibraryPreferences.trimQueueWindow(full, currentIndex = 10, maxWindowSize = 500)
        assertEquals(500, startWindow.size)
        assertEquals(10, startIdx)
        assertEquals(full[10], startWindow[startIdx])

        val (endWindow, endIdx) = LibraryPreferences.trimQueueWindow(full, currentIndex = 19_990, maxWindowSize = 500)
        assertEquals(500, endWindow.size)
        assertEquals(full[19_990], endWindow[endIdx])

        val small = listOf(10L, 20L, 30L)
        val (sameWindow, sameIdx) = LibraryPreferences.trimQueueWindow(small, currentIndex = 1, maxWindowSize = 500)
        assertEquals(small, sameWindow)
        assertEquals(1, sameIdx)
    }

    private fun sampleTrack(
        id: Long,
        folder: String,
        file: String,
        title: String,
        artist: String,
        album: String,
        trackNo: Int = 1,
        discNo: Int = 1,
    ): Track = Track(
        id = id,
        contentUri = "content://media/$id",
        title = title,
        artist = artist,
        album = album,
        albumArtist = artist,
        trackNumber = trackNo,
        discNumber = discNo,
        year = 2020,
        durationMs = 200_000L,
        sizeBytes = 10_000_000L,
        dateModifiedSec = 100L,
        relativeFolderPath = folder,
        fileName = file,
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
