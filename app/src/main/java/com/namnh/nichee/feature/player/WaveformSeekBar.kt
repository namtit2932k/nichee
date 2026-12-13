package com.namnh.nichee.feature.player

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.namnh.nichee.domain.AudioTextFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Poweramp-inspired center-playhead scrolling waveform seek bar:
 * - Fixed vertical playhead hairline in the center
 * - Rounded vertical waveform bars scroll smoothly under the center line
 * - Played bars (left of center) are muted; upcoming bars (right of center) glow in warm accent
 * - Drag left to scrub forward, drag right to rewind 1:1 under your finger
 */
@Composable
fun ScrollingWaveformSeekBar(
    trackId: Long,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val bars = remember(trackId, safeDuration) { generateMusicalWaveform(trackId, BAR_COUNT) }

    var isScrubbing by remember(trackId) { mutableStateOf(false) }
    var scrubFraction by remember(trackId) { mutableFloatStateOf(0f) }

    val playbackFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val latestPlaybackFraction by rememberUpdatedState(playbackFraction)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)
    val latestDuration by rememberUpdatedState(safeDuration)

    val smoothFraction by animateFloatAsState(
        targetValue = if (isScrubbing) scrubFraction else playbackFraction,
        animationSpec = if (isScrubbing) {
            spring(stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        },
        label = "waveform_scroll_fraction",
    )

    val displayFraction = if (isScrubbing) scrubFraction else smoothFraction
    val displayPosMs = (displayFraction * safeDuration).toLong().coerceIn(0L, safeDuration)

    val density = LocalDensity.current
    val barWidthPx = with(density) { 4.dp.toPx() }
    val barGapPx = with(density) { 3.2.dp.toPx() }
    val barStepPx = barWidthPx + barGapPx
    val totalWaveWidthPx = barStepPx * (bars.size - 1).coerceAtLeast(1)

    val upcomingColor = MaterialTheme.colorScheme.primary
    val playedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
    val playheadColor = Color(0xFF0A0807).copy(alpha = 0.85f)
    val playheadGlow = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.22f)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .pointerInput(trackId, totalWaveWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isScrubbing = true
                            scrubFraction = latestPlaybackFraction
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            // Drag left -> waveform shifts left -> advances forward in song
                            val deltaFraction = -dragAmount / totalWaveWidthPx
                            scrubFraction = (scrubFraction + deltaFraction).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val targetMs = (scrubFraction * latestDuration).toLong().coerceIn(0L, latestDuration)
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
                        latestOnSeekTo((targetFraction * latestDuration).toLong().coerceIn(0L, latestDuration))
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

                    // Subtle horizontal vignette near far edges
                    val distRatio = (abs(xCenter - centerX) / centerX).coerceIn(0f, 1f)
                    val edgeAlpha = (1f - (distRatio * distRatio * 0.45f)).coerceIn(0.35f, 1f)

                    val amp = bars[i]
                    val barH = (minBarHeight + amp * (maxBarHeight - minBarHeight)).coerceAtMost(maxBarHeight)
                    val isPlayed = xCenter < centerX
                    val color = (if (isPlayed) playedColor else upcomingColor).copy(
                        alpha = (if (isPlayed) 0.42f else 0.92f) * edgeAlpha,
                    )

                    drawRoundRect(
                        color = color,
                        topLeft = Offset(xCenter - barWidthPx / 2f, centerY - barH / 2f),
                        size = Size(barWidthPx, barH),
                        cornerRadius = corner,
                    )
                }

                // Fixed center hairline playhead (subtle rim + crisp dark core, matching Poweramp)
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
                .padding(horizontal = 20.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = AudioTextFormatter.formatDuration(displayPosMs),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
            )
            Text(
                text = AudioTextFormatter.formatDuration(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
            )
        }
    }
}

/**
 * Generates an organic musical waveform envelope deterministically from [trackId]:
 * soft intro dots -> dynamic verse/chorus phrasing -> gentle outro taper.
 */
private fun generateMusicalWaveform(trackId: Long, count: Int): FloatArray {
    val rng = Random(trackId * 31L + 17L)
    val phase1 = rng.nextDouble(0.0, PI * 2)
    val phase2 = rng.nextDouble(0.0, PI * 2)
    val phase3 = rng.nextDouble(0.0, PI * 2)

    val raw = FloatArray(count)
    for (i in 0 until count) {
        val t = i.toDouble() / (count - 1).coerceAtLeast(1)
        // Natural intro & outro envelope (quiet dots at very start and end)
        val introRamp = ((t / 0.08).coerceIn(0.0, 1.0))
        val outroRamp = (((1.0 - t) / 0.06).coerceIn(0.0, 1.0))
        val phraseEnvelope = 0.42 +
            0.28 * sin(t * PI * 4.5 + phase1) +
            0.18 * sin(t * PI * 11.0 + phase2) +
            0.12 * sin(t * PI * 23.0 + phase3)
        val jitter = 0.35 + 0.65 * rng.nextDouble()
        val combined = (phraseEnvelope.coerceIn(0.15, 1.0) * jitter * introRamp * outroRamp)
        raw[i] = combined.toFloat().coerceIn(0.04f, 1f)
    }
    return raw
}

private const val BAR_COUNT = 150
