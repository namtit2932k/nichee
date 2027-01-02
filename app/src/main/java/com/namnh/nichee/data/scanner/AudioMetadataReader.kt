package com.namnh.nichee.data.scanner

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.inspector.MetadataRetriever
import com.namnh.nichee.domain.DiagnosticsLogBuffer
import java.io.BufferedInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.guava.await

/**
 * Extracts technical audio info (sample rate, bit depth, bitrate, channels) and tags
 * (album artist, disc/track, ReplayGain). Uses fast FLAC header reading for FLAC files
 * and Media3 MetadataRetriever for all other formats or missing fields.
 */
class AudioMetadataReader(private val context: Context) {
    suspend fun read(
        contentUri: Uri,
        fileName: String,
        mimeType: String?,
        fileSizeBytes: Long,
    ): AudioTechnicalMetadata {
        val isFlac = fileName.endsWith(".flac", ignoreCase = true) ||
            mimeType?.contains("flac", ignoreCase = true) == true

        val flacMeta = if (isFlac) {
            readFlacHeader(contentUri, fileName, fileSizeBytes)
        } else {
            null
        }

        if (flacMeta != null && flacMeta.sampleRateHz > 0 && flacMeta.bitDepth > 0) {
            return flacMeta
        }

        val media3Meta = readWithMedia3(contentUri, fileName)
        if (flacMeta == null) return media3Meta ?: AudioTechnicalMetadata()
        if (media3Meta == null) return flacMeta

        return flacMeta.copy(
            title = flacMeta.title ?: media3Meta.title,
            artist = flacMeta.artist ?: media3Meta.artist,
            album = flacMeta.album ?: media3Meta.album,
            albumArtist = flacMeta.albumArtist ?: media3Meta.albumArtist,
            trackNumber = flacMeta.trackNumber ?: media3Meta.trackNumber,
            discNumber = flacMeta.discNumber ?: media3Meta.discNumber,
            year = flacMeta.year ?: media3Meta.year,
            genre = flacMeta.genre ?: media3Meta.genre,
            embeddedLyrics = flacMeta.embeddedLyrics ?: media3Meta.embeddedLyrics,
            sampleRateHz = if (flacMeta.sampleRateHz > 0) flacMeta.sampleRateHz else media3Meta.sampleRateHz,
            bitDepth = if (flacMeta.bitDepth > 0) flacMeta.bitDepth else media3Meta.bitDepth,
            bitrateKbps = if (flacMeta.bitrateKbps > 0) flacMeta.bitrateKbps else media3Meta.bitrateKbps,
            channels = if (flacMeta.channels > 0) flacMeta.channels else media3Meta.channels,
            durationMs = if (flacMeta.durationMs > 0L) flacMeta.durationMs else media3Meta.durationMs,
            replayGainTrackDb = flacMeta.replayGainTrackDb ?: media3Meta.replayGainTrackDb,
            replayGainAlbumDb = flacMeta.replayGainAlbumDb ?: media3Meta.replayGainAlbumDb,
            replayGainTrackPeak = flacMeta.replayGainTrackPeak ?: media3Meta.replayGainTrackPeak,
            replayGainAlbumPeak = flacMeta.replayGainAlbumPeak ?: media3Meta.replayGainAlbumPeak,
        )
    }

