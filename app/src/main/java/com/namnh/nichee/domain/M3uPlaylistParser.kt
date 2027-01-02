package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.scanner.PathNormalizer
import java.net.URLDecoder
import java.util.Locale

data class M3uEntry(val rawPath: String, val extInfTitle: String? = null) {
    val displayLabel: String
        get() = extInfTitle?.takeIf { it.isNotBlank() }
            ?: rawPath.replace('\\', '/').substringAfterLast('/').ifBlank { rawPath }
}

data class M3uMatchResult(val matchedTracks: List<Track>, val missingEntries: List<M3uEntry>)

/**
 * Pure-Kotlin read-only parser and library matcher for `.m3u` / `.m3u8` playlists.
 * Matches both relative paths (relative to the music root folder) and absolute PC/Android paths
 * sharing the same folder/file hierarchy, and explicitly reports every unresolved entry.
 */
object M3uPlaylistParser {

    private val WINDOWS_DRIVE_REGEX = Regex("^[a-zA-Z]:/")
    private val ANDROID_STORAGE_REGEX =
        Regex("^/(?:storage/emulated/(?:0|legacy)|storage/[^/]+|sdcard|mnt/sdcard)/", RegexOption.IGNORE_CASE)

    fun parse(content: String): List<M3uEntry> {
        val cleaned = content.removePrefix("\uFEFF")
        val entries = ArrayList<M3uEntry>()
        var pendingExtInfTitle: String? = null

        for (rawLine in cleaned.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("#")) {
                if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                    val commaIdx = line.indexOf(',')
                    pendingExtInfTitle = if (commaIdx >= 0 && commaIdx < line.lastIndex) {
                        line.substring(commaIdx + 1).trim().takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                }
                continue
            }
            entries.add(M3uEntry(rawPath = line, extInfTitle = pendingExtInfTitle))
            pendingExtInfTitle = null
        }
        return entries
    }

    fun matchEntries(entries: List<M3uEntry>, tracks: List<Track>, rootFolder: String = "Music"): M3uMatchResult {
        if (entries.isEmpty()) return M3uMatchResult(emptyList(), emptyList())

        val normRoot = PathNormalizer.normalizeRelativePath(rootFolder).lowercase(Locale.ROOT)
        val byStableKey = HashMap<String, Track>(tracks.size)
        val byRelativeUnderRoot = HashMap<String, Track>(tracks.size)
        val tracksByFileName = HashMap<String, MutableList<Track>>(tracks.size)

        for (track in tracks) {
            val key = track.stableKey
            val relKey = key.substringAfter("://", key)
            byStableKey.putIfAbsent(key, track)
            if (relKey != key) {
                byStableKey.putIfAbsent(relKey, track)
            }
            if (normRoot.isNotEmpty() && relKey.startsWith("$normRoot/")) {
                byRelativeUnderRoot.putIfAbsent(relKey.removePrefix("$normRoot/"), track)
            }
            val fileKey = track.fileName.trim().lowercase(Locale.ROOT)
            if (fileKey.isNotEmpty()) {
                tracksByFileName.getOrPut(fileKey) { ArrayList(2) }.add(track)
            }
        }

        val matched = ArrayList<Track>(entries.size)
        val missing = ArrayList<M3uEntry>()

        for (entry in entries) {
            val resolved = resolveEntry(
                rawPath = entry.rawPath,
                normRoot = normRoot,
                byStableKey = byStableKey,
                byRelativeUnderRoot = byRelativeUnderRoot,
                tracksByFileName = tracksByFileName,
            )
            if (resolved != null) {
                matched.add(resolved)
            } else {
                missing.add(entry)
            }
        }
        return M3uMatchResult(matchedTracks = matched, missingEntries = missing)
    }

    private fun resolveEntry(
        rawPath: String,
        normRoot: String,
        byStableKey: Map<String, Track>,
        byRelativeUnderRoot: Map<String, Track>,
        tracksByFileName: Map<String, List<Track>>,
    ): Track? {
        val candidate = normalizeEntryPath(rawPath)
        if (candidate.isEmpty()) return null

        // 1. Exact stableKey match (e.g. "music/classic/queen/01.flac" or stripped "/sdcard/Music/...")
        byStableKey[candidate]?.let { return it }

        // 2. Relative to configured music root folder (e.g. "classic/queen/01.flac" under "music")
        byRelativeUnderRoot[candidate]?.let { return it }
        if (normRoot.isNotEmpty()) {
            byStableKey["$normRoot/$candidate"]?.let { return it }
        }

        // 3. Absolute path from PC/other storage ending with "/<stableKey>" or "/<relativeUnderRoot>"
        //    (e.g. "users/me/audio/music/classic/queen/01.flac" -> matches "music/classic/queen/01.flac")
        val fileName = candidate.substringAfterLast('/')
        val sameFileCandidates = tracksByFileName[fileName].orEmpty()
        if (sameFileCandidates.isEmpty()) return null

        // Only match by suffix when path hierarchy matches the library track's relative path;
        // never blindly match an unrelated folder that happens to share the same filename.
        val exactHierarchyMatches = sameFileCandidates.filter { track ->
            val relKey = track.stableKey.substringAfter("://", track.stableKey)
            val relUnderRoot = if (normRoot.isNotEmpty() && relKey.startsWith("$normRoot/")) {
                relKey.removePrefix("$normRoot/")
            } else {
                relKey
            }
            candidate.endsWith("/$relKey") ||
                candidate.endsWith("/$relUnderRoot") ||
                (candidate.contains('/') && relKey.endsWith("/$candidate"))
        }
        return exactHierarchyMatches.singleOrNull()
            ?: exactHierarchyMatches.maxByOrNull { it.stableKey.length }
    }

    internal fun normalizeEntryPath(rawPath: String): String {
        var s = rawPath.trim().replace('\\', '/')
        if (s.startsWith("file://", ignoreCase = true)) {
            s = s.substring(7)
            s = runCatching { URLDecoder.decode(s.replace("+", "%2B"), "UTF-8") }.getOrDefault(s)
        }
        s = ANDROID_STORAGE_REGEX.replaceFirst(s, "")
        s = WINDOWS_DRIVE_REGEX.replaceFirst(s, "")
        // Collapse leading "./" and "../" segments cleanly while normalizing slashes.
        val segments = ArrayList<String>()
        for (part in s.split('/')) {
            when {
                part.isEmpty() || part == "." -> continue
                part == ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                else -> segments.add(part)
            }
        }
        return segments.joinToString("/").lowercase(Locale.ROOT)
    }
}
