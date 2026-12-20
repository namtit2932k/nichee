package com.namnh.nichee.core.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens

/**
 * Shared circular Play/Pause transport button used in Now Playing and Lyrics (portrait & landscape).
 * Uses `requiredSize` so tight landscape constraints never squash the circle into an oval.
 */
@Composable
fun PlayPauseCircleButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    buttonSize: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val tokens = LocalNicheeThemeTokens.current
    val useGradient = containerColor == MaterialTheme.colorScheme.primary && tokens.playButtonGradient.size >= 2
    val cachedGradient = remember(useGradient, tokens.playButtonGradient) {
        if (useGradient) {
            Brush.linearGradient(
                colors = tokens.playButtonGradient,
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
            )
        } else {
            null
        }
    }
    val bgModifier = if (cachedGradient != null) {
        Modifier.background(cachedGradient)
    } else {
        Modifier.background(containerColor)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .requiredSize(buttonSize)
            .clip(CircleShape)
            .then(bgModifier)
            .clickable(onClick = onClick),
    ) {
        Icon(
            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = stringResource(
                if (isPlaying) R.string.player_pause else R.string.player_play,
            ),
            tint = contentColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Shared rounded pill container used for header chips, inline actions (Rescan, Select, Play),
 * and subtle empty-state action buttons.
 */
@Composable
fun NicheePillButton(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    content: @Composable RowScope.() -> Unit,
) {
    val clickModifier = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(enabled = enabled, onClick = onClick)
    } else {
        Modifier
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor,
        modifier = modifier.then(clickModifier),
    ) {
        Row(
            modifier = Modifier.padding(contentPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = horizontalArrangement,
            content = content,
        )
    }
}

/**
 * Shared compact circular icon action button (e.g. header Shuffle / Play / Search / Close).
 */
@Composable
fun NicheeCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    accentFilled: Boolean = false,
    size: Dp = 38.dp,
    iconSize: Dp = 20.dp,
) {
    val tokens = LocalNicheeThemeTokens.current
    val cs = MaterialTheme.colorScheme
    val useGradient = accentFilled && tokens.playButtonGradient.size >= 2
    val cachedGradient = remember(useGradient, tokens.playButtonGradient) {
        if (useGradient) {
            Brush.linearGradient(
                colors = tokens.playButtonGradient,
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
            )
        } else {
            null
        }
    }
    val bgModifier = when {
        cachedGradient != null -> Modifier.background(cachedGradient)
        accentFilled -> Modifier.background(cs.primary)
        highlighted -> Modifier.background(cs.primaryContainer)
        else -> Modifier.background(cs.surfaceVariant.copy(alpha = 0.85f))
    }
    val tint = when {
        accentFilled -> cs.onPrimary
        highlighted -> cs.onPrimaryContainer
        else -> cs.onBackground
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.85f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 850f),
        label = "circle_btn_scale",
    )
    val pressFlash by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(durationMillis = 120),
        label = "circle_btn_flash",
    )
    val view = LocalView.current
    val hapticsEnabled = LocalHapticFeedbackEnabled.current
    val flashColor = if (accentFilled) Color.White else cs.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .size(size)
            .clip(CircleShape)
            .then(bgModifier)
            .drawWithContent {
                drawContent()
                if (pressFlash > 0.01f) {
                    drawRect(color = flashColor.copy(alpha = pressFlash * 0.28f))
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = flashColor),
                onClick = {
                    performNicheeHapticClick(view, hapticsEnabled)
                    onClick()
                },
            ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Unified FilterChip styling across Library browse strip and Settings selectors so selected chips
 * always match the active theme's accent container, label, and subtle accent outline.
 */
@Composable
fun nicheeFilterChipColors(): SelectableChipColors {
    val cs = MaterialTheme.colorScheme
    return FilterChipDefaults.filterChipColors(
        selectedContainerColor = cs.primaryContainer,
        selectedLabelColor = cs.onPrimaryContainer,
        containerColor = Color.Transparent,
        labelColor = cs.onSurfaceVariant,
    )
}

@Composable
fun nicheeFilterChipBorder(selected: Boolean): BorderStroke {
    val cs = MaterialTheme.colorScheme
    return BorderStroke(
        width = 1.dp,
        color = if (selected) cs.primary.copy(alpha = 0.55f) else cs.outline,
    )
}

/**
 * Draw-phase subtle top ambient glow used by signature themes (cached brush, zero recompositions, transparent on OLED/Light).
 */
@Composable
fun Modifier.nicheeAmbientBackdrop(glowHeightDp: Dp = 260.dp): Modifier {
    val glow = LocalNicheeThemeTokens.current.screenTopGlow
    if (glow == Color.Transparent) return this
    return this.drawWithCache {
        val h = glowHeightDp.toPx().coerceAtMost(size.height)
        val brush = Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to glow.copy(alpha = 0.65f),
                0.48f to glow.copy(alpha = 0.22f),
                1.0f to Color.Transparent,
            ),
            startY = 0f,
            endY = h,
        )
        val rectSize = size.copy(height = h)
        onDrawBehind {
            drawRect(brush = brush, size = rectSize)
        }
    }
}

