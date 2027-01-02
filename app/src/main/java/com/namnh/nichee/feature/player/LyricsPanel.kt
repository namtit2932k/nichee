package com.namnh.nichee.feature.player

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.namnh.nichee.R
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.core.ui.DismissibleOverlaySheet
import com.namnh.nichee.core.ui.EmptyStateMessage
import com.namnh.nichee.core.ui.NicheePillButton
import com.namnh.nichee.core.ui.PlayPauseCircleButton
import com.namnh.nichee.core.ui.SheetDragHandle
import com.namnh.nichee.core.ui.TrackArtwork
import com.namnh.nichee.core.ui.albumCoverCacheKey
import com.namnh.nichee.core.ui.nicheeAmbientBackdrop
import com.namnh.nichee.core.ui.rememberDismissibleOverlaySheetState
import com.namnh.nichee.core.ui.sheetVerticalDismissDrag
import com.namnh.nichee.data.lyrics.LyricsCandidate
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.LyricLine
import com.namnh.nichee.domain.LyricsDocument
import com.namnh.nichee.domain.LyricsParser
import com.namnh.nichee.domain.LyricsSyncTier
import com.namnh.nichee.playback.PlaybackPositionState
import com.namnh.nichee.playback.PlaybackUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Full-screen synced lyrics sheet sharing the exact same dismiss physics as NowPlayingScreen:
 * - Large bold left-aligned typography with line and word-level highlight
 * - Swipe down from header, top overscroll, bottom bar, or left edge (or press Back) to return
 * - Tap any synced line to seek directly to that timestamp
 */
