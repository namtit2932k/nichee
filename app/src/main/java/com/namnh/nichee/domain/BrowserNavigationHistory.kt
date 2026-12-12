package com.namnh.nichee.domain

data class ScrollAnchor(
    val firstVisibleItemIndex: Int = 0,
    val firstVisibleItemScrollOffset: Int = 0,
)

sealed interface BrowserDestination {
    val stateKey: String

    data class Folder(val path: String) : BrowserDestination {
        override val stateKey: String = "folder:$path"
    }

    data class AlbumDetail(
        val albumId: String,
        val parentFolderPath: String,
    ) : BrowserDestination {
        override val stateKey: String = "album:$albumId"
    }
}

/**
 * Pure-Kotlin browser back stack preserving exact scroll anchors per destination (PROJECT.md Rule 8).
 */
class BrowserNavigationHistory(
    rootFolderPath: String,
) {
    private val backStack = ArrayDeque<BrowserDestination>().apply {
        addLast(BrowserDestination.Folder(rootFolderPath))
    }
    private val scrollAnchors = HashMap<String, ScrollAnchor>()

    val current: BrowserDestination
        get() = backStack.last()

    val parent: BrowserDestination?
        get() = if (backStack.size >= 2) backStack[backStack.size - 2] else null

    val canNavigateUp: Boolean
        get() = backStack.size > 1

    fun saveScroll(key: String, anchor: ScrollAnchor) {
        scrollAnchors[key] = anchor
    }

    fun scrollAnchorFor(key: String): ScrollAnchor = scrollAnchors[key] ?: ScrollAnchor()

    fun openFolder(path: String, currentScroll: ScrollAnchor) {
        saveScroll(current.stateKey, currentScroll)
        backStack.addLast(BrowserDestination.Folder(path))
    }

    fun openAlbum(albumId: String, parentFolderPath: String, currentScroll: ScrollAnchor) {
        saveScroll(current.stateKey, currentScroll)
        backStack.addLast(BrowserDestination.AlbumDetail(albumId = albumId, parentFolderPath = parentFolderPath))
    }

    fun navigateUp(currentScroll: ScrollAnchor): BrowserDestination {
        if (backStack.size <= 1) return current
        saveScroll(current.stateKey, currentScroll)
        backStack.removeLast()
        return current
    }

    fun resetToRoot(rootFolderPath: String) {
        backStack.clear()
        scrollAnchors.clear()
        backStack.addLast(BrowserDestination.Folder(rootFolderPath))
    }
}
