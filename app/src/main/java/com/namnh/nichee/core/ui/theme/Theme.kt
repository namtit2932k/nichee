package com.namnh.nichee.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val NicheeDarkColorScheme = darkColorScheme(
    primary = WarmCreamPrimary,
    onPrimary = WarmCreamOnPrimary,
    primaryContainer = WarmCreamPrimaryContainer,
    onPrimaryContainer = WarmCreamOnPrimaryContainer,
    secondary = WarmRoseSecondary,
    onSecondary = WarmRoseOnSecondary,
    secondaryContainer = WarmRoseSecondaryContainer,
    onSecondaryContainer = WarmRoseOnSecondaryContainer,
    tertiary = WarmAmberTertiary,
    onTertiary = WarmAmberOnTertiary,
    background = WarmEspressoBackground,
    onBackground = WarmOnBackground,
    surface = WarmEspressoSurface,
    onSurface = WarmOnBackground,
    surfaceVariant = WarmEspressoSurfaceVariant,
    onSurfaceVariant = WarmOnSurfaceVariant,
    surfaceContainerHigh = WarmEspressoSurfaceHigh,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = WarmError,
    onError = WarmOnError,
)

@Composable
fun NicheeTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = NicheeDarkColorScheme,
        typography = NicheeTypography,
        content = content,
    )
}
