package com.namnh.nichee.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Computed visual transform for a full-screen dismissible overlay sheet during vertical
 * or left-edge drag gestures. Pure value type so physics are unit-testable without Android UI.
 */
@Immutable
internal data class SheetDragTransform(
    val progress: Float,
    val scale: Float,
    val cornerRadiusDp: Float,
    val scrimAlpha: Float,
)

internal fun computeSheetDragTransform(
    offsetYPx: Float,
    offsetXPx: Float,
    dismissDownThresholdPx: Float,
    edgeDismissThresholdPx: Float,
): SheetDragTransform {
    val downDistance = offsetYPx.coerceAtLeast(0f)
    val edgeDistance = offsetXPx.coerceAtLeast(0f)
    val downSpan = (dismissDownThresholdPx * DISMISS_PROGRESS_MULTIPLIER).coerceAtLeast(1f)
    val edgeSpan = (edgeDismissThresholdPx * DISMISS_PROGRESS_MULTIPLIER).coerceAtLeast(1f)
    val progress = maxOf(
        (downDistance / downSpan).coerceIn(0f, 1f),
        (edgeDistance / edgeSpan).coerceIn(0f, 1f),
    )
    return SheetDragTransform(
        progress = progress,
        scale = 1f - progress * MAX_DRAG_SCALE_REDUCTION,
        cornerRadiusDp = progress * MAX_DRAG_CORNER_RADIUS_DP,
        scrimAlpha = (1f - progress) * MAX_SCRIM_ALPHA,
    )
}

/**
 * Shared opaque vertical slide transition for full-screen overlay sheets (Now Playing, Lyrics).
 * Keeps the sheet 100% opaque during enter/exit to avoid ghost bleed-through and extra overdraw.
 */
@Composable
fun OverlaySheetVisibility(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = NicheeMotion.SheetEnterSpring,
        ),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = NicheeMotion.SheetExitSpring,
        ),
    ) {
        content()
    }
}

/**
 * Gesture and animation controller shared across full-screen dismissible overlay sheets.
 * Supports direct vertical drags, nested scroll top-overscroll drags, and left-edge swipes.
 * Synchronous float state avoids per-frame coroutine allocations and dropped drag deltas.
 */
