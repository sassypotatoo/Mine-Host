package com.example.server.setup

import com.example.data.StartServerResult
import com.example.world.BedrockNbt
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.GZIPInputStream
import kotlin.math.ceil

/**
 * Pure support logic for Anvil MC's Chunky pre-generation (`F61`).
 *
 * Recovered from `anvil-decode/smali/com/armmc/app/ChunkyPregenService.smali` and
 * helpers (`u1/N`, `u1/O`, `g2/b`, `g2/c`, `Q3/b`, `Y1/y`):
 *  - marker `chunky_pregen_complete.txt` (content `done`)
 *  - spawn read from `<level-name>/level.dat` (gzipped Java big-endian NBT;
 *    `SpawnX` / `SpawnZ` in the root compound's `Data`; fallback `0, 0`)
 *  - default radius 500 blocks; total chunks `(ceil(radius / 16) * 2 + 1)^2`
 *  - Chunky 2.x console command sequence and progress line parser
 */
object ChunkyPregenSupport {
    const val MARKER_FILE = "chunky_pregen_complete.txt"
    const val MARKER_CONTENT = "done"
    const val DEFAULT_RADIUS = 500

    private val PROGRESS_REGEX = Regex(
        """Task\s+(running|finished)\s+for\s+(.+?)\.\s*Processed:\s*([\d,.]+)\s*chunks\s*\(\s*(\d+(?:[.,]\d+)?)\s*%\s*\)"""
    )
    private val ETA_REGEX = Regex("""ETA:\s*(\d+):(\d{2}):(\d{2})""")
    private val TOTAL_TIME_REGEX = Regex("""Total time:\s*(\d+):(\d{2}):(\d{2})""")
    private val RATE_REGEX = Regex("""Rate:\s*(\d+(?:[.,]\d+)?)\s*cps""")

    fun markerFile(serverDirectory: File): File = File(serverDirectory, MARKER_FILE)

    fun isPregenComplete(serverDirectory: File): Boolean = markerFile(serverDirectory).isFile

    fun writeMarker(serverDirectory: File): Boolean = runCatching {
        serverDirectory.mkdirs()
        markerFile(serverDirectory).writeText(MARKER_CONTENT)
    }.isSuccess

    /** MineHost gate: enabled profile, Java edition, marker absent. */
    fun shouldRunPregen(serverDirectory: File, pregenEnabled: Boolean?): Boolean =
        pregenEnabled == true && !isPregenComplete(serverDirectory)

    fun effectiveRadius(radius: Int?): Int =
        radius?.takeIf { it > 0 } ?: DEFAULT_RADIUS

    fun totalChunks(radius: Int): Int {
        val side = ceil(radius / 16.0).toInt() * 2 + 1
        return side * side
    }

    /** Reads `level-name` from `server.properties`, trimmed, falling back to `world`. */
    fun levelName(serverDirectory: File): String {
        val file = File(serverDirectory, "server.properties")
        if (!file.isFile) return "world"
        val props = Properties()
        runCatching { file.inputStream().use(props::load) }
        return props.getProperty("level-name")?.trim()?.takeIf { it.isNotEmpty() } ?: "world"
    }

    /**
     * Reads the Java world spawn point (`SpawnX`, `SpawnZ`) from `<level-name>/level.dat`.
     * Returns `(0, 0)` when the file is missing/unreadable or either coordinate is absent,
     * matching Anvil's parser behavior.
     */
    fun readSpawn(serverDirectory: File): Pair<Int, Int> {
        val levelDat = File(File(serverDirectory, levelName(serverDirectory)), "level.dat")
        if (!levelDat.isFile) return 0 to 0
        return runCatching {
            val bytes = GZIPInputStream(levelDat.inputStream()).use { input ->
                val output = ByteArrayOutputStream()
                input.copyTo(output)
                output.toByteArray()
            }
            val parsed = BedrockNbt.parse(bytes, 0, ByteOrder.BIG_ENDIAN)
            val root = BedrockNbt.compound(parsed)
            var spawnX: Int? = null
            var spawnZ: Int? = null
            fun walk(value: Any?) {
                when (value) {
                    is Map<*, *> -> {
                        for ((key, child) in value) {
                            val name = key as? String ?: continue
                            if (name == "SpawnX" && child is Number) spawnX = child.toInt()
                            if (name == "SpawnZ" && child is Number) spawnZ = child.toInt()
                            walk(child)
                        }
                    }
                    is Iterable<*> -> value.forEach(::walk)
                    is Array<*> -> value.forEach(::walk)
                }
            }
            walk(root)
            val x = spawnX
            val z = spawnZ
            if (x != null && z != null) x to z else 0 to 0
        }.getOrDefault(0 to 0)
    }

