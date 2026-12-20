package com.namnh.nichee.data.library

import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.FolderAliasEntity
import com.namnh.nichee.data.db.MetadataOverrideDao
import com.namnh.nichee.data.db.TrackDao
import com.namnh.nichee.data.db.TrackOverrideEntity
import com.namnh.nichee.data.scanner.MediaStoreScanner
import com.namnh.nichee.data.scanner.PathNormalizer
import com.namnh.nichee.domain.FolderExclusionHelper
import com.namnh.nichee.domain.FolderFilterNode
import com.namnh.nichee.domain.LibrarySortMode
import com.namnh.nichee.domain.LibrarySortScope
import com.namnh.nichee.domain.MetadataOverrideApplier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LibraryRepository(
    private val trackDao: TrackDao,
    private val metadataOverrideDao: MetadataOverrideDao,
    private val scanner: MediaStoreScanner,
    private val preferences: LibraryPreferences,
    private val repoScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val scanMutex = Mutex()
    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    val folderAliasesFlow: Flow<Map<String, String>> =
        metadataOverrideDao.observeFolderAliases()
            .map { list -> list.associate { it.folderPath to it.displayName } }
            .distinctUntilChanged()
            .flowOn(defaultDispatcher)
            .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    private val trackOverridesMapFlow: Flow<Map<String, TrackOverrideEntity>> =
        metadataOverrideDao.observeTrackOverrides()
            .map { list -> list.associateBy { it.stableKey } }
            .distinctUntilChanged()
            .flowOn(defaultDispatcher)
            .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    private val rawTracksFlow: Flow<List<Track>> =
        trackDao.observeAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(defaultDispatcher)
            .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    val overriddenTrackIdsFlow: Flow<Set<Long>> = combine(
        rawTracksFlow,
        trackOverridesMapFlow,
    ) { tracks, overrides ->
        if (overrides.isEmpty()) {
            emptySet()
        } else {
            tracks.mapNotNullTo(HashSet(overrides.size)) { track ->
                if (track.stableKey in overrides) track.id else null
            }
        }
    }
        .distinctUntilChanged()
        .flowOn(defaultDispatcher)
        .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    val allTracksFlow: Flow<List<Track>> = combine(
        rawTracksFlow,
        trackOverridesMapFlow,
    ) { baseTracks, overrides ->
        MetadataOverrideApplier.applyTrackOverrides(baseTracks, overrides)
    }
        .flowOn(defaultDispatcher)
        .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    val rootFolderFlow: Flow<String> = preferences.rootFolderPath
    val folderViewModesFlow: Flow<Map<String, FolderViewMode>> = preferences.folderViewModes
    val groupSubfoldersAsAlbumsFlow: Flow<Boolean> = preferences.groupSubfoldersAsAlbums
    val excludedFoldersFlow: Flow<Set<String>> = preferences.excludedFolders
    val sortModesByScopeFlow: Flow<Map<LibrarySortScope, LibrarySortMode>> =
        preferences.sortModesByScope

    /**
     * Tracks filtered by the user's selected root folder (default "Music") minus any excluded subfolders.
     */
    val libraryTracksFlow: Flow<List<Track>> = combine(
        allTracksFlow,
        rootFolderFlow,
        excludedFoldersFlow,
    ) { allTracks, rootFolder, excludedFolders ->
        FolderExclusionHelper.filterTracks(
            tracks = allTracks,
            rootFolder = rootFolder,
            excludedPaths = excludedFolders,
        )
    }
        .flowOn(defaultDispatcher)
        .shareIn(repoScope, SharingStarted.WhileSubscribed(5_000L), replay = 1)

    /**
     * Full navigable subfolder tree under the selected root folder (including currently excluded folders)
     * so the Settings folder picker lets users toggle any folder or subfolder cleanly.
     */
    val folderFilterTreeFlow: Flow<List<FolderFilterNode>> = combine(
        allTracksFlow,
        rootFolderFlow,
    ) { allTracks, rootFolder ->
        FolderExclusionHelper.buildFolderTreeNodes(
            tracksInRoot = allTracks,
            rootFolder = rootFolder,
        )
    }.flowOn(defaultDispatcher)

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
    }.distinctUntilChanged().flowOn(defaultDispatcher)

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
            forceMetadataRefresh = force || needsGenreBackfill,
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
        private const val CURRENT_METADATA_SCHEMA_VERSION = 3
        private const val SQLITE_BIND_CHUNK = 500
    }

    suspend fun setRootFolder(path: String) {
        preferences.setRootFolderPath(PathNormalizer.normalizeRelativePath(path))
    }

    suspend fun setFolderViewMode(folderPath: String, mode: FolderViewMode) {
        preferences.setFolderViewMode(PathNormalizer.normalizeRelativePath(folderPath), mode)
    }

    suspend fun setGroupSubfoldersAsAlbums(enabled: Boolean) {
        preferences.setGroupSubfoldersAsAlbums(enabled)
    }

    suspend fun setExcludedFolders(paths: Set<String>) {
        val normalized = paths
            .map { PathNormalizer.normalizeRelativePath(it) }
            .filter { it.isNotEmpty() }
            .toSet()
        preferences.setExcludedFolders(normalized)
    }

    suspend fun excludeFolder(folderPath: String) {
        val norm = PathNormalizer.normalizeRelativePath(folderPath)
        if (norm.isEmpty()) return
        preferences.addExcludedFolder(norm)
    }

    suspend fun renameFolder(folderPath: String, newName: String) {
        val norm = PathNormalizer.normalizeRelativePath(folderPath)
        if (norm.isEmpty()) return
        val trimmed = newName.trim()
        val defaultLeaf = norm.substringAfterLast('/')
        if (trimmed.isEmpty() || trimmed == defaultLeaf) {
            metadataOverrideDao.deleteFolderAlias(norm)
        } else {
            metadataOverrideDao.upsertFolderAlias(
                FolderAliasEntity(
                    folderPath = norm,
                    displayName = trimmed,
                    updatedAtMs = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun resetFolderName(folderPath: String) {
        val norm = PathNormalizer.normalizeRelativePath(folderPath)
        if (norm.isEmpty()) return
        metadataOverrideDao.deleteFolderAlias(norm)
    }

    suspend fun saveTrackMetadata(
        trackId: Long,
        title: String,
        artist: String,
        album: String,
        year: Int,
        genre: String,
        trackNumber: Int,
    ) {
        val stableKey = trackDao.getStableKeyById(trackId)?.takeIf { it.isNotBlank() } ?: return
        val existing = metadataOverrideDao.findTrackOverrides(listOf(stableKey)).firstOrNull()
        val cleanArtist = artist.trim()
        // Keep a distinct album-level albumArtist if set; otherwise sync albumArtist with the edited artist
        // so repeated edits of a track's artist always reflect immediately in Track.effectiveArtist.
        val resolvedAlbumArtist = when {
            existing == null -> cleanArtist
            existing.albumArtist.isNullOrBlank() || existing.albumArtist == existing.artist -> cleanArtist
            else -> existing.albumArtist
        }
        metadataOverrideDao.upsertTrackOverride(
            TrackOverrideEntity(
                stableKey = stableKey,
                title = title.trim().ifBlank { null },
                artist = cleanArtist,
                album = album.trim(),
                albumArtist = resolvedAlbumArtist,
                genre = genre.trim(),
                year = year.coerceAtLeast(0),
                trackNumber = trackNumber.coerceAtLeast(0),
                updatedAtMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun resetTrackMetadata(trackId: Long) {
        val stableKey = trackDao.getStableKeyById(trackId)?.takeIf { it.isNotBlank() } ?: return
        metadataOverrideDao.deleteTrackOverride(stableKey)
    }

    suspend fun saveAlbumMetadata(
        trackIds: List<Long>,
        albumTitle: String,
        albumArtist: String,
        year: Int,
        genre: String,
    ) {
        if (trackIds.isEmpty()) return
        val stableKeys = resolveStableKeys(trackIds)
        if (stableKeys.isEmpty()) return
        val now = System.currentTimeMillis()
        val existingByKey = buildMap<String, TrackOverrideEntity> {
            stableKeys.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
                metadataOverrideDao.findTrackOverrides(chunk).forEach { put(it.stableKey, it) }
            }
        }
        val cleanAlbum = albumTitle.trim()
        val cleanArtist = albumArtist.trim()
        val cleanGenre = genre.trim()
        val cleanYear = year.coerceAtLeast(0)

        val updates = stableKeys.map { key ->
            val prev = existingByKey[key]
            TrackOverrideEntity(
                stableKey = key,
                title = prev?.title,
                artist = cleanArtist.ifBlank { prev?.artist },
                album = cleanAlbum,
                albumArtist = cleanArtist,
                genre = cleanGenre,
                year = cleanYear,
                trackNumber = prev?.trackNumber,
                updatedAtMs = now,
            )
        }
        updates.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            metadataOverrideDao.upsertTrackOverrides(chunk)
        }
    }

    suspend fun resetAlbumMetadata(trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        val stableKeys = resolveStableKeys(trackIds)
        if (stableKeys.isEmpty()) return
        stableKeys.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            metadataOverrideDao.deleteTrackOverrides(chunk)
        }
    }

    private suspend fun resolveStableKeys(trackIds: List<Long>): List<String> {
        val result = LinkedHashSet<String>(trackIds.size)
        trackIds.chunked(SQLITE_BIND_CHUNK).forEach { chunk ->
            trackDao.getStableKeysByIds(chunk).forEach { row ->
                if (row.stableKey.isNotBlank()) result.add(row.stableKey)
            }
        }
        return result.toList()
    }

    suspend fun setSortMode(scope: LibrarySortScope, sortMode: LibrarySortMode) {
        preferences.setSortMode(scope, sortMode)
    }
}
