package com.namnh.nichee.data.lyrics

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.LyricsDao
import com.namnh.nichee.data.db.LyricsEntity
import com.namnh.nichee.domain.LyricsParser
import com.namnh.nichee.domain.LyricsSyncTier
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
        assertNull(dao.getByStableKey(track.stableKey))

        val recovered = repository.loadLyrics(track)
        assertNotNull(recovered)
        assertEquals(2, attempts)
        assertEquals("LRCLIB", recovered?.source)
        assertNotNull(dao.getByStableKey(track.stableKey))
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
        assertNotNull(dao.getByStableKey(track.stableKey))
    }

    @Test
    fun `cached lyrics survive MediaStore ID changes when folder and filename stay the same`() = runTest {
        val dao = FakeLyricsDao()
        var onlineCalls = 0
        val syncedDoc = LyricsParser.parse("[00:12.00]Cached line", "LRCLIB")!!

        val repository = LyricsRepository(
            lyricsDao = dao,
            readLocalLrc = { null },
            readEmbeddedFlac = { null },
            isOnlineEnabled = { true },
            isNetEaseEnabled = { false },
            ioDispatcher = Dispatchers.Unconfined,
            lrcLibLookupOverride = {
                onlineCalls++
                OnlineLyricsResult.Found(syncedDoc)
            },
        )

        val original = sampleTrack(id = 1001L)
        assertNotNull(repository.loadLyrics(original))
        assertEquals(1, onlineCalls)

        // Simulate MediaStore assigning a brand new ID and modified file size after external tag edit.
        val rescanned = original.copy(
            id = 99_999L,
            contentUri = "content://media/external/audio/media/99999",
            sizeBytes = original.sizeBytes + 4096L,
        )
        val cachedAfterRescan = repository.loadLyrics(rescanned)
        assertNotNull(cachedAfterRescan)
        assertEquals("LRCLIB", cachedAfterRescan?.source)
        assertEquals(1, onlineCalls)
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

    @Test
    fun `netease endpoints use unencrypted search and lyric v1 and upgrade line synced to word synced`() = runTest {
        val searchUrl = LyricsRepository.buildNetEaseSearchUrl("Bon+Jovi", limit = 5)
        assertTrue(searchUrl.contains("/api/search/get?"))
        assertFalse("Encrypted /web endpoint must not be used", searchUrl.contains("/api/search/get/web"))

        val lyricUrl = LyricsRepository.buildNetEaseLyricUrl(3951280L)
        assertTrue(lyricUrl.startsWith("https://interface.music.163.com/api/song/lyric/v1?"))
        assertTrue(lyricUrl.contains("yv=0"))

        val dao = FakeLyricsDao()
        val lrcDoc = LyricsParser.parse("[01:23.52]The weekend comes to this town", "LRCLIB")!!
        val yrcDoc = LyricsParser.parse(
            "[83520,2520](83520,210,0)The (83730,660,0)weekend (84390,420,0)comes",
            "NetEase YRC",
        )!!
        assertEquals(LyricsSyncTier.LINE_SYNCED, lrcDoc.tier)
        assertEquals(LyricsSyncTier.WORD_SYNCED, yrcDoc.tier)

        val repository = LyricsRepository(
            lyricsDao = dao,
            readLocalLrc = { null },
            readEmbeddedFlac = { null },
            isOnlineEnabled = { true },
            isNetEaseEnabled = { true },
            ioDispatcher = Dispatchers.Unconfined,
            lrcLibLookupOverride = { OnlineLyricsResult.Found(lrcDoc) },
            netEaseLookupOverride = { OnlineLyricsResult.Found(yrcDoc) },
        )

        val result = repository.loadLyrics(sampleTrack(id = 200L))
        assertNotNull(result)
        assertEquals(LyricsSyncTier.WORD_SYNCED, result?.tier)
        assertEquals("NetEase YRC", result?.source)
    }

    @Test
    fun `concurrent loadLyrics requests for same stableKey deduplicate into a single network fetch`() = runTest {
        val dao = FakeLyricsDao()
        val gate = CompletableDeferred<Unit>()
        val sampleDoc = LyricsParser.parse("[00:02.00]Deduped line", "LRCLIB")!!
        var lookupCalls = 0
        val repository = LyricsRepository(
            lyricsDao = dao,
            readLocalLrc = { null },
            readEmbeddedFlac = { null },
            isOnlineEnabled = { true },
            isNetEaseEnabled = { false },
            ioDispatcher = Dispatchers.Unconfined,
            lrcLibLookupOverride = {
                lookupCalls++
                gate.await()
                OnlineLyricsResult.Found(sampleDoc)
            },
        )
        val track = sampleTrack(id = 301L)
        val first = async { repository.loadLyrics(track) }
        val second = async { repository.loadLyrics(track) }
        gate.complete(Unit)

        assertEquals("[00:02.00]Deduped line", first.await()?.rawContent)
        assertEquals("[00:02.00]Deduped line", second.await()?.rawContent)
        assertEquals(1, lookupCalls)
    }

    @Test
    fun `blank artist skips exact lrclib api get and queries search directly`() = runTest {
        val dao = FakeLyricsDao()
        val requestedUrls = mutableListOf<String>()
        val repository = LyricsRepository(
            lyricsDao = dao,
            readLocalLrc = { null },
            readEmbeddedFlac = { null },
            isOnlineEnabled = { true },
            isNetEaseEnabled = { false },
            ioDispatcher = Dispatchers.Unconfined,
            httpGet = { url, _ ->
                requestedUrls.add(url)
                HttpFetchResult.NotFound
            },
        )
        val untaggedTrack = sampleTrack(id = 302L).copy(artist = "", albumArtist = "")
        assertNull(repository.loadLyrics(untaggedTrack))
        assertEquals(1, requestedUrls.size)
        assertTrue(requestedUrls.single().contains("/api/search?"))
        assertFalse(requestedUrls.single().contains("/api/get?"))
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
        private val store = HashMap<String, LyricsEntity>()
        override suspend fun getByStableKey(stableKey: String): LyricsEntity? = store[stableKey]
        override suspend fun upsert(entity: LyricsEntity) {
            store[entity.stableKey] = entity
        }
    }
}
