package com.namnh.nichee.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.TrackArtwork
import com.namnh.nichee.core.ui.theme.NicheeTheme
import com.namnh.nichee.data.lyrics.LyricsCandidate
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.LyricsDocument
import com.namnh.nichee.playback.PlaybackUiState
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
                .padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
            // Subtle top swipe-down handle pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }

            // Ultra-clean top bar (only centered title + Queue; navigation is pure gestures!)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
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
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        PowerampCoverCarousel(
                            queue = playbackState.queue,
                            currentIndex = playbackState.currentIndex,
                            fallbackTrack = track,
                            onSelectIndex = onSelectQueueIndex,
                            modifier = Modifier
                                .fillMaxHeight(0.88f)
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
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        PowerampCoverCarousel(
                            queue = playbackState.queue,
                            currentIndex = playbackState.currentIndex,
                            fallbackTrack = track,
                            onSelectIndex = onSelectQueueIndex,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.06f),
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
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Spotify-style subtle bottom "Lời bài hát" peek handle (swipe up or tap to pull full screen!)
            Surface(
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 2.dp)
                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 12.dp, bottomEnd = 12.dp))
                    .clickable { showLyrics = true },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.lyrics_swipe_up_hint),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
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
    val pagerState = rememberPagerState(
        initialPage = safeIndex,
        pageCount = { pages.size },
    )

    // Sync external track changes (Next/Prev buttons or auto-advance) smoothly into pager
    LaunchedEffect(safeIndex, pages.size) {
        if (pagerState.currentPage != safeIndex && !pagerState.isScrollInProgress) {
            pagerState.animateScrollToPage(
                page = safeIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    // Trigger track switch once user finishes swiping to a neighboring page
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled != safeIndex && settled in pages.indices) {
                    onSelectIndex(settled)
                }
            }
    }

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 24.dp),
        pageSpacing = 16.dp,
        beyondViewportPageCount = 1,
        modifier = modifier,
    ) { page ->
        val item = pages[page]
        val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
        val clamped = pageOffset.coerceIn(0f, 1f)
        val scale = 1f - clamped * 0.10f
        val alpha = 1f - clamped * 0.45f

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
                    .fillMaxHeight()
                    .aspectRatio(1f),
                shape = RoundedCornerShape(22.dp),
                iconSize = 84.dp,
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
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }

    val durationMs = playbackState.durationMs.coerceAtLeast(1L)
    val sliderPos = if (isScrubbing) scrubPositionMs else playbackState.positionMs.toFloat().coerceIn(0f, durationMs.toFloat())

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
        )
        Spacer(modifier = Modifier.height(4.dp))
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
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))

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
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Seek bar + elapsed/total duration
        Slider(
            value = sliderPos,
            onValueChange = {
                isScrubbing = true
                scrubPositionMs = it
            },
            onValueChangeFinished = {
                onSeekTo(scrubPositionMs.toLong())
                isScrubbing = false
            },
            valueRange = 0f..durationMs.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = AudioTextFormatter.formatDuration(sliderPos.toLong()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = AudioTextFormatter.formatDuration(playbackState.durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Transport controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.player_shuffle),
                    tint = if (playbackState.shuffleEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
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
            IconButton(onClick = onCycleRepeat) {
                val (icon, descRes, active) = when (playbackState.repeatMode) {
                    Player.REPEAT_MODE_ONE -> Triple(Icons.Rounded.RepeatOne, R.string.player_repeat_one, true)
                    Player.REPEAT_MODE_ALL -> Triple(Icons.Rounded.Repeat, R.string.player_repeat_all, true)
                    else -> Triple(Icons.Rounded.Repeat, R.string.player_repeat_off, false)
                }
                Icon(
                    imageVector = icon,
                    contentDescription = stringResource(descRes),
                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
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
