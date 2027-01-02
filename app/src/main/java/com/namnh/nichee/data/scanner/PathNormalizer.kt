package com.namnh.nichee.data.scanner

import java.util.Locale

object PathNormalizer {

    const val PRIMARY_VOLUME_NAME: String = "external_primary"

    /**
     * Normalizes a MediaStore storage volume identifier so primary shared storage collapses to `""`
     * (preserving 100% backward-compatible [stableKey]s for existing internal-storage libraries)
     * while removable volumes (e.g. external SD cards like `1234-5678`) keep a lowercase volume ID.
     */
    fun normalizeVolumeName(rawVolume: String?): String {
        val cleaned = rawVolume?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (cleaned.isEmpty() ||
            cleaned == PRIMARY_VOLUME_NAME ||
            cleaned == "primary" ||
            cleaned == "internal" ||
            cleaned == "emulated" ||
            cleaned == "self"
        ) {
            return ""
        }
        return cleaned.replace('\\', '/').trim('/')
    }

    /**
     * Extracts the normalized storage volume ID from a legacy MediaStore `DATA` path (API 24-28).
     * Returns `""` for primary internal storage (`/storage/emulated/0/...`, `/sdcard/...`) and
     * the lowercase volume UUID (e.g. `abcd-1234`) for removable SD cards (`/storage/ABCD-1234/...`).
     */
    fun extractLegacyVolumeId(rawDataPath: String?): String {
        if (rawDataPath.isNullOrBlank()) return ""
        val cleaned = rawDataPath.replace('\\', '/')
        for (prefix in STORAGE_PREFIXES) {
            if (cleaned.startsWith(prefix, ignoreCase = true)) {
                return ""
            }
        }
        val match = EXTERNAL_SD_VOLUME_REGEX.find(cleaned) ?: return ""
        return normalizeVolumeName(match.groupValues.getOrNull(1))
    }

    /**
     * Builds a deterministic, filesystem-stable track identity key independent of volatile MediaStore IDs.
     * Deliberately excludes file size so external tag or cover-art edits never orphan user overrides,
     * cached lyrics, playlists, favorites, or history.
     *
     * Primary shared storage keeps the bare `folder/file` key for full backward compatibility;
     * non-primary removable volumes are scoped with `vol:<id>://` to avoid SD-card collisions (S-03).
     */
    fun buildTrackStableKey(relativeFolderPath: String, fileName: String, volumeName: String = ""): String {
        val normFolder = normalizeRelativePath(relativeFolderPath)
        val cleanFile = fileName.trim().replace('\\', '/').trim('/')
        val combined = (if (normFolder.isEmpty()) cleanFile else "$normFolder/$cleanFile").lowercase(Locale.ROOT)
        val normVolume = normalizeVolumeName(volumeName)
        return if (normVolume.isEmpty()) combined else "vol:$normVolume://$combined"
    }

    /**
     * Builds a deterministic stable key for a virtual track sliced from a single-file album via CUE.
     */
    fun buildCueTrackStableKey(
        relativeFolderPath: String,
        fileName: String,
        cueTrackNumber: Int,
        volumeName: String = "",
    ): String {
        val base = buildTrackStableKey(relativeFolderPath, fileName, volumeName)
        val safeNum = cueTrackNumber.coerceIn(1, 999)
        return "$base#cue:%02d".format(Locale.ROOT, safeNum)
    }

    /**
     * Builds a deterministic negative Track.id for a virtual CUE track so it never collides
     * with positive Android MediaStore `_ID` values.
     */
    fun buildCueVirtualTrackId(sourceMediaId: Long, cueTrackNumber: Int): Long {
        val safeSource = sourceMediaId.coerceAtLeast(1L)
        val safeNum = cueTrackNumber.coerceIn(1, 999)
        return -(safeSource * 1_000L + safeNum)
    }

    private val SUPPORTED_EXTENSIONS = setOf(
        "flac", "mp3", "m4a", "mp4", "ogg", "oga", "opus", "wav", "aac", "alac", "wma",
    )

    private val STORAGE_PREFIXES = listOf(
        "/storage/emulated/0/",
        "/storage/emulated/legacy/",
        "/sdcard/",
        "/mnt/sdcard/",
    )

