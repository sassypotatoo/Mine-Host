package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.math.fmod
import kotlin.math.sin

/**
 * ConfettiView — celebration animation ported from Anvil MC's ConfettiView.
 * Renders falling confetti pieces with rotation and fade-out.
 */
@Composable
fun ConfettiView(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    particleCount: Int = 40,
    onAnimationEnd: (() -> Unit)? = null
) {
    val anim by remember {
        animateFloatAsState(
            targetValue = if (visible) 1f else 0f,
            animationSpec = tween(durationMillis = 3000, delayMillis = 0),
            finishListener = { if (visible) onAnimationEnd?.invoke() }
        )
    }

    Canvas(
        modifier = modifier.fillMaxSize(),
    ) {
        if (!visible) return@Canvas

        val centerX = size.width / 2f
        val centerY = size.height / 2f

        val colors = listOf(
            Color(0xFFFF595E), // Red
            Color(0xFFFFCA3A), // Yellow
            Color(0xFF8AC926), // Green
            Color(0xFF1982C4), // Blue
            Color(0xFF6A4C93), // Purple
            Color(0xFF00B894), // Teal
            Color(0xFFD63031), // Coral
            Color(0xFFFD79A8), // Pink
        )

        val particlePositions = buildParticlePositions(particleCount, centerX, centerY, size)

        for (i in particlePositions.indices) {
            val p = particlePositions[i]
            val color = colors[i % colors.size]

            // Fall progress: 0 at top, 1 at bottom
            val fallProgress = (anim * p.fallSpeed).rem(1.0f)
            val x = p.startX + sin(anim * 3f + p.waveOffset) * p.waveAmplitude
            val y = centerY * 0.3f + fallProgress * size.height * 1.2f
            val alpha = if (fallProgress > 0.8f) (1.0f - (fallProgress - 0.8f) / 0.2f) else 1f
            val rotation = anim * 360f * p.rotationSpeed

            drawCircle(
                color = color.copy(alpha = alpha),
                center = Offset(x, y),
                radius = p.size * (1f - fallProgress * 0.3f),
            )
        }
    }
}

private data class ConfettiParticle(
    val startX: Float,
    val fallSpeed: Float,
    val waveOffset: Float,
    val waveAmplitude: Float,
    val size: Float,
    val rotationSpeed: Float
)

private fun buildParticlePositions(
    count: Int,
    centerX: Float,
    centerY: Float,
    size: androidx.compose.ui.geometry.Size
): List<ConfettiParticle> {
    val random = java.util.Random(42) // deterministic seed for stable animation
    return (0 until count).map {
        ConfettiParticle(
            startX = centerX + random.nextFloat() * size.width * 0.6f - size.width * 0.3f,
            fallSpeed = 0.3f + random.nextFloat() * 0.4f,
            waveOffset = random.nextFloat() * 6.28f,
            waveAmplitude = 20f + random.nextFloat() * 60f,
            size = 4f + random.nextFloat() * 6f,
            rotationSpeed = 0.5f + random.nextFloat() * 1.5f
        )
    }
}
