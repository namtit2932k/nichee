package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.FavoriteTrackEntity
import com.namnh.nichee.data.db.PlayHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidAutoLibraryTreeTest {

    private val t1 = sampleTrack(
        1L,
        "Music/Classic/Queen",
        "01.flac",
        "Bohemian Rhapsody",
        "Queen",
        "A Night at the Opera",
        dateModified = 100L,
    )
    private val t2 = sampleTrack(
        2L,
        "Music/Classic/Queen",
        "02.flac",
        "Love of My Life",
        "Queen",
        "A Night at the Opera",
        dateModified = 200L,
    )
    private val t3 =
        sampleTrack(3L, "Music/Viet/Trinh", "01.flac", "Diễm Xưa", "Trịnh Công Sơn", "Tuyển Tập", dateModified = 300L)

    private fun sampleSnapshot(withHistory: Boolean = true): AutoLibrarySnapshot {
        val playlist = PlaylistSummary(
            id = 7L,
            name = "Road Trip",
            items = listOf(
                PlaylistItem(10L, t2.stableKey, t2, t2.title, t2.artist, 0),
                PlaylistItem(11L, "music/missing.flac", null, "Missing", "None", 1),
                PlaylistItem(12L, t3.stableKey, t3, t3.title, t3.artist, 2),
            ),
            availableTracks = listOf(t2, t3),
            missingCount = 1,
            totalDurationMs = t2.durationMs + t3.durationMs,
            coverTrackUri = t2.contentUri,
            coverCacheKey = null,
            updatedAtMs = 2L,
        )
        val history = if (withHistory) {
            listOf(
                PlayHistoryEntity(t1.stableKey, playCount = 3, lastPlayedAtMs = 5_000L, totalPlayedMs = 600_000L),
                PlayHistoryEntity(t3.stableKey, playCount = 1, lastPlayedAtMs = 2_000L, totalPlayedMs = 200_000L),
            )
        } else {
            emptyList()
        }
        return AutoLibrarySnapshot(
            tracks = listOf(t1, t2, t3),
            rootFolder = "Music",
            folderAliases = mapOf("Music/Classic" to "Classic Rock"),
            playlists = listOf(playlist),
            playHistory = history,
            favorites = listOf(
                FavoriteTrackEntity(t1.stableKey, addedAtMs = 1_000L),
                FavoriteTrackEntity("music/deleted.flac", addedAtMs = 2_000L),
                FavoriteTrackEntity(t3.stableKey, addedAtMs = 3_000L),
            ),
        )
    }

    @Test
    fun `root exposes 5 browsable Android Auto tabs including Favorites`() {
        val children = AndroidAutoLibraryTree.getChildren(AndroidAutoLibraryTree.ROOT_ID, sampleSnapshot())
        assertEquals(
            listOf(
                AndroidAutoLibraryTree.RECENT_ID,
                AndroidAutoLibraryTree.FAVORITES_ID,
                AndroidAutoLibraryTree.FOLDERS_ID,
                AndroidAutoLibraryTree.ALBUMS_ID,
                AndroidAutoLibraryTree.PLAYLISTS_ID,
            ),
            children.map { it.mediaId },
        )
        assertTrue(children.all { it.isBrowsable && !it.isPlayable })
    }

    @Test
    fun `favorites tab orders newest first skips missing keys and expands full queue`() {
        val snapshot = sampleSnapshot()
        val favNodes = AndroidAutoLibraryTree.getChildren(AndroidAutoLibraryTree.FAVORITES_ID, snapshot)
        assertEquals(listOf(3L, 1L), favNodes.mapNotNull { it.track?.id })
        assertTrue(favNodes.all { it.isPlayable && !it.isBrowsable })

        val queue = AndroidAutoLibraryTree.resolveQueue(favNodes[1].mediaId, snapshot)
        assertNotNull(queue)
        assertEquals(listOf(3L, 1L), queue!!.tracks.map { it.id })
        assertEquals(1, queue.startIndex)
    }

    @Test
    fun `recent tab prefers play history and falls back to recently added when history is empty`() {
        val fromHistory = AndroidAutoLibraryTree.getChildren(
            AndroidAutoLibraryTree.RECENT_ID,
            sampleSnapshot(withHistory = true),
        )
        assertEquals(listOf(1L, 3L), fromHistory.mapNotNull { it.track?.id })

        val fallback = AndroidAutoLibraryTree.getChildren(
            AndroidAutoLibraryTree.RECENT_ID,
            sampleSnapshot(withHistory = false),
        )
        assertEquals(listOf(3L, 2L, 1L), fallback.mapNotNull { it.track?.id })
    }

    @Test
    fun `folders honor display aliases and expand folder queue on track selection`() {
        val snapshot = sampleSnapshot()
        val rootFolders = AndroidAutoLibraryTree.getChildren(AndroidAutoLibraryTree.FOLDERS_ID, snapshot)
        assertEquals(listOf("Classic Rock", "Viet"), rootFolders.map { it.title })

        val classicSub = AndroidAutoLibraryTree.getChildren(rootFolders.first().mediaId, snapshot)
        assertEquals(listOf("Queen"), classicSub.map { it.title })

        val queenTracks = AndroidAutoLibraryTree.getChildren(classicSub.first().mediaId, snapshot)
        assertEquals(listOf("Bohemian Rhapsody", "Love of My Life"), queenTracks.map { it.title })
        assertTrue(queenTracks.all { it.isPlayable && !it.isBrowsable })

        val queue = AndroidAutoLibraryTree.resolveQueue(queenTracks[1].mediaId, snapshot)
        assertNotNull(queue)
        assertEquals(listOf(1L, 2L), queue!!.tracks.map { it.id })
        assertEquals(1, queue.startIndex)
    }

    @Test
    fun `albums and playlists expand surrounding queue and skip missing playlist items`() {
        val snapshot = sampleSnapshot()

        val albums = AndroidAutoLibraryTree.getChildren(AndroidAutoLibraryTree.ALBUMS_ID, snapshot)
        val opera = albums.first { it.title == "A Night at the Opera" }
        val albumTracks = AndroidAutoLibraryTree.getChildren(opera.mediaId, snapshot)
        assertEquals(2, albumTracks.size)

        val albumQueue = AndroidAutoLibraryTree.resolveQueue(albumTracks[1].mediaId, snapshot)
        assertEquals(listOf(1L, 2L), albumQueue?.tracks?.map { it.id })
        assertEquals(1, albumQueue?.startIndex)

        val playlists = AndroidAutoLibraryTree.getChildren(AndroidAutoLibraryTree.PLAYLISTS_ID, snapshot)
        assertEquals(1, playlists.size)
        val plTracks = AndroidAutoLibraryTree.getChildren(playlists.first().mediaId, snapshot)
        assertEquals(listOf(2L, 3L), plTracks.mapNotNull { it.track?.id })

        val plQueue = AndroidAutoLibraryTree.resolveQueue(plTracks[1].mediaId, snapshot)
        assertEquals(listOf(2L, 3L), plQueue?.tracks?.map { it.id })
        assertEquals(1, plQueue?.startIndex)
    }

    @Test
    fun `search matches diacritic-insensitively and pagination handles boundaries safely`() {
        val snapshot = sampleSnapshot()
        val vietSearch = AndroidAutoLibraryTree.search("diem xua", snapshot)
        assertTrue(vietSearch.any { it.track?.id == 3L })
        assertFalse(vietSearch.isEmpty())

        val all = AndroidAutoLibraryTree.getChildren(AndroidAutoLibraryTree.ROOT_ID, snapshot)
        assertEquals(2, AndroidAutoLibraryTree.paginate(all, page = 0, pageSize = 2).size)
        assertEquals(2, AndroidAutoLibraryTree.paginate(all, page = 1, pageSize = 2).size)
        assertEquals(1, AndroidAutoLibraryTree.paginate(all, page = 2, pageSize = 2).size)
        assertTrue(AndroidAutoLibraryTree.paginate(all, page = 3, pageSize = 2).isEmpty())
        assertTrue(AndroidAutoLibraryTree.paginate(all, page = -1, pageSize = 2).isEmpty())
        assertTrue(AndroidAutoLibraryTree.paginate(all, page = 0, pageSize = 0).isEmpty())
        assertEquals(5, AndroidAutoLibraryTree.paginate(all, page = 0, pageSize = Int.MAX_VALUE).size)
    }

    @Test
    fun `getItem resolves browsable folder nodes with folder aliases`() {
        val snapshot = AutoLibrarySnapshot(
            tracks = listOf(
                sampleTrack(1L, "Music/Classic Rock/Dark Side", "01.flac", "Time", "Pink Floyd", "DSOTM", 10L),
            ),
            rootFolder = "Music",
            folderAliases = mapOf("Music/Classic Rock" to "Rock Classics"),
        )
        val item = AndroidAutoLibraryTree.getItem("auto:folder:Music/Classic Rock", snapshot)
        assertTrue(item != null)
        assertEquals(AutoNodeKind.FOLDER, item!!.kind)
        assertEquals("Rock Classics", item.title)
        assertTrue(item.isBrowsable)
        assertFalse(item.isPlayable)
    }

    private fun sampleTrack(
        id: Long,
        folder: String,
        file: String,
        title: String,
        artist: String,
        album: String,
        dateModified: Long,
    ): Track = Track(
        id = id,
        contentUri = "content://media/$id",
        title = title,
        artist = artist,
        album = album,
        albumArtist = artist,
        trackNumber = id.toInt(),
        discNumber = 1,
        year = 1975,
        durationMs = 240_000L,
        sizeBytes = 10_000_000L,
        dateModifiedSec = dateModified,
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
        stableKey = "$folder/$file".lowercase(),
    )
}
