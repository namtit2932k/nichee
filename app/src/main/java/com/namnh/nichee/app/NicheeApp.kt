package com.namnh.nichee.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.ReportDrawnWhen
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.DoubleTapTracker
import com.namnh.nichee.core.ui.LocalHapticFeedbackEnabled
import com.namnh.nichee.core.ui.MainTab
import com.namnh.nichee.core.ui.NicheeBottomBar
import com.namnh.nichee.core.ui.NicheeNavigationRail
import com.namnh.nichee.core.ui.NoOpHapticFeedback
import com.namnh.nichee.core.ui.OverlaySheetVisibility
import com.namnh.nichee.core.ui.albumCoverCacheKey
import com.namnh.nichee.core.ui.resolveAlbumAmbientAccentArgb
import com.namnh.nichee.data.lyrics.LyricsCandidate
import com.namnh.nichee.domain.LiveListeningSession
import com.namnh.nichee.domain.LyricsDocument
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
import com.namnh.nichee.playback.AudioOutputInfo
import com.namnh.nichee.playback.PlaybackUiState
import com.namnh.nichee.playback.SleepTimerController
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private fun requiredAudioPermission(): String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    Manifest.permission.READ_MEDIA_AUDIO
} else {
    Manifest.permission.READ_EXTERNAL_STORAGE
}

@Composable
fun NicheeApp(
    container: AppContainer,
    currentLanguage: AppLanguage = AppLanguage.ENGLISH,
    onChangeLanguage: (AppLanguage) -> Unit = {},
    openNowPlayingNonce: Int = 0,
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

    val hapticFeedbackEnabled by container.libraryPreferences.hapticFeedbackEnabled
        .collectAsStateWithLifecycle(initialValue = true)
    val systemHaptic = LocalHapticFeedback.current
    val effectiveHaptic = remember(hapticFeedbackEnabled, systemHaptic) {
        if (hapticFeedbackEnabled) systemHaptic else NoOpHapticFeedback
    }

    CompositionLocalProvider(
        LocalHapticFeedback provides effectiveHaptic,
        LocalHapticFeedbackEnabled provides hapticFeedbackEnabled,
    ) {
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
                    openNowPlayingNonce = openNowPlayingNonce,
                )
            }
        }
    }
}

