package com.namnh.nichee.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.namnh.nichee.data.library.AppThemeMode

/**
 * Extra surface-depth and gradient tokens provided alongside MaterialTheme.colorScheme.
 * Kept empty for pure OLED Dark & Light modes so only signature themes add atmospheric gradients.
 */
@Immutable
data class NicheeThemeTokens(
    val screenTopGlow: Color = Color.Transparent,
    val nowPlayingAmbientGlow: Color = Color.Transparent,
    val playButtonGradient: List<Color> = emptyList(),
    val progressGradient: List<Color> = emptyList(),
    val miniPlayerGradient: List<Color> = emptyList(),
    val staticMetaColor: Color? = null,
    val sectionTitleColor: Color? = null,
)

private val DefaultThemeTokens = NicheeThemeTokens()

val LocalNicheeThemeTokens = staticCompositionLocalOf { DefaultThemeTokens }

private val OrangeDarkThemeTokens = NicheeThemeTokens(
    screenTopGlow = OrangeDarkTopGlow,
    nowPlayingAmbientGlow = OrangeDarkAmbientGlow,
    playButtonGradient = listOf(OrangeDarkPlayStart, OrangeDarkPlayEnd),
    progressGradient = listOf(OrangeDarkPlayEnd, OrangeDarkTertiary),
    miniPlayerGradient = listOf(OrangeDarkMiniStart, OrangeDarkMiniEnd),
    staticMetaColor = OrangeDarkOnSurfaceVariant,
    sectionTitleColor = OrangeDarkSecondary,
)

private val NicheeOledDarkColorScheme = darkColorScheme(
    primary = OledPrimary,
    onPrimary = OledOnPrimary,
    primaryContainer = OledPrimaryContainer,
    onPrimaryContainer = OledOnPrimaryContainer,
    secondary = OledSecondary,
    onSecondary = OledOnSecondary,
    secondaryContainer = OledSecondaryContainer,
    onSecondaryContainer = OledOnSecondaryContainer,
    tertiary = OledTertiary,
    onTertiary = OledOnTertiary,
    background = OledBackground,
    onBackground = OledOnBackground,
    surface = OledSurface,
    onSurface = OledOnSurface,
    surfaceVariant = OledSurfaceVariant,
    onSurfaceVariant = OledOnSurfaceVariant,
    surfaceContainerHigh = OledSurfaceHigh,
    outline = OledOutline,
    outlineVariant = OledOutlineVariant,
    error = OledError,
    onError = OledOnError,
)

private val NicheeLightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightOnSecondaryContainer,
    tertiary = LightTertiary,
    onTertiary = LightOnTertiary,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerHigh = LightSurfaceHigh,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightError,
    onError = LightOnError,
)

private val NicheeOrangeDarkColorScheme = darkColorScheme(
    primary = OrangeDarkPrimary,
    onPrimary = OrangeDarkOnPrimary,
    primaryContainer = OrangeDarkPrimaryContainer,
    onPrimaryContainer = OrangeDarkOnPrimaryContainer,
    secondary = OrangeDarkSecondary,
    onSecondary = OrangeDarkOnSecondary,
    secondaryContainer = OrangeDarkSecondaryContainer,
    onSecondaryContainer = OrangeDarkOnSecondaryContainer,
    tertiary = OrangeDarkTertiary,
    onTertiary = OrangeDarkOnTertiary,
    background = OrangeDarkBackground,
    onBackground = OrangeDarkOnBackground,
    surface = OrangeDarkSurface,
    onSurface = OrangeDarkOnSurface,
    surfaceVariant = OrangeDarkSurfaceVariant,
    onSurfaceVariant = OrangeDarkOnSurfaceVariant,
    surfaceContainerHigh = OrangeDarkSurfaceHigh,
    outline = OrangeDarkOutline,
    outlineVariant = OrangeDarkOutlineVariant,
    error = OrangeDarkError,
    onError = OrangeDarkOnError,
)

@Composable
fun shouldUseDarkTheme(themeMode: AppThemeMode): Boolean = when (themeMode) {
    AppThemeMode.ORANGE_DARK -> true
    AppThemeMode.DARK -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM -> isSystemInDarkTheme()
}

@Composable
fun NicheeTheme(
    themeMode: AppThemeMode = AppThemeMode.ORANGE_DARK,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (themeMode) {
        AppThemeMode.ORANGE_DARK -> NicheeOrangeDarkColorScheme
        AppThemeMode.DARK -> NicheeOledDarkColorScheme
        AppThemeMode.LIGHT -> NicheeLightColorScheme
        AppThemeMode.SYSTEM -> if (isSystemInDarkTheme()) NicheeOledDarkColorScheme else NicheeLightColorScheme
    }
    val tokens = if (themeMode == AppThemeMode.ORANGE_DARK) {
        OrangeDarkThemeTokens
    } else {
        DefaultThemeTokens
    }
    CompositionLocalProvider(LocalNicheeThemeTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NicheeTypography,
            content = content,
        )
    }
}
