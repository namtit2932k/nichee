package com.namnh.nichee.feature.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.namnh.nichee.core.model.ScanProgress
import com.namnh.nichee.core.ui.EmbeddedCoverArtFetcher
import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.data.library.BackupRestoreRepository
import com.namnh.nichee.data.library.DiagnosticsExportRepository
import com.namnh.nichee.data.library.LibraryPreferences
import com.namnh.nichee.data.library.LibraryRepository
import com.namnh.nichee.data.library.PlayHistoryRepository
import com.namnh.nichee.data.library.ReplayGainMode
import com.namnh.nichee.data.scanner.PathNormalizer
import com.namnh.nichee.domain.BackupSummary
import com.namnh.nichee.domain.CrossfadeEngine
import com.namnh.nichee.domain.FolderExclusionHelper
import com.namnh.nichee.domain.FolderFilterNode
import com.namnh.nichee.domain.ListeningStatsSummary
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface BackupUiFeedback {
    data class ExportSuccess(val summary: BackupSummary) : BackupUiFeedback
    data class RestoreSuccess(val summary: BackupSummary) : BackupUiFeedback
    data class Failure(val isExport: Boolean, val reason: String) : BackupUiFeedback
}

sealed interface DiagnosticsExportFeedback {
    data class Success(val byteCount: Int) : DiagnosticsExportFeedback
    data class Failure(val reason: String) : DiagnosticsExportFeedback
}

