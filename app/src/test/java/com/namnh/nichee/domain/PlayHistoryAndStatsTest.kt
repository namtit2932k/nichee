package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.PlayHistoryEntity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayHistoryAndStatsTest {

    @Test
    fun `threshold uses 15s for normal songs and 50 percent for short tracks`() {
        assertEquals(15_000L, PlayHistoryTracker.qualificationThresholdMs(240_000L))
        assertEquals(15_000L, PlayHistoryTracker.qualificationThresholdMs(30_000L))
        assertEquals(10_000L, PlayHistoryTracker.qualificationThresholdMs(20_000L))
        assertEquals(5_000L, PlayHistoryTracker.qualificationThresholdMs(10_000L))
        assertEquals(1_000L, PlayHistoryTracker.qualificationThresholdMs(1_500L))
        assertEquals(500L, PlayHistoryTracker.qualificationThresholdMs(500L))
        assertEquals(15_000L, PlayHistoryTracker.qualificationThresholdMs(0L))
    }

    @Test
    fun `seeking or skipping before threshold never records a play`() {
        val tracker = PlayHistoryTracker()
        assertNull(
            tracker.onTrackChanged(
                stableKey = "music/album/01.flac",
                durationMs = 240_000L,
                isCurrentlyPlaying = true,
                nowElapsedMs = 1_000L,
                nowWallMs = 100_000L,
            ),
        )
        // User plays 8 seconds then skips to the next song (even if they sought to 3:55 in between)
        val switchEvent = tracker.onTrackChanged(
            stableKey = "music/album/02.flac",
            durationMs = 200_000L,
            isCurrentlyPlaying = true,
            nowElapsedMs = 9_000L,
            nowWallMs = 108_000L,
        )
        assertNull(switchEvent)
    }

    @Test
    fun `pause and resume accumulates real playing time and records play once`() {
        val tracker = PlayHistoryTracker()
        tracker.onTrackChanged(
            stableKey = "music/album/01.flac",
            durationMs = 180_000L,
            isCurrentlyPlaying = true,
            nowElapsedMs = 1_000L,
            nowWallMs = 500_000L,
        )
        // Play 7 seconds then pause
        assertNull(tracker.onPlayingPaused(nowElapsedMs = 8_000L, nowWallMs = 507_000L))
        // Paused for 2 full minutes (must not count!)
        assertNull(tracker.onPlayingStarted(nowElapsedMs = 128_000L, nowWallMs = 627_000L))
        assertEquals(8_000L, tracker.remainingUntilQualificationMs(nowElapsedMs = 128_000L))

        // 8 more seconds of playback -> hits 15s threshold exactly
        val recordEvent = tracker.onTimerCheckpoint(nowElapsedMs = 136_000L, nowWallMs = 635_000L)
        assertEquals(
            PlayCommitEvent.RecordPlay(
                stableKey = "music/album/01.flac",
                playedAtMs = 635_000L,
                deltaPlayedMs = 15_000L,
            ),
            recordEvent,
        )
        // Already recorded: remaining timer is null and no duplicate RecordPlay
        assertNull(tracker.remainingUntilQualificationMs(nowElapsedMs = 136_000L))
        assertNull(tracker.onTimerCheckpoint(nowElapsedMs = 156_000L, nowWallMs = 655_000L))

        // Listening 45s more then pausing flushes ONLY the extra listening time
        val extraEvent = tracker.onPlayingPaused(nowElapsedMs = 181_000L, nowWallMs = 680_000L)
        assertEquals(
            PlayCommitEvent.AddListeningTime(
                stableKey = "music/album/01.flac",
                deltaPlayedMs = 45_000L,
            ),
            extraEvent,
        )
    }

    @Test
    fun `repeat transition resets tracker while same track recreate preserves progress`() {
        val tracker = PlayHistoryTracker()
        tracker.onTrackChanged(
            stableKey = "music/album/short.flac",
            durationMs = 20_000L, // threshold = 10s
            isCurrentlyPlaying = true,
            nowElapsedMs = 0L,
            nowWallMs = 1_000L,
        )
        // Player recreated mid-song at 6s (forceReset = false) -> keeps 6s progress
        assertNull(
            tracker.onTrackChanged(
                stableKey = "music/album/short.flac",
                durationMs = 20_000L,
                isCurrentlyPlaying = true,
                nowElapsedMs = 6_000L,
                nowWallMs = 7_000L,
                forceReset = false,
            ),
        )
        assertEquals(4_000L, tracker.remainingUntilQualificationMs(6_000L))

        // Hits 10s -> first play recorded
        val firstPlay = tracker.onTimerCheckpoint(10_000L, 11_000L)
        assertTrue(firstPlay is PlayCommitEvent.RecordPlay)

        // Track repeats (forceReset = true) at 20s -> flushes remaining 10s and resets for 2nd play
        val repeatFlush = tracker.onTrackChanged(
            stableKey = "music/album/short.flac",
            durationMs = 20_000L,
            isCurrentlyPlaying = true,
            nowElapsedMs = 20_000L,
            nowWallMs = 21_000L,
            forceReset = true,
        )
        assertEquals(
            PlayCommitEvent.AddListeningTime("music/album/short.flac", 10_000L),
            repeatFlush,
        )
        assertEquals(10_000L, tracker.remainingUntilQualificationMs(20_000L))

        val secondPlay = tracker.onTimerCheckpoint(30_000L, 31_000L)
        assertTrue(secondPlay is PlayCommitEvent.RecordPlay)
    }

    @Test
    fun `liveSessionSnapshot tracks real-time uncommitted playback and zeroes seamlessly after commit`() {
        val tracker = PlayHistoryTracker()
        tracker.onTrackChanged(
            stableKey = "music/album/live.flac",
            durationMs = 180_000L,
            isCurrentlyPlaying = true,
            nowElapsedMs = 1_000L,
            nowWallMs = 10_000L,
        )
        val snap1 = tracker.liveSessionSnapshot(nowElapsedMs = 1_000L)
        assertTrue(snap1.isPlaying)
        assertEquals(0L, snap1.currentUncommittedMs(1_000L))
        assertEquals(6_000L, snap1.currentUncommittedMs(7_000L))

        // Commit at 15s -> uncommitted resets to 0 immediately while still playing
        val commit = tracker.onTimerCheckpoint(nowElapsedMs = 16_000L, nowWallMs = 25_000L)
        assertEquals(
            PlayCommitEvent.RecordPlay("music/album/live.flac", 25_000L, 15_000L),
            commit,
        )
        val snapAfterCommit = tracker.liveSessionSnapshot(nowElapsedMs = 16_000L)
        assertTrue(snapAfterCommit.isPlaying)
        assertEquals(0L, snapAfterCommit.currentUncommittedMs(16_000L))
        assertEquals(4_000L, snapAfterCommit.currentUncommittedMs(20_000L))

        // Pause at 20s -> flushes 4s, live snapshot stops ticking at 0
        val pauseFlush = tracker.onPlayingPaused(nowElapsedMs = 20_000L, nowWallMs = 29_000L)
        assertEquals(PlayCommitEvent.AddListeningTime("music/album/live.flac", 4_000L), pauseFlush)
        val snapPaused = tracker.liveSessionSnapshot(nowElapsedMs = 20_000L)
        assertEquals(false, snapPaused.isPlaying)
        assertEquals(0L, snapPaused.currentUncommittedMs(50_000L))
    }

    @Test
    fun `assembler ranks recently played, most played, recently added and resolves stableKey`() {
        val t1 = sampleTrack(101L, "Music/Rock", "a.flac", dateModifiedSec = 100L)
        val t2 = sampleTrack(102L, "Music/Rock", "b.flac", dateModifiedSec = 300L)
        val t3 = sampleTrack(
            id = -55L,
            folder = "Music/OST",
            file = "disc.flac",
            dateModifiedSec = 200L,
            stableKeyOverride = "music/ost/disc.flac#cue:02",
        )
        val tracks = listOf(t1, t2, t3)

        val history = listOf(
            PlayHistoryEntity(t1.stableKey, playCount = 5, lastPlayedAtMs = 1_000L, totalPlayedMs = 900_000L),
            PlayHistoryEntity(t3.stableKey, playCount = 5, lastPlayedAtMs = 4_000L, totalPlayedMs = 700_000L),
            PlayHistoryEntity(t2.stableKey, playCount = 2, lastPlayedAtMs = 5_000L, totalPlayedMs = 300_000L),
            PlayHistoryEntity(
                "music/deleted/gone.flac",
                playCount = 99,
                lastPlayedAtMs = 9_000L,
                totalPlayedMs = 1_000_000L,
            ),
        )

        val recent = ListeningStatsAssembler.recentlyPlayed(tracks, history)
        assertEquals(listOf(t2.id, t3.id, t1.id), recent.map { it.track.id })

        // Tie on playCount=5 breaks by most recent lastPlayedAtMs (t3 before t1)
        val most = ListeningStatsAssembler.mostPlayed(tracks, history)
        assertEquals(listOf(t3.id, t1.id, t2.id), most.map { it.track.id })
        assertEquals(5, most.first().playCount)

        val added = ListeningStatsAssembler.recentlyAdded(tracks)
        assertEquals(listOf(t2.id, t3.id, t1.id), added.map { it.id })

        val summary = ListeningStatsAssembler.summarize(history)
        assertEquals(111, summary.totalPlays)
        assertEquals(4, summary.uniqueTracksPlayed)
        assertEquals(2_900_000L, summary.totalListeningMs)
    }

    @Test
    fun `exported Room v8 schema json contains play_history table and indices`() {
        val direct = File("schemas/com.namnh.nichee.data.db.NicheeDatabase/8.json")
        val schemaFile = if (direct.isFile) {
            direct
        } else {
            File("app", "schemas/com.namnh.nichee.data.db.NicheeDatabase/8.json")
        }
        assertTrue("Expected exported Room v8 schema at ${schemaFile.absolutePath}", schemaFile.isFile)
        val json = schemaFile.readText()
        assertTrue(json.contains("\"version\": 8"))
        assertTrue(json.contains("\"tableName\": \"play_history\""))
        assertTrue(json.contains("\"name\": \"index_play_history_lastPlayedAtMs\""))
        assertTrue(json.contains("\"name\": \"index_play_history_playCount_lastPlayedAtMs\""))
    }

    private fun sampleTrack(
        id: Long,
        folder: String,
        file: String,
        dateModifiedSec: Long,
        stableKeyOverride: String? = null,
    ): Track = Track(
        id = id,
        contentUri = "content://media/$id",
        title = file.substringBeforeLast('.'),
        artist = "Artist",
        album = "Album",
        albumArtist = "Artist",
        trackNumber = 1,
        discNumber = 1,
        year = 2024,
        durationMs = 180_000L,
        sizeBytes = 5_000_000L,
        dateModifiedSec = dateModifiedSec,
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
        stableKey = stableKeyOverride ?: "$folder/$file".lowercase(),
    )
}
