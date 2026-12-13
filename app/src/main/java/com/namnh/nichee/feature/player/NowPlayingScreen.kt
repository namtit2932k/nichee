package com.namnh.nichee.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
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
import kotlinx.coroutines.launch

@Composable
fun NowPlayingScreen(
    playbackState: PlaybackUiState,
    onCollapse: () -> Unit,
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
    onOpenCurrentAlbum: () -> Unit = {},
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
    val scope = rememberCoroutineScope()
    val dismissThresholdPx = with(LocalDensity.current) { 140.dp.toPx() }

    LaunchedEffect(track.id, showLyrics, lyricsReloadNonce) {
        if (showLyrics && (lyricsDoc == null || lyricsReloadNonce > 0)) {
            lyricsLoading = true
            lyricsDoc = onLoadLyrics(track, lyricsReloadNonce > 0)
            lyricsLoading = false
        }
    }

    BackHandler(
        onBack = {
            if (showLyrics) showLyrics = false else onCollapse()
        },
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragOffsetY.value
                val progress = (dragOffsetY.value / (dismissThresholdPx * 3f)).coerceIn(0f, 1f)
                val scale = 1f - progress * 0.06f
                scaleX = scale
                scaleY = scale
                alpha = 1f - progress * 0.25f
            }
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onVerticalDrag = { _, dragAmount ->
                        val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                        scope.launch { dragOffsetY.snapTo(next) }
                    },
                    onDragEnd = {
                        if (dragOffsetY.value >= dismissThresholdPx) {
                            onCollapse()
                        } else {
                            scope.launch {
                                dragOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                    },
                )
            }
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        // Subtle drag handle pill indicating swipe-down to minimize
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
        }

        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onCollapse) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.player_collapse),
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(30.dp),
                )
            }
            Text(
                text = stringResource(R.string.player_now_playing),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showLyrics = !showLyrics }) {
                    Icon(
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = stringResource(R.string.lyrics_title),
                        tint = if (showLyrics) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                IconButton(onClick = onOpenCurrentAlbum) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = stringResource(R.string.player_go_to_album),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { showQueue = true }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = stringResource(R.string.player_queue),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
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
                    ArtworkOrLyricsStage(
                        track = track,
                        showLyrics = showLyrics,
                        lyricsDoc = lyricsDoc,
                        lyricsLoading = lyricsLoading,
                        positionMs = playbackState.positionMs,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        onSeekTo = onSeekTo,
                        onRefreshLyrics = { lyricsReloadNonce++ },
                        onSearchLyrics = onSearchLyrics,
                        onSelectLyricsCandidate = { candidate ->
                            scope.launch {
                                lyricsLoading = true
                                lyricsDoc = onSelectLyricsCandidate(track.id, candidate)
                                lyricsLoading = false
                            }
                        },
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
                        onOpenCurrentAlbum = onOpenCurrentAlbum,
                        modifier = Modifier.weight(1f),
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    ArtworkOrLyricsStage(
                        track = track,
                        showLyrics = showLyrics,
                        lyricsDoc = lyricsDoc,
                        lyricsLoading = lyricsLoading,
                        positionMs = playbackState.positionMs,
                        onSkipNext = onSkipNext,
                        onSkipPrevious = onSkipPrevious,
                        onSeekTo = onSeekTo,
                        onRefreshLyrics = { lyricsReloadNonce++ },
                        onSearchLyrics = onSearchLyrics,
                        onSelectLyricsCandidate = { candidate ->
                            scope.launch {
                                lyricsLoading = true
                                lyricsDoc = onSelectLyricsCandidate(track.id, candidate)
                                lyricsLoading = false
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.92f)
                            .weight(1f, fill = false)
                            .aspectRatio(if (showLyrics) 0.88f else 1f),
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
                        onOpenCurrentAlbum = onOpenCurrentAlbum,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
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

@Composable
private fun ArtworkOrLyricsStage(
    track: Track,
    showLyrics: Boolean,
    lyricsDoc: LyricsDocument?,
    lyricsLoading: Boolean,
    positionMs: Long,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRefreshLyrics: () -> Unit,
    onSearchLyrics: suspend (String) -> List<LyricsCandidate>,
    onSelectLyricsCandidate: (LyricsCandidate) -> Unit,
    modifier: Modifier = Modifier,
) {
    Crossfade(
        targetState = showLyrics,
        label = "artwork_lyrics_crossfade",
        modifier = modifier,
    ) { showingLyrics ->
        if (showingLyrics) {
            LyricsPanel(
                track = track,
                document = lyricsDoc,
                isLoading = lyricsLoading,
                positionMs = positionMs,
                onSeekTo = onSeekTo,
                onRefresh = onRefreshLyrics,
                onManualSearch = onSearchLyrics,
                onSelectCandidate = onSelectLyricsCandidate,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            SwipeableArtwork(
                track = track,
                onSkipNext = onSkipNext,
                onSkipPrevious = onSkipPrevious,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SwipeableArtwork(
    track: Track,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var accumulatedDrag by remember(track.id) { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier.pointerInput(track.id) {
            detectHorizontalDragGestures(
                onDragStart = { accumulatedDrag = 0f },
                onHorizontalDrag = { _, dragAmount -> accumulatedDrag += dragAmount },
                onDragEnd = {
                    when {
                        accumulatedDrag < -SWIPE_THRESHOLD_PX -> onSkipNext()
                        accumulatedDrag > SWIPE_THRESHOLD_PX -> onSkipPrevious()
                    }
                    accumulatedDrag = 0f
                },
            )
        },
        contentAlignment = Alignment.Center,
    ) {
        TrackArtwork(
            trackUri = track.contentUri,
            contentDescription = track.title,
            modifier = Modifier.fillMaxSize(),
            shape = RoundedCornerShape(20.dp),
            iconSize = 84.dp,
        )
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
    onOpenCurrentAlbum: () -> Unit,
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
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onOpenCurrentAlbum)
                .padding(horizontal = 8.dp, vertical = 2.dp),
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

        Spacer(modifier = Modifier.height(16.dp))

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

        Spacer(modifier = Modifier.height(14.dp))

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

private const val SWIPE_THRESHOLD_PX = 96f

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
            onCollapse = {},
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