@Composable
fun LyricsPanel(
    track: Track,
    playbackState: PlaybackUiState,
    positionStateFlow: StateFlow<PlaybackPositionState> = EmptyPositionStateFlow,
    document: LyricsDocument?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRefresh: () -> Unit,
    onManualSearch: suspend (String) -> List<LyricsCandidate>,
    onSelectCandidate: (LyricsCandidate) -> Unit,
    ambientPrimaryGlowProvider: () -> Color = { Color.Transparent },
    ambientSecondaryGlowProvider: () -> Color = { Color.Transparent },
    modifier: Modifier = Modifier,
) {
    var showManualDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val sheetState = rememberDismissibleOverlaySheetState(onDismiss = onDismiss)

    // Derive activeLineIndex upstream with distinctUntilChanged so LyricsPanel only recomposes
    // when the active lyric line actually advances (not 4 times per second).
    val activeLineIndexFlow = remember(document, positionStateFlow) {
        if (document == null || document.tier == LyricsSyncTier.PLAIN) {
            flowOf(-1)
        } else {
            positionStateFlow
                .map { pos -> document.findActiveLineIndex(pos.positionMs) }
                .distinctUntilChanged()
        }
    }
    val initialActiveLine = remember(document) {
        if (document == null || document.tier == LyricsSyncTier.PLAIN) {
            -1
        } else {
            document.findActiveLineIndex(positionStateFlow.value.positionMs)
        }
    }
    val activeLineIndex by activeLineIndexFlow.collectAsStateWithLifecycle(initialValue = initialActiveLine)

    // Respect manual user scrolling: pause auto-scroll while dragging and for 3s after release.
    var lastUserScrollElapsedMs by remember { mutableLongStateOf(0L) }
    var hasInitialScrolled by remember(document) { mutableStateOf(false) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { inProgress ->
                if (inProgress) {
                    lastUserScrollElapsedMs = SystemClock.elapsedRealtime()
                }
            }
    }

    LaunchedEffect(activeLineIndex, document) {
        if (document != null && document.tier != LyricsSyncTier.PLAIN && activeLineIndex >= 0) {
            val target = (activeLineIndex - 2).coerceAtLeast(0)
            if (!hasInitialScrolled) {
                hasInitialScrolled = true
                listState.scrollToItem(target)
            } else if (!listState.isScrollInProgress &&
                SystemClock.elapsedRealtime() - lastUserScrollElapsedMs >= USER_SCROLL_AUTOSCROLL_PAUSE_MS
            ) {
                listState.animateScrollToItem(target)
            }
        }
    }

    BackHandler(onBack = onDismiss)

    // Adapts cleanly to OLED Dark (#000000) and Light themes
    val lyricsBg = MaterialTheme.colorScheme.background
    val activeInk = MaterialTheme.colorScheme.onBackground

    val isDarkLyricsSurface = lyricsBg.luminance() < 0.5f

    DismissibleOverlaySheet(
        state = sheetState,
        modifier = modifier,
        backgroundColor = lyricsBg,
        enableNestedScrollDismiss = true,
        enableLeftEdgeDismiss = true,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .nicheeAmbientBackdrop(),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawBehind {
                        val primary = ambientPrimaryGlowProvider()
                        if (primary != Color.Transparent) {
                            val topAlpha = if (isDarkLyricsSurface) 0.74f else 0.62f
                            val midAlpha = if (isDarkLyricsSurface) 0.38f else 0.28f
                            val tailAlpha = if (isDarkLyricsSurface) 0.12f else 0.08f
                            val secondaryRaw = ambientSecondaryGlowProvider()
                            val secondary = if (secondaryRaw != Color.Transparent) secondaryRaw else primary
                            val backdrop = Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to primary.copy(alpha = topAlpha),
                                    0.42f to secondary.copy(alpha = midAlpha),
                                    0.78f to secondary.copy(alpha = tailAlpha),
                                    1.0f to Color.Transparent,
                                ),
                            )
                            drawRect(brush = backdrop)
                        }
                    },
            )
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding(),
            ) {
                val isCompactHeight = maxHeight < 500.dp
                val useSplitLyrics = maxWidth >= 900.dp && maxWidth > maxHeight && !isCompactHeight
                val isTabletPortrait = maxWidth >= 600.dp && !useSplitLyrics

                val lyricsStageContent: @Composable (Modifier) -> Unit = { stageModifier ->
                    Box(modifier = stageModifier) {
                        when {
                            isLoading -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator(
                                            color = activeInk,
                                            modifier = Modifier.size(34.dp),
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text(
                                            text = stringResource(R.string.lyrics_loading),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = activeInk.copy(alpha = 0.7f),
                                        )
                                    }
                                }
                            }

                            document == null || document.lines.isEmpty() -> {
                                EmptyStateMessage(
                                    text = stringResource(R.string.lyrics_not_found),
                                    modifier = Modifier.sheetVerticalDismissDrag(state = sheetState),
                                    action = {
                                        NicheePillButton(
                                            onClick = { showManualDialog = true },
                                            containerColor = activeInk.copy(alpha = 0.14f),
                                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.lyrics_manual_search),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = activeInk,
                                            )
                                        }
                                    },
                                )
                            }

                            else -> {
                                val syncedFontSize = if (useSplitLyrics || isTabletPortrait) 27.sp else 25.sp
                                val syncedLineHeight = if (useSplitLyrics || isTabletPortrait) 37.sp else 34.sp
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 24.dp,
                                        end = 24.dp,
                                        top = if (isCompactHeight) 10.dp else 28.dp,
                                        bottom = if (isCompactHeight) 36.dp else 96.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 12.dp else 20.dp),
                                ) {
                                    itemsIndexed(
                                        items = document.lines,
                                        key = { idx, line -> "${idx}_${line.startMs}" },
                                        contentType = { _, _ -> "lyric_line" },
                                    ) { index, line ->
                                        val isSynced = document.tier != LyricsSyncTier.PLAIN
                                        val isActive = isSynced && index == activeLineIndex
                                        val isPast = isSynced && activeLineIndex > index

                                        val targetAlpha = when {
                                            !isSynced -> 0.92f
                                            isActive -> 1f
                                            isPast -> 0.46f
                                            else -> 0.34f
                                        }
                                        val animatedAlphaState = animateFloatAsState(
                                            targetValue = targetAlpha,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            label = "lyric_line_alpha",
                                        )

                                        val rowModifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .then(
                                                if (isSynced) {
                                                    Modifier.clickable { onSeekTo(line.startMs) }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                            .padding(vertical = 2.dp)

                                        if (isActive &&
                                            document.tier == LyricsSyncTier.WORD_SYNCED &&
                                            line.words.isNotEmpty()
                                        ) {
                                            WordSyncedLyricLine(
                                                document = document,
                                                lineIndex = index,
                                                line = line,
                                                positionStateFlow = positionStateFlow,
                                                activeInk = activeInk,
                                                fontSize = syncedFontSize,
                                                lineHeight = syncedLineHeight,
                                                modifier = rowModifier,
                                            )
                                        } else {
                                            Text(
                                                text = line.text,
                                                style = MaterialTheme.typography.headlineMedium.copy(
                                                    fontSize = if (isSynced) syncedFontSize else 22.sp,
                                                    lineHeight = if (isSynced) syncedLineHeight else 32.sp,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = activeInk,
                                                textAlign = TextAlign.Start,
                                                modifier = rowModifier.graphicsLayer {
                                                    alpha = animatedAlphaState.value
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (useSplitLyrics) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .widthIn(max = 1160.dp)
                            .fillMaxSize(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sheetVerticalDismissDrag(state = sheetState)
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.player_collapse),
                                    tint = activeInk,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            IconButton(onClick = { showManualDialog = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = stringResource(R.string.lyrics_manual_search),
                                    tint = activeInk.copy(alpha = 0.85f),
                                )
                            }
                            IconButton(onClick = onRefresh) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.lyrics_reload),
                                    tint = activeInk.copy(alpha = 0.72f),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(40.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .width(360.dp)
                                    .fillMaxHeight()
                                    .sheetVerticalDismissDrag(state = sheetState),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                TrackArtwork(
                                    trackUri = track.contentUri,
                                    cacheKey = track.albumCoverCacheKey(),
                                    contentDescription = track.title,
                                    size = 280.dp,
                                    shape = RoundedCornerShape(20.dp),
                                    iconSize = 84.dp,
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = activeInk,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = track.effectiveArtist.ifBlank { stringResource(R.string.unknown_artist) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = activeInk.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(modifier = Modifier.height(20.dp))
                                LyricsPlaybackBar(
                                    playbackState = playbackState,
                                    positionStateFlow = positionStateFlow,
                                    accentColor = MaterialTheme.colorScheme.primary,
                                    onAccentColor = MaterialTheme.colorScheme.onPrimary,
                                    compact = false,
                                    onTogglePlayPause = onTogglePlayPause,
                                    onSeekTo = onSeekTo,
                                )
                            }
                            lyricsStageContent(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .widthIn(max = 700.dp)
                            .fillMaxSize(),
                    ) {
                        // Draggable top header (shares dismiss physics with NowPlayingScreen)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sheetVerticalDismissDrag(state = sheetState)
                                .padding(
                                    horizontal = if (isCompactHeight) 14.dp else 20.dp,
                                    vertical = if (isCompactHeight) 2.dp else 8.dp,
                                ),
                        ) {
                            if (!isCompactHeight) {
                                SheetDragHandle(topPadding = 0.dp, bottomPadding = 8.dp)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(onClick = onDismiss) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = stringResource(R.string.player_collapse),
                                        tint = activeInk,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 6.dp),
                                ) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = activeInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = track.effectiveArtist.ifBlank {
                                            stringResource(R.string.unknown_artist)
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = activeInk.copy(alpha = 0.68f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { showManualDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = stringResource(R.string.lyrics_manual_search),
                                        tint = activeInk.copy(alpha = 0.85f),
                                    )
                                }
                                IconButton(onClick = onRefresh) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = stringResource(R.string.lyrics_reload),
                                        tint = activeInk.copy(alpha = 0.72f),
                                    )
                                }
                            }
                        }

                        // Scrollable synced lyrics stage
                        lyricsStageContent(
                            Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )

                        // Compact bottom playback bar with slim scrubber (also swipe-down dismissible)
                        LyricsPlaybackBar(
                            playbackState = playbackState,
                            positionStateFlow = positionStateFlow,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onAccentColor = MaterialTheme.colorScheme.onPrimary,
                            compact = isCompactHeight,
                            onTogglePlayPause = onTogglePlayPause,
                            onSeekTo = onSeekTo,
                            modifier = Modifier.sheetVerticalDismissDrag(state = sheetState),
                        )
                    }
                }
            }
        }
    }

    if (showManualDialog) {
        ManualLyricsSearchDialog(
            initialQuery = listOf(
                track.effectiveArtist.ifBlank { track.artist },
                LyricsParser.cleanTrackTitleForSearch(track.title),
            ).filter { it.isNotBlank() }.joinToString(" "),
            onDismiss = { showManualDialog = false },
            onSearch = onManualSearch,
            onPick = { candidate ->
                onSelectCandidate(candidate)
                showManualDialog = false
            },
        )
    }
}

