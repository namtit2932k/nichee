package com.namnh.nichee.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.DismissibleOverlaySheet
import com.namnh.nichee.core.ui.NicheeMotion
import com.namnh.nichee.core.ui.OverlaySheetVisibility
import com.namnh.nichee.core.ui.PlayPauseCircleButton
import com.namnh.nichee.core.ui.SleepTimerSheet
import com.namnh.nichee.core.ui.TrackArtwork
import com.namnh.nichee.core.ui.albumCoverCacheKey
import com.namnh.nichee.core.ui.peekCachedAlbumAmbientAccentArgb
import com.namnh.nichee.core.ui.rememberDismissibleOverlaySheetState
import com.namnh.nichee.core.ui.rememberSleepTimerBadgeLabel
import com.namnh.nichee.core.ui.resolveAlbumAmbientAccentArgb
import com.namnh.nichee.core.ui.sheetVerticalDismissDrag
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.data.lyrics.LyricsCandidate
import com.namnh.nichee.domain.AlbumAmbientColorExtractor
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.LyricsDocument
import com.namnh.nichee.domain.SleepTimerState
import com.namnh.nichee.playback.PlaybackPositionState
import com.namnh.nichee.playback.PlaybackUiState
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Responsive layout budget for NowPlayingScreen so artwork and controls never clip across
 * small 16:9 phones, 19.5:9 / 20:9 phones, split-screen, landscape phones, and tablets.
 */
internal data class NowPlayingLayoutMetrics(
    val isWide: Boolean,
    val compactControls: Boolean,
    val artworkSizeDp: Float,
)

internal fun computeNowPlayingLayoutMetrics(contentWidthDp: Float, contentHeightDp: Float): NowPlayingLayoutMetrics {
    // Side-by-side layout only when actually horizontal/landscape (never on portrait tablets!)
    val isWide = contentWidthDp >= 600f && contentWidthDp > contentHeightDp
    if (isWide) {
        val compact = contentHeightDp < 440f
        val maxArtByHeight = contentHeightDp * if (compact) 0.80f else 0.78f
        val maxArtByWidth = contentWidthDp * 0.42f
        val artwork = minOf(maxArtByHeight, maxArtByWidth, 500f).coerceAtLeast(120f)
        return NowPlayingLayoutMetrics(
            isWide = true,
            compactControls = compact,
            artworkSizeDp = artwork,
        )
    }
    val compact = contentHeightDp < 580f
    val controlsReserveDp = if (compact) 254f else 318f
    val isPortraitTablet = contentWidthDp >= 600f
    val maxArtWidth = if (isPortraitTablet) minOf(contentWidthDp - 140f, 480f) else contentWidthDp
    val maxArtHeight = if (isPortraitTablet) {
        minOf(contentHeightDp * 0.46f, contentHeightDp - controlsReserveDp)
    } else {
        contentHeightDp - controlsReserveDp
    }
    val artwork = minOf(maxArtWidth, maxArtHeight.coerceAtLeast(140f))
    return NowPlayingLayoutMetrics(
        isWide = false,
        compactControls = compact,
        artworkSizeDp = artwork,
    )
}

