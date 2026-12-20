package com.namnh.nichee.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderCoverMatcherTest {

    @Test
    fun prioritizesCoverThenFolderThenFrontThenAlbumThenCustomCover() {
        val all = listOf("back.jpg", "WWCE-31540~5_cover.jpeg", "album.png", "front.png", "folder.jpg", "Cover.jpg")
        assertEquals("Cover.jpg", FolderCoverMatcher.selectBestCoverFile(all))

        val withoutCover = all.filterNot { it.equals("Cover.jpg", ignoreCase = true) }
        assertEquals("folder.jpg", FolderCoverMatcher.selectBestCoverFile(withoutCover))

        val withoutFolder = withoutCover.filterNot { it.equals("folder.jpg", ignoreCase = true) }
        assertEquals("front.png", FolderCoverMatcher.selectBestCoverFile(withoutFolder))

        val withoutFront = withoutFolder.filterNot { it.equals("front.png", ignoreCase = true) }
        assertEquals("album.png", FolderCoverMatcher.selectBestCoverFile(withoutFront))

        val withoutAlbum = withoutFront.filterNot { it.equals("album.png", ignoreCase = true) }
        assertEquals("WWCE-31540~5_cover.jpeg", FolderCoverMatcher.selectBestCoverFile(withoutAlbum))
    }

    @Test
    fun prefersJpegOverPngWhenRankTies() {
        assertEquals(
            "cover.jpg",
            FolderCoverMatcher.selectBestCoverFile(listOf("cover.png", "cover.webp", "cover.jpg")),
        )
    }

    @Test
    fun ignoresHiddenDotfilesAndUnsupportedExtensions() {
        assertFalse(FolderCoverMatcher.isSupportedCoverImage(".cover.jpg"))
        assertFalse(FolderCoverMatcher.isSupportedCoverImage("cover.bmp"))
        assertFalse(FolderCoverMatcher.isSupportedCoverImage("cover.txt"))
        assertFalse(FolderCoverMatcher.isSupportedCoverImage("track.flac"))
        assertTrue(FolderCoverMatcher.isSupportedCoverImage("Cover.PNG"))
        assertTrue(FolderCoverMatcher.isSupportedCoverImage("front.webp"))

        assertNull(
            FolderCoverMatcher.selectBestCoverFile(
                listOf(".hidden_cover.jpg", "album.cue", "01.flac", "notes.txt"),
            ),
        )
    }

    @Test
    fun picksSoleNonHiddenImageOrSoleNonBackImage() {
        assertEquals(
            "scan01.jpg",
            FolderCoverMatcher.selectBestCoverFile(listOf("01.flac", "scan01.jpg")),
        )
        assertEquals(
            "sleeve_art.png",
            FolderCoverMatcher.selectBestCoverFile(listOf("back.jpg", "disc_01.png", "sleeve_art.png", "tray.jpg")),
        )
        // Multiple ambiguous generic images with no cover keyword -> returns null rather than guessing wrong
        assertNull(
            FolderCoverMatcher.selectBestCoverFile(listOf("photo_a.jpg", "photo_b.jpg")),
        )
    }

    @Test
    fun detectsHiddenFoldersLikeThumbnails() {
        assertTrue(FolderCoverMatcher.isHiddenFolderPath("Music/.thumbnails"))
        assertTrue(FolderCoverMatcher.isHiddenFolderPath("Music/.hidden/Album"))
        assertFalse(FolderCoverMatcher.isHiddenFolderPath("Music/Game OST/Dark Souls"))
    }

    @Test
    fun resolvesParentFolderOnlyForMultiDiscSubfolders() {
        assertEquals(
            "Music/Game OST/Persona OST/Persona 3 RELOAD OST",
            FolderCoverMatcher.parentFolderIfDiscSubfolder("Music/Game OST/Persona OST/Persona 3 RELOAD OST/CD1/"),
        )
        assertEquals(
            "Music/Game OST/Sonic Frontiers OST",
            FolderCoverMatcher.parentFolderIfDiscSubfolder("Music/Game OST/Sonic Frontiers OST/DISC 01"),
        )
        assertEquals(
            "Music/Classic/The Wall",
            FolderCoverMatcher.parentFolderIfDiscSubfolder("Music/Classic/The Wall/Disc 2"),
        )
        assertNull(FolderCoverMatcher.parentFolderIfDiscSubfolder("Music/Game OST/Dark Souls"))
        assertNull(FolderCoverMatcher.parentFolderIfDiscSubfolder("CD1"))
        assertNull(FolderCoverMatcher.parentFolderIfDiscSubfolder("Music/.thumbnails/CD1"))
    }
}
