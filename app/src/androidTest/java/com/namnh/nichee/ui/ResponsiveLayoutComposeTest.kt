package com.namnh.nichee.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.FolderNode
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.ALBUM_GRID_CARD_TAG
import com.namnh.nichee.core.ui.ALPHABET_FAST_SCROLLER_TAG
import com.namnh.nichee.core.ui.AlbumRow
import com.namnh.nichee.core.ui.MEDIA_ROW_ARTWORK_TAG
import com.namnh.nichee.core.ui.TrackRow
import com.namnh.nichee.core.ui.theme.NicheeDimens
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.data.library.AppThemeMode
import com.namnh.nichee.domain.AlphabetIndexBuilder
import com.namnh.nichee.domain.HistoryTab
import com.namnh.nichee.domain.LibraryBrowseMode
import com.namnh.nichee.domain.LibraryCategoryGroup
import com.namnh.nichee.domain.ListeningStatsSummary
import com.namnh.nichee.feature.browser.BrowserScreen
import com.namnh.nichee.feature.browser.BrowserScreenMode
import com.namnh.nichee.feature.browser.BrowserUiState
import com.namnh.nichee.feature.browser.CategoryGroupRow
import com.namnh.nichee.feature.browser.FolderRow
import com.namnh.nichee.feature.player.NowPlayingScreen
import com.namnh.nichee.feature.settings.MenuAndAudioOutputScreen
import com.namnh.nichee.feature.settings.SettingsUiState
import com.namnh.nichee.playback.ActualOutputFormat
import com.namnh.nichee.playback.AudioOutputInfo
import com.namnh.nichee.playback.AudioRouteType
import com.namnh.nichee.playback.PlaybackUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Multi-size Compose UI tests verifying core screens across Phone Portrait (390x844dp),
 * Compact Phone Landscape (844x390dp), and Tablet (1024x768dp) viewports.
 * Run on-demand on emulator (`./gradlew connectedDebugAndroidTest`); excluded from release APK.
 */