/**
 * Gesture-driven full-screen player:
 * - Horizontal artwork pager to glide seamlessly between queue tracks
 * - Swipe down or swipe from left edge (or system Back) to collapse back to the previous screen
 * - Swipe up or tap the bottom Lyrics cue to open the full-screen synced Lyrics sheet
 */
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    positionStateFlow: StateFlow<PlaybackPositionState> = EmptyPositionStateFlow,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSelectQueueIndex: (Int) -> Unit,
    onMoveQueueItem: (Int, Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onOpenArtist: (Track) -> Unit = {},
    onOpenAlbum: (Track) -> Unit = {},
    onLoadLyrics: suspend (Track, Boolean) -> LyricsDocument? = { _, _ -> null },
    onSearchLyrics: suspend (String) -> List<LyricsCandidate> = { emptyList() },
    onSelectLyricsCandidate: suspend (Track, LyricsCandidate) -> LyricsDocument? = { _, _ -> null },
    sleepTimerStateFlow: StateFlow<SleepTimerState> = EmptySleepTimerStateFlow,
    sleepTimerRemainingMsProvider: () -> Long = { 0L },
    onSelectSleepTimerMinutes: (Int) -> Unit = {},
    onSelectSleepTimerSeconds: (Int) -> Unit = {},
    onSelectSleepTimerEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    isFavorite: Boolean = false,
    onToggleFavorite: (Track) -> Unit = {},
    dynamicAmbientColorEnabled: Boolean = true,
    onScrubbingChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val track = playbackState.currentTrack ?: return
    val sleepTimerState by sleepTimerStateFlow.collectAsStateWithLifecycle()
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var isScrubbingWaveform by remember { mutableStateOf(false) }
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)
    LaunchedEffect(isScrubbingWaveform) {
        latestOnScrubbingChanged(isScrubbingWaveform)
    }
    DisposableEffect(Unit) {
        onDispose { latestOnScrubbingChanged(false) }
    }
    val scrubDimState = animateFloatAsState(
        targetValue = if (isScrubbingWaveform) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isScrubbingWaveform) 180 else 250,
            easing = FastOutSlowInEasing,
        ),
        label = "now_playing_scrub_dim",
    )
    var lyricsDoc by remember(track.id) { mutableStateOf<LyricsDocument?>(null) }
    var lyricsLoading by remember(track.id) { mutableStateOf(false) }
    var lyricsReloadNonce by remember(track.id) { mutableIntStateOf(0) }
    var handledReloadNonce by remember(track.id) { mutableIntStateOf(0) }

    // Ephemeral Shuffle/Repeat status shown in the top bar (0dp extra vertical cost, never clipped!)
    var modeFeedbackRes by remember { mutableStateOf<Int?>(null) }
    var modeFeedbackNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(modeFeedbackNonce) {
        if (modeFeedbackNonce > 0) {
            delay(1300L)
            modeFeedbackRes = null
        }
    }
    val triggerModeFeedback: (Int) -> Unit = { resId ->
        modeFeedbackRes = resId
        modeFeedbackNonce++
    }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val sheetState = rememberDismissibleOverlaySheetState(onDismiss = onDismiss)
    val coverCacheKey = track.albumCoverCacheKey()
    val initialCachedAmbient = remember(dynamicAmbientColorEnabled) {
        if (dynamicAmbientColorEnabled) {
            peekCachedAlbumAmbientAccentArgb(track.contentUri, coverCacheKey)
        } else {
            null
        }
    }
    var extractedAmbientArgb by remember { mutableStateOf(initialCachedAmbient) }
    var hasResolvedAmbientOnce by remember(dynamicAmbientColorEnabled) {
        mutableStateOf(!dynamicAmbientColorEnabled || initialCachedAmbient != null)
    }

    LaunchedEffect(track.contentUri, coverCacheKey, dynamicAmbientColorEnabled) {
        if (dynamicAmbientColorEnabled) {
            val cached = peekCachedAlbumAmbientAccentArgb(track.contentUri, coverCacheKey)
            if (cached != null) {
                extractedAmbientArgb = cached
                hasResolvedAmbientOnce = true
            } else {
                extractedAmbientArgb = resolveAlbumAmbientAccentArgb(
                    context = context,
                    trackUri = track.contentUri,
                    cacheKey = coverCacheKey,
                )
                hasResolvedAmbientOnce = true
            }
        } else {
            extractedAmbientArgb = null
            hasResolvedAmbientOnce = true
        }
    }

    val tokens = LocalNicheeThemeTokens.current
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val dynamicPalette = remember(extractedAmbientArgb, isDarkSurface, dynamicAmbientColorEnabled) {
        val raw = extractedAmbientArgb
        if (dynamicAmbientColorEnabled && raw != null) {
            AlbumAmbientColorExtractor.shapeForTheme(raw, isDarkTheme = isDarkSurface)
        } else {
            null
        }
    }
    // While an uncached album's 36x36 color is resolving on first open, keep glow neutral instead of
    // flashing the default theme color for a split second before blooming into the album's hue.
    val targetAmbientGlow = when {
        dynamicPalette != null -> Color(dynamicPalette.primaryGlowArgb)
        dynamicAmbientColorEnabled && !hasResolvedAmbientOnce -> Color.Transparent
        else -> tokens.nowPlayingAmbientGlow
    }
    val targetSecondaryGlow = when {
        dynamicPalette != null -> Color(dynamicPalette.secondaryGlowArgb)
        dynamicAmbientColorEnabled && !hasResolvedAmbientOnce -> Color.Transparent
        else -> tokens.screenTopGlow
    }
    // Keep animated colors as State<Color> and read .value strictly in drawBehind so the 520ms
    // track-skip ambient glow transition causes ZERO recompositions at 120-185 Hz.
    val animatedAmbientGlowState = animateColorAsState(
        targetValue = targetAmbientGlow,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "now_playing_dynamic_ambient",
    )
    val animatedSecondaryGlowState = animateColorAsState(
        targetValue = targetSecondaryGlow,
        animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
        label = "now_playing_dynamic_secondary",
    )

    // Delayed background prefetch: waits 1100ms until cover glide & waveform morph fully settle
    // so track switches stay 100% 120fps silky smooth; if user opens Lyrics earlier, loads immediately.
    LaunchedEffect(track.id, showLyrics, lyricsReloadNonce) {
        val force = lyricsReloadNonce > handledReloadNonce
        if (lyricsDoc == null || force) {
            if (!showLyrics && !force) {
                delay(1100L)
            }
            if (force) {
                handledReloadNonce = lyricsReloadNonce
            }
            if (showLyrics || force) {
                lyricsLoading = true
            }
            lyricsDoc = onLoadLyrics(track, force)
            lyricsLoading = false
        }
    }

    // System back closes Lyrics first, then returns to the previous screen.
    BackHandler(
        onBack = {
            if (showLyrics) {
                showLyrics = false
            } else {
                onDismiss()
            }
        },
    )

    Box(modifier = modifier.fillMaxSize()) {
        DismissibleOverlaySheet(
            state = sheetState,
            enableLeftEdgeDismiss = !showLyrics,
            sheetModifier = Modifier.sheetVerticalDismissDrag(
                state = sheetState,
                enabled = !showLyrics,
                allowUpwardDrag = true,
                onSwipeUpTriggered = { showLyrics = true },
            ),
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawBehind {
                            val ambientGlow = animatedAmbientGlowState.value
                            if (ambientGlow != Color.Transparent) {
                                val topGlow = animatedSecondaryGlowState.value
                                val radialBrush = Brush.radialGradient(
                                    colorStops = arrayOf(
                                        0.0f to ambientGlow.copy(alpha = if (isDarkSurface) 0.90f else 0.76f),
                                        0.46f to topGlow.copy(alpha = if (isDarkSurface) 0.52f else 0.40f),
                                        0.78f to topGlow.copy(alpha = if (isDarkSurface) 0.18f else 0.12f),
                                        1.0f to Color.Transparent,
                                    ),
                                    center = Offset(size.width * 0.5f, size.height * 0.32f),
                                    radius = size.maxDimension * 0.80f,
                                )
                                drawRect(brush = radialBrush)
                            }
                        },
                )
                val isCompactHeight = maxHeight < 500.dp
                val isWideCompact = isCompactHeight && maxWidth >= 600.dp && maxWidth > maxHeight
                val topBarMaxWidth = when {
                    maxWidth >= 900.dp && maxWidth > maxHeight -> 1160.dp
                    maxWidth >= 600.dp -> 760.dp
                    else -> maxWidth
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(top = 0.dp, bottom = if (isCompactHeight) 0.dp else 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Top bar crossfades in-place with locked full-width centering (0px horizontal shift)
                    Box(
                        modifier = Modifier
                            .widthIn(max = topBarMaxWidth)
                            .fillMaxWidth()
                            .height(if (isCompactHeight) 38.dp else 48.dp)
                            .padding(horizontal = 10.dp),
                    ) {
                        SleepTimerTopBarButton(
                            state = sleepTimerState,
                            remainingMsProvider = sleepTimerRemainingMsProvider,
                            compact = isCompactHeight,
                            onClick = { showSleepTimer = true },
                            modifier = Modifier.align(Alignment.CenterStart),
                        )
                        Crossfade(
                            targetState = modeFeedbackRes,
                            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                            label = "now_playing_top_status",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (sleepTimerState.isActive) 96.dp else 88.dp)
                                .align(Alignment.Center),
                        ) { feedbackRes ->
                            val isFeedback = feedbackRes != null
                            Text(
                                text = stringResource(feedbackRes ?: R.string.player_now_playing),
                                style = if (isCompactHeight) {
                                    MaterialTheme.typography.titleSmall
                                } else {
                                    MaterialTheme.typography.titleMedium
                                },
                                color = if (isFeedback) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Row(
                            modifier = Modifier.align(Alignment.CenterEnd),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            FavoriteTopBarButton(
                                isFavorite = isFavorite,
                                compact = isCompactHeight,
                                onClick = {
                                    val nextFav = !isFavorite
                                    triggerModeFeedback(
                                        if (nextFav) {
                                            R.string.favorite_added_feedback
                                        } else {
                                            R.string.favorite_removed_feedback
                                        },
                                    )
                                    onToggleFavorite(track)
                                },
                            )
                            IconButton(
                                onClick = { showQueue = true },
                                modifier = Modifier.size(if (isCompactHeight) 34.dp else 44.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = stringResource(R.string.player_queue),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(if (isCompactHeight) 22.dp else 24.dp),
                                )
                            }
                        }
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        val metrics = computeNowPlayingLayoutMetrics(
                            contentWidthDp = maxWidth.value,
                            contentHeightDp = maxHeight.value,
                        )
                        if (metrics.isWide) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .widthIn(max = 1120.dp)
                                        .fillMaxWidth()
                                        .fillMaxHeight()
                                        .padding(
                                            horizontal = if (isCompactHeight) 14.dp else 32.dp,
                                            vertical = if (isCompactHeight) 2.dp else 8.dp,
                                        ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(
                                        if (isCompactHeight) 18.dp else 44.dp,
                                        Alignment.CenterHorizontally,
                                    ),
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxHeight(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        CoverArtCarousel(
                                            queue = playbackState.queue,
                                            currentIndex = playbackState.currentIndex,
                                            fallbackTrack = track,
                                            onSelectIndex = onSelectQueueIndex,
                                            contentHorizontalPadding = 0.dp,
                                            modifier = Modifier
                                                .size(metrics.artworkSizeDp.dp)
                                                .clipToBounds()
                                                .graphicsLayer {
                                                    val d = scrubDimState.value
                                                    alpha = 1f - d * 0.34f
                                                    val s = 1f - d * 0.025f
                                                    scaleX = s
                                                    scaleY = s
                                                },
                                        )
                                        if (isWideCompact) {
                                            LyricsBounceHint(
                                                onClick = { showLyrics = true },
                                                animate = !showLyrics,
                                                compact = true,
                                                modifier = Modifier
                                                    .padding(top = 2.dp)
                                                    .graphicsLayer { alpha = 1f - scrubDimState.value * 0.65f },
                                            )
                                        }
                                    }
                                    PlayerControlsColumn(
                                        track = track,
                                        playbackState = playbackState,
                                        positionStateFlow = positionStateFlow,
                                        waveformActive = !showLyrics,
                                        compact = metrics.compactControls,
                                        scrubDimState = scrubDimState,
                                        onScrubbingChanged = { isScrubbingWaveform = it },
                                        onTogglePlayPause = onTogglePlayPause,
                                        onSkipNext = onSkipNext,
                                        onSkipPrevious = onSkipPrevious,
                                        onSeekTo = onSeekTo,
                                        onToggleShuffle = onToggleShuffle,
                                        onCycleRepeat = onCycleRepeat,
                                        onModeFeedback = triggerModeFeedback,
                                        onOpenArtist = onOpenArtist,
                                        onOpenAlbum = onOpenAlbum,
                                        modifier = Modifier
                                            .weight(1f)
                                            .widthIn(max = 520.dp),
                                    )
                                }
                            }
                        } else {
                            val maxCoverWidth = (maxWidth - 24.dp).coerceAtLeast(120.dp)
                            val coverSquare = minOf(maxCoverWidth, metrics.artworkSizeDp.dp)
                            val horizontalInset = ((maxWidth - coverSquare) / 2f).coerceAtLeast(12.dp)
                            val isPortraitTablet = maxWidth >= 600.dp
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = if (isPortraitTablet) {
                                    Arrangement.spacedBy(32.dp, Alignment.CenterVertically)
                                } else {
                                    Arrangement.Top
                                },
                            ) {
                                if (!isPortraitTablet) {
                                    Spacer(modifier = Modifier.height(if (metrics.compactControls) 4.dp else 8.dp))
                                }
                                CoverArtCarousel(
                                    queue = playbackState.queue,
                                    currentIndex = playbackState.currentIndex,
                                    fallbackTrack = track,
                                    onSelectIndex = onSelectQueueIndex,
                                    contentHorizontalPadding = if (isPortraitTablet) 0.dp else horizontalInset,
                                    modifier = Modifier
                                        .then(
                                            if (isPortraitTablet) {
                                                Modifier
                                                    .size(coverSquare)
                                                    .clipToBounds()
                                            } else {
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(coverSquare)
                                            },
                                        )
                                        .graphicsLayer {
                                            val d = scrubDimState.value
                                            alpha = 1f - d * 0.34f
                                            val s = 1f - d * 0.025f
                                            scaleX = s
                                            scaleY = s
                                        },
                                )
                                if (!isPortraitTablet) {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(0.6f)
                                            .heightIn(min = if (metrics.compactControls) 8.dp else 14.dp),
                                    )
                                }
                                PlayerControlsColumn(
                                    track = track,
                                    playbackState = playbackState,
                                    positionStateFlow = positionStateFlow,
                                    waveformActive = !showLyrics,
                                    compact = metrics.compactControls,
                                    scrubDimState = scrubDimState,
                                    onScrubbingChanged = { isScrubbingWaveform = it },
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSkipNext = onSkipNext,
                                    onSkipPrevious = onSkipPrevious,
                                    onSeekTo = onSeekTo,
                                    onToggleShuffle = onToggleShuffle,
                                    onCycleRepeat = onCycleRepeat,
                                    onModeFeedback = triggerModeFeedback,
                                    onOpenArtist = onOpenArtist,
                                    onOpenAlbum = onOpenAlbum,
                                    modifier = Modifier
                                        .widthIn(max = if (isPortraitTablet) 560.dp else 520.dp)
                                        .fillMaxWidth(),
                                )
                                if (!isPortraitTablet) {
                                    Spacer(
                                        modifier = Modifier
                                            .weight(1.0f)
                                            .heightIn(min = if (metrics.compactControls) 12.dp else 22.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (!isWideCompact) {
                        LyricsBounceHint(
                            onClick = { showLyrics = true },
                            animate = !showLyrics,
                            compact = isCompactHeight,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .padding(
                                    top = if (isCompactHeight) 2.dp else 4.dp,
                                    bottom = if (isCompactHeight) 4.dp else 8.dp,
                                )
                                .graphicsLayer { alpha = 1f - scrubDimState.value * 0.65f },
                        )
                    }
                }
            }
        }

        // Full-screen synced Lyrics overlay reusing the exact same opaque slide transition
        OverlaySheetVisibility(visible = showLyrics) {
            LyricsPanel(
                track = track,
                playbackState = playbackState,
                positionStateFlow = positionStateFlow,
                document = lyricsDoc,
                isLoading = lyricsLoading,
                onDismiss = { showLyrics = false },
                onTogglePlayPause = onTogglePlayPause,
                onSeekTo = onSeekTo,
                onRefresh = { lyricsReloadNonce++ },
                onManualSearch = onSearchLyrics,
                onSelectCandidate = { candidate ->
                    scope.launch {
                        lyricsLoading = true
                        lyricsDoc = onSelectLyricsCandidate(track, candidate)
                        lyricsLoading = false
                    }
                },
                ambientPrimaryGlowProvider = {
                    if (dynamicPalette != null) animatedAmbientGlowState.value else Color.Transparent
                },
                ambientSecondaryGlowProvider = {
                    if (dynamicPalette != null) animatedSecondaryGlowState.value else Color.Transparent
                },
            )
        }
    }

    if (showQueue) {
        QueueBottomSheet(
            queue = playbackState.queue,
            currentIndex = playbackState.currentIndex,
            isPlaying = playbackState.isPlaying,
            onDismiss = { showQueue = false },
            onSelectIndex = { idx ->
                onSelectQueueIndex(idx)
                showQueue = false
            },
            onMoveItem = onMoveQueueItem,
            onRemoveIndex = onRemoveQueueIndex,
        )
    }

    if (showSleepTimer) {
        SleepTimerSheet(
            state = sleepTimerState,
            remainingMsProvider = sleepTimerRemainingMsProvider,
            onSelectMinutes = onSelectSleepTimerMinutes,
            onSelectSeconds = onSelectSleepTimerSeconds,
            onSelectEndOfTrack = onSelectSleepTimerEndOfTrack,
            onCancelTimer = onCancelSleepTimer,
            onDismiss = { showSleepTimer = false },
        )
    }
}

/**
 * Sleep timer button in the Now Playing top bar.
 * Expands smoothly into a pill displaying the live tabular countdown when active, and retracts
 * cleanly back to the standalone moon icon when cancelled or finished.
 */
@Composable
private fun SleepTimerTopBarButton(
    state: SleepTimerState,
    remainingMsProvider: () -> Long,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badgeLabel = rememberSleepTimerBadgeLabel(
        state = state,
        remainingMsProvider = remainingMsProvider,
    )
    var lastVisibleBadge by remember { mutableStateOf("") }
    if (badgeLabel.isNotEmpty()) {
        lastVisibleBadge = badgeLabel
    }

    val iconTint by animateColorAsState(
        targetValue = if (state.isActive) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "sleep_timer_icon_tint",
    )

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        modifier = modifier
            .height(if (compact) 36.dp else 44.dp)
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(
                start = if (compact) 8.dp else 10.dp,
                end = if (state.isActive) 12.dp else (if (compact) 8.dp else 10.dp),
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Bedtime,
                contentDescription = stringResource(R.string.sleep_timer_title),
                tint = iconTint,
                modifier = Modifier.size(if (compact) 20.dp else 22.dp),
            )
            AnimatedVisibility(
                visible = state.isActive && lastVisibleBadge.isNotEmpty(),
                enter = expandHorizontally(
                    animationSpec = spring(
                        dampingRatio = 0.84f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    expandFrom = Alignment.Start,
                ) + fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing)),
                exit = shrinkHorizontally(
                    animationSpec = spring(
                        dampingRatio = 0.90f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    shrinkTowards = Alignment.Start,
                ) + fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing)),
            ) {
                Text(
                    text = lastVisibleBadge,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        fontSize = if (compact) 12.sp else 13.sp,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

/**
 * Heart toggle button in the Now Playing top bar with spring pop animation (rendered in graphicsLayer)
 * and crisp primary color fill when favorited.
 */
@Composable
private fun FavoriteTopBarButton(
    isFavorite: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val tint by animateColorAsState(
        targetValue = if (isFavorite) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "favorite_heart_tint",
    )
    var pulseTrigger by remember { mutableIntStateOf(0) }
    var pulsing by remember { mutableStateOf(false) }
    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger > 0) {
            pulsing = true
            delay(130L)
            pulsing = false
        }
    }
    val heartScale = animateFloatAsState(
        targetValue = if (pulsing) 1.24f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "favorite_heart_scale",
    )

    IconButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            pulseTrigger++
            onClick()
        },
        modifier = modifier.size(if (compact) 34.dp else 44.dp),
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = stringResource(
                if (isFavorite) R.string.favorite_remove else R.string.favorite_add,
            ),
            tint = tint,
            modifier = Modifier
                .size(if (compact) 20.dp else 22.dp)
                .graphicsLayer {
                    val s = heartScale.value
                    scaleX = s
                    scaleY = s
                },
        )
    }
}

