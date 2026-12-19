package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Stroke
import androidx.compose.ui.graphics.drawRoundRect
import androidx.compose.ui.unit.CornerRadius
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostBackgroundBottom
import com.example.ui.theme.MineHostPurple

/**
 * AiCardBorderView — animated gradient border for AI diagnosis cards,
 * ported from Anvil MC's AiCardBorderView.
 *
 * Draws an animated rotating gradient border around the content. The border
 * cycles through MineHostBlue → MineHostPurple → MineHostBlue, giving a
 * "thinking/active" visual for AI cards.
 */
@Composable
fun AiCardBorderView(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
    strokeWidth: Dp = 2.dp,
    corner: Dp = 16.dp,
    animationDuration: Long = 3000
) {
    val animation = remember {
        animateFloatAsState(
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = animationDuration),
                repeatMode = RepeatMode.Restart
            )
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .drawBehind {
                val gradient = Brush.linearGradient(
                    colors = listOf(MineHostBlue, MineHostPurple, MineHostBlue),
                    start = Offset(0f, 0f),
                    end = Offset(size.width, size.height)
                )
                val rotated = Brush.linearGradient(
                    colors = listOf(MineHostBlue, MineHostPurple, MineHostBlue),
                    start = Offset(
                        size.width * 0.5f * (1 + cos(animation.value * 6.28f)),
                        size.height * 0.5f * (1 + sin(animation.value * 6.28f))
                    ),
                    end = Offset(
                        size.width * 0.5f * (1 - cos(animation.value * 6.28f)),
                        size.height * 0.5f * (1 - sin(animation.value * 6.28f))
                    )
                )
                drawRoundRect(
                    brush = rotated,
                    cornerRadius = RoundedCornerShape(corner),
                    style = Stroke(width = strokeWidth)
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp) // inner padding so content doesn't touch border
                .clip(RoundedCornerShape(corner - strokeWidth))
                .background(MineHostBackgroundBottom)
        ) {
            content()
        }
    }
}

private fun cos(v: Float): Float = kotlin.math.cos(v.toDouble()).toFloat()
private fun sin(v: Float): Float = kotlin.math.sin(v.toDouble()).toFloat()
