package com.example.performance

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import java.io.File
import java.io.FileOutputStream
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.roundToInt

/** Raw device measurements collected locally. No values are fabricated or fetched remotely. */
data class RawBenchmarkMetrics(
    val cpuBytesPerSecond: Long,
    val ramTotalBytes: Long,
    val ramAvailableBytes: Long,
    val storageTotalBytes: Long,
    val storageAvailableBytes: Long,
    val storageReadBytesPerSecond: Long,
    val storageWriteBytesPerSecond: Long,
    val measuredAtMillis: Long,
)

enum class BenchmarkRecommendationLevel { INFO, WARNING, SUCCESS }

data class BenchmarkRecommendation(
    val text: String,
    val level: BenchmarkRecommendationLevel,
)

data class LocalBenchmarkResult(
    val cpuBytesPerSecond: Long,
    val cpuScore: Int,
    val ramTotalBytes: Long,
    val ramAvailableBytes: Long,
    val ramScore: Int?,
    val storageTotalBytes: Long,
    val storageAvailableBytes: Long,
    val storageReadBytesPerSecond: Long,
    val storageWriteBytesPerSecond: Long,
    val storageScore: Int?,
    val overallScore: Int,
    val overallGrade: String,
    val measuredAtMillis: Long,
    val unavailableNotes: List<String>,
    val recommendations: List<BenchmarkRecommendation>,
)

/**
 * Pure scoring rules for the local device benchmark.
 *
 * Scores are local indices relative to fixed reference thresholds documented below,
 * not a cross-device ranking or percentile. TPS, world generation and global rank
 * cannot be measured locally without running a server or contacting the excluded backend.
 */
object BenchmarkScoring {
    const val CPU_REFERENCE_BYTES_PER_SECOND = 50L * 1024 * 1024
    const val STORAGE_REFERENCE_BYTES_PER_SECOND = 100L * 1024 * 1024
    const val RAM_REFERENCE_AVAILABLE_BYTES = 4L * 1024 * 1024 * 1024
    const val LOW_STORAGE_THRESHOLD_BYTES = 512L * 1024 * 1024
    const val LOW_RAM_THRESHOLD_BYTES = 512L * 1024 * 1024
    const val COMFORTABLE_RAM_THRESHOLD_BYTES = 2L * 1024 * 1024 * 1024

    val UNAVAILABLE_NOTES = listOf(
        "TPS: requires a running Minecraft server and is not measured here.",
        "World generation: requires a running Minecraft server and is not measured here.",
        "Global rank and 'faster than' percentile: unavailable because they require an online comparison service.",
    )

