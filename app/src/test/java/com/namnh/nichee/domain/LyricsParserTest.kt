package com.namnh.nichee.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LyricsParserTest {

    @Test
    fun parsesStandardLrc_gentleGiantReference() {
        val raw = """
            [ar: Gentle Giant]
            [ti: Think of Me with Kindness]
            [00:16.89]Why am I using words, no more to say without you?
            [00:27.79]Close the door, put out the lights and go
            [01:11.41]Sleep while you think of me with kindness, please remember former days
        """.trimIndent()

        val doc = LyricsParser.parse(raw, source = "LRCLIB")
        assertNotNull(doc)
        doc!!
        assertEquals(LyricsSyncTier.LINE_SYNCED, doc.tier)
        assertEquals(3, doc.lines.size)
        assertEquals(16_890L, doc.lines[0].startMs)
        assertEquals(-1, doc.findActiveLineIndex(10_000L))
        assertEquals(0, doc.findActiveLineIndex(20_000L))
        assertEquals(1, doc.findActiveLineIndex(30_000L))
        assertEquals(2, doc.findActiveLineIndex(75_000L))
    }

    @Test
    fun parsesEnhancedLrcWordLevelTimestamps() {
        val raw = "[00:16.89]<00:16.89>Why <00:17.20>am <00:17.50>I <00:17.90>using words"
        val doc = LyricsParser.parse(raw, source = "Local .lrc")
        assertNotNull(doc)
        doc!!
        assertEquals(LyricsSyncTier.WORD_SYNCED, doc.tier)
        assertEquals(1, doc.lines.size)
        assertEquals(4, doc.lines[0].words.size)
        assertEquals("Why am I using words", doc.lines[0].text)
        assertEquals(0, doc.findActiveWordIndex(0, 17_000L))
        assertEquals(2, doc.findActiveWordIndex(0, 17_600L))
        assertEquals(3, doc.findActiveWordIndex(0, 18_100L))
    }

    @Test
    fun parsesNetEaseYrcWordLevelKaraokeFormat() {
        val raw = """
            {"t":0,"c":[{"tx":"Gentle Giant"}]}
            [16890,3200](16890,310,0)Why (17200,300,0)am (17500,400,0)I (17900,900,0)here
        """.trimIndent()
        val doc = LyricsParser.parse(raw, source = "NetEase YRC")
        assertNotNull(doc)
        doc!!
        assertEquals(LyricsSyncTier.WORD_SYNCED, doc.tier)
        assertEquals(1, doc.lines.size)
        assertEquals(4, doc.lines[0].words.size)
        assertEquals("Why am I here", doc.lines[0].text)
        assertEquals(1, doc.findActiveWordIndex(0, 17_300L))
    }

    @Test
    fun fallsBackToPlainLyricsWhenNoTimestampsPresent() {
        val raw = "Line one\n\nLine two\nLine three"
        val doc = LyricsParser.parse(raw, source = "Embedded")
        assertNotNull(doc)
        doc!!
        assertEquals(LyricsSyncTier.PLAIN, doc.tier)
        assertEquals(3, doc.lines.size)
        assertEquals(-1, doc.findActiveLineIndex(5_000L))
    }

    @Test
    fun cleansAudiophileEditionSuffixesForOnlineSearch() {
        assertEquals(
            "Think of Me with Kindness",
            LyricsParser.cleanTrackTitleForSearch("Think of Me with Kindness (2015 Steven Wilson Remix)"),
        )
        assertEquals(
            "Starless",
            LyricsParser.cleanTrackTitleForSearch("05 - Starless - 40th Anniversary Mix"),
        )
        assertEquals(
            "Concorde",
            LyricsParser.cleanTrackTitleForSearch("Concorde [Deluxe Edition]"),
        )
    }

    @Test
    fun preservesLeadingWordBeforeFirstEnhancedLrcWordTag() {
        val raw = "[00:12.00]Hello <00:12.50>world <00:13.00>again"
        val doc = LyricsParser.parse(raw, source = "ELRC")
        assertNotNull(doc)
        doc!!
        assertEquals(LyricsSyncTier.WORD_SYNCED, doc.tier)
        assertEquals(1, doc.lines.size)
        val line = doc.lines.single()
        assertEquals("Hello world again", line.text)
        assertEquals(3, line.words.size)
        assertEquals("Hello ", line.words[0].text)
        assertEquals(12_000L, line.words[0].startMs)
        assertEquals(12_500L, line.words[0].endMs)
        assertEquals("world ", line.words[1].text)
        assertEquals("again", line.words[2].text)
    }
}
