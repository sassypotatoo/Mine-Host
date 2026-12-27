package com.example.ui.screens.performance

import com.example.data.MetricSample
import java.util.Locale
import kotlin.math.roundToInt

enum class PerformanceRange(val windowMillis: Long, val label: String) {
    THIRTY_MINUTES(30L * 60L * 1000L, "30 min"),
    TWO_HOURS(2L * 60L * 60L * 1000L, "2 hours"),
}

enum class PerformanceMetric(val label: String, val chartTitle: String) {
    CPU("CPU", "CPU usage"),
    RAM("RAM", "Memory usage"),
    TPS("TPS", "Server TPS"),
    PLAYERS("Players", "Players online"),
}

enum class PerformanceStat(val label: String) {
    MIN("Min"),
    AVG("Avg"),
    MAX("Max"),
}

data class PerformanceChartPoint(
    val timestampMillis: Long,
    val value: Double?,
)

data class PerformanceStats(
    val min: Double,
    val avg: Double,
    val max: Double,
)

/**
 * Pure presentation helpers for the Anvil performance sheet (sheet_performance.xml).
 * All values come from real MetricSample history recorded by MainViewModel.
 */
object PerformancePresentation {
    const val COLLECTING = "Collecting data…"
    const val NOTHING_MEASURED = "Nothing measured in this range"
    const val GAPS = "A gap means nothing was measured then."
    const val NO_SERVER = "No server selected"

    fun subtitle(serverName: String?, uptimeMillis: Long?): String {
        val parts = buildList {
            serverName?.takeIf { it.isNotBlank() }?.let(::add)
            uptimeMillis?.let { add("Up for " + formatUptime(it)) }
        }
        return parts.joinToString(" • ").ifEmpty { NO_SERVER }
    }

    fun formatUptime(milliseconds: Long): String {
        val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3_600L
        val minutes = (totalSeconds % 3_600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            days > 0L -> "${days}d ${hours}h"
            hours > 0L -> "${hours}h ${minutes}m"
            minutes > 0L -> "${minutes}m ${seconds}s"
            else -> "${seconds}s"
        }
    }

    fun valueOf(sample: MetricSample, metric: PerformanceMetric): Double? = when (metric) {
        PerformanceMetric.CPU -> sample.cpuPercent
        PerformanceMetric.RAM -> sample.ramBytes?.toDouble()
        PerformanceMetric.TPS -> sample.tps
        PerformanceMetric.PLAYERS -> sample.playersOnline?.toDouble()
    }

    fun rangePoints(
        samples: List<MetricSample>,
        metric: PerformanceMetric,
        range: PerformanceRange,
        nowMillis: Long,
    ): List<PerformanceChartPoint> {
        val start = nowMillis - range.windowMillis
        return samples
            .filter { it.timestampMillis in start..nowMillis }
            .sortedBy { it.timestampMillis }
            .map { PerformanceChartPoint(it.timestampMillis, valueOf(it, metric)) }
    }

    fun stats(points: List<PerformanceChartPoint>): PerformanceStats? {
        val values = points.mapNotNull { it.value }
        if (values.isEmpty()) return null
        val minValue = values.minOrNull() ?: return null
        val maxValue = values.maxOrNull() ?: return null
        return PerformanceStats(
            min = minValue,
            avg = values.sum() / values.size.toDouble(),
            max = maxValue,
        )
    }

    fun formatMetric(metric: PerformanceMetric, value: Double): String = when (metric) {
        PerformanceMetric.CPU -> "${value.roundToInt()}%"
        PerformanceMetric.RAM -> formatBytes(value.toLong())
        PerformanceMetric.TPS -> String.format(Locale.US, "%.1f", value)
        PerformanceMetric.PLAYERS -> value.roundToInt().toString()
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "—"
        return when {
            bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
            bytes >= 1_048_576L -> String.format(Locale.US, "%.0f MB", bytes / 1_048_576.0)
            bytes >= 1024L -> "${bytes / 1024L} KB"
            else -> "${bytes} B"
        }
    }

    fun tileValue(points: List<PerformanceChartPoint>, metric: PerformanceMetric): String =
        points.lastOrNull()?.value?.let { formatMetric(metric, it) } ?: "—"

    fun statValue(stats: PerformanceStats?, metric: PerformanceMetric, stat: PerformanceStat): String {
        if (stats == null) return "—"
        val value = when (stat) {
            PerformanceStat.MIN -> stats.min
            PerformanceStat.AVG -> stats.avg
            PerformanceStat.MAX -> stats.max
        }
        return formatMetric(metric, value)
    }

    fun hasGaps(points: List<PerformanceChartPoint>, gapThresholdMillis: Long = 30_000L): Boolean {
        val measuredIndices = points.indices.filter { points[it].value != null }
        if (measuredIndices.size < 2) return false
        for (i in 1 until measuredIndices.size) {
            val previousIndex = measuredIndices[i - 1]
            val currentIndex = measuredIndices[i]
            if (currentIndex - previousIndex > 1) return true
            val delta = points[currentIndex].timestampMillis - points[previousIndex].timestampMillis
            if (delta > gapThresholdMillis) return true
        }
        return false
    }

    /** Chart view only draws a line with at least three measured points (recovered HistoryChartView.getHasLine). */
    fun chartEmptyText(points: List<PerformanceChartPoint>): String? {
        val measured = points.count { it.value != null }
        return when {
            measured == 0 -> NOTHING_MEASURED
            measured < 3 -> COLLECTING
            else -> null
        }
    }
}
