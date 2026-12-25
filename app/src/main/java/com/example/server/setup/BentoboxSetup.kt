package com.example.server.setup

import com.example.data.StartServerResult
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure support logic for Anvil MC's BentoBox gamemode setup (`F60`).
 *
 * Recovered from `anvil-decode/smali/com/armmc/app/BentoBoxSetupService.smali`:
 *  - gamemode → BentoBox addon folder map (`BSkyBlock`, `AOneBlock`, `AcidIsland`, `CaveBlock`)
 *  - gamemode → BentoBox addon config key map (`create-island-on-first-login` /
 *    `create-cave-on-first-login`)
 *  - moving the addon JAR from `plugins/` into `plugins/BentoBox/addons/`
 *  - enabling the config key under the addon's `config.yml`
 *
 * Marker and config paths are relative to the server directory, matching Anvil's
 * `serverPath` extras.
 */
object BentoboxSetupSupport {
    const val MARKER_FILE = "bentobox_setup_complete.txt"
    const val MARKER_CONTENT = "done"

    val ADDON_BY_GAMEMODE: Map<String, String> = mapOf(
        "bskyblock" to "BSkyBlock",
        "aoneblock" to "AOneBlock",
        "acidisland" to "AcidIsland",
        "caveblock" to "CaveBlock",
    )

    val CONFIG_KEY_BY_GAMEMODE: Map<String, String> = mapOf(
        "bskyblock" to "create-island-on-first-login",
        "aoneblock" to "create-island-on-first-login",
        "acidisland" to "create-island-on-first-login",
        "caveblock" to "create-cave-on-first-login",
    )

    private fun normalize(gamemodeType: String): String = gamemodeType.trim().lowercase()

    fun addonFolderFor(gamemodeType: String): String? = ADDON_BY_GAMEMODE[normalize(gamemodeType)]

    fun configKeyFor(gamemodeType: String): String? = CONFIG_KEY_BY_GAMEMODE[normalize(gamemodeType)]

    fun markerFile(serverDirectory: File): File = File(serverDirectory, MARKER_FILE)

    fun isSetupComplete(serverDirectory: File): Boolean = markerFile(serverDirectory).isFile

    fun writeMarker(serverDirectory: File): Boolean = runCatching {
        serverDirectory.mkdirs()
        markerFile(serverDirectory).writeText(MARKER_CONTENT)
    }.isSuccess