    private val EXTERNAL_SD_REGEX = Regex("^/storage/[^/]+/", RegexOption.IGNORE_CASE)
    private val EXTERNAL_SD_VOLUME_REGEX = Regex("^/storage/([^/]+)/", RegexOption.IGNORE_CASE)

    /**
     * Normalizes a relative directory path from MediaStore RELATIVE_PATH (API 29+).
     * Always returns forward-slash separated path without leading or trailing slashes.
     */
    fun normalizeRelativePath(rawRelativePath: String?): String {
        if (rawRelativePath.isNullOrBlank()) return ""
        if (isAlreadyNormalized(rawRelativePath)) return rawRelativePath
        return rawRelativePath
            .replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() && it != "." }
            .joinToString("/")
    }

    private fun isAlreadyNormalized(s: String): Boolean {
        val len = s.length
        if (len == 0 || s[0] == '/' || s[len - 1] == '/') return false
        var segStart = 0
        var segHasNonWhitespace = false
        for (i in 0 until len) {
            val c = s[i]
            if (c == '\\') return false
            if (c == '/') {
                val segLen = i - segStart
                if (segLen == 0 || !segHasNonWhitespace || (segLen == 1 && s[segStart] == '.')) return false
                segStart = i + 1
                segHasNonWhitespace = false
            } else if (!c.isWhitespace()) {
                segHasNonWhitespace = true
            }
        }
        val lastLen = len - segStart
        return lastLen > 0 && segHasNonWhitespace && !(lastLen == 1 && s[segStart] == '.')
    }

    /**
     * Extracts normalized relative folder path and file name from legacy MediaStore DATA column (API 24-28).
     */
    fun parseLegacyFilePath(rawDataPath: String?): Pair<String, String> {
        if (rawDataPath.isNullOrBlank()) return "" to ""
        var cleaned = rawDataPath.replace('\\', '/')
        for (prefix in STORAGE_PREFIXES) {
            if (cleaned.startsWith(prefix, ignoreCase = true)) {
                cleaned = cleaned.substring(prefix.length)
                break
            }
        }
        cleaned = EXTERNAL_SD_REGEX.replaceFirst(cleaned, "")
        cleaned = cleaned.trimStart('/')
        val lastSlash = cleaned.lastIndexOf('/')
        return if (lastSlash < 0) {
            "" to cleaned
        } else {
            normalizeRelativePath(cleaned.substring(0, lastSlash)) to cleaned.substring(lastSlash + 1)
        }
    }

    fun isSupportedAudioFile(fileName: String, mimeType: String?): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext in SUPPORTED_EXTENSIONS) return true
        val mime = mimeType?.lowercase().orEmpty()
        return mime.startsWith("audio/") && !mime.contains("midi") && !mime.contains("mpegurl")
    }

    fun formatLabel(fileName: String, mimeType: String?): String {
        val ext = fileName.substringAfterLast('.', "").uppercase()
        if (ext.isNotBlank() && ext.lowercase() in SUPPORTED_EXTENSIONS) {
            return if (ext == "OGA") "OGG" else ext
        }
        val mime = mimeType?.lowercase().orEmpty()
        return when {
            mime.contains("flac") -> "FLAC"
            mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
            mime.contains("opus") -> "OPUS"
            mime.contains("ogg") || mime.contains("vorbis") -> "OGG"
            mime.contains("mp4") || mime.contains("m4a") || mime.contains("aac") -> "M4A"
            mime.contains("wav") || mime.contains("x-wav") -> "WAV"
            else -> "AUDIO"
        }
    }

    fun isUnderRoot(folderPath: String, rootFolder: String): Boolean {
        val normFolder = normalizeRelativePath(folderPath)
        val normRoot = normalizeRelativePath(rootFolder)
        return isUnderNormalizedRoot(normFolder, normRoot)
    }

    /**
     * Fast check when both [normFolder] and [normRoot] are already normalized.
     */
    fun isUnderNormalizedRoot(normFolder: String, normRoot: String): Boolean {
        if (normRoot.isEmpty()) return true
        if (normFolder.length < normRoot.length) return false
        if (!normFolder.startsWith(normRoot, ignoreCase = true)) return false
        return normFolder.length == normRoot.length || normFolder[normRoot.length] == '/'
    }
}
