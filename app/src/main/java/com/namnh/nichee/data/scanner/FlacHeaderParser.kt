package com.namnh.nichee.data.scanner

import java.io.InputStream
import java.nio.charset.StandardCharsets

data class AudioTechnicalMetadata(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val trackNumber: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val embeddedLyrics: String? = null,
    val sampleRateHz: Int = 0,
    val bitDepth: Int = 0,
    val bitrateKbps: Int = 0,
    val channels: Int = 0,
    val durationMs: Long = 0L,
    val replayGainTrackDb: Float? = null,
    val replayGainAlbumDb: Float? = null,
    val replayGainTrackPeak: Float? = null,
    val replayGainAlbumPeak: Float? = null,
    val embeddedCueSheetText: String? = null,
    val binaryCueTrackOffsetsMs: List<Pair<Int, Long>> = emptyList(),
)

/**
 * Pure-Kotlin read-only parser for FLAC STREAMINFO, VORBIS_COMMENT, and CUESHEET headers.
 * Reads only the leading metadata blocks without decoding audio frames.
 */
object FlacHeaderParser {

    private const val BLOCK_STREAMINFO = 0
    private const val BLOCK_VORBIS_COMMENT = 4
    private const val BLOCK_CUESHEET = 5
    private const val MAX_STREAMINFO_BYTES = 1024
    private const val MAX_VORBIS_COMMENT_BYTES = 256 * 1024
    private const val MAX_CUESHEET_BYTES = 256 * 1024
    private val YEAR_REGEX = Regex("(19|20)\\d{2}")

