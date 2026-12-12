package com.namnh.nichee.data

import com.namnh.nichee.data.scanner.PathNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PathNormalizerTest {

    @Test
    fun normalizeRelativePath_stripsLeadingTrailingAndBackslashes() {
        assertEquals(
            "Music/Modern/Black Country, New Road/2022 - Ants from up There",
            PathNormalizer.normalizeRelativePath("/Music\\Modern//Black Country, New Road/2022 - Ants from up There/"),
        )
        assertEquals("", PathNormalizer.normalizeRelativePath(null))
        assertEquals("", PathNormalizer.normalizeRelativePath("///"))
    }

    @Test
    fun parseLegacyFilePath_handlesInternalAndExternalStorage() {
        val (dir1, name1) = PathNormalizer.parseLegacyFilePath(
            "/storage/emulated/0/Music/Modern/BCNR/2022 - Ants/01 Intro.flac",
        )
        assertEquals("Music/Modern/BCNR/2022 - Ants", dir1)
        assertEquals("01 Intro.flac", name1)

        val (dir2, name2) = PathNormalizer.parseLegacyFilePath(
            "/storage/ABCD-1234/Music/Prog/King Crimson/01.flac",
        )
        assertEquals("Music/Prog/King Crimson", dir2)
        assertEquals("01.flac", name2)
    }

    @Test
    fun isUnderRoot_matchesExactAndSubfoldersCaseInsensitively() {
        assertTrue(PathNormalizer.isUnderRoot("Music/Modern/Album", "Music"))
        assertTrue(PathNormalizer.isUnderRoot("music", "Music"))
        assertFalse(PathNormalizer.isUnderRoot("MusicExtra/Modern", "Music"))
        assertTrue(PathNormalizer.isUnderRoot("Downloads/Album", ""))
    }

    @Test
    fun formatAndSupportChecks_detectFlacAndOtherAudioFormats() {
        assertTrue(PathNormalizer.isSupportedAudioFile("01.flac", "application/octet-stream"))
        assertTrue(PathNormalizer.isSupportedAudioFile("song.opus", "audio/ogg"))
        assertFalse(PathNormalizer.isSupportedAudioFile("cover.jpg", "image/jpeg"))
        assertEquals("FLAC", PathNormalizer.formatLabel("01 Track.FLAC", null))
        assertEquals("OGG", PathNormalizer.formatLabel("track.oga", null))
    }
}
