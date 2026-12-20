package com.namnh.nichee.data.lyrics

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.LyricsDao
import com.namnh.nichee.data.db.LyricsEntity
import com.namnh.nichee.domain.LyricsParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsRepositoryTest {

    @Test
    fun `network error is not cached as negative lookup and retries when network recovers`() = runTest {
        val dao = FakeLyricsDao()
        var attempts = 0
        val sampleDoc = LyricsParser.parse("[00:05.00]Hello world", "LRCLIB")!!

        val repository = LyricsRepository(
            lyricsDao = dao,
            readLocalLrc = { null },
            readEmbeddedFlac = { null },
            isOnlineEnabled = { true },
            isNetEaseEnabled = { false },
            ioDispatcher = Dispatchers.Unconfined,
            lrcLibLookupOverride = {
                attempts++
                if (attempts == 1) OnlineLyricsResult.NetworkError else OnlineLyricsResult.Found(sampleDoc)
            },
        )

        val track = sampleTrack(id = 101L)
        assertNull(repository.loadLyrics(track))
        assertEquals(1, attempts)
        assertNull(dao.getByTrackId(track.id))

        val recovered = repository.loadLyrics(track)
        assertNotNull(recovered)
        assertEquals(2, attempts)
        assertEquals("LRCLIB", recovered?.source)
        assertNotNull(dao.getByTrackId(track.id))
    }

    @Test
    fun `definitive not-found response is cached for the session and skipped on repeat open`() = runTest {
        val dao = FakeLyricsDao()
        var attempts = 0

        val repository = LyricsRepository(
            lyricsDao = dao,
            readLocalLrc = { null },
            readEmbeddedFlac = { null },
            isOnlineEnabled = { true },
            isNetEaseEnabled = { false },
            ioDispatcher = Dispatchers.Unconfined,
            lrcLibLookupOverride = {
                attempts++
                OnlineLyricsResult.NotFound
            },
        )

        val track = sampleTrack(id = 102L)
        assertNull(repository.loadLyrics(track))
        assertNull(repository.loadLyrics(track))
        assertEquals(1, attempts)

        // Explicit forceRefresh clears negative cache and retries
        assertNull(repository.loadLyrics(track, forceRefresh = true))
        assertEquals(2, attempts)
    }

    @Test
    fun `secondary provider network error keeps primary found lyrics and caches them`() = runTest {
        val dao = FakeLyricsDao()
        val lrcDoc = LyricsParser.parse("[00:10.00]Line synced", "LRCLIB")!!

        val repository = LyricsRepository(
            lyricsDao = dao,
            readLocalLrc = { null },
            readEmbeddedFlac = { null },
            isOnlineEnabled = { true },
            isNetEaseEnabled = { true },
            ioDispatcher = Dispatchers.Unconfined,
            lrcLibLookupOverride = { OnlineLyricsResult.Found(lrcDoc) },
            netEaseLookupOverride = { OnlineLyricsResult.NetworkError },
        )

        val track = sampleTrack(id = 103L)
        val result = repository.loadLyrics(track)
        assertNotNull(result)
        assertEquals("LRCLIB", result?.source)
        assertNotNull(dao.getByTrackId(track.id))
    }

    @Test
    fun `http error classification distinguishes retryable network errors from definitive not found`() {
        assertEquals(HttpFetchResult.NotFound, LyricsRepository.classifyHttpErrorCode(404))
        assertEquals(HttpFetchResult.NotFound, LyricsRepository.classifyHttpErrorCode(400))
        assertEquals(HttpFetchResult.NetworkError, LyricsRepository.classifyHttpErrorCode(408))
        assertEquals(HttpFetchResult.NetworkError, LyricsRepository.classifyHttpErrorCode(429))
        assertEquals(HttpFetchResult.NetworkError, LyricsRepository.classifyHttpErrorCode(500))
        assertEquals(HttpFetchResult.NetworkError, LyricsRepository.classifyHttpErrorCode(503))
    }

    private fun sampleTrack(id: Long): Track = Track(
        id = id,
        contentUri = "content://media/external/audio/media/$id",
        title = "Let It Rock",
        artist = "Bon Jovi",
        album = "Slippery When Wet",
        albumArtist = "Bon Jovi",
        trackNumber = 1,
        discNumber = 1,
        year = 1986,
        durationMs = 325_000L,
        sizeBytes = 10_000_000L,
        dateModifiedSec = 1L,
        relativeFolderPath = "Music/Classic/Bon Jovi",
        fileName = "01 - Let It Rock.flac",
        mimeType = "audio/flac",
        formatLabel = "FLAC",
        sampleRateHz = 96_000,
        bitDepth = 24,
        bitrateKbps = 3000,
        channels = 2,
        replayGainTrackDb = null,
        replayGainAlbumDb = null,
        replayGainTrackPeak = null,
        replayGainAlbumPeak = null,
    )

    private class FakeLyricsDao : LyricsDao {
        private val store = HashMap<Long, LyricsEntity>()
        override suspend fun getByTrackId(trackId: Long): LyricsEntity? = store[trackId]
        override suspend fun upsert(entity: LyricsEntity) {
            store[entity.trackId] = entity
        }
        override suspend fun deleteByTrackId(trackId: Long) {
            store.remove(trackId)
        }
    }
}
