package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.PlayHistoryEntity
import kotlin.system.measureNanoTime
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Repeatable JVM micro-benchmark for core pure-Kotlin library pipelines at 3,500 and 20,000 tracks.
 * Prints median milliseconds (2 warmups + 5 measured runs) for before/after tracking in PERF_BASELINE.md.
 */
class PerformanceBaselineBenchmarkTest {

    @Test
    fun benchmarkCorePipelinesAt3500And20000Tracks() {
        for (count in listOf(3_500, 20_000)) {
            val tracks = buildSyntheticLibrary(count)
            val history = buildSyntheticHistory(tracks, limit = 500)
            val snapshot = AutoLibrarySnapshot(
                tracks = tracks,
                rootFolder = "Music",
                playHistory = history,
            )
            val sampleAlbums = FolderAlbumGrouper.groupAlbums("Music", tracks)
            val sampleAlbumId = sampleAlbums[sampleAlbums.size / 2].id
            val m3uEntries = (0 until 500).map { idx ->
                val t = tracks[(idx * 37) % tracks.size]
                M3uEntry(rawPath = "../${t.relativeFolderPath}/${t.fileName}", extInfTitle = t.title)
            }

            val groupMs = measureMedianMs {
                val res = FolderAlbumGrouper.groupAlbums("Music", tracks)
                assertTrue(res.isNotEmpty())
            }
            val treeMs = measureMedianMs {
                val res = FolderAlbumGrouper.buildFolderTree("Music", tracks)
                assertTrue(res.subfolders.isNotEmpty())
            }
            val filterMs = measureMedianMs {
                val res = FolderExclusionHelper.filterTracks(
                    tracks = tracks,
                    rootFolder = "Music",
                    excludedPaths = setOf("Music/Artist_001", "Music/Artist_002"),
                )
                assertTrue(res.isNotEmpty())
            }
            val searchBuildMs = measureMedianMs {
                val idx = LibrarySearchEngine.buildIndex("Music", tracks)
                assertTrue(idx.trackEntries.size == count)
            }
            val index = LibrarySearchEngine.buildIndex("Music", tracks)
            val searchCachedMs = measureMedianMs {
                val res = LibrarySearchEngine.searchIndex("artist 012 album", index)
                assertTrue(res.tracks.isNotEmpty())
            }
            val searchColdMs = measureMedianMs {
                val res = LibrarySearchEngine.search("artist 012 album", "Music", tracks)
                assertTrue(res.tracks.isNotEmpty())
            }
            val historyMs = measureMedianMs {
                val recent = ListeningStatsAssembler.recentlyPlayed(tracks, history)
                val most = ListeningStatsAssembler.mostPlayed(tracks, history)
                val summary = ListeningStatsAssembler.summarize(history)
                assertTrue(recent.isNotEmpty() && most.isNotEmpty() && summary.totalPlays > 0)
            }
            val autoAlbumOpenMs = measureMedianMs {
                val children = AndroidAutoLibraryTree.getChildren("auto:album:$sampleAlbumId", snapshot)
                assertTrue(children.isNotEmpty())
            }
            val autoSearchMs = measureMedianMs {
                val res = AndroidAutoLibraryTree.search("artist 012", snapshot)
                assertTrue(res.isNotEmpty())
            }
            val m3uMatchMs = measureMedianMs {
                val matched = M3uPlaylistParser.matchEntries(m3uEntries, tracks)
                assertTrue(matched.matchedTracks.size == 500)
            }

            println(
                "BENCHMARK[$count tracks]: " +
                    "groupAlbums=${fmt(groupMs)}ms | " +
                    "listFolderTree=${fmt(treeMs)}ms | " +
                    "filterTracks=${fmt(filterMs)}ms | " +
                    "searchBuildIndex=${fmt(searchBuildMs)}ms | " +
                    "searchCached=${fmt(searchCachedMs)}ms | " +
                    "searchCold=${fmt(searchColdMs)}ms | " +
                    "historyStats=${fmt(historyMs)}ms | " +
                    "autoAlbumOpen=${fmt(autoAlbumOpenMs)}ms | " +
                    "autoSearch=${fmt(autoSearchMs)}ms | " +
                    "m3uMatch500=${fmt(m3uMatchMs)}ms",
            )
        }
    }

    private fun measureMedianMs(warmups: Int = 2, runs: Int = 5, block: () -> Unit): Double {
        repeat(warmups) { block() }
        val samples = DoubleArray(runs) {
            measureNanoTime(block) / 1_000_000.0
        }
        samples.sort()
        return samples[runs / 2]
    }

    private fun fmt(ms: Double): String = String.format(java.util.Locale.US, "%.2f", ms)

    private fun buildSyntheticLibrary(count: Int): List<Track> {
        val tracksPerAlbum = 10
        val albumsPerArtist = 5
        val genres = arrayOf("Rock", "Jazz", "Classical", "Electronic", "Folk")
        return List(count) { i ->
            val albumIdx = i / tracksPerAlbum
            val artistIdx = albumIdx / albumsPerArtist
            val trackNo = (i % tracksPerAlbum) + 1
            val discNo = if (albumIdx % 7 == 0 && trackNo > 5) 2 else 1
            val artist = "Artist_%03d".format(artistIdx)
            val album = "Album_%04d".format(albumIdx)
            val discSuffix = if (albumIdx % 7 == 0) "/CD$discNo" else ""
            val folder = "Music/$artist/${1970 + (albumIdx % 55)} - $album$discSuffix"
            val file = "%02d - Track_%05d.flac".format(trackNo, i)
            Track(
                id = i.toLong() + 1L,
                contentUri = "content://media/external/audio/media/${i + 1}",
                title = "Track $i Song Name",
                artist = artist,
                album = album,
                albumArtist = artist,
                trackNumber = trackNo,
                discNumber = discNo,
                year = 1970 + (albumIdx % 55),
                genre = genres[albumIdx % genres.size],
                durationMs = 180_000L + (i % 180) * 1_000L,
                sizeBytes = 28_000_000L,
                dateModifiedSec = 1_700_000_000L + i.toLong(),
                relativeFolderPath = folder,
                fileName = file,
                mimeType = "audio/flac",
                formatLabel = "FLAC",
                sampleRateHz = if (i % 4 == 0) 96_000 else 44_100,
                bitDepth = if (i % 4 == 0) 24 else 16,
                bitrateKbps = if (i % 4 == 0) 2800 else 950,
                channels = 2,
                replayGainTrackDb = -4.2f,
                replayGainAlbumDb = -4.0f,
                replayGainTrackPeak = 0.98f,
                replayGainAlbumPeak = 0.99f,
            )
        }
    }

    private fun buildSyntheticHistory(tracks: List<Track>, limit: Int): List<PlayHistoryEntity> {
        val count = minOf(limit, tracks.size)
        return List(count) { i ->
            val track = tracks[(i * 7) % tracks.size]
            PlayHistoryEntity(
                stableKey = track.stableKey,
                playCount = (i % 25) + 1,
                lastPlayedAtMs = 1_700_000_000_000L + i * 60_000L,
                totalPlayedMs = ((i % 25) + 1) * 180_000L,
            )
        }
    }
}
