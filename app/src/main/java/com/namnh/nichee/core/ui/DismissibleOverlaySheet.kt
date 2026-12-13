package com.namnh.nichee.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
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
import kotlinx.coroutines.launch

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
 */
@Stable
class DismissibleOverlaySheetState internal constructor(
    internal val scope: CoroutineScope,
    internal val dismissDownThresholdPx: Float,
    internal val edgeDismissThresholdPx: Float,
    internal val swipeUpThresholdPx: Float,
    internal val onDismissProvider: () -> (() -> Unit),
) {
    internal val dragOffsetY = Animatable(0f)
    internal val edgeOffsetX = Animatable(0f)

    internal val nestedScrollConnection: NestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && dragOffsetY.value > 0f && available.y < 0f) {
                val consumed = maxOf(available.y, -dragOffsetY.value)
                scope.launch {
                    dragOffsetY.snapTo((dragOffsetY.value + consumed).coerceAtLeast(0f))
                }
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
                scope.launch {
                    dragOffsetY.snapTo((dragOffsetY.value + available.y).coerceAtLeast(0f))
                }
                return Offset(0f, available.y)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (dragOffsetY.value > 0f) {
                if (dragOffsetY.value >= dismissDownThresholdPx || available.y > FLING_DISMISS_VELOCITY_PX) {
                    onDismissProvider().invoke()
                } else {
                    dragOffsetY.animateTo(0f, NicheeMotion.SnapBackSpring)
                }
                return available
            }
            return Velocity.Zero
        }
    }

    internal fun snapVertical(deltaY: Float, allowUpwardDrag: Boolean) {
        val next = dragOffsetY.value + deltaY
        val clamped = if (allowUpwardDrag) next else next.coerceAtLeast(0f)
        scope.launch { dragOffsetY.snapTo(clamped) }
    }

    internal fun settleVertical(
        allowUpwardDrag: Boolean,
        onSwipeUpTriggered: (() -> Unit)?,
    ) {
        val current = dragOffsetY.value
        when {
            current >= dismissDownThresholdPx -> onDismissProvider().invoke()
            allowUpwardDrag && onSwipeUpTriggered != null && current <= -swipeUpThresholdPx -> {
                onSwipeUpTriggered()
                scope.launch { dragOffsetY.animateTo(0f, NicheeMotion.SnapBackSpring) }
            }
            else -> scope.launch { dragOffsetY.animateTo(0f, NicheeMotion.SnapBackSpring) }
        }
    }

    internal fun cancelVertical() {
        scope.launch { dragOffsetY.animateTo(0f, NicheeMotion.SnapBackSpring) }
    }

    internal fun snapEdge(deltaX: Float) {
        val next = (edgeOffsetX.value + deltaX).coerceAtLeast(0f)
        scope.launch { edgeOffsetX.snapTo(next) }
    }

    internal fun settleEdge() {
        if (edgeOffsetX.value >= edgeDismissThresholdPx) {
            onDismissProvider().invoke()
        } else {
            scope.launch { edgeOffsetX.animateTo(0f, NicheeMotion.SnapBackSpring) }
        }
    }

    internal fun cancelEdge() {
        scope.launch { edgeOffsetX.animateTo(0f, NicheeMotion.SnapBackSpring) }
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
        // Dimming backdrop fades cleanly as the card moves away to reveal the previous screen
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val transform = computeSheetDragTransform(
                        offsetYPx = state.dragOffsetY.value,
                        offsetXPx = state.edgeOffsetX.value,
                        dismissDownThresholdPx = state.dismissDownThresholdPx,
                        edgeDismissThresholdPx = state.edgeDismissThresholdPx,
                    )
                    alpha = transform.scrimAlpha
                }
                .background(Color.Black),
        )

        // 100% opaque surface with GPU-phase transform and dynamic corner rounding
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val y = state.dragOffsetY.value
                    val x = state.edgeOffsetX.value
                    val transform = computeSheetDragTransform(
                        offsetYPx = y,
                        offsetXPx = x,
                        dismissDownThresholdPx = state.dismissDownThresholdPx,
                        edgeDismissThresholdPx = state.edgeDismissThresholdPx,
                    )
                    translationY = if (y > 0f) y else y * UPWARD_DRAG_DAMPING
                    translationX = x
                    scaleX = transform.scale
                    scaleY = transform.scale
                    val cornerPx = transform.cornerRadiusDp.dp.toPx()
                    if (cornerPx > 0.5f) {
                        shape = RoundedCornerShape(cornerPx)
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
private const val FLING_DISMISS_VELOCITY_PX = 900f
