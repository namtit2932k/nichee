package com.namnh.nichee.domain

import com.namnh.nichee.data.db.TrackCacheSnapshot
import com.namnh.nichee.data.db.TrackEntity
import com.namnh.nichee.data.scanner.FlacHeaderParser
import com.namnh.nichee.data.scanner.MediaStoreScanner
import com.namnh.nichee.data.scanner.PathNormalizer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CueSheetParserAndVirtualTrackTest {

    @Test
    fun `parses INDEX 00 and INDEX 01 with 75fps CD frame timing and gapless boundaries`() {
        val cueText = """
            REM GENRE "Progressive Rock"
            REM DATE 1973
            REM DISCNUMBER 1
            REM REPLAYGAIN_ALBUM_GAIN -7.42 dB
            REM REPLAYGAIN_ALBUM_PEAK 0.985123
            PERFORMER "Pink Floyd"
            TITLE "The Dark Side of the Moon"
            FILE "Album.wav" WAVE
              TRACK 01 AUDIO
                TITLE "Speak to Me"
                PERFORMER "Pink Floyd"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Breathe (In the Air)"
                PERFORMER "Pink Floyd"
                INDEX 00 01:05:37
                INDEX 01 01:07:38
              TRACK 03 AUDIO
                TITLE "On the Run"
                PERFORMER "Pink Floyd"
                INDEX 01 03:56:00
        """.trimIndent()

        val parsed = CueSheetParser.parse(
            rawCueText = cueText,
            audioDurationMs = 450_000L,
            targetFileName = "Album.flac",
        )
        assertNotNull(parsed)
        val sheet = parsed!!
        assertEquals("The Dark Side of the Moon", sheet.albumTitle)
        assertEquals("Pink Floyd", sheet.albumPerformer)
        assertEquals("Progressive Rock", sheet.genre)
        assertEquals(1973, sheet.year)
        assertEquals(1, sheet.discNumber)
        assertEquals(-7.42f, sheet.replayGainAlbumDb!!, 1e-3f)
        assertEquals(0.985123f, sheet.replayGainAlbumPeak!!, 1e-5f)
        assertEquals(3, sheet.tracks.size)

        // Track 1: 00:00:00 -> Track 2 INDEX 01 (01:07:38 = 67_507 ms) for seamless gapless continuity
        val t1 = sheet.tracks[0]
        val t2 = sheet.tracks[1]
        val t3 = sheet.tracks[2]
        assertEquals(0L, t1.startMs)
        assertEquals(CueSheetParser.cueTimestampToMs(1, 7, 38), t2.startMs)
        assertEquals(CueSheetParser.cueTimestampToMs(1, 5, 37), t2.pregapStartMs)
        assertEquals("Track 1 must end cleanly at Track 2 start for gapless playback", t2.startMs, t1.endMs)
        assertEquals("Track 2 must end cleanly at Track 3 start", t3.startMs, t2.endMs)
        assertEquals(450_000L, t3.endMs)
        assertEquals(67_507L, t2.startMs)
    }

    @Test
    fun `decodes UTF-8 BOM, UTF-16LE BOM, Vietnamese and Japanese Unicode CUE sheets cleanly`() {
        val unicodeCue = """
            PERFORMER "Trịnh Công Sơn & 坂本龍一"
            TITLE "Tuyển Tập Đêm Mưa — 雨の夜"
            FILE "Live.flac" WAVE
              TRACK 01 AUDIO
                TITLE "Diễm Xưa"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "戦場のメリークリスマス"
                INDEX 01 04:12:15
        """.trimIndent()

        // UTF-8 with BOM
        val utf8BomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            unicodeCue.toByteArray(StandardCharsets.UTF_8)
        val decodedUtf8 = CueSheetParser.decodeCueBytes(utf8BomBytes)
        val sheetUtf8 = CueSheetParser.parse(decodedUtf8, audioDurationMs = 500_000L)
        assertNotNull(sheetUtf8)
        assertEquals("Diễm Xưa", sheetUtf8!!.tracks[0].title)
        assertEquals("戦場のメリークリスマス", sheetUtf8.tracks[1].title)

        // UTF-16LE with BOM
        val utf16LeBytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
            unicodeCue.toByteArray(StandardCharsets.UTF_16LE)
        val decodedUtf16 = CueSheetParser.decodeCueBytes(utf16LeBytes)
        val sheetUtf16 = CueSheetParser.parse(decodedUtf16, audioDurationMs = 500_000L)
        assertNotNull(sheetUtf16)
        assertEquals("Tuyển Tập Đêm Mưa — 雨の夜", sheetUtf16!!.albumTitle)
        assertEquals("Diễm Xưa", sheetUtf16.tracks[0].title)
    }

    @Test
    fun `matches wav FILE directive to flac file by stem and filters multi-FILE cues`() {
        assertTrue(CueSheetParser.matchesAudioFileName("Disc 1.wav", "Disc 1.flac"))
        assertFalse(CueSheetParser.matchesAudioFileName("Disc 1.wav", "Disc 2.flac"))

        val multiFileCue = """
            TITLE "Double Disc"
            PERFORMER "Artist"
            FILE "Disc1.flac" WAVE
              TRACK 01 AUDIO
                TITLE "D1 Song 1"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "D1 Song 2"
                INDEX 01 03:00:00
            FILE "Disc2.flac" WAVE
              TRACK 03 AUDIO
                TITLE "D2 Song 1"
                INDEX 01 00:00:00
              TRACK 04 AUDIO
                TITLE "D2 Song 2"
                INDEX 01 02:30:00
        """.trimIndent()

        val disc2 = CueSheetParser.parse(multiFileCue, audioDurationMs = 300_000L, targetFileName = "Disc2.flac")
        assertNotNull(disc2)
        assertEquals(listOf("D2 Song 1", "D2 Song 2"), disc2!!.tracks.map { it.title })
        assertEquals(0L, disc2.tracks[0].startMs)
        assertEquals(150_000L, disc2.tracks[1].startMs)
    }

    @Test
    fun `EAC non-compliant multi-file CUE with pregap before next FILE never falsely splits individual tracks`() {
        val eacMultiFileCue = """
            REM DATE 2024
            PERFORMER "Composer"
            TITLE "Soundtrack"
            FILE "01 Opening.wav" WAVE
              TRACK 01 AUDIO
                TITLE "Opening"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Second Track"
                INDEX 00 04:45:50
            FILE "02 Second Track.wav" WAVE
                INDEX 01 00:00:00
        """.trimIndent()

        val track1Sheet = CueSheetParser.parse(
            rawCueText = eacMultiFileCue,
            audioDurationMs = 286_000L,
            targetFileName = "01 Opening.flac",
        )
        assertNotNull(track1Sheet)
        // Must only contain Track 01 (size 1), so MediaStoreScanner keeps the regular single-track file intact!
        assertEquals(1, track1Sheet!!.tracks.size)
        assertEquals("Opening", track1Sheet.tracks[0].title)

        val track2Sheet = CueSheetParser.parse(
            rawCueText = eacMultiFileCue,
            audioDurationMs = 210_000L,
            targetFileName = "02 Second Track.flac",
        )
        assertNotNull(track2Sheet)
        assertEquals(1, track2Sheet!!.tracks.size)
        assertEquals("Second Track", track2Sheet.tracks[0].title)
        assertEquals(0L, track2Sheet.tracks[0].startMs)
    }

    @Test
    fun `FlacHeaderParser reads both embedded CUESHEET Vorbis comment and binary BLOCK_CUESHEET`() {
        val embeddedCueText = """
            TITLE "Embedded Album"
            PERFORMER "Solo Artist"
            FILE "image.flac" WAVE
              TRACK 01 AUDIO
                TITLE "Intro"
                INDEX 01 00:00:00
              TRACK 02 AUDIO
                TITLE "Finale"
                INDEX 01 02:00:00
        """.trimIndent()

        // Synthetic FLAC: fLaC + STREAMINFO (44100 Hz, 16-bit, 2ch, 240s) + VORBIS_COMMENT(CUESHEET) + binary CUESHEET
        val flacBytes = buildSyntheticFlac(
            sampleRateHz = 44_100,
            durationSec = 240,
            vorbisComments = mapOf(
                "ALBUM" to "Embedded Album",
                "REPLAYGAIN_ALBUM_GAIN" to "-6.50 dB",
                "CUESHEET" to embeddedCueText,
            ),
            binaryCueTrackSamples = listOf(1 to 0L, 2 to (120L * 44_100L)),
        )
        val parsed = FlacHeaderParser.parse(ByteArrayInputStream(flacBytes), fileSizeBytes = flacBytes.size.toLong())
        assertNotNull(parsed)
        assertEquals(44_100, parsed!!.sampleRateHz)
        assertEquals(240_000L, parsed.durationMs)
        assertNotNull(parsed.embeddedCueSheetText)
        assertEquals(-6.50f, parsed.replayGainAlbumDb!!, 1e-3f)
        assertEquals(listOf(1 to 0L, 2 to 120_000L), parsed.binaryCueTrackOffsetsMs)
    }

    @Test
    fun `expandCueVirtualTracks generates negative IDs, unique stableKeys, clip bounds, and album ReplayGain`() {
        val base = TrackEntity(
            id = 55_001L,
            contentUri = "content://media/external/audio/media/55001",
            title = "Album Image",
            artist = "Fallback Artist",
            album = "Album Image",
            albumArtist = "Fallback Artist",
            trackNumber = 0,
            discNumber = 1,
            year = 2020,
            genre = "Jazz",
            durationMs = 600_000L,
            sizeBytes = 120_000_000L,
            dateModifiedSec = 1_700_000_000L,
            relativeFolderPath = "Music/Jazz/Live",
            fileName = "LiveAlbum.flac",
            mimeType = "audio/flac",
            formatLabel = "FLAC",
            sampleRateHz = 96_000,
            bitDepth = 24,
            bitrateKbps = 2900,
            channels = 2,
            replayGainTrackDb = null,
            replayGainAlbumDb = -8.2f,
            replayGainTrackPeak = null,
            replayGainAlbumPeak = 0.95f,
        )
        val cue = CueSheetParser.parse(
            rawCueText = """
                PERFORMER "Bill Evans Trio"
                TITLE "Sunday at the Village Vanguard"
                FILE "LiveAlbum.flac" WAVE
                  TRACK 01 AUDIO
                    TITLE "Gloria's Step"
                    INDEX 01 00:00:00
                  TRACK 02 AUDIO
                    TITLE "My Man's Gone Now"
                    INDEX 01 06:09:00
            """.trimIndent(),
            audioDurationMs = base.durationMs,
        )!!

        val virtuals = MediaStoreScanner.expandCueVirtualTracks(base, cue)
        assertEquals(2, virtuals.size)

        val v1 = virtuals[0].toDomain()
        val v2 = virtuals[1].toDomain()
        assertTrue(v1.id < 0L && v2.id < 0L && v1.id != v2.id)
        assertEquals(PathNormalizer.buildCueVirtualTrackId(55_001L, 1), v1.id)
        assertEquals(55_001L, v1.sourceMediaId)
        assertTrue(v1.isCueTrack)
        assertEquals("music/jazz/live/livealbum.flac#cue:01", v1.stableKey)
        assertEquals("music/jazz/live/livealbum.flac#cue:02", v2.stableKey)
        assertEquals(0L, v1.clipStartMs)
        assertEquals(369_000L, v1.clipEndMs)
        assertEquals(369_000L, v1.durationMs)
        assertEquals(369_000L, v2.clipStartMs)
        assertEquals(600_000L, v2.clipEndMs)
        assertEquals(231_000L, v2.durationMs)
        // Album ReplayGain inherited cleanly onto both track and album gain fields
        assertEquals(-8.2f, v1.replayGainAlbumDb!!, 1e-3f)
        assertEquals(-8.2f, v1.replayGainTrackDb!!, 1e-3f)
        assertEquals(0.95f, v2.replayGainAlbumPeak!!, 1e-3f)

        // Verify external SD card volumeName propagates onto virtual CUE stableKeys (S-03)
        val sdBase = base.copy(
            volumeName = "1234-5678",
            stableKey = PathNormalizer.buildTrackStableKey(base.relativeFolderPath, base.fileName, "1234-5678"),
        )
        val sdVirtuals = MediaStoreScanner.expandCueVirtualTracks(sdBase, cue)
        assertEquals("1234-5678", sdVirtuals[0].volumeName)
        assertEquals("vol:1234-5678://music/jazz/live/livealbum.flac#cue:01", sdVirtuals[0].stableKey)
        assertEquals("vol:1234-5678://music/jazz/live/livealbum.flac#cue:02", sdVirtuals[1].stableKey)

        // Ensure Room schema v7 is exported cleanly with the 3 new columns
        val schema7 = File("schemas/com.namnh.nichee.data.db.NicheeDatabase/7.json")
        if (schema7.exists()) {
            val content = schema7.readText()
            assertTrue(content.contains("sourceMediaId"))
            assertTrue(content.contains("clipStartMs"))
            assertTrue(content.contains("clipEndMs"))
        }
    }

    private fun buildSyntheticFlac(
        sampleRateHz: Int,
        durationSec: Int,
        vorbisComments: Map<String, String>,
        binaryCueTrackSamples: List<Pair<Int, Long>>,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(StandardCharsets.US_ASCII))

        // Block 0: STREAMINFO (34 bytes)
        val streamInfo = ByteArray(34)
        val totalSamples = sampleRateHz.toLong() * durationSec.toLong()
        val bitDepthMinus1 = 15 // 16-bit
        val channelsMinus1 = 1 // 2ch
        streamInfo[10] = ((sampleRateHz ushr 12) and 0xFF).toByte()
        streamInfo[11] = ((sampleRateHz ushr 4) and 0xFF).toByte()
        streamInfo[12] = (((sampleRateHz and 0x0F) shl 4) or (channelsMinus1 shl 1) or (bitDepthMinus1 ushr 4)).toByte()
        streamInfo[13] = (((bitDepthMinus1 and 0x0F) shl 4) or ((totalSamples ushr 32) and 0x0FL).toInt()).toByte()
        streamInfo[14] = ((totalSamples ushr 24) and 0xFFL).toByte()
        streamInfo[15] = ((totalSamples ushr 16) and 0xFFL).toByte()
        streamInfo[16] = ((totalSamples ushr 8) and 0xFFL).toByte()
        streamInfo[17] = (totalSamples and 0xFFL).toByte()
        writeMetadataBlock(out, blockType = 0, isLast = false, payload = streamInfo)

        // Block 5: CUESHEET (binary, before VORBIS_COMMENT so parser reads both cleanly)
        val cueOut = ByteArrayOutputStream()
        cueOut.write(ByteArray(395)) // 128 catalog + 8 lead-in + 1 flags + 258 reserved
        cueOut.write(binaryCueTrackSamples.size + 1) // tracks + lead-out
        for ((trackNum, sampleOffset) in binaryCueTrackSamples) {
            writeLongBe(cueOut, sampleOffset)
            cueOut.write(trackNum)
            cueOut.write(ByteArray(12)) // ISRC
            cueOut.write(0) // audio track flags
            cueOut.write(ByteArray(13)) // reserved
            cueOut.write(1) // 1 index point (INDEX 01 at delta 0)
            writeLongBe(cueOut, 0L)
            cueOut.write(1)
            cueOut.write(ByteArray(3))
        }
        // Lead-out track 170
        writeLongBe(cueOut, totalSamples)
        cueOut.write(170)
        cueOut.write(ByteArray(26))
        cueOut.write(0)
        writeMetadataBlock(out, blockType = 5, isLast = false, payload = cueOut.toByteArray())

        // Block 4: VORBIS_COMMENT
        val vcOut = ByteArrayOutputStream()
        val vendor = "nichee-test".toByteArray(StandardCharsets.UTF_8)
        writeIntLe(vcOut, vendor.size)
        vcOut.write(vendor)
        writeIntLe(vcOut, vorbisComments.size)
        for ((k, v) in vorbisComments) {
            val entry = "$k=$v".toByteArray(StandardCharsets.UTF_8)
            writeIntLe(vcOut, entry.size)
            vcOut.write(entry)
        }
        writeMetadataBlock(out, blockType = 4, isLast = true, payload = vcOut.toByteArray())

        return out.toByteArray()
    }

    private fun writeMetadataBlock(out: ByteArrayOutputStream, blockType: Int, isLast: Boolean, payload: ByteArray) {
        val firstByte = (if (isLast) 0x80 else 0x00) or (blockType and 0x7F)
        out.write(firstByte)
        out.write((payload.size ushr 16) and 0xFF)
        out.write((payload.size ushr 8) and 0xFF)
        out.write(payload.size and 0xFF)
        out.write(payload)
    }

    private fun writeIntLe(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
    }

    @Test
    fun `isTrackUnchanged stabilizes embedded-CUE FLACs while still rescanning sidecar CUE changes`() {
        val virtualSnap = listOf(
            TrackCacheSnapshot(id = -10_001L, sourceMediaId = 10L, dateModifiedSec = 500L, sizeBytes = 40_000L),
            TrackCacheSnapshot(id = -10_002L, sourceMediaId = 10L, dateModifiedSec = 500L, sizeBytes = 40_000L),
        )
        val physicalSnap = listOf(
            TrackCacheSnapshot(id = 10L, sourceMediaId = 0L, dateModifiedSec = 500L, sizeBytes = 40_000L),
        )

        // Embedded-CUE FLAC has no sidecar .cue but already holds virtual rows -> stays unchanged (no rescan loop)
        assertTrue(
            MediaStoreScanner.isTrackUnchanged(
                cachedRows = virtualSnap,
                effectiveModSec = 500L,
                sizeBytes = 40_000L,
                volumeName = "",
                hasMatchingMultiTrackSidecarCue = false,
                isFlac = true,
                forceMetadataRefresh = false,
            ),
        )

        // Non-FLAC with deleted sidecar .cue MUST rescan to collapse virtual rows back to physical file
        assertFalse(
            MediaStoreScanner.isTrackUnchanged(
                cachedRows = virtualSnap,
                effectiveModSec = 500L,
                sizeBytes = 40_000L,
                volumeName = "",
                hasMatchingMultiTrackSidecarCue = false,
                isFlac = false,
                forceMetadataRefresh = false,
            ),
        )

        // Newly added multi-track sidecar .cue next to a physical row MUST rescan to expand virtual tracks
        assertFalse(
            MediaStoreScanner.isTrackUnchanged(
                cachedRows = physicalSnap,
                effectiveModSec = 500L,
                sizeBytes = 40_000L,
                volumeName = "",
                hasMatchingMultiTrackSidecarCue = true,
                isFlac = true,
                forceMetadataRefresh = false,
            ),
        )

        // SD-card volume transition ("") -> ("1234-5678") MUST trigger rescan & re-keying
        assertFalse(
            MediaStoreScanner.isTrackUnchanged(
                cachedRows = physicalSnap,
                effectiveModSec = 500L,
                sizeBytes = 40_000L,
                volumeName = "1234-5678",
                hasMatchingMultiTrackSidecarCue = false,
                isFlac = true,
                forceMetadataRefresh = false,
            ),
        )
    }

    private fun writeLongBe(out: ByteArrayOutputStream, value: Long) {
        for (shift in 56 downTo 0 step 8) {
            out.write(((value ushr shift) and 0xFFL).toInt())
        }
    }
}
