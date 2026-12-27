package com.example.ui.screens.performance

import com.example.data.MetricSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformancePresentationTest {
    private fun sample(
        timestamp: Long,
        cpu: Double? = null,
        ram: Long? = null,
        tps: Double? = null,
        players: Int? = null,
    ) = MetricSample(
        timestampMillis = timestamp,
        cpuPercent = cpu,
        ramBytes = ram,
        tps = tps,
        playersOnline = players,
    )

    @Test
    fun formatUptimeUsesRecoveredShortUnits() {
        assertEquals("45s", PerformancePresentation.formatUptime(45_000L))
        assertEquals("1m 30s", PerformancePresentation.formatUptime(90_000L))
        assertEquals("3h 5m", PerformancePresentation.formatUptime((3L * 3600L + 5L * 60L) * 1000L))
        assertEquals("2d 3h", PerformancePresentation.formatUptime((2L * 86_400L + 3L * 3600L) * 1000L))
        assertEquals("0s", PerformancePresentation.formatUptime(-5000L))
    }

    @Test
    fun subtitleJoinsServerAndUptimeWithRecoveredSeparator() {
        assertEquals("Survival • Up for 1m 30s", PerformancePresentation.subtitle("Survival", 90_000L))
        assertEquals("Survival", PerformancePresentation.subtitle("Survival", null))
        assertEquals("Up for 2h 0m", PerformancePresentation.subtitle("  ", (2L * 3600L) * 1000L))
        assertEquals(PerformancePresentation.NO_SERVER, PerformancePresentation.subtitle(null, null))
    }

    @Test
    fun rangePointsFiltersWindowSortsAndMapsMetric() {
        val now = 10_000_000L
        val samples = listOf(
            sample(now - 60_000L, cpu = 20.0),
            sample(now - 600_000L, cpu = 10.0),
            sample(now - 1_500_000L, cpu = 30.0),
            sample(now - 29L * 60L * 1000L, cpu = 40.0),
            sample(now - 31L * 60L * 1000L, cpu = 50.0),
        )
        val thirty = PerformancePresentation.rangePoints(samples, PerformanceMetric.CPU, PerformanceRange.THIRTY_MINUTES, now)
        assertEquals(
            listOf(now - 29L * 60L * 1000L, now - 1_500_000L, now - 600_000L, now - 60_000L),
            thirty.map { it.timestampMillis },
        )
        assertEquals(listOf(40.0, 30.0, 10.0, 20.0), thirty.map { it.value })

        val twoHours = PerformancePresentation.rangePoints(samples, PerformanceMetric.CPU, PerformanceRange.TWO_HOURS, now)
        assertEquals(5, twoHours.size)
        assertEquals(
            listOf(now - 31L * 60L * 1000L, now - 29L * 60L * 1000L, now - 1_500_000L, now - 600_000L, now - 60_000L),
            twoHours.map { it.timestampMillis },
        )
        assertEquals(listOf(50.0, 40.0, 30.0, 10.0, 20.0), twoHours.map { it.value })

        assertEquals(PerformanceRange.THIRTY_MINUTES.windowMillis, 30L * 60L * 1000L)
        assertEquals(PerformanceRange.TWO_HOURS.windowMillis, 2L * 60L * 60L * 1000L)
    }

    @Test
    fun statsIgnoreNullsAndComputeMinAvgMax() {
        val points = listOf(
            PerformanceChartPoint(1L, 10.0),
            PerformanceChartPoint(2L, null),
            PerformanceChartPoint(3L, 40.0),
            PerformanceChartPoint(4L, 20.0),
        )
        val stats = PerformancePresentation.stats(points)
        assertEquals(10.0, stats?.min ?: 0.0, 0.0001)
        assertEquals(70.0 / 3.0, stats?.avg ?: 0.0, 0.0001)
        assertEquals(40.0, stats?.max ?: 0.0, 0.0001)
        assertNull(PerformancePresentation.stats(listOf(PerformanceChartPoint(1L, null))))
    }

    @Test
    fun formatMetricMatchesMeasureUnits() {
        assertEquals("42%", PerformancePresentation.formatMetric(PerformanceMetric.CPU, 42.4))
        assertEquals("2.0 GB", PerformancePresentation.formatMetric(PerformanceMetric.RAM, 2_147_483_648.0))
        assertEquals("19.8", PerformancePresentation.formatMetric(PerformanceMetric.TPS, 19.84))
        assertEquals("3", PerformancePresentation.formatMetric(PerformanceMetric.PLAYERS, 3.0))
    }

    @Test
    fun formatBytesUsesBinaryUnits() {
        assertEquals("512 B", PerformancePresentation.formatBytes(512L))
        assertEquals("2 KB", PerformancePresentation.formatBytes(2048L))
        assertEquals("5 MB", PerformancePresentation.formatBytes(5L * 1024L * 1024L))
        assertEquals("1.5 GB", PerformancePresentation.formatBytes(1536L * 1024L * 1024L))
        assertEquals("—", PerformancePresentation.formatBytes(-1L))
    }

    @Test
    fun tileAndStatValuesHandleMissingSamples() {
        val empty = emptyList<PerformanceChartPoint>()
        assertEquals("—", PerformancePresentation.tileValue(empty, PerformanceMetric.CPU))
        assertEquals("—", PerformancePresentation.statValue(null, PerformanceMetric.CPU, PerformanceStat.MIN))

        val points = listOf(
            PerformanceChartPoint(1L, 10.0),
            PerformanceChartPoint(2L, 30.0),
            PerformanceChartPoint(3L, 20.0),
        )
        assertEquals("20%", PerformancePresentation.tileValue(points, PerformanceMetric.CPU))
        val stats = PerformancePresentation.stats(points)!!
        assertEquals("10%", PerformancePresentation.statValue(stats, PerformanceMetric.CPU, PerformanceStat.MIN))
        assertEquals("20%", PerformancePresentation.statValue(stats, PerformanceMetric.CPU, PerformanceStat.AVG))
        assertEquals("30%", PerformancePresentation.statValue(stats, PerformanceMetric.CPU, PerformanceStat.MAX))
    }

    @Test
    fun hasGapsDetectsNullBreaksAndTimeJumps() {
        val regular = listOf(
            PerformanceChartPoint(0L, 1.0),
            PerformanceChartPoint(10_000L, 2.0),
            PerformanceChartPoint(20_000L, 3.0),
        )
        assertFalse(PerformancePresentation.hasGaps(regular))

        val withNull = listOf(
            PerformanceChartPoint(0L, 1.0),
            PerformanceChartPoint(10_000L, null),
            PerformanceChartPoint(20_000L, 3.0),
        )
        assertTrue(PerformancePresentation.hasGaps(withNull))

        val withJump = listOf(
            PerformanceChartPoint(0L, 1.0),
            PerformanceChartPoint(60_000L, 2.0),
        )
        assertTrue(PerformancePresentation.hasGaps(withJump))

        assertFalse(PerformancePresentation.hasGaps(listOf(PerformanceChartPoint(0L, 1.0))))
    }

    @Test
    fun chartEmptyTextMatchesRecoveredHasLineThreshold() {
        assertEquals(
            PerformancePresentation.NOTHING_MEASURED,
            PerformancePresentation.chartEmptyText(listOf(PerformanceChartPoint(0L, null))),
        )
        assertEquals(
            PerformancePresentation.COLLECTING,
            PerformancePresentation.chartEmptyText(
                listOf(PerformanceChartPoint(0L, 1.0), PerformanceChartPoint(1000L, 2.0)),
            ),
        )
        assertNull(
            PerformancePresentation.chartEmptyText(
                listOf(
                    PerformanceChartPoint(0L, 1.0),
                    PerformanceChartPoint(1000L, 2.0),
                    PerformanceChartPoint(2000L, 3.0),
                ),
            ),
        )
    }
}
