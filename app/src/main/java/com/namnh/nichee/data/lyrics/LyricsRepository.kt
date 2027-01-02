package com.namnh.nichee.data.lyrics

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.LyricsDao
import com.namnh.nichee.data.db.LyricsEntity
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.data.scanner.FlacHeaderParser
import com.namnh.nichee.data.scanner.PathNormalizer
import com.namnh.nichee.domain.CueSheetParser
import com.namnh.nichee.domain.LyricsDocument
import com.namnh.nichee.domain.LyricsParser
import com.namnh.nichee.domain.LyricsSyncTier
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class LyricsCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val tier: LyricsSyncTier,
    val source: String,
    val rawContent: String,
)

internal sealed interface HttpFetchResult {
    data class Success(val body: String) : HttpFetchResult
    data object NotFound : HttpFetchResult
    data object NetworkError : HttpFetchResult
}

internal sealed interface OnlineLyricsResult {
    data class Found(val document: LyricsDocument) : OnlineLyricsResult
    data object NotFound : OnlineLyricsResult
    data object NetworkError : OnlineLyricsResult
}

/**
 * Offline-first lyrics repository:
 * 1. Room offline cache (`lyrics` table)
 * 2. Local sidecar `.lrc` file (read-only via MediaStore.Files)
 * 3. Embedded FLAC Vorbis comments (`SYNCEDLYRICS` / `LYRICS` / `UNSYNCEDLYRICS`)
 * 4. Optional online lookup (LRCLIB primary + optional NetEase YRC for word-level sync), cached in Room.
 */
