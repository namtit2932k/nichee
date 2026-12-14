package com.namnh.nichee.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.data.library.LibraryRepository
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.domain.FolderExclusionHelper
import com.namnh.nichee.domain.FolderFilterNode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    val folderFilterNodes: List<FolderFilterNode> = emptyList(),
    val excludedFolders: Set<String> = emptySet(),
)

class SettingsViewModel(
    private val libraryRepository: LibraryRepository,
    private val libraryPreferences: LibraryPreferences,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private val folderToggleMutex = Mutex()

    init {
        viewModelScope.launch {
            val folderFilterFlow = combine(
                libraryRepository.folderFilterTreeFlow,
                libraryRepository.excludedFoldersFlow,
            ) { nodes, excluded -> nodes to excluded }

            val uiPrefsFlow = combine(
                libraryPreferences.onlineLyricsEnabled,
                libraryPreferences.neteaseLyricsEnabled,
                libraryPreferences.themeMode,
                libraryPreferences.bluetoothAutoResumeEnabled,
                folderFilterFlow,
            ) { online, netease, theme, btAutoResume, folderFilter ->
                UiPrefsBundle(online, netease, theme, btAutoResume, folderFilter.first, folderFilter.second)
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
                    folderFilterNodes = uiPrefs.folderNodes,
                    excludedFolders = uiPrefs.excludedFolders,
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

    private data class UiPrefsBundle(
        val onlineLyrics: Boolean,
        val neteaseLyrics: Boolean,
        val themeMode: AppThemeMode,
        val bluetoothAutoResume: Boolean,
        val folderNodes: List<FolderFilterNode>,
        val excludedFolders: Set<String>,
    )
}
