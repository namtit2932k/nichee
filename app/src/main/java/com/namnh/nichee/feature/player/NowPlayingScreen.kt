package com.namnh.nichee.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import com.namnh.nichee.core.ui.TrackArtwork
import com.namnh.nichee.core.ui.albumCoverCacheKey
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.data.lyrics.LyricsCandidate
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.LyricsDocument
import com.namnh.nichee.playback.PlaybackPositionState
import com.namnh.nichee.playback.PlaybackUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * Gesture-driven Now Playing screen inspired by Poweramp's fluid physics & Spotify's fullscreen lyrics:
 * - Swipe left/right on artwork carousel (HorizontalPager) to glide seamlessly between queue tracks
 * - Swipe down or swipe from left edge to right (or system Back) -> collapse back to the previous screen
 * - Swipe up from bottom (or pull/tap the bottom lyrics pill) -> expand giant Spotify-style Lyrics screen
 */
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    positionStateFlow: StateFlow<PlaybackPositionState> = MutableStateFlow(
        PlaybackPositionState(
            positionMs = playbackState.positionMs,
            updatedAtElapsedMs = playbackState.positionUpdatedAtElapsedMs,
            durationMs = playbackState.durationMs,
        ),
    ),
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
    onOpenAudioOutputInfo: () -> Unit,
    onLoadLyrics: suspend (Track, Boolean) -> LyricsDocument? = { _, _ -> null },
    onSearchLyrics: suspend (String) -> List<LyricsCandidate> = { emptyList() },
    onSelectLyricsCandidate: suspend (Long, LyricsCandidate) -> LyricsDocument? = { _, _ -> null },
    modifier: Modifier = Modifier,
) {
    val track = playbackState.currentTrack ?: return
    var showQueue by remember { mutableStateOf(false) }
    var showLyrics by remember { mutableStateOf(false) }
    var lyricsDoc by remember(track.id) { mutableStateOf<LyricsDocument?>(null) }
    var lyricsLoading by remember(track.id) { mutableStateOf(false) }
    var lyricsReloadNonce by remember(track.id) { mutableIntStateOf(0) }

    val dragOffsetY = remember { Animatable(0f) }
    val edgeOffsetX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissDownThresholdPx = with(density) { 120.dp.toPx() }
    val openLyricsUpThresholdPx = with(density) { 96.dp.toPx() }
    val leftEdgeDismissThresholdPx = with(density) { 88.dp.toPx() }

    LaunchedEffect(track.id, showLyrics, lyricsReloadNonce) {
        if (showLyrics && (lyricsDoc == null || lyricsReloadNonce > 0)) {
            lyricsLoading = true
            lyricsDoc = onLoadLyrics(track, lyricsReloadNonce > 0)
            lyricsLoading = false
        }
    }

    // System back (including Android 14-17 left-edge gesture) closes Lyrics first, then returns to previous screen.
    BackHandler(
        onBack = {
            if (showLyrics) {
                showLyrics = false
            } else {
                onDismiss()
            }
        },
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompactHeight = maxHeight < 500.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val y = dragOffsetY.value
                    val x = edgeOffsetX.value
                    translationY = if (y > 0f) y else y * 0.25f
                    translationX = x
                    val dismissProgress = maxOf(
                        (y / (dismissDownThresholdPx * 3.2f)).coerceIn(0f, 1f),
                        (x / (leftEdgeDismissThresholdPx * 3.2f)).coerceIn(0f, 1f),
                    )
                    val scale = 1f - dismissProgress * 0.06f
                    scaleX = scale
                    scaleY = scale
                    alpha = 1f - dismissProgress * 0.22f
                }
                .background(MaterialTheme.colorScheme.background)
                .pointerInput(showLyrics) {
                    if (showLyrics) return@pointerInput
                    detectVerticalDragGestures(
                        onVerticalDrag = { _, dragAmount ->
                            scope.launch {
                                dragOffsetY.snapTo(dragOffsetY.value + dragAmount)
                            }
                        },
                        onDragEnd = {
                            val current = dragOffsetY.value
                            when {
                                current >= dismissDownThresholdPx -> {
                                    onDismiss()
                                }
                                current <= -openLyricsUpThresholdPx -> {
                                    showLyrics = true
                                    scope.launch {
                                        dragOffsetY.animateTo(
                                            0f,
                                            spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                }
                                else -> {
                                    scope.launch {
                                        dragOffsetY.animateTo(
                                            0f,
                                            spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { dragOffsetY.animateTo(0f) }
                        },
                    )
                }
                .safeDrawingPadding()
                .padding(vertical = if (isCompactHeight) 0.dp else 4.dp),
        ) {
            if (!isCompactHeight) {
                // Subtle top swipe-down handle pill
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .width(38.dp)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }

            // Ultra-clean top bar (compact in landscape so controls get full vertical breathing room)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isCompactHeight) 32.dp else 40.dp)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.player_now_playing),
                    style = if (isCompactHeight) {
                        MaterialTheme.typography.titleSmall
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
                IconButton(
                    onClick = { showQueue = true },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(if (isCompactHeight) 34.dp else 44.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = stringResource(R.string.player_queue),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(if (isCompactHeight) 22.dp else 24.dp),
                    )
                }
            }

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val isWide = maxWidth >= 600.dp
                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                horizontal = if (isCompactHeight) 14.dp else 20.dp,
                                vertical = if (isCompactHeight) 2.dp else 6.dp,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (isCompactHeight) 18.dp else 24.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            PowerampCoverCarousel(
                                queue = playbackState.queue,
                                currentIndex = playbackState.currentIndex,
                                fallbackTrack = track,
                                onSelectIndex = onSelectQueueIndex,
                                contentHorizontalPadding = if (isCompactHeight) 6.dp else 12.dp,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .fillMaxHeight(if (isCompactHeight) 0.84f else 0.90f)
                                    .aspectRatio(1f),
                            )
                            if (isCompactHeight) {
                                LyricsBounceHint(
                                    onClick = { showLyrics = true },
                                    compact = true,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                        PlayerControlsColumn(
                            track = track,
                            playbackState = playbackState,
                            positionStateFlow = positionStateFlow,
                            compact = isCompactHeight,
                            onTogglePlayPause = onTogglePlayPause,
                            onSkipNext = onSkipNext,
                            onSkipPrevious = onSkipPrevious,
                            onSeekTo = onSeekTo,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onOpenAudioOutputInfo = onOpenAudioOutputInfo,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Top,
                    ) {
                        // Large near-edge-to-edge album artwork (Poweramp proportions)
                        PowerampCoverCarousel(
                            queue = playbackState.queue,
                            currentIndex = playbackState.currentIndex,
                            fallbackTrack = track,
                            onSelectIndex = onSelectQueueIndex,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.02f),
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        PlayerControlsColumn(
                            track = track,
                            playbackState = playbackState,
                            positionStateFlow = positionStateFlow,
                            compact = false,
                            onTogglePlayPause = onTogglePlayPause,
                            onSkipNext = onSkipNext,
                            onSkipPrevious = onSkipPrevious,
                            onSeekTo = onSeekTo,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onOpenAudioOutputInfo = onOpenAudioOutputInfo,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            if (!isCompactHeight) {
                // Subtle gently-bouncing "Lyrics" hint (no full-bar touch highlight)
                LyricsBounceHint(
                    onClick = { showLyrics = true },
                    compact = false,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 4.dp, bottom = 6.dp),
                )
            }
        }

        // Dedicated left-edge swipe-right strip so dragging from left edge back feels instantaneous
        if (!showLyrics) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .width(34.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { _, dragAmount ->
                                val next = (edgeOffsetX.value + dragAmount).coerceAtLeast(0f)
                                scope.launch { edgeOffsetX.snapTo(next) }
                            },
                            onDragEnd = {
                                if (edgeOffsetX.value >= leftEdgeDismissThresholdPx) {
                                    onDismiss()
                                } else {
                                    scope.launch {
                                        edgeOffsetX.animateTo(
                                            0f,
                                            spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { edgeOffsetX.animateTo(0f) }
                            },
                        )
                    },
            )
        }

        // Giant Spotify-style Fullscreen Lyrics overlay sliding smoothly up from bottom
        AnimatedVisibility(
            visible = showLyrics,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ) + fadeIn(),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
            ) + fadeOut(),
        ) {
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
                        lyricsDoc = onSelectLyricsCandidate(track.id, candidate)
                        lyricsLoading = false
                    }
                },
            )
        }
    }

    if (showQueue) {
        QueueBottomSheet(
            queue = playbackState.queue,
            currentIndex = playbackState.currentIndex,
            onDismiss = { showQueue = false },
            onSelectIndex = { idx ->
                onSelectQueueIndex(idx)
                showQueue = false
            },
            onMoveItem = onMoveQueueItem,
            onRemoveIndex = onRemoveQueueIndex,
        )
    }
}

/**
 * Poweramp-inspired fluid cover art carousel using Compose HorizontalPager:
 * adjacent covers peek & scale smoothly as you swipe horizontally to change tracks.
 */
@Composable
private fun PowerampCoverCarousel(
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
    val latestOnSelectIndex by rememberUpdatedState(onSelectIndex)
    val pagerState = rememberPagerState(
        initialPage = safeIndex,
        pageCount = { pages.size },
    )
    var userInitiatedSwipe by remember { mutableStateOf(false) }

    // Track real finger drag gestures so programmatic Next/Prev animations NEVER echo back onSelectIndex.
    // Also clears flag cleanly if a drag is cancelled or settles back on the same page.
    LaunchedEffect(pagerState.interactionSource) {
        pagerState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> userInitiatedSwipe = true
                is DragInteraction.Cancel -> userInitiatedSwipe = false
            }
        }
    }

    // Sync external track changes (Next/Prev buttons or auto-advance) with a slow, graceful Poweramp glide.
    // Always clears userInitiatedSwipe so a prior micro-touch can NEVER ping-pong the track back.
    LaunchedEffect(safeIndex, pages.size) {
        userInitiatedSwipe = false
        if (pagerState.currentPage != safeIndex) {
            pagerState.animateScrollToPage(
                page = safeIndex,
                animationSpec = tween(
                    durationMillis = 580,
                    easing = PowerampEaseOut,
                ),
            )
        }
    }

    // Only trigger track switch when the user actually swiped the cover carousel to a new page,
    // and always clear userInitiatedSwipe once any scroll settles.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }
            .distinctUntilChanged()
            .collect { (scrolling, settled) ->
                if (!scrolling && userInitiatedSwipe) {
                    userInitiatedSwipe = false
                    if (settled != latestSafeIndex && settled in pages.indices) {
                        latestOnSelectIndex(settled)
                    }
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        key = { page -> "${pages[page].id}_$page" },
        contentPadding = PaddingValues(horizontal = contentHorizontalPadding),
        pageSpacing = 12.dp,
        beyondViewportPageCount = 1,
        modifier = modifier,
    ) { page ->
        val item = pages[page]
        // Read pagerState offset strictly inside graphicsLayer so HorizontalPager NEVER recomposes
        // per frame during a 580ms cover slide -> pure 120fps GPU RenderThread motion!
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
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
                    .fillMaxWidth()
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
    compact: Boolean,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenAudioOutputInfo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // Stationary in-place crossfade (0px horizontal shift — clean and calm like Poweramp)
        Crossfade(
            targetState = track,
            animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing),
            label = "now_playing_metadata",
            modifier = Modifier.fillMaxWidth(),
        ) { displayedTrack ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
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
                Spacer(modifier = Modifier.height(if (compact) 2.dp else 3.dp))
                val subtitle = listOf(displayedTrack.effectiveArtist, displayedTrack.album)
                    .filter { it.isNotBlank() }
                    .joinToString(" — ")
                    .ifBlank { stringResource(R.string.unknown_artist) }
                Text(
                    text = subtitle,
                    style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = if (compact) 12.dp else 20.dp),
                )
                Spacer(modifier = Modifier.height(if (compact) 5.dp else 8.dp))

                // Technical format pill (e.g. "FLAC · 24 bit · 96 kHz · 2840 kbps")
                val techLine = AudioTextFormatter.formatTechnicalLine(displayedTrack)
                if (techLine.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenAudioOutputInfo),
                    ) {
                        Text(
                            text = techLine,
                            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(
                                horizontal = if (compact) 12.dp else 14.dp,
                                vertical = if (compact) 3.dp else 5.dp,
                            ),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (compact) 4.dp else 8.dp))

        // Poweramp-style 120fps center-playhead scrolling & morphing waveform seek bar
        // Isolated position observer so 250ms ticks ONLY touch the waveform leaf, never parent controls/pager!
        LiveWaveformHost(
            trackId = track.id,
            fallbackDurationMs = playbackState.durationMs,
            isPlaying = playbackState.isPlaying,
            positionStateFlow = positionStateFlow,
            onSeekTo = onSeekTo,
            compact = compact,
        )

        // Ephemeral mode status feedback pill when tapping Shuffle or Repeat
        var modeFeedbackRes by remember { mutableStateOf<Int?>(null) }
        var modeFeedbackNonce by remember { mutableIntStateOf(0) }
        LaunchedEffect(modeFeedbackNonce) {
            if (modeFeedbackNonce > 0) {
                delay(1300L)
                modeFeedbackRes = null
            }
        }

        Box(
            modifier = Modifier.height(if (compact) 16.dp else 22.dp),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = modeFeedbackRes != null,
                enter = fadeIn(tween(140)),
                exit = fadeOut(tween(260)),
            ) {
                val res = modeFeedbackRes
                if (res != null) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                    ) {
                        Text(
                            text = stringResource(res),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }

        // Transport controls (strictly circular, never squished in compact landscape!)
        val playButtonSize = if (compact) 52.dp else 68.dp
        val playIconSize = if (compact) 30.dp else 38.dp
        val skipButtonSize = if (compact) 44.dp else 52.dp
        val skipIconSize = if (compact) 30.dp else 36.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 4.dp else 12.dp),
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
                    modeFeedbackRes = if (nextEnabled) R.string.player_shuffle_on else R.string.player_shuffle_off
                    modeFeedbackNonce++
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
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .requiredSize(playButtonSize)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePlayPause),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(
                            if (playbackState.isPlaying) R.string.player_pause else R.string.player_play,
                        ),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(playIconSize),
                    )
                }
            }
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
                    modeFeedbackRes = nextFeedback
                    modeFeedbackNonce++
                    onCycleRepeat()
                },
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
 */
