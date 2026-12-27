package com.example.ui.screens.transfer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AnvilThemeTokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Compose port of Anvil MC's `PhoneTransferAnimView` (3144 smali lines).
 *
 * Recovered drawing evidence retained here: min(w,h)-based scale; 0x2e-alpha radial glow
 * fading over 0.62*min(w,h); central square at 0.36*min(w,h); 2dp dashed orbit with 7dp/5dp
 * dash pattern; 1dp highlight stroke; overshoot easing for the done state; accent tint for
 * active states and secondary tint for failure. The original Canvas draws several bespoke
 * bitmap/phone glyph helpers; this Compose version renders equivalent vector geometry and
 * is documented as a visual approximation until device comparison is available.
 */
@Composable
fun PhoneTransferAnim(
    mode: TransferAnimMode,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val transition = rememberInfiniteTransition(label = "transferAnim")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "phase",
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )

    val tint = when (mode) {
        TransferAnimMode.FAILED -> colors.secondaryText
        else -> colors.accent
    }
    val glowColor = when (mode) {
        TransferAnimMode.FAILED -> colors.secondaryText
        else -> colors.accent
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(260.dp),
    ) {
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) return@Canvas

        val center = Offset(width / 2f, height / 2f)
        val minDim = min(width, height)
        val baseSize = minDim * 0.36f
        val orbitRadius = baseSize * 0.5f * 1.414f + 12.dp.toPx()
        val cardRect = androidx.compose.ui.geometry.Rect(
            center.x - baseSize / 2f,
            center.y - baseSize / 2f,
            center.x + baseSize / 2f,
            center.y + baseSize / 2f,
        )

        // Recovered background radial glow: 0x2e alpha -> transparent over 0.62 * min.
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(
                    glowColor.copy(alpha = 0x2e / 255f),
                    Color.Transparent,
                ),
                center = center,
                radius = minDim * 0.62f,
            ),
            size = size,
        )

        // Dashed orbit ring (2dp stroke, 7dp dash / 5dp gap).
        val dash = PathEffect.dashPathEffect(
            floatArrayOf(7.dp.toPx(), 5.dp.toPx()),
            0f,
        )
        drawCircle(
            color = tint.copy(alpha = 0.42f),
            radius = orbitRadius,
            center = center,
            style = Stroke(width = 2.dp.toPx(), pathEffect = dash),
        )

        if (mode == TransferAnimMode.SEARCHING) {
            // Expanding faint pulse rings while searching.
            for (index in 0..1) {
                val p = (pulse + index * 0.5f) % 1f
                drawCircle(
                    color = tint.copy(alpha = (1f - p) * 0.20f),
                    radius = orbitRadius * (0.72f + p * 0.34f),
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }

        // Orbiting satellite dot / moving packet around the dashed ring.
        val angle = phase * (2.0 * PI).toFloat()
        val satellite = Offset(
            center.x + cos(angle) * orbitRadius,
            center.y + sin(angle) * orbitRadius,
        )
        drawCircle(
            color = if (mode == TransferAnimMode.FAILED) colors.secondaryText else colors.accent,
            radius = if (mode == TransferAnimMode.MOVING) 5.dp.toPx() else 3.5.dp.toPx(),
            center = satellite,
        )
        if (mode == TransferAnimMode.MOVING) {
            val tailAngle = angle - 0.28f
            drawLine(
                color = tint.copy(alpha = 0.45f),
                start = Offset(
                    center.x + cos(tailAngle) * orbitRadius,
                    center.y + sin(tailAngle) * orbitRadius,
                ),
                end = satellite,
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }

        // Central card/symbol tile: 0.36 * min(w,h), card fill with 1dp highlight/border.
        val corner = CornerRadius(baseSize * 0.24f, baseSize * 0.24f)
        drawRoundRect(
            color = colors.card,
            topLeft = cardRect.topLeft,
            size = cardRect.size,
            cornerRadius = corner,
        )
        drawRoundRect(
            color = colors.border,
            topLeft = cardRect.topLeft,
            size = cardRect.size,
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx()),
        )
        drawRoundRect(
            color = tint.copy(alpha = 0.12f),
            topLeft = cardRect.topLeft,
            size = cardRect.size,
            cornerRadius = corner,
        )

        val glyphStroke = Stroke(
            width = 3.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        val cx = center.x
        val cy = center.y
        val r = baseSize * 0.22f

        when (mode) {
            TransferAnimMode.SEARCHING -> {
                // Two small phone tiles with a scanning ring between them.
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(cx - r - 6.dp.toPx(), cy - r * 0.75f),
                    size = Size(r * 0.9f, r * 1.5f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = glyphStroke,
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(cx + 6.dp.toPx(), cy - r * 0.75f),
                    size = Size(r * 0.9f, r * 1.5f),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                    style = glyphStroke,
                )
                val scanRadius = r * (0.30f + pulse * 0.25f)
                drawCircle(
                    color = tint.copy(alpha = 0.85f - pulse * 0.55f),
                    radius = scanRadius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }

            TransferAnimMode.PAIRING -> {
                // Link icon between two phones: two chain loops plus moving pulse dots.
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(cx - r * 1.15f, cy - r * 0.36f),
                    size = Size(r * 1.25f, r * 0.72f),
                    cornerRadius = CornerRadius(r * 0.36f, r * 0.36f),
                    style = glyphStroke,
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(cx - r * 0.10f, cy - r * 0.36f),
                    size = Size(r * 1.25f, r * 0.72f),
                    cornerRadius = CornerRadius(r * 0.36f, r * 0.36f),
                    style = glyphStroke,
                )
                drawCircle(
                    color = colors.accent,
                    radius = 3.dp.toPx(),
                    center = Offset(cx - r * 0.45f + pulse * r * 0.9f, cy),
                )
            }

            TransferAnimMode.MOVING -> {
                // Forward arrow with travelling motion line.
                val arrow = Path().apply {
                    moveTo(cx - r, cy)
                    lineTo(cx + r, cy)
                    moveTo(cx + r * 0.35f, cy - r * 0.65f)
                    lineTo(cx + r, cy)
                    lineTo(cx + r * 0.35f, cy + r * 0.65f)
                }
                drawPath(arrow, color = tint, style = glyphStroke)
                val travel = (phase * 2f) % 1f
                drawCircle(
                    color = tint.copy(alpha = 1f - travel),
                    radius = 2.5.dp.toPx(),
                    center = Offset(cx - r * 1.3f + travel * r * 0.65f, cy),
                )
            }

            TransferAnimMode.DONE -> {
                // Check mark with the recovered overshoot-style scale pulse.
                val scale = 0.88f + 0.12f * sin(pulse * PI).toFloat()
                val check = Path().apply {
                    moveTo(cx - r * 0.85f * scale, cy)
                    lineTo(cx - r * 0.18f * scale, cy + r * 0.68f * scale)
                    lineTo(cx + r * 0.92f * scale, cy - r * 0.70f * scale)
                }
                drawPath(check, color = colors.accent, style = glyphStroke)
            }

            TransferAnimMode.FAILED -> {
                val stroke = Stroke(
                    width = 3.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                drawLine(
                    color = colors.danger,
                    start = Offset(cx, cy - r * 0.95f),
                    end = Offset(cx, cy + r * 0.18f),
                    strokeWidth = stroke.width,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = colors.danger,
                    radius = 2.4.dp.toPx(),
                    center = Offset(cx, cy + r * 0.72f),
                )
            }
        }
    }
}