data class SettingsUiState(
    val rootFolder: String = LibraryPreferences.DEFAULT_ROOT_FOLDER,
    val availableRootFolders: List<String> = listOf("", LibraryPreferences.DEFAULT_ROOT_FOLDER),
    val totalTrackCount: Int = 0,
    val scanProgress: ScanProgress = ScanProgress(),
    val replayGainMode: ReplayGainMode = ReplayGainMode.OFF,
    val crossfadeSeconds: Int = 0,
    val crossfadeLastSeconds: Int = CrossfadeEngine.DEFAULT_ENABLED_SECONDS,
    val bitPerfectEnabled: Boolean = false,
    val bluetoothAutoResumeEnabled: Boolean = false,
    val onlineLyricsEnabled: Boolean = true,
    val neteaseLyricsEnabled: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.ORANGE_DARK,
    val dynamicAmbientColorEnabled: Boolean = true,
    val groupSubfoldersAsAlbums: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,
    val folderFilterNodes: List<FolderFilterNode> = emptyList(),
    val previewRootDirectTrackCount: Int = 0,
    val excludedFolders: Set<String> = emptySet(),
    val listeningStats: ListeningStatsSummary = ListeningStatsSummary(),
    val backupBusy: Boolean = false,
    val backupFeedback: BackupUiFeedback? = null,
    val diagnosticsFeedback: DiagnosticsExportFeedback? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModel(
    private val libraryRepository: LibraryRepository,
    private val libraryPreferences: LibraryPreferences,
    private val playHistoryRepository: PlayHistoryRepository? = null,
    private val backupRestoreRepository: BackupRestoreRepository? = null,
    private val diagnosticsExportRepository: DiagnosticsExportRepository? = null,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private val folderPickerOpenFlow = MutableStateFlow(false)
    private val previewRootFolderFlow = MutableStateFlow<String?>(null)
    private val backupStateFlow = MutableStateFlow<Pair<Boolean, BackupUiFeedback?>>(false to null)
    private val diagnosticsFeedbackFlow = MutableStateFlow<DiagnosticsExportFeedback?>(null)
    private val folderToggleMutex = Mutex()

    init {
        viewModelScope.launch {
            // Defer building the 20k-track folder exclusion tree until the user opens the picker sheet.
            val folderTreeFlow = folderPickerOpenFlow.flatMapLatest { open ->
                if (!open) {
                    flowOf(emptyList<FolderFilterNode>() to 0)
                } else {
                    combine(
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
                }
            }

            val folderFilterFlow = combine(
                folderTreeFlow,
                libraryRepository.excludedFoldersFlow,
            ) { treePair, excluded -> Triple(treePair.first, treePair.second, excluded) }

            val crossfadePairFlow = combine(
                libraryPreferences.crossfadeSeconds,
                libraryPreferences.crossfadeLastSeconds,
            ) { active, last -> active to last }

            val miscPrefsFlow = combine(
                libraryPreferences.groupSubfoldersAsAlbums,
                libraryPreferences.hapticFeedbackEnabled,
                libraryPreferences.dynamicAmbientColorEnabled,
                crossfadePairFlow,
                playHistoryRepository?.summaryFlow ?: flowOf(ListeningStatsSummary()),
                backupStateFlow,
                diagnosticsFeedbackFlow,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val crossfadePair = values[3] as Pair<Int, Int>

                @Suppress("UNCHECKED_CAST")
                val backupPair = values[5] as Pair<Boolean, BackupUiFeedback?>
                MiscPrefsBundle(
                    groupSubfoldersAsAlbums = values[0] as Boolean,
                    hapticFeedbackEnabled = values[1] as Boolean,
                    dynamicAmbientColorEnabled = values[2] as Boolean,
                    crossfadeSeconds = crossfadePair.first,
                    crossfadeLastSeconds = crossfadePair.second,
                    listeningStats = values[4] as ListeningStatsSummary,
                    backupBusy = backupPair.first,
                    backupFeedback = backupPair.second,
                    diagnosticsFeedback = values[6] as DiagnosticsExportFeedback?,
                )
            }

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
                val misc = values[5] as MiscPrefsBundle
                UiPrefsBundle(
                    onlineLyrics = values[0] as Boolean,
                    neteaseLyrics = values[1] as Boolean,
                    themeMode = values[2] as AppThemeMode,
                    dynamicAmbientColorEnabled = misc.dynamicAmbientColorEnabled,
                    crossfadeSeconds = misc.crossfadeSeconds,
                    crossfadeLastSeconds = misc.crossfadeLastSeconds,
                    bluetoothAutoResume = values[3] as Boolean,
                    groupSubfoldersAsAlbums = misc.groupSubfoldersAsAlbums,
                    hapticFeedbackEnabled = misc.hapticFeedbackEnabled,
                    listeningStats = misc.listeningStats,
                    backupBusy = misc.backupBusy,
                    backupFeedback = misc.backupFeedback,
                    diagnosticsFeedback = misc.diagnosticsFeedback,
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
                    crossfadeSeconds = uiPrefs.crossfadeSeconds,
                    crossfadeLastSeconds = uiPrefs.crossfadeLastSeconds,
                    bitPerfectEnabled = values[5] as Boolean,
                    bluetoothAutoResumeEnabled = uiPrefs.bluetoothAutoResume,
                    onlineLyricsEnabled = uiPrefs.onlineLyrics,
                    neteaseLyricsEnabled = uiPrefs.neteaseLyrics,
                    themeMode = uiPrefs.themeMode,
                    dynamicAmbientColorEnabled = uiPrefs.dynamicAmbientColorEnabled,
                    groupSubfoldersAsAlbums = uiPrefs.groupSubfoldersAsAlbums,
                    hapticFeedbackEnabled = uiPrefs.hapticFeedbackEnabled,
                    folderFilterNodes = uiPrefs.folderNodes,
                    previewRootDirectTrackCount = uiPrefs.previewRootDirectTrackCount,
                    excludedFolders = uiPrefs.excludedFolders,
                    listeningStats = uiPrefs.listeningStats,
                    backupBusy = uiPrefs.backupBusy,
                    backupFeedback = uiPrefs.backupFeedback,
                    diagnosticsFeedback = uiPrefs.diagnosticsFeedback,
                )
            }
                .flowOn(defaultDispatcher)
                .collect { state ->
                    _uiState.value = state
                }
        }
    }

    fun rescanLibrary() {
        EmbeddedCoverArtFetcher.clearNegativeCaches()
        viewModelScope.launch { libraryRepository.scanLibrary(force = true) }
    }

    fun setReplayGainMode(mode: ReplayGainMode) {
        viewModelScope.launch { libraryPreferences.setReplayGainMode(mode) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        viewModelScope.launch { libraryPreferences.setCrossfadeSeconds(seconds) }
    }

    fun setCrossfadeEnabled(enabled: Boolean) {
        viewModelScope.launch { libraryPreferences.setCrossfadeEnabled(enabled) }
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

    fun setDynamicAmbientColorEnabled(enabled: Boolean) {
        viewModelScope.launch { libraryPreferences.setDynamicAmbientColorEnabled(enabled) }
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

    fun exportBackup(uri: Uri) {
        val repo = backupRestoreRepository ?: return
        if (backupStateFlow.value.first) return
        backupStateFlow.value = true to null
        viewModelScope.launch {
            val result = repo.exportToUri(uri)
            val feedback = result.fold(
                onSuccess = { BackupUiFeedback.ExportSuccess(it) },
                onFailure = { BackupUiFeedback.Failure(isExport = true, reason = it.message.orEmpty()) },
            )
            backupStateFlow.value = false to feedback
        }
    }

    fun importBackup(uri: Uri) {
        val repo = backupRestoreRepository ?: return
        if (backupStateFlow.value.first) return
        backupStateFlow.value = true to null
        viewModelScope.launch {
            val result = repo.importFromUri(uri)
            val feedback = result.fold(
                onSuccess = { BackupUiFeedback.RestoreSuccess(it) },
                onFailure = { BackupUiFeedback.Failure(isExport = false, reason = it.message.orEmpty()) },
            )
            backupStateFlow.value = false to feedback
        }
    }

    fun dismissBackupFeedback() {
        backupStateFlow.value = backupStateFlow.value.first to null
    }

    fun exportDiagnostics(uri: Uri) {
        val repo = diagnosticsExportRepository ?: return
        viewModelScope.launch {
            val result = repo.exportToUri(uri)
            diagnosticsFeedbackFlow.value = result.fold(
                onSuccess = { DiagnosticsExportFeedback.Success(it) },
                onFailure = { DiagnosticsExportFeedback.Failure(it.message.orEmpty()) },
            )
        }
    }

    fun dismissDiagnosticsFeedback() {
        diagnosticsFeedbackFlow.value = null
    }

    fun setFolderPickerOpen(open: Boolean) {
        folderPickerOpenFlow.value = open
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

    private data class MiscPrefsBundle(
        val groupSubfoldersAsAlbums: Boolean,
        val hapticFeedbackEnabled: Boolean,
        val dynamicAmbientColorEnabled: Boolean,
        val crossfadeSeconds: Int,
        val crossfadeLastSeconds: Int,
        val listeningStats: ListeningStatsSummary,
        val backupBusy: Boolean,
        val backupFeedback: BackupUiFeedback?,
        val diagnosticsFeedback: DiagnosticsExportFeedback?,
    )

    private data class UiPrefsBundle(
        val onlineLyrics: Boolean,
        val neteaseLyrics: Boolean,
        val themeMode: AppThemeMode,
        val dynamicAmbientColorEnabled: Boolean,
        val crossfadeSeconds: Int,
        val crossfadeLastSeconds: Int,
        val bluetoothAutoResume: Boolean,
        val groupSubfoldersAsAlbums: Boolean,
        val hapticFeedbackEnabled: Boolean,
        val listeningStats: ListeningStatsSummary,
        val backupBusy: Boolean,
        val backupFeedback: BackupUiFeedback?,
        val diagnosticsFeedback: DiagnosticsExportFeedback?,
        val folderNodes: List<FolderFilterNode>,
        val previewRootDirectTrackCount: Int,
        val excludedFolders: Set<String>,
    )
}
