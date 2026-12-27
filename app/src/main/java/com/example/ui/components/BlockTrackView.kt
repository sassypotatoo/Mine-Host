package com.example.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import com.example.R
import com.example.ui.theme.AnvilThemeTokens
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Recovered BlockTrackView modes (T1/a enum: TUNNEL, SAVING). */
enum class BlockTrackMode {
    TUNNEL,
    SAVING,
}

data class BlockTrackGeometry(
    val startX: Int,
    val trackWidth: Int,
    val cellCount: Int,
)

/**
 * Pure geometry, pulse, colour and timing math extracted from Anvil's
 * BlockTrackView smali (onDraw, d(), e(), g()) for JVM testing.
 */
object BlockTrackLogic {
    fun cellPx(density: Float): Int = max(3, (5f * density).roundToInt())
    fun gapPx(density: Float): Int = max(2, (3f * density).roundToInt())
    fun iconPx(density: Float): Int = (16f * density).roundToInt()
    fun insetPx(density: Float): Int = (8f * density).roundToInt()

    /** Recovered d(): track starts after the source icon plus an 8dp inset. */
    fun geometry(widthPx: Int, density: Float): BlockTrackGeometry {
        val inset = insetPx(density)
        val icon = iconPx(density)
        val available = widthPx - 2 * (icon + inset)
        val cell = cellPx(density)
        val gap = gapPx(density)
        val count = max(0, (available + gap) / (cell + gap))
        val used = count * cell + max(0, count - 1) * gap
        val extra = (available - used) / 2
        return BlockTrackGeometry(
            startX = inset + icon + extra,
            trackWidth = available,
            cellCount = count,
        )
    }

    /**
     * Recovered e(phase, index) pulse falloff: zero outside 0..5 cells after the
     * phase, otherwise (1 - distance / 5)^1.4.
     */
    fun pulse(phase: Float, index: Float): Float {
        val distance = phase - index
        if (distance < 0f || distance > 5f) return 0f
        return (1f - distance / 5f).toDouble().pow(1.4).toFloat()
    }

    fun staticPhase(cellCount: Int): Float = cellCount * 0.6f

    /** Recovered onDraw cycle length: (cellCount + 11) cells at 22 cells/second. */
    fun cycleDurationMs(cellCount: Int): Long =
        ((cellCount + 11f) / 22f * 1000f).roundToInt().toLong().coerceAtLeast(1L)

    /** Recovered onDraw phase for a given elapsed time. */
    fun phaseAt(elapsedMs: Long, cellCount: Int): Float {
        val cycle = (cellCount + 11).toFloat()
        val phase = (elapsedMs / 1000f) * 22f % cycle
        return if (phase < 0f) phase + cycle else phase
    }

    /**
     * Recovered g() remaining-duration calculation. It uses (cellCount + 5) cells
     * and a 1700ms fallback before the view has a measured width.
     */
    fun remainingMs(elapsedMs: Long, cellCount: Int, hasWidth: Boolean): Long {
        val total = if (hasWidth) (cellCount + 5f) / 22f * 1000f else 1700f
        val remaining = (total - elapsedMs.toFloat()).toLong()
        return if (remaining < 0L) 0L else remaining
    }

    /** Recovered J/a.f(color, alpha): replaces the alpha channel only. */
    fun withAlpha(color: Int, alpha: Int): Int {
        require(alpha in 0..255) { "alpha must be between 0 and 255." }
        return (color and 0xFFFFFF) or (alpha shl 24)
    }

