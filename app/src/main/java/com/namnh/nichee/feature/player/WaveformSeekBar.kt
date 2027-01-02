package com.namnh.nichee.feature.player

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.namnh.nichee.R
import com.namnh.nichee.core.ui.LocalHapticFeedbackEnabled
import com.namnh.nichee.core.ui.performNicheeHapticClick
import com.namnh.nichee.domain.AudioTextFormatter
import com.namnh.nichee.domain.SleepTimerState
import com.namnh.nichee.playback.PlaybackPositionState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal val EmptyPositionStateFlow: StateFlow<PlaybackPositionState> = MutableStateFlow(PlaybackPositionState())
internal val EmptySleepTimerStateFlow: StateFlow<SleepTimerState> = MutableStateFlow(SleepTimerState())

/**
 * Advances the visual playback clock using vsync frame delta (`dtMs`) while gently phase-locking
 * onto MediaController's periodic position reports. Prevents 250ms Binder IPC jitter from snapping
 * the playhead backwards or skipping frames during normal playback.
 */
internal fun advanceSmoothPlaybackPositionMs(
    currentPosMs: Double,
    dtMs: Double,
    reportedPosMs: Long,
    reportedAtElapsedMs: Long,
    nowElapsedMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isExplicitSeek: Boolean = false,
): Double {
    val maxDuration = durationMs.coerceAtLeast(1L).toDouble()
    val extrapolated = if (isPlaying && reportedAtElapsedMs > 0L) {
        val elapsedSinceReport = (nowElapsedMs - reportedAtElapsedMs).coerceAtLeast(0L)
        reportedPosMs + elapsedSinceReport
    } else {
        reportedPosMs
    }.toDouble().coerceIn(0.0, maxDuration)

    if (!isPlaying || isExplicitSeek) return extrapolated

    val drift = extrapolated - currentPosMs
    // During continuous playback, only hard-resync on extreme discontinuities (e.g. wake from Doze
    // or a missed external seek). Normal AudioTrack/Bluetooth/crossfade startup priming lag
    // (often 250-600 ms arriving ~2 s after track start) is absorbed smoothly via monotonic PLL
    // rate trim so the playhead and elapsed-second display NEVER jump backwards.
    if (drift > EXTREME_FORWARD_RESYNC_MS || drift < -EXTREME_BACKWARD_RESYNC_MS) {
        return extrapolated
    }
    val rateCorrection = if (abs(drift) <= NORMAL_JITTER_BAND_MS) {
        (drift / NORMAL_PHASE_LOCK_WINDOW_MS).coerceIn(-MAX_NORMAL_RATE_TRIM, MAX_NORMAL_RATE_TRIM)
    } else {
        (drift / LARGE_DRIFT_LOCK_WINDOW_MS).coerceIn(-MAX_BACKWARD_RATE_TRIM, MAX_FORWARD_RATE_TRIM)
    }
    val step = dtMs.coerceIn(0.0, MAX_FRAME_DELTA_MS) * (1.0 + rateCorrection)
    return (currentPosMs + step).coerceIn(0.0, maxDuration)
}

internal fun computeInitialSmoothPositionMs(
    positionMs: Long,
    positionUpdatedAtElapsedMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    nowElapsedMs: Long = SystemClock.elapsedRealtime(),
): Double {
    val maxDuration = durationMs.coerceAtLeast(1L).toDouble()
    val base = if (isPlaying && positionUpdatedAtElapsedMs > 0L) {
        positionMs + (nowElapsedMs - positionUpdatedAtElapsedMs).coerceAtLeast(0L)
    } else {
        positionMs
    }
    return base.toDouble().coerceIn(0.0, maxDuration)
}

/**
 * Vsync-driven playback clock shared by seek bars (Now Playing waveform & Lyrics slim bar).
 * Exposes `positionMsState` so Canvas draws read sub-millisecond progress without recomposing parents.
 */
@Stable
internal class SmoothPlaybackClock(initialPositionMs: Double, initialSeekNonce: Long = 0L) {
    val positionMsState = mutableDoubleStateOf(initialPositionMs)
    var seekGraceUntilElapsedMs: Long = 0L
    var lastAppliedSeekNonce: Long = initialSeekNonce

