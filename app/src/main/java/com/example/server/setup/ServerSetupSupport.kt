package com.example.server.setup

import com.example.data.StartServerResult
import com.example.server.ServerManager
import com.example.server.ServerStatus
import com.example.server.canStart
import com.example.server.isBlocking
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.delay

/**
 * Narrow port over [ServerManager] used by the Anvil-derived startup setup flows
 * (BentoBox setup and Chunky pre-generation). Keeping this surface small lets the
 * orchestration be unit-tested without a live engine.
 *
 * Recovered from `anvil-decode/smali/com/armmc/app/BentoBoxSetupService.smali`,
 * `anvil-decode/smali/com/armmc/app/ChunkyPregenService.smali` and their
 * `JarServerService` / broadcast receivers. Anvil used background Service intents
 * and local broadcasts; MineHost drives the same behavior in-process through the
 * existing [ServerManager] APIs.
 */
interface ServerSetupController {
    suspend fun startServer(serverId: String, memoryMb: Int): StartServerResult
    fun stopServer(serverId: String)
    fun getStatus(serverId: String): ServerStatus
    fun sendCommand(serverId: String, command: String): Boolean
    fun addLogListener(listener: (String, String, String) -> Unit)
    fun removeLogListener(listener: (String, String, String) -> Unit)
    fun emitConsoleLine(serverId: String, line: String)
}

class ServerManagerSetupController(
    private val serverManager: ServerManager,
) : ServerSetupController {
    override suspend fun startServer(serverId: String, memoryMb: Int): StartServerResult =
        serverManager.startServer(serverId, memoryMb)

    override fun stopServer(serverId: String) = serverManager.stopServer(serverId)

    override fun getStatus(serverId: String): ServerStatus = serverManager.getStatus(serverId)

    override fun sendCommand(serverId: String, command: String): Boolean =
        serverManager.sendCommandResult(serverId, command)

    override fun addLogListener(listener: (String, String, String) -> Unit) {
        serverManager.addLogListener(listener)
    }

    override fun removeLogListener(listener: (String, String, String) -> Unit) {
        serverManager.removeLogListener(listener)
    }

    override fun emitConsoleLine(serverId: String, line: String) {
        serverManager.emitConsoleLine(serverId, line)
    }
}

data class SetupTiming(
    /** Anvil waits 8 minutes for the server's "Done" ready line. */
    val readyTimeoutMs: Long = 8 * 60_000L,
    /** Anvil waits 4 minutes for the server to stop between setup phases. */
    val stopTimeoutMs: Long = 4 * 60_000L,
    val pollIntervalMs: Long = 500L,
)

sealed interface ServerReadyOutcome {
    data object Ready : ServerReadyOutcome
    data object StartupFailed : ServerReadyOutcome
    data object TimedOut : ServerReadyOutcome
}

/** Captures live engine log lines for one server while a setup flow runs. */
internal class SetupLogCapture(
    private val controller: ServerSetupController,
    private val serverId: String,
    private val observe: ((String) -> Unit)? = null,
) {
    private val lines = CopyOnWriteArrayList<String>()
    private val listener: (String, String, String) -> Unit = { id, _, line ->
        if (id == serverId) {
            lines += line
            observe?.invoke(line)
        }
    }

    fun start() = controller.addLogListener(listener)

    fun stop() = controller.removeLogListener(listener)

    fun anyLine(predicate: (String) -> Boolean): Boolean = lines.any(predicate)

    fun clear() = lines.clear()
}

internal suspend fun awaitServerReady(
    controller: ServerSetupController,
    serverId: String,
    logs: SetupLogCapture,
    timing: SetupTiming,
    delayFn: suspend (Long) -> Unit,
    nowMs: () -> Long,
): ServerReadyOutcome {
    val deadline = nowMs() + timing.readyTimeoutMs
    var sawActiveState = false
    while (true) {
        val status = controller.getStatus(serverId)
        if (status == ServerStatus.ONLINE ||
            logs.anyLine { line ->
                line.contains("Done (") || line.contains("PowerNukkitX started successfully")
            }
        ) {
            return ServerReadyOutcome.Ready
        }
        if (status == ServerStatus.CRASHED ||
            status == ServerStatus.FAILED ||
            status == ServerStatus.WORLD_LOAD_FAILED ||
            status == ServerStatus.PORT_MISMATCH ||
            status == ServerStatus.PROTOCOL_MISMATCH
        ) {
            return ServerReadyOutcome.StartupFailed
        }
        if (status.isBlocking()) {
            sawActiveState = true
        }
        if (status.canStart() && sawActiveState) {
            return ServerReadyOutcome.StartupFailed
        }
        if (nowMs() >= deadline) return ServerReadyOutcome.TimedOut
        delayFn(timing.pollIntervalMs)
    }
}

internal suspend fun awaitServerStopped(
    controller: ServerSetupController,
    serverId: String,
    timing: SetupTiming,
    delayFn: suspend (Long) -> Unit,
    nowMs: () -> Long,
): Boolean {
    val deadline = nowMs() + timing.stopTimeoutMs
    while (true) {
        if (controller.getStatus(serverId).canStart()) return true
        if (nowMs() >= deadline) return false
        delayFn(timing.pollIntervalMs)
    }
}

internal suspend fun awaitDelay(delayFn: suspend (Long) -> Unit, millis: Long) {
    if (millis > 0L) delayFn(millis)
}

/** Default real-time delay used by production callers. */
internal val defaultSetupDelay: suspend (Long) -> Unit = { millis -> delay(millis) }