/**
 * Fluid album artwork carousel using HorizontalPager:
 * adjacent covers peek and scale smoothly on horizontal swipe.
 */
@Composable
private fun CoverArtCarousel(
    queue: List<Track>,
    currentIndex: Int,
    fallbackTrack: Track,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    contentHorizontalPadding: androidx.compose.ui.unit.Dp = 12.dp,
) {
    val pages = if (queue.isNotEmpty()) queue else listOf(fallbackTrack)
    val safeIndex = currentIndex.coerceIn(0, pages.lastIndex)
    val latestSafeIndex by rememberUpdatedState(safeIndex)
    val latestPageCount by rememberUpdatedState(pages.size)
    val latestOnSelectIndex by rememberUpdatedState(onSelectIndex)
    val pagerState = rememberPagerState(
        initialPage = safeIndex,
        pageCount = { pages.size },
    )
    var userInitiatedSwipe by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var pendingSyncAfterDrag by remember { mutableStateOf(false) }
    var lastSyncedTrackId by remember { mutableLongStateOf(fallbackTrack.id) }

    // Track real finger drag gestures so programmatic Next/Prev animations NEVER echo back onSelectIndex.
    LaunchedEffect(pagerState.interactionSource) {
        pagerState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    isDragging = true
                    userInitiatedSwipe = true
                }

                is DragInteraction.Stop -> {
                    isDragging = false
                }

                is DragInteraction.Cancel -> {
                    isDragging = false
                    userInitiatedSwipe = false
                }
            }
        }
    }

    // Sync external track changes (Next/Prev buttons or auto-advance) with a calm decelerating glide.
    // Deliberately omits `isDragging` from keys so lifting a finger during a user swipe NEVER
    // cancels `userInitiatedSwipe` or snaps the cover back to the previous page.
    LaunchedEffect(safeIndex, pages.size, fallbackTrack.id) {
        val trackChanged = fallbackTrack.id != lastSyncedTrackId
        if (trackChanged) {
            lastSyncedTrackId = fallbackTrack.id
        }
        if (isDragging) {
            pendingSyncAfterDrag = true
            userInitiatedSwipe = false
            return@LaunchedEffect
        }
        pendingSyncAfterDrag = false
        userInitiatedSwipe = false
        val alreadyGlidingToTarget = pagerState.isScrollInProgress && pagerState.targetPage == safeIndex
        if (!alreadyGlidingToTarget && pagerState.currentPage != safeIndex) {
            val distance = (safeIndex - pagerState.currentPage).absoluteValue
            if (distance > 1 || !trackChanged) {
                pagerState.scrollToPage(safeIndex)
            } else {
                pagerState.animateScrollToPage(
                    page = safeIndex,
                    animationSpec = NicheeMotion.CoverGlideSpec,
                )
            }
        }
    }

    // Only if an external track change happened WHILE the user held their finger down, sync cleanly on release.
    LaunchedEffect(isDragging) {
        if (!isDragging && pendingSyncAfterDrag) {
            pendingSyncAfterDrag = false
            if (pagerState.currentPage != latestSafeIndex && latestSafeIndex in 0 until latestPageCount) {
                pagerState.scrollToPage(latestSafeIndex)
            }
        }
    }

    // Commit user-swiped track cleanly as the crisp fling lands (< 8% remaining) so ExoPlayer's
    // track transition + recomposition never fights the mid-flight deceleration frames.
    LaunchedEffect(pagerState) {
        snapshotFlow {
            Triple(
                isDragging,
                pagerState.currentPage,
                pagerState.currentPageOffsetFraction.absoluteValue < 0.08f || !pagerState.isScrollInProgress,
            )
        }
            .distinctUntilChanged()
            .collect { (dragging, page, nearSettled) ->
                if (!dragging && userInitiatedSwipe && nearSettled) {
                    if (page != latestSafeIndex && page in 0 until latestPageCount) {
                        userInitiatedSwipe = false
                        latestOnSelectIndex(page)
                    } else if (!pagerState.isScrollInProgress) {
                        userInitiatedSwipe = false
                    }
                }
            }
    }

    val flingBehavior = androidx.compose.foundation.pager.PagerDefaults.flingBehavior(
        state = pagerState,
        snapAnimationSpec = NicheeMotion.CoverFlingSnapSpring,
    )

    HorizontalPager(
        state = pagerState,
        key = { page -> "${pages[page].id}_$page" },
        contentPadding = PaddingValues(horizontal = contentHorizontalPadding),
        pageSpacing = 12.dp,
        beyondViewportPageCount = 1,
        flingBehavior = flingBehavior,
        modifier = modifier,
    ) { page ->
        val item = pages[page]
        // Read pagerState offset strictly inside graphicsLayer so HorizontalPager NEVER recomposes
        // per frame during a 580ms cover slide -> pure 120fps GPU RenderThread motion!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pageOffset =
                        ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                    val clamped = pageOffset.coerceIn(0f, 1f)
                    val scale = 1f - clamped * 0.13f
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - clamped * 0.50f
                },
            contentAlignment = Alignment.Center,
        ) {
            TrackArtwork(
                trackUri = item.contentUri,
                contentDescription = item.title,
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(1f),
                shape = RoundedCornerShape(20.dp),
                iconSize = 96.dp,
                cacheKey = item.albumCoverCacheKey(),
                crossfadeMs = 0,
            )
        }
    }
}

