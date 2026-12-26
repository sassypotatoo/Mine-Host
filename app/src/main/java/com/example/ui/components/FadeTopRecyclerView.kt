package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Compose port of Anvil MC `FadeTopRecyclerView`: clips a vertical fade into the top edge of
 * the content using an offscreen layer + DST_OUT gradient (same technique as the original
 * saveLayer + PorterDuff.Mode.DST_OUT draw).
 */
@Composable
fun FadeTopRecyclerView(
    scrolled: Boolean,
    modifier: Modifier = Modifier,
    fadeHeight: Dp = 32.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (scrolled) {
                    val fadePx = fadeHeight.toPx().coerceIn(0f, size.height)
                    if (fadePx > 0f) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Black, Color.Transparent),
                                startY = 0f,
                                endY = fadePx,
                            ),
                            size = androidx.compose.ui.geometry.Size(size.width, fadePx),
                            blendMode = BlendMode.DstOut,
                        )
                    }
                }
            },
        content = content,
    )
}