    fun commitSeek(targetMs: Long, graceMs: Long = SEEK_GRACE_MS) {
        positionMsState.doubleValue = targetMs.toDouble()
        seekGraceUntilElapsedMs = SystemClock.elapsedRealtime() + graceMs
    }

    fun resetTo(positionMs: Double, seekNonce: Long = lastAppliedSeekNonce) {
        seekGraceUntilElapsedMs = 0L
        lastAppliedSeekNonce = seekNonce
        positionMsState.doubleValue = positionMs
    }
}

@Composable
internal fun rememberSmoothPlaybackClock(
    trackId: Long,
    positionStateFlow: StateFlow<PlaybackPositionState>,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    isUserScrubbing: Boolean,
    resetOnTrackChange: Boolean = true,
    pausedSyncEnabled: Boolean = true,
    activeTrackIdProvider: () -> Long = { trackId },
): SmoothPlaybackClock {
    val safeFallbackDuration = fallbackDurationMs.coerceAtLeast(1L)
    val clock = remember(if (resetOnTrackChange) trackId else Unit) {
        val snap = positionStateFlow.value
        val dur = (snap.durationMs.takeIf { it > 0L } ?: safeFallbackDuration).coerceAtLeast(1L)
        SmoothPlaybackClock(
            initialPositionMs = computeInitialSmoothPositionMs(
                positionMs = snap.positionMs,
                positionUpdatedAtElapsedMs = snap.updatedAtElapsedMs,
                durationMs = dur,
                isPlaying = isPlaying,
            ),
            initialSeekNonce = snap.seekNonce,
        )
    }

    val latestFallbackDuration by rememberUpdatedState(safeFallbackDuration)
    val latestActiveTrackIdProvider by rememberUpdatedState(activeTrackIdProvider)
    val lifecycleOwner = LocalLifecycleOwner.current

    // Keep static position synced while paused (e.g. external seek or session restore)
    // without causing parent recompositions; unsubscribes automatically on ON_STOP (screen-off).
    LaunchedEffect(trackId, isPlaying, isUserScrubbing, pausedSyncEnabled, positionStateFlow, lifecycleOwner) {
        if (isPlaying || isUserScrubbing || !pausedSyncEnabled) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            positionStateFlow.collect { pos ->
                val expectedId = latestActiveTrackIdProvider()
                if (pos.trackId > 0L && expectedId > 0L && pos.trackId != expectedId) return@collect
                clock.lastAppliedSeekNonce = pos.seekNonce
                if (SystemClock.elapsedRealtime() >= clock.seekGraceUntilElapsedMs) {
                    val dur = (pos.durationMs.takeIf { it > 0L } ?: latestFallbackDuration).coerceAtLeast(1L)
                    clock.positionMsState.doubleValue = pos.positionMs.coerceIn(0L, dur).toDouble()
                }
            }
        }
    }

    // Long-lived display-refresh loop reading positionStateFlow.value lock-free (0 recompositions/sec).
    // Deliberately omits `trackId` from the key so track transitions never drop a vsync frame or
    // bounce PlaybackController's 250 ms ticker subscription count (`1 -> 0 -> 1`).
    LaunchedEffect(isPlaying, isUserScrubbing, positionStateFlow, lifecycleOwner) {
        if (!isPlaying || isUserScrubbing) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val keepAliveJob = launch {
                positionStateFlow.collect {
                    /* Keeps PlaybackController position ticker active with 0 recompositions */
                }
            }
            try {
                var lastFrameNanos = 0L
                while (isActive) {
                    withFrameNanos { frameNanos ->
                        val dtMs = if (lastFrameNanos == 0L) {
                            0.0
                        } else {
                            ((frameNanos - lastFrameNanos) / 1_000_000.0).coerceIn(0.0, MAX_FRAME_DELTA_MS)
                        }
                        lastFrameNanos = frameNanos
                        val nowElapsed = SystemClock.elapsedRealtime()
                        val pos = positionStateFlow.value
                        val expectedId = latestActiveTrackIdProvider()
                        val isTrackMatched = pos.trackId <= 0L || expectedId <= 0L || pos.trackId == expectedId
                        val dur = (
                            (if (isTrackMatched) pos.durationMs.takeIf { it > 0L } else null)
                                ?: latestFallbackDuration
                            ).coerceAtLeast(1L)
                        val seekNonceChanged = isTrackMatched && pos.seekNonce != clock.lastAppliedSeekNonce
                        if (seekNonceChanged) {
                            clock.lastAppliedSeekNonce = pos.seekNonce
                        }
                        val inSeekGrace = nowElapsed < clock.seekGraceUntilElapsedMs
                        clock.positionMsState.doubleValue = if (!isTrackMatched || inSeekGrace) {
                            (clock.positionMsState.doubleValue + dtMs).coerceIn(0.0, dur.toDouble())
                        } else {
                            advanceSmoothPlaybackPositionMs(
                                currentPosMs = clock.positionMsState.doubleValue,
                                dtMs = dtMs,
                                reportedPosMs = pos.positionMs,
                                reportedAtElapsedMs = pos.updatedAtElapsedMs,
                                nowElapsedMs = nowElapsed,
                                durationMs = dur,
                                isPlaying = true,
                                isExplicitSeek = seekNonceChanged,
                            )
                        }
                    }
                }
            } finally {
                keepAliveJob.cancel()
            }
        }
    }

    return clock
}