@Composable
private fun PlayerControlsColumn(
    track: Track,
    playbackState: PlaybackUiState,
    positionStateFlow: StateFlow<PlaybackPositionState>,
    waveformActive: Boolean,
    compact: Boolean,
    scrubDimState: State<Float>,
    onScrubbingChanged: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onModeFeedback: (Int) -> Unit,
    onOpenArtist: (Track) -> Unit,
    onOpenAlbum: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Strictly fixed-height stationary crossfade so title/subtitle/badge height NEVER shifts
        // vertically across tracks with different scripts, symbols, or missing technical metadata.
        val metadataBlockHeight = if (compact) 84.dp else 114.dp
        val techBadgeHeight = if (compact) 24.dp else 28.dp
        Crossfade(
            targetState = track,
            animationSpec = NicheeMotion.MetadataCrossfadeSpec,
            label = "now_playing_metadata",
            modifier = Modifier
                .fillMaxWidth()
                .height(metadataBlockHeight)
                .graphicsLayer { alpha = 1f - scrubDimState.value * 0.45f },
        ) { displayedTrack ->
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = displayedTrack.title,
                    style = if (compact) {
                        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    } else {
                        MaterialTheme.typography.headlineMedium
                    },
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = if (compact) 12.dp else 20.dp),
                )
                Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))
                ArtistAlbumLinkRow(
                    track = displayedTrack,
                    compact = compact,
                    onOpenArtist = onOpenArtist,
                    onOpenAlbum = onOpenAlbum,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (compact) 10.dp else 16.dp),
                )
                Spacer(modifier = Modifier.height(if (compact) 5.dp else 8.dp))

                // Fixed-height display-only technical format pill (e.g. "FLAC · 24 bit · 96 kHz · 2840 kbps")
                val techLine = AudioTextFormatter.formatTechnicalLine(displayedTrack)
                Box(
                    modifier = Modifier.height(techBadgeHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    if (techLine.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = techLine,
                                style = if (compact) {
                                    MaterialTheme.typography.labelSmall
                                } else {
                                    MaterialTheme.typography.labelMedium
                                },
                                color = LocalNicheeThemeTokens.current.sectionTitleColor
                                    ?: MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(
                                    horizontal = if (compact) 12.dp else 14.dp,
                                    vertical = if (compact) 3.dp else 4.dp,
                                ),
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (compact) 4.dp else 6.dp))

        // Display-refresh scrolling & morphing waveform seek bar (pauses vsync loop when Lyrics covers it)
        LiveWaveformHost(
            trackId = track.id,
            fallbackDurationMs = playbackState.durationMs,
            isPlaying = playbackState.isPlaying && waveformActive,
            positionStateFlow = positionStateFlow,
            onSeekTo = onSeekTo,
            onScrubbingChanged = onScrubbingChanged,
            compact = compact,
        )

        Spacer(modifier = Modifier.height(if (compact) 8.dp else 16.dp))

        // Transport controls (strictly circular, never squished in compact or small screens)
        val playButtonSize = if (compact) 52.dp else 66.dp
        val playIconSize = if (compact) 30.dp else 36.dp
        val skipButtonSize = if (compact) 44.dp else 50.dp
        val skipIconSize = if (compact) 30.dp else 34.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 4.dp else 12.dp)
                .graphicsLayer {
                    val d = scrubDimState.value
                    alpha = 1f - d * 0.62f
                    val s = 1f - d * 0.04f
                    scaleX = s
                    scaleY = s
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            TransportModeButton(
                icon = Icons.Rounded.Shuffle,
                contentDescription = stringResource(
                    if (playbackState.shuffleEnabled) R.string.player_shuffle_on else R.string.player_shuffle_off,
                ),
                active = playbackState.shuffleEnabled,
                compact = compact,
                onClick = {
                    val nextEnabled = !playbackState.shuffleEnabled
                    onModeFeedback(if (nextEnabled) R.string.player_shuffle_on else R.string.player_shuffle_off)
                    onToggleShuffle()
                },
            )
            IconButton(onClick = onSkipPrevious, modifier = Modifier.requiredSize(skipButtonSize)) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.player_previous),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(skipIconSize),
                )
            }
            PlayPauseCircleButton(
                isPlaying = playbackState.isPlaying,
                onClick = onTogglePlayPause,
                buttonSize = playButtonSize,
                iconSize = playIconSize,
            )
            IconButton(onClick = onSkipNext, modifier = Modifier.requiredSize(skipButtonSize)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.player_next),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(skipIconSize),
                )
            }
            val (repeatIcon, repeatDescRes, repeatActive) = when (playbackState.repeatMode) {
                Player.REPEAT_MODE_ONE -> Triple(Icons.Rounded.RepeatOne, R.string.player_repeat_one, true)
                Player.REPEAT_MODE_ALL -> Triple(Icons.Rounded.Repeat, R.string.player_repeat_all, true)
                else -> Triple(Icons.Rounded.Repeat, R.string.player_repeat_off, false)
            }
            TransportModeButton(
                icon = repeatIcon,
                contentDescription = stringResource(repeatDescRes),
                active = repeatActive,
                compact = compact,
                onClick = {
                    val nextFeedback = when (playbackState.repeatMode) {
                        Player.REPEAT_MODE_OFF -> R.string.player_repeat_all
                        Player.REPEAT_MODE_ALL -> R.string.player_repeat_one
                        else -> R.string.player_repeat_off
                    }
                    onModeFeedback(nextFeedback)
                    onCycleRepeat()
                },
            )
        }
    }
}

