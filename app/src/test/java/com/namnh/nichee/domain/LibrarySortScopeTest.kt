package com.namnh.nichee.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class LibrarySortScopeTest {

    @Test
    fun `every browse mode maps to a distinct sort scope separate from ALBUM_DETAIL`() {
        val mapped = LibraryBrowseMode.entries.map { LibrarySortScope.fromBrowseMode(it) }
        assertEquals(LibraryBrowseMode.entries.size, mapped.toSet().size)
        mapped.forEach { scope ->
            assertNotEquals(LibrarySortScope.ALBUM_DETAIL, scope)
        }
    }

    @Test
    fun `albums browse mode scope is independent from album detail scope`() {
        assertEquals(LibrarySortScope.ALBUMS, LibrarySortScope.fromBrowseMode(LibraryBrowseMode.ALBUMS))
        assertNotEquals(LibrarySortScope.ALBUMS, LibrarySortScope.ALBUM_DETAIL)
    }
}