@Composable
private fun WordSyncedLyricLine(
    document: LyricsDocument,
    lineIndex: Int,
    line: LyricLine,
    positionStateFlow: StateFlow<PlaybackPositionState>,
    activeInk: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    modifier: Modifier = Modifier,
) {
    val activeWordFlow = remember(document, lineIndex, positionStateFlow) {
        positionStateFlow
            .map { pos -> document.findActiveWordIndex(lineIndex, pos.positionMs) }
            .distinctUntilChanged()
    }
    val initialWordIdx = remember(document, lineIndex) {
        document.findActiveWordIndex(lineIndex, positionStateFlow.value.positionMs)
    }
    val activeWordIdx by activeWordFlow.collectAsStateWithLifecycle(initialValue = initialWordIdx)
    val annotated = remember(line, activeWordIdx, activeInk) {
        buildAnnotatedString {
            line.words.forEachIndexed { wIdx, word ->
                val wordColor = if (wIdx <= activeWordIdx) activeInk else activeInk.copy(alpha = 0.38f)
                withStyle(
                    SpanStyle(
                        color = wordColor,
                        fontWeight = FontWeight.Bold,
                    ),
                ) {
                    append(word.text)
                }
            }
        }
    }
    // Identical typography metrics to inactive lines prevent vertical layout jump on phones & tablets.
    Text(
        text = annotated,
        style = MaterialTheme.typography.headlineMedium.copy(
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.Bold,
        ),
        textAlign = TextAlign.Start,
        modifier = modifier,
    )
}

