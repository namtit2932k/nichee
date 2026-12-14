package com.namnh.nichee.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.namnh.nichee.R
import com.namnh.nichee.core.ui.MainTab
import com.namnh.nichee.core.ui.NicheeBottomBar
import com.namnh.nichee.core.ui.NicheeNavigationRail
import com.namnh.nichee.core.ui.OverlaySheetVisibility
import com.namnh.nichee.domain.ScrollAnchor
import com.namnh.nichee.feature.browser.BrowserLocalizedLabels
import com.namnh.nichee.feature.browser.BrowserScreen
import com.namnh.nichee.feature.browser.BrowserViewModel
import com.namnh.nichee.feature.player.MiniPlayerBar
import com.namnh.nichee.feature.player.NowPlayingScreen
import com.namnh.nichee.feature.search.SearchScreen
import com.namnh.nichee.feature.search.SearchViewModel
import com.namnh.nichee.feature.settings.EqualizerScreen
import com.namnh.nichee.feature.settings.EqualizerViewModel
import com.namnh.nichee.feature.settings.MenuAndAudioOutputScreen
import com.namnh.nichee.feature.settings.SettingsViewModel
import kotlinx.coroutines.flow.first

private fun requiredAudioPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

@Composable
fun NicheeApp(
    container: AppContainer,
    currentLanguage: AppLanguage = AppLanguage.ENGLISH,
    onChangeLanguage: (AppLanguage) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val audioPermission = remember { requiredAudioPermission() }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED,
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        hasAudioPermission = results[audioPermission] == true ||
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        if (!hasAudioPermission) {
            AudioPermissionScreen(
                onGrantClick = {
                    val requested = buildList {
                        add(audioPermission)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.toTypedArray()
                    permissionLauncher.launch(requested)
                },
            )
        } else {
            NicheeMainContent(
                container = container,
                currentLanguage = currentLanguage,
                onChangeLanguage = onChangeLanguage,
            )
        }
    }
}

