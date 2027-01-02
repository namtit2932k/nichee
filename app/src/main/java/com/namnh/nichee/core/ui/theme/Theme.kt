package com.namnh.nichee.core.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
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

private val MidnightBlueThemeTokens = NicheeThemeTokens(
    screenTopGlow = MidnightBlueTopGlow,
    nowPlayingAmbientGlow = MidnightBlueAmbientGlow,
    playButtonGradient = listOf(MidnightBluePlayStart, MidnightBluePlayEnd),
    progressGradient = listOf(MidnightBluePlayEnd, MidnightBlueTertiary),
    miniPlayerGradient = listOf(MidnightBlueMiniStart, MidnightBlueMiniEnd),
    staticMetaColor = MidnightBlueOnSurfaceVariant,
    sectionTitleColor = MidnightBlueSecondary,
)

private val ForestGreenThemeTokens = NicheeThemeTokens(
    screenTopGlow = ForestGreenTopGlow,
    nowPlayingAmbientGlow = ForestGreenAmbientGlow,
    playButtonGradient = listOf(ForestGreenPlayStart, ForestGreenPlayEnd),
    progressGradient = listOf(ForestGreenPlayEnd, ForestGreenTertiary),
    miniPlayerGradient = listOf(ForestGreenMiniStart, ForestGreenMiniEnd),
    staticMetaColor = ForestGreenOnSurfaceVariant,
    sectionTitleColor = ForestGreenSecondary,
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

private val NicheeMidnightBlueColorScheme = darkColorScheme(
    primary = MidnightBluePrimary,
    onPrimary = MidnightBlueOnPrimary,
    primaryContainer = MidnightBluePrimaryContainer,
    onPrimaryContainer = MidnightBlueOnPrimaryContainer,
    secondary = MidnightBlueSecondary,
    onSecondary = MidnightBlueOnSecondary,
    secondaryContainer = MidnightBlueSecondaryContainer,
    onSecondaryContainer = MidnightBlueOnSecondaryContainer,
    tertiary = MidnightBlueTertiary,
    onTertiary = MidnightBlueOnTertiary,
    background = MidnightBlueBackground,
    onBackground = MidnightBlueOnBackground,
    surface = MidnightBlueSurface,
    onSurface = MidnightBlueOnSurface,
    surfaceVariant = MidnightBlueSurfaceVariant,
    onSurfaceVariant = MidnightBlueOnSurfaceVariant,
    surfaceContainerHigh = MidnightBlueSurfaceHigh,
    outline = MidnightBlueOutline,
    outlineVariant = MidnightBlueOutlineVariant,
    error = MidnightBlueError,
    onError = MidnightBlueOnError,
)

private val NicheeForestGreenColorScheme = darkColorScheme(
    primary = ForestGreenPrimary,
    onPrimary = ForestGreenOnPrimary,
    primaryContainer = ForestGreenPrimaryContainer,
    onPrimaryContainer = ForestGreenOnPrimaryContainer,
    secondary = ForestGreenSecondary,
    onSecondary = ForestGreenOnSecondary,
    secondaryContainer = ForestGreenSecondaryContainer,
    onSecondaryContainer = ForestGreenOnSecondaryContainer,
    tertiary = ForestGreenTertiary,
    onTertiary = ForestGreenOnTertiary,
    background = ForestGreenBackground,
    onBackground = ForestGreenOnBackground,
    surface = ForestGreenSurface,
    onSurface = ForestGreenOnSurface,
    surfaceVariant = ForestGreenSurfaceVariant,
    onSurfaceVariant = ForestGreenOnSurfaceVariant,
    surfaceContainerHigh = ForestGreenSurfaceHigh,
    outline = ForestGreenOutline,
    outlineVariant = ForestGreenOutlineVariant,
    error = ForestGreenError,
    onError = ForestGreenOnError,
)

@Composable
fun shouldUseDarkTheme(themeMode: AppThemeMode): Boolean = when (themeMode) {
    AppThemeMode.ORANGE_DARK,
    AppThemeMode.MIDNIGHT_BLUE,
    AppThemeMode.FOREST_GREEN,
    AppThemeMode.DARK,
    -> true
    AppThemeMode.LIGHT -> false
    AppThemeMode.SYSTEM,
    AppThemeMode.DYNAMIC_COLOR,
    -> isSystemInDarkTheme()
}

@Composable
fun NicheeTheme(themeMode: AppThemeMode = AppThemeMode.ORANGE_DARK, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val colorScheme = when (themeMode) {
        AppThemeMode.ORANGE_DARK -> NicheeOrangeDarkColorScheme
        AppThemeMode.MIDNIGHT_BLUE -> NicheeMidnightBlueColorScheme
        AppThemeMode.FOREST_GREEN -> NicheeForestGreenColorScheme
        AppThemeMode.DYNAMIC_COLOR -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            if (systemDark) NicheeOledDarkColorScheme else NicheeLightColorScheme
        }
        AppThemeMode.DARK -> NicheeOledDarkColorScheme
        AppThemeMode.LIGHT -> NicheeLightColorScheme
        AppThemeMode.SYSTEM -> if (systemDark) NicheeOledDarkColorScheme else NicheeLightColorScheme
    }
    val tokens = when (themeMode) {
        AppThemeMode.ORANGE_DARK -> OrangeDarkThemeTokens
        AppThemeMode.MIDNIGHT_BLUE -> MidnightBlueThemeTokens
        AppThemeMode.FOREST_GREEN -> ForestGreenThemeTokens
        else -> DefaultThemeTokens
    }
    CompositionLocalProvider(LocalNicheeThemeTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NicheeTypography,
            content = content,
        )
    }
}
