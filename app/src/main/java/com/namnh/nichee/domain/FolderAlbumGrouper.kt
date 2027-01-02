package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderNode
import com.namnh.nichee.core.model.FolderTreeContent
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.scanner.PathNormalizer

/**
 * Core folder-to-album grouper implementing all rules from PROJECT.md.
 * Pure Kotlin: no Android framework imports.
 */
object FolderAlbumGrouper {

    const val DEFAULT_LOOSE_TRACKS_LABEL = "Bài lẻ"

    // Matches CD1, CD 2, Disc 1, Disk2, LP1, Vinyl 1, Part 2, Vol. 1, etc.
    private val DISC_NUMBER_REGEX = Regex(
        pattern = "^(?:cd|disc|disk|lp|vinyl|tape|part|pt\\.?|vol\\.?|volume)[\\s._-]*0*(\\d+)(?:\\s*[-:–].*)?$",
        option = RegexOption.IGNORE_CASE,
    )

    // Matches "Side A", "Side B", "Disc A", "Part B", etc.
    private val DISC_LETTER_REGEX = Regex(
        pattern = "^(?:side|disc|disk|cd|part|lp)[\\s._-]*([a-h])(?:\\s*[-:–].*)?$",
        option = RegexOption.IGNORE_CASE,
    )

    // Matches parenthesized/bracketed or plain part numerals like "(One)", "(Two)", "(1)", "(II)", "One", "Two".
    private val WRAPPED_OR_WORD_DISC_REGEX = Regex(
        pattern = "^(?:[\\(\\[]\\s*)?" +
            "(one|two|three|four|five|six|seven|eight|i|ii|iii|iv|v|vi|vii|viii|\\d{1,2})" +
            "(?:\\s*[\\)\\]])?$",
        option = RegexOption.IGNORE_CASE,
    )

    // Matches generic part/side subfolder names so synthetic tags like "CD1" or "(One)" aren't used as album titles.
    private val GENERIC_PART_FOLDER_REGEX = Regex(
        pattern = "^(?:\\([^)]{1,16}\\)|(?:part|side|vol\\.?|disc|disk|cd|lp)[\\s._-]*[a-z0-9]+)$",
        option = RegexOption.IGNORE_CASE,
    )

    // Matches leading release-year prefix on folder names such as "2022 - Ants from up There",
    // "2000. Lift Yr.", or "1973 The Dark Side Of The Moon".
    // Requires non-empty remainder so albums literally named "1984" stay untouched.
    private val LEADING_YEAR_PREFIX_REGEX = Regex(
        pattern = "^(?:\\[|\\()?((?:19|20)\\d{2})(?:\\]|\\))?(?:\\s*[-–—.:]\\s*|\\s+)(.+)$",
    )

