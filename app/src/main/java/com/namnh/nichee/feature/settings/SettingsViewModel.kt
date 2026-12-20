package com.namnh.nichee.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.core.ui.EmbeddedCoverArtFetcher
import com.namnh.nichee.data.library.LibraryRepository
import com.namnh.nichee.data.library.PlayHistoryRepository
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.data.scanner.PathNormalizer
import com.namnh.nichee.domain.FolderExclusionHelper
import com.namnh.nichee.domain.FolderFilterNode
import com.namnh.nichee.domain.ListeningStatsSummary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SettingsUiState(
    val rootFolder: String = LibraryPreferences.DEFAULT_ROOT_FOLDER,
    val availableRootFolders: List<String> = listOf("", LibraryPreferences.DEFAULT_ROOT_FOLDER),
    val totalTrackCount: Int = 0,
    val scanProgress: ScanProgress = ScanProgress(),
    val replayGainMode: ReplayGainMode = ReplayGainMode.OFF,
    val bitPerfectEnabled: Boolean = false,
    val bluetoothAutoResumeEnabled: Boolean = false,
    val onlineLyricsEnabled: Boolean = true,
    val neteaseLyricsEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.ORANGE_DARK,
    val groupSubfoldersAsAlbums: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val folderFilterNodes: List<FolderFilterNode> = emptyList(),
    val previewRootDirectTrackCount: Int = 0,
    val excludedFolders: Set<String> = emptySet(),
    val listeningStats: ListeningStatsSummary = ListeningStatsSummary(),
)