    /**
     * Anvil's `f()` first pass: a `.jar` directly inside `plugins/` whose name contains
     * the raw gamemode type (case-insensitive); second pass falls back to the mapped
     * BentoBox addon folder name.
     */
    fun locatePendingAddonJar(serverDirectory: File, gamemodeType: String): File? {
        val plugins = File(serverDirectory, "plugins")
        if (!plugins.isDirectory) return null
        val files = plugins.listFiles()?.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }.orEmpty()
        files.firstOrNull { it.name.contains(gamemodeType.trim(), ignoreCase = true) }?.let { return it }
        val mapped = addonFolderFor(gamemodeType) ?: gamemodeType
        return files.firstOrNull { it.name.contains(mapped, ignoreCase = true) }
    }

    /**
     * True when a BentoBox addon JAR for this gamemode is already installed under
     * `plugins/BentoBox/addons/` (for example after a partially completed setup).
     */
    fun hasInstalledAddonJar(serverDirectory: File, gamemodeType: String): Boolean {
        val addons = File(serverDirectory, "plugins/BentoBox/addons")
        if (!addons.isDirectory) return false
        val names = listOfNotNull(gamemodeType.trim().takeIf { it.isNotEmpty() }, addonFolderFor(gamemodeType))
            .distinct()
        return addons.listFiles().orEmpty().any { file ->
            file.isFile && file.name.endsWith(".jar", ignoreCase = true) &&
                names.any { marker -> file.name.contains(marker, ignoreCase = true) }
        }
    }

    /**
     * MineHost adaptation guard: Anvil triggers setup for any profile with a non-null
     * gamemodeType, even when no BentoBox addon is installed. Requiring evidence of an
     * addon JAR avoids pointless double start/stop cycles on ordinary servers while still
     * covering the normal first-run (JAR in `plugins/`) and retry (JAR already moved).
     */
    fun shouldRunSetup(serverDirectory: File, gamemodeType: String): Boolean {
        if (addonFolderFor(gamemodeType) == null) return false
        if (isSetupComplete(serverDirectory)) return false
        return locatePendingAddonJar(serverDirectory, gamemodeType) != null ||
            hasInstalledAddonJar(serverDirectory, gamemodeType)
    }

    /** Anvil `f()`: move the pending addon JAR into `plugins/BentoBox/addons/`. */
    fun moveAddonJar(
        serverDirectory: File,
        gamemodeType: String,
        log: (String) -> Unit = {},
    ): Boolean {
        val plugins = File(serverDirectory, "plugins")
        if (!plugins.isDirectory) {
            log("plugins/ directory not found — BentoBox may not have run correctly")
            return true
        }
        val addonJar = locatePendingAddonJar(serverDirectory, gamemodeType)
        if (addonJar == null) {
            log("Addon JAR not found in plugins/ — skipping move")
            return true
        }
        val addonsDir = File(serverDirectory, "plugins/BentoBox/addons")
        addonsDir.mkdirs()
        return try {
            val target = File(addonsDir, addonJar.name)
            addonJar.copyTo(target, overwrite = true)
            addonJar.delete()
            log("Moved ${addonJar.name} to ${addonsDir.absolutePath}")
            true
        } catch (error: Exception) {
            log("Failed to move addon JAR: ${error.message}")
            false
        }
    }

    /**
     * Anvil `e()`: under the addon's `config.yml`, find `<configKey>:` and replace
     * `enable: false` / `enable:false` with `enable: true` in the first matching
     * `enable:` line inside that section. The file is rewritten with a trailing newline.
     */
    fun enableConfigFlag(
        serverDirectory: File,
        gamemodeType: String,
        log: (String) -> Unit = {},
    ): Boolean {
        val addonFolder = addonFolderFor(gamemodeType) ?: return false
        val configKey = configKeyFor(gamemodeType) ?: return false
        val configFile = File(serverDirectory, "plugins/BentoBox/addons/$addonFolder/config.yml")
        if (!configFile.isFile) {
            log("Config not found: ${configFile.absolutePath}")
            return false
        }
        return try {
            val lines = configFile.readLines().toMutableList()
            var inSection = false
            var index = 0
            while (index < lines.size) {
                val line = lines[index]
                val trimmed = line.trim()
                if (trimmed.startsWith("$configKey:")) {
                    inSection = true
                } else if (inSection) {
                    if (trimmed.startsWith("enable:")) {
                        lines[index] = line
                            .replace("enable: false", "enable: true")
                            .replace("enable:false", "enable: true")
                        break
                    }
                    if (trimmed.isNotEmpty() && !line.startsWith(" ") && !line.startsWith("\t")) {
                        inSection = false
                    }
                }
                index++
            }
            configFile.writeText(lines.joinToString("\n") + "\n")
            log("Edited config: $addonFolder.enable = true")
            true
        } catch (error: Exception) {
            log("Failed to edit config: ${error.message}")
            false
        }
    }
}

private enum class PhaseOutcome { Ok, StartupFailed, TimedOut }

sealed interface BentoboxSetupResult {
    data object Success : BentoboxSetupResult
    data object Cancelled : BentoboxSetupResult
    data class Failed(val message: String) : BentoboxSetupResult
}

/**
 * MineHost port of `BentoBoxSetupService`'s coroutine flow (Anvil `Q/g` pswitch_0):
 * two server start/wait-ready/stop cycles around the addon JAR move and config edit,
 * then the completion marker. Status strings match Anvil's string resources.
 */
