package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

private fun anvilLightScheme(c: AnvilColors) = lightColorScheme(
    primary = c.accent,
    onPrimary = c.contrast,
    primaryContainer = c.highlightTint,
    onPrimaryContainer = c.primaryText,
    secondary = c.highlight,
    onSecondary = c.contrast,
    tertiary = c.editionBedrock,
    background = c.background,
    onBackground = c.primaryText,
    surface = c.card,
    onSurface = c.primaryText,
    surfaceVariant = c.cardElevated,
    onSurfaceVariant = c.secondaryText,
    outline = c.border,
    outlineVariant = c.border,
    error = c.danger,
    onError = c.contrast,
    surfaceContainer = c.card,
    surfaceContainerHigh = c.cardElevated,
    surfaceContainerHighest = c.cardTinted,
    surfaceContainerLow = c.background,
    surfaceContainerLowest = c.background,
)

private fun anvilDarkScheme(c: AnvilColors) = darkColorScheme(
    primary = c.accent,
    onPrimary = c.contrast,
    primaryContainer = c.highlightTint,
    onPrimaryContainer = c.primaryText,
    secondary = c.highlight,
    onSecondary = c.background,
    tertiary = c.editionBedrock,
    background = c.background,
    onBackground = c.primaryText,
    surface = c.card,
    onSurface = c.primaryText,
    surfaceVariant = c.cardElevated,
    onSurfaceVariant = c.secondaryText,
    outline = c.border,
    outlineVariant = c.border,
    error = c.danger,
    onError = c.background,
    surfaceContainer = c.card,
    surfaceContainerHigh = c.cardElevated,
    surfaceContainerHighest = c.cardTinted,
    surfaceContainerLow = c.background,
    surfaceContainerLowest = c.background,
)

/** Anvil MC theme wrapper: dynamic color is deliberately disabled to preserve recovered colors. */
@Composable
fun AnvilTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) AnvilDarkColors else AnvilLightColors
    val scheme = if (darkTheme) anvilDarkScheme(colors) else anvilLightScheme(colors)
    CompositionLocalProvider(LocalAnvilColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AnvilTypography,
            shapes = AnvilShapes,
            content = content,
        )
    }
}

/** Backwards-compatible entry point; now renders the Anvil design system. */
@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    AnvilTheme(darkTheme = darkTheme, content = content)
}

object MineHostTheme {
    val cardCornerRadius = androidx.compose.ui.unit.Dp(16f)
    val bottomBarHeight = androidx.compose.ui.unit.Dp(64f)
}