/**
 * Center-playhead scrolling waveform seek bar running at display refresh rate (60/120fps):
 * - Fixed vertical playhead hairline in the center
 * - Vsync phase-locked sub-pixel conveyor scroll (zero 250ms IPC snaps, draw-phase only)
 * - Exact pixel-level progressive fill as each bar glides across the center playhead needle
 * - Fluid vertical bar-height morph when switching tracks
 * - Instant 1:1 finger tracking when dragging left (forward) or right (rewind)
 */
@Composable
fun ScrollingWaveformSeekBar(
    trackId: Long,
    positionStateFlow: StateFlow<PlaybackPositionState>,
    fallbackDurationMs: Long,
    isPlaying: Boolean,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onScrubbingChanged: (Boolean) -> Unit = {},
    barHeight: Dp = 74.dp,
    upcomingColor: Color = MaterialTheme.colorScheme.primary,
    playedColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    timeColor: Color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
    horizontalTimePadding: Dp = 20.dp,
) {
    val safeDuration = fallbackDurationMs.coerceAtLeast(1L)
    val incomingBars = remember(trackId) { generateMusicalWaveform(trackId, BAR_COUNT) }

    var isScrubbing by remember { mutableStateOf(false) }
    val scrubFractionState = remember { mutableFloatStateOf(0f) }
    val scrubFocusState = animateFloatAsState(
        targetValue = if (isScrubbing) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (isScrubbing) 170 else 240,
            easing = FastOutSlowInEasing,
        ),
        label = "waveform_scrub_focus",
    )
    val view = LocalView.current
    val latestHapticsEnabled by rememberUpdatedState(LocalHapticFeedbackEnabled.current)
    val latestOnScrubbingChanged by rememberUpdatedState(onScrubbingChanged)

    LaunchedEffect(isScrubbing) {
        latestOnScrubbingChanged(isScrubbing)
    }

    // Atomic rendered state: Canvas ALWAYS reads renderedBars/renderedDuration so Frame 0 on a
    // track change NEVER flashes NEW -> OLD -> NEW before LaunchedEffect snaps barMorph to 0f.
    var renderedTrackId by remember { mutableLongStateOf(trackId) }
    var renderedBars by remember { mutableStateOf(incomingBars) }
    var renderedDuration by remember { mutableLongStateOf(safeDuration) }
    var prevSlotAmps by remember { mutableStateOf(FloatArray(MORPH_SLOT_COUNT) { Float.NaN }) }
    var morphBaseIdx by remember { mutableIntStateOf(0) }
    val barMorph = remember { Animatable(1f) }

    val clock = rememberSmoothPlaybackClock(
        trackId = trackId,
        positionStateFlow = positionStateFlow,
        fallbackDurationMs = safeDuration,
        isPlaying = isPlaying,
        isUserScrubbing = isScrubbing,
        resetOnTrackChange = false,
        pausedSyncEnabled = renderedTrackId == trackId,
        activeTrackIdProvider = { renderedTrackId },
    )
    val smoothPosState = clock.positionMsState

    val latestDuration by rememberUpdatedState(safeDuration)
    val latestOnSeekTo by rememberUpdatedState(onSeekTo)

    LaunchedEffect(safeDuration) {
        if (renderedTrackId == trackId) {
            renderedDuration = safeDuration
        }
    }

    LaunchedEffect(trackId) {
        if (renderedTrackId != trackId) {
            val prevFrac = (smoothPosState.doubleValue / renderedDuration.coerceAtLeast(1L).toDouble())
                .toFloat()
                .coerceIn(0f, 1f)
            val prevCenterIdx = (prevFrac * (renderedBars.size - 1)).roundToInt()
            val curMorph = barMorph.value
            val captured = FloatArray(MORPH_SLOT_COUNT) { Float.NaN }
            for (slot in -MORPH_SLOT_RADIUS..MORPH_SLOT_RADIUS) {
                val arrayIdx = slot + MORPH_SLOT_RADIUS
                val idx = prevCenterIdx + slot
                val targetAmp = if (idx in renderedBars.indices) renderedBars[idx] else Float.NaN
                val startAmp = if (curMorph < 0.999f) prevSlotAmps[arrayIdx] else targetAmp
                if (!startAmp.isNaN() || !targetAmp.isNaN()) {
                    val stagger = (abs(slot) * 0.013f).coerceAtMost(0.36f)
                    val localT = ((curMorph - stagger) / (1f - stagger)).coerceIn(0f, 1f)
                    val eased = localT * localT * localT * (localT * (localT * 6f - 15f) + 10f)
                    val breath = (1.0 - 0.36 * sin(eased * PI)).toFloat()
                    val fromVal = if (startAmp.isNaN()) 0f else startAmp
                    val toVal = if (targetAmp.isNaN()) 0f else targetAmp
                    val liveAmp = (fromVal + (toVal - fromVal) * eased) * breath
                    if (liveAmp > 0.01f) {
                        captured[arrayIdx] = liveAmp
                    }
                }
            }
            // Swap atomically in a single frame commit: Frame 0 holds old bars, Frame 1 starts morph at t=0
            val snap = positionStateFlow.value
            val snapMatchesNew = snap.trackId <= 0L || snap.trackId == trackId
            val targetDuration = (fallbackDurationMs.takeIf { it > 0L } ?: snap.durationMs).coerceAtLeast(1L)
            val initialPosMs = if (snapMatchesNew) {
                computeInitialSmoothPositionMs(
                    positionMs = snap.positionMs,
                    positionUpdatedAtElapsedMs = snap.updatedAtElapsedMs,
                    durationMs = targetDuration,
                    isPlaying = isPlaying,
                )
            } else {
                0.0
            }
            val initialFrac = (initialPosMs / targetDuration.toDouble()).toFloat().coerceIn(0f, 1f)
            morphBaseIdx = (initialFrac * (incomingBars.size - 1)).roundToInt()
            prevSlotAmps = captured
            renderedTrackId = trackId
            renderedBars = incomingBars
            renderedDuration = targetDuration
            isScrubbing = false
            clock.resetTo(initialPosMs, seekNonce = snap.seekNonce)
            barMorph.snapTo(0f)
            barMorph.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = BAR_MORPH_DURATION_MS,
                    easing = WaveformMorphEasing,
                ),
            )
        } else {
            renderedDuration = safeDuration
        }
    }

    val density = LocalDensity.current
    val barWidthPx = with(density) { 4.dp.toPx() }
    val barGapPx = with(density) { 3.2.dp.toPx() }
    val barStepPx = barWidthPx + barGapPx
    val totalWaveWidthPx = barStepPx * (renderedBars.size - 1).coerceAtLeast(1)

    val playheadColor = MaterialTheme.colorScheme.background.copy(alpha = 0.72f)
    val playheadGlow = timeColor.copy(alpha = 0.24f)
    val seekBarDescription = stringResource(R.string.cd_playback_seekbar)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .semantics {
                    val curMs = if (isScrubbing) {
                        (scrubFractionState.floatValue * latestDuration).toLong().coerceIn(0L, latestDuration)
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
                .pointerInput(trackId, totalWaveWidthPx) {
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isScrubbing = true
                            performNicheeHapticClick(view, latestHapticsEnabled)
                            scrubFractionState.floatValue = (smoothPosState.doubleValue / latestDuration.toDouble())
                                .toFloat()
                                .coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val deltaFraction = -dragAmount / totalWaveWidthPx
                            scrubFractionState.floatValue =
                                (scrubFractionState.floatValue + deltaFraction).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            val targetMs = (scrubFractionState.floatValue * latestDuration)
                                .toLong()
                                .coerceIn(0L, latestDuration)
                            clock.commitSeek(targetMs)
                            latestOnSeekTo(targetMs)
                            performNicheeHapticClick(view, latestHapticsEnabled)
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
                        val currentFrac = (smoothPosState.doubleValue / latestDuration.toDouble())
                            .toFloat()
                            .coerceIn(0f, 1f)
                        val deltaFraction = dxFromCenter / totalWaveWidthPx
                        val targetFraction = (currentFrac + deltaFraction).coerceIn(0f, 1f)
                        val targetMs = (targetFraction * latestDuration).toLong().coerceIn(0L, latestDuration)
                        clock.commitSeek(targetMs)
                        latestOnSeekTo(targetMs)
                    }
                },
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val activeBars = renderedBars
                val activeDuration = renderedDuration.coerceAtLeast(1L)
                val width = size.width
                val height = size.height
                // Lock playhead split to an exact physical pixel boundary so left/right clipped fills meet with 0px seam
                val focus = scrubFocusState.value
                val centerX = (width / 2f).roundToInt().toFloat()
                val centerY = height / 2f
                val maxBarHeight = height * (0.82f + focus * 0.14f)
                val minBarHeight = barWidthPx * (1.15f + focus * 0.25f)
                val playedAlphaBase = 0.36f + focus * 0.16f
                val upcomingAlphaBase = 0.90f + focus * 0.10f
                val corner = CornerRadius(barWidthPx / 2f, barWidthPx / 2f)

                // Read smoothPosState, scrubFractionState & barMorph ONLY in the draw phase -> zero per-frame recomposition
                val displayFraction = if (isScrubbing) {
                    scrubFractionState.floatValue
                } else {
                    (smoothPosState.doubleValue / activeDuration.toDouble()).toFloat().coerceIn(0f, 1f)
                }

                val currentBarFloat = displayFraction * (activeBars.size - 1)
                val visibleHalfBars = (centerX / barStepPx).toInt() + 2
                val morphT = barMorph.value

                if (morphT < 0.999f) {
                    // Fluid vertical bar morphing across track changes (locked baseIdx avoids mid-morph 1-bar jump)
                    val baseIdx = morphBaseIdx
                    val subOffset = (baseIdx - currentBarFloat) * barStepPx
                    val prevAmps = prevSlotAmps
                    for (slot in -visibleHalfBars..visibleHalfBars) {
                        val xCenter = centerX + slot * barStepPx + subOffset
                        val barLeft = xCenter - barWidthPx / 2f
                        val barRight = xCenter + barWidthPx / 2f
                        if (barRight < 0f || barLeft > width) continue

                        val prevIdx = slot + MORPH_SLOT_RADIUS
                        val prevAmp = if (prevIdx in prevAmps.indices) prevAmps[prevIdx] else Float.NaN
                        val newIdx = baseIdx + slot
                        val newAmp = if (newIdx in activeBars.indices) activeBars[newIdx] else Float.NaN
                        val hasPrev = !prevAmp.isNaN()
                        val hasNew = !newAmp.isNaN()
                        if (!hasPrev && !hasNew) continue

                        val stagger = (abs(slot) * 0.013f).coerceAtMost(0.36f)
                        val localT = ((morphT - stagger) / (1f - stagger)).coerceIn(0f, 1f)
                        // Quintic smoothstep: ultra-soft start and long gentle settle as bars grow/shrink
                        val eased = localT * localT * localT * (localT * (localT * 6f - 15f) + 10f)

                        val prevH = if (hasPrev) {
                            (minBarHeight + prevAmp * (maxBarHeight - minBarHeight)).coerceAtMost(maxBarHeight)
                        } else {
                            0f
                        }
                        val newH = if (hasNew) {
                            (minBarHeight + newAmp * (maxBarHeight - minBarHeight)).coerceAtMost(maxBarHeight)
                        } else {
                            0f
                        }
                        val baseH = prevH + (newH - prevH) * eased
                        // Gentle elastic dip & rise so columns visibly breathe down and back up smoothly
                        val breath = if (hasPrev && hasNew) {
                            (1.0 - 0.36 * sin(eased * PI)).toFloat()
                        } else {
                            1f
                        }
                        val barH = baseH * breath
                        if (barH < 1f) continue

                        val presenceAlpha = when {
                            hasPrev && hasNew -> 1f
                            hasNew -> eased
                            else -> 1f - eased
                        }
                        val distRatio = (abs(xCenter - centerX) / centerX).coerceIn(0f, 1f)
                        val edgeAlpha = (1f - (distRatio * distRatio * 0.45f)).coerceIn(0.35f, 1f) * presenceAlpha

                        drawSplitWaveformBar(
                            barLeft = barLeft,
                            barRight = barRight,
                            barTop = centerY - barH / 2f,
                            barWidth = barWidthPx,
                            barHeight = barH,
                            corner = corner,
                            centerX = centerX,
                            playedPaint = playedColor.copy(alpha = playedAlphaBase * edgeAlpha),
                            upcomingPaint = upcomingColor.copy(alpha = upcomingAlphaBase * edgeAlpha),
                        )
                    }
                } else {
                    val startIdx = (currentBarFloat.toInt() - visibleHalfBars).coerceAtLeast(0)
                    val endIdx = (currentBarFloat.toInt() + visibleHalfBars).coerceAtMost(activeBars.lastIndex)

                    for (i in startIdx..endIdx) {
                        val xCenter = centerX + (i - currentBarFloat) * barStepPx
                        val barLeft = xCenter - barWidthPx / 2f
                        val barRight = xCenter + barWidthPx / 2f
                        if (barRight < 0f || barLeft > width) continue

                        val distRatio = (abs(xCenter - centerX) / centerX).coerceIn(0f, 1f)
                        val edgeAlpha = (1f - (distRatio * distRatio * 0.45f)).coerceIn(0.35f, 1f)

                        val amp = activeBars[i]
                        val barH = (minBarHeight + amp * (maxBarHeight - minBarHeight)).coerceAtMost(maxBarHeight)

                        drawSplitWaveformBar(
                            barLeft = barLeft,
                            barRight = barRight,
                            barTop = centerY - barH / 2f,
                            barWidth = barWidthPx,
                            barHeight = barH,
                            corner = corner,
                            centerX = centerX,
                            playedPaint = playedColor.copy(alpha = playedAlphaBase * edgeAlpha),
                            upcomingPaint = upcomingColor.copy(alpha = upcomingAlphaBase * edgeAlpha),
                        )
                    }
                }

                // Crisp slim center playhead hairline that intensifies smoothly during active scrubbing
                val activePlayheadGlow = lerp(playheadGlow, upcomingColor.copy(alpha = 0.46f), focus)
                val activePlayheadCore = lerp(playheadColor, upcomingColor, focus * 0.85f)
                drawLine(
                    color = activePlayheadGlow,
                    start = Offset(centerX, 2f),
                    end = Offset(centerX, height - 2f),
                    strokeWidth = 2.2f + focus * 2.6f,
                )
                drawLine(
                    color = activePlayheadCore,
                    start = Offset(centerX, 2f),
                    end = Offset(centerX, height - 2f),
                    strokeWidth = 1.2f + focus * 1.1f,
                )
            }
        }

        // Isolated leaf so elapsed-second ticks & continuous drag scrubbing update without recomposing the waveform Canvas.
        WaveformTimeRow(
            smoothPosState = smoothPosState,
            isScrubbing = isScrubbing,
            scrubFractionState = scrubFractionState,
            scrubFocusState = scrubFocusState,
            renderedDurationMs = renderedDuration,
            totalDurationMs = fallbackDurationMs.takeIf { it > 0L } ?: renderedDuration,
            timeColor = timeColor,
            horizontalPadding = horizontalTimePadding,
        )
    }
}

