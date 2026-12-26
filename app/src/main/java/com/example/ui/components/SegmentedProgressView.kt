package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostGreen
import com.example.ui.theme.MineHostRed

enum class SegmentBandState {
    PENDING,
    ACTIVE,
    COMPLETE,
    FAILED,
}

data class SegmentBand(
    val label: String,
    val state: SegmentBandState,
)

/** Pure state helpers for the segmented progress indicator. */
object SegmentedProgressLogic {
    fun currentStep(bands: List<SegmentBand>): Int {
        if (bands.isEmpty()) return 0
        val active = bands.indexOfFirst { it.state == SegmentBandState.ACTIVE }
        if (active >= 0) return active
        val failed = bands.indexOfFirst { it.state == SegmentBandState.FAILED }
        if (failed >= 0) return failed
        val lastComplete = bands.indexOfLast { it.state == SegmentBandState.COMPLETE }
        return if (lastComplete >= 0) lastComplete else 0
    }

    fun isStalled(bands: List<SegmentBand>): Boolean =
        bands.any { it.state == SegmentBandState.FAILED }

    fun completedFraction(bands: List<SegmentBand>): Float =
        if (bands.isEmpty()) 0f
        else bands.count { it.state == SegmentBandState.COMPLETE }.toFloat() / bands.size
}

/** Compose port of Anvil MC `SegmentedProgressView` (multi-band progress with stalled state). */
@Composable
fun SegmentedProgressView(
    bands: List<SegmentBand>,
    modifier: Modifier = Modifier,
    currentStep: Int = SegmentedProgressLogic.currentStep(bands),
    stalled: Boolean = SegmentedProgressLogic.isStalled(bands),
    height: Dp = 10.dp,
    gap: Dp = 4.dp,
    activeColor: Color = MineHostBlue,
    completedColor: Color = MineHostGreen,
    pendingColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
    stalledColor: Color = MineHostRed,
) {
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        if (bands.isEmpty()) return@Canvas
        val gapPx = gap.toPx()
        val totalGap = gapPx * (bands.size - 1)
        val segmentWidth = ((size.width - totalGap) / bands.size).coerceAtLeast(1f)
        val radius = CornerRadius(size.height / 2f, size.height / 2f)
        bands.forEachIndexed { index, band ->
            val segmentColor = when {
                band.state == SegmentBandState.FAILED -> stalledColor
                stalled && index == currentStep -> stalledColor
                band.state == SegmentBandState.COMPLETE -> completedColor
                band.state == SegmentBandState.ACTIVE -> activeColor
                else -> pendingColor
            }
            val left = index * (segmentWidth + gapPx)
            drawRoundRect(
                color = segmentColor,
                topLeft = Offset(left, 0f),
                size = Size(segmentWidth, size.height),
                cornerRadius = radius,
            )
        }
    }
}
