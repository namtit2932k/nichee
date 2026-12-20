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