@Composable
private fun WaveformTimeRow(
    smoothPosState: State<Double>,
    isScrubbing: Boolean,
    scrubFractionState: State<Float>,
    scrubFocusState: State<Float>,
    renderedDurationMs: Long,
    totalDurationMs: Long,
    timeColor: Color,
    horizontalPadding: Dp,
) {
    val displaySecond by remember(renderedDurationMs, isScrubbing, scrubFractionState, smoothPosState) {
        derivedStateOf {
            val dur = renderedDurationMs.coerceAtLeast(1L)
            val ms = if (isScrubbing) {
                (scrubFractionState.value * dur).toLong().coerceIn(0L, dur)
            } else {
                smoothPosState.value.toLong().coerceIn(0L, dur)
            }
            ms / 1_000L
        }
    }
    val pillSurface = MaterialTheme.colorScheme.surfaceVariant
    val activeTextColor = MaterialTheme.colorScheme.onBackground
    val timeStyle = MaterialTheme.typography.labelMedium.copy(
        fontWeight = if (isScrubbing) FontWeight.Bold else FontWeight.SemiBold,
        fontFeatureSettings = "tnum",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val f = scrubFocusState.value
                    val s = 1f + f * 0.24f
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .drawBehind {
                    val f = scrubFocusState.value
                    if (f > 0.01f) {
                        val r = size.height / 2f
                        drawRoundRect(
                            color = pillSurface.copy(alpha = f * 0.90f),
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                }
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = AudioTextFormatter.formatDuration(displaySecond * 1_000L),
                style = timeStyle,
                color = if (isScrubbing) activeTextColor else timeColor,
            )
        }
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val f = scrubFocusState.value
                    val s = 1f + f * 0.10f
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(1f, 0.5f)
                }
                .drawBehind {
                    val f = scrubFocusState.value
                    if (f > 0.01f) {
                        val r = size.height / 2f
                        drawRoundRect(
                            color = pillSurface.copy(alpha = f * 0.72f),
                            cornerRadius = CornerRadius(r, r),
                        )
                    }
                }
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            Text(
                text = AudioTextFormatter.formatDuration(totalDurationMs),
                style = timeStyle,
                color = timeColor,
            )
        }
    }
}