    fun parseProgressLine(line: String): ChunkyProgress? {
        if (!line.contains("Processed:")) return null
        val match = PROGRESS_REGEX.find(line) ?: return null
        val status = match.groupValues[1]
        val taskName = match.groupValues[2]
        val chunks = match.groupValues[3].replace(",", "").substringBefore('.').toIntOrNull() ?: return null
        val percent = match.groupValues[4].replace(',', '.').toFloatOrNull()?.coerceIn(0f, 100f) ?: return null
        val eta = ETA_REGEX.find(line)?.let { parseHms(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
        val totalTime = TOTAL_TIME_REGEX.find(line)?.let {
            parseHms(it.groupValues[1], it.groupValues[2], it.groupValues[3])
        }
        val rate = RATE_REGEX.find(line)?.groupValues?.get(1)?.replace(',', '.')?.toFloatOrNull()
        return ChunkyProgress(
            taskName = taskName,
            finished = status.equals("finished", ignoreCase = true),
            processedChunks = chunks,
            percent = percent,
            etaMillis = eta,
            totalTimeMillis = totalTime,
            rateCps = rate,
        )
    }

    fun parseHms(hours: String, minutes: String, seconds: String): Long? {
        val h = hours.toLongOrNull() ?: return null
        val m = minutes.toLongOrNull() ?: return null
        val s = seconds.toLongOrNull() ?: return null
        return ((h * 60 + m) * 60 + s) * 1000L
    }
}

data class ChunkyProgress(
    val taskName: String,
    val finished: Boolean,
    val processedChunks: Int,
    val percent: Float,
    val etaMillis: Long?,
    val totalTimeMillis: Long?,
    val rateCps: Float?,
) {
    /** `%1$d%% done · %2$s left` body for notifications / console. */
    fun remainingText(): String = formatDuration(etaMillis)

    companion object {
        fun formatDuration(millis: Long?): String {
            if (millis == null || millis < 0) return ""
            val totalSeconds = millis / 1000
            val hours = totalSeconds / 3600
            val minutes = (totalSeconds % 3600) / 60
            val seconds = totalSeconds % 60
            return if (hours > 0) {
                "%d:%02d:%02d".format(hours, minutes, seconds)
            } else {
                "%d:%02d".format(minutes, seconds)
            }
        }
    }
}

sealed interface ChunkyPregenResult {
    data object Success : ChunkyPregenResult
    data object Skipped : ChunkyPregenResult
    data object Cancelled : ChunkyPregenResult
    data class Failed(val message: String) : ChunkyPregenResult
}

/**
 * MineHost port of `ChunkyPregenService`'s coroutine flow:
 * start and wait for ready, settle, `save-all`, read spawn, run Chunky commands,
 * parse progress lines, enforce the 90s no-output watchdog and 180min cap, then
 * stop and write the completion marker.
 *
 * Documented deviation from Anvil: Anvil's cancel broadcast sends `chunky cancel`
 * and then flows into its completion path (writing the marker and broadcasting DONE
 * even though pre-generation was cancelled). MineHost instead stops the server,
 * writes no marker, and reports [ChunkyPregenResult.Cancelled], so a cancelled
 * pre-generation is not recorded as complete.
 */
class ChunkyPregenOrchestrator(
    private val controller: ServerSetupController,
    private val timing: SetupTiming = SetupTiming(),
    private val delayFn: suspend (Long) -> Unit = defaultSetupDelay,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val postReadySettleMs: Long = 3_000L,
    private val saveAllDelayMs: Long = 5_000L,
    private val commandStepDelayMs: Long = 500L,
    private val completionDelayMs: Long = 5_000L,
    private val noOutputTimeoutMs: Long = 90_000L,
    private val hardCapMs: Long = 180 * 60_000L,
) {
    private val cancelRequested = AtomicBoolean(false)

    /** Requests cancellation; the running [run] stops the server without writing the marker. */
    fun requestCancel() {
        cancelRequested.set(true)
    }

    suspend fun run(
        serverId: String,
        serverDirectory: File,
        radius: Int?,
        memoryMb: Int,
        onStatus: (String) -> Unit = {},
        onProgress: (Int, String) -> Unit = { _, _ -> },
        log: (String) -> Unit = {},
    ): ChunkyPregenResult {
        val latestProgress = AtomicReference<ChunkyProgress?>(null)
        val hasOutput = AtomicBoolean(false)
        val finishedLatch = AtomicBoolean(false)

        val logs = SetupLogCapture(controller, serverId) { line ->
            val progress = ChunkyPregenSupport.parseProgressLine(line)
            if (progress != null) {
                hasOutput.set(true)
                latestProgress.set(progress)
                if (progress.finished) finishedLatch.set(true)
            }
        }

        val emitStatus = { message: String ->
            onStatus(message)
            log(message)
        }

        logs.start()
        try {
            emitStatus("Starting the server…")
            val startResult = controller.startServer(serverId, memoryMb)
            if (startResult !is StartServerResult.Started) {
                val reason = when (startResult) {
                    is StartServerResult.ValidationFailed -> startResult.reason
                    is StartServerResult.OperationBlocked -> startResult.reason
                    is StartServerResult.Failed -> startResult.reason
                    StartServerResult.Started -> ""
                }
                log("Pre-generation start rejected: $reason")
                awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
                return ChunkyPregenResult.Failed("The world could not be pre-generated.")
            }

            when (awaitServerReady(controller, serverId, logs, timing, delayFn, nowMs)) {
                ServerReadyOutcome.Ready -> Unit
                ServerReadyOutcome.StartupFailed -> {
                    log("Server startup failed during pre-generation")
                    awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
                    return ChunkyPregenResult.Failed(
                        "The server didn't start during pre-generation. Check the Logs tab."
                    )
                }
                ServerReadyOutcome.TimedOut -> {
                    log("Server ready timeout during pre-generation")
                    controller.stopServer(serverId)
                    awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
                    return ChunkyPregenResult.Failed("Setup timed out. Check server logs and try again.")
                }
            }

            if (cancelRequested.get()) {
                stopWithoutMarker(serverId)
                onStatus("Pre-generation cancelled")
                return ChunkyPregenResult.Cancelled
            }

            emitStatus("Getting ready to pre-generate…")
            awaitDelay(delayFn, postReadySettleMs)

            if (controller.sendCommand(serverId, "save-all")) {
                log("Requested server save before reading spawn")
            } else {
                log("Could not send save-all; continuing with pre-generation")
            }
            awaitDelay(delayFn, saveAllDelayMs)

            val (spawnX, spawnZ) = ChunkyPregenSupport.readSpawn(serverDirectory)
            val effectiveRadius = ChunkyPregenSupport.effectiveRadius(radius)
            log("Pre-generating around ($spawnX, $spawnZ) with radius $effectiveRadius")

            suspend fun sendStep(command: String) {
                val sent = controller.sendCommand(serverId, command)
                if (!sent) log("Could not send command: $command")
                awaitDelay(delayFn, commandStepDelayMs)
            }

            sendStep("chunky shape circle")
            sendStep("chunky center $spawnX $spawnZ")
            sendStep("chunky radius $effectiveRadius")
            sendStep("chunky start")

            if (cancelRequested.get()) {
                cancelRunning(serverId, onStatus, log)
                return ChunkyPregenResult.Cancelled
            }

            val monitorStart = nowMs()
            val deadline = monitorStart + hardCapMs
            var lastPercent = -1

            while (true) {
                if (cancelRequested.get()) {
                    cancelRunning(serverId, onStatus, log)
                    return ChunkyPregenResult.Cancelled
                }
                val progress = latestProgress.get()
                if (progress != null) {
                    val percentInt = progress.percent.toInt().coerceIn(0, 100)
                    if (percentInt != lastPercent || progress.finished) {
                        lastPercent = percentInt
                        onProgress(percentInt, progress.remainingText())
                    }
                    if (finishedLatch.get() || progress.finished) break
                }
                val now = nowMs()
                if (!hasOutput.get() && now - monitorStart >= noOutputTimeoutMs) {
                    val msg = "Chunky produced no output within ${noOutputTimeoutMs}ms"
                    log(msg)
                    controller.emitConsoleLine(serverId, msg)
                    emitStatus("No Chunky output — skipping pre-generation")
                    controller.stopServer(serverId)
                    awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
                    ChunkyPregenSupport.writeMarker(serverDirectory)
                    return ChunkyPregenResult.Skipped
                }
                if (now >= deadline) {
                    val msg = "Pre-generation hit the ${hardCapMs / 60_000}min cap — stopping"
                    log(msg)
                    controller.emitConsoleLine(serverId, msg)
                    break
                }
                delayFn(timing.pollIntervalMs)
            }

            // Completion path (also used after the hard cap, matching Anvil).
            val finalProgress = latestProgress.get()
            val finalRemaining = if (finalProgress != null && !finalProgress.finished) {
                finalProgress.remainingText()
            } else {
                ""
            }
            onProgress(100, finalRemaining)
            log("Pre-generation finished; finalizing world")
            awaitDelay(delayFn, completionDelayMs)
            controller.stopServer(serverId)
            awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
            ChunkyPregenSupport.writeMarker(serverDirectory)
            emitStatus("Pre-generation complete")
            return ChunkyPregenResult.Success
        } catch (error: Exception) {
            log("Pre-generation failed: ${error.message}")
            controller.stopServer(serverId)
            awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
            return ChunkyPregenResult.Failed("The world could not be pre-generated.")
        } finally {
            logs.stop()
        }
    }

    private suspend fun cancelRunning(
        serverId: String,
        onStatus: (String) -> Unit,
        log: (String) -> Unit,
    ) {
        log("Cancelling pre-generation")
        if (!controller.sendCommand(serverId, "chunky cancel")) {
            log("Could not send chunky cancel")
        }
        controller.stopServer(serverId)
        awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
        onStatus("Pre-generation cancelled")
    }

    private suspend fun stopWithoutMarker(serverId: String) {
        controller.stopServer(serverId)
        awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
    }
}