    fun linearScore(value: Long, reference: Long): Int {
        if (value <= 0L || reference <= 0L) return 0
        return ((value.toDouble() / reference.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }

    fun gradeFor(score: Int): String = when {
        score >= 80 -> "A"
        score >= 65 -> "B"
        score >= 50 -> "C"
        else -> "D"
    }

    fun buildResult(raw: RawBenchmarkMetrics): LocalBenchmarkResult {
        val cpuScore = linearScore(raw.cpuBytesPerSecond, CPU_REFERENCE_BYTES_PER_SECOND)
        val ramScore = if (raw.ramTotalBytes > 0L) {
            linearScore(raw.ramAvailableBytes, RAM_REFERENCE_AVAILABLE_BYTES)
        } else {
            null
        }
        val storageScore = if (raw.storageReadBytesPerSecond <= 0L && raw.storageWriteBytesPerSecond <= 0L) {
            null
        } else {
            val readScore = linearScore(raw.storageReadBytesPerSecond, STORAGE_REFERENCE_BYTES_PER_SECOND)
            val writeScore = linearScore(raw.storageWriteBytesPerSecond, STORAGE_REFERENCE_BYTES_PER_SECOND)
            (readScore + writeScore) / 2
        }

        val measuredScores = listOfNotNull(cpuScore, ramScore, storageScore)
        val overallScore = if (measuredScores.isEmpty()) 0 else {
            (measuredScores.sum().toDouble() / measuredScores.size).roundToInt()
        }

        val recommendations = buildList {
            if (raw.storageAvailableBytes in 0 until LOW_STORAGE_THRESHOLD_BYTES) {
                add(
                    BenchmarkRecommendation(
                        text = "Low free storage: only ${formatByteSize(raw.storageAvailableBytes)} available. " +
                            "Free space before creating worlds or backups.",
                        level = BenchmarkRecommendationLevel.WARNING,
                    )
                )
            }
            if (raw.ramTotalBytes > 0L && raw.ramAvailableBytes in 0 until LOW_RAM_THRESHOLD_BYTES) {
                add(
                    BenchmarkRecommendation(
                        text = "Low available RAM: ${formatByteSize(raw.ramAvailableBytes)} free. " +
                            "Close other apps before starting a server.",
                        level = BenchmarkRecommendationLevel.WARNING,
                    )
                )
            } else if (raw.ramTotalBytes > 0L && raw.ramAvailableBytes in LOW_RAM_THRESHOLD_BYTES until COMFORTABLE_RAM_THRESHOLD_BYTES) {
                add(
                    BenchmarkRecommendation(
                        text = "Moderate free RAM (${formatByteSize(raw.ramAvailableBytes)}). " +
                            "Close background apps to give the server more headroom.",
                        level = BenchmarkRecommendationLevel.INFO,
                    )
                )
            }
            if (raw.storageReadBytesPerSecond > 0L && raw.storageWriteBytesPerSecond > 0L &&
                storageScore != null && storageScore < 50
            ) {
                add(
                    BenchmarkRecommendation(
                        text = "Storage throughput is low for this reference scale. " +
                            "World saves and backups may be slower.",
                        level = BenchmarkRecommendationLevel.INFO,
                    )
                )
            }
            if (isEmpty()) {
                add(
                    BenchmarkRecommendation(
                        text = "Local hardware measurements completed. TPS and world generation require a running server.",
                        level = BenchmarkRecommendationLevel.SUCCESS,
                    )
                )
            }
        }

        return LocalBenchmarkResult(
            cpuBytesPerSecond = raw.cpuBytesPerSecond,
            cpuScore = cpuScore,
            ramTotalBytes = raw.ramTotalBytes,
            ramAvailableBytes = raw.ramAvailableBytes,
            ramScore = ramScore,
            storageTotalBytes = raw.storageTotalBytes,
            storageAvailableBytes = raw.storageAvailableBytes,
            storageReadBytesPerSecond = raw.storageReadBytesPerSecond,
            storageWriteBytesPerSecond = raw.storageWriteBytesPerSecond,
            storageScore = storageScore,
            overallScore = overallScore,
            overallGrade = gradeFor(overallScore),
            measuredAtMillis = raw.measuredAtMillis,
            unavailableNotes = UNAVAILABLE_NOTES,
            recommendations = recommendations,
        )
    }
}

/** JVM-testable measurement routines. All values come from real work performed on this device. */
object BenchmarkMeasurements {
    data class FileThroughput(
        val readBytesPerSecond: Long,
        val writeBytesPerSecond: Long,
    )

    fun measureCpuHashBytesPerSecond(
        iterations: Int = 2048,
        bufferBytes: Int = 16 * 1024,
    ): Long {
        if (iterations <= 0 || bufferBytes <= 0) return 0L
        val buffer = ByteArray(bufferBytes) { index -> (index * 31 + 17).toByte() }
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(buffer)
        digest.digest()
        val startNs = System.nanoTime()
        repeat(iterations) {
            digest.update(buffer)
            digest.digest()
        }
        val elapsedNs = System.nanoTime() - startNs
        if (elapsedNs <= 0L) return 0L
        val totalBytes = iterations.toLong() * bufferBytes.toLong()
        return (totalBytes * 1_000_000_000L) / elapsedNs
    }

    fun measureFileThroughput(
        directory: File,
        sizeBytes: Int = 2 * 1024 * 1024,
    ): FileThroughput {
        if (sizeBytes <= 0) return FileThroughput(0L, 0L)
        directory.mkdirs()
        val file = File(directory, "minehost-benchmark-${System.nanoTime()}.tmp")
        val chunk = ByteArray(64 * 1024) { 0x5A }
        try {
            val writeStartNs = System.nanoTime()
            FileOutputStream(file).use { output ->
                var remaining = sizeBytes
                while (remaining > 0) {
                    val length = minOf(chunk.size, remaining)
                    output.write(chunk, 0, length)
                    remaining -= length
                }
                output.flush()
                output.fd.sync()
            }
            val writeElapsedNs = System.nanoTime() - writeStartNs

            val readBuffer = ByteArray(64 * 1024)
            val readStartNs = System.nanoTime()
            var totalRead = 0L
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(readBuffer)
                    if (read <= 0) break
                    totalRead += read
                }
            }
            val readElapsedNs = System.nanoTime() - readStartNs

            val writeBps = if (writeElapsedNs > 0L) {
                (sizeBytes.toLong() * 1_000_000_000L) / writeElapsedNs
            } else {
                0L
            }
            val readBps = if (readElapsedNs > 0L && totalRead > 0L) {
                (totalRead * 1_000_000_000L) / readElapsedNs
            } else {
                0L
            }
            return FileThroughput(readBytesPerSecond = readBps, writeBytesPerSecond = writeBps)
        } finally {
            file.delete()
        }
    }
}

class LocalBenchmark(private val context: Context) {
    fun run(): LocalBenchmarkResult {
        val measuredAt = System.currentTimeMillis()
        val cpuBytesPerSecond = BenchmarkMeasurements.measureCpuHashBytesPerSecond()

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        if (activityManager != null) {
            activityManager.getMemoryInfo(memoryInfo)
        }

        val storageRoot = context.filesDir
        val statFs = StatFs(storageRoot.absolutePath)
        val storageTotalBytes = statFs.totalBytes
        val storageAvailableBytes = statFs.availableBytes

        val cacheDir = File(context.cacheDir, "minehost-benchmark")
        val throughput = BenchmarkMeasurements.measureFileThroughput(cacheDir)

        val raw = RawBenchmarkMetrics(
            cpuBytesPerSecond = cpuBytesPerSecond,
            ramTotalBytes = memoryInfo.totalMem,
            ramAvailableBytes = memoryInfo.availMem,
            storageTotalBytes = storageTotalBytes,
            storageAvailableBytes = storageAvailableBytes,
            storageReadBytesPerSecond = throughput.readBytesPerSecond,
            storageWriteBytesPerSecond = throughput.writeBytesPerSecond,
            measuredAtMillis = measuredAt,
        )
        return BenchmarkScoring.buildResult(raw)
    }
}

fun formatByteSize(bytes: Long): String {
    if (bytes < 0L) return "unavailable"
    val gib = 1024.0 * 1024.0 * 1024.0
    val mib = 1024.0 * 1024.0
    val kib = 1024.0
    return when {
        bytes >= gib -> String.format(Locale.US, "%.1f GiB", bytes / gib)
        bytes >= mib -> String.format(Locale.US, "%.0f MiB", bytes / mib)
        bytes >= kib -> String.format(Locale.US, "%.1f KiB", bytes / kib)
        else -> "$bytes B"
    }
}

fun formatByteRate(bytesPerSecond: Long): String = "${formatByteSize(bytesPerSecond)}/s"
