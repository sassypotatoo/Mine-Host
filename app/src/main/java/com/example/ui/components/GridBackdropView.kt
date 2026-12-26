package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Compose port of Anvil MC `GridBackdropView`: subtle grid pattern with a radial glow,
 * night-mode aware colours and a right-to-left aligned grid origin.
 */
@Composable
fun GridBackdropView(
    modifier: Modifier = Modifier,
    cellSize: Dp = 32.dp,
    strokeWidth: Dp = 1.dp,
    gridColor: Color? = null,
    glowColor: Color? = null,
) {
    val darkMode = isSystemInDarkTheme()
    val layoutDirection = LocalLayoutDirection.current
    val resolvedGridColor = gridColor ?: if (darkMode) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color(0xFF0A1738).copy(alpha = 0.05f)
    }
    val resolvedGlowColor = glowColor ?: if (darkMode) {
        Color(0xFF3B82F6).copy(alpha = 0.18f)
    } else {
        Color(0xFFA26BFA).copy(alpha = 0.12f)
    }
    Canvas(modifier = modifier) {
        val cell = cellSize.toPx().coerceAtLeast(1f)
        val stroke = strokeWidth.toPx().coerceAtLeast(0.5f)
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(resolvedGlowColor, Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 0.12f),
                radius = maxOf(size.width, size.height) * 0.85f,
            )
        )
        if (layoutDirection == LayoutDirection.Rtl) {
            var x = size.width
            while (x >= 0f) {
                drawLine(resolvedGridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke)
                x -= cell
            }
        } else {
            var x = 0f
            while (x <= size.width) {
                drawLine(resolvedGridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke)
                x += cell
            }
        }
        var y = 0f
        while (y <= size.height) {
            drawLine(resolvedGridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
            y += cell
        }
    }
}
