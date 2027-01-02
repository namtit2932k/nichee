package com.namnh.nichee.domain

import java.text.Normalizer

data class AlphabetSection(val letter: Char, val rowIndex: Int)

data class AlphabetIndex(val sections: List<AlphabetSection>) {
    val isNotEmpty: Boolean
        get() = sections.isNotEmpty()

    /**
     * Remaps a 1-column item-index [AlphabetIndex] to a multi-column grid in O(S) (<= 27 steps)
     * without re-scanning or re-normalizing the source list on the UI thread.
     */
    fun forColumns(columns: Int): AlphabetIndex {
        val safeCols = columns.coerceAtLeast(1)
        if (safeCols == 1 || sections.isEmpty()) return this
        return AlphabetIndex(
            sections.map { section ->
                AlphabetSection(letter = section.letter, rowIndex = section.rowIndex / safeCols)
            },
        )
    }

    /**
     * Resolves the active section letter for [visibleRowIndex] in O(log S) time.
     */
    fun letterForRow(visibleRowIndex: Int): Char? {
        if (sections.isEmpty()) return null
        var lo = 0
        var hi = sections.lastIndex
        var best = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (sections[mid].rowIndex <= visibleRowIndex) {
                best = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return sections[best].letter
    }
}

/**
 * Pure-Kotlin A-Z section index builder for long Library lists (`All tracks`, `Albums`, `Artists`).
 * Strips Unicode diacritics (including Vietnamese `Đ`/`đ`) and maps item indices to LazyColumn
 * row indices for both 1-column phone lists and multi-column tablet grids.
 */
object AlphabetIndexBuilder {

    const val MIN_ROWS_FOR_FAST_SCROLLER: Int = 20

    fun bucketChar(rawTitle: String): Char {
        val trimmed = rawTitle.trim()
        if (trimmed.isEmpty()) return '#'
        val first = trimmed[0]
        if (first == 'đ' || first == 'Đ') return 'D'
        if (first in 'A'..'Z') return first
        if (first in 'a'..'z') return (first.code - 32).toChar()
        val decomposed = Normalizer.normalize(first.toString(), Normalizer.Form.NFD)
        for (ch in decomposed) {
            if (ch in 'A'..'Z') return ch
            if (ch in 'a'..'z') return (ch.code - 32).toChar()
        }
        return '#'
    }

    /**
     * Builds an [AlphabetIndex] preserving display order (works for both A-Z and Z-A sorting).
     */
    fun build(titles: List<String>, columns: Int = 1): AlphabetIndex = build(titles, columns) { it }

    /**
     * Zero-allocation generic overload avoiding intermediate `items.map { it.title }` lists on 20k tracks.
     */
    inline fun <T> build(items: List<T>, columns: Int = 1, titleOf: (T) -> String): AlphabetIndex {
        if (items.isEmpty()) return AlphabetIndex(emptyList())
        val safeCols = columns.coerceAtLeast(1)
        val seen = HashSet<Char>(32)
        val sections = ArrayList<AlphabetSection>(27)
        for (i in items.indices) {
            val bucket = bucketChar(titleOf(items[i]))
            if (seen.add(bucket)) {
                sections.add(AlphabetSection(letter = bucket, rowIndex = i / safeCols))
            }
        }
        return AlphabetIndex(sections)
    }
}
