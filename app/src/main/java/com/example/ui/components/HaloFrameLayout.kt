package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Compose port of Anvil MC `HaloFrameLayout`: wraps content in a soft rounded halo/glow that
 * is drawn in the reserved [haloPadding] ring around the child.
 */
@Composable
fun HaloFrameLayout(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    haloColor: Color = Color(0xFF176BFF),
    haloPadding: Dp = 10.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .drawBehind {
                    val pad = haloPadding.toPx()
                    if (size.width <= pad * 2f || size.height <= pad * 2f) return@drawBehind
                    val rectLeft = pad
                    val rectTop = pad
                    val rectWidth = size.width - pad * 2f
                    val rectHeight = size.height - pad * 2f
                    val radius = cornerRadius.toPx().coerceAtMost(minOf(rectWidth, rectHeight) / 2f)
                    val layers = 4
                    for (layer in layers downTo 1) {
                        val spread = pad * (layer / layers.toFloat()) * 0.5f
                        val alpha = 0.09f * (layers - layer + 1) / layers
                        drawRoundRect(
                            color = haloColor.copy(alpha = alpha),
                            topLeft = Offset(rectLeft - spread, rectTop - spread),
                            size = Size(rectWidth + spread * 2f, rectHeight + spread * 2f),
                            cornerRadius = CornerRadius(radius + spread, radius + spread),
                        )
                    }
                    drawRoundRect(
                        color = haloColor.copy(alpha = 0.14f),
                        topLeft = Offset(rectLeft, rectTop),
                        size = Size(rectWidth, rectHeight),
                        cornerRadius = CornerRadius(radius, radius),
                    )
                }
        )
        Box(
            modifier = Modifier.padding(haloPadding),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}