    /**
     * Recovered J/a.b(fraction, start, end): straight ARGB channel interpolation
     * with float-to-int truncation (not a colour-space-aware blend).
     */
    fun blendArgb(fraction: Float, start: Int, end: Int): Int {
        val inverse = 1f - fraction
        val a = (((start ushr 24) and 0xFF) * inverse + ((end ushr 24) and 0xFF) * fraction).toInt()
        val r = (((start ushr 16) and 0xFF) * inverse + ((end ushr 16) and 0xFF) * fraction).toInt()
        val g = (((start ushr 8) and 0xFF) * inverse + ((end ushr 8) and 0xFF) * fraction).toInt()
        val b = ((start and 0xFF) * inverse + (end and 0xFF) * fraction).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun accentWhite(accent: Int): Int = blendArgb(0.45f, accent, 0xFFFFFFFF.toInt())

    fun targetTint(pulse: Float, secondary: Int, accent: Int): Int =
        blendArgb(pulse, secondary, accent)

    fun baseCellColor(accent: Int): Int = withAlpha(accent, 40)

    /**
     * Recovered cell colour: base alpha-40 accent, blended to full accent before
     * 0.75, then blended 60% toward accentWhite between 0.75 and 1.
     */
    fun cellColor(pulse: Float, base: Int, accent: Int, accentWhite: Int): Int = when {
        pulse <= 0f -> base
        pulse < 0.75f -> blendArgb(pulse / 0.75f, base, accent)
        else -> blendArgb(((pulse - 0.75f) / 0.25f) * 0.6f, accent, accentWhite)
    }

    fun barColor(pulse: Float, accentWhite: Int): Int? =
        if (pulse > 0.35f) {
            withAlpha(accentWhite, (255f * pulse).toInt().coerceIn(0, 255))
        } else {
            null
        }

    fun targetGlowAlpha(pulse: Float): Int = (150f * pulse).toInt().coerceIn(0, 255)

    fun cellGlowAlpha(pulse: Float): Int = ((pulse - 0.5f) * 90f * 2f).toInt().coerceIn(0, 255)
}

/**
 * Compose port of Anvil's BlockTrackView custom view.
 *
 * TUNNEL shows a smartphone linking to a globe; SAVING shows a world linking to a
 * save icon. Icons sit at the raw view edges (no inset); the cell track is inset by
 * 8dp after each icon. Animated cells and a radial pulse travel across the track and
 * follow the system animator setting.
 */
@Composable
fun BlockTrackView(
    mode: BlockTrackMode,
    modifier: Modifier = Modifier,
    animate: Boolean = true,
) {
    val colors = AnvilThemeTokens.colors
    val density = LocalDensity.current.density
    val layoutDirection = LocalLayoutDirection.current
    var widthPx by remember { mutableIntStateOf(0) }
    val geometry = remember(widthPx, density) { BlockTrackLogic.geometry(widthPx, density) }
    val cellCount = geometry.cellCount
    val animatorsEnabled = remember {
        runCatching { ValueAnimator.areAnimatorsEnabled() }.getOrDefault(true)
    }
    val shouldAnimate = animate && animatorsEnabled && cellCount > 0

    val phase = if (shouldAnimate) {
        val transition = rememberInfiniteTransition(label = "block_track")
        val progress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = BlockTrackLogic.cycleDurationMs(cellCount).coerceAtLeast(1L).toInt(),
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            label = "block_track_phase",
        )
        progress * (cellCount + 11f)
    } else {
        BlockTrackLogic.staticPhase(cellCount)
    }

    val sourceRes = when (mode) {
        BlockTrackMode.TUNNEL -> R.drawable.anvil_ic_smartphone
        BlockTrackMode.SAVING -> R.drawable.anvil_ic_bench_world
    }
    val targetRes = when (mode) {
        BlockTrackMode.TUNNEL -> R.drawable.anvil_ic_globe
        BlockTrackMode.SAVING -> R.drawable.anvil_ic_save
    }
    val sourceIcon = painterResource(sourceRes)
    val targetIcon = painterResource(targetRes)
    val accentColor = colors.accent
    val accentInt = accentColor.toArgb()
    val secondaryInt = colors.secondaryText.toArgb()
    val accentWhiteInt = BlockTrackLogic.accentWhite(accentInt)
    val baseCellInt = BlockTrackLogic.baseCellColor(accentInt)

