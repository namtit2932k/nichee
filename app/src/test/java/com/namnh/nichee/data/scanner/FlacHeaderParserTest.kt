package com.namnh.nichee.data.scanner

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class FlacHeaderParserTest {

    @Test
    fun `parse skips lyrics tags when readLyrics is false and parses them when true`() {
        val flacBytes = buildSyntheticFlac(
            sampleRate = 96_000,
            channels = 2,
            bitDepth = 24,
            comments = listOf(
                "TITLE=Concorde",
                "ARTIST=Black Country, New Road",
                "ALBUM=Ants from up There",
                "DATE=2022-02-04",
                "LYRICS=[00:01.00]Hello world",
            ),
        )

        val scanResult = FlacHeaderParser.parse(ByteArrayInputStream(flacBytes), readLyrics = false)
        assertNotNull(scanResult)
        assertEquals(96_000, scanResult!!.sampleRateHz)
        assertEquals(24, scanResult.bitDepth)
        assertEquals(2, scanResult.channels)
        assertEquals("Concorde", scanResult.title)
        assertEquals(2022, scanResult.year)
        assertNull(scanResult.embeddedLyrics)

        val lyricsResult = FlacHeaderParser.parse(ByteArrayInputStream(flacBytes), readLyrics = true)
        assertNotNull(lyricsResult)
        assertEquals("[00:01.00]Hello world", lyricsResult!!.embeddedLyrics)
    }

    @Test
    fun `parse rejects oversized malformed STREAMINFO block cleanly without OOM`() {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))
        // Last block flag (0x80) | STREAMINFO (0), declared length = 16 MB (0xFF_FF_FF)
        out.write(0x80)
        out.write(0xFF)
        out.write(0xFF)
        out.write(0xFF)

        val parsed = FlacHeaderParser.parse(ByteArrayInputStream(out.toByteArray()), readLyrics = false)
        assertNull(parsed)
    }

    private fun buildSyntheticFlac(
        sampleRate: Int,
        channels: Int,
        bitDepth: Int,
        comments: List<String>,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf('f'.code.toByte(), 'L'.code.toByte(), 'a'.code.toByte(), 'C'.code.toByte()))

        // Block 1: STREAMINFO (type 0, not last, 34 bytes)
        val streamInfo = ByteArray(34)
        // Bytes 10..13 pack sampleRate (20 bits), channels-1 (3 bits), bps-1 (5 bits), totalSamples top 4 bits
        val packed = (sampleRate shl 12) or ((channels - 1) shl 9) or ((bitDepth - 1) shl 4)
        streamInfo[10] = ((packed ushr 24) and 0xFF).toByte()
        streamInfo[11] = ((packed ushr 16) and 0xFF).toByte()
        streamInfo[12] = ((packed ushr 8) and 0xFF).toByte()
        streamInfo[13] = (packed and 0xFF).toByte()
        out.write(0x00) // type 0, not last
        writeBe24(out, streamInfo.size)
        out.write(streamInfo)

        // Block 2: VORBIS_COMMENT (type 4, last = 0x84)
        val commentOut = ByteArrayOutputStream()
        val vendor = "nichee-test".toByteArray(Charsets.UTF_8)
        writeLe32(commentOut, vendor.size)
        commentOut.write(vendor)
        writeLe32(commentOut, comments.size)
        for (c in comments) {
            val bytes = c.toByteArray(Charsets.UTF_8)
            writeLe32(commentOut, bytes.size)
            commentOut.write(bytes)
        }
        val commentPayload = commentOut.toByteArray()
        out.write(0x84) // last block + type 4
        writeBe24(out, commentPayload.size)
        out.write(commentPayload)

        return out.toByteArray()
    }

    private fun writeBe24(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 16) and 0xFF)
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeLe32(out: ByteArrayOutputStream, value: Int) {
        val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
        out.write(buf)
    }
}