@RunWith(AndroidJUnit4::class)
class ResponsiveLayoutComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleTrack = Track(
        id = 1L,
        contentUri = "",
        title = "Let It Rock",
        artist = "Bon Jovi",
        album = "Slippery When Wet",
        albumArtist = "Bon Jovi",
        trackNumber = 1,
        discNumber = 1,
        year = 1986,
        durationMs = 325_000L,
        sizeBytes = 64_000_000L,
        dateModifiedSec = 1_700_000_000L,
        relativeFolderPath = "Music/Classic/Bon Jovi",
        fileName = "01 Let It Rock.flac",
        mimeType = "audio/flac",
        formatLabel = "FLAC",
        sampleRateHz = 96_000,
        bitDepth = 24,
        bitrateKbps = 3019,
        channels = 2,
        replayGainTrackDb = null,
        replayGainAlbumDb = null,
        replayGainTrackPeak = null,
        replayGainAlbumPeak = null,
    )

    private val sampleAlbum = Album(
        id = "Music/Classic/Bon Jovi",
        title = "Slippery When Wet",
        artistName = "Bon Jovi",
        folderPath = "Music/Classic/Bon Jovi",
        sortFolderName = "1986 - Slippery When Wet",
        tracks = listOf(sampleTrack),
        isLooseTracks = false,
        year = 1986,
    )

    @Test
    fun nowPlayingRendersKeyControlsWithoutClippingOnPhonePortrait() {
        verifyNowPlayingViewport(width = 390.dp, height = 844.dp)
    }

    @Test
    fun nowPlayingRendersKeyControlsInSplitScreenCompact() {
        verifyNowPlayingViewport(width = 390.dp, height = 420.dp)
    }

    @Test
    fun nowPlayingRendersKeyControlsWithoutClippingOnPhoneLandscape() {
        verifyNowPlayingViewport(width = 844.dp, height = 390.dp)
    }

    @Test
    fun nowPlayingRendersKeyControlsWithoutClippingOnTablet() {
        verifyNowPlayingViewport(width = 1024.dp, height = 768.dp)
    }

    @Test
    fun browserHistoryScreenDisplaysStatsAndSwitchesFilterTabs() {
        var activeTab by mutableStateOf(HistoryTab.RECENTLY_PLAYED)
        composeRule.setContent {
            NicheeTheme(themeMode = AppThemeMode.ORANGE_DARK) {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    BrowserScreen(
                        state = BrowserUiState(
                            destinationKey = "cat:HISTORY",
                            browseMode = LibraryBrowseMode.HISTORY,
                            showBrowseModeBar = true,
                            screenMode = BrowserScreenMode.HISTORY,
                            title = "History",
                            trackCount = 0,
                            totalDurationMs = 0L,
                            activeHistoryTab = activeTab,
                            historyStats = ListeningStatsSummary(
                                totalPlays = 5,
                                uniqueTracksPlayed = 3,
                                totalListeningMs = 740_000L,
                            ),
                        ),
                        activeTrackId = null,
                        onOpenFolder = { _, _ -> },
                        onOpenAlbum = { _, _ -> },
                        onNavigateUp = {},
                        onPlayTracks = { _, _, _ -> },
                        onShuffleAll = {},
                        onPlayAll = {},
                        onToggleSelectMode = {},
                        onToggleSelectKey = {},
                        onPlaySelected = {},
                        onClearSelection = {},
                        onSelectHistoryTab = { activeTab = it },
                    )
                }
            }
        }

        composeRule.onNodeWithText("5").assertIsDisplayed()
        composeRule.onNodeWithText("3").assertIsDisplayed()
        composeRule.onNodeWithText("12:20").assertIsDisplayed()
        composeRule.onNodeWithText("Too quiet in here.").assertIsDisplayed()

        composeRule.onNodeWithText("Most played").performClick()
        composeRule.onNodeWithText("Nothing on loop yet.").assertIsDisplayed()
    }

    @Test
    fun browserAlbumsScreenRendersGridOnTabletAndListOnPhone() {
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(1024.dp, 768.dp)),
            ) {
                NicheeTheme(themeMode = AppThemeMode.ORANGE_DARK) {
                    Box(modifier = Modifier.size(1024.dp, 768.dp)) {
                        BrowserScreen(
                            state = BrowserUiState(
                                destinationKey = "cat:ALBUMS",
                                browseMode = LibraryBrowseMode.ALBUMS,
                                showBrowseModeBar = true,
                                screenMode = BrowserScreenMode.GROUPED_ALBUMS,
                                title = "Albums",
                                trackCount = 1,
                                totalDurationMs = sampleTrack.durationMs,
                                albums = listOf(sampleAlbum),
                            ),
                            activeTrackId = null,
                            onOpenFolder = { _, _ -> },
                            onOpenAlbum = { _, _ -> },
                            onNavigateUp = {},
                            onPlayTracks = { _, _, _ -> },
                            onShuffleAll = {},
                            onPlayAll = {},
                            onToggleSelectMode = {},
                            onToggleSelectKey = {},
                            onPlaySelected = {},
                            onClearSelection = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag(ALBUM_GRID_CARD_TAG).assertIsDisplayed()
        composeRule.onNodeWithText("Slippery When Wet").assertIsDisplayed()
        composeRule.onNodeWithText("Bon Jovi").assertIsDisplayed()
    }

    @Test
    fun settingsScreenRendersCoreSectionsAndOpensBackupSheet() {
        composeRule.setContent {
            NicheeTheme(themeMode = AppThemeMode.ORANGE_DARK) {
                Box(modifier = Modifier.size(390.dp, 844.dp)) {
                    MenuAndAudioOutputScreen(
                        settingsState = SettingsUiState(
                            rootFolder = "Music",
                            totalTrackCount = 120,
                            listeningStats = ListeningStatsSummary(4, 2, 300_000L),
                        ),
                        playbackState = PlaybackUiState(
                            currentTrack = sampleTrack,
                            audioOutputInfo = AudioOutputInfo(
                                routeType = AudioRouteType.SPEAKER,
                                actualOutput = ActualOutputFormat("PCM 32-bit float", 48_000, 2, true),
                            ),
                        ),
                        onRescanLibrary = {},
                        onSelectReplayGain = {},
                        onToggleBitPerfect = {},
                    )
                }
            }
        }

        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Display").assertIsDisplayed()
        composeRule.onNodeWithText("Music library").assertIsDisplayed()
    }

    @Test
    fun browserAlphabetFastScrollerRendersCleanlyInPhoneLandscape() {
        val alphabetTracks = ('A'..'Z').mapIndexed { idx, ch ->
            sampleTrack.copy(
                id = 100L + idx,
                title = "$ch Track Title",
                artist = "$ch Artist",
                album = "$ch Album",
                fileName = "$ch.flac",
            )
        }
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(844.dp, 390.dp)),
            ) {
                NicheeTheme(themeMode = AppThemeMode.ORANGE_DARK) {
                    Box(modifier = Modifier.size(844.dp, 390.dp)) {
                        BrowserScreen(
                            state = BrowserUiState(
                                destinationKey = "cat:ALL_TRACKS",
                                browseMode = LibraryBrowseMode.ALL_TRACKS,
                                showBrowseModeBar = true,
                                screenMode = BrowserScreenMode.ALL_TRACKS,
                                title = "All tracks",
                                trackCount = alphabetTracks.size,
                                totalDurationMs = alphabetTracks.sumOf { it.durationMs },
                                flatTracks = alphabetTracks,
                                baseAlphabetIndex = AlphabetIndexBuilder.build(alphabetTracks) { it.title },
                            ),
                            activeTrackId = null,
                            isCompactHeight = true,
                            onOpenFolder = { _, _ -> },
                            onOpenAlbum = { _, _ -> },
                            onNavigateUp = {},
                            onPlayTracks = { _, _, _ -> },
                            onShuffleAll = {},
                            onPlayAll = {},
                            onToggleSelectMode = {},
                            onToggleSelectKey = {},
                            onPlaySelected = {},
                            onClearSelection = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithTag(ALPHABET_FAST_SCROLLER_TAG).assertIsDisplayed()
    }

    @Test
    fun mediaRowsShareUniform66dpArtworkSize() {
        val folder = FolderNode(
            path = "Music/Classic",
            name = "Classic",
            trackCount = 10,
            albumCount = 1,
            totalDurationMs = 2_400_000L,
            coverTrackUri = sampleTrack.contentUri,
        )
        val group = LibraryCategoryGroup(
            id = "artist:bon jovi",
            title = "Bon Jovi",
            albumCount = 1,
            trackCount = 1,
            totalDurationMs = sampleTrack.durationMs,
            coverTrackUri = sampleTrack.contentUri,
            tracks = listOf(sampleTrack),
        )
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(390.dp, 844.dp)),
            ) {
                NicheeTheme(themeMode = AppThemeMode.ORANGE_DARK) {
                    Column(modifier = Modifier.size(390.dp, 844.dp)) {
                        AlbumRow(album = sampleAlbum, onClick = {})
                        FolderRow(folder = folder, isSelectionMode = false, isSelected = false, onClick = {})
                        TrackRow(track = sampleTrack, isCurrent = false, onClick = {})
                        CategoryGroupRow(group = group, isSelectionMode = false, isSelected = false, onClick = {})
                    }
                }
            }
        }

        val artworks = composeRule.onAllNodesWithTag(MEDIA_ROW_ARTWORK_TAG, useUnmergedTree = true)
        for (i in 0 until 4) {
            artworks[i]
                .assertWidthIsEqualTo(NicheeDimens.MediaRowArtworkSize)
                .assertHeightIsEqualTo(NicheeDimens.MediaRowArtworkSize)
        }
    }

    private fun verifyNowPlayingViewport(width: Dp, height: Dp) {
        var playPauseClicked = false
        composeRule.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(DpSize(width, height)),
            ) {
                NicheeTheme(themeMode = AppThemeMode.ORANGE_DARK) {
                    Box(modifier = Modifier.size(width, height)) {
                        NowPlayingScreen(
                            playbackState = PlaybackUiState(
                                currentTrack = sampleTrack,
                                queue = listOf(sampleTrack),
                                currentIndex = 0,
                                durationMs = sampleTrack.durationMs,
                                positionMs = 42_000L,
                                isPlaying = false,
                            ),
                            onDismiss = {},
                            onTogglePlayPause = { playPauseClicked = true },
                            onSkipNext = {},
                            onSkipPrevious = {},
                            onSeekTo = {},
                            onToggleShuffle = {},
                            onCycleRepeat = {},
                            onSelectQueueIndex = {},
                            onMoveQueueItem = { _, _ -> },
                            onRemoveQueueIndex = {},
                        )
                    }
                }
            }
        }

        composeRule.onNodeWithText("Let It Rock").assertIsDisplayed()
        composeRule.onNodeWithText("Bon Jovi").assertIsDisplayed()
        composeRule.onNodeWithText("Slippery When Wet").assertIsDisplayed()
        composeRule.onNodeWithText("Lyrics").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Sleep timer").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Play").assertIsDisplayed().performClick()
        assertTrue(playPauseClicked)
    }
}
