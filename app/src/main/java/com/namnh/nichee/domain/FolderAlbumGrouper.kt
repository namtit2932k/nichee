package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderNode
import com.namnh.nichee.core.model.FolderTreeContent
import com.namnh.nichee.core.model.Track

/**
 * Core folder-to-album grouper implementing all rules from PROJECT.md.
 * Pure Kotlin: no Android framework imports.
 */
object FolderAlbumGrouper {

    const val DEFAULT_LOOSE_TRACKS_LABEL = "Bài lẻ"

    // Matches CD1, CD 2, Disc 1, Disk2, Disc 01 - Bonus, etc.
    private val DISC_FOLDER_REGEX = Regex(
        pattern = "^(?:cd|disc|disk)[\\s._-]*0*(\\d+)(?:\\s*[-:–].*)?$",
        option = RegexOption.IGNORE_CASE,
    )

    // Matches generic part/side subfolder names like "(One)", "(Two)", "Side A", "Part 1"
    // so they keep their parent album folder name instead of displaying only "(One)".
    private val GENERIC_PART_FOLDER_REGEX = Regex(
        pattern = "^(?:\\([^)]{1,16}\\)|(?:part|side|vol\\.?)[\\s._-]*[a-z0-9]+)$",
        option = RegexOption.IGNORE_CASE,
    )

    // Matches leading release-year prefix on folder names such as "2022 - Ants from up There" or "2000. Lift Yr.".
    // Requires a separator and non-empty remainder so albums literally named "1984" stay untouched.
    private val LEADING_YEAR_PREFIX_REGEX = Regex(
        pattern = "^(?:\\[|\\()?((?:19|20)\\d{2})(?:\\]|\\))?\\s*(?:[-–—.:]\\s*|\\s+[-–—]\\s+)(.+)$",
    )

