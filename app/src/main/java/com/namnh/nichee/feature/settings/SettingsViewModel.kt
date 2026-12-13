package com.namnh.nichee.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.data.library.LibraryRepository
import com.namnh.nichee.data.library.ReplayGainMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class SettingsUiState(
    val rootFolder: String = LibraryPreferences.DEFAULT_ROOT_FOLDER,
    val availableRootFolders: List<String> = listOf("", LibraryPreferences.DEFAULT_ROOT_FOLDER),
    val totalTrackCount: Int = 0,
    val scanProgress: ScanProgress = ScanProgress(),
    val replayGainMode: ReplayGainMode = ReplayGainMode.OFF,
    val bitPerfectEnabled: Boolean = false,
    val onlineLyricsEnabled: Boolean = true,
    val neteaseLyricsEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.DARK,
)

class SettingsViewModel(
    private val libraryRepository: LibraryRepository,
    private val libraryPreferences: LibraryPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val uiPrefsFlow = combine(
                libraryPreferences.onlineLyricsEnabled,
                libraryPreferences.neteaseLyricsEnabled,
                libraryPreferences.themeMode,
            ) { online, netease, theme -> Triple(online, netease, theme) }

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
                @Suppress("UNCHECKED_CAST")
                val uiPrefs = values[6] as Triple<Boolean, Boolean, AppThemeMode>
                SettingsUiState(
                    rootFolder = values[0] as String,
                    availableRootFolders = available,
                    totalTrackCount = tracks.size,
                    scanProgress = values[3] as ScanProgress,
                    replayGainMode = values[4] as ReplayGainMode,
                    bitPerfectEnabled = values[5] as Boolean,
                    onlineLyricsEnabled = uiPrefs.first,
                    neteaseLyricsEnabled = uiPrefs.second,
                    themeMode = uiPrefs.third,
                )
            }.collect { state ->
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

    fun setOnlineLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch { libraryPreferences.setOnlineLyricsEnabled(enabled) }
    }

    fun setNeteaseLyricsEnabled(enabled: Boolean) {
        viewModelScope.launch { libraryPreferences.setNeteaseLyricsEnabled(enabled) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { libraryPreferences.setThemeMode(mode) }
    }
}
