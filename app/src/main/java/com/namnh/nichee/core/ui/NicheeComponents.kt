package com.namnh.nichee.core.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
    val bgModifier = if (useGradient) {
        Modifier.background(
            Brush.linearGradient(
                colors = tokens.playButtonGradient,
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
            ),
        )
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
    val bgModifier = when {
        accentFilled && tokens.playButtonGradient.size >= 2 -> Modifier.background(
            Brush.linearGradient(
                colors = tokens.playButtonGradient,
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
            ),
        )

        accentFilled -> Modifier.background(cs.primary)
        highlighted -> Modifier.background(cs.primaryContainer)
        else -> Modifier.background(cs.surfaceVariant.copy(alpha = 0.85f))
    }
    val tint = when {
        accentFilled -> cs.onPrimary
        highlighted -> cs.onPrimaryContainer
        else -> cs.onBackground
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(bgModifier)
            .clickable(onClick = onClick),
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
 * Draw-phase subtle top ambient glow used by signature themes (zero recompositions, transparent on OLED/Light).
 */
@Composable
fun Modifier.nicheeAmbientBackdrop(glowHeightDp: Dp = 260.dp): Modifier {
    val glow = LocalNicheeThemeTokens.current.screenTopGlow
    if (glow == Color.Transparent) return this
    return this.drawBehind {
        val h = glowHeightDp.toPx().coerceAtMost(size.height)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to glow.copy(alpha = 0.65f),
                    0.48f to glow.copy(alpha = 0.22f),
                    1.0f to Color.Transparent,
                ),
                startY = 0f,
                endY = h,
            ),
            size = size.copy(height = h),
        )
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
 */
@Composable
fun PlayingEqualizerBars(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val barColor = MaterialTheme.colorScheme.primary
    val h1: Float
    val h2: Float
    val h3: Float
    if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "eq_bars")
        val a1 by transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(420, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_bar_1",
        )
        val a2 by transition.animateFloat(
            initialValue = 0.95f,
            targetValue = 0.22f,
            animationSpec = infiniteRepeatable(
                animation = tween(360, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_bar_2",
        )
        val a3 by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.88f,
            animationSpec = infiniteRepeatable(
                animation = tween(500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eq_bar_3",
        )
        h1 = a1
        h2 = a2
        h3 = a3
    } else {
        h1 = 0.42f
        h2 = 0.72f
        h3 = 0.35f
    }

    Row(
        modifier = modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(h1, h2, h3).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((18f * frac).dp)
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
    }
}