private fun DrawScope.drawSplitWaveformBar(
    barLeft: Float,
    barRight: Float,
    barTop: Float,
    barWidth: Float,
    barHeight: Float,
    corner: CornerRadius,
    centerX: Float,
    playedPaint: Color,
    upcomingPaint: Color,
) {
    val barSize = Size(barWidth, barHeight)
    when {
        barRight <= centerX -> {
            drawRoundRect(
                color = playedPaint,
                topLeft = Offset(barLeft, barTop),
                size = barSize,
                cornerRadius = corner,
            )
        }
        barLeft >= centerX -> {
            drawRoundRect(
                color = upcomingPaint,
                topLeft = Offset(barLeft, barTop),
                size = barSize,
                cornerRadius = corner,
            )
        }
        else -> {
            // Column is passing through the playhead needle: darken pixel-by-pixel right up to centerX
            clipRect(
                left = barLeft - 1f,
                top = barTop - 1f,
                right = centerX,
                bottom = barTop + barHeight + 1f,
            ) {
                drawRoundRect(
                    color = playedPaint,
                    topLeft = Offset(barLeft, barTop),
                    size = barSize,
                    cornerRadius = corner,
                )
            }
            clipRect(
                left = centerX,
                top = barTop - 1f,
                right = barRight + 1f,
                bottom = barTop + barHeight + 1f,
            ) {
                drawRoundRect(
                    color = upcomingPaint,
                    topLeft = Offset(barLeft, barTop),
                    size = barSize,
                    cornerRadius = corner,
                )
            }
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
        val introRamp = 0.38 + 0.62 * (t / 0.04).coerceIn(0.0, 1.0)
        val outroRamp = 0.38 + 0.62 * ((1.0 - t) / 0.04).coerceIn(0.0, 1.0)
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
private const val MORPH_SLOT_RADIUS = 80
private const val MORPH_SLOT_COUNT = MORPH_SLOT_RADIUS * 2 + 1
private const val BAR_MORPH_DURATION_MS = 760
private val WaveformMorphEasing = CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f)
private const val EXTREME_FORWARD_RESYNC_MS = 2_500.0
private const val EXTREME_BACKWARD_RESYNC_MS = 3_000.0
private const val NORMAL_JITTER_BAND_MS = 120.0
private const val NORMAL_PHASE_LOCK_WINDOW_MS = 400.0
private const val MAX_NORMAL_RATE_TRIM = 0.08
private const val LARGE_DRIFT_LOCK_WINDOW_MS = 600.0
private const val MAX_BACKWARD_RATE_TRIM = 0.40
private const val MAX_FORWARD_RATE_TRIM = 0.25
private const val MAX_FRAME_DELTA_MS = 100.0
private const val SEEK_GRACE_MS = 450L
