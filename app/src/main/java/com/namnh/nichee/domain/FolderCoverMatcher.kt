package com.namnh.nichee.domain

import com.namnh.nichee.data.scanner.PathNormalizer
import java.util.Locale

/**
 * Pure-Kotlin rules for selecting album cover images stored alongside audio files in a folder
 * (e.g. cover.jpg, folder.jpg, front.png, or catalog-prefixed *_cover.jpeg) and resolving the
 * parent album folder for multi-disc subfolders (CD1, DISC 01, Disc 2, etc.).
 *
 * Strictly ignores hidden files, dotfiles, and Android thumbnail caches (.thumbnails).
 */
object FolderCoverMatcher {

    private val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
    private val TOKEN_SPLIT_REGEX = Regex("[\\s._-]+")

    // Common non-front scans to deprioritize when a folder contains multiple unrelated images.
    private val NON_FRONT_STEM_TOKENS = setOf(
        "back",
        "rear",
        "tray",
        "inlay",
        "disc",
        "disk",
        "cd",
        "matrix",
        "obi",
        "booklet",
    )

    fun isSupportedCoverImage(fileName: String): Boolean {
        val trimmed = fileName.trim()
        if (trimmed.isEmpty() || trimmed.startsWith(".")) return false
        val dotIndex = trimmed.lastIndexOf('.')
        if (dotIndex <= 0 || dotIndex == trimmed.lastIndex) return false
        val ext = trimmed.substring(dotIndex + 1).lowercase(Locale.ROOT)
        return ext in SUPPORTED_EXTENSIONS
    }

    /**
     * Returns true if any segment of [relativeFolderPath] is hidden (starts with '.'), such as
     * Android's `.thumbnails` cache directory.
     */
    fun isHiddenFolderPath(relativeFolderPath: String): Boolean {
        val normalized = PathNormalizer.normalizeRelativePath(relativeFolderPath)
        if (normalized.isEmpty()) return false
        return normalized.split('/').any { it.startsWith(".") }
    }

    /**
     * Selects the best folder cover filename from [candidateFileNames], or null if none qualify.
     *
     * Priority:
     * 1. `cover.*`
     * 2. `folder.*`
     * 3. `front.*`
     * 4. `album.*` / `albumart.*` / `album_art.*` / `albumartsmall.*`
     * 5. `artwork.*` / `jacket.*`
     * 6. Stem contains `cover` or `front` (e.g. `WWCE-31540~5_cover.jpeg`, `Album_Front.png`)
     * 7. Sole non-hidden image in the folder (or sole non-back image if all other images are back/inlay scans)
     */
    fun selectBestCoverFile(candidateFileNames: Iterable<String>): String? {
        val valid = candidateFileNames.filter { isSupportedCoverImage(it) }
        if (valid.isEmpty()) return null

        var bestName: String? = null
        var bestRank = Int.MAX_VALUE

        for (name in valid) {
            val rank = rankExplicitCover(name)
            if (rank != null) {
                if (rank < bestRank || (rank == bestRank && bestName != null && compareTieBreak(name, bestName) < 0)) {
                    bestRank = rank
                    bestName = name
                }
            }
        }
        if (bestName != null) return bestName

        if (valid.size == 1) return valid.first()

        // Multiple generic images: only pick if exactly one is not an obvious back/disc/inlay scan.
        val nonBack = valid.filterNot { isLikelyNonFrontScan(it) }
        return if (nonBack.size == 1) nonBack.first() else null
    }

    /**
     * If [relativeFolderPath] ends in a multi-disc subfolder (e.g. `.../CD1`, `.../DISC 01`,
     * `.../Disc 2`), returns its normalized parent folder path so tracks inside disc subfolders
     * can inherit the album folder's `cover.png` / `folder.jpg`. Returns null otherwise.
     */
    fun parentFolderIfDiscSubfolder(relativeFolderPath: String): String? {
        val normalized = PathNormalizer.normalizeRelativePath(relativeFolderPath)
        if (normalized.isEmpty() || isHiddenFolderPath(normalized)) return null
        val segments = normalized.split('/')
        if (segments.size < 2) return null
        val last = segments.last()
        return if (FolderAlbumGrouper.matchDiscFolderNumber(last) != null) {
            segments.dropLast(1).joinToString("/")
        } else {
            null
        }
    }

    private fun rankExplicitCover(fileName: String): Int? {
        val stem = fileName.trim().substringBeforeLast('.').lowercase(Locale.ROOT)
        return when {
            stem == "cover" -> 0
            stem == "folder" -> 1
            stem == "front" -> 2
            stem == "album" || stem == "albumart" || stem == "album_art" || stem == "albumartsmall" -> 3
            stem == "artwork" || stem == "jacket" -> 4
            stem.contains("cover") || stem.contains("front") -> 5
            else -> null
        }
    }

    private fun isLikelyNonFrontScan(fileName: String): Boolean {
        val stem = fileName.trim().substringBeforeLast('.').lowercase(Locale.ROOT)
        val tokens = stem.split(TOKEN_SPLIT_REGEX).filter { it.isNotEmpty() }
        return tokens.any { it in NON_FRONT_STEM_TOKENS }
    }

    private fun compareTieBreak(a: String, b: String): Int {
        val extOrderA = extensionPriority(a)
        val extOrderB = extensionPriority(b)
        if (extOrderA != extOrderB) return extOrderA.compareTo(extOrderB)
        return NaturalSort.compare(a, b)
    }

    private fun extensionPriority(fileName: String): Int =
        when (fileName.substringAfterLast('.').lowercase(Locale.ROOT)) {
            "jpg", "jpeg" -> 0
            "png" -> 1
            "webp" -> 2
            else -> 3
        }
}
