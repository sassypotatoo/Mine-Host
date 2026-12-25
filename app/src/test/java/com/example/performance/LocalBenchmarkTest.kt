package com.example.performance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class LocalBenchmarkTest {

    @Test
    fun linearScoreClampsToZeroAndHundred() {
        assertEquals(0, BenchmarkScoring.linearScore(0L, 100L))
        assertEquals(0, BenchmarkScoring.linearScore(-5L, 100L))
        assertEquals(50, BenchmarkScoring.linearScore(50L, 100L))
        assertEquals(100, BenchmarkScoring.linearScore(100L, 100L))
        assertEquals(100, BenchmarkScoring.linearScore(500L, 100L))
    }

    @Test
    fun gradeBoundaries() {
        assertEquals("A", BenchmarkScoring.gradeFor(80))
        assertEquals("B", BenchmarkScoring.gradeFor(65))
        assertEquals("C", BenchmarkScoring.gradeFor(50))
        assertEquals("D", BenchmarkScoring.gradeFor(49))
    }

    @Test
    fun buildResultScoresRealMetricsAndNeverReportsGlobalRanking() {
        val raw = RawBenchmarkMetrics(
            cpuBytesPerSecond = BenchmarkScoring.CPU_REFERENCE_BYTES_PER_SECOND / 2,
            ramTotalBytes = 4L * 1024 * 1024 * 1024,
            ramAvailableBytes = 2L * 1024 * 1024 * 1024,
            storageTotalBytes = 64L * 1024 * 1024 * 1024,
            storageAvailableBytes = 20L * 1024 * 1024 * 1024,
            storageReadBytesPerSecond = BenchmarkScoring.STORAGE_REFERENCE_BYTES_PER_SECOND,
            storageWriteBytesPerSecond = BenchmarkScoring.STORAGE_REFERENCE_BYTES_PER_SECOND,
            measuredAtMillis = 1234L,
        )

        val result = BenchmarkScoring.buildResult(raw)

        assertEquals(50, result.cpuScore)
        assertEquals(50, result.ramScore)
        assertEquals(100, result.storageScore)
        assertEquals(67, result.overallScore)
        assertEquals("B", result.overallGrade)
        assertEquals(1234L, result.measuredAtMillis)
        assertEquals(BenchmarkScoring.UNAVAILABLE_NOTES, result.unavailableNotes)
        assertTrue(result.unavailableNotes.any { it.contains("TPS") })
        assertTrue(result.unavailableNotes.any { it.contains("Global rank") })
        assertTrue(result.recommendations.any { it.level == BenchmarkRecommendationLevel.SUCCESS })
    }

    @Test
    fun buildResultWarnsOnLowStorageAndLowRam() {
        val raw = RawBenchmarkMetrics(
            cpuBytesPerSecond = BenchmarkScoring.CPU_REFERENCE_BYTES_PER_SECOND,
            ramTotalBytes = 4L * 1024 * 1024 * 1024,
            ramAvailableBytes = 128L * 1024 * 1024,
            storageTotalBytes = 64L * 1024 * 1024 * 1024,
            storageAvailableBytes = 100L * 1024 * 1024,
            storageReadBytesPerSecond = 10L * 1024 * 1024,
            storageWriteBytesPerSecond = 10L * 1024 * 1024,
            measuredAtMillis = 99L,
        )

        val result = BenchmarkScoring.buildResult(raw)

        val warnings = result.recommendations.filter { it.level == BenchmarkRecommendationLevel.WARNING }
        assertEquals(2, warnings.size)
        assertTrue(warnings.any { it.text.contains("Low free storage") })
        assertTrue(warnings.any { it.text.contains("Low available RAM") })
        assertTrue(result.recommendations.any { it.text.contains("Storage throughput is low") })
    }

    @Test
    fun buildResultHandlesMissingRamAndStorageMeasurementsHonestly() {
        val raw = RawBenchmarkMetrics(
            cpuBytesPerSecond = BenchmarkScoring.CPU_REFERENCE_BYTES_PER_SECOND,
            ramTotalBytes = 0L,
            ramAvailableBytes = 0L,
            storageTotalBytes = 0L,
            storageAvailableBytes = 0L,
            storageReadBytesPerSecond = 0L,
            storageWriteBytesPerSecond = 0L,
            measuredAtMillis = 1L,
        )

        val result = BenchmarkScoring.buildResult(raw)

        assertEquals(100, result.cpuScore)
        assertNull(result.ramScore)
        assertNull(result.storageScore)
        assertEquals(100, result.overallScore)
        assertEquals("A", result.overallGrade)
    }

    @Test
    fun measurementsPerformRealWorkAndCleanUpTempFile() {
        val cpuBps = BenchmarkMeasurements.measureCpuHashBytesPerSecond(iterations = 8, bufferBytes = 4096)
        assertTrue(cpuBps > 0L)

        val dir = createTempDirectory("minehost-benchmark-test").toFile()
        try {
            val throughput = BenchmarkMeasurements.measureFileThroughput(dir, sizeBytes = 128 * 1024)
            assertTrue(throughput.readBytesPerSecond > 0L)
            assertTrue(throughput.writeBytesPerSecond > 0L)
            assertTrue(dir.listFiles().isNullOrEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun byteFormattingUsesReadableUnits() {
        assertEquals("512 B", formatByteSize(512))
        assertEquals("1.0 KiB", formatByteSize(1024))
        assertEquals("2 MiB", formatByteSize(2L * 1024 * 1024))
        assertEquals("1.5 GiB", formatByteSize((1.5 * 1024 * 1024 * 1024).toLong()))
        assertEquals("unavailable", formatByteSize(-1))
        assertEquals("2 MiB/s", formatByteRate(2L * 1024 * 1024))
    }
}