class LyricsRepository internal constructor(
    private val lyricsDao: LyricsDao,
    private val readLocalLrc: (Track) -> String?,
    private val readEmbeddedFlac: (Track) -> String?,
    private val isOnlineEnabled: suspend () -> Boolean,
    private val isNetEaseEnabled: suspend () -> Boolean,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val httpGet: suspend (String, Map<String, String>) -> HttpFetchResult = ::defaultHttpGet,
    private val lrcLibLookupOverride: (suspend (Track) -> OnlineLyricsResult)? = null,
    private val netEaseLookupOverride: (suspend (Track) -> OnlineLyricsResult)? = null,
) {
    constructor(
        context: Context,
        lyricsDao: LyricsDao,
        preferences: LibraryPreferences,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : this(
        lyricsDao = lyricsDao,
        readLocalLrc = { track -> readLocalSidecarLrc(context, track) },
        readEmbeddedFlac = { track -> readEmbeddedFlacLyrics(context, track) },
        isOnlineEnabled = { preferences.onlineLyricsEnabled.first() },
        isNetEaseEnabled = { preferences.neteaseLyricsEnabled.first() },
        ioDispatcher = ioDispatcher,
    )

    private val negativeLookupKeys = object : LinkedHashMap<String, Boolean>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
            size > MAX_NEGATIVE_CACHE_SIZE
    }
    private val inFlightLoads = ConcurrentHashMap<String, Deferred<LyricsDocument?>>()

    private fun isNegativeCached(key: String): Boolean = synchronized(negativeLookupKeys) {
        negativeLookupKeys.containsKey(key)
    }

    private fun markNegativeCached(key: String) {
        synchronized(negativeLookupKeys) {
            negativeLookupKeys[key] = true
        }
    }

    private fun clearNegativeCache(key: String) {
        synchronized(negativeLookupKeys) {
            negativeLookupKeys.remove(key)
        }
    }

    suspend fun loadLyrics(track: Track, forceRefresh: Boolean = false): LyricsDocument? = withContext(ioDispatcher) {
        val key = track.stableKey
        if (forceRefresh) {
            clearNegativeCache(key)
            return@withContext loadLyricsInternal(track, forceRefresh = true)
        }
        if (isNegativeCached(key)) {
            return@withContext null
        }
        inFlightLoads[key]?.takeIf { it.isActive }?.let { existing ->
            return@withContext existing.await()
        }
        coroutineScope {
            val deferred = async { loadLyricsInternal(track, forceRefresh = false) }
            val prior = inFlightLoads.putIfAbsent(key, deferred)
            if (prior != null && prior.isActive) {
                deferred.cancel()
                prior.await()
            } else {
                try {
                    deferred.await()
                } finally {
                    inFlightLoads.remove(key, deferred)
                }
            }
        }
    }

    private suspend fun loadLyricsInternal(track: Track, forceRefresh: Boolean): LyricsDocument? {
        val key = track.stableKey

        // 1. Room cache (instant & offline, keyed by stableKey so cache survives MediaStore ID changes)
        if (!forceRefresh) {
            lyricsDao.getByStableKey(key)?.let { cached ->
                LyricsParser.parse(cached.rawContent, cached.source)?.let { return it }
            }
        }

        // 2. Sidecar .lrc next to audio file (100% offline, read-only)
        coroutineContext.ensureActive()
        readLocalLrc(track)?.let { raw ->
            LyricsParser.parse(raw, "Local .lrc")?.let { doc ->
                saveToCache(key, doc)
                return doc
            }
        }

        // 3. Embedded FLAC lyrics tag (100% offline, read-only)
        coroutineContext.ensureActive()
        readEmbeddedFlac(track)?.let { raw ->
            LyricsParser.parse(raw, "Tag FLAC")?.let { doc ->
                saveToCache(key, doc)
                return doc
            }
        }

        // 4. Online lookup (strictly gated by user preference)
        if (!isOnlineEnabled()) return null

        val neteaseEnabled = isNetEaseEnabled()
        var bestDoc: LyricsDocument? = null
        var hadNetworkError = false

        // 4a. LRCLIB exact match, then fuzzy search with cleaned edition title
        coroutineContext.ensureActive()
        when (val lrcResult = lrcLibLookupOverride?.invoke(track) ?: fetchFromLrcLib(track)) {
            is OnlineLyricsResult.Found -> bestDoc = lrcResult.document
            OnlineLyricsResult.NetworkError -> hadNetworkError = true
            OnlineLyricsResult.NotFound -> Unit
        }

        // 4b. NetEase YRC upgrade/fallback (if enabled and we don't yet have WORD_SYNCED)
        if (neteaseEnabled && bestDoc?.tier != LyricsSyncTier.WORD_SYNCED) {
            coroutineContext.ensureActive()
            when (val neteaseResult = netEaseLookupOverride?.invoke(track) ?: fetchFromNetEase(track)) {
                is OnlineLyricsResult.Found -> {
                    val neteaseDoc = neteaseResult.document
                    if (bestDoc == null || neteaseDoc.tier.ordinal < bestDoc.tier.ordinal) {
                        bestDoc = neteaseDoc
                    }
                }
                OnlineLyricsResult.NetworkError -> hadNetworkError = true
                OnlineLyricsResult.NotFound -> Unit
            }
        }

        coroutineContext.ensureActive()
        if (bestDoc != null) {
            saveToCache(key, bestDoc)
        } else if (!hadNetworkError) {
            // Only cache definitive server-side misses; transient network/timeout failures must stay retryable.
            markNegativeCached(key)
        }
        return bestDoc
    }

    suspend fun searchManual(query: String): List<LyricsCandidate> = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        if (!isOnlineEnabled()) return@withContext emptyList()

        val results = ArrayList<LyricsCandidate>()
        results.addAll(searchLrcLibCandidates(trimmed))
        if (isNetEaseEnabled()) {
            results.addAll(searchNetEaseCandidates(trimmed))
        }
        results.sortedBy { it.tier.ordinal }
    }

    suspend fun applyManualCandidate(track: Track, candidate: LyricsCandidate): LyricsDocument? =
        withContext(ioDispatcher) {
            val doc = LyricsParser.parse(candidate.rawContent, candidate.source) ?: return@withContext null
            val key = track.stableKey
            clearNegativeCache(key)
            saveToCache(key, doc)
            doc
        }

    private suspend fun saveToCache(stableKey: String, doc: LyricsDocument) {
        lyricsDao.upsert(
            LyricsEntity(
                stableKey = stableKey,
                rawContent = doc.rawContent,
                format = doc.tier.name,
                source = doc.source,
                fetchedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private suspend fun fetchFromLrcLib(track: Track): OnlineLyricsResult {
        val durationSec = (track.durationMs / 1000L).toInt()
        val artist = track.effectiveArtist.ifBlank { track.artist }
        val cleanTitle = LyricsParser.cleanTrackTitleForSearch(track.title)
        var hadNetworkError = false

        // Attempt 1: exact /api/get (requires both track_name and artist_name; skip if artist is blank)
        if (artist.isNotBlank()) {
            coroutineContext.ensureActive()
            val exactParams = buildString {
                append("track_name=").append(encode(track.title))
                append("&artist_name=").append(encode(artist))
                if (track.album.isNotBlank()) append("&album_name=").append(encode(track.album))
                if (durationSec > 0) append("&duration=").append(durationSec)
            }
            when (val exactResult = httpGet("$LRCLIB_BASE/api/get?$exactParams", emptyMap())) {
                is HttpFetchResult.Success -> {
                    runCatching { JSONObject(exactResult.body) }.getOrNull()?.let { obj ->
                        parseLrcLibJsonObject(obj)?.let { return OnlineLyricsResult.Found(it) }
                    }
                }
                HttpFetchResult.NetworkError -> hadNetworkError = true
                HttpFetchResult.NotFound -> Unit
            }
        }

        // Attempt 2: fuzzy /api/search with cleaned title (handles Remastered / Remix tags)
        coroutineContext.ensureActive()
        val searchParams = buildString {
            append("track_name=").append(encode(cleanTitle))
            if (artist.isNotBlank()) append("&artist_name=").append(encode(artist))
        }
        return when (val searchResult = httpGet("$LRCLIB_BASE/api/search?$searchParams", emptyMap())) {
            is HttpFetchResult.Success -> {
                val array = runCatching { JSONArray(searchResult.body) }.getOrNull()
                val best = array?.let { pickBestLrcLibFromArray(it, durationSec) }
                when {
                    best != null -> OnlineLyricsResult.Found(best)
                    hadNetworkError -> OnlineLyricsResult.NetworkError
                    else -> OnlineLyricsResult.NotFound
                }
            }
            HttpFetchResult.NetworkError -> OnlineLyricsResult.NetworkError
            HttpFetchResult.NotFound -> {
                if (hadNetworkError) OnlineLyricsResult.NetworkError else OnlineLyricsResult.NotFound
            }
        }
    }

    private suspend fun searchLrcLibCandidates(query: String): List<LyricsCandidate> {
        val array = httpGetJsonArray("$LRCLIB_BASE/api/search?q=${encode(query)}") ?: return emptyList()
        val out = ArrayList<LyricsCandidate>()
        val limit = minOf(array.length(), 10)
        for (i in 0 until limit) {
            val obj = array.optJSONObject(i) ?: continue
            val synced = obj.optNonNullString("syncedLyrics").takeIf { it.isNotBlank() }
            val plain = obj.optNonNullString("plainLyrics").takeIf { it.isNotBlank() }
            val raw = synced ?: plain ?: continue
            val parsed = LyricsParser.parse(raw, "LRCLIB") ?: continue
            out.add(
                LyricsCandidate(
                    id = "lrclib:${obj.optLong("id", i.toLong())}",
                    title = obj.optNonNullString("trackName").ifBlank { obj.optNonNullString("name") },
                    artist = obj.optNonNullString("artistName"),
                    album = obj.optNonNullString("albumName"),
                    durationSec = obj.optDouble("duration", 0.0).toInt(),
                    tier = parsed.tier,
                    source = "LRCLIB",
                    rawContent = raw,
                ),
            )
        }
        return out
    }

    private fun parseLrcLibJsonObject(obj: JSONObject): LyricsDocument? {
        val synced = obj.optNonNullString("syncedLyrics").takeIf { it.isNotBlank() }
        val plain = obj.optNonNullString("plainLyrics").takeIf { it.isNotBlank() }
        val raw = synced ?: plain ?: return null
        return LyricsParser.parse(raw, "LRCLIB")
    }

    private fun pickBestLrcLibFromArray(array: JSONArray, targetDurationSec: Int): LyricsDocument? {
        var bestDoc: LyricsDocument? = null
        var bestScore = Int.MIN_VALUE
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val doc = parseLrcLibJsonObject(obj) ?: continue
            val dur = obj.optDouble("duration", 0.0).toInt()
            val durDiff = if (targetDurationSec > 0 && dur > 0) abs(dur - targetDurationSec) else 0
            if (targetDurationSec > 0 && dur > 0 && durDiff > 12) continue

            val tierScore = when (doc.tier) {
                LyricsSyncTier.WORD_SYNCED -> 300
                LyricsSyncTier.LINE_SYNCED -> 200
                LyricsSyncTier.PLAIN -> 50
            }
            val score = tierScore - durDiff * 5
            if (score > bestScore) {
                bestScore = score
                bestDoc = doc
            }
        }
        return bestDoc
    }

    private suspend fun fetchFromNetEase(track: Track): OnlineLyricsResult {
        val cleanTitle = LyricsParser.cleanTrackTitleForSearch(track.title)
        val artist = track.effectiveArtist.ifBlank { track.artist }
        val query = listOf(artist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ")
        val targetDurationSec = (track.durationMs / 1000L).toInt()

        coroutineContext.ensureActive()
        val searchResult = httpGet(
            buildNetEaseSearchUrl(encode(query), limit = 5),
            NETEASE_HEADERS,
        )
        val searchJson = when (searchResult) {
            is HttpFetchResult.Success -> runCatching { JSONObject(searchResult.body) }.getOrNull()
                ?: return OnlineLyricsResult.NotFound
            HttpFetchResult.NetworkError -> return OnlineLyricsResult.NetworkError
            HttpFetchResult.NotFound -> return OnlineLyricsResult.NotFound
        }
        val songs = searchJson.optJSONObject("result")?.optJSONArray("songs")
            ?: return OnlineLyricsResult.NotFound

        var bestDoc: LyricsDocument? = null
        var hadNetworkError = false
        for (i in 0 until minOf(songs.length(), 3)) {
            coroutineContext.ensureActive()
            val song = songs.optJSONObject(i) ?: continue
            val songId = song.optLong("id", 0L)
            if (songId <= 0L) continue
            val durSec = (song.optLong("duration", 0L) / 1000L).toInt()
            if (targetDurationSec > 0 && durSec > 0 && abs(durSec - targetDurationSec) > 8) continue

            when (val lyricResult = fetchNetEaseLyricsById(songId)) {
                is OnlineLyricsResult.Found -> {
                    val doc = lyricResult.document
                    if (doc.tier == LyricsSyncTier.WORD_SYNCED) return OnlineLyricsResult.Found(doc)
                    if (bestDoc == null || doc.tier.ordinal < bestDoc.tier.ordinal) {
                        bestDoc = doc
                    }
                }
                OnlineLyricsResult.NetworkError -> hadNetworkError = true
                OnlineLyricsResult.NotFound -> Unit
            }
        }
        return when {
            bestDoc != null -> OnlineLyricsResult.Found(bestDoc)
            hadNetworkError -> OnlineLyricsResult.NetworkError
            else -> OnlineLyricsResult.NotFound
        }
    }

    private suspend fun searchNetEaseCandidates(query: String): List<LyricsCandidate> {
        coroutineContext.ensureActive()
        val searchJson = httpGetJsonObject(
            buildNetEaseSearchUrl(encode(query), limit = 4),
            extraHeaders = NETEASE_HEADERS,
        ) ?: return emptyList()
        val songs = searchJson.optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
        val out = ArrayList<LyricsCandidate>()
        for (i in 0 until minOf(songs.length(), 4)) {
            coroutineContext.ensureActive()
            val song = songs.optJSONObject(i) ?: continue
            val songId = song.optLong("id", 0L)
            if (songId <= 0L) continue
            val doc = (fetchNetEaseLyricsById(songId) as? OnlineLyricsResult.Found)?.document ?: continue
            val artists = song.optJSONArray("artists")
            val artistName = artists?.optJSONObject(0)?.optNonNullString("name").orEmpty()
            val albumName = song.optJSONObject("album")?.optNonNullString("name").orEmpty()
            out.add(
                LyricsCandidate(
                    id = "netease:$songId",
                    title = song.optNonNullString("name"),
                    artist = artistName,
                    album = albumName,
                    durationSec = (song.optLong("duration", 0L) / 1000L).toInt(),
                    tier = doc.tier,
                    source = doc.source,
                    rawContent = doc.rawContent,
                ),
            )
        }
        return out
    }

    private suspend fun fetchNetEaseLyricsById(songId: Long): OnlineLyricsResult {
        coroutineContext.ensureActive()
        val fetchResult = httpGet(
            buildNetEaseLyricUrl(songId),
            NETEASE_HEADERS,
        )
        val json = when (fetchResult) {
            is HttpFetchResult.Success -> runCatching { JSONObject(fetchResult.body) }.getOrNull()
                ?: return OnlineLyricsResult.NotFound
            HttpFetchResult.NetworkError -> return OnlineLyricsResult.NetworkError
            HttpFetchResult.NotFound -> return OnlineLyricsResult.NotFound
        }

        val yrc = json.optJSONObject("yrc")?.optNonNullString("lyric")?.takeIf { it.isNotBlank() }
        if (yrc != null) {
            LyricsParser.parse(yrc, "NetEase YRC")?.let { return OnlineLyricsResult.Found(it) }
        }
        val lrc = json.optJSONObject("lrc")?.optNonNullString("lyric")?.takeIf { it.isNotBlank() }
        if (lrc != null) {
            LyricsParser.parse(lrc, "NetEase LRC")?.let { return OnlineLyricsResult.Found(it) }
        }
        return OnlineLyricsResult.NotFound
    }

    private fun JSONObject.optNonNullString(key: String): String = if (isNull(key)) "" else optString(key, "")

    private suspend fun httpGetJsonObject(urlStr: String, extraHeaders: Map<String, String> = emptyMap()): JSONObject? =
        (httpGet(urlStr, extraHeaders) as? HttpFetchResult.Success)?.body?.let {
            runCatching { JSONObject(it) }.getOrNull()
        }

    private suspend fun httpGetJsonArray(urlStr: String, extraHeaders: Map<String, String> = emptyMap()): JSONArray? =
        (httpGet(urlStr, extraHeaders) as? HttpFetchResult.Success)?.body?.let {
            runCatching { JSONArray(it) }.getOrNull()
        }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        private const val TAG = "LyricsRepository"
        private const val MAX_HTTP_RESPONSE_BYTES = 512 * 1024
        private const val MAX_LOCAL_LRC_BYTES = 512 * 1024
        private const val MAX_NEGATIVE_CACHE_SIZE = 2_000
        private const val LRCLIB_BASE = "https://lrclib.net"
        private const val USER_AGENT = "nichee/2.1.0 (https://github.com/namtit2932k/nichee)"
        private val NETEASE_HEADERS = mapOf(
            "Referer" to "https://music.163.com/",
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36",
        )

        internal fun buildNetEaseSearchUrl(encodedQuery: String, limit: Int): String =
            "https://music.163.com/api/search/get?s=$encodedQuery&type=1&limit=$limit"

        internal fun buildNetEaseLyricUrl(songId: Long): String =
            "https://interface.music.163.com/api/song/lyric/v1?id=$songId&cp=false&tv=0&lv=0&rv=0&kv=0&yv=0&ytv=0&yrv=0"

        internal fun classifyHttpErrorCode(responseCode: Int): HttpFetchResult = when {
            responseCode == 408 || responseCode == 429 || responseCode >= 500 -> HttpFetchResult.NetworkError
            else -> HttpFetchResult.NotFound
        }

        private suspend fun defaultHttpGet(
            urlStr: String,
            extraHeaders: Map<String, String> = emptyMap(),
        ): HttpFetchResult {
            coroutineContext.ensureActive()
            var conn: HttpURLConnection? = null
            val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                if (cause is CancellationException) {
                    try {
                        conn?.disconnect()
                    } catch (_: Exception) {
                        // Ignore disconnect errors on cancellation
                    }
                }
            }
            return try {
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6_000
                    readTimeout = 8_000
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                    extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
                }
                val code = conn.responseCode
                if (code in 200..299) {
                    val body = conn.inputStream.use { readBoundedUtf8(it, MAX_HTTP_RESPONSE_BYTES) }
                    HttpFetchResult.Success(body)
                } else {
                    conn.errorStream?.close()
                    classifyHttpErrorCode(code)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                coroutineContext.ensureActive()
                Log.w(TAG, "HTTP lyrics fetch failed: ${e.message}")
                HttpFetchResult.NetworkError
            } finally {
                cancelHandle?.dispose()
                conn?.disconnect()
            }
        }

        internal fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var total = 0
            while (total < maxBytes) {
                val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
                if (read <= 0) break
                out.write(buf, 0, read)
                total += read
            }
            return out.toByteArray()
        }

        private fun readBoundedUtf8(stream: java.io.InputStream, maxBytes: Int): String =
            String(readBoundedBytes(stream, maxBytes), Charsets.UTF_8)

        private fun readLocalSidecarLrc(context: Context, track: Track): String? {
            if (track.isCueTrack) return null
            val baseName = track.fileName.substringBeforeLast('.')
            if (baseName.isBlank()) return null
            val targetName = "$baseName.lrc"
            val normFolder = PathNormalizer.normalizeRelativePath(track.relativeFolderPath)
            val targetVolume = PathNormalizer.normalizeVolumeName(track.volumeName)

            return runCatching {
                val filesUri = MediaStore.Files.getContentUri("external")
                val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.VOLUME_NAME)
                } else {
                    @Suppress("DEPRECATION")
                    arrayOf(MediaStore.Files.FileColumns._ID, MediaStore.Files.FileColumns.DATA)
                }
                val (selection, args) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val relWithSlash = if (normFolder.isEmpty()) "" else "$normFolder/"
                    val displayCol = MediaStore.Files.FileColumns.DISPLAY_NAME
                    val relCol = MediaStore.Files.FileColumns.RELATIVE_PATH
                    "$displayCol = ? AND $relCol = ?" to arrayOf(targetName, relWithSlash)
                } else {
                    "${MediaStore.Files.FileColumns.DISPLAY_NAME} = ?" to arrayOf(targetName)
                }

                context.contentResolver.query(filesUri, projection, selection, args, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val rowVol = PathNormalizer.normalizeVolumeName(cursor.getString(1))
                            if (rowVol != targetVolume) continue
                        } else {
                            val legacyPath = cursor.getString(1)
                            val (folder, _) = PathNormalizer.parseLegacyFilePath(legacyPath)
                            val legacyVol = PathNormalizer.extractLegacyVolumeId(legacyPath)
                            if (!folder.equals(normFolder, ignoreCase = true) || legacyVol != targetVolume) {
                                continue
                            }
                        }
                        val id = cursor.getLong(0)
                        val lrcUri = ContentUris.withAppendedId(filesUri, id)
                        val bytes = context.contentResolver.openInputStream(lrcUri)
                            ?.use { readBoundedBytes(it, MAX_LOCAL_LRC_BYTES) }
                        val content = bytes?.let { CueSheetParser.decodeCueBytes(it) }
                        if (!content.isNullOrBlank()) return@use content
                    }
                    null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }
        }

        private fun readEmbeddedFlacLyrics(context: Context, track: Track): String? {
            if (track.isCueTrack) return null
            if (!track.formatLabel.equals("FLAC", ignoreCase = true)) return null
            return runCatching {
                context.contentResolver.openInputStream(Uri.parse(track.contentUri))?.use { raw ->
                    FlacHeaderParser.parse(BufferedInputStream(raw, 8192), track.sizeBytes)?.embeddedLyrics
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }
        }
    }
}