    Canvas(modifier = modifier.onSizeChanged { widthPx = it.width }) {
        val width = size.width.toInt()
        val height = size.height.toInt()
        if (width <= 0 || height <= 0) return@Canvas

        val centerYInt = height / 2
        val centerY = centerYInt.toFloat()
        val geometry = BlockTrackLogic.geometry(width, density)
        val cellCount = geometry.cellCount
        val cellInt = BlockTrackLogic.cellPx(density)
        val gap = BlockTrackLogic.gapPx(density)
        val iconInt = BlockTrackLogic.iconPx(density)
        val icon = iconInt.toFloat()
        val rtl = layoutDirection == LayoutDirection.Rtl
        val halfHeight = height / 2f
        val pulseTarget = BlockTrackLogic.pulse(phase, cellCount.toFloat())

        val targetCenterX = if (rtl) icon / 2f else width - icon / 2f
        if (pulseTarget > 0f) {
            drawPulseGlow(
                color = accentColor,
                center = Offset(targetCenterX, centerY),
                radius = min(icon * 0.9f, halfHeight),
                alphaInt = BlockTrackLogic.targetGlowAlpha(pulseTarget),
            )
        }

        val sourceX = if (rtl) width - icon else 0f
        val targetX = if (rtl) 0f else width - icon
        val iconTop = (centerYInt - iconInt / 2).toFloat()
        drawTintedIcon(
            painter = sourceIcon,
            left = sourceX,
            top = iconTop,
            sizePx = icon,
            tint = accentInt,
        )
        drawTintedIcon(
            painter = targetIcon,
            left = targetX,
            top = iconTop,
            sizePx = icon,
            tint = BlockTrackLogic.targetTint(pulseTarget, secondaryInt, accentInt),
        )

        val cellTop = (centerYInt - cellInt / 2).toFloat()
        val cornerRadius = 1.2f * density
        val barInset = cornerRadius / 2f
        val barHeight = min(1f, density)
        for (index in 0 until cellCount) {
            val rawX = geometry.startX + (cellInt + gap) * index
            val cellX = if (rtl) width - rawX - cellInt else rawX
            val pulse = BlockTrackLogic.pulse(phase, index.toFloat())
            if (pulse > 0.5f) {
                drawPulseGlow(
                    color = accentColor,
                    center = Offset(cellX + cellInt / 2f, centerY),
                    radius = min(cellInt * 1.6f, halfHeight),
                    alphaInt = BlockTrackLogic.cellGlowAlpha(pulse),
                )
            }
            val cellColor = BlockTrackLogic.cellColor(pulse, baseCellInt, accentInt, accentWhiteInt)
            drawRoundRect(
                color = Color(cellColor),
                topLeft = Offset(cellX.toFloat(), cellTop),
                size = Size(cellInt.toFloat(), cellInt.toFloat()),
                cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            )
            val barColor = BlockTrackLogic.barColor(pulse, accentWhiteInt)
            if (barColor != null) {
                drawRect(
                    color = Color(barColor),
                    topLeft = Offset(cellX + barInset, cellTop),
                    size = Size(cellInt - 2f * barInset, barHeight),
                )
            }
        }
    }
}

private fun DrawScope.drawPulseGlow(
    color: Color,
    center: Offset,
    radius: Float,
    alphaInt: Int,
) {
    if (radius <= 0f || alphaInt <= 0) return
    drawCircle(
        brush = Brush.radialGradient(
            *arrayOf(
                0f to color,
                0.45f to color.copy(alpha = 110f / 255f),
                1f to color.copy(alpha = 0f),
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
        alpha = alphaInt.coerceAtMost(255) / 255f,
    )
}

private fun DrawScope.drawTintedIcon(
    painter: Painter,
    left: Float,
    top: Float,
    sizePx: Float,
    tint: Int,
) {
    translate(left = left, top = top) {
        with(painter) {
            draw(
                size = Size(sizePx, sizePx),
                alpha = 1f,
                colorFilter = ColorFilter.tint(Color(tint)),
            )
        }
    }
}