    fun groupAlbums(
        currentFolder: String,
        tracks: List<Track>,
        looseTracksLabel: String = DEFAULT_LOOSE_TRACKS_LABEL,
    ): List<Album> {
        val normCurrent = normalizePath(currentFolder)
        val currentSegments = splitSegments(normCurrent)

        // Step 1: Collect tracks under currentFolder and fold CD1/Disc 2 subfolders into parent (Rule 5).
        val groupedEntries = LinkedHashMap<String, MutableList<TrackWithDisc>>()
        val relSegmentsByFolder = HashMap<String, List<String>>()

        for (track in tracks) {
            val trackFolder = normalizePath(track.relativeFolderPath)
            val trackSegments = splitSegments(trackFolder)
            if (!startsWithSegments(trackSegments, currentSegments)) continue

            var relSegments = trackSegments.drop(currentSegments.size)
            var inferredDiscFromFolder = 0
            if (relSegments.size >= 2) {
                val discMatch = matchDiscFolderNumber(relSegments.last())
                if (discMatch != null) {
                    inferredDiscFromFolder = discMatch
                    relSegments = relSegments.dropLast(1)
                }
            } else if (relSegments.size == 1 && currentSegments.isNotEmpty()) {
                val discMatch = matchDiscFolderNumber(relSegments.last())
                if (discMatch != null) {
                    inferredDiscFromFolder = discMatch
                    relSegments = emptyList()
                }
            }

            val albumFolderPath = (currentSegments + relSegments).joinToString("/")
            val effectiveDisc = when {
                track.discNumber > 0 -> track.discNumber
                inferredDiscFromFolder > 0 -> inferredDiscFromFolder
                else -> 0
            }
            groupedEntries.getOrPut(albumFolderPath) { ArrayList() }
                .add(TrackWithDisc(track = track, effectiveDisc = effectiveDisc))
            relSegmentsByFolder.putIfAbsent(albumFolderPath, relSegments)
        }

        if (groupedEntries.isEmpty()) return emptyList()

        // Track which top-level folders under currentFolder have child album folders (Rule 6 detection).
        val topFoldersWithChildAlbums = HashSet<String>()
        for (relSegments in relSegmentsByFolder.values) {
            if (relSegments.size >= 2) {
                topFoldersWithChildAlbums.add(relSegments[0].lowercase())
            }
        }

        // Step 2: Build Album models applying Rules 1, 2, 3, 4, 6, 7.
        data class SortableAlbum(
            val album: Album,
            val isRootLoose: Boolean,
        )

        val result = ArrayList<SortableAlbum>(groupedEntries.size)
        for ((folderPath, items) in groupedEntries) {
            val relSegments = relSegmentsByFolder[folderPath].orEmpty()
            val sortedTracks = sortAlbumTracks(items)
            val isRootLoose = relSegments.isEmpty()

            val artistName: String
            val albumTitle: String
            val sortFolderName: String
            val isLooseTracks: Boolean

            when {
                relSegments.size >= 2 -> {
                    // Rule 2 & 3: Level-1 subfolder is Artist; album folder name drives chronological sort,
                    // while display title prefers the clean ALBUM tag (or year-prefix-stripped folder name).
                    artistName = relSegments[0]
                    val leaf = relSegments.last()
                    val isGenericPart = relSegments.size >= 3 && GENERIC_PART_FOLDER_REGEX.matches(leaf.trim())
                    val parentFolderName = if (isGenericPart) relSegments[relSegments.lastIndex - 1] else null
                    albumTitle = resolveAlbumDisplayTitle(
                        tracks = sortedTracks,
                        leafFolderName = leaf,
                        parentFolderName = parentFolderName,
                    )
                    sortFolderName = relSegments.drop(1).joinToString("/")
                    isLooseTracks = false
                }
                relSegments.size == 1 -> {
                    val seg0 = relSegments[0]
                    if (seg0.lowercase() in topFoldersWithChildAlbums) {
                        // Rule 6: Loose tracks directly inside an artist folder that also contains album folders.
                        artistName = seg0
                        albumTitle = looseTracksLabel
                        sortFolderName = looseTracksLabel
                        isLooseTracks = true
                    } else {
                        // Rule 4: Album directly under currentFolder -> albumArtist, then artist, then folder name.
                        albumTitle = resolveAlbumDisplayTitle(
                            tracks = sortedTracks,
                            leafFolderName = seg0,
                            parentFolderName = null,
                        )
                        artistName = resolveDirectAlbumArtist(sortedTracks, fallbackFolderName = seg0)
                        sortFolderName = seg0
                        isLooseTracks = false
                    }
                }
                else -> {
                    // Loose files directly inside currentFolder itself.
                    artistName = currentSegments.lastOrNull().orEmpty().ifBlank { looseTracksLabel }
                    albumTitle = looseTracksLabel
                    sortFolderName = looseTracksLabel
                    isLooseTracks = true
                }
            }

            val resolvedYear = if (isLooseTracks) {
                0
            } else {
                resolveAlbumYear(sortedTracks, sortFolderName)
            }

            result.add(
                SortableAlbum(
                    album = Album(
                        id = if (isLooseTracks) "$folderPath#loose" else folderPath,
                        title = albumTitle,
                        artistName = artistName,
                        folderPath = folderPath,
                        sortFolderName = sortFolderName,
                        tracks = sortedTracks,
                        isLooseTracks = isLooseTracks,
                        year = resolvedYear,
                    ),
                    isRootLoose = isRootLoose,
                ),
            )
        }

        // Step 3: Sort by Artist (natural, case-insensitive), loose last per artist, then album folder name.
        result.sortWith(
            Comparator { a, b ->
                val rootLooseCmp = a.isRootLoose.compareTo(b.isRootLoose)
                if (rootLooseCmp != 0) return@Comparator rootLooseCmp

                val artistCmp = NaturalSort.compare(a.album.artistName, b.album.artistName)
                if (artistCmp != 0) return@Comparator artistCmp

                val looseCmp = a.album.isLooseTracks.compareTo(b.album.isLooseTracks)
                if (looseCmp != 0) return@Comparator looseCmp

                NaturalSort.compare(a.album.sortFolderName, b.album.sortFolderName)
            },
        )

        return result.map { it.album }
    }