/**
 * Responsive centered row exposing separate, generously padded tap targets for Artist and Album.
 * Gives the shorter side its full natural width before ellipsizing the longer side, or splits
 * 50/50 when both are long so neither target is ever squeezed off-screen.
 */
@Composable
private fun ArtistAlbumLinkRow(
    track: Track,
    compact: Boolean,
    onOpenArtist: (Track) -> Unit,
    onOpenAlbum: (Track) -> Unit,
    modifier: Modifier = Modifier,
) {
    val artistLabel = track.effectiveArtist.ifBlank { stringResource(R.string.unknown_artist) }
    val albumLabel = track.album.trim()
    val linkStyle = if (compact) {
        MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
    } else {
        MaterialTheme.typography.bodyMedium.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
    }
    val linkColor = MaterialTheme.colorScheme.onSurfaceVariant
    val sepColor = linkColor.copy(alpha = 0.55f)
    val hPad = if (compact) 5.dp else 7.dp
    val vPad = if (compact) 3.dp else 5.dp
    val linkShape = RoundedCornerShape(8.dp)

    if (albumLabel.isEmpty()) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = artistLabel,
                style = linkStyle,
                color = linkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(linkShape)
                    .clickable { onOpenArtist(track) }
                    .padding(horizontal = hPad, vertical = vPad),
            )
        }
        return
    }

    Layout(
        modifier = modifier,
        content = {
            Text(
                text = artistLabel,
                style = linkStyle,
                color = linkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(linkShape)
                    .clickable { onOpenArtist(track) }
                    .padding(horizontal = hPad, vertical = vPad),
            )
            Text(
                text = "—",
                style = linkStyle,
                color = sepColor,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            Text(
                text = albumLabel,
                style = linkStyle,
                color = linkColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(linkShape)
                    .clickable { onOpenAlbum(track) }
                    .padding(horizontal = hPad, vertical = vPad),
            )
        },
    ) { measurables, constraints ->
        val maxW = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val sepPlaceable = measurables[1].measure(loose)
        val availForLinks = (maxW - sepPlaceable.width).coerceAtLeast(0)
        val artistIntrinsic = measurables[0].maxIntrinsicWidth(constraints.maxHeight)
        val albumIntrinsic = measurables[2].maxIntrinsicWidth(constraints.maxHeight)
        val halfAvail = availForLinks / 2

        val (artistMaxW, albumMaxW) = when {
            artistIntrinsic + albumIntrinsic <= availForLinks -> artistIntrinsic to albumIntrinsic
            artistIntrinsic <= halfAvail -> artistIntrinsic to (availForLinks - artistIntrinsic)
            albumIntrinsic <= halfAvail -> (availForLinks - albumIntrinsic) to albumIntrinsic
            else -> halfAvail to (availForLinks - halfAvail)
        }

        val artistPlaceable = measurables[0].measure(loose.copy(maxWidth = artistMaxW.coerceAtLeast(0)))
        val albumPlaceable = measurables[2].measure(loose.copy(maxWidth = albumMaxW.coerceAtLeast(0)))
        val totalW = artistPlaceable.width + sepPlaceable.width + albumPlaceable.width
        val height = maxOf(artistPlaceable.height, sepPlaceable.height, albumPlaceable.height)
        val startX = ((maxW - totalW) / 2).coerceAtLeast(0)

        layout(maxW, height) {
            artistPlaceable.placeRelative(startX, (height - artistPlaceable.height) / 2)
            sepPlaceable.placeRelative(startX + artistPlaceable.width, (height - sepPlaceable.height) / 2)
            albumPlaceable.placeRelative(
                startX + artistPlaceable.width + sepPlaceable.width,
                (height - albumPlaceable.height) / 2,
            )
        }
    }
}

