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
import com.namnh.nichee.domain.LyricsDocument
import com.namnh.nichee.domain.LyricsParser
import com.namnh.nichee.domain.LyricsSyncTier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Collections
import kotlin.coroutines.coroutineContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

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

/**
 * Offline-first lyrics repository:
 * 1. Room offline cache (`lyrics` table)
 * 2. Local sidecar `.lrc` file (read-only via MediaStore.Files)
 * 3. Embedded FLAC Vorbis comments (`SYNCEDLYRICS` / `LYRICS` / `UNSYNCEDLYRICS`)
 * 4. Optional online lookup (LRCLIB primary + optional NetEase YRC for word-level sync), cached in Room.
 */
class LyricsRepository(
    private val context: Context,
    private val lyricsDao: LyricsDao,
    private val preferences: LibraryPreferences,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val negativeLookupIds = Collections.synchronizedSet(HashSet<Long>())

    suspend fun loadLyrics(
        track: Track,
        forceRefresh: Boolean = false,
    ): LyricsDocument? = withContext(ioDispatcher) {
        if (forceRefresh) {
            negativeLookupIds.remove(track.id)
        } else if (track.id in negativeLookupIds) {
            return@withContext null
        }

        // 1. Room cache (instant & offline)
        if (!forceRefresh) {
            lyricsDao.getByTrackId(track.id)?.let { cached ->
                LyricsParser.parse(cached.rawContent, cached.source)?.let { return@withContext it }
            }
        }

        // 2. Sidecar .lrc next to audio file (100% offline, read-only)
        coroutineContext.ensureActive()
        readLocalSidecarLrc(track)?.let { raw ->
            LyricsParser.parse(raw, "Local .lrc")?.let { doc ->
                saveToCache(track.id, doc)
                return@withContext doc
            }
        }

        // 3. Embedded FLAC lyrics tag (100% offline, read-only)
        coroutineContext.ensureActive()
        readEmbeddedFlacLyrics(track)?.let { raw ->
            LyricsParser.parse(raw, "Tag FLAC")?.let { doc ->
                saveToCache(track.id, doc)
                return@withContext doc
            }
        }

        // 4. Online lookup (strictly gated by user preference)
        val onlineEnabled = preferences.onlineLyricsEnabled.first()
        if (!onlineEnabled) return@withContext null

        val neteaseEnabled = preferences.neteaseLyricsEnabled.first()
        var bestDoc: LyricsDocument? = null

        // 4a. LRCLIB exact match, then fuzzy search with cleaned edition title
        coroutineContext.ensureActive()
        bestDoc = fetchFromLrcLib(track)

        // 4b. NetEase YRC upgrade/fallback (if enabled and we don't yet have WORD_SYNCED)
        if (neteaseEnabled && bestDoc?.tier != LyricsSyncTier.WORD_SYNCED) {
            coroutineContext.ensureActive()
            val neteaseDoc = fetchFromNetEase(track)
            if (neteaseDoc != null) {
                if (bestDoc == null || neteaseDoc.tier.ordinal < bestDoc.tier.ordinal) {
                    bestDoc = neteaseDoc
                }
            }
        }

        coroutineContext.ensureActive()
        if (bestDoc != null) {
            saveToCache(track.id, bestDoc)
        } else {
            negativeLookupIds.add(track.id)
        }
        bestDoc
    }

    suspend fun searchManual(query: String): List<LyricsCandidate> = withContext(ioDispatcher) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        if (!preferences.onlineLyricsEnabled.first()) return@withContext emptyList()

        val results = ArrayList<LyricsCandidate>()
        results.addAll(searchLrcLibCandidates(trimmed))
        if (preferences.neteaseLyricsEnabled.first()) {
            results.addAll(searchNetEaseCandidates(trimmed))
        }
        results.sortedBy { it.tier.ordinal }
    }

    suspend fun applyManualCandidate(trackId: Long, candidate: LyricsCandidate): LyricsDocument? =
        withContext(ioDispatcher) {
            val doc = LyricsParser.parse(candidate.rawContent, candidate.source) ?: return@withContext null
            negativeLookupIds.remove(trackId)
            saveToCache(trackId, doc)
            doc
        }

    private suspend fun saveToCache(trackId: Long, doc: LyricsDocument) {
        lyricsDao.upsert(
            LyricsEntity(
                trackId = trackId,
                rawContent = doc.rawContent,
                format = doc.tier.name,
                source = doc.source,
                fetchedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    private fun readLocalSidecarLrc(track: Track): String? {
        val baseName = track.fileName.substringBeforeLast('.')
        if (baseName.isBlank()) return null
        val targetName = "$baseName.lrc"

        return runCatching {
            val filesUri = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(MediaStore.Files.FileColumns._ID)
            val (selection, args) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relWithSlash = track.relativeFolderPath.trimEnd('/') + "/"
                "${MediaStore.Files.FileColumns.DISPLAY_NAME} = ? AND ${MediaStore.Files.FileColumns.RELATIVE_PATH} = ?" to
                    arrayOf(targetName, relWithSlash)
            } else {
                "${MediaStore.Files.FileColumns.DISPLAY_NAME} = ?" to arrayOf(targetName)
            }

            context.contentResolver.query(filesUri, projection, selection, args, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(0)
                    val lrcUri = ContentUris.withAppendedId(filesUri, id)
                    context.contentResolver.openInputStream(lrcUri)?.bufferedReader()?.use { it.readText() }
                } else {
                    null
                }
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun readEmbeddedFlacLyrics(track: Track): String? {
        if (!track.formatLabel.equals("FLAC", ignoreCase = true)) return null
        return runCatching {
            context.contentResolver.openInputStream(Uri.parse(track.contentUri))?.use { raw ->
                FlacHeaderParser.parse(BufferedInputStream(raw, 8192), track.sizeBytes)?.embeddedLyrics
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun fetchFromLrcLib(track: Track): LyricsDocument? {
        val durationSec = (track.durationMs / 1000L).toInt()
        val artist = track.effectiveArtist.ifBlank { track.artist }
        val cleanTitle = LyricsParser.cleanTrackTitleForSearch(track.title)

        // Attempt 1: exact /api/get
        val exactParams = buildString {
            append("track_name=").append(encode(track.title))
            if (artist.isNotBlank()) append("&artist_name=").append(encode(artist))
            if (track.album.isNotBlank()) append("&album_name=").append(encode(track.album))
            if (durationSec > 0) append("&duration=").append(durationSec)
        }
        httpGetJsonObject("$LRCLIB_BASE/api/get?$exactParams")?.let { obj ->
            parseLrcLibJsonObject(obj)?.let { return it }
        }

        // Attempt 2: fuzzy /api/search with cleaned title (handles Remastered / Steven Wilson Remix tags)
        val searchParams = buildString {
            append("track_name=").append(encode(cleanTitle))
            if (artist.isNotBlank()) append("&artist_name=").append(encode(artist))
        }
        val array = httpGetJsonArray("$LRCLIB_BASE/api/search?$searchParams") ?: return null
        return pickBestLrcLibFromArray(array, durationSec)
    }

    private fun searchLrcLibCandidates(query: String): List<LyricsCandidate> {
        val array = httpGetJsonArray("$LRCLIB_BASE/api/search?q=${encode(query)}") ?: return emptyList()
        val out = ArrayList<LyricsCandidate>()
        val limit = minOf(array.length(), 10)
        for (i in 0 until limit) {
            val obj = array.optJSONObject(i) ?: continue
            val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
            val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
            val raw = synced ?: plain ?: continue
            val parsed = LyricsParser.parse(raw, "LRCLIB") ?: continue
            out.add(
                LyricsCandidate(
                    id = "lrclib:${obj.optLong("id", i.toLong())}",
                    title = obj.optString("trackName").ifBlank { obj.optString("name") },
                    artist = obj.optString("artistName"),
                    album = obj.optString("albumName"),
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
        val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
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

    private fun fetchFromNetEase(track: Track): LyricsDocument? {
        val cleanTitle = LyricsParser.cleanTrackTitleForSearch(track.title)
        val artist = track.effectiveArtist.ifBlank { track.artist }
        val query = listOf(artist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ")
        val targetDurationSec = (track.durationMs / 1000L).toInt()

        val searchJson = httpGetJsonObject(
            "https://music.163.com/api/search/get/web?s=${encode(query)}&type=1&limit=5",
            extraHeaders = NETEASE_HEADERS,
        ) ?: return null
        val songs = searchJson.optJSONObject("result")?.optJSONArray("songs") ?: return null

        var bestDoc: LyricsDocument? = null
        for (i in 0 until minOf(songs.length(), 3)) {
            val song = songs.optJSONObject(i) ?: continue
            val songId = song.optLong("id", 0L)
            if (songId <= 0L) continue
            val durSec = (song.optLong("duration", 0L) / 1000L).toInt()
            if (targetDurationSec > 0 && durSec > 0 && abs(durSec - targetDurationSec) > 8) continue

            val doc = fetchNetEaseLyricsById(songId) ?: continue
            if (doc.tier == LyricsSyncTier.WORD_SYNCED) return doc
            if (bestDoc == null || doc.tier.ordinal < bestDoc.tier.ordinal) {
                bestDoc = doc
            }
        }
        return bestDoc
    }

    private fun searchNetEaseCandidates(query: String): List<LyricsCandidate> {
        val searchJson = httpGetJsonObject(
            "https://music.163.com/api/search/get/web?s=${encode(query)}&type=1&limit=4",
            extraHeaders = NETEASE_HEADERS,
        ) ?: return emptyList()
        val songs = searchJson.optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
        val out = ArrayList<LyricsCandidate>()
        for (i in 0 until minOf(songs.length(), 4)) {
            val song = songs.optJSONObject(i) ?: continue
            val songId = song.optLong("id", 0L)
            if (songId <= 0L) continue
            val doc = fetchNetEaseLyricsById(songId) ?: continue
            val artists = song.optJSONArray("artists")
            val artistName = artists?.optJSONObject(0)?.optString("name").orEmpty()
            val albumName = song.optJSONObject("album")?.optString("name").orEmpty()
            out.add(
                LyricsCandidate(
                    id = "netease:$songId",
                    title = song.optString("name"),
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

    private fun fetchNetEaseLyricsById(songId: Long): LyricsDocument? {
        val json = httpGetJsonObject(
            "https://music.163.com/api/song/lyric?os=pc&id=$songId&lv=-1&kv=-1&tv=-1&yv=-1",
            extraHeaders = NETEASE_HEADERS,
        ) ?: return null

        val yrc = json.optJSONObject("yrc")?.optString("lyric")?.takeIf { it.isNotBlank() }
        if (yrc != null) {
            LyricsParser.parse(yrc, "NetEase YRC")?.let { return it }
        }
        val lrc = json.optJSONObject("lrc")?.optString("lyric")?.takeIf { it.isNotBlank() }
        if (lrc != null) {
            LyricsParser.parse(lrc, "NetEase LRC")?.let { return it }
        }
        return null
    }

    private fun httpGetString(
        urlStr: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
                extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { readBoundedUtf8(it, MAX_HTTP_RESPONSE_BYTES) }
            } else {
                conn.errorStream?.close()
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "HTTP lyrics fetch failed: ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun readBoundedUtf8(stream: java.io.InputStream, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buf, 0, minOf(buf.size, maxBytes - total))
            if (read <= 0) break
            out.write(buf, 0, read)
            total += read
        }
        return out.toString("UTF-8")
    }

    private fun httpGetJsonObject(
        urlStr: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): JSONObject? = httpGetString(urlStr, extraHeaders)?.let {
        runCatching { JSONObject(it) }.getOrNull()
    }

    private fun httpGetJsonArray(
        urlStr: String,
        extraHeaders: Map<String, String> = emptyMap(),
    ): JSONArray? = httpGetString(urlStr, extraHeaders)?.let {
        runCatching { JSONArray(it) }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    companion object {
        private const val TAG = "LyricsRepository"
        private const val MAX_HTTP_RESPONSE_BYTES = 512 * 1024
        private const val LRCLIB_BASE = "https://lrclib.net"
        private const val USER_AGENT = "nichee/1.0.0 (https://github.com/namtit2932k/nichee)"
        private val NETEASE_HEADERS = mapOf(
            "Referer" to "https://music.163.com/",
        )
    }
}
