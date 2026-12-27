package com.example.ui.screens.tools

import com.example.performance.LocalBenchmarkResult
import com.example.performance.formatByteRate
import com.example.performance.formatByteSize

/** Tier ladder recovered from Anvil's BenchmarkResultFragment (S/A/B/C/D with fixed badge colours). */
enum class BenchmarkTier(
    val letter: String,
    val argb: Long,
    val description: String,
) {
    S("S", 0xFFF2C94C, "Top of the ladder, a beast of a host."),
    A("A", 0xFF34C759, "Excellent host, runs servers with ease."),
    B("B", 0xFF4F9DF0, "Won't win benchmarks, won't make friends rage-quit."),
    C("C", 0xFFF0A53E, "Gets the job done for small servers."),
    D("D", 0xFFEF6F6F, "Best for testing, keep it small."),
}

data class BenchmarkBreakdownRow(
    val title: String,
    val score: Int?,
    val scoreText: String,
    val chipLabel: String?,
    val chipGood: Boolean,
    val detail: String,
)

/**
 * Pure presentation helpers for the recovered Anvil benchmark intro/progress/result screens.
 *
 * All displayed values come from [LocalBenchmarkResult]. Tier, chip bands and the ladder are
 * derived from local scores because Anvil's HostBenchmark backend (global rank, percentile,
 * Minecraft simulation, TPS) is intentionally not used.
 */
object BenchmarkPresentation {
    const val TITLE = "Benchmark"
    const val INTRO_TITLE = "Run a benchmark"
    const val INTRO_SUBTITLE = "Measure this phone's hosting power locally"
    const val INTRO_DESC = "Run a real local workload on this device: CPU hashing throughput, available memory and storage speed. Scores compare against fixed local reference thresholds — nothing is uploaded."
    const val INTRO_CREDIT = "Local measurements only. No HostBenchmark server, global leaderboard or Minecraft simulation is used."
    const val INTRO_MEASURE_LABEL = "WHAT WE MEASURE"
    const val INTRO_NOTE = "Takes a few seconds. CPU, RAM and storage are measured on-device. World generation and Server TPS are not measured."
    const val INTRO_START = "Run benchmark"
    const val RUNNING_TITLE = "Benchmarking…"
    const val RUNNING_SUBTITLE = "This takes a few seconds. Please keep the app open."
    const val RUNNING_TASK = "Measuring CPU, RAM and storage"
    const val RUNNING_EXPLAIN = "A real local SHA-256 hashing loop and cache file read/write test are running now."
    const val RUNNING_INFO = "Scores are calculated at the end, not live."
    const val CANCEL = "Cancel benchmark"
    const val DONE = "Done"
    const val RUN_AGAIN = "Run again"
    const val ERROR_TITLE = "Benchmark failed"
    const val PRIVATE_BANNER = "This benchmark runs entirely on this device. Your result stays private and is not compared with other phones or submitted to a leaderboard."
    const val LOCAL_SCORE_LABEL = "LOCAL SCORE"
    const val LOCAL_SCORE_OF = "out of 100"
    const val YOUR_DEVICE = "your device"
    const val LOCAL_GRADE_LABEL = "LOCAL GRADE"
    const val SCORE_BREAKDOWN = "SCORE BREAKDOWN"
    const val YOU_LANDED_IN = "YOU LANDED IN"
    const val THE_LADDER = "THE LADDER"
    const val YOU_CHIP = "YOU"
    const val NOT_MEASURED = "NOT MEASURED"
    const val OBSERVATIONS = "OBSERVATIONS"

    const val MEASURE_CPU_TITLE = "Processor"
    const val MEASURE_CPU_DESC = "SHA-256 hashing throughput"
    const val MEASURE_STORAGE_TITLE = "Storage"
    const val MEASURE_STORAGE_DESC = "Cache write and read speed"
    const val MEASURE_WORLD_TITLE = "World generation"
    const val MEASURE_WORLD_DESC = "Not measured: requires a running Minecraft server"
    const val MEASURE_TPS_TITLE = "Server TPS"
    const val MEASURE_TPS_DESC = "Not measured: requires a running Minecraft server"

    fun scoreBand(score: Int?): String? = when {
        score == null -> null
        score >= 85 -> "Very fast"
        score >= 70 -> "Smooth"
        score >= 50 -> "Average"
        score >= 30 -> "Slow"
        else -> "Sluggish"
    }

    fun isGoodBand(score: Int?): Boolean = score != null && score >= 50

    fun tierFor(score: Int): BenchmarkTier = when {
        score >= 90 -> BenchmarkTier.S
        score >= 75 -> BenchmarkTier.A
        score >= 60 -> BenchmarkTier.B
        score >= 45 -> BenchmarkTier.C
        else -> BenchmarkTier.D
    }

    fun tierName(tier: BenchmarkTier): String = "${tier.letter} Tier"

    fun ladder(): List<BenchmarkTier> = BenchmarkTier.entries.toList()

    fun clampScore(score: Int): Int = score.coerceIn(0, 100)

    fun breakdown(result: LocalBenchmarkResult): List<BenchmarkBreakdownRow> = listOf(
        BenchmarkBreakdownRow(
            title = "CPU",
            score = result.cpuScore,
            scoreText = result.cpuScore.toString(),
            chipLabel = scoreBand(result.cpuScore),
            chipGood = isGoodBand(result.cpuScore),
            detail = "${formatByteRate(result.cpuBytesPerSecond)} SHA-256",
        ),
        BenchmarkBreakdownRow(
            title = "RAM",
            score = result.ramScore,
            scoreText = result.ramScore?.toString() ?: "—",
            chipLabel = scoreBand(result.ramScore),
            chipGood = isGoodBand(result.ramScore),
            detail = "${formatByteSize(result.ramAvailableBytes)} free of ${formatByteSize(result.ramTotalBytes)}",
        ),
        BenchmarkBreakdownRow(
            title = "Storage I/O",
            score = result.storageScore,
            scoreText = result.storageScore?.toString() ?: "—",
            chipLabel = scoreBand(result.storageScore),
            chipGood = isGoodBand(result.storageScore),
            detail = "R ${formatByteRate(result.storageReadBytesPerSecond)} · W ${formatByteRate(result.storageWriteBytesPerSecond)} · ${formatByteSize(result.storageAvailableBytes)} free",
        ),
    )

    fun deviceLabel(model: String?): String = model?.takeIf { it.isNotBlank() } ?: "Android device"

    fun errorMessage(message: String?): String = message?.takeIf { it.isNotBlank() } ?: "Local benchmark failed"
}
