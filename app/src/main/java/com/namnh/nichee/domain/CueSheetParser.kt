package com.namnh.nichee.domain

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

data class CueTrackEntry(
    val trackNumber: Int,
    val title: String,
    val performer: String,
    val fileNameRef: String,
    val startMs: Long,
    val endMs: Long,
    val pregapStartMs: Long? = null,
    val replayGainTrackDb: Float? = null,
    val replayGainTrackPeak: Float? = null,
) {
    val durationMs: Long
        get() = if (endMs > startMs) endMs - startMs else 0L
}

data class CueSheet(
    val albumTitle: String,
    val albumPerformer: String,
    val genre: String,
    val year: Int,
    val discNumber: Int,
    val replayGainAlbumDb: Float? = null,
    val replayGainAlbumPeak: Float? = null,
    val tracks: List<CueTrackEntry>,
)

/**
 * Pure-Kotlin read-only CUE sheet parser supporting:
 * - Standard text CUE sheets (both sidecar `.cue` files and FLAC Vorbis `CUESHEET` tags)
 * - CD frame timestamps (`MM:SS:FF`, 75 frames/second) with `INDEX 00` (pregap) and `INDEX 01`
 * - Multi-`FILE` CUE sheets, `REM GENRE / DATE / DISCNUMBER / REPLAYGAIN_*`, quoted & unquoted fields
 * - Safe Unicode decoding (UTF-8 with/without BOM, UTF-16LE/BE with BOM, Windows-1252 fallback)
 * - Binary FLAC `METADATA_BLOCK_CUESHEET` track offset conversion
 */
object CueSheetParser {

    private val YEAR_REGEX = Regex("(19|20)\\d{2}")
    private val TRACK_LINE_REGEX = Regex("^TRACK\\s+(\\d{1,3})\\s+AUDIO\\b", RegexOption.IGNORE_CASE)
    private val INDEX_LINE_REGEX = Regex("^INDEX\\s+(\\d{1,2})\\s+(\\d{1,3}):(\\d{2}):(\\d{2})\\s*$", RegexOption.IGNORE_CASE)

