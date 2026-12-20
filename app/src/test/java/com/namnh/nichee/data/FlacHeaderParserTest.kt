package com.namnh.nichee.data

import com.namnh.nichee.data.scanner.FlacHeaderParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FlacHeaderParserTest {

    @Test
    fun parse_reads24Bit96kHzStreamInfoAndVorbisReplayGain() {
        val bytes = buildFlacHeaderBytes(
            sampleRate = 96_000,
            channels = 2,
            bitDepth = 24,
            totalSamples = 96_000L * 240L, // 4 minutes
            comments = listOf(
                "TITLE=Concorde",
                "ARTIST=Black Country, New Road",
                "ALBUM=Ants From Up There",
                "ALBUMARTIST=Black Country, New Road",
                "TRACKNUMBER=04/10",
                "DISCNUMBER=1/2",
                "DATE=2022-02-04",
                "REPLAYGAIN_TRACK_GAIN=-7.42 dB",
                "REPLAYGAIN_ALBUM_GAIN=-6.15 dB",
                "REPLAYGAIN_TRACK_PEAK=0.985123",
                "REPLAYGAIN_ALBUM_PEAK=0.998000",
            ),
        )

        val meta = FlacHeaderParser.parse(ByteArrayInputStream(bytes), fileSizeBytes = 60_000_000L)
        assertNotNull(meta)
        meta!!
        assertEquals(96_000, meta.sampleRateHz)
        assertEquals(24, meta.bitDepth)
        assertEquals(2, meta.channels)
        assertEquals(240_000L, meta.durationMs)
        assertEquals(2000, meta.bitrateKbps)
        assertEquals("Concorde", meta.title)
        assertEquals("Black Country, New Road", meta.albumArtist)
        assertEquals(4, meta.trackNumber)
        assertEquals(1, meta.discNumber)
        assertEquals(2022, meta.year)
        assertEquals(-7.42f, meta.replayGainTrackDb!!, 0.001f)
        assertEquals(-6.15f, meta.replayGainAlbumDb!!, 0.001f)
        assertEquals(0.985123f, meta.replayGainTrackPeak!!, 0.0001f)
        assertEquals(0.998f, meta.replayGainAlbumPeak!!, 0.0001f)
    }

    @Test
    fun parse_reads16Bit44100HzFlacWithoutComments() {
        val bytes = buildFlacHeaderBytes(
            sampleRate = 44_100,
            channels = 2,
            bitDepth = 16,
            totalSamples = 44_100L * 180L,
            comments = emptyList(),
        )

        val meta = FlacHeaderParser.parse(ByteArrayInputStream(bytes), fileSizeBytes = 22_500_000L)
        assertNotNull(meta)
        meta!!
        assertEquals(44_100, meta.sampleRateHz)
        assertEquals(16, meta.bitDepth)
        assertEquals(2, meta.channels)
        assertEquals(180_000L, meta.durationMs)
        assertNull(meta.replayGainTrackDb)
    }

    @Test
    fun parse_returnsNullForNonFlacOrCorruptStream() {
        assertNull(FlacHeaderParser.parse(ByteArrayInputStream("NOT_A_FLAC".toByteArray())))
        assertNull(FlacHeaderParser.parse(ByteArrayInputStream(byteArrayOf(0x66, 0x4C))))
    }

    private fun buildFlacHeaderBytes(
        sampleRate: Int,
        channels: Int,
        bitDepth: Int,
        totalSamples: Long,
        comments: List<String>,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write("fLaC".toByteArray(StandardCharsets.US_ASCII))

        // STREAMINFO block (34 bytes)
        val streamInfo = ByteArray(34)
        val chMinus1 = channels - 1
        val bpsMinus1 = bitDepth - 1
        streamInfo[10] = ((sampleRate ushr 12) and 0xFF).toByte()
        streamInfo[11] = ((sampleRate ushr 4) and 0xFF).toByte()
        streamInfo[12] =
            (((sampleRate and 0x0F) shl 4) or ((chMinus1 and 0x07) shl 1) or ((bpsMinus1 ushr 4) and 0x01)).toByte()
        streamInfo[13] = (((bpsMinus1 and 0x0F) shl 4) or ((totalSamples ushr 32) and 0x0F).toInt()).toByte()
        streamInfo[14] = ((totalSamples ushr 24) and 0xFF).toByte()
        streamInfo[15] = ((totalSamples ushr 16) and 0xFF).toByte()
        streamInfo[16] = ((totalSamples ushr 8) and 0xFF).toByte()
        streamInfo[17] = (totalSamples and 0xFF).toByte()

        val streamInfoIsLast = comments.isEmpty()
        out.write(if (streamInfoIsLast) 0x80 else 0x00)
        writeUint24Be(out, streamInfo.size)
        out.write(streamInfo)

        if (comments.isNotEmpty()) {
            val vc = ByteArrayOutputStream()
            val vendor = "nichee-test".toByteArray(StandardCharsets.UTF_8)
            writeUint32Le(vc, vendor.size)
            vc.write(vendor)
            writeUint32Le(vc, comments.size)
            for (c in comments) {
                val cb = c.toByteArray(StandardCharsets.UTF_8)
                writeUint32Le(vc, cb.size)
                vc.write(cb)
            }
            val vcBytes = vc.toByteArray()
            out.write(0x84) // isLast=1, type=4 (VORBIS_COMMENT)
            writeUint24Be(out, vcBytes.size)
            out.write(vcBytes)
        }
        return out.toByteArray()
    }

    private fun writeUint24Be(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeUint32Le(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 24) and 0xFF)
    }
}