class SettingsViewModel(
    private val libraryRepository: LibraryRepository,
    private val libraryPreferences: LibraryPreferences,
    private val playHistoryRepository: PlayHistoryRepository? = null,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private val previewRootFolderFlow = MutableStateFlow<String?>(null)
    private val folderToggleMutex = Mutex()

    init {
        viewModelScope.launch {
            val folderTreeFlow = combine(
                libraryRepository.allTracksFlow,
                libraryRepository.rootFolderFlow,
                previewRootFolderFlow,
            ) { allTracks, persistedRoot, previewRoot ->
                val effectiveRoot = previewRoot ?: persistedRoot
                val normRoot = PathNormalizer.normalizeRelativePath(effectiveRoot)
                val nodes = FolderExclusionHelper.buildFolderTreeNodes(
                    tracksInRoot = allTracks,
                    rootFolder = effectiveRoot,
                )
                val directInRoot = allTracks.count {
                    PathNormalizer.normalizeRelativePath(it.relativeFolderPath) == normRoot
                }
                nodes to directInRoot
            }

            val folderFilterFlow = combine(
                folderTreeFlow,
                libraryRepository.excludedFoldersFlow,
            ) { treePair, excluded -> Triple(treePair.first, treePair.second, excluded) }

            val miscPrefsFlow = combine(
                libraryPreferences.groupSubfoldersAsAlbums,
                libraryPreferences.hapticFeedbackEnabled,
                playHistoryRepository?.summaryFlow ?: flowOf(ListeningStatsSummary()),
            ) { groupAlbums, haptics, stats -> Triple(groupAlbums, haptics, stats) }

            val uiPrefsFlow = combine(
                libraryPreferences.onlineLyricsEnabled,
                libraryPreferences.neteaseLyricsEnabled,
                libraryPreferences.themeMode,
                libraryPreferences.bluetoothAutoResumeEnabled,
                folderFilterFlow,
                miscPrefsFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val folderFilter = values[4] as Triple<List<FolderFilterNode>, Int, Set<String>>
                @Suppress("UNCHECKED_CAST")
                val misc = values[5] as Triple<Boolean, Boolean, ListeningStatsSummary>
                UiPrefsBundle(
                    onlineLyrics = values[0] as Boolean,
                    neteaseLyrics = values[1] as Boolean,
                    themeMode = values[2] as AppThemeMode,
                    bluetoothAutoResume = values[3] as Boolean,
                    groupSubfoldersAsAlbums = misc.first,
                    hapticFeedbackEnabled = misc.second,
                    listeningStats = misc.third,
                    folderNodes = folderFilter.first,
                    previewRootDirectTrackCount = folderFilter.second,
                    excludedFolders = folderFilter.third,
                )
            }

            combine(
                libraryRepository.rootFolderFlow,
                libraryRepository.availableRootFoldersFlow,
                libraryRepository.libraryTracksFlow,
                libraryRepository.scanProgress,
                libraryPreferences.replayGainMode,
                libraryPreferences.bitPerfectEnabled,
                uiPrefsFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val available = values[1] as List<String>
                @Suppress("UNCHECKED_CAST")
                val tracks = values[2] as List<*>
                val uiPrefs = values[6] as UiPrefsBundle
                SettingsUiState(
                    rootFolder = values[0] as String,
                    availableRootFolders = available,
                    totalTrackCount = tracks.size,
                    scanProgress = values[3] as ScanProgress,
                    replayGainMode = values[4] as ReplayGainMode,
                    bitPerfectEnabled = values[5] as Boolean,
                    bluetoothAutoResumeEnabled = uiPrefs.bluetoothAutoResume,
                    onlineLyricsEnabled = uiPrefs.onlineLyrics,
                    neteaseLyricsEnabled = uiPrefs.neteaseLyrics,
                    themeMode = uiPrefs.themeMode,
                    groupSubfoldersAsAlbums = uiPrefs.groupSubfoldersAsAlbums,
                    hapticFeedbackEnabled = uiPrefs.hapticFeedbackEnabled,
                    folderFilterNodes = uiPrefs.folderNodes,
                    previewRootDirectTrackCount = uiPrefs.previewRootDirectTrackCount,
                    excludedFolders = uiPrefs.excludedFolders,
                    listeningStats = uiPrefs.listeningStats,
                )
            }
                .flowOn(defaultDispatcher)
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    fun setRootFolder(folder: String) {
        viewModelScope.launch { libraryRepository.setRootFolder(folder) }
    }

    fun rescanLibrary() {
        EmbeddedCoverArtFetcher.clearNegativeCaches()
        viewModelScope.launch { libraryRepository.scanLibrary(force = true) }
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        viewModelScope.launch { libraryPreferences.setReplayGainMode(mode) }
    }

    fun setBitPerfectEnabled(enabled: Boolean) {
        viewModelScope.launch { libraryPreferences.setBitPerfectEnabled(enabled) }
    }

    fun setBluetoothAutoResumeEnabled(enabled: Boolean) {
        viewModelScope.launch { libraryPreferences.setBluetoothAutoResumeEnabled(enabled) }
    }

    fun setOnlineLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch { libraryPreferences.setOnlineLyricsEnabled(enabled) }
    }

    fun setNeteaseLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch { libraryPreferences.setNeteaseLyricsEnabled(enabled) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { libraryPreferences.setThemeMode(mode) }
    }

    fun setGroupSubfoldersAsAlbums(enabled: Boolean) {
        viewModelScope.launch { libraryRepository.setGroupSubfoldersAsAlbums(enabled) }
    }

    fun setHapticFeedbackEnabled(enabled: Boolean) {
        viewModelScope.launch { libraryPreferences.setHapticFeedbackEnabled(enabled) }
    }

    fun clearListeningHistory() {
        val repo = playHistoryRepository ?: return
        viewModelScope.launch { repo.clearHistory() }
    }

    fun toggleFolderIncluded(folderPath: String) {
        viewModelScope.launch {
            folderToggleMutex.withLock {
                val nodes = _uiState.value.folderFilterNodes
                val latestExcluded = libraryRepository.excludedFoldersFlow.first()
                val nextExcluded = withContext(defaultDispatcher) {
                    FolderExclusionHelper.toggleFolder(
                        targetPath = folderPath,
                        allNodes = nodes,
                        currentExcluded = latestExcluded,
                    )
                }
                libraryRepository.setExcludedFolders(nextExcluded)
            }
        }
    }

    fun clearExcludedFolders() {
        viewModelScope.launch {
            folderToggleMutex.withLock {
                libraryRepository.setExcludedFolders(emptySet())
            }
        }
    }

    fun setPreviewRootFolder(folder: String?) {
        previewRootFolderFlow.value = folder
    }

    fun saveFolderSelection(rootFolder: String, excludedFolders: Set<String>) {
        previewRootFolderFlow.value = null
        viewModelScope.launch {
            folderToggleMutex.withLock {
                libraryRepository.setRootFolder(rootFolder)
                libraryRepository.setExcludedFolders(excludedFolders)
            }
        }
    }

    private data class UiPrefsBundle(
        val onlineLyrics: Boolean,
        val neteaseLyrics: Boolean,
        val themeMode: AppThemeMode,
        val bluetoothAutoResume: Boolean,
        val groupSubfoldersAsAlbums: Boolean,
        val hapticFeedbackEnabled: Boolean,
        val listeningStats: ListeningStatsSummary,
        val folderNodes: List<FolderFilterNode>,
        val previewRootDirectTrackCount: Int,
        val excludedFolders: Set<String>,
    )
}