    /**
     * Decodes raw `.cue` bytes preserving Unicode (UTF-8 / UTF-16 BOM) with Windows-1252 fallback.
     */
    fun decodeCueBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        // UTF-8 BOM
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        // UTF-16LE BOM
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
        }
        // UTF-16BE BOM
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        }
        return try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            // Legacy ANSI / Windows-1252 fallback for older EAC / Western CUE rips
            String(bytes, charset("windows-1252"))
        }
    }

    /**
     * Converts a CD-DA CUE timestamp (`MM:SS:FF`, 75 frames per second) to milliseconds.
     */
    fun cueTimestampToMs(minutes: Int, seconds: Int, frames: Int): Long {
        if (minutes < 0 || seconds < 0 || frames < 0) return 0L
        val totalWholeMs = (minutes.toLong() * 60L + seconds.toLong()) * 1_000L
        val frameMs = (frames.toLong() * 1_000L + 37L) / 75L
        return totalWholeMs + frameMs
    }

    /**
     * Parses a text CUE sheet and resolves end timestamps using [audioDurationMs] for the last track
     * of each referenced audio file.
     */
    fun parse(
        rawCueText: String,
        audioDurationMs: Long = 0L,
        targetFileName: String? = null,
    ): CueSheet? {
        val cleaned = rawCueText.removePrefix("\uFEFF")
        if (cleaned.isBlank()) return null

        var albumTitle = ""
        var albumPerformer = ""
        var genre = ""
        var year = 0
        var discNumber = 0
        var rgAlbumDb: Float? = null
        var rgAlbumPeak: Float? = null
        var currentFileRef = ""

        data class MutableTrack(
            val number: Int,
            var fileRef: String,
            var title: String = "",
            var performer: String = "",
            var index00Ms: Long? = null,
            var index01Ms: Long? = null,
            var rgTrackDb: Float? = null,
            var rgTrackPeak: Float? = null,
        )

        val rawTracks = ArrayList<MutableTrack>()
        var currentTrack: MutableTrack? = null

        for (rawLine in cleaned.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val upper = line.uppercase()
            when {
                upper.startsWith("REM ") -> {
                    val rest = line.substring(4).trim()
                    val remUpper = rest.uppercase()
                    when {
                        remUpper.startsWith("GENRE ") -> {
                            if (genre.isEmpty()) genre = unquoteCueValue(rest.substring(6))
                        }
                        remUpper.startsWith("DATE ") -> {
                            if (year == 0) {
                                year = YEAR_REGEX.find(rest.substring(5))?.value?.toIntOrNull() ?: 0
                            }
                        }
                        remUpper.startsWith("DISCNUMBER ") -> {
                            if (discNumber == 0) {
                                discNumber = unquoteCueValue(rest.substring(11))
                                    .substringBefore('/')
                                    .trim()
                                    .toIntOrNull()
                                    ?.takeIf { it > 0 }
                                    ?: 0
                            }
                        }
                        remUpper.startsWith("REPLAYGAIN_ALBUM_GAIN ") -> {
                            rgAlbumDb = parseReplayGainDb(unquoteCueValue(rest.substring(22)))
                        }
                        remUpper.startsWith("REPLAYGAIN_ALBUM_PEAK ") -> {
                            rgAlbumPeak = parseFloatPositive(unquoteCueValue(rest.substring(22)))
                        }
                        remUpper.startsWith("REPLAYGAIN_TRACK_GAIN ") -> {
                            currentTrack?.rgTrackDb = parseReplayGainDb(unquoteCueValue(rest.substring(22)))
                        }
                        remUpper.startsWith("REPLAYGAIN_TRACK_PEAK ") -> {
                            currentTrack?.rgTrackPeak = parseFloatPositive(unquoteCueValue(rest.substring(22)))
                        }
                    }
                }

                upper.startsWith("FILE ") -> {
                    currentFileRef = extractFileDirectiveName(line.substring(5).trim())
                    val pendingTrack = currentTrack
                    if (pendingTrack != null && pendingTrack.index01Ms == null) {
                        // EAC non-compliant multi-file CUE: TRACK N + INDEX 00 appear right before
                        // FILE "N..." WAVE followed by INDEX 01 00:00:00. Re-bind track to the new FILE.
                        pendingTrack.fileRef = currentFileRef
                    } else {
                        currentTrack = null
                    }
                }

                upper.startsWith("TRACK ") -> {
                    val match = TRACK_LINE_REGEX.find(line)
                    if (match != null) {
                        val number = match.groupValues[1].toIntOrNull() ?: continue
                        if (number in 1..999) {
                            currentTrack = MutableTrack(number = number, fileRef = currentFileRef)
                            rawTracks.add(currentTrack)
                        }
                    } else {
                        // Non-AUDIO track (e.g. MODE1/2352 data track): ignore its nested lines
                        currentTrack = null
                    }
                }

                upper.startsWith("TITLE ") -> {
                    val value = unquoteCueValue(line.substring(6))
                    if (currentTrack != null) {
                        currentTrack.title = value
                    } else if (albumTitle.isEmpty()) {
                        albumTitle = value
                    }
                }

                upper.startsWith("PERFORMER ") -> {
                    val value = unquoteCueValue(line.substring(10))
                    if (currentTrack != null) {
                        currentTrack.performer = value
                    } else if (albumPerformer.isEmpty()) {
                        albumPerformer = value
                    }
                }

                upper.startsWith("INDEX ") -> {
                    val track = currentTrack ?: continue
                    val match = INDEX_LINE_REGEX.matchEntire(line) ?: continue
                    val idxNum = match.groupValues[1].toIntOrNull() ?: continue
                    val mm = match.groupValues[2].toIntOrNull() ?: continue
                    val ss = match.groupValues[3].toIntOrNull() ?: continue
                    val ff = match.groupValues[4].toIntOrNull() ?: continue
                    val ms = cueTimestampToMs(mm, ss, ff)
                    when (idxNum) {
                        0 -> if (track.index00Ms == null) track.index00Ms = ms
                        1 -> track.index01Ms = ms
                    }
                }
            }
        }

        if (rawTracks.isEmpty()) return null

        // Filter tracks to the target audio file if requested and the CUE references multiple FILE blocks
        val distinctFiles = rawTracks.map { it.fileRef }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
        val filteredTracks = if (!targetFileName.isNullOrBlank() && distinctFiles.size > 1) {
            rawTracks.filter { matchesAudioFileName(it.fileRef, targetFileName) }
        } else {
            rawTracks
        }
        if (filteredTracks.isEmpty()) return null

        // Resolve startMs (INDEX 01 preferred, fallback INDEX 00) and gapless endMs (next track's INDEX 01)
        val resolved = ArrayList<CueTrackEntry>(filteredTracks.size)
        for (i in filteredTracks.indices) {
            val t = filteredTracks[i]
            val startMs = t.index01Ms ?: t.index00Ms ?: continue
            val nextTrack = filteredTracks.getOrNull(i + 1)
            val nextStartSameFile = if (nextTrack != null && nextTrack.fileRef.equals(t.fileRef, ignoreCase = true)) {
                nextTrack.index01Ms ?: nextTrack.index00Ms
            } else {
                null
            }
            val endMs = when {
                nextStartSameFile != null && nextStartSameFile > startMs -> nextStartSameFile
                audioDurationMs > startMs -> audioDurationMs
                else -> 0L
            }
            if (endMs in 1L..startMs) continue

            resolved.add(
                CueTrackEntry(
                    trackNumber = t.number,
                    title = t.title.ifBlank { "Track %02d".format(t.number) },
                    performer = t.performer.ifBlank { albumPerformer },
                    fileNameRef = t.fileRef,
                    startMs = startMs,
                    endMs = endMs,
                    pregapStartMs = t.index00Ms,
                    replayGainTrackDb = t.rgTrackDb,
                    replayGainTrackPeak = t.rgTrackPeak,
                ),
            )
        }

        if (resolved.isEmpty()) return null

        return CueSheet(
            albumTitle = albumTitle,
            albumPerformer = albumPerformer,
            genre = genre,
            year = year,
            discNumber = discNumber,
            replayGainAlbumDb = rgAlbumDb,
            replayGainAlbumPeak = rgAlbumPeak,
            tracks = resolved,
        )
    }

    /**
     * Converts track offsets parsed from a binary FLAC `METADATA_BLOCK_CUESHEET` (block type 5)
     * into a [CueSheet] when no text `CUESHEET` Vorbis comment is present.
     */
    fun fromBinaryFlacOffsets(
        trackOffsetsMs: List<Pair<Int, Long>>,
        audioDurationMs: Long,
        albumTitle: String,
        albumArtist: String,
        genre: String,
        year: Int,
        discNumber: Int,
    ): CueSheet? {
        val sorted = trackOffsetsMs
            .filter { (num, offset) -> num in 1..999 && offset >= 0L }
            .sortedBy { it.first }
        if (sorted.size < 2) return null

        val entries = ArrayList<CueTrackEntry>(sorted.size)
        for (i in sorted.indices) {
            val (num, startMs) = sorted[i]
            val nextStart = sorted.getOrNull(i + 1)?.second
            val endMs = when {
                nextStart != null && nextStart > startMs -> nextStart
                audioDurationMs > startMs -> audioDurationMs
                else -> 0L
            }
            if (endMs in 1L..startMs) continue
            entries.add(
                CueTrackEntry(
                    trackNumber = num,
                    title = "Track %02d".format(num),
                    performer = albumArtist,
                    fileNameRef = "",
                    startMs = startMs,
                    endMs = endMs,
                ),
            )
        }
        if (entries.size < 2) return null
        return CueSheet(
            albumTitle = albumTitle,
            albumPerformer = albumArtist,
            genre = genre,
            year = year,
            discNumber = discNumber,
            tracks = entries,
        )
    }

    /**
     * Matches a CUE `FILE` directive name (which often still says `Album.wav` in EAC rips even after
     * encoding to `Album.flac`) against an actual audio file name in the same directory.
     */
    fun matchesAudioFileName(cueFileRef: String, audioFileName: String): Boolean {
        val cleanAudio = audioFileName.trim().substringAfterLast('/').substringAfterLast('\\')
        if (cleanAudio.isEmpty()) return false
        val cleanRef = cueFileRef.trim().substringAfterLast('/').substringAfterLast('\\')
        if (cleanRef.isEmpty()) return false
        if (cleanRef.equals(cleanAudio, ignoreCase = true)) return true
        val refStem = cleanRef.substringBeforeLast('.', cleanRef)
        val audioStem = cleanAudio.substringBeforeLast('.', cleanAudio)
        return refStem.isNotEmpty() && refStem.equals(audioStem, ignoreCase = true)
    }

    private fun extractFileDirectiveName(afterFileKeyword: String): String {
        val trimmed = afterFileKeyword.trim()
        if (trimmed.startsWith('"')) {
            val endQuote = trimmed.lastIndexOf('"')
            if (endQuote > 0) {
                return trimmed.substring(1, endQuote).replace("\\\"", "\"").trim()
            }
        }
        // Unquoted: strip trailing file type token (WAVE / BINARY / MP3 / AIFF / FLAC)
        val lastSpace = trimmed.lastIndexOf(' ')
        return if (lastSpace > 0) trimmed.substring(0, lastSpace).trim() else trimmed
    }

    private fun unquoteCueValue(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2 && trimmed.startsWith('"') && trimmed.endsWith('"')) {
            return trimmed.substring(1, trimmed.length - 1).replace("\\\"", "\"").trim()
        }
        return trimmed
    }

    private fun parseReplayGainDb(raw: String): Float? = raw
        .replace("dB", "", ignoreCase = true)
        .replace(',', '.')
        .trim()
        .toFloatOrNull()
        ?.takeIf { it.isFinite() }

    private fun parseFloatPositive(raw: String): Float? = raw
        .replace(',', '.')
        .trim()
        .toFloatOrNull()
        ?.takeIf { it.isFinite() && it > 0f }
}