@Composable
private fun LyricsBounceHint(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val infiniteTransition = rememberInfiniteTransition(label = "lyrics_hint_bounce")
    val idleFloatPx by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = if (compact) -3f else -4.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "lyrics_hint_float",
    )
    val pressLiftDp by animateFloatAsState(
        targetValue = if (isPressed) -5f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "lyrics_hint_press_lift",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 1.08f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "lyrics_hint_press_scale",
    )
    val density = LocalDensity.current

    Row(
        modifier = modifier
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(
                horizontal = if (compact) 14.dp else 24.dp,
                vertical = if (compact) 2.dp else 6.dp,
            )
            .graphicsLayer {
                translationY = with(density) { (idleFloatPx + pressLiftDp).dp.toPx() }
                scaleX = pressScale
                scaleY = pressScale
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
            alpha = if (isPressed) 1f else 0.72f,
        )
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowUp,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(if (compact) 18.dp else 20.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.lyrics_swipe_up_hint),
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = if (compact) 13.sp else 14.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = tint,
        )
    }
}

@Composable
private fun LiveWaveformHost(
    trackId: Long,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    positionStateFlow: StateFlow<PlaybackPositionState>,
    onSeekTo: (Long) -> Unit,
    compact: Boolean,
) {
    val pos by positionStateFlow.collectAsStateWithLifecycle()
    val duration = fallbackDurationMs.takeIf { it > 0L } ?: pos.durationMs
    ScrollingWaveformSeekBar(
        trackId = trackId,
        positionMs = pos.positionMs,
        positionUpdatedAtElapsedMs = pos.updatedAtElapsedMs,
        durationMs = duration,
        isPlaying = isPlaying,
        onSeekTo = onSeekTo,
        barHeight = if (compact) 48.dp else 72.dp,
        horizontalTimePadding = if (compact) 12.dp else 20.dp,
        modifier = Modifier.fillMaxWidth(),
    )
}

private val PowerampEaseOut = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)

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
            onOpenAudioOutputInfo = {},
        )
    }
}
