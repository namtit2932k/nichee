package com.namnh.nichee.domain

enum class LyricsSyncTier {
    WORD_SYNCED,
    LINE_SYNCED,
    PLAIN,
}

data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

data class LyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
)

data class LyricsDocument(
    val tier: LyricsSyncTier,
    val lines: List<LyricLine>,
    val source: String,
    val rawContent: String,
) {
    /**
     * Binary search for the active lyric line at [positionMs]. Returns -1 before the first line.
     */
    fun findActiveLineIndex(positionMs: Long): Int {
        if (tier == LyricsSyncTier.PLAIN || lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var ans = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].startMs <= positionMs) {
                ans = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return ans
    }

    /**
     * Returns the index of the active word inside [lineIndex] at [positionMs], or -1 if not word-synced.
     */
    fun findActiveWordIndex(lineIndex: Int, positionMs: Long): Int {
        val line = lines.getOrNull(lineIndex) ?: return -1
        if (line.words.isEmpty()) return -1
        var active = -1
        for (i in line.words.indices) {
            if (line.words[i].startMs <= positionMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }
}

/**
 * Pure-Kotlin 3-tier lyrics parser supporting:
 * 1. NetEase YRC word-level karaoke format: `[lineStart,lineDur](wordStart,wordDur,0)word...`
 * 2. Enhanced LRC (ELRC) word-level format: `[mm:ss.xx]<mm:ss.xx>word <mm:ss.xx>word`
 * 3. Standard LRC line-level format: `[mm:ss.xx]line text` (including multi-timestamp lines)
 * 4. Plain unsynced lyrics text fallback.
 */
object LyricsParser {

    private val LEADING_TRACK_NUMBER_REGEX = Regex("^\\d{1,3}\\s*[-._]\\s*")
    private val TRAILING_EDITION_DASH_REGEX = Regex(
        "\\s+-\\s+.*(?:remaster|remix|mix|edit|version|deluxe|live).*$",
        RegexOption.IGNORE_CASE,
    )
    private val WHITESPACE_COLLAPSE_REGEX = Regex("\\s+")

    // NetEase YRC line: [12340,3450](12340,210,0)Why (12550,180,0)am ...
    private val YRC_LINE_REGEX = Regex("^\\[(\\d+),(\\d+)\\](.+)$")
    private val YRC_WORD_REGEX = Regex("\\((\\d+),(\\d+),\\d+\\)([^\\(]*)")

    // Standard / Enhanced LRC timestamp: [mm:ss.xx] or [mm:ss.xxx] or [mm:ss]
    private val LRC_TAG_REGEX = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]")
    private val ELRC_WORD_TAG_REGEX = Regex("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>")
    private val LRC_META_TAG_REGEX = Regex("^\\[(ar|ti|al|by|length|offset|re|ve|id):.*\\]$", RegexOption.IGNORE_CASE)

    // Strips common FLAC / audiophile edition suffixes when fuzzy-matching lyrics online.
    private val EDITION_SUFFIX_REGEX = Regex(
        pattern = "\\s*[\\(\\[](?:[^\\)\\]]*(?:remaster|remix|deluxe|bonus|anniversary|mono|stereo|live|edit|version|mix|demo|acoustic|feat\\.?|ft\\.?|steven wilson)[^\\)\\]]*)[\\)\\]]",
        option = RegexOption.IGNORE_CASE,
    )

    fun parse(rawContent: String, source: String): LyricsDocument? {
        val cleaned = rawContent.trim()
        if (cleaned.isEmpty()) return null

        // 1. Try NetEase YRC (word-synced)
        parseYrc(cleaned, source)?.let { return it }

        // 2. Try Enhanced LRC or Standard LRC
        parseLrc(cleaned, source)?.let { return it }

        // 3. Plain text fallback
        val plainLines = cleaned.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("{") }
        if (plainLines.isEmpty()) return null
        return LyricsDocument(
            tier = LyricsSyncTier.PLAIN,
            lines = plainLines.map { LyricLine(startMs = 0L, endMs = 0L, text = it) },
            source = source,
            rawContent = cleaned,
        )
    }

    fun cleanTrackTitleForSearch(rawTitle: String): String {
        var result = rawTitle.trim()
        // Strip leading track number if title fell back to filename ("04 - Think of Me")
        result = LEADING_TRACK_NUMBER_REGEX.replace(result, "")
        result = EDITION_SUFFIX_REGEX.replace(result, "")
        // Also strip trailing " - 2015 Remaster" style suffix
        result = TRAILING_EDITION_DASH_REGEX.replace(result, "")
        return WHITESPACE_COLLAPSE_REGEX.replace(result, " ").trim().ifBlank { rawTitle.trim() }
    }

    private fun parseYrc(content: String, source: String): LyricsDocument? {
        val parsedLines = ArrayList<LyricLine>()
        for (rawLine in content.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("{")) continue
            val match = YRC_LINE_REGEX.matchEntire(line) ?: continue
            val lineStart = match.groupValues[1].toLongOrNull() ?: continue
            val lineDur = match.groupValues[2].toLongOrNull() ?: 0L
            val body = match.groupValues[3]

            val words = ArrayList<LyricWord>()
            for (wordMatch in YRC_WORD_REGEX.findAll(body)) {
                val wStart = wordMatch.groupValues[1].toLongOrNull() ?: continue
                val wDur = wordMatch.groupValues[2].toLongOrNull() ?: 0L
                val wText = wordMatch.groupValues[3]
                if (wText.isNotEmpty()) {
                    words.add(LyricWord(startMs = wStart, endMs = wStart + wDur, text = wText))
                }
            }
            if (words.isNotEmpty()) {
                val fullText = words.joinToString("") { it.text }.trim()
                if (fullText.isNotEmpty()) {
                    parsedLines.add(
                        LyricLine(
                            startMs = lineStart,
                            endMs = lineStart + lineDur,
                            text = fullText,
                            words = words,
                        ),
                    )
                }
            }
        }
        if (parsedLines.isEmpty()) return null
        parsedLines.sortBy { it.startMs }
        return LyricsDocument(
            tier = LyricsSyncTier.WORD_SYNCED,
            lines = parsedLines,
            source = source,
            rawContent = content,
        )
    }

    private fun parseLrc(content: String, source: String): LyricsDocument? {
        val entries = ArrayList<LyricLine>()
        var hasWordTimestamps = false

        for (rawLine in content.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty() || LRC_META_TAG_REGEX.matches(line)) continue

            val tagMatches = LRC_TAG_REGEX.findAll(line).toList()
            if (tagMatches.isEmpty()) continue

            val body = LRC_TAG_REGEX.replace(line, "").trim()
            if (body.isEmpty()) continue

            val elrcMatches = ELRC_WORD_TAG_REGEX.findAll(body).toList()
            if (elrcMatches.isNotEmpty()) {
                hasWordTimestamps = true
                val lineStart = parseTimestampMs(tagMatches.first())
                val words = buildElrcWords(body, elrcMatches, lineStart)
                val cleanText = words.joinToString("") { it.text }.trim()
                if (cleanText.isNotEmpty()) {
                    entries.add(
                        LyricLine(
                            startMs = lineStart,
                            endMs = words.lastOrNull()?.endMs ?: lineStart,
                            text = cleanText,
                            words = words,
                        ),
                    )
                }
            } else {
                for (tag in tagMatches) {
                    val startMs = parseTimestampMs(tag)
                    entries.add(LyricLine(startMs = startMs, endMs = startMs, text = body))
                }
            }
        }

        if (entries.isEmpty()) return null
        entries.sortBy { it.startMs }

        // Fill endMs from next line's startMs so UI progress calculations are accurate.
        val finalized = entries.mapIndexed { idx, line ->
            val nextStart = entries.getOrNull(idx + 1)?.startMs ?: (line.startMs + 5_000L)
            val resolvedEnd = if (line.endMs > line.startMs) line.endMs else nextStart
            val resolvedWords = if (line.words.isNotEmpty()) {
                line.words.mapIndexed { wIdx, w ->
                    val nextWordStart = line.words.getOrNull(wIdx + 1)?.startMs ?: resolvedEnd
                    if (w.endMs > w.startMs) w else w.copy(endMs = nextWordStart.coerceAtLeast(w.startMs + 100L))
                }
            } else {
                emptyList()
            }
            line.copy(endMs = resolvedEnd, words = resolvedWords)
        }

        return LyricsDocument(
            tier = if (hasWordTimestamps) LyricsSyncTier.WORD_SYNCED else LyricsSyncTier.LINE_SYNCED,
            lines = finalized,
            source = source,
            rawContent = content,
        )
    }

    private fun buildElrcWords(
        body: String,
        matches: List<MatchResult>,
        lineStartMs: Long,
    ): List<LyricWord> {
        val words = ArrayList<LyricWord>(matches.size + 1)
        val firstMatch = matches.first()
        if (firstMatch.range.first > 0) {
            val prefix = body.substring(0, firstMatch.range.first)
            if (prefix.isNotEmpty()) {
                val firstTagStart = parseTimestampMs(firstMatch)
                words.add(
                    LyricWord(
                        startMs = lineStartMs,
                        endMs = firstTagStart.coerceAtLeast(lineStartMs),
                        text = prefix,
                    ),
                )
            }
        }
        for (i in matches.indices) {
            val m = matches[i]
            val startMs = parseTimestampMs(m)
            val textStart = m.range.last + 1
            val textEnd = if (i + 1 < matches.size) matches[i + 1].range.first else body.length
            val chunk = body.substring(textStart, textEnd)
            if (chunk.isNotEmpty()) {
                words.add(LyricWord(startMs = startMs, endMs = startMs, text = chunk))
            }
        }
        return words
    }

    private fun parseTimestampMs(match: MatchResult): Long {
        val min = match.groupValues[1].toLongOrNull() ?: 0L
        val sec = match.groupValues[2].toLongOrNull() ?: 0L
        val fracRaw = match.groupValues[3]
        val millis = when (fracRaw.length) {
            0 -> 0L
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            else -> fracRaw.take(3).toLongOrNull() ?: 0L
        }
        return min * 60_000L + sec * 1_000L + millis
    }
}