@Composable
private fun NicheeMainContent(
    container: AppContainer,
    currentLanguage: AppLanguage,
    onChangeLanguage: (AppLanguage) -> Unit,
    openNowPlayingNonce: Int = 0,
) {
    val looseLabel = stringResource(R.string.loose_tracks_label)
    val browserLabels = BrowserLocalizedLabels(
        looseTracks = looseLabel,
        favorites = stringResource(R.string.browse_mode_favorites),
        playlists = stringResource(R.string.browse_mode_playlists),
        history = stringResource(R.string.browse_mode_history),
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
        factory = remember(container) {
            singleViewModelFactory {
                BrowserViewModel(
                    libraryRepository = container.libraryRepository,
                    playlistRepository = container.playlistRepository,
                    playHistoryRepository = container.playHistoryRepository,
                    favoritesRepository = container.favoritesRepository,
                    initialLabels = browserLabels,
                    defaultDispatcher = container.defaultDispatcher,
                )
            }
        },
    )
    val searchViewModel: SearchViewModel = viewModel(
        factory = remember(container) {
            singleViewModelFactory {
                SearchViewModel(
                    libraryRepository = container.libraryRepository,
                    initialLooseTracksLabel = looseLabel,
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
                    playHistoryRepository = container.playHistoryRepository,
                    backupRestoreRepository = container.backupRestoreRepository,
                    diagnosticsExportRepository = container.diagnosticsExportRepository,
                    defaultDispatcher = container.defaultDispatcher,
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

    // Push updated localized labels into existing ViewModels instead of leaking new instances per language.
    LaunchedEffect(browserLabels) {
        browserViewModel.updateLabels(browserLabels)
    }
    LaunchedEffect(looseLabel) {
        searchViewModel.updateLooseTracksLabel(looseLabel)
    }

    // Only playbackState lives at the root; each tab collects its own ViewModel state in an isolated scope.
    val playbackState by container.playbackController.state.collectAsStateWithLifecycle()
    val appContext = LocalContext.current
    val dynamicAmbientEnabled by container.libraryPreferences.dynamicAmbientColorEnabled
        .collectAsStateWithLifecycle(initialValue = true)
    // Pre-warm the tiny 36x36 ambient accent cache while browsing/listening so opening Now Playing
    // displays the exact album glow immediately on Frame 0 with zero theme-color flash.
    val currentTrackForAmbient = playbackState.currentTrack
    LaunchedEffect(
        currentTrackForAmbient?.contentUri,
        currentTrackForAmbient?.albumCoverCacheKey(),
        dynamicAmbientEnabled,
    ) {
        if (dynamicAmbientEnabled && currentTrackForAmbient != null) {
            resolveAlbumAmbientAccentArgb(
                context = appContext,
                trackUri = currentTrackForAmbient.contentUri,
                cacheKey = currentTrackForAmbient.albumCoverCacheKey(),
            )
        }
    }

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.LIBRARY) }
    var isNowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    var lastHandledOpenNowPlayingNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(openNowPlayingNonce, playbackState.currentTrack != null) {
        if (openNowPlayingNonce > lastHandledOpenNowPlayingNonce && playbackState.currentTrack != null) {
            lastHandledOpenNowPlayingNonce = openNowPlayingNonce
            isNowPlayingOpen = true
        }
    }
    var libraryResetNonce by remember { mutableIntStateOf(0) }
    val tabDoubleTapTracker = remember { DoubleTapTracker<MainTab>() }
    val handleSelectTab: (MainTab) -> Unit = { tab ->
        if (tab != selectedTab) {
            tabDoubleTapTracker.reset()
            selectedTab = tab
        } else if (tab == MainTab.LIBRARY && tabDoubleTapTracker.registerTap(MainTab.LIBRARY)) {
            browserViewModel.resetToFoldersRoot()
            libraryResetNonce++
        }
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val dismissKeyboard: () -> Unit = remember(focusManager, keyboardController) {
        {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    LaunchedEffect(selectedTab, isNowPlayingOpen) {
        if (selectedTab != MainTab.SEARCH || isNowPlayingOpen) {
            dismissKeyboard()
        }
    }

    // Smart incremental sync on launch: skips completely if MediaStore generation is unchanged.
    LaunchedEffect(container) {
        container.libraryRepository.scanIfNeeded()
    }

    // Keep MediaController catalog synced off Compose state and restore last played session once connected.
    LaunchedEffect(container) {
        val connectedFlow = container.playbackController.state
            .map { it.isConnected }
            .distinctUntilChanged()
        combine(
            container.libraryRepository.allTracksFlow,
            connectedFlow,
        ) { tracks, connected -> tracks to connected }.collect { (tracks, connected) ->
            if (tracks.isNotEmpty()) {
                container.playbackController.updateTrackCatalog(tracks)
                if (connected && !container.playbackController.hasRestoredSession) {
                    val snapshot = container.libraryPreferences.lastPlaybackSnapshot.first()
                    container.playbackController.restoreLastSessionIfEmpty(snapshot, tracks)
                }
            }
        }
    }

    val handleTrackTap: (List<Track>, Int, Boolean) -> Unit = remember(container) {
        { tracks, idx, shuffle ->
            val tapped = tracks.getOrNull(idx)
            val currentId = container.playbackController.state.value.currentTrack?.id
            if (!shuffle && tapped != null && tapped.id == currentId) {
                // Tapping the currently active track opens Now Playing without restarting from 0:00
                isNowPlayingOpen = true
            } else {
                container.playbackController.playQueue(tracks, idx, shuffle)
                isNowPlayingOpen = true
            }
        }
    }
    val handlePlaylistTrackTap: (Long, List<Track>, Int) -> Unit = remember(container) {
        { playlistId, tracks, idx ->
            val tapped = tracks.getOrNull(idx)
            val currentId = container.playbackController.state.value.currentTrack?.id
            if (tapped != null &&
                tapped.id == currentId &&
                container.playbackController.isPlayingPlaylist(playlistId)
            ) {
                isNowPlayingOpen = true
            } else {
                container.playbackController.playQueue(
                    tracks = tracks,
                    startIndex = idx,
                    shuffle = false,
                    sourcePlaylistId = playlistId,
                )
                isNowPlayingOpen = true
            }
        }
    }
    val onLoadLyrics: suspend (Track, Boolean) -> LyricsDocument? = remember(container) {
        { track, forceRefresh -> container.lyricsRepository.loadLyrics(track, forceRefresh) }
    }
    val onSearchLyrics: suspend (String) -> List<LyricsCandidate> = remember(container) {
        { query -> container.lyricsRepository.searchManual(query) }
    }
    val onSelectLyricsCandidate: suspend (Track, LyricsCandidate) -> LyricsDocument? = remember(container) {
        { track, candidate -> container.lyricsRepository.applyManualCandidate(track, candidate) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // Side NavigationRail for landscape phones & landscape tablets; full-bleed BottomBar for portrait phones & portrait tablets
        val useNavigationRail = maxWidth >= 600.dp && maxWidth > maxHeight
        val isCompactHeight = maxHeight < 500.dp
        val isTabletViewport = maxWidth >= 720.dp && !isCompactHeight
        val foregroundListPlaying = playbackState.isPlaying && !isNowPlayingOpen

        val tabContent: @Composable (Modifier) -> Unit = { contentModifier ->
            Box(modifier = contentModifier) {
                when (selectedTab) {
                    MainTab.LIBRARY -> LibraryTabHost(
                        browserViewModel = browserViewModel,
                        activeTrackId = playbackState.currentTrack?.id,
                        isPlaying = foregroundListPlaying,
                        isCompactHeight = isCompactHeight,
                        libraryResetNonce = libraryResetNonce,
                        liveListeningSessionFlow = container.playHistoryRepository.liveSessionFlow,
                        inFlightListeningDeltaFlow = container.playHistoryRepository.inFlightDeltaMsFlow,
                        onPlayTracks = handleTrackTap,
                        onPlayNext = container.playbackController::enqueuePlayNext,
                        onAddToQueue = container.playbackController::enqueueAtEnd,
                        onPlayPlaylistTracks = handlePlaylistTrackTap,
                        onAddTracksToPlaylist = { playlistId, tracks ->
                            browserViewModel.addTracksToPlaylist(playlistId, tracks)
                            container.playbackController.appendTracksIfPlayingPlaylist(playlistId, tracks)
                        },
                        onShuffleAll = {
                            browserViewModel.resolveTracksForCurrentScopeAsync { tracks, playlistId ->
                                container.playbackController.playQueue(
                                    tracks = tracks,
                                    startIndex = 0,
                                    shuffle = true,
                                    sourcePlaylistId = playlistId,
                                )
                            }
                        },
                        onPlayAll = {
                            browserViewModel.resolveTracksForCurrentScopeAsync { tracks, playlistId ->
                                container.playbackController.playQueue(
                                    tracks = tracks,
                                    startIndex = 0,
                                    shuffle = false,
                                    sourcePlaylistId = playlistId,
                                )
                            }
                        },
                        onPlaySelected = {
                            browserViewModel.resolveSelectedTracksAsync { selected ->
                                if (selected.isNotEmpty()) {
                                    container.playbackController.playQueue(selected, startIndex = 0, shuffle = false)
                                    browserViewModel.clearSelection()
                                }
                            }
                        },
                    )

                    MainTab.EQUALIZER -> EqualizerTabHost(
                        equalizerViewModel = equalizerViewModel,
                        bitPerfectEnabledFlow = container.libraryPreferences.bitPerfectEnabled,
                        audioOutputInfo = playbackState.audioOutputInfo,
                        isCompactHeight = isCompactHeight,
                    )

                    MainTab.SEARCH -> SearchTabHost(
                        searchViewModel = searchViewModel,
                        favoritesFlow = container.favoritesRepository.favoriteKeysFlow,
                        activeTrackId = playbackState.currentTrack?.id,
                        isPlaying = foregroundListPlaying,
                        isCompactHeight = isCompactHeight,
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

                    MainTab.MENU -> MenuTabHost(
                        settingsViewModel = settingsViewModel,
                        equalizerViewModel = equalizerViewModel,
                        playbackState = playbackState,
                        sleepTimerController = container.sleepTimerController,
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
                    onSelectTab = handleSelectTab,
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
                            onSkipPrevious = container.playbackController::skipPrevious,
                            compact = isCompactHeight,
                            tabletFloating = isTabletViewport,
                            active = !isNowPlayingOpen,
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
                                onSkipPrevious = container.playbackController::skipPrevious,
                                compact = isCompactHeight,
                                tabletFloating = isTabletViewport,
                                active = !isNowPlayingOpen,
                            )
                        }
                        NicheeBottomBar(
                            selectedTab = selectedTab,
                            onSelectTab = handleSelectTab,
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
            val favoriteKeys by container.favoritesRepository.favoriteKeysFlow
                .collectAsStateWithLifecycle(initialValue = emptySet())
            val currentTrackKey = playbackState.currentTrack?.stableKey.orEmpty()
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
                onOpenArtist = { track ->
                    isNowPlayingOpen = false
                    browserViewModel.openArtistForTrack(track)
                    selectedTab = MainTab.LIBRARY
                },
                onOpenAlbum = { track ->
                    isNowPlayingOpen = false
                    browserViewModel.openAlbumForTrack(track)
                    selectedTab = MainTab.LIBRARY
                },
                onLoadLyrics = onLoadLyrics,
                onSearchLyrics = onSearchLyrics,
                onSelectLyricsCandidate = onSelectLyricsCandidate,
                sleepTimerStateFlow = container.sleepTimerController.state,
                sleepTimerRemainingMsProvider = container.sleepTimerController::remainingMs,
                onSelectSleepTimerMinutes = container.sleepTimerController::startCountdown,
                onSelectSleepTimerSeconds = container.sleepTimerController::startCountdownSeconds,
                onSelectSleepTimerEndOfTrack = container.sleepTimerController::startEndOfTrack,
                onCancelSleepTimer = container.sleepTimerController::cancel,
                isFavorite = currentTrackKey.isNotEmpty() && currentTrackKey in favoriteKeys,
                onToggleFavorite = { track -> browserViewModel.toggleFavorite(track.stableKey) },
                dynamicAmbientColorEnabled = dynamicAmbientEnabled,
                onScrubbingChanged = { scrubbing -> container.userScrubbingFlow.value = scrubbing },
            )
        }
    }
}

@Composable
private fun LibraryTabHost(
    browserViewModel: BrowserViewModel,
    activeTrackId: Long?,
    isPlaying: Boolean,
    isCompactHeight: Boolean,
    libraryResetNonce: Int,
    liveListeningSessionFlow: StateFlow<LiveListeningSession>,
    inFlightListeningDeltaFlow: StateFlow<Long>,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (List<Track>) -> Unit,
    onAddToQueue: (List<Track>) -> Unit,
    onPlayPlaylistTracks: (Long, List<Track>, Int) -> Unit,
    onAddTracksToPlaylist: (Long, List<Track>) -> Unit,
    onShuffleAll: () -> Unit,
    onPlayAll: () -> Unit,
    onPlaySelected: () -> Unit,
) {
    val browserState by browserViewModel.uiState.collectAsStateWithLifecycle()
    // Report TTFD to Android once library items (or final empty state) finish rendering (M15 H-07).
    ReportDrawnWhen { browserState.trackCount > 0 || !browserState.scanProgress.isScanning }
    BrowserScreen(
        state = browserState,
        activeTrackId = activeTrackId,
        isPlaying = isPlaying,
        isCompactHeight = isCompactHeight,
        onOpenFolder = browserViewModel::openFolder,
        onOpenAlbum = browserViewModel::openAlbum,
        onNavigateUp = { anchor -> browserViewModel.navigateUp(anchor) },
        onPlayTracks = onPlayTracks,
        onPlayNext = onPlayNext,
        onAddToQueue = onAddToQueue,
        onToggleFavorite = browserViewModel::toggleFavorite,
        onResolveFolderTracks = browserViewModel::resolveFolderTracks,
        onResolveFolderTracksAsync = browserViewModel::resolveFolderTracksAsync,
        onShuffleAll = onShuffleAll,
        onPlayAll = onPlayAll,
        onToggleSelectMode = browserViewModel::toggleSelectionMode,
        onToggleSelectKey = browserViewModel::toggleSelectItem,
        onPlaySelected = onPlaySelected,
        onClearSelection = browserViewModel::clearSelection,
        onSelectSortMode = browserViewModel::selectSortMode,
        onSelectBrowseMode = browserViewModel::selectBrowseMode,
        onOpenCategoryGroup = browserViewModel::openCategoryGroup,
        onExcludeFolder = browserViewModel::excludeFolder,
        onRenameFolder = browserViewModel::renameFolder,
        onResetFolderName = browserViewModel::resetFolderName,
        onSaveAlbumMetadata = browserViewModel::saveAlbumMetadata,
        onResetAlbumMetadata = browserViewModel::resetAlbumMetadata,
        onSaveTrackMetadata = browserViewModel::saveTrackMetadata,
        onResetTrackMetadata = browserViewModel::resetTrackMetadata,
        onOpenPlaylist = browserViewModel::openPlaylist,
        onPlayPlaylistTracks = onPlayPlaylistTracks,
        onCreatePlaylist = browserViewModel::createPlaylist,
        onRenamePlaylist = browserViewModel::renamePlaylist,
        onDeletePlaylist = browserViewModel::deletePlaylist,
        onAddTracksToPlaylist = onAddTracksToPlaylist,
        onRemovePlaylistTrack = browserViewModel::removePlaylistTrack,
        onRemoveSelectedPlaylistEntries = browserViewModel::removeSelectedPlaylistEntries,
        onResolveSelectedTracks = browserViewModel::resolveSelectedTracks,
        onResolveSelectedTracksAsync = browserViewModel::resolveSelectedTracksAsync,
        onImportM3u = browserViewModel::importM3u,
        onDismissM3uImportOutcome = browserViewModel::dismissM3uImportOutcome,
        onSelectHistoryTab = browserViewModel::selectHistoryTab,
        onClearListeningHistory = browserViewModel::clearListeningHistory,
        liveListeningSessionFlow = liveListeningSessionFlow,
        inFlightListeningDeltaFlow = inFlightListeningDeltaFlow,
        libraryResetNonce = libraryResetNonce,
    )
}

@Composable
private fun EqualizerTabHost(
    equalizerViewModel: EqualizerViewModel,
    bitPerfectEnabledFlow: kotlinx.coroutines.flow.Flow<Boolean>,
    audioOutputInfo: AudioOutputInfo,
    isCompactHeight: Boolean,
) {
    val equalizerState by equalizerViewModel.uiState.collectAsStateWithLifecycle()
    val bitPerfectEnabled by bitPerfectEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    EqualizerScreen(
        uiState = equalizerState,
        audioOutputInfo = audioOutputInfo,
        bitPerfectSettingEnabled = bitPerfectEnabled,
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
}

@Composable
private fun SearchTabHost(
    searchViewModel: SearchViewModel,
    favoritesFlow: kotlinx.coroutines.flow.Flow<Set<String>>,
    activeTrackId: Long?,
    isPlaying: Boolean,
    isCompactHeight: Boolean,
    onOpenAlbum: (com.namnh.nichee.core.model.Album) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
) {
    val searchQuery by searchViewModel.query.collectAsStateWithLifecycle()
    val searchResult by searchViewModel.uiState.collectAsStateWithLifecycle()
    val favoriteKeys by favoritesFlow.collectAsStateWithLifecycle(initialValue = emptySet())
    SearchScreen(
        query = searchQuery,
        result = searchResult,
        activeTrackId = activeTrackId,
        isPlaying = isPlaying,
        favoriteStableKeys = favoriteKeys,
        isCompactHeight = isCompactHeight,
        onQueryChange = searchViewModel::updateQuery,
        onClearQuery = searchViewModel::clearQuery,
        onOpenAlbum = onOpenAlbum,
        onPlayTracks = onPlayTracks,
    )
}

@Composable
private fun MenuTabHost(
    settingsViewModel: SettingsViewModel,
    equalizerViewModel: EqualizerViewModel,
    playbackState: PlaybackUiState,
    sleepTimerController: SleepTimerController,
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
) {
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val equalizerState by equalizerViewModel.uiState.collectAsStateWithLifecycle()
    val sleepTimerState by sleepTimerController.state.collectAsStateWithLifecycle()
    MenuAndAudioOutputScreen(
        settingsState = settingsState,
        playbackState = playbackState,
        onRescanLibrary = settingsViewModel::rescanLibrary,
        onSelectReplayGain = settingsViewModel::setReplayGainMode,
        onToggleCrossfade = settingsViewModel::setCrossfadeEnabled,
        onSelectCrossfadeSeconds = settingsViewModel::setCrossfadeSeconds,
        onToggleBitPerfect = settingsViewModel::setBitPerfectEnabled,
        onToggleBluetoothAutoResume = settingsViewModel::setBluetoothAutoResumeEnabled,
        onToggleOnlineLyrics = settingsViewModel::setOnlineLyricsEnabled,
        onToggleNeteaseLyrics = settingsViewModel::setNeteaseLyricsEnabled,
        onSelectThemeMode = settingsViewModel::setThemeMode,
        onToggleDynamicAmbientColor = settingsViewModel::setDynamicAmbientColorEnabled,
        onToggleGroupSubfoldersAsAlbums = settingsViewModel::setGroupSubfoldersAsAlbums,
        onToggleHapticFeedback = settingsViewModel::setHapticFeedbackEnabled,
        channelBalance = equalizerState.config.normalizedBalance,
        monoAudioEnabled = equalizerState.config.monoEnabled,
        onChangeChannelBalance = equalizerViewModel::setBalance,
        onToggleMonoAudio = equalizerViewModel::setMonoEnabled,
        onFolderPickerOpenChanged = settingsViewModel::setFolderPickerOpen,
        onPreviewRootFolder = settingsViewModel::setPreviewRootFolder,
        onSaveFolderSelection = settingsViewModel::saveFolderSelection,
        currentLanguage = currentLanguage,
        onSelectLanguage = onSelectLanguage,
        sleepTimerState = sleepTimerState,
        sleepTimerRemainingMsProvider = sleepTimerController::remainingMs,
        onSelectSleepTimerMinutes = sleepTimerController::startCountdown,
        onSelectSleepTimerSeconds = sleepTimerController::startCountdownSeconds,
        onSelectSleepTimerEndOfTrack = sleepTimerController::startEndOfTrack,
        onCancelSleepTimer = sleepTimerController::cancel,
        onClearListeningHistory = settingsViewModel::clearListeningHistory,
        onExportBackup = settingsViewModel::exportBackup,
        onImportBackup = settingsViewModel::importBackup,
        onDismissBackupFeedback = settingsViewModel::dismissBackupFeedback,
        onExportDiagnostics = settingsViewModel::exportDiagnostics,
        onDismissDiagnosticsFeedback = settingsViewModel::dismissDiagnosticsFeedback,
    )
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
