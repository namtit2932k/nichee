package com.namnh.nichee.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Single source of truth for shared layout dimensions and shapes used across multiple screens.
 * Keeps local one-off paddings inline; only stores genuine cross-screen design tokens (M15 T-52).
 */
object NicheeDimens {
    /** Locked user-approved artwork thumbnail size for Album, Folder, Track, Category, and Playlist rows. */
    val MediaRowArtworkSize: Dp = 66.dp

    /** Locked fallback icon size inside [MediaRowArtworkSize] thumbnails. */
    val MediaRowFallbackIconSize: Dp = 26.dp

    /** Default horizontal gap between leading artwork and text column in [MediaListRow]. */
    val MediaRowLeadingSpacing: Dp = 14.dp

    val MediaRowVerticalPadding: Dp = 10.dp
    val MediaRowContentSpacing: Dp = 4.dp

    val ScreenHorizontalPadding: Dp = 16.dp
    val MinTouchTarget: Dp = 48.dp

    val CornerRadiusSmall: Dp = 10.dp
    val CornerRadiusMedium: Dp = 12.dp
    val CornerRadiusLarge: Dp = 18.dp

    val ArtworkShape: RoundedCornerShape = RoundedCornerShape(CornerRadiusSmall)
    val CardShape: RoundedCornerShape = RoundedCornerShape(CornerRadiusMedium)
}