    fun parse(
        input: InputStream,
        fileSizeBytes: Long = 0L,
        readLyrics: Boolean = true,
    ): AudioTechnicalMetadata? {
        val header = ByteArray(4)
        if (!readFully(input, header, 0, 4)) return null

        // Some FLAC files carry a legacy ID3v2 header before the "fLaC" marker.
        if (header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
            val id3Rest = ByteArray(6)
            if (!readFully(input, id3Rest, 0, 6)) return null
            val id3Size = ((id3Rest[2].toInt() and 0x7F) shl 21) or
                ((id3Rest[3].toInt() and 0x7F) shl 14) or
                ((id3Rest[4].toInt() and 0x7F) shl 7) or
                (id3Rest[5].toInt() and 0x7F)
            if (!skipFully(input, id3Size.toLong())) return null
            if (!readFully(input, header, 0, 4)) return null
        }

        if (header[0] != 'f'.code.toByte() ||
            header[1] != 'L'.code.toByte() ||
            header[2] != 'a'.code.toByte() ||
            header[3] != 'C'.code.toByte()
        ) {
            return null
        }

        var sampleRateHz = 0
        var channels = 0
        var bitDepth = 0
        var durationMs = 0L
        var comments = emptyMap<String, String>()
        var binaryCueTrackSamples = emptyList<Pair<Int, Long>>()
        var hasStreamInfo = false
        var hasComments = false
        var hasBinaryCue = false

        val blockHeader = ByteArray(4)
        while (readFully(input, blockHeader, 0, 4)) {
            val isLast = (blockHeader[0].toInt() and 0x80) != 0
            val blockType = blockHeader[0].toInt() and 0x7F
            val length = ((blockHeader[1].toInt() and 0xFF) shl 16) or
                ((blockHeader[2].toInt() and 0xFF) shl 8) or
                (blockHeader[3].toInt() and 0xFF)

            if (blockType == BLOCK_STREAMINFO && length in 18..MAX_STREAMINFO_BYTES) {
                val buf = ByteArray(length)
                if (!readFully(input, buf, 0, length)) break
                val b10 = buf[10].toInt() and 0xFF
                val b11 = buf[11].toInt() and 0xFF
                val b12 = buf[12].toInt() and 0xFF
                val b13 = buf[13].toInt() and 0xFF
                val b14 = buf[14].toInt() and 0xFF
                val b15 = buf[15].toInt() and 0xFF
                val b16 = buf[16].toInt() and 0xFF
                val b17 = buf[17].toInt() and 0xFF

                sampleRateHz = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
                channels = ((b12 and 0x0E) ushr 1) + 1
                bitDepth = (((b12 and 0x01) shl 4) or (b13 ushr 4)) + 1
                val totalSamples = ((b13 and 0x0F).toLong() shl 32) or
                    (b14.toLong() shl 24) or
                    (b15.toLong() shl 16) or
                    (b16.toLong() shl 8) or
                    b17.toLong()
                if (sampleRateHz > 0 && totalSamples > 0) {
                    durationMs = (totalSamples * 1000L) / sampleRateHz
                }
                hasStreamInfo = true
            } else if (blockType == BLOCK_VORBIS_COMMENT && length in 8..MAX_VORBIS_COMMENT_BYTES) {
                val buf = ByteArray(length)
                if (!readFully(input, buf, 0, length)) break
                comments = parseVorbisComments(buf)
                hasComments = true
            } else if (blockType == BLOCK_CUESHEET && length in 396..MAX_CUESHEET_BYTES) {
                val buf = ByteArray(length)
                if (!readFully(input, buf, 0, length)) break
                binaryCueTrackSamples = parseBinaryCueSheetBlock(buf)
                hasBinaryCue = true
            } else {
                if (!skipFully(input, length.toLong())) break
            }

            if (isLast || (hasStreamInfo && hasComments && (hasBinaryCue || comments.containsKey("CUESHEET")))) break
        }

        if (!hasStreamInfo && !hasComments) return null

        val binaryCueTrackOffsetsMs = if (sampleRateHz > 0 && binaryCueTrackSamples.isNotEmpty()) {
            binaryCueTrackSamples.map { (trackNum, sampleOffset) ->
                trackNum to ((sampleOffset * 1_000L) / sampleRateHz.toLong())
            }
        } else {
            emptyList()
        }

        val bitrateKbps = if (fileSizeBytes > 0L && durationMs > 0L) {
            ((fileSizeBytes * 8L) / durationMs).toInt()
        } else {
            0
        }

        return AudioTechnicalMetadata(
            title = comments["TITLE"],
            artist = comments["ARTIST"],
            album = comments["ALBUM"],
            albumArtist = comments["ALBUMARTIST"] ?: comments["ALBUM ARTIST"] ?: comments["ALBUM_ARTIST"],
            trackNumber = parseNumberPrefix(comments["TRACKNUMBER"]),
            discNumber = parseNumberPrefix(comments["DISCNUMBER"]),
            year = parseYear(comments["DATE"] ?: comments["YEAR"] ?: comments["ORIGINALDATE"]),
            genre = comments["GENRE"]?.trim()?.takeIf { it.isNotEmpty() },
            embeddedLyrics = if (readLyrics) {
                comments["SYNCEDLYRICS"]
                    ?: comments["LYRICS"]
                    ?: comments["UNSYNCEDLYRICS"]
                    ?: comments["UNSYNCED LYRICS"]
            } else {
                null
            },
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            bitrateKbps = bitrateKbps,
            channels = channels,
            durationMs = durationMs,
            replayGainTrackDb = parseReplayGainDb(comments["REPLAYGAIN_TRACK_GAIN"]),
            replayGainAlbumDb = parseReplayGainDb(comments["REPLAYGAIN_ALBUM_GAIN"]),
            replayGainTrackPeak = parseFloatSafe(comments["REPLAYGAIN_TRACK_PEAK"]),
            replayGainAlbumPeak = parseFloatSafe(comments["REPLAYGAIN_ALBUM_PEAK"]),
            embeddedCueSheetText = comments["CUESHEET"]?.takeIf { it.isNotBlank() },
            binaryCueTrackOffsetsMs = binaryCueTrackOffsetsMs,
        )
    }