@Composable
private fun LyricsPlaybackBar(
    playbackState: PlaybackUiState,
    positionStateFlow: StateFlow<PlaybackPositionState>,
    accentColor: Color,
    onAccentColor: Color,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val barDuration = playbackState.durationMs.takeIf { it > 0L }
        ?: playbackState.currentTrack?.durationMs
        ?: 0L
    if (compact) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SlimLyricsProgressBar(
                trackId = playbackState.currentTrack?.id ?: 0L,
                positionStateFlow = positionStateFlow,
                fallbackDurationMs = barDuration,
                isPlaying = playbackState.isPlaying,
                accentColor = accentColor,
                onSeekTo = onSeekTo,
                modifier = Modifier.weight(1f),
            )
            PlayPauseCircleButton(
                isPlaying = playbackState.isPlaying,
                onClick = onTogglePlayPause,
                buttonSize = 44.dp,
                iconSize = 24.dp,
                containerColor = accentColor,
                contentColor = onAccentColor,
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SlimLyricsProgressBar(
            trackId = playbackState.currentTrack?.id ?: 0L,
            positionStateFlow = positionStateFlow,
            fallbackDurationMs = barDuration,
            isPlaying = playbackState.isPlaying,
            accentColor = accentColor,
            onSeekTo = onSeekTo,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(8.dp))
        PlayPauseCircleButton(
            isPlaying = playbackState.isPlaying,
            onClick = onTogglePlayPause,
            buttonSize = 52.dp,
            iconSize = 28.dp,
            containerColor = accentColor,
            contentColor = onAccentColor,
        )
    }
}