@Stable
class DismissibleOverlaySheetState internal constructor(
    internal val scope: CoroutineScope,
    internal val dismissDownThresholdPx: Float,
    internal val edgeDismissThresholdPx: Float,
    internal val swipeUpThresholdPx: Float,
    internal val onDismissProvider: () -> (() -> Unit),
) {
    internal val dragOffsetY = mutableFloatStateOf(0f)
    internal val edgeOffsetX = mutableFloatStateOf(0f)
    private var settleJobY: Job? = null
    private var settleJobX: Job? = null

    internal val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && dragOffsetY.floatValue > 0f && available.y < 0f) {
                settleJobY?.cancel()
                val consumed = maxOf(available.y, -dragOffsetY.floatValue)
                dragOffsetY.floatValue = (dragOffsetY.floatValue + consumed).coerceAtLeast(0f)
                return Offset(0f, consumed)
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            if (source == NestedScrollSource.UserInput && available.y > 0f) {
                settleJobY?.cancel()
                dragOffsetY.floatValue = (dragOffsetY.floatValue + available.y).coerceAtLeast(0f)
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (dragOffsetY.floatValue > 0f) {
                if (dragOffsetY.floatValue >= dismissDownThresholdPx || available.y > FLING_DISMISS_VELOCITY_PX) {
                    onDismissProvider().invoke()
                } else {
                    animateVerticalToZero()
                }
                return available
            }
            return Velocity.Zero
        }
    }

    internal fun snapVertical(deltaY: Float, allowUpwardDrag: Boolean) {
        settleJobY?.cancel()
        val next = dragOffsetY.floatValue + deltaY
        dragOffsetY.floatValue = if (allowUpwardDrag) next else next.coerceAtLeast(0f)
    }

    internal fun settleVertical(
        allowUpwardDrag: Boolean,
        onSwipeUpTriggered: (() -> Unit)?,
    ) {
        val current = dragOffsetY.floatValue
        when {
            current >= dismissDownThresholdPx -> onDismissProvider().invoke()
            allowUpwardDrag && onSwipeUpTriggered != null && current <= -swipeUpThresholdPx -> {
                onSwipeUpTriggered()
                launchSnapBackY()
            }
            else -> launchSnapBackY()
        }
    }

    internal fun cancelVertical() {
        launchSnapBackY()
    }

    internal fun snapEdge(deltaX: Float) {
        settleJobX?.cancel()
        edgeOffsetX.floatValue = (edgeOffsetX.floatValue + deltaX).coerceAtLeast(0f)
    }

    internal fun settleEdge() {
        if (edgeOffsetX.floatValue >= edgeDismissThresholdPx) {
            onDismissProvider().invoke()
        } else {
            launchSnapBackX()
        }
    }

    internal fun cancelEdge() {
        launchSnapBackX()
    }

    private fun launchSnapBackY() {
        settleJobY?.cancel()
        settleJobY = scope.launch { animateVerticalToZero() }
    }

    private suspend fun animateVerticalToZero() {
        val start = dragOffsetY.floatValue
        if (start == 0f) return
        animate(
            initialValue = start,
            targetValue = 0f,
            animationSpec = NicheeMotion.SnapBackSpring,
        ) { value, _ ->
            dragOffsetY.floatValue = value
        }
    }

    private fun launchSnapBackX() {
        settleJobX?.cancel()
        settleJobX = scope.launch {
            val start = edgeOffsetX.floatValue
            if (start == 0f) return@launch
            animate(
                initialValue = start,
                targetValue = 0f,
                animationSpec = NicheeMotion.SnapBackSpring,
            ) { value, _ ->
                edgeOffsetX.floatValue = value
            }
        }
    }
}

@Composable
fun rememberDismissibleOverlaySheetState(
    onDismiss: () -> Unit,
    dismissDownThreshold: Dp = 120.dp,
    edgeDismissThreshold: Dp = 88.dp,
    swipeUpThreshold: Dp = 96.dp,
): DismissibleOverlaySheetState {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val latestOnDismiss by rememberUpdatedState(onDismiss)
    val dismissDownPx = with(density) { dismissDownThreshold.toPx() }
    val edgeDismissPx = with(density) { edgeDismissThreshold.toPx() }
    val swipeUpPx = with(density) { swipeUpThreshold.toPx() }
    return remember(scope, dismissDownPx, edgeDismissPx, swipeUpPx) {
        DismissibleOverlaySheetState(
            scope = scope,
            dismissDownThresholdPx = dismissDownPx,
            edgeDismissThresholdPx = edgeDismissPx,
            swipeUpThresholdPx = swipeUpPx,
            onDismissProvider = { latestOnDismiss },
        )
    }
}

/**
 * Attaches vertical swipe-to-dismiss (and optional upward pull) to any drag handle or sheet container.
 */
fun Modifier.sheetVerticalDismissDrag(
    state: DismissibleOverlaySheetState,
    enabled: Boolean = true,
    allowUpwardDrag: Boolean = false,
    onSwipeUpTriggered: (() -> Unit)? = null,
): Modifier = pointerInput(state, enabled, allowUpwardDrag, onSwipeUpTriggered) {
    if (!enabled) return@pointerInput
    detectVerticalDragGestures(
        onVerticalDrag = { _, dragAmount ->
            state.snapVertical(dragAmount, allowUpwardDrag = allowUpwardDrag)
        },
        onDragEnd = {
            state.settleVertical(
                allowUpwardDrag = allowUpwardDrag,
                onSwipeUpTriggered = onSwipeUpTriggered,
            )
        },
        onDragCancel = {
            state.cancelVertical()
        },
    )
}

/**
 * Full-screen opaque overlay container that smoothly scales and rounds into a card over a
 * dimming backdrop while dragged downward or from the left edge.
 */
