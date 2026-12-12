package com.namnh.nichee.data.library

import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.TrackDao
import com.namnh.nichee.data.scanner.MediaStoreScanner
import com.namnh.nichee.data.scanner.PathNormalizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LibraryRepository(
    private val trackDao: TrackDao,
    private val scanner: MediaStoreScanner,
    private val preferences: LibraryPreferences,
) {
    private val scanMutex = Mutex()
    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    val allTracksFlow: Flow<List<Track>> = trackDao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    val rootFolderFlow: Flow<String> = preferences.rootFolderPath
    val folderViewModesFlow: Flow<Map<String, FolderViewMode>> = preferences.folderViewModes

    /**
     * Tracks filtered by the user's selected root folder (default "Music").
     */
    val libraryTracksFlow: Flow<List<Track>> = combine(
        allTracksFlow,
        rootFolderFlow,
    ) { allTracks, rootFolder ->
        if (rootFolder.isBlank()) {
            allTracks
        } else {
            val filtered = allTracks.filter { PathNormalizer.isUnderRoot(it.relativeFolderPath, rootFolder) }
            filtered
        }
    }

    /**
     * Distinct top-level folders present in MediaStore so the user can switch the root folder cleanly.
     */
    val availableRootFoldersFlow: Flow<List<String>> = allTracksFlow.map { tracks ->
        val roots = linkedSetOf("")
        tracks.forEach { track ->
            val top = track.relativeFolderPath.substringBefore('/', "")
            if (top.isNotBlank()) roots.add(top)
        }
        roots.toList()
    }

    /**
     * Checks MediaStore generation/version first on Android 11+ and skips scanning completely
     * when the Room cache is already populated and MediaStore has not changed.
     */
    suspend fun scanIfNeeded(): Result<Int> = scanLibrary(force = false)

    suspend fun scanLibrary(force: Boolean = true): Result<Int> = scanMutex.withLock {
        val currentStamp = scanner.readMediaStoreSyncStamp()
        val storedSchemaVersion = preferences.metadataSchemaVersion.first()
        val needsGenreBackfill = storedSchemaVersion < CURRENT_METADATA_SCHEMA_VERSION

        if (!force && !needsGenreBackfill && currentStamp.generation >= 0L) {
            val cachedCount = trackDao.count()
            if (cachedCount > 0) {
                val savedStamp = preferences.mediaStoreSyncStamp.first()
                if (savedStamp == currentStamp) {
                    return@withLock Result.success(cachedCount)
                }
            }
        }
        val result = scanner.scan(
            showProgressWhenUnchanged = force,
            forceMetadataRefresh = needsGenreBackfill,
        ) { progress ->
            _scanProgress.value = progress
        }
        if (result.isSuccess) {
            if (currentStamp.generation >= 0L) {
                preferences.saveMediaStoreSyncStamp(currentStamp)
            }
            if (needsGenreBackfill) {
                preferences.saveMetadataSchemaVersion(CURRENT_METADATA_SCHEMA_VERSION)
            }
        }
        result
    }

    companion object {
        private const val CURRENT_METADATA_SCHEMA_VERSION = 2
    }

    suspend fun setRootFolder(path: String) {
        preferences.setRootFolderPath(PathNormalizer.normalizeRelativePath(path))
    }

    suspend fun setFolderViewMode(folderPath: String, mode: FolderViewMode) {
        preferences.setFolderViewMode(PathNormalizer.normalizeRelativePath(folderPath), mode)
    }
}