/**
 * Clean, minimal 60/120fps slim progress bar for the Lyrics view.
 */
@Composable
private fun SlimLyricsProgressBar(
    trackId: Long,
    positionStateFlow: StateFlow<PlaybackPositionState>,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDuration = fallbackDurationMs.coerceAtLeast(1L)
    var isDragging by remember(trackId) { mutableStateOf(false) }
    val dragFractionState = remember(trackId) { mutableFloatStateOf(0f) }
    val clock = rememberSmoothPlaybackClock(
        trackId = trackId,
        positionStateFlow = positionStateFlow,
        fallbackDurationMs = safeDuration,
        isPlaying = isPlaying,
        isUserScrubbing = isDragging,
        resetOnTrackChange = true,
    )
    val smoothPosState = clock.positionMsState
    val latestDuration by rememberUpdatedState(safeDuration)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)

    val thumbRadiusFactorState = animateFloatAsState(
        targetValue = if (isDragging) 1.35f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "slim_bar_thumb",
    )

    val seekBarDescription = stringResource(R.string.cd_playback_seekbar)

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .semantics {
                    val curMs = if (isDragging) {
                        (dragFractionState.floatValue * latestDuration).toLong().coerceIn(0L, latestDuration)
                    } else {
                        smoothPosState.doubleValue.toLong().coerceIn(0L, latestDuration)
                    }
                    val curFrac = (curMs.toFloat() / latestDuration.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    val curText = AudioTextFormatter.formatDuration(curMs)
                    val totalText = AudioTextFormatter.formatDuration(latestDuration)
                    contentDescription = seekBarDescription
                    stateDescription = "$curText / $totalText"
                    progressBarRangeInfo = ProgressBarRangeInfo(curFrac, 0f..1f)
                    setProgress { targetFrac ->
                        val targetMs = (targetFrac.coerceIn(0f, 1f) * latestDuration).toLong()
                        clock.commitSeek(targetMs)
                        latestOnSeekTo(targetMs)
                        true
                    }
                }
                .pointerInput(trackId) {
                    detectTapGestures { tapOffset ->
                        if (size.width > 0) {
                            val frac = (tapOffset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val targetMs = (frac * latestDuration).toLong().coerceIn(0L, latestDuration)
                            clock.commitSeek(targetMs)
                            latestOnSeekTo(targetMs)
                        }
                    }
                }
                .pointerInput(trackId) {
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            isDragging = true
                            if (size.width > 0) {
                                dragFractionState.floatValue = (startOffset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (size.width > 0) {
                                dragFractionState.floatValue =
                                    (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            }
                        },
                        onDragEnd = {
                            val targetMs = (dragFractionState.floatValue * latestDuration)
                                .toLong()
                                .coerceIn(0L, latestDuration)
                            clock.commitSeek(targetMs)
                            isDragging = false
                            latestOnSeekTo(targetMs)
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                    )
                },
        ) {
            val displayFraction = if (isDragging) {
                dragFractionState.floatValue
            } else {
                (smoothPosState.doubleValue / safeDuration.toDouble()).toFloat().coerceIn(0f, 1f)
            }
            val trackHeight = 3.5.dp.toPx()
            val centerY = size.height / 2f
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            val thumbBaseRadius = 5.dp.toPx()
            val thumbRadius = thumbBaseRadius * thumbRadiusFactorState.value
            val trackLeft = thumbBaseRadius
            val trackRight = (size.width - thumbBaseRadius).coerceAtLeast(trackLeft)
            val trackWidth = (trackRight - trackLeft).coerceAtLeast(1f)
            val activeX = trackLeft + trackWidth * displayFraction

            // Background track
            drawRoundRect(
                color = accentColor.copy(alpha = 0.20f),
                topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
                size = Size(trackWidth, trackHeight),
                cornerRadius = corner,
            )
            // Filled active bar
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
                size = Size((activeX - trackLeft).coerceAtLeast(0f), trackHeight),
                cornerRadius = corner,
            )
            // Minimal crisp thumb dot
            drawCircle(
                color = accentColor,
                radius = thumbRadius,
                center = Offset(activeX, centerY),
            )
        }

        SlimLyricsTimeRow(
            smoothPosState = smoothPosState,
            isDragging = isDragging,
            dragFractionState = dragFractionState,
            safeDurationMs = safeDuration,
            totalDurationMs = fallbackDurationMs,
            accentColor = accentColor,
        )
    }
}