/**
 * Minimal high-contrast Shuffle / Repeat toggle button (no background fill):
 * - Off: muted gray icon
 * - On: bright primary icon (pure white on OLED dark, jet black on light) + subtle indicator dot
 */
@Composable
private fun TransportModeButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val iconColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
        },
        animationSpec = tween(160),
        label = "transport_mode_icon",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 4.dp else 6.dp,
            ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(if (compact) 22.dp else 25.dp),
        )
        Spacer(modifier = Modifier.height(if (compact) 3.dp else 4.dp))
        Box(
            modifier = Modifier
                .size(4.5.dp)
                .clip(CircleShape)
                .background(
                    if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
                ),
        )
    }
}

/**
 * Playful, subtle bouncing "Lyrics" cue with no full-width grey ripple bar on touch.
 * Suspends its infinite transition when covered by the Lyrics sheet and reads animated values
 * strictly inside graphicsLayer (0 recompositions per frame).
 */
@Composable
private fun LyricsBounceHint(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    compact: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val idleFloatState: State<Float>? = if (animate) {
        val infiniteTransition = rememberInfiniteTransition(label = "lyrics_hint_bounce")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = if (compact) -3f else -4.5f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "lyrics_hint_float",
        )
    } else {
        null
    }
    val pressLiftState = animateFloatAsState(
        targetValue = if (isPressed) -5f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "lyrics_hint_press_lift",
    )
    val pressScaleState = animateFloatAsState(
        targetValue = if (isPressed) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "lyrics_hint_press_scale",
    )
    val density = LocalDensity.current

    val tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = if (isPressed) 1f else 0.72f,
    )
    val cueModifier = modifier
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick,
        )
        .padding(
            horizontal = if (compact) 14.dp else 28.dp,
            vertical = if (compact) 2.dp else 4.dp,
        )
        .graphicsLayer {
            val idleDp = idleFloatState?.value ?: 0f
            translationY = with(density) { (idleDp + pressLiftState.value).dp.toPx() }
            val s = pressScaleState.value
            scaleX = s
            scaleY = s
        }

    if (compact) {
        Row(
            modifier = cueModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = stringResource(R.string.lyrics_swipe_up_hint),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = tint,
            )
        }
    } else {
        // Text-only centered cue on portrait sits cleanly on the exact Play button centerline.
        Box(
            modifier = cueModifier,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.lyrics_swipe_up_hint),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = tint,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun LiveWaveformHost(
    trackId: Long,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    positionStateFlow: StateFlow<PlaybackPositionState>,
    onSeekTo: (Long) -> Unit,
    onScrubbingChanged: (Boolean) -> Unit,
    compact: Boolean,
) {
    ScrollingWaveformSeekBar(
        trackId = trackId,
        positionStateFlow = positionStateFlow,
        fallbackDurationMs = fallbackDurationMs,
        isPlaying = isPlaying,
        onSeekTo = onSeekTo,
        onScrubbingChanged = onScrubbingChanged,
        barHeight = if (compact) 48.dp else 72.dp,
        horizontalTimePadding = if (compact) 12.dp else 20.dp,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Preview(showBackground = true, name = "Tablet", widthDp = 1024, heightDp = 768)
@Composable
private fun NowPlayingScreenPreview() {
    val sampleTrack = Track(
        id = 1, contentUri = "", title = "Concorde", artist = "Black Country, New Road",
        album = "Ants from up There", albumArtist = "Black Country, New Road",
        trackNumber = 4, discNumber = 1, year = 2022, durationMs = 363_000L, sizeBytes = 40_000_000L,
        dateModifiedSec = 0L, relativeFolderPath = "Music/Modern/Black Country, New Road/2022 - Ants from up There",
        fileName = "04.flac", mimeType = "audio/flac", formatLabel = "FLAC",
        sampleRateHz = 96_000, bitDepth = 24, bitrateKbps = 2840, channels = 2,
        replayGainTrackDb = -6.5f, replayGainAlbumDb = -6.1f, replayGainTrackPeak = 0.99f, replayGainAlbumPeak = 0.99f,
    )
    NicheeTheme {
        NowPlayingScreen(
            playbackState = PlaybackUiState(
                isConnected = true,
                isPlaying = true,
                currentTrack = sampleTrack,
                queue = listOf(sampleTrack),
                currentIndex = 0,
                positionMs = 132_000L,
                durationMs = 363_000L,
                shuffleEnabled = true,
                repeatMode = Player.REPEAT_MODE_ALL,
            ),
            onDismiss = {},
            onTogglePlayPause = {},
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