    private fun readFlacHeader(contentUri: Uri, fileName: String, fileSizeBytes: Long): AudioTechnicalMetadata? = try {
        context.contentResolver.openInputStream(contentUri)?.use { raw ->
            FlacHeaderParser.parse(BufferedInputStream(raw, 8192), fileSizeBytes, readLyrics = false)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Failed to parse FLAC header for $contentUri", e)
        DiagnosticsLogBuffer.record("METADATA_FLAC", "ext=${safeExt(fileName)} err=${e.javaClass.simpleName}")
        null
    }

    @OptIn(UnstableApi::class)
    private suspend fun readWithMedia3(contentUri: Uri, fileName: String): AudioTechnicalMetadata? = try {
        val mediaItem = MediaItem.fromUri(contentUri)
        MetadataRetriever.Builder(context, mediaItem).build().use { retriever ->
            val trackGroups = retriever.retrieveTrackGroups().await()
            val durationUs = runCatching { retriever.retrieveDurationUs().await() }.getOrDefault(C.TIME_UNSET)
            var audioFormat: Format? = null
            for (i in 0 until trackGroups.length) {
                val group = trackGroups[i]
                for (j in 0 until group.length) {
                    val format = group.getFormat(j)
                    if (format.sampleMimeType?.startsWith("audio/") == true) {
                        audioFormat = format
                        break
                    }
                }
                if (audioFormat != null) break
            }
            val fmt = audioFormat ?: return null
            val tags = extractTagMap(fmt.metadata)
            AudioTechnicalMetadata(
                title = tags["TITLE"],
                artist = tags["ARTIST"],
                album = tags["ALBUM"],
                albumArtist = tags["ALBUMARTIST"] ?: tags["ALBUM ARTIST"] ?: tags["TPE2"],
                trackNumber = FlacHeaderParser.parseNumberPrefix(tags["TRACKNUMBER"] ?: tags["TRCK"]),
                discNumber = FlacHeaderParser.parseNumberPrefix(tags["DISCNUMBER"] ?: tags["TPOS"]),
                year = FlacHeaderParser.parseYear(tags["DATE"] ?: tags["YEAR"] ?: tags["TDRC"] ?: tags["TYER"]),
                genre = (tags["GENRE"] ?: tags["TCON"])?.trim()?.takeIf { it.isNotEmpty() },
                embeddedLyrics = tags["SYNCEDLYRICS"] ?: tags["LYRICS"] ?: tags["UNSYNCEDLYRICS"],
                sampleRateHz = fmt.sampleRate.takeIf { it != Format.NO_VALUE } ?: 0,
                bitDepth = pcmEncodingToBitDepth(fmt.pcmEncoding),
                bitrateKbps = fmt.bitrate.takeIf { it > 0 }?.div(1000) ?: 0,
                channels = fmt.channelCount.takeIf { it != Format.NO_VALUE } ?: 0,
                durationMs = if (durationUs != C.TIME_UNSET && durationUs > 0L) durationUs / 1000L else 0L,
                replayGainTrackDb = FlacHeaderParser.parseReplayGainDb(tags["REPLAYGAIN_TRACK_GAIN"]),
                replayGainAlbumDb = FlacHeaderParser.parseReplayGainDb(tags["REPLAYGAIN_ALBUM_GAIN"]),
                replayGainTrackPeak = FlacHeaderParser.parseFloatSafe(tags["REPLAYGAIN_TRACK_PEAK"]),
                replayGainAlbumPeak = FlacHeaderParser.parseFloatSafe(tags["REPLAYGAIN_ALBUM_PEAK"]),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Media3 MetadataRetriever failed for $contentUri", e)
        DiagnosticsLogBuffer.record("METADATA_MEDIA3", "ext=${safeExt(fileName)} err=${e.javaClass.simpleName}")
        null
    }

    private fun safeExt(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT).take(8)
        return if (ext.isNotEmpty() && ext.all { it.isLetterOrDigit() }) ".$ext" else "unknown"
    }

    @OptIn(UnstableApi::class)
    private fun extractTagMap(metadata: Metadata?): Map<String, String> {
        if (metadata == null) return emptyMap()
        val result = LinkedHashMap<String, String>()
        for (i in 0 until metadata.length()) {
            when (val entry = metadata[i]) {
                is VorbisComment -> {
                    val key = entry.key.trim().uppercase()
                    val value = entry.value.trim()
                    if (key.isNotEmpty() && value.isNotEmpty() && !result.containsKey(key)) {
                        result[key] = value
                    }
                }
                is TextInformationFrame -> {
                    val value = entry.values.firstOrNull()?.trim().orEmpty()
                    if (value.isEmpty()) continue
                    if (entry.id.equals("TXXX", ignoreCase = true) && !entry.description.isNullOrBlank()) {
                        val descKey = entry.description!!.trim().uppercase()
                        if (!result.containsKey(descKey)) result[descKey] = value
                    } else {
                        val idKey = entry.id.trim().uppercase()
                        if (!result.containsKey(idKey)) result[idKey] = value
                    }
                }
            }
        }
        return result
    }

    @OptIn(UnstableApi::class)
    private fun pcmEncodingToBitDepth(pcmEncoding: Int): Int = when (pcmEncoding) {
        C.ENCODING_PCM_8BIT -> 8
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 16
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 24
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT -> 32
        else -> 0
    }

    companion object {
        private const val TAG = "AudioMetadataReader"
    }
}