@Composable
private fun SlimLyricsTimeRow(
    smoothPosState: State<Double>,
    isDragging: Boolean,
    dragFractionState: State<Float>,
    safeDurationMs: Long,
    totalDurationMs: Long,
    accentColor: Color,
) {
    val displaySecond by remember(safeDurationMs, isDragging, dragFractionState, smoothPosState) {
        derivedStateOf {
            val ms = if (isDragging) {
                (dragFractionState.value * safeDurationMs).toLong().coerceIn(0L, safeDurationMs)
            } else {
                smoothPosState.value.toLong().coerceIn(0L, safeDurationMs)
            }
            ms / 1_000L
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = AudioTextFormatter.formatDuration(displaySecond * 1_000L),
            style = MaterialTheme.typography.labelSmall,
            color = accentColor.copy(alpha = 0.68f),
        )
        Text(
            text = AudioTextFormatter.formatDuration(totalDurationMs),
            style = MaterialTheme.typography.labelSmall,
            color = accentColor.copy(alpha = 0.68f),
        )
    }
}

private const val USER_SCROLL_AUTOSCROLL_PAUSE_MS = 3_000L

@Composable
private fun ManualLyricsSearchDialog(
    initialQuery: String,
    onDismiss: () -> Unit,
    onSearch: suspend (String) -> List<LyricsCandidate>,
    onPick: (LyricsCandidate) -> Unit,
) {
    var query by remember { mutableStateOf(initialQuery) }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<LyricsCandidate>>(emptyList()) }
    var hasSearched by remember { mutableStateOf(false) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        searchJob?.cancel()
        searchJob = scope.launch {
            searching = true
            results = onSearch(q)
            hasSearched = true
            searching = false
        }
    }

    LaunchedEffect(Unit) {
        if (initialQuery.isNotBlank()) runSearch()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.lyrics_manual_search)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.lyrics_search_hint),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(onClick = ::runSearch) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.action_search),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                when {
                    searching -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }

                    hasSearched && results.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.lyrics_not_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp),
                        ) {
                            items(results, key = { it.id }, contentType = { "lyric_candidate" }) { item ->
                                val tierTag = when (item.tier) {
                                    LyricsSyncTier.WORD_SYNCED -> stringResource(R.string.lyrics_tier_word)
                                    LyricsSyncTier.LINE_SYNCED -> stringResource(R.string.lyrics_tier_line)
                                    LyricsSyncTier.PLAIN -> stringResource(R.string.lyrics_tier_plain)
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPick(item) }
                                        .padding(vertical = 8.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sub = listOf(item.artist, item.album)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" — ")
                                    if (sub.isNotBlank()) {
                                        Text(
                                            text = sub,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    val durStr = if (item.durationSec > 0) {
                                        " · ${AudioTextFormatter.formatDuration(item.durationSec * 1000L)}"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "$tierTag$durStr",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}
