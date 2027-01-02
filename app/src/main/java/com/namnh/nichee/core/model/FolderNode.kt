package com.namnh.nichee.core.model

data class FolderNode(
    val path: String,
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
    val totalDurationMs: Long,
    val coverTrackUri: String?,
    val coverCacheKey: String? = null,
)

data class FolderTreeContent(val folderPath: String, val subfolders: List<FolderNode>, val directTracks: List<Track>) {
    val totalTrackCount: Int get() = subfolders.sumOf { it.trackCount } + directTracks.size
    val totalDurationMs: Long get() = subfolders.sumOf { it.totalDurationMs } + directTracks.sumOf { it.durationMs }
}
