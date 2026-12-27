package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.ui.screens.performance.PerformanceChartPoint
import com.example.ui.theme.AnvilThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Compose recreation of Anvil's HistoryChartView: Space Grotesk axis labels, grid,
 * 2dp accent line with gaps, tap/drag cursor with value tooltip, empty text.
 */
@Composable
fun AnvilHistoryChart(
    points: List<PerformanceChartPoint>,
    rangeStartMillis: Long,
    rangeEndMillis: Long,
    formatValue: (Double) -> String,
    emptyText: String?,
    modifier: Modifier = Modifier,
    gapThresholdMillis: Long = 30_000L,
) {
    val colors = AnvilThemeTokens.colors
    val localDensity = LocalDensity.current
    val context = LocalContext.current
    val labelTextSizePx = with(localDensity) { 10.sp.toPx() }
    val emptyTextSizePx = with(localDensity) { 12.sp.toPx() }
    val tooltipTextSizePx = with(localDensity) { 12.sp.toPx() }
    val gridPaint = remember(colors.secondaryText) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * localDensity.density
            color = colors.secondaryText.copy(alpha = 0.25f).toArgb()
        }
    }
    val axisPaint = remember(colors.secondaryText) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * localDensity.density
            color = colors.secondaryText.copy(alpha = 0.4f).toArgb()
        }
    }
    val labelPaint = remember(colors.secondaryText, labelTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.secondaryText.toArgb()
            textSize = labelTextSizePx
            typeface = runCatching {
                ResourcesCompat.getFont(context, R.font.space_grotesk_regular)
            }.getOrNull() ?: Typeface.DEFAULT
        }
    }
    val emptyPaint = remember(colors.secondaryText, emptyTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.secondaryText.toArgb()
            textSize = emptyTextSizePx
            textAlign = Paint.Align.CENTER
            typeface = runCatching {
                ResourcesCompat.getFont(context, R.font.space_grotesk_regular)
            }.getOrNull() ?: Typeface.DEFAULT
        }
    }
    val cursorPaint = remember(colors.accent) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * localDensity.density
            color = colors.accent.copy(alpha = 0.4f).toArgb()
        }
    }
    val tooltipBgPaint = remember(colors.cardElevated) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = colors.cardElevated.toArgb()
        }
    }
    val tooltipBorderPaint = remember(colors.border) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1f * localDensity.density
            color = colors.border.toArgb()
        }
    }
    val tooltipTextPaint = remember(colors.contrast, tooltipTextSizePx) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.contrast.toArgb()
            textSize = tooltipTextSizePx
            typeface = runCatching {
                ResourcesCompat.getFont(context, R.font.space_grotesk_bold)
            }.getOrNull() ?: Typeface.DEFAULT_BOLD
        }
    }

    var size by remember { mutableStateOf(IntSize.Zero) }
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val timeFormat = remember { SimpleDateFormat("HH:mm", Locale.US) }
    val rightPadPx = with(localDensity) { 26.dp.toPx() }
    val topPadPx = with(localDensity) { 8.dp.toPx() }
    val axisRoomPx = labelPaint.textSize + with(localDensity) { 8.dp.toPx() }

    fun selectAtX(x: Float) {
        if (points.isEmpty() || size.width <= 0) return
        val chartRight = size.width - rightPadPx
        if (chartRight <= 0f) return
        val ratio = (x / chartRight).coerceIn(0f, 1f)
        val target = rangeStartMillis + ((rangeEndMillis - rangeStartMillis) * ratio)
        val nearest = points.indices.minByOrNull { kotlin.math.abs(points[it].timestampMillis - target) }
        selectedIndex = nearest
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(points, rangeStartMillis, rangeEndMillis, size) {
                if (points.isEmpty() || size.width <= 0) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    selectAtX(down.position.x)
                    down.consume()
                    drag(down.id) { change ->
                        selectAtX(change.position.x)
                        change.consume()
                    }
                }
            },
    ) {
        val chartRight = size.width.toFloat() - rightPadPx
        val chartTop = topPadPx
        val chartBottom = size.height.toFloat() - axisRoomPx
        if (chartRight <= 0f || chartBottom <= chartTop) return@Canvas
        val measured = points.mapNotNull { it.value }
        val hasLine = measured.size >= 3
        if (!hasLine) {
            if (!emptyText.isNullOrBlank()) {
                val centerY = (chartTop + chartBottom) / 2f - (emptyPaint.ascent() + emptyPaint.descent()) / 2f
                drawContext.canvas.nativeCanvas.drawText(emptyText, size.width / 2f, centerY, emptyPaint)
            }
            return@Canvas
        }

        val minValue = measured.minOrNull() ?: 0.0
        val maxValue = measured.maxOrNull() ?: 0.0
        val span = if (maxValue - minValue > 0.0) maxValue - minValue else if (maxValue != 0.0) kotlin.math.abs(maxValue) else 1.0
        val paddedMin = if (maxValue - minValue > 0.0) minValue - span * 0.1 else minValue - span * 0.1
        val paddedMax = if (maxValue - minValue > 0.0) maxValue + span * 0.1 else maxValue + span * 0.1
        val ySpan = (paddedMax - paddedMin).takeIf { it > 0.0 } ?: 1.0

        fun xFor(timestamp: Long): Float {
            val total = (rangeEndMillis - rangeStartMillis).toFloat().takeIf { it > 0f } ?: 1f
            val ratio = ((timestamp - rangeStartMillis) / total).coerceIn(0f, 1f)
            return ratio * chartRight
        }

        fun yFor(value: Double): Float {
            val ratio = ((value - paddedMin) / ySpan).toFloat().coerceIn(0f, 1f)
            return chartBottom - (chartBottom - chartTop) * ratio
        }

        val native = drawContext.canvas.nativeCanvas
        val labelY = size.height.toFloat() - 2f * density
        val startLabel = timeFormat.format(Date(rangeStartMillis))
        val endLabel = timeFormat.format(Date(rangeEndMillis))
        val midLabel = timeFormat.format(Date((rangeStartMillis + rangeEndMillis) / 2L))

        // grid lines matching recovered 25%/40% secondary text alphas
        native.drawLine(0f, chartTop, chartRight, chartTop, gridPaint)
        native.drawLine(0f, (chartTop + chartBottom) / 2f, chartRight, (chartTop + chartBottom) / 2f, gridPaint)
        native.drawLine(0f, chartBottom, chartRight, chartBottom, axisPaint)

        // time labels
        labelPaint.textAlign = Paint.Align.LEFT
        native.drawText(startLabel, 0f, labelY, labelPaint)
        labelPaint.textAlign = Paint.Align.CENTER
        native.drawText(midLabel, chartRight / 2f, labelY, labelPaint)
        labelPaint.textAlign = Paint.Align.RIGHT
        native.drawText(endLabel, chartRight, labelY, labelPaint)

        // line path broken on nulls and large gaps
        val path = Path()
        var previousTimestamp: Long? = null
        var lastPoint: Offset? = null
        var started = false
        points.forEach { point ->
            val value = point.value
            if (value == null) {
                previousTimestamp = null
                lastPoint = null
                started = false
                return@forEach
            }
            val x = xFor(point.timestampMillis)
            val y = yFor(value)
            val previous = previousTimestamp
            if (!started || previous == null || point.timestampMillis - previous > gapThresholdMillis) {
                path.moveTo(x, y)
                started = true
            } else {
                path.lineTo(x, y)
            }
            previousTimestamp = point.timestampMillis
            lastPoint = Offset(x, y)
        }
        drawPath(path, colors.accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        lastPoint?.let { drawCircle(colors.accent, radius = 2.5.dp.toPx(), center = it) }

        val selected = selectedIndex?.let { points.getOrNull(it) }
        if (selected != null && selected.value != null) {
            val x = xFor(selected.timestampMillis)
            val y = yFor(selected.value!!)
            native.drawLine(x, chartTop, x, chartBottom, cursorPaint)
            drawCircle(colors.accent, radius = 3.dp.toPx(), center = Offset(x, y))
            val tooltip = formatValue(selected.value!!) + " • " + timeFormat.format(Date(selected.timestampMillis))
            val textWidth = tooltipTextPaint.measureText(tooltip)
            val pad = 8f * density
            val boxWidth = textWidth + pad * 2f
            val boxHeight = (tooltipTextPaint.descent() - tooltipTextPaint.ascent()) + pad * 1.5f
            val boxLeft = (x - boxWidth / 2f).coerceIn(0f, (chartRight - boxWidth).coerceAtLeast(0f))
            val boxTop = (y - boxHeight - 8f * density).coerceAtLeast(chartTop)
            val radius = 8f * density
            native.drawRoundRect(boxLeft, boxTop, boxLeft + boxWidth, boxTop + boxHeight, radius, radius, tooltipBgPaint)
            native.drawRoundRect(boxLeft, boxTop, boxLeft + boxWidth, boxTop + boxHeight, radius, radius, tooltipBorderPaint)
            native.drawText(
                tooltip,
                boxLeft + pad,
                boxTop + pad * 0.75f - tooltipTextPaint.ascent(),
                tooltipTextPaint,
            )
        }
    }
}
