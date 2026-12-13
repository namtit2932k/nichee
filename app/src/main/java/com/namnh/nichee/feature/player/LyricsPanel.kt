package com.namnh.nichee.feature.player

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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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
import com.namnh.nichee.core.ui.nicheeAmbientBackdrop
import com.namnh.nichee.core.ui.rememberDismissibleOverlaySheetState
import com.namnh.nichee.core.ui.sheetVerticalDismissDrag
import com.namnh.nichee.data.lyrics.LyricsCandidate
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.LyricsDocument
import com.namnh.nichee.domain.LyricsParser
import com.namnh.nichee.domain.LyricsSyncTier
import com.namnh.nichee.playback.PlaybackPositionState
import com.namnh.nichee.playback.PlaybackUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    positionStateFlow: StateFlow<PlaybackPositionState> = MutableStateFlow(playbackState.toPositionState()),
    document: LyricsDocument?,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRefresh: () -> Unit,
    onManualSearch: suspend (String) -> List<LyricsCandidate>,
    onSelectCandidate: (LyricsCandidate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showManualDialog by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val sheetState = rememberDismissibleOverlaySheetState(onDismiss = onDismiss)

    val livePosition by positionStateFlow.collectAsStateWithLifecycle()
    val positionMs = livePosition.positionMs
    val activeLineIndex = remember(document, positionMs) {
        document?.findActiveLineIndex(positionMs) ?: -1
    }

    LaunchedEffect(activeLineIndex, document) {
        if (document != null && document.tier != LyricsSyncTier.PLAIN && activeLineIndex >= 0) {
            val target = (activeLineIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    BackHandler(onBack = onDismiss)

    // Adapts cleanly to OLED Dark (#000000) and Light themes
    val lyricsBg = MaterialTheme.colorScheme.background
    val activeInk = MaterialTheme.colorScheme.onBackground

    DismissibleOverlaySheet(
        state = sheetState,
        modifier = modifier,
        backgroundColor = lyricsBg,
        enableNestedScrollDismiss = true,
        enableLeftEdgeDismiss = true,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .nicheeAmbientBackdrop()
                .safeDrawingPadding(),
        ) {
            val isCompactHeight = maxHeight < 500.dp

            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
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
                                text = track.effectiveArtist.ifBlank { stringResource(R.string.unknown_artist) },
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
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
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
                                    val animatedAlpha by animateFloatAsState(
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

                                    if (isActive && document.tier == LyricsSyncTier.WORD_SYNCED && line.words.isNotEmpty()) {
                                        val activeWordIdx = document.findActiveWordIndex(index, positionMs)
                                        val annotated = buildAnnotatedString {
                                            line.words.forEachIndexed { wIdx, word ->
                                                val wordColor = when {
                                                    wIdx <= activeWordIdx -> activeInk
                                                    else -> activeInk.copy(alpha = 0.38f)
                                                }
                                                withStyle(
                                                    SpanStyle(
                                                        color = wordColor,
                                                        fontWeight = FontWeight.ExtraBold,
                                                    ),
                                                ) {
                                                    append(word.text)
                                                }
                                            }
                                        }
                                        Text(
                                            text = annotated,
                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                fontSize = 26.sp,
                                                lineHeight = 35.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                            ),
                                            textAlign = TextAlign.Start,
                                            modifier = rowModifier,
                                        )
                                    } else {
                                        Text(
                                            text = line.text,
                                            style = MaterialTheme.typography.headlineMedium.copy(
                                                fontSize = if (isSynced) 25.sp else 21.sp,
                                                lineHeight = if (isSynced) 34.sp else 30.sp,
                                                fontWeight = FontWeight.Bold,
                                            ),
                                            color = activeInk.copy(alpha = animatedAlpha),
                                            textAlign = TextAlign.Start,
                                            modifier = rowModifier,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Compact bottom playback bar with slim scrubber (also swipe-down dismissible)
                LyricsPlaybackBar(
                    playbackState = playbackState,
                    livePosition = livePosition,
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
private fun LyricsPlaybackBar(
    playbackState: PlaybackUiState,
    livePosition: PlaybackPositionState,
    accentColor: Color,
    onAccentColor: Color,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val barDuration = playbackState.durationMs.takeIf { it > 0L } ?: livePosition.durationMs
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
                positionMs = livePosition.positionMs,
                positionUpdatedAtElapsedMs = livePosition.updatedAtElapsedMs,
                durationMs = barDuration,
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
            positionMs = livePosition.positionMs,
            positionUpdatedAtElapsedMs = livePosition.updatedAtElapsedMs,
            durationMs = barDuration,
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
    positionMs: Long,
    positionUpdatedAtElapsedMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember(trackId) { mutableStateOf(false) }
    var dragFraction by remember(trackId) { mutableFloatStateOf(0f) }
    val clock = rememberSmoothPlaybackClock(
        trackId = trackId,
        positionMs = positionMs,
        positionUpdatedAtElapsedMs = positionUpdatedAtElapsedMs,
        durationMs = safeDuration,
        isPlaying = isPlaying,
        isUserScrubbing = isDragging,
        resetOnTrackChange = true,
    )
    val smoothPosState = clock.positionMsState
    val latestDuration by rememberUpdatedState(safeDuration)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)

    val displaySecond by remember(trackId, safeDuration) {
        derivedStateOf {
            val ms = if (isDragging) {
                (dragFraction * safeDuration).toLong().coerceIn(0L, safeDuration)
            } else {
                smoothPosState.doubleValue.toLong().coerceIn(0L, safeDuration)
            }
            ms / 1_000L
        }
    }

    val thumbRadiusFactor by animateFloatAsState(
        targetValue = if (isDragging) 1.35f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "slim_bar_thumb",
    )

    Column(modifier = modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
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
                                dragFraction = (startOffset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (size.width > 0) {
                                dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            }
                        },
                        onDragEnd = {
                            val targetMs = (dragFraction * latestDuration).toLong().coerceIn(0L, latestDuration)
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
                dragFraction
            } else {
                (smoothPosState.doubleValue / safeDuration.toDouble()).toFloat().coerceIn(0f, 1f)
            }
            val trackHeight = 3.5.dp.toPx()
            val centerY = size.height / 2f
            val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            val thumbBaseRadius = 5.dp.toPx()
            val thumbRadius = thumbBaseRadius * thumbRadiusFactor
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
                text = AudioTextFormatter.formatDuration(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = accentColor.copy(alpha = 0.68f),
            )
        }
    }
}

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
    val scope = rememberCoroutineScope()

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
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
                            items(results, key = { it.id }) { item ->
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
