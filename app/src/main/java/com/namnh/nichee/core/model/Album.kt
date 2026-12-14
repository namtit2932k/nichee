package com.namnh.nichee.core.model

data class Album(
    val id: String,
    val title: String,
    val artistName: String,
    val folderPath: String,
    val sortFolderName: String,
    val tracks: List<Track>,
    val isLooseTracks: Boolean = false,
    val year: Int = 0,
) {
    val trackCount: Int get() = tracks.size
    val totalDurationMs: Long by lazy(LazyThreadSafetyMode.NONE) { tracks.sumOf { it.durationMs } }
    val coverTrackUri: String? get() = tracks.firstOrNull()?.contentUri
}
