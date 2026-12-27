package com.namnh.nichee.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.namnh.nichee.R
import com.namnh.nichee.core.ui.TrackArtwork
import com.namnh.nichee.core.ui.albumCoverCacheKey
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens
import com.namnh.nichee.playback.PlaybackPositionState
import com.namnh.nichee.playback.PlaybackUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@Composable
fun MiniPlayerBar(
    playbackState: PlaybackUiState,
    positionStateFlow: StateFlow<PlaybackPositionState> = MutableStateFlow(playbackState.toPositionState()),
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    onSkipPrevious: (() -> Unit)? = null,
    compact: Boolean = false,
    tabletFloating: Boolean = false,
    active: Boolean = true,
) {
    val track = playbackState.currentTrack ?: return

    val cornerRadius = when {
        compact -> 12.dp
        tabletFloating -> 16.dp
        else -> 14.dp
    }
    val tokens = LocalNicheeThemeTokens.current
    val cardGradient = remember(tokens.miniPlayerGradient) {
        if (tokens.miniPlayerGradient.size >= 2) {
            Brush.horizontalGradient(tokens.miniPlayerGradient)
        } else {
            null
        }
    }
    val cardGradientModifier = if (cardGradient != null) {
        Modifier.background(cardGradient)
    } else {
        Modifier
    }
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            onClick = onOpenNowPlaying,
            shape = RoundedCornerShape(cornerRadius),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            shadowElevation = if (tabletFloating) 8.dp else 6.dp,
            modifier = Modifier
                .then(if (tabletFloating) Modifier.widthIn(max = 680.dp) else Modifier)
                .fillMaxWidth()
                .padding(
                    horizontal = if (tabletFloating) 16.dp else 10.dp,
                    vertical = when {
                        compact -> 4.dp
                        tabletFloating -> 8.dp
                        else -> 6.dp
                    },
                ),
        ) {
            Column(modifier = cardGradientModifier) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = when {
                                compact -> 8.dp
                                tabletFloating -> 14.dp
                                else -> 10.dp
                            },
                            vertical = if (compact) 4.dp else 8.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TrackArtwork(
                        trackUri = track.contentUri,
                        contentDescription = track.title,
                        size = when {
                            compact -> 34.dp
                            tabletFloating -> 48.dp
                            else -> 44.dp
                        },
                        shape = RoundedCornerShape(if (compact) 6.dp else 10.dp),
                        iconSize = if (compact) 16.dp else 22.dp,
                        cacheKey = track.albumCoverCacheKey(),
                    )
                    Spacer(modifier = Modifier.width(if (compact) 10.dp else 14.dp))
                    if (compact) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            val artistText = track.effectiveArtist.ifBlank { stringResource(R.string.unknown_artist) }
                            Text(
                                text = " · $artistText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.effectiveArtist.ifBlank { stringResource(R.string.unknown_artist) },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (tabletFloating && onSkipPrevious != null) {
                        IconButton(
                            onClick = onSkipPrevious,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = stringResource(R.string.player_previous),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.size(if (compact) 36.dp else 48.dp),
                    ) {
                        Icon(
                            imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = stringResource(
                                if (playbackState.isPlaying) R.string.player_pause else R.string.player_play,
                            ),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(if (compact) 24.dp else 28.dp),
                        )
                    }
                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier.size(if (compact) 36.dp else 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = stringResource(R.string.player_next),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(if (compact) 20.dp else 24.dp),
                        )
                    }
                }
                MiniPlayerProgressBar(
                    positionStateFlow = positionStateFlow,
                    fallbackDurationMs = playbackState.durationMs,
                    compact = compact,
                    active = active,
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    positionStateFlow: StateFlow<PlaybackPositionState>,
    fallbackDurationMs: Long,
    compact: Boolean,
    active: Boolean,
) {
    // Store latest position in a State read strictly inside onDrawBehind -> 0 recompositions/sec,
    // and unsubscribe while hidden beneath Now Playing or when Activity stops (screen-off, H-05).
    val latestPosState = remember { mutableStateOf(PlaybackPositionState(durationMs = fallbackDurationMs)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(active, positionStateFlow, lifecycleOwner) {
        if (!active) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            positionStateFlow.collect { latestPosState.value = it }
        }
    }
    val tokens = LocalNicheeThemeTokens.current
    val trackColor = MaterialTheme.colorScheme.outlineVariant
    val primaryColor = MaterialTheme.colorScheme.primary
    val gradientColors = tokens.progressGradient

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (compact) 2.dp else 2.5.dp)
            .drawWithCache {
                val fillBrush = if (gradientColors.size >= 2) {
                    Brush.horizontalGradient(gradientColors)
                } else {
                    null
                }
                onDrawBehind {
                    drawRect(color = trackColor)
                    val pos = latestPosState.value
                    val duration = pos.durationMs.takeIf { it > 0L } ?: fallbackDurationMs
                    val progress = if (duration > 0L) {
                        (pos.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val fillW = size.width * progress
                    if (fillW > 0.5f) {
                        val fillSize = Size(fillW, size.height)
                        if (fillBrush != null) {
                            drawRect(brush = fillBrush, size = fillSize)
                        } else {
                            drawRect(color = primaryColor, size = fillSize)
                        }
                    }
                }
            },
    )
}
