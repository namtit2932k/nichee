package com.namnh.nichee.feature.player

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.namnh.nichee.domain.AudioTextFormatter
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Poweramp-inspired center-playhead scrolling waveform seek bar running at display refresh rate (60/120fps):
 * - Fixed vertical playhead hairline in the center
 * - Smooth sub-pixel frame-synced conveyor scroll while playing (zero 500ms step stutter)
 * - Instant 1:1 finger tracking when dragging left (forward) or right (rewind)
 */
@Composable
fun ScrollingWaveformSeekBar(
    trackId: Long,
    positionMs: Long,
    positionUpdatedAtElapsedMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    barHeight: Dp = 74.dp,
    upcomingColor: Color = MaterialTheme.colorScheme.primary,
    playedColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    timeColor: Color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
    horizontalTimePadding: Dp = 20.dp,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val bars = remember(trackId, safeDuration) { generateMusicalWaveform(trackId, BAR_COUNT) }

    var isScrubbing by remember(trackId) { mutableStateOf(false) }
    var scrubFraction by remember(trackId) { mutableFloatStateOf(0f) }
    var livePosMs by remember(trackId) { mutableLongStateOf(positionMs.coerceIn(0L, safeDuration)) }

    // Frame-synced 60/120fps clock interpolation while playing so waveform glides seamlessly with zero stutter
    LaunchedEffect(trackId, isPlaying, positionMs, positionUpdatedAtElapsedMs, safeDuration, isScrubbing) {
        if (isScrubbing) return@LaunchedEffect
        val basePos = positionMs.coerceIn(0L, safeDuration)
        val anchorElapsed = if (positionUpdatedAtElapsedMs > 0L) {
            positionUpdatedAtElapsedMs
        } else {
            SystemClock.elapsedRealtime()
        }
        livePosMs = basePos
        if (!isPlaying) return@LaunchedEffect

        while (isActive) {
            withFrameNanos {
                val delta = (SystemClock.elapsedRealtime() - anchorElapsed).coerceAtLeast(0L)
                livePosMs = (basePos + delta).coerceIn(0L, safeDuration)
            }
        }
    }

    val playbackFraction = (livePosMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val latestPlaybackFraction by rememberUpdatedState(playbackFraction)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)
    val latestDuration by rememberUpdatedState(safeDuration)

    val displayFraction = if (isScrubbing) scrubFraction else playbackFraction
    val displayPosMs = if (isScrubbing) {
        (scrubFraction * safeDuration).toLong().coerceIn(0L, safeDuration)
    } else {
        livePosMs
    }

    val density = LocalDensity.current
    val barWidthPx = with(density) { 4.dp.toPx() }
    val barGapPx = with(density) { 3.2.dp.toPx() }
    val barStepPx = barWidthPx + barGapPx
    val totalWaveWidthPx = barStepPx * (bars.size - 1).coerceAtLeast(1)

    val playheadColor = MaterialTheme.colorScheme.background.copy(alpha = 0.9f)
    val playheadGlow = timeColor.copy(alpha = 0.25f)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .pointerInput(trackId, totalWaveWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isScrubbing = true
                            scrubFraction = latestPlaybackFraction
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val deltaFraction = -dragAmount / totalWaveWidthPx
                            scrubFraction = (scrubFraction + deltaFraction).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val targetMs = (scrubFraction * latestDuration).toLong().coerceIn(0L, latestDuration)
                            livePosMs = targetMs
                            latestOnSeekTo(targetMs)
                            isScrubbing = false
                        },
                        onDragCancel = {
                            isScrubbing = false
                        },
                    )
                }
                .pointerInput(trackId, totalWaveWidthPx) {
                    detectTapGestures { offset ->
                        val centerX = size.width / 2f
                        val dxFromCenter = offset.x - centerX
                        val deltaFraction = dxFromCenter / totalWaveWidthPx
                        val targetFraction = (latestPlaybackFraction + deltaFraction).coerceIn(0f, 1f)
                        val targetMs = (targetFraction * latestDuration).toLong().coerceIn(0L, latestDuration)
                        livePosMs = targetMs
                        latestOnSeekTo(targetMs)
                    }
                },
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val width = size.width
                val height = size.height
                val centerX = width / 2f
                val centerY = height / 2f
                val maxBarHeight = height * 0.88f
                val minBarHeight = barWidthPx * 1.15f
                val corner = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)

                val currentBarFloat = displayFraction * (bars.size - 1)
                val visibleHalfBars = (centerX / barStepPx).toInt() + 2
                val startIdx = (currentBarFloat.toInt() - visibleHalfBars).coerceAtLeast(0)
                val endIdx = (currentBarFloat.toInt() + visibleHalfBars).coerceAtMost(bars.lastIndex)

                for (i in startIdx..endIdx) {
                    val xCenter = centerX + (i - currentBarFloat) * barStepPx
                    if (xCenter < -barWidthPx || xCenter > width + barWidthPx) continue

                    val distRatio = (abs(xCenter - centerX) / centerX).coerceIn(0f, 1f)
                    val edgeAlpha = (1f - (distRatio * distRatio * 0.45f)).coerceIn(0.35f, 1f)

                    val amp = bars[i]
                    val barH = (minBarHeight + amp * (maxBarHeight - minBarHeight)).coerceAtMost(maxBarHeight)
                    val isPlayed = xCenter < centerX
                    val baseColor = if (isPlayed) playedColor else upcomingColor
                    val alpha = (if (isPlayed) 0.42f else 0.92f) * edgeAlpha

                    drawRoundRect(
                        color = baseColor.copy(alpha = alpha),
                        topLeft = Offset(xCenter - barWidthPx / 2f, centerY - barH / 2f),
                        size = Size(barWidthPx, barH),
                        cornerRadius = corner,
                    )
                }

                // Fixed center playhead hairline
                drawLine(
                    color = playheadGlow,
                    start = Offset(centerX, 2f),
                    end = Offset(centerX, height - 2f),
                    strokeWidth = 3.5f,
                )
                drawLine(
                    color = playheadColor,
                    start = Offset(centerX, 2f),
                    end = Offset(centerX, height - 2f),
                    strokeWidth = 2f,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalTimePadding, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = AudioTextFormatter.formatDuration(displayPosMs),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = timeColor,
            )
            Text(
                text = AudioTextFormatter.formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = timeColor,
            )
        }
    }
}

private fun generateMusicalWaveform(trackId: Long, count: Int): FloatArray {
    val rng = Random(trackId * 31L + 17L)
    val phase1 = rng.nextDouble(0.0, PI * 2)
    val phase2 = rng.nextDouble(0.0, PI * 2)
    val phase3 = rng.nextDouble(0.0, PI * 2)

    val raw = FloatArray(count)
    for (i in 0 until count) {
        val t = i.toDouble() / (count - 1).coerceAtLeast(1)
        val introRamp = (t / 0.07).coerceIn(0.0, 1.0)
        val outroRamp = ((1.0 - t) / 0.05).coerceIn(0.0, 1.0)
        val phraseEnvelope = 0.44 +
            0.28 * sin(t * PI * 4.5 + phase1) +
            0.18 * sin(t * PI * 11.0 + phase2) +
            0.12 * sin(t * PI * 23.0 + phase3)
        val jitter = 0.35 + 0.65 * rng.nextDouble()
        val combined = phraseEnvelope.coerceIn(0.15, 1.0) * jitter * introRamp * outroRamp
        raw[i] = combined.toFloat().coerceIn(0.05f, 1f)
    }
    return raw
}

private const val BAR_COUNT = 150