@Composable
private fun NicheeMainContent(
    container: AppContainer,
    currentLanguage: AppLanguage,
    onChangeLanguage: (AppLanguage) -> Unit,
) {
    val looseLabel = stringResource(R.string.loose_tracks_label)
    val browserLabels = BrowserLocalizedLabels(
        looseTracks = looseLabel,
        allTracks = stringResource(R.string.browse_mode_all_tracks),
        albums = stringResource(R.string.browse_mode_albums),
        artists = stringResource(R.string.browse_mode_artists),
        genres = stringResource(R.string.browse_mode_genres),
        years = stringResource(R.string.browse_mode_years),
        unknownArtist = stringResource(R.string.unknown_artist),
        unknownGenre = stringResource(R.string.unknown_genre),
        unknownYear = stringResource(R.string.unknown_year),
    )
    val browserViewModel: BrowserViewModel = viewModel(
        key = "browser_${currentLanguage.tag}",
        factory = remember(container, browserLabels) {
            singleViewModelFactory {
                BrowserViewModel(
                    libraryRepository = container.libraryRepository,
                    labels = browserLabels,
                    defaultDispatcher = container.defaultDispatcher,
                )
            }
        },
    )
    val searchViewModel: SearchViewModel = viewModel(
        factory = remember(container, looseLabel) {
            singleViewModelFactory {
                SearchViewModel(
                    libraryRepository = container.libraryRepository,
                    looseTracksLabel = looseLabel,
                    defaultDispatcher = container.defaultDispatcher,
                )
            }
        },
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = remember(container) {
            singleViewModelFactory {
                SettingsViewModel(
                    libraryRepository = container.libraryRepository,
                    libraryPreferences = container.libraryPreferences,
                )
            }
        },
    )
    val equalizerViewModel: EqualizerViewModel = viewModel(
        factory = remember(container) {
            singleViewModelFactory {
                EqualizerViewModel(
                    libraryPreferences = container.libraryPreferences,
                    sinkController = container.equalizerSinkController,
                )
            }
        },
    )

    val allTracks by container.libraryRepository.allTracksFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val browserState by browserViewModel.uiState.collectAsStateWithLifecycle()
    val searchQuery by searchViewModel.query.collectAsStateWithLifecycle()
    val searchResult by searchViewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val equalizerState by equalizerViewModel.uiState.collectAsStateWithLifecycle()
    val playbackState by container.playbackController.state.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.LIBRARY) }
    var isNowPlayingOpen by rememberSaveable { mutableStateOf(false) }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    LaunchedEffect(selectedTab, isNowPlayingOpen) {
        if (selectedTab != MainTab.SEARCH || isNowPlayingOpen) {
            dismissKeyboard()
        }
    }

    // Smart incremental sync on launch: skips completely if MediaStore generation is unchanged.
    LaunchedEffect(Unit) {
        container.libraryRepository.scanIfNeeded()
    }

    // Keep MediaController catalog synced and restore last played track/position once connected.
    LaunchedEffect(allTracks, playbackState.isConnected) {
        if (allTracks.isNotEmpty()) {
            container.playbackController.updateTrackCatalog(allTracks)
            if (playbackState.isConnected) {
                val snapshot = container.libraryPreferences.lastPlaybackSnapshot.first()
                container.playbackController.restoreLastSessionIfEmpty(snapshot, allTracks)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Side NavigationRail for landscape phones & landscape tablets; full-bleed BottomBar for portrait phones & portrait tablets
        val useNavigationRail = maxWidth >= 600.dp && maxWidth > maxHeight
        val isCompactHeight = maxHeight < 500.dp
        val isCompactLandscape = useNavigationRail && isCompactHeight

        val handleTrackTap: (List<com.namnh.nichee.core.model.Track>, Int, Boolean) -> Unit = { tracks, idx, shuffle ->
            val tapped = tracks.getOrNull(idx)
            if (!shuffle && tapped != null && tapped.id == playbackState.currentTrack?.id) {
                // Tapping the currently active track opens Now Playing without restarting from 0:00
                isNowPlayingOpen = true
            } else {
                container.playbackController.playQueue(tracks, idx, shuffle)
                isNowPlayingOpen = true
            }
        }

        val tabContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(modifier = contentModifier) {
                when (selectedTab) {
                    MainTab.LIBRARY -> BrowserScreen(
                        state = browserState,
                        activeTrackId = playbackState.currentTrack?.id,
                        isPlaying = playbackState.isPlaying,
                        isCompactHeight = isCompactLandscape,
                        onOpenFolder = browserViewModel::openFolder,
                        onOpenAlbum = browserViewModel::openAlbum,
                        onNavigateUp = { anchor -> browserViewModel.navigateUp(anchor) },
                        onPlayTracks = handleTrackTap,
                        onShuffleAll = {
                            val tracks = browserViewModel.resolveTracksForCurrentScope()
                            container.playbackController.playQueue(tracks, startIndex = 0, shuffle = true)
                        },
                        onPlayAll = {
                            val tracks = browserViewModel.resolveTracksForCurrentScope()
                            container.playbackController.playQueue(tracks, startIndex = 0, shuffle = false)
                        },
                        onOpenSearch = { selectedTab = MainTab.SEARCH },
                        onToggleSelectMode = browserViewModel::toggleSelectionMode,
                        onToggleSelectKey = browserViewModel::toggleSelectItem,
                        onPlaySelected = {
                            val selected = browserViewModel.resolveSelectedTracks()
                            if (selected.isNotEmpty()) {
                                container.playbackController.playQueue(selected, startIndex = 0, shuffle = false)
                                browserViewModel.clearSelection()
                            }
                        },
                        onClearSelection = browserViewModel::clearSelection,
                        onToggleViewMode = browserViewModel::toggleFolderViewMode,
                        onSelectSortMode = browserViewModel::selectSortMode,
                        onRescan = browserViewModel::rescanLibrary,
                        onSelectBrowseMode = browserViewModel::selectBrowseMode,
                        onOpenCategoryGroup = browserViewModel::openCategoryGroup,
                        onExcludeFolder = browserViewModel::excludeFolder,
                        onRenameFolder = browserViewModel::renameFolder,
                        onResetFolderName = browserViewModel::resetFolderName,
                        onSaveAlbumMetadata = browserViewModel::saveAlbumMetadata,
                        onResetAlbumMetadata = browserViewModel::resetAlbumMetadata,
                        onSaveTrackMetadata = browserViewModel::saveTrackMetadata,
                        onResetTrackMetadata = browserViewModel::resetTrackMetadata,
                    )

                    MainTab.EQUALIZER -> EqualizerScreen(
                        uiState = equalizerState,
                        audioOutputInfo = playbackState.audioOutputInfo,
                        bitPerfectSettingEnabled = settingsState.bitPerfectEnabled,
                        isCompactHeight = isCompactHeight,
                        onToggleEnabled = equalizerViewModel::setEnabled,
                        onSelectMode = equalizerViewModel::setMode,
                        onChangePreamp = equalizerViewModel::setPreampDb,
                        onChangeBandGain = equalizerViewModel::setBandGain,
                        onSelectPreset = equalizerViewModel::applyPreset,
                        onResetFlat = equalizerViewModel::resetFlat,
                        onSaveCustomPreset = equalizerViewModel::saveCustomPreset,
                        onDeleteCustomPreset = equalizerViewModel::deleteCustomPreset,
                        onImportAutoEq = equalizerViewModel::importAutoEqText,
                    )

                    MainTab.SEARCH -> SearchScreen(
                        query = searchQuery,
                        result = searchResult,
                        activeTrackId = playbackState.currentTrack?.id,
                        isPlaying = playbackState.isPlaying,
                        isCompactHeight = isCompactHeight,
                        onQueryChange = searchViewModel::updateQuery,
                        onClearQuery = searchViewModel::clearQuery,
                        onOpenAlbum = { album ->
                            dismissKeyboard()
                            browserViewModel.openAlbumDirectly(album, ScrollAnchor())
                            selectedTab = MainTab.LIBRARY
                        },
                        onPlayTracks = { tracks, index ->
                            dismissKeyboard()
                            handleTrackTap(tracks, index, false)
                        },
                    )

                    MainTab.MENU -> MenuAndAudioOutputScreen(
                        settingsState = settingsState,
                        playbackState = playbackState,
                        onSelectRootFolder = settingsViewModel::setRootFolder,
                        onRescanLibrary = settingsViewModel::rescanLibrary,
                        onSelectReplayGain = settingsViewModel::setReplayGainMode,
                        onToggleBitPerfect = settingsViewModel::setBitPerfectEnabled,
                        onToggleBluetoothAutoResume = settingsViewModel::setBluetoothAutoResumeEnabled,
                        onToggleOnlineLyrics = settingsViewModel::setOnlineLyricsEnabled,
                        onToggleNeteaseLyrics = settingsViewModel::setNeteaseLyricsEnabled,
                        onSelectThemeMode = settingsViewModel::setThemeMode,
                        onToggleFolderIncluded = settingsViewModel::toggleFolderIncluded,
                        onClearExcludedFolders = settingsViewModel::clearExcludedFolders,
                        currentLanguage = currentLanguage,
                        onSelectLanguage = onChangeLanguage,
                    )
                }
            }
        }

        if (useNavigationRail) {
            Row(modifier = Modifier.fillMaxSize()) {
                NicheeNavigationRail(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    compactHeight = isCompactHeight,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End)),
                ) {
                    tabContent(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    if (playbackState.currentTrack != null) {
                        MiniPlayerBar(
                            playbackState = playbackState,
                            positionStateFlow = container.playbackController.positionState,
                            onOpenNowPlaying = { isNowPlayingOpen = true },
                            onTogglePlayPause = container.playbackController::togglePlayPause,
                            onSkipNext = container.playbackController::skipNext,
                            compact = isCompactHeight,
                            modifier = Modifier.windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom),
                            ),
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    Column {
                        if (playbackState.currentTrack != null) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                positionStateFlow = container.playbackController.positionState,
                                onOpenNowPlaying = { isNowPlayingOpen = true },
                                onTogglePlayPause = container.playbackController::togglePlayPause,
                                onSkipNext = container.playbackController::skipNext,
                                compact = false,
                            )
                        }
                        NicheeBottomBar(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                        )
                    }
                },
            ) { innerPadding ->
                tabContent(
                    Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding()),
                )
            }
        }

        // Pure opaque slide transition shared with LyricsPanel via OverlaySheetVisibility
        OverlaySheetVisibility(
            visible = isNowPlayingOpen && playbackState.currentTrack != null,
        ) {
            NowPlayingScreen(
                playbackState = playbackState,
                positionStateFlow = container.playbackController.positionState,
                onDismiss = {
                    isNowPlayingOpen = false
                },
                onTogglePlayPause = container.playbackController::togglePlayPause,
                onSkipNext = container.playbackController::skipNext,
                onSkipPrevious = container.playbackController::skipPrevious,
                onSeekTo = container.playbackController::seekTo,
                onToggleShuffle = container.playbackController::toggleShuffle,
                onCycleRepeat = container.playbackController::cycleRepeatMode,
                onSelectQueueIndex = container.playbackController::playQueueIndex,
                onMoveQueueItem = container.playbackController::moveQueueItem,
                onRemoveQueueIndex = container.playbackController::removeFromQueue,
                onOpenAudioOutputInfo = {
                    isNowPlayingOpen = false
                    selectedTab = MainTab.MENU
                },
                onLoadLyrics = { track, forceRefresh ->
                    container.lyricsRepository.loadLyrics(track, forceRefresh)
                },
                onSearchLyrics = { query ->
                    container.lyricsRepository.searchManual(query)
                },
                onSelectLyricsCandidate = { trackId, candidate ->
                    container.lyricsRepository.applyManualCandidate(trackId, candidate)
                },
            )
        }
    }
}

@Composable
private fun AudioPermissionScreen(onGrantClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.permission_audio_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.permission_audio_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
        )
        Button(onClick = onGrantClick) {
            Text(text = stringResource(R.string.permission_audio_grant))
        }
    }
}

private inline fun <reified T : ViewModel> singleViewModelFactory(
    crossinline creator: () -> T,
): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <VM : ViewModel> create(modelClass: Class<VM>): VM = creator() as VM
}
