package com.namnh.nichee.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlphabetIndexBuilderTest {

    @Test
    fun `bucketChar normalizes Vietnamese, Latin diacritics, case, digits, and non-Latin scripts`() {
        assertEquals('A', AlphabetIndexBuilder.bucketChar("Ants from up There"))
        assertEquals('A', AlphabetIndexBuilder.bucketChar("Ánh Trăng"))
        assertEquals('D', AlphabetIndexBuilder.bucketChar("Đen Vâu"))
        assertEquals('D', AlphabetIndexBuilder.bucketChar("đêm nay"))
        assertEquals('E', AlphabetIndexBuilder.bucketChar("Édith Piaf"))
        assertEquals('O', AlphabetIndexBuilder.bucketChar("Ở Đây"))
        assertEquals('#', AlphabetIndexBuilder.bucketChar("1989"))
        assertEquals('#', AlphabetIndexBuilder.bucketChar("坂本龍一"))
        assertEquals('#', AlphabetIndexBuilder.bucketChar("   "))
    }

    @Test
    fun `build maps item indices to grid row indices and resolves visible letter via binary search`() {
        val titles = listOf(
            "10000 Days",
            "Abbey Road",
            "Animals",
            "Atom Heart Mother",
            "Blackstar",
            "Concorde",
            "Đêm Mưa",
            "Ziggy Stardust",
        )
        // 1-column phone list
        val singleCol = AlphabetIndexBuilder.build(titles, columns = 1)
        assertEquals(
            listOf(
                AlphabetSection('#', 0),
                AlphabetSection('A', 1),
                AlphabetSection('B', 4),
                AlphabetSection('C', 5),
                AlphabetSection('D', 6),
                AlphabetSection('Z', 7),
            ),
            singleCol.sections,
        )
        assertEquals('#', singleCol.letterForRow(0))
        assertEquals('A', singleCol.letterForRow(2))
        assertEquals('A', singleCol.letterForRow(3))
        assertEquals('B', singleCol.letterForRow(4))
        assertEquals('D', singleCol.letterForRow(6))
        assertEquals('Z', singleCol.letterForRow(99))

        // 4-column tablet grid via direct build AND via O(27) forColumns() remapping match identically
        val grid = AlphabetIndexBuilder.build(titles, columns = 4)
        assertEquals(grid, singleCol.forColumns(4))
        assertEquals(0, grid.sections.first { it.letter == 'A' }.rowIndex)
        assertEquals(1, grid.sections.first { it.letter == 'B' }.rowIndex)
        assertEquals(1, grid.sections.first { it.letter == 'Z' }.rowIndex)

        // Descending Z-A list preserves display order cleanly
        val desc = AlphabetIndexBuilder.build(titles.reversed(), columns = 1)
        assertEquals(listOf('Z', 'D', 'C', 'B', 'A', '#'), desc.sections.map { it.letter })

        assertNull(AlphabetIndexBuilder.build(emptyList()).letterForRow(0))
    }
}