    /**
     * Parses FLAC METADATA_BLOCK_CUESHEET (block type 5, RFC 9639 §8.7):
     * 128B catalog + 8B lead-in + 1B flags + 258B reserved + 1B track count = 396B header,
     * followed by track entries (36B each + N * 12B index points).
     * Returns `(trackNumber, startSampleOffset)` for non-lead-out audio tracks.
     */
    private fun parseBinaryCueSheetBlock(buf: ByteArray): List<Pair<Int, Long>> {
        if (buf.size < 396) return emptyList()
        val trackCount = buf[395].toInt() and 0xFF
        var offset = 396
        val result = ArrayList<Pair<Int, Long>>(trackCount)
        repeat(trackCount) {
            if (offset + 36 > buf.size) return result
            val trackSampleOffset = readLongBe(buf, offset)
            val trackNumber = buf[offset + 8].toInt() and 0xFF
            // offset + 9..20 = ISRC (12B), offset + 21 = flags (bit 7: 0=audio, 1=non-audio)
            val isNonAudio = (buf[offset + 21].toInt() and 0x80) != 0
            // offset + 22..34 = 13B reserved, offset + 35 = number of index points
            val numIndices = buf[offset + 35].toInt() and 0xFF
            offset += 36

            var index01Delta: Long? = null
            repeat(numIndices) {
                if (offset + 12 > buf.size) return result
                val indexOffset = readLongBe(buf, offset)
                val indexPointNumber = buf[offset + 8].toInt() and 0xFF
                if (indexPointNumber == 1) {
                    index01Delta = indexOffset
                }
                offset += 12
            }

            // Track numbers 170 (0xAA) and 255 (0xFF) are CD/FLAC lead-out markers; skip non-audio.
            if (!isNonAudio && trackNumber in 1..99) {
                val effectiveSample = trackSampleOffset + (index01Delta ?: 0L)
                if (effectiveSample >= 0L) {
                    result.add(trackNumber to effectiveSample)
                }
            }
        }
        return result
    }

    private fun readLongBe(buf: ByteArray, offset: Int): Long {
        var acc = 0L
        for (i in 0 until 8) {
            acc = (acc shl 8) or (buf[offset + i].toLong() and 0xFFL)
        }
        return acc
    }

    private fun parseVorbisComments(buf: ByteArray): Map<String, String> {
        var offset = 0
        if (offset + 4 > buf.size) return emptyMap()
        val vendorLen = readIntLe(buf, offset)
        offset += 4
        if (vendorLen < 0 || offset + vendorLen + 4 > buf.size) return emptyMap()
        offset += vendorLen

        val count = readIntLe(buf, offset)
        offset += 4
        if (count <= 0 || count > 2048) return emptyMap()

        val map = LinkedHashMap<String, String>()
        repeat(count) {
            if (offset + 4 > buf.size) return map
            val entryLen = readIntLe(buf, offset)
            offset += 4
            if (entryLen < 0 || offset + entryLen > buf.size) return map
            val entry = String(buf, offset, entryLen, StandardCharsets.UTF_8)
            offset += entryLen
            val eq = entry.indexOf('=')
            if (eq > 0 && eq < entry.length - 1) {
                val key = entry.substring(0, eq).trim().uppercase()
                val value = entry.substring(eq + 1).trim()
                if (value.isNotEmpty() && !map.containsKey(key)) {
                    map[key] = value
                }
            }
        }
        return map
    }

    fun parseNumberPrefix(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val part = raw.trim().substringBefore('/').trim()
        return part.toIntOrNull()?.takeIf { it > 0 }
    }

    fun parseYear(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = YEAR_REGEX.find(raw)
        return match?.value?.toIntOrNull()
    }

    fun parseReplayGainDb(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace("dB", "", ignoreCase = true)
            .replace(',', '.')
            .trim()
        return cleaned.toFloatOrNull()?.takeIf { it.isFinite() }
    }

    fun parseFloatSafe(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        return raw.trim().replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }
    }

    private fun readIntLe(buf: ByteArray, offset: Int): Int =
        (buf[offset].toInt() and 0xFF) or
            ((buf[offset + 1].toInt() and 0xFF) shl 8) or
            ((buf[offset + 2].toInt() and 0xFF) shl 16) or
            ((buf[offset + 3].toInt() and 0xFF) shl 24)

    private fun readFully(input: InputStream, dst: ByteArray, off: Int, len: Int): Boolean {
        var total = 0
        while (total < len) {
            val read = input.read(dst, off + total, len - total)
            if (read <= 0) return false
            total += read
        }
        return true
    }

    private fun skipFully(input: InputStream, bytes: Long): Boolean {
        var remaining = bytes
        var sink: ByteArray? = null
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                val buf = sink ?: ByteArray(1024).also { sink = it }
                val read = input.read(buf, 0, minOf(remaining, buf.size.toLong()).toInt())
                if (read <= 0) return false
                remaining -= read
            }
        }
        return true
    }
}
