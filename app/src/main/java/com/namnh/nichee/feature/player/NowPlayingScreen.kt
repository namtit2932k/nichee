package com.namnh.nichee.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.media3.common.Player
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.TrackArtwork
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.data.lyrics.LyricsCandidate
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.LyricsDocument
import com.namnh.nichee.playback.PlaybackUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue

/**
 * Gesture-driven Now Playing screen inspired by Poweramp's fluid physics & Spotify's fullscreen lyrics:
 * - Swipe left/right on artwork carousel (HorizontalPager) to glide seamlessly between queue tracks
 * - Swipe down or swipe from left edge to right (or system Back) -> collapse & jump back to playing album
 * - Swipe up from bottom (or pull/tap the bottom lyrics pill) -> expand giant Spotify-style Lyrics screen
 */
@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    onCollapseToAlbum: () -> Unit,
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

    // System back (including Android 14-17 left-edge gesture) closes Lyrics first, then returns to playing album.
    BackHandler(
        onBack = {
            if (showLyrics) {
                showLyrics = false
            } else {
                onCollapseToAlbum()
            }
        },
    )

    Box(modifier = modifier.fillMaxSize()) {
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
                                    onCollapseToAlbum()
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
                .padding(vertical = 4.dp),
        ) {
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

            // Ultra-clean top bar (only centered title + Queue; navigation is pure gestures!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    text = stringResource(R.string.player_now_playing),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
                IconButton(
                    onClick = { showQueue = true },
                    modifier = Modifier.align(Alignment.CenterEnd),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = stringResource(R.string.player_queue),
                        tint = MaterialTheme.colorScheme.primary,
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
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        PowerampCoverCarousel(
                            queue = playbackState.queue,
                            currentIndex = playbackState.currentIndex,
                            fallbackTrack = track,
                            onSelectIndex = onSelectQueueIndex,
                            modifier = Modifier
                                .fillMaxHeight(0.92f)
                                .aspectRatio(1f),
                        )
                        PlayerControlsColumn(
                            track = track,
                            playbackState = playbackState,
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

            // Subtle gently-bouncing "Lyrics" hint (no full-bar touch highlight)
            LyricsBounceHint(
                onClick = { showLyrics = true },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 4.dp, bottom = 6.dp),
            )
        }

        // Dedicated left-edge swipe-right strip so dragging from left edge back to album feels instantaneous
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
                                    onCollapseToAlbum()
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

    // Track real finger drag gestures so programmatic Next/Prev animations NEVER echo back onSelectIndex
    LaunchedEffect(pagerState.interactionSource) {
        pagerState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start) {
                userInitiatedSwipe = true
            }
        }
    }

    // Sync external track changes (Next/Prev buttons or auto-advance) smoothly into pager
    LaunchedEffect(safeIndex, pages.size) {
        if (pagerState.currentPage != safeIndex && !pagerState.isScrollInProgress) {
            userInitiatedSwipe = false
            pagerState.animateScrollToPage(
                page = safeIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    // Only trigger track switch when the user actually swiped the cover carousel
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (userInitiatedSwipe) {
                    userInitiatedSwipe = false
                    if (settled != latestSafeIndex && settled in pages.indices) {
                        latestOnSelectIndex(settled)
                    }
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 12.dp),
        pageSpacing = 12.dp,
        beyondViewportPageCount = 1,
        modifier = modifier,
    ) { page ->
        val item = pages[page]
        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
        val clamped = pageOffset.coerceIn(0f, 1f)
        val scale = 1f - clamped * 0.08f
        val alpha = 1f - clamped * 0.40f

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.alpha = alpha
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
            )
        }
    }
}

@Composable
private fun PlayerControlsColumn(
    track: Track,
    playbackState: PlaybackUiState,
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
    ) {
        Text(
            text = track.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(modifier = Modifier.height(3.dp))
        val subtitle = listOf(track.effectiveArtist, track.album)
            .filter { it.isNotBlank() }
            .joinToString(" — ")
            .ifBlank { stringResource(R.string.unknown_artist) }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))

        // Technical format pill (e.g. "FLAC · 24 bit · 96 kHz · 2840 kbps")
        val techLine = AudioTextFormatter.formatTechnicalLine(track)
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
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Poweramp-style 120fps center-playhead scrolling waveform seek bar
        ScrollingWaveformSeekBar(
            trackId = track.id,
            positionMs = playbackState.positionMs,
            positionUpdatedAtElapsedMs = playbackState.positionUpdatedAtElapsedMs,
            durationMs = playbackState.durationMs,
            isPlaying = playbackState.isPlaying,
            onSeekTo = onSeekTo,
            barHeight = 72.dp,
            modifier = Modifier.fillMaxWidth(),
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
            modifier = Modifier.height(22.dp),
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

        // Transport controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            TransportModeButton(
                icon = Icons.Rounded.Shuffle,
                contentDescription = stringResource(
                    if (playbackState.shuffleEnabled) R.string.player_shuffle_on else R.string.player_shuffle_off,
                ),
                active = playbackState.shuffleEnabled,
                onClick = {
                    val nextEnabled = !playbackState.shuffleEnabled
                    modeFeedbackRes = if (nextEnabled) R.string.player_shuffle_on else R.string.player_shuffle_off
                    modeFeedbackNonce++
                    onToggleShuffle()
                },
            )
            IconButton(onClick = onSkipPrevious, modifier = Modifier.size(52.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = stringResource(R.string.player_previous),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(36.dp),
                )
            }
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(68.dp)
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
                        modifier = Modifier.size(38.dp),
                    )
                }
            }
            IconButton(onClick = onSkipNext, modifier = Modifier.size(52.dp)) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = stringResource(R.string.player_next),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(36.dp),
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
 * High-contrast Shuffle / Repeat toggle button:
 * - Off: muted icon, no container, no indicator dot
 * - On: solid inverted primary pill + crisp dot underneath so state is unmistakable at a glance
 */
@Composable
private fun TransportModeButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val containerColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(160),
        label = "transport_mode_bg",
    )
    val iconColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        },
        animationSpec = tween(160),
        label = "transport_mode_icon",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(containerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconColor,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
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
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val infiniteTransition = rememberInfiniteTransition(label = "lyrics_hint_bounce")
    val idleFloatPx by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -4.5f,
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
            .padding(horizontal = 24.dp, vertical = 6.dp)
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
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = stringResource(R.string.lyrics_swipe_up_hint),
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            ),
            color = tint,
        )
    }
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
            onCollapseToAlbum = {},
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