class BentoboxSetupOrchestrator(
    private val controller: ServerSetupController,
    private val timing: SetupTiming = SetupTiming(),
    private val delayFn: suspend (Long) -> Unit = defaultSetupDelay,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
    private val postReadySettleMs: Long = 3_000L,
    private val postStopSettleMs: Long = 2_000L,
) {
    private val cancelRequested = AtomicBoolean(false)

    /** Requests cancellation; the current phase is allowed to settle, then setup stops. */
    fun requestCancel() {
        cancelRequested.set(true)
    }

    suspend fun run(
        serverId: String,
        serverDirectory: File,
        gamemodeType: String,
        memoryMb: Int,
        onStatus: (String) -> Unit = {},
        onProgress: (Int, String) -> Unit = { _, _ -> },
        log: (String) -> Unit = {},
    ): BentoboxSetupResult {
        val emitStatus = { message: String ->
            onStatus(message)
            log(message)
        }
        return try {
            if (cancelRequested.get()) return BentoboxSetupResult.Cancelled
            emitStatus("Starting server to initialize BentoBox…")
            onProgress(0, "Starting server to initialize BentoBox…")
            when (runServerPhase(serverId, 0, memoryMb, log)) {
                PhaseOutcome.Ok -> Unit
                PhaseOutcome.StartupFailed -> return if (cancelRequested.get()) {
                    controller.stopServer(serverId)
                    BentoboxSetupResult.Cancelled
                } else BentoboxSetupResult.Failed(
                    "Server failed to start during setup (phase 1). Check the Logs tab for details."
                )
                PhaseOutcome.TimedOut -> return BentoboxSetupResult.Failed(
                    "Setup timed out. Check server logs and try again."
                )
            }
            if (cancelRequested.get()) {
                controller.stopServer(serverId)
                return BentoboxSetupResult.Cancelled
            }

            emitStatus("Preparing gamemode server setup…")
            onProgress(0, "Preparing gamemode server setup…")
            if (!BentoboxSetupSupport.moveAddonJar(serverDirectory, gamemodeType, log)) {
                controller.stopServer(serverId)
                return BentoboxSetupResult.Failed("Could not move addon JAR to BentoBox/addons/. Check server files.")
            }

            emitStatus("Starting server to initialize gamemode addon…")
            onProgress(1, "Starting server to initialize gamemode addon…")
            if (cancelRequested.get()) {
                controller.stopServer(serverId)
                return BentoboxSetupResult.Cancelled
            }
            when (runServerPhase(serverId, 1, memoryMb, log)) {
                PhaseOutcome.Ok -> Unit
                PhaseOutcome.StartupFailed -> return if (cancelRequested.get()) {
                    controller.stopServer(serverId)
                    BentoboxSetupResult.Cancelled
                } else BentoboxSetupResult.Failed(
                    "Server failed to start during setup (phase 2). Check the Logs tab for details."
                )
                PhaseOutcome.TimedOut -> return BentoboxSetupResult.Failed(
                    "Setup timed out. Check server logs and try again."
                )
            }
            if (cancelRequested.get()) {
                controller.stopServer(serverId)
                return BentoboxSetupResult.Cancelled
            }

            emitStatus("Applying configuration…")
            onProgress(1, "Applying configuration…")
            if (!BentoboxSetupSupport.enableConfigFlag(serverDirectory, gamemodeType, log)) {
                log("Could not edit BentoBox config — user must do it manually")
            }

            emitStatus("Gamemode server ready!")
            onProgress(2, "Gamemode server ready!")
            BentoboxSetupSupport.writeMarker(serverDirectory)
            BentoboxSetupResult.Success
        } catch (error: Exception) {
            log("BentoBox setup failed: ${error.message}")
            controller.stopServer(serverId)
            BentoboxSetupResult.Failed(error.message ?: "BentoBox setup failed")
        }
    }

    /**
     * One Anvil phase (`g(I)`): start, wait up to 8 min for the ready line, settle 3 s,
     * stop, wait up to 4 min for stop, settle 2 s. Returns false on startup failure or
     * ready timeout (the failure paths already stop the server / wait for stop).
     */
    private suspend fun runServerPhase(
        serverId: String,
        phase: Int,
        memoryMb: Int,
        log: (String) -> Unit,
    ): PhaseOutcome {
        val logs = SetupLogCapture(controller, serverId)
        logs.start()
        try {
            val startResult = controller.startServer(serverId, memoryMb)
            if (startResult !is StartServerResult.Started) {
                log("Phase $phase: server startup failed before reaching 'Done'")
                awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
                val reason = when (startResult) {
                    is StartServerResult.ValidationFailed -> startResult.reason
                    is StartServerResult.OperationBlocked -> startResult.reason
                    is StartServerResult.Failed -> startResult.reason
                    StartServerResult.Started -> ""
                }
                log("Phase $phase: start rejected: $reason")
                return PhaseOutcome.StartupFailed
            }
            when (awaitServerReady(controller, serverId, logs, timing, delayFn, nowMs)) {
                ServerReadyOutcome.Ready -> Unit
                ServerReadyOutcome.StartupFailed -> {
                    log("Phase $phase: server startup failed before reaching 'Done'")
                    awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
                    return PhaseOutcome.StartupFailed
                }
                ServerReadyOutcome.TimedOut -> {
                    log("Phase $phase: server ready timeout")
                    controller.stopServer(serverId)
                    awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
                    return PhaseOutcome.TimedOut
                }
            }
            awaitDelay(delayFn, postReadySettleMs)
            controller.stopServer(serverId)
            val stopped = awaitServerStopped(controller, serverId, timing, delayFn, nowMs)
            if (!stopped) {
                log("Phase $phase: server stop timeout — continuing anyway")
            }
            awaitDelay(delayFn, postStopSettleMs)
            return PhaseOutcome.Ok
        } finally {
            logs.stop()
        }
    }
}
