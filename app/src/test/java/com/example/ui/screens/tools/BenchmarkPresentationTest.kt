package com.example.ui.screens.tools

import com.example.performance.LocalBenchmarkResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkPresentationTest {
    private fun result(
        cpuScore: Int = 80,
        ramScore: Int? = 70,
        storageScore: Int? = 60,
        overallScore: Int = 70,
        overallGrade: String = "B",
    ) = LocalBenchmarkResult(
        cpuBytesPerSecond = 40L * 1024L * 1024L,
        cpuScore = cpuScore,
        ramTotalBytes = 8L * 1024L * 1024L * 1024L,
        ramAvailableBytes = 3L * 1024L * 1024L * 1024L,
        ramScore = ramScore,
        storageTotalBytes = 128L * 1024L * 1024L * 1024L,
        storageAvailableBytes = 64L * 1024L * 1024L * 1024L,
        storageReadBytesPerSecond = 80L * 1024L * 1024L,
        storageWriteBytesPerSecond = 60L * 1024L * 1024L,
        storageScore = storageScore,
        overallScore = overallScore,
        overallGrade = overallGrade,
        measuredAtMillis = 123L,
        unavailableNotes = emptyList(),
        recommendations = emptyList(),
    )

    @Test
    fun scoreBandsUseRecoveredChipLabels() {
        assertEquals("Very fast", BenchmarkPresentation.scoreBand(85))
        assertEquals("Smooth", BenchmarkPresentation.scoreBand(84))
        assertEquals("Smooth", BenchmarkPresentation.scoreBand(70))
        assertEquals("Average", BenchmarkPresentation.scoreBand(69))
        assertEquals("Average", BenchmarkPresentation.scoreBand(50))
        assertEquals("Slow", BenchmarkPresentation.scoreBand(49))
        assertEquals("Slow", BenchmarkPresentation.scoreBand(30))
        assertEquals("Sluggish", BenchmarkPresentation.scoreBand(29))
        assertNull(BenchmarkPresentation.scoreBand(null))
    }

    @Test
    fun goodBandStartsAtAverage() {
        assertTrue(BenchmarkPresentation.isGoodBand(50))
        assertTrue(BenchmarkPresentation.isGoodBand(95))
        assertFalse(BenchmarkPresentation.isGoodBand(49))
        assertFalse(BenchmarkPresentation.isGoodBand(null))
    }

    @Test
    fun tierMappingFollowsLocalScoreScale() {
        assertEquals(BenchmarkTier.S, BenchmarkPresentation.tierFor(90))
        assertEquals(BenchmarkTier.A, BenchmarkPresentation.tierFor(89))
        assertEquals(BenchmarkTier.A, BenchmarkPresentation.tierFor(75))
        assertEquals(BenchmarkTier.B, BenchmarkPresentation.tierFor(74))
        assertEquals(BenchmarkTier.B, BenchmarkPresentation.tierFor(60))
        assertEquals(BenchmarkTier.C, BenchmarkPresentation.tierFor(59))
        assertEquals(BenchmarkTier.C, BenchmarkPresentation.tierFor(45))
        assertEquals(BenchmarkTier.D, BenchmarkPresentation.tierFor(44))
        assertEquals(BenchmarkTier.D, BenchmarkPresentation.tierFor(0))
    }

    @Test
    fun tierNamesDescriptionsAndLadderMatchRecoveredStrings() {
        assertEquals("S Tier", BenchmarkPresentation.tierName(BenchmarkTier.S))
        assertEquals("D Tier", BenchmarkPresentation.tierName(BenchmarkTier.D))
        assertEquals("Top of the ladder, a beast of a host.", BenchmarkTier.S.description)
        assertEquals("Excellent host, runs servers with ease.", BenchmarkTier.A.description)
        assertEquals("Won't win benchmarks, won't make friends rage-quit.", BenchmarkTier.B.description)
        assertEquals("Gets the job done for small servers.", BenchmarkTier.C.description)
        assertEquals("Best for testing, keep it small.", BenchmarkTier.D.description)
        assertEquals(
            listOf(BenchmarkTier.S, BenchmarkTier.A, BenchmarkTier.B, BenchmarkTier.C, BenchmarkTier.D),
            BenchmarkPresentation.ladder(),
        )
    }

    @Test
    fun breakdownListsMeasuredMetricsAndHandlesMissingScores() {
        val rows = BenchmarkPresentation.breakdown(result())
        assertEquals(listOf("CPU", "RAM", "Storage I/O"), rows.map { it.title })
        assertEquals("80", rows[0].scoreText)
        assertEquals("Smooth", rows[0].chipLabel)
        assertTrue(rows[0].chipGood)
        assertTrue(rows[0].detail.contains("SHA-256"))

        val missing = BenchmarkPresentation.breakdown(result(ramScore = null, storageScore = null))
        assertEquals("—", missing[1].scoreText)
        assertNull(missing[1].chipLabel)
        assertFalse(missing[1].chipGood)
        assertEquals("—", missing[2].scoreText)
        assertNull(missing[2].chipLabel)
    }

    @Test
    fun clampAndFallbacksAreHonest() {
        assertEquals(100, BenchmarkPresentation.clampScore(140))
        assertEquals(0, BenchmarkPresentation.clampScore(-5))
        assertEquals("Pixel 8", BenchmarkPresentation.deviceLabel("Pixel 8"))
        assertEquals("Android device", BenchmarkPresentation.deviceLabel("  "))
        assertEquals("Android device", BenchmarkPresentation.deviceLabel(null))
        assertEquals("Local benchmark failed", BenchmarkPresentation.errorMessage(""))
        assertEquals("boom", BenchmarkPresentation.errorMessage("boom"))
    }
}