    fun groupAlbums(
        currentFolder: String,
        tracks: List<Track>,
        looseTracksLabel: String = DEFAULT_LOOSE_TRACKS_LABEL,
        overriddenTrackIds: Set<Long> = emptySet(),
    ): List<Album> {
        val normCurrent = normalizePath(currentFolder)
        val currentSegments = splitSegments(normCurrent)

        // Step 1: Collect tracks under currentFolder and fold CD1/Disc 2 subfolders into parent (Rule 5).
        // Memoize path normalization & disc-folder folding per unique relativeFolderPath (~14x faster on 10k tracks).
        val groupedEntries = LinkedHashMap<String, MutableList<TrackWithDisc>>()
        val relSegmentsByFolder = HashMap<String, List<String>>()
        val folderResolutionCache = HashMap<String, FolderAlbumResolution?>(256)

        for (track in tracks) {
            val resolved = folderResolutionCache.getOrPut(track.relativeFolderPath) {
                val trackFolder = PathNormalizer.normalizeRelativePath(track.relativeFolderPath)
                val trackSegments = splitSegments(trackFolder)
                if (!startsWithSegments(trackSegments, currentSegments)) {
                    null
                } else {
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
                    FolderAlbumResolution(albumFolderPath, relSegments, inferredDiscFromFolder)
                }
            } ?: continue

            val effectiveDisc = when {
                track.discNumber > 0 -> track.discNumber
                resolved.inferredDisc > 0 -> resolved.inferredDisc
                else -> 0
            }
            groupedEntries.getOrPut(resolved.albumFolderPath) { ArrayList() }
                .add(TrackWithDisc(track = track, effectiveDisc = effectiveDisc))
            relSegmentsByFolder.putIfAbsent(resolved.albumFolderPath, resolved.relSegments)
        }

        if (groupedEntries.isEmpty()) return emptyList()

        // Step 1b: Tag-aware sibling merge — if two or more sibling leaf folders under the same album parent
        // (relSegments.size >= 2, e.g. Album/Greatest Hits I & II or Artist/Album/SubA & SubB) share the exact same
        // non-blank ALBUM tag, fold them into the parent folder as one multi-part album so arbitrary disc names never split.
        mergeSameAlbumTagSiblings(currentSegments, groupedEntries, relSegmentsByFolder)

        // Track which top-level folders under currentFolder have child album folders (Rule 6 detection).
        val topFoldersWithChildAlbums = HashSet<String>()
        for (relSegments in relSegmentsByFolder.values) {
            if (relSegments.size >= 2) {
                topFoldersWithChildAlbums.add(relSegments[0].lowercase())
            }
        }

        // Step 2: Build Album models applying Rules 1, 2, 3, 4, 6, 7.
        data class SortableAlbum(val album: Album, val isRootLoose: Boolean)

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
                    // Rule 2 & 3: Level-1 subfolder is Artist (unless user explicitly overrode album artist);
                    // album folder name drives chronological sort while display title prefers ALBUM tag.
                    val hasArtistOverride = overriddenTrackIds.isNotEmpty() &&
                        sortedTracks.any { it.id in overriddenTrackIds }
                    artistName = if (hasArtistOverride) {
                        resolveDirectAlbumArtist(sortedTracks, fallbackFolderName = relSegments[0])
                    } else {
                        relSegments[0]
                    }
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
                        val uniformAlbum = uniformNonBlankTag(sortedTracks.map { it.album })
                            ?.takeUnless { it.equals(seg0, ignoreCase = true) }
                        artistName = seg0
                        albumTitle = uniformAlbum ?: looseTracksLabel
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
                    // If user edited them into a uniform album/artist, honor that display metadata.
                    val folderLeaf = currentSegments.lastOrNull().orEmpty()
                    val uniformAlbum = uniformNonBlankTag(sortedTracks.map { it.album })
                        ?.takeUnless { it.equals(folderLeaf, ignoreCase = true) }
                    val uniformArtist = uniformNonBlankTag(sortedTracks.map { it.albumArtist })
                        ?: uniformNonBlankTag(sortedTracks.map { it.artist })
                    artistName = uniformArtist ?: folderLeaf.ifBlank { looseTracksLabel }
                    albumTitle = uniformAlbum ?: looseTracksLabel
                    sortFolderName = looseTracksLabel
                    isLooseTracks = true
                }
            }

            val resolvedYear = if (isLooseTracks) {
                resolveAlbumYear(sortedTracks, "")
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
    fun buildFolderTree(currentFolder: String, tracks: List<Track>): FolderTreeContent {
        val normCurrent = normalizePath(currentFolder)
        val currentSegments = splitSegments(normCurrent)

        val directTracks = ArrayList<TrackWithDisc>()
        val childTrackBuckets = LinkedHashMap<String, MutableList<Track>>()
        val childDisplayName = HashMap<String, String>()
        val childAlbumFolders = HashMap<String, HashSet<String>>()
        val childDurations = HashMap<String, Long>()
        val folderTreeCache = HashMap<String, TreeFolderResolution?>(256)

        for (track in tracks) {
            val resolved = folderTreeCache.getOrPut(track.relativeFolderPath) {
                val trackSegments = splitSegments(PathNormalizer.normalizeRelativePath(track.relativeFolderPath))
                if (!startsWithSegments(trackSegments, currentSegments)) {
                    null
                } else {
                    val relSegments = trackSegments.drop(currentSegments.size)
                    if (relSegments.isEmpty()) {
                        TreeFolderResolution(isDirect = true, childName = "", childKey = "", foldedAlbumKey = "")
                    } else {
                        val childName = relSegments[0]
                        val folded = if (trackSegments.size > currentSegments.size + 1 &&
                            matchDiscFolderNumber(trackSegments.last()) != null
                        ) {
                            trackSegments.dropLast(1).joinToString("/").lowercase()
                        } else {
                            trackSegments.joinToString("/").lowercase()
                        }
                        TreeFolderResolution(
                            isDirect = false,
                            childName = childName,
                            childKey = childName.lowercase(),
                            foldedAlbumKey = folded,
                        )
                    }
                }
            } ?: continue

            if (resolved.isDirect) {
                directTracks.add(TrackWithDisc(track = track, effectiveDisc = track.discNumber))
            } else {
                childDisplayName.putIfAbsent(resolved.childKey, resolved.childName)
                childTrackBuckets.getOrPut(resolved.childKey) { ArrayList() }.add(track)
                childAlbumFolders.getOrPut(resolved.childKey) { HashSet() }.add(resolved.foldedAlbumKey)
                childDurations[resolved.childKey] = (childDurations[resolved.childKey] ?: 0L) + track.durationMs
            }
        }

        val subfolders = childTrackBuckets.entries.map { (key, bucket) ->
            val name = childDisplayName[key] ?: key
            val childPath = (currentSegments + name).joinToString("/")
            val coverTrack = bucket.firstOrNull()
            val coverKey = coverTrack?.takeIf { it.album.isNotBlank() }?.let {
                "${it.relativeFolderPath.lowercase(java.util.Locale.ROOT)}|${it.album.lowercase(java.util.Locale.ROOT)}"
            }
            FolderNode(
                path = childPath,
                name = name,
                trackCount = bucket.size,
                albumCount = childAlbumFolders[key]?.size ?: 0,
                totalDurationMs = childDurations[key] ?: 0L,
                coverTrackUri = coverTrack?.contentUri,
                coverCacheKey = coverKey,
            )
        }.sortedWith { a, b -> NaturalSort.compare(a.name, b.name) }

        return FolderTreeContent(
            folderPath = normCurrent,
            subfolders = subfolders,
            directTracks = sortAlbumTracks(directTracks),
        )
    }

    fun matchDiscFolderNumber(folderName: String): Int? {
        val trimmed = folderName.trim()
        if (trimmed.isEmpty()) return null

        DISC_NUMBER_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { num ->
            if (num in 1..99) return num
        }
        DISC_LETTER_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1)?.lowercase()?.firstOrNull()?.let { ch ->
            return (ch - 'a') + 1
        }
        WRAPPED_OR_WORD_DISC_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1)?.lowercase()?.let { token ->
            // Plain 4-digit years won't match (\d{1,2}); for plain 1-2 digits require wrapping () or [] so
            // an album literally named "21" isn't mistakenly folded unless wrapped like "(1)" or "[2]".
            val isPlainDigits = token.all { it.isDigit() }
            if (isPlainDigits && !(trimmed.startsWith("(") || trimmed.startsWith("["))) {
                return null
            }
            return parseDiscToken(token)
        }
        return null
    }

    private fun parseDiscToken(token: String): Int? = when (token) {
        "one", "i" -> 1
        "two", "ii" -> 2
        "three", "iii" -> 3
        "four", "iv" -> 4
        "five", "v" -> 5
        "six", "vi" -> 6
        "seven", "vii" -> 7
        "eight", "viii" -> 8
        else -> token.toIntOrNull()?.takeIf { it in 1..99 }
    }

    private fun mergeSameAlbumTagSiblings(
        currentSegments: List<String>,
        groupedEntries: LinkedHashMap<String, MutableList<TrackWithDisc>>,
        relSegmentsByFolder: HashMap<String, List<String>>,
    ) {
        val childrenByParent = LinkedHashMap<String, MutableList<String>>()
        for ((folderPath, relSegs) in relSegmentsByFolder) {
            if (relSegs.size >= 2) {
                val parentPath = (currentSegments + relSegs.dropLast(1)).joinToString("/")
                childrenByParent.getOrPut(parentPath) { ArrayList() }.add(folderPath)
            }
        }

        for ((parentPath, childPaths) in childrenByParent) {
            if (childPaths.size < 2) continue
            val sortedChildren = childPaths.sortedWith { a, b ->
                NaturalSort.compare(a.substringAfterLast('/'), b.substringAfterLast('/'))
            }
            val albumTags = sortedChildren.map { childPath ->
                val items = groupedEntries[childPath].orEmpty()
                val leafName = childPath.substringAfterLast('/')
                mostFrequentNonBlank(items.map { it.track.album })
                    ?.takeUnless { it.equals(leafName, ignoreCase = true) }
                    ?.lowercase()
            }
            val sharedTag = albumTags.firstOrNull()
            if (sharedTag != null && albumTags.all { it == sharedTag }) {
                val distinctArtists = sortedChildren.mapNotNull { childPath ->
                    val childTracks = groupedEntries[childPath].orEmpty().map { it.track }
                    (
                        mostFrequentNonBlank(childTracks.map { it.albumArtist })
                            ?: mostFrequentNonBlank(childTracks.map { it.artist })
                        )
                        ?.lowercase()
                }.toSet()
                // Never merge sibling folders belonging to different album artists sharing a generic album tag.
                if (distinctArtists.size > 1) continue

                val parentRel = relSegmentsByFolder[sortedChildren.first()]!!.dropLast(1)
                val mergedList = groupedEntries.getOrPut(parentPath) { ArrayList() }
                relSegmentsByFolder.putIfAbsent(parentPath, parentRel)

                sortedChildren.forEachIndexed { idx, childPath ->
                    val childItems = groupedEntries.remove(childPath).orEmpty()
                    relSegmentsByFolder.remove(childPath)
                    val syntheticDisc = idx + 1
                    for (item in childItems) {
                        val effectiveDisc = if (item.effectiveDisc > 0) item.effectiveDisc else syntheticDisc
                        mergedList.add(item.copy(effectiveDisc = effectiveDisc))
                    }
                }
            }
        }
    }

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

    private fun uniformNonBlankTag(values: List<String>): String? {
        if (values.isEmpty()) return null
        val first = values.first().trim()
        if (first.isEmpty()) return null
        return if (values.all { it.trim().equals(first, ignoreCase = true) }) first else null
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

    private fun normalizePath(path: String): String = PathNormalizer.normalizeRelativePath(path)

    private fun splitSegments(normalizedPath: String): List<String> =
        if (normalizedPath.isEmpty()) emptyList() else normalizedPath.split('/')

    private fun startsWithSegments(full: List<String>, prefix: List<String>): Boolean {
        if (full.size < prefix.size) return false
        for (i in prefix.indices) {
            if (!full[i].equals(prefix[i], ignoreCase = true)) return false
        }
        return true
    }

    private data class TrackWithDisc(val track: Track, val effectiveDisc: Int)

    private class FolderAlbumResolution(
        val albumFolderPath: String,
        val relSegments: List<String>,
        val inferredDisc: Int,
    )

    private class TreeFolderResolution(
        val isDirect: Boolean,
        val childName: String,
        val childKey: String,
        val foldedAlbumKey: String,
    )
}