/**
 * App-wide switch exposed to custom View-based haptic callers (e.g. Equalizer slider ticks)
 * alongside [NoOpHapticFeedback] overriding [LocalHapticFeedback].
 */
val LocalHapticFeedbackEnabled = compositionLocalOf { true }

object NoOpHapticFeedback : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

/**
 * Fires a universally supported button/scrub click haptic (`VIRTUAL_KEY`) so both linear motors
 * and basic ERM motors (common on tablets where `TEXT_HANDLE_MOVE` has 0ms/no fallback) vibrate cleanly.
 */
fun performNicheeHapticClick(view: View, enabled: Boolean) {
    if (!enabled) return
    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
}

/**
 * Fires a crisp light tick haptic for fine slider steps (Equalizer 0.1 dB ticks), using
 * `SEGMENT_FREQUENT_TICK` on Android 14+ (which includes prebaked TICK fallback on ERM motors)
 * and `KEYBOARD_TAP` on older API levels.
 */
fun performNicheeHapticTick(view: View, enabled: Boolean) {
    if (!enabled) return
    val constant = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
    } else {
        HapticFeedbackConstants.KEYBOARD_TAP
    }
    view.performHapticFeedback(constant)
}

/**
 * Tracks consecutive taps on the same target key and fires only when two taps occur within [windowMs].
 * Resets after firing so triple-taps do not accidentally fire twice.
 */
internal class DoubleTapTracker<K>(
    private val windowMs: Long = DEFAULT_DOUBLE_TAP_WINDOW_MS,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private var lastKey: K? = null
    private var lastTapMs: Long = Long.MIN_VALUE

    fun registerTap(key: K): Boolean {
        val now = nowMs()
        val isDoubleTap = lastKey == key &&
            lastTapMs != Long.MIN_VALUE &&
            (now - lastTapMs) in 0L..windowMs
        if (isDoubleTap) {
            reset()
            return true
        }
        lastKey = key
        lastTapMs = now
        return false
    }

    fun reset() {
        lastKey = null
        lastTapMs = Long.MIN_VALUE
    }

    companion object {
        const val DEFAULT_DOUBLE_TAP_WINDOW_MS: Long = 350L
    }
}

/**
 * Shared top drag handle pill for full-screen dismissible sheets (Now Playing & Lyrics).
 */
@Composable
fun SheetDragHandle(
    modifier: Modifier = Modifier,
    topPadding: Dp = 2.dp,
    bottomPadding: Dp = 2.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = topPadding, bottom = bottomPadding),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(3.5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

/**
 * Centered empty-state message shared across Library, Search, Queue, and Folder Picker.
 */
@Composable
fun EmptyStateMessage(
    text: String,
    modifier: Modifier = Modifier,
    fillMaxSize: Boolean = true,
    action: (@Composable () -> Unit)? = null,
) {
    val sizeModifier = if (fillMaxSize) {
        modifier
            .fillMaxSize()
            .padding(24.dp)
    } else {
        modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp)
    }
    Box(
        modifier = sizeModifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            action?.invoke()
        }
    }
}

/**
 * Live 3-bar equalizer pulse shown on the currently active track row across Library, Search, and Queue.
 * Reads animated heights strictly inside Canvas draw scope (0 recompositions, 0 layout passes at 120Hz).
 */
@Composable
fun PlayingEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val barColor = MaterialTheme.colorScheme.primary
    val s1: State<Float>?
    val s2: State<Float>?
    val s3: State<Float>?
    if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "eq_bars")
        s1 = transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(420, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_bar_1",
        )
        s2 = transition.animateFloat(
            initialValue = 0.95f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(360, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_bar_2",
        )
        s3 = transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.88f,
            animationSpec = infiniteRepeatable(
                animation = tween(500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_bar_3",
        )
    } else {
        s1 = null
        s2 = null
        s3 = null
    }

    Canvas(modifier = modifier.size(width = 14.dp, height = 18.dp)) {
        val barWidth = 3.dp.toPx()
        val gap = 2.5.dp.toPx()
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val totalHeight = size.height

        val f1 = s1?.value ?: 0.42f
        val f2 = s2?.value ?: 0.72f
        val f3 = s3?.value ?: 0.35f

        val h1 = totalHeight * f1
        drawRoundRect(
            color = barColor,
            topLeft = Offset(0f, totalHeight - h1),
            size = Size(barWidth, h1),
            cornerRadius = radius,
        )
        val h2 = totalHeight * f2
        drawRoundRect(
            color = barColor,
            topLeft = Offset(barWidth + gap, totalHeight - h2),
            size = Size(barWidth, h2),
            cornerRadius = radius,
        )
        val h3 = totalHeight * f3
        drawRoundRect(
            color = barColor,
            topLeft = Offset((barWidth + gap) * 2f, totalHeight - h3),
            size = Size(barWidth, h3),
            cornerRadius = radius,
        )
    }
}
