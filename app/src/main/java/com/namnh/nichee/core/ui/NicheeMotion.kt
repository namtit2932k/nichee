package com.namnh.nichee.core.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

/**
 * Single source of truth for animation curves, springs, and durations across nichee.
 */
object NicheeMotion {
    const val METADATA_CROSSFADE_DURATION_MS = 300
    const val PAGE_ENTER_DURATION_MS = 170
    const val PAGE_EXIT_DURATION_MS = 120

    val CoverFlingSnapSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 420f,
    )

    val SheetEnterSpring = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    val SheetExitSpring = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    val SnapBackSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    // Critically damped physics spring so Next/Prev glides identically to finger swipes with zero tail crawl.
    val CoverGlideSpec = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 280f,
    )

    val MetadataCrossfadeSpec = tween<Float>(
        durationMillis = METADATA_CROSSFADE_DURATION_MS,
        easing = FastOutSlowInEasing,
    )

    fun browserPageTransition(): ContentTransform = (
        fadeIn(animationSpec = tween(PAGE_ENTER_DURATION_MS)) +
            scaleIn(initialScale = 0.985f, animationSpec = tween(PAGE_ENTER_DURATION_MS))
        )
        .togetherWith(fadeOut(animationSpec = tween(PAGE_EXIT_DURATION_MS)))
}