    /**
     * Builds direct subfolders and direct files for Tree mode (and the Music/ root screen).
     */
    fun buildFolderTree(
        currentFolder: String,
        tracks: List<Track>,
    ): FolderTreeContent {
        val normCurrent = normalizePath(currentFolder)
        val currentSegments = splitSegments(normCurrent)

        val directTracks = ArrayList<TrackWithDisc>()
        val childTrackBuckets = LinkedHashMap<String, MutableList<Track>>()
        val childDisplayName = HashMap<String, String>()

        for (track in tracks) {
            val trackSegments = splitSegments(normalizePath(track.relativeFolderPath))
            if (!startsWithSegments(trackSegments, currentSegments)) continue

            val relSegments = trackSegments.drop(currentSegments.size)
            if (relSegments.isEmpty()) {
                directTracks.add(TrackWithDisc(track = track, effectiveDisc = track.discNumber))
            } else {
                val childName = relSegments[0]
                val childKey = childName.lowercase()
                childDisplayName.putIfAbsent(childKey, childName)
                childTrackBuckets.getOrPut(childKey) { ArrayList() }.add(track)
            }
        }

        val subfolders = childTrackBuckets.entries.map { (key, bucket) ->
            val name = childDisplayName[key] ?: key
            val childPath = (currentSegments + name).joinToString("/")
            val albumFolders = HashSet<String>()
            var totalDuration = 0L
            for (t in bucket) {
                totalDuration += t.durationMs
                val segs = splitSegments(normalizePath(t.relativeFolderPath))
                val folded = if (segs.size > currentSegments.size + 1 && matchDiscFolderNumber(segs.last()) != null) {
                    segs.dropLast(1).joinToString("/").lowercase()
                } else {
                    segs.joinToString("/").lowercase()
                }
                albumFolders.add(folded)
            }
            FolderNode(
                path = childPath,
                name = name,
                trackCount = bucket.size,
                albumCount = albumFolders.size,
                totalDurationMs = totalDuration,
                coverTrackUri = bucket.firstOrNull()?.contentUri,
            )
        }.sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }

        return FolderTreeContent(
            folderPath = normCurrent,
            subfolders = subfolders,
            directTracks = sortAlbumTracks(directTracks),
        )
    }

    fun matchDiscFolderNumber(folderName: String): Int? =
        DISC_FOLDER_REGEX.matchEntire(folderName.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()

    /**
     * Rule 7: Sort tracks inside an album by disc, track number; missing tag falls back to filename.
     */
    fun sortTracks(tracks: List<Track>): List<Track> =
        sortAlbumTracks(tracks.map { TrackWithDisc(it, it.discNumber) })

    private fun sortAlbumTracks(items: List<TrackWithDisc>): List<Track> {
        val hasAnyDisc = items.any { it.effectiveDisc > 0 }
        return items.sortedWith(
            Comparator { a, b ->
                if (hasAnyDisc) {
                    val discA = if (a.effectiveDisc > 0) a.effectiveDisc else Int.MAX_VALUE
                    val discB = if (b.effectiveDisc > 0) b.effectiveDisc else Int.MAX_VALUE
                    val discCmp = discA.compareTo(discB)
                    if (discCmp != 0) return@Comparator discCmp
                }
                val hasTrackA = a.track.trackNumber > 0
                val hasTrackB = b.track.trackNumber > 0
                if (hasTrackA && hasTrackB) {
                    val trackCmp = a.track.trackNumber.compareTo(b.track.trackNumber)
                    if (trackCmp != 0) return@Comparator trackCmp
                } else if (hasTrackA != hasTrackB) {
                    return@Comparator if (hasTrackA) -1 else 1
                }
                val fileCmp = NaturalSort.compare(a.track.fileName, b.track.fileName)
                if (fileCmp != 0) return@Comparator fileCmp
                a.track.id.compareTo(b.track.id)
            },
        ).map { it.track }
    }

    fun stripLeadingYearPrefix(name: String): String {
        val trimmed = name.trim()
        val match = LEADING_YEAR_PREFIX_REGEX.matchEntire(trimmed) ?: return trimmed
        val remainder = match.groupValues[2].trim()
        return remainder.ifBlank { trimmed }
    }

    private fun extractLeadingYear(pathOrName: String): Int {
        val firstSegment = pathOrName.substringBefore('/').trim()
        val match = LEADING_YEAR_PREFIX_REGEX.matchEntire(firstSegment) ?: return 0
        return match.groupValues[1].toIntOrNull() ?: 0
    }

    private fun resolveAlbumDisplayTitle(
        tracks: List<Track>,
        leafFolderName: String,
        parentFolderName: String?,
    ): String {
        val rawTagAlbum = mostFrequentNonBlank(tracks.map { it.album })
        // Ignore synthetic disc/part names (e.g. MediaStore setting ALBUM="CD1" for untagged files in CD1/).
        val tagAlbum = rawTagAlbum?.takeUnless {
            matchDiscFolderNumber(it) != null || GENERIC_PART_FOLDER_REGEX.matches(it.trim())
        }
        val fallbackBase = if (parentFolderName != null) {
            stripLeadingYearPrefix(parentFolderName)
        } else {
            stripLeadingYearPrefix(leafFolderName)
        }

        if (parentFolderName != null) {
            val base = when {
                tagAlbum == null -> fallbackBase
                tagAlbum.equals(leafFolderName, ignoreCase = true) -> fallbackBase
                tagAlbum.equals(parentFolderName, ignoreCase = true) -> stripLeadingYearPrefix(tagAlbum)
                else -> tagAlbum
            }
            return if (base.contains(leafFolderName, ignoreCase = true)) {
                base
            } else {
                "$base / $leafFolderName"
            }
        }

        return when {
            tagAlbum == null -> fallbackBase
            tagAlbum.equals(leafFolderName, ignoreCase = true) -> stripLeadingYearPrefix(tagAlbum)
            else -> tagAlbum
        }
    }

    private fun resolveAlbumYear(tracks: List<Track>, sortFolderName: String): Int {
        val counts = LinkedHashMap<Int, Int>()
        for (t in tracks) {
            if (t.year in 1900..2099) {
                counts[t.year] = (counts[t.year] ?: 0) + 1
            }
        }
        val tagYear = counts.maxByOrNull { it.value }?.key ?: 0
        return if (tagYear > 0) tagYear else extractLeadingYear(sortFolderName)
    }

    private fun resolveDirectAlbumArtist(tracks: List<Track>, fallbackFolderName: String): String {
        val albumArtist = mostFrequentNonBlank(tracks.map { it.albumArtist })
        if (albumArtist != null) return albumArtist
        val artist = mostFrequentNonBlank(tracks.map { it.artist })
        if (artist != null) return artist
        return fallbackFolderName
    }

    private fun mostFrequentNonBlank(values: List<String>): String? {
        val counts = LinkedHashMap<String, Int>()
        val original = HashMap<String, String>()
        for (raw in values) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            val key = trimmed.lowercase()
            original.putIfAbsent(key, trimmed)
            counts[key] = (counts[key] ?: 0) + 1
        }
        val winner = counts.maxByOrNull { it.value }?.key ?: return null
        return original[winner]
    }

    private fun normalizePath(path: String): String =
        path.replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() && it != "." }
            .joinToString("/")

    private fun splitSegments(normalizedPath: String): List<String> =
        if (normalizedPath.isEmpty()) emptyList() else normalizedPath.split('/')

    private fun startsWithSegments(full: List<String>, prefix: List<String>): Boolean {
        if (full.size < prefix.size) return false
        for (i in prefix.indices) {
            if (!full[i].equals(prefix[i], ignoreCase = true)) return false
        }
        return true
    }

    private data class TrackWithDisc(
        val track: Track,
        val effectiveDisc: Int,
    )
}