@Composable
fun DismissibleOverlaySheet(
    state: DismissibleOverlaySheetState,
    modifier: Modifier = Modifier,
    sheetModifier: Modifier = Modifier,
    backgroundColor: Color = MaterialTheme.colorScheme.background,
    enableNestedScrollDismiss: Boolean = false,
    enableLeftEdgeDismiss: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        val downSpan = (state.dismissDownThresholdPx * DISMISS_PROGRESS_MULTIPLIER).coerceAtLeast(1f)
        val edgeSpan = (state.edgeDismissThresholdPx * DISMISS_PROGRESS_MULTIPLIER).coerceAtLeast(1f)

        // Dimming backdrop fades cleanly as the card moves away to reveal the previous screen
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val y = state.dragOffsetY.floatValue
                    val x = state.edgeOffsetX.floatValue
                    val progress = maxOf(
                        (y.coerceAtLeast(0f) / downSpan).coerceIn(0f, 1f),
                        (x.coerceAtLeast(0f) / edgeSpan).coerceIn(0f, 1f),
                    )
                    alpha = (1f - progress) * MAX_SCRIM_ALPHA
                }
                .background(Color.Black),
        )

        // 100% opaque surface with GPU-phase transform and quantized cached corner shapes (0 allocations/frame)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val y = state.dragOffsetY.floatValue
                    val x = state.edgeOffsetX.floatValue
                    val progress = maxOf(
                        (y.coerceAtLeast(0f) / downSpan).coerceIn(0f, 1f),
                        (x.coerceAtLeast(0f) / edgeSpan).coerceIn(0f, 1f),
                    )
                    val scale = 1f - progress * MAX_DRAG_SCALE_REDUCTION
                    translationY = if (y > 0f) y else y * UPWARD_DRAG_DAMPING
                    translationX = x
                    scaleX = scale
                    scaleY = scale
                    val bucket = (progress * MAX_CORNER_SHAPE_BUCKETS).roundToInt()
                        .coerceIn(0, MAX_CORNER_SHAPE_BUCKETS)
                    if (bucket > 0) {
                        shape = CACHED_CORNER_SHAPES[bucket]
                        clip = true
                    } else {
                        clip = false
                    }
                }
                .then(
                    if (enableNestedScrollDismiss) {
                        Modifier.nestedScroll(state.nestedScrollConnection)
                    } else {
                        Modifier
                    },
                )
                .background(backgroundColor)
                .then(sheetModifier),
            content = content,
        )

        if (enableLeftEdgeDismiss) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    // Leave the top header bar uncovered so top-left controls (e.g. Sleep timer)
                    // always receive 100% of taps without competing with the edge-drag strip.
                    .padding(top = LEFT_EDGE_TOP_EXCLUSION_DP.dp)
                    .width(LEFT_EDGE_STRIP_WIDTH_DP.dp)
                    .pointerInput(state) {
                        detectHorizontalDragGestures(
                            onHorizontalDrag = { _, dragAmount -> state.snapEdge(dragAmount) },
                            onDragEnd = { state.settleEdge() },
                            onDragCancel = { state.cancelEdge() },
                        )
                    },
            )
        }
    }
}

private const val DISMISS_PROGRESS_MULTIPLIER = 3.0f
private const val MAX_DRAG_SCALE_REDUCTION = 0.075f
private const val MAX_DRAG_CORNER_RADIUS_DP = 28f
private const val MAX_SCRIM_ALPHA = 0.72f
private const val UPWARD_DRAG_DAMPING = 0.25f
private const val LEFT_EDGE_STRIP_WIDTH_DP = 34
private const val LEFT_EDGE_TOP_EXCLUSION_DP = 112
private const val FLING_DISMISS_VELOCITY_PX = 900f
private const val MAX_CORNER_SHAPE_BUCKETS = 28
private val CACHED_CORNER_SHAPES: Array<RoundedCornerShape> = Array(MAX_CORNER_SHAPE_BUCKETS + 1) { dp ->
    RoundedCornerShape(dp.dp)
}
