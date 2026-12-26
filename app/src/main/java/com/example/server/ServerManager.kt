package com.example.server

import android.content.Context
import com.example.data.ActiveServerRuntimeState
import com.example.data.PortTransport
import com.example.data.ServerProfile
import com.example.data.ServerRuntimeEvent
import com.example.server.engine.TerminationCause
import com.example.data.StartServerResult
import com.example.data.portTransport
import com.example.server.engine.ServerEngine
import com.example.server.engine.BedrockNetworkSnapshot
import com.example.server.engine.JavaNetworkSnapshot
import com.example.server.players.EnginePlayerListParser
import com.example.server.template.ServerTemplate
import com.example.server.template.TemplateRegistry
import com.example.server.version.EngineCompatibilityValidator
import com.example.server.version.EngineVersion
import com.example.server.version.EngineVersionCatalogRepository
import com.example.tunnel.TunnelManager
import com.example.tunnel.FrpTunnelConfig
import com.example.tunnel.TunnelStatus
import com.example.tunnel.TunnelHealth
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.SharedFlow
import java.io.File
import java.util.UUID
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.server.config.ServerPerformanceMode
import com.example.server.logs.ServerLogManager
import com.example.server.setup.BentoboxSetupSupport
import com.example.server.sleep.IdleSleepController
import com.example.server.sleep.SleepFace
import com.example.server.sleep.SleepListener
import com.example.server.sleep.SleepPorts
import com.example.javaedition.JavaStatusPingProbe
import com.example.server.engine.BedrockRakNetProbe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.os.Handler
import android.os.Looper

/**
 * Coordinates independent real server runtimes keyed by immutable profile UUID.
 * UI selection does not own a process. Every profile can keep its own engine,
 * process session, console callback, metrics source and tunnel session.
 */
class ServerManager(
    private val context: Context,
    private val versionCatalog: EngineVersionCatalogRepository? = null,
) {
    private data class RuntimeHandle(
        val serverId: String,
        val sessionId: String,
        val port: Int,
        val transport: PortTransport,
        val engineId: String,
        val engineVersionId: String,
        val engine: ServerEngine,
        val tunnelManager: TunnelManager
    )

    private data class PlayerTrackerState(
        val namesByKey: LinkedHashMap<String, String> = linkedMapOf(),
        var pendingExpectedCount: Int? = null,
        var pendingSince: Long = 0L,
        var lastEvidenceAt: Long = 0L,
        var lastRefreshRequestedAt: Long = 0L,
    )

    private val _events = MutableSharedFlow<ServerManagerEvent>(extraBufferCapacity = 64)
    val events = _events.asSharedFlow()

    private val runtimes = ConcurrentHashMap<String, RuntimeHandle>()
    private val runtimeStateCache = ConcurrentHashMap<String, ActiveServerRuntimeState>()
    private val portReservations = RuntimePortReservationRegistry()
    private val logListeners = CopyOnWriteArrayList<(String, String, String) -> Unit>()
    private val statusListeners = CopyOnWriteArrayList<(ServerRuntimeEvent) -> Unit>()
    private val recentLogs = ConcurrentHashMap<String, ArrayDeque<String>>()
    private val logManagers = ConcurrentHashMap<String, ServerLogManager>()
    private val playerTrackers = ConcurrentHashMap<String, PlayerTrackerState>()
    private val saveWaiters = ConcurrentHashMap<String, CopyOnWriteArrayList<CompletableDeferred<Boolean>>>()
    private val commandRouter = ServerCommandRouter()
    private val restartDispatches = ConcurrentHashMap<String, String>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val emptyPublicAddress = MutableStateFlow("")
    private var profileRepositoryProvider: (() -> List<ServerProfile>)? = null
    private var selectedProfileProvider: (() -> ServerProfile?)? = null
    var activeTemplate: ServerTemplate = TemplateRegistry.BEDROCK_POWER_NUKKIT_X

    private data class SleepingState(
        val serverId: String,
        val profile: ServerProfile,
        val listener: SleepListener,
        val sleepingSince: Long = System.currentTimeMillis(),
    )

    private data class SleepProbeCache(
        val rakNetProtocol: Int? = null,
        val rakNetVersion: String? = null,
        val netherNetProtocol: Int? = null,
        val netherNetVersion: String? = null,
        val javaVersionName: String? = null,
    )

    private val sleepScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val idleSleepController = IdleSleepController()
    private val sleepProbeCaches = ConcurrentHashMap<String, SleepProbeCache>()
    private val sleepingServers = ConcurrentHashMap<String, SleepingState>()
    private val sleepListeners = ConcurrentHashMap<String, SleepListener>()
    private val sleepTransitions = ConcurrentHashMap<String, String>()
    private val wakeInProgress = ConcurrentHashMap.newKeySet<String>()
    private val wakeWatchdogs = ConcurrentHashMap<String, Job>()
    @Volatile
    private var sleepSuppressionProvider: ((ServerProfile) -> Boolean)? = null

    init {
        sleepListeners.clear()
        sleepProbeCaches.clear()
        sleepScope.launch {
            while (isActive) {
                delay(IdleSleepController.POLL_INTERVAL_MS)
                runCatching { runIdleSleepPoll() }
            }
        }
    }

    fun setSleepSuppressionProvider(provider: ((ServerProfile) -> Boolean)?) {
        sleepSuppressionProvider = provider
    }

    /**
     * One idle-sleep poll tick: probes each ONLINE server with idle sleep configured and
     * transitions it to sleep when the real player count has stayed empty past its threshold.
     */
    private suspend fun runIdleSleepPoll() {
        val profiles = profileRepositoryProvider?.invoke().orEmpty()
        for (profile in profiles) {
            val serverId = profile.id
            val minutes = profile.idleSleepMinutes ?: 0
            if (!IdleSleepController.isEnabled(minutes)) {
                idleSleepController.reset(serverId)
                continue
            }
            if (sleepingServers.containsKey(serverId) || sleepTransitions.containsKey(serverId)) continue
            val snapshot = getRuntimeSnapshot(serverId)
            if (snapshot.status != ServerStatus.ONLINE || !snapshot.processAlive) {
                idleSleepController.reset(serverId)
                continue
            }
            val handle = runtimes[serverId] ?: continue
            if (isSleepSuppressed(profile)) {
                idleSleepController.reset(serverId)
                continue
            }
            val onlinePlayers = probeOnlinePlayers(serverId, profile, handle.transport)
            val threshold = IdleSleepController.thresholdMs(minutes)
            if (idleSleepController.evaluate(serverId, onlinePlayers, threshold)) {
                requestIdleSleep(serverId, minutes)
            }
        }
    }

    private fun isSleepSuppressed(profile: ServerProfile): Boolean {
        if (sleepSuppressionProvider?.invoke(profile) == true) return true
        val gamemodeType = profile.gamemodeType?.takeIf { it.isNotBlank() }
        if (gamemodeType != null && !BentoboxSetupSupport.isSetupComplete(File(profile.serverDirectory))) {
            return true
        }
        return false
    }

    /**
     * Probes the real player count and caches the advertised version/protocol fields the
     * way Anvil's `O1.k.a` loop does (only non-null probe fields update the cache).
     */
    private suspend fun probeOnlinePlayers(
        serverId: String,
        profile: ServerProfile,
        transport: PortTransport,
    ): Int? {
        return try {
            when (transport) {
                PortTransport.TCP -> {
                    val result = JavaStatusPingProbe.ping("127.0.0.1", profile.port).getOrNull()
                    val versionName = result?.versionName
                    if (versionName != null) {
                        updateSleepProbeCache(serverId) { it.copy(javaVersionName = versionName) }
                    }
                    result?.onlinePlayers
                }
                PortTransport.UDP -> {
                    val ping = BedrockRakNetProbe.probe(profile.port)
                    if (ping.responded) {
                        updateSleepProbeCache(serverId) {
                            it.copy(
                                rakNetProtocol = ping.protocol ?: it.rakNetProtocol,
                                rakNetVersion = ping.minecraftVersion ?: it.rakNetVersion,
                            )
                        }
                        ping.currentPlayers
                    } else {
                        null
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun updateSleepProbeCache(serverId: String, update: (SleepProbeCache) -> SleepProbeCache) {
        sleepProbeCaches.compute(serverId) { _, current -> update(current ?: SleepProbeCache()) }
    }

    private fun requestIdleSleep(serverId: String, minutes: Int) {
        val handle = runtimes[serverId] ?: return
        val profile = findServerProfile(serverId) ?: return
        if (sleepTransitions.putIfAbsent(serverId, handle.sessionId) != null) return
        emitLog(serverId, handle.sessionId, "Server $serverId idle for $minutes min, requesting sleep")
        sleepScope.launch {
            try {
                handle.engine.stopServer()
            } catch (error: Throwable) {
                sleepTransitions.remove(serverId, handle.sessionId)
                emitLog(serverId, handle.sessionId, "Failed to put server to sleep: ${error.message}")
            }
        }
    }

    private fun buildSleepListener(serverId: String, sessionId: String, profile: ServerProfile): SleepListener {
        // MineHost has no NetherNet server mode, so sleep ports never bind HTTP.
        val netherNet = false
        val ports = SleepPorts.forProfile(profile, netherNet = netherNet)
        val cache = sleepProbeCaches[serverId]
        return SleepListener(
            tcpPort = ports.tcpPort,
            udpPort = ports.udpPort,
            httpPort = ports.httpPort,
            face = SleepFace.fromProfile(
                profile = profile,
                netherNet = netherNet,
                cachedRakNetProtocol = cache?.rakNetProtocol,
                cachedRakNetVersion = cache?.rakNetVersion,
                cachedNetherNetProtocol = cache?.netherNetProtocol,
                cachedNetherNetVersion = cache?.netherNetVersion,
                javaVersionName = cache?.javaVersionName,
            ),
            log = { line -> emitLog(serverId, sessionId, line) },
            onWake = { reason -> handleSleepWake(serverId, reason) },
        )
    }

    /** Transitions a stopped-for-sleep runtime into the listener-backed SLEEPING state. */
    private fun enterSleep(serverId: String, sessionId: String, profile: ServerProfile) {
        saveWaiters.remove(serverId)?.forEach { it.complete(false) }
        commandRouter.detach(serverId, sessionId)
        val handle = runtimes.remove(serverId)
        if (handle?.sessionId == sessionId) {
            portReservations.release(serverId, sessionId, handle.port, handle.transport)
            runCatching { handle.tunnelManager.close() }
            runCatching { handle.engine.close() }
        } else if (handle != null) {
            runtimes[serverId] = handle
        }
        restartDispatches.remove(serverId, sessionId)
        val currentProfile = findServerProfile(serverId) ?: profile
        val listener = buildSleepListener(serverId, sessionId, currentProfile)
        if (!listener.start()) {
            runtimeStateCache[serverId] = ActiveServerRuntimeState(serverId = serverId, status = ServerStatus.STOPPED)
            emitStatus(ServerRuntimeEvent(serverId, sessionId, ServerStatus.STOPPED))
            return
        }
        sleepingServers[serverId] = SleepingState(serverId = serverId, profile = currentProfile, listener = listener)
        sleepListeners[serverId] = listener
        idleSleepController.reset(serverId)
        emitStatus(ServerRuntimeEvent(serverId, sessionId, ServerStatus.SLEEPING))
    }

    private fun rebindSleepListener(serverId: String, profile: ServerProfile) {
        if (sleepingServers.containsKey(serverId)) return
        if (runtimes[serverId]?.engine?.isProcessAlive() == true) return
        val current = runtimeStateCache[serverId]?.status
        if (current != null && current != ServerStatus.STOPPED && current != ServerStatus.FAILED &&
            current != ServerStatus.CRASHED && current != ServerStatus.SLEEPING
        ) return
        val sessionId = "sleep-${UUID.randomUUID()}"
        val listener = buildSleepListener(serverId, sessionId, profile)
        if (!listener.start()) return
        sleepingServers[serverId] = SleepingState(serverId = serverId, profile = profile, listener = listener)
        sleepListeners[serverId] = listener
        emitStatus(ServerRuntimeEvent(serverId, sessionId, ServerStatus.SLEEPING))
    }

    private fun handleSleepWake(serverId: String, reason: String) {
        sleepScope.launch { wakeSleepingServer(serverId, reason) }
    }

    private suspend fun wakeSleepingServer(serverId: String, reason: String) {
        val state = sleepingServers[serverId] ?: return
        if (!wakeInProgress.add(serverId)) return
        try {
            sleepingServers.remove(serverId, state)
            sleepListeners.remove(serverId, state.listener)
            state.listener.stop()
            val profile = findServerProfile(serverId) ?: state.profile
            emitLog(serverId, "sleep", "Waking server $serverId: $reason")
            val result = startServer(serverId, profile.memoryMb)
            if (result is StartServerResult.Started) {
                wakeWatchdogs.remove(serverId)?.cancel()
                wakeWatchdogs[serverId] = sleepScope.launch {
                    delay(90_000L)
                    val alive = runtimes[serverId]?.engine?.isProcessAlive() == true
                    if (!alive && sleepingServers[serverId] == null) {
                        emitLog(serverId, "sleep", "Wake of server $serverId never produced a process, holding the port again")
                        val status = getRuntimeSnapshot(serverId).status
                        if (status == ServerStatus.STOPPED || status == ServerStatus.FAILED ||
                            status == ServerStatus.CRASHED || status == ServerStatus.SLEEPING
                        ) {
                            rebindSleepListener(serverId, findServerProfile(serverId) ?: profile)
                        }
                    }
                }
            } else {
                val message = when (result) {
                    is StartServerResult.OperationBlocked -> result.reason
                    is StartServerResult.ValidationFailed -> result.reason
                    is StartServerResult.Failed -> result.reason
                    else -> "Unable to start the server"
                }
                emitLog(serverId, "sleep", "Wake failed: $message")
                rebindSleepListener(serverId, findServerProfile(serverId) ?: profile)
            }
        } finally {
            wakeInProgress.remove(serverId)
        }
    }

    /** Legacy compatibility for the current UI. Returns the selected runtime first. */
    val activeOperationServerId: String?
        get() {
            val selected = selectedProfile()?.id
            if (selected != null && getRuntimeSnapshot(selected).status.isBlocking()) return selected
            return (runtimes.keys + portReservations.startingServerIds())
                .firstOrNull { getRuntimeSnapshot(it).status.isBlocking() }
        }

    val activeSessionId: String?
        get() = activeOperationServerId?.let { runtimes[it]?.sessionId }

    fun setProfileRepositoryProvider(provider: () -> List<ServerProfile>) {
        profileRepositoryProvider = provider
        restorePersistedState()
    }

    /**
     * Restore persisted server status and logs from disk after Android process death.
     * Called automatically when the profile repository provider is set.
     */
    private fun restorePersistedState() {
        val profiles = profileRepositoryProvider?.invoke() ?: return
        for (profile in profiles) {
            val serverDir = File(profile.serverDirectory)
            if (!serverDir.exists()) continue

            // Restore persisted logs (Anvil console_logs.tmp first, legacy recent-logs.json fallback)
            restorePersistedLogs(profile.id)

            // Restore persisted status — if the process is dead, mark as STOPPED
            val persisted = com.example.world.ServerRunStateStore.readPersistedStatus(serverDir)
            if (persisted != null && !com.example.world.ServerRunStateStore.isRunning(serverDir)) {
                // Process died — update the runtime state cache with persisted info
                runtimeStateCache[profile.id] = ActiveServerRuntimeState(
                    serverId = profile.id,
                    status = ServerStatus.STOPPED,
                )
            }
        }
    }

    fun setSelectedProfileProvider(provider: () -> ServerProfile?) {
        selectedProfileProvider = provider
    }

    fun addLogListener(listener: (String, String, String) -> Unit) { logListeners += listener }
    fun removeLogListener(listener: (String, String, String) -> Unit) { logListeners -= listener }
    fun addStatusListener(listener: (ServerRuntimeEvent) -> Unit) { statusListeners += listener }
    fun removeStatusListener(listener: (ServerRuntimeEvent) -> Unit) { statusListeners -= listener }

    private fun logManagerFor(serverId: String): ServerLogManager =
        logManagers.getOrPut(serverId) { ServerLogManager() }

    private fun serverDirFor(serverId: String): File? =
        profileRepositoryProvider?.invoke()
            ?.firstOrNull { it.id == serverId }
            ?.let { File(it.serverDirectory) }

    /**
     * Restores persisted console logs for a profile. Prefers Anvil's `console_logs.tmp`
     * (via [ServerLogManager]) and falls back to MineHost's older `recent-logs.json` cache.
     */
    fun restorePersistedLogs(serverId: String): List<String> {
        val manager = logManagerFor(serverId)
        if (manager.size() == 0) {
            val serverDir = serverDirFor(serverId)
            if (serverDir != null && serverDir.exists()) {
                val consoleFile = File(serverDir, ServerLogManager.PERSISTED_FILE_NAME)
                val restoredFromConsole = if (consoleFile.isFile) manager.loadPersisted(consoleFile) else 0
                if (restoredFromConsole == 0) {
                    val legacy = com.example.world.ServerRunStateStore.readPersistedLogs(serverDir)
                    legacy.forEach { manager.append(it) }
                }
            }
        }
        val messages = manager.messages()
        if (messages.isNotEmpty()) {
            val queue = recentLogs.getOrPut(serverId) { ArrayDeque() }
            synchronized(queue) {
                queue.clear()
                messages.forEach { queue.addLast(it) }
            }
        }
        return getRecentLogs(serverId, ServerLogManager.MAX_ENTRIES)
    }

    fun clearLogs(serverId: String) {
        logManagers[serverId]?.clearLogs()
        recentLogs[serverId]?.let { queue ->
            synchronized(queue) { queue.clear() }
        }
        serverDirFor(serverId)?.let { serverDir ->
            runCatching {
                File(serverDir, ServerLogManager.PERSISTED_FILE_NAME).delete()
                com.example.world.ServerRunStateStore.clearPersistedLogs(serverDir)
            }
        }
    }

    private val logPersistCounter = ConcurrentHashMap<String, Int>()

    private fun emitLog(serverId: String, sessionId: String, line: String) {
        val manager = logManagerFor(serverId)
        val entry = manager.append(line)
        val storedLine = entry.message
        val queue = recentLogs.getOrPut(serverId) { ArrayDeque() }
        synchronized(queue) {
            queue.addLast(storedLine)
            while (queue.size > ServerLogManager.MAX_ENTRIES) queue.removeFirst()
        }
        // Persist logs to disk every 50 lines so at most 50 lines are lost on process death.
        val count = logPersistCounter.compute(serverId) { _, prev -> (prev ?: 0) + 1 } ?: 0
        if (count % 50 == 0) {
            try {
                val serverDir = serverDirFor(serverId)
                if (serverDir != null) {
                    manager.persist(File(serverDir, ServerLogManager.PERSISTED_FILE_NAME))
                    val snapshot = synchronized(queue) { queue.toList() }
                    com.example.world.ServerRunStateStore.persistLogs(serverDir, snapshot)
                }
            } catch (_: Exception) { /* best-effort persistence */ }
        }
        trackPlayers(serverId, storedLine)
        if (SAVE_COMPLETE.containsMatchIn(storedLine)) {
            saveWaiters.remove(serverId)?.forEach { it.complete(true) }
        }
        logListeners.forEach { listener -> runCatching { listener(serverId, sessionId, storedLine) } }
    }

    private fun emitStatus(event: ServerRuntimeEvent) {
        val handle = runtimes[event.serverId]
        val processAlive = handle?.engine?.isProcessAlive() == true
        val terminationCause = event.terminationCause.takeUnless { it == TerminationCause.NONE }
            ?: handle?.engine?.getTerminationCause()
            ?: TerminationCause.NONE
        val enriched = event.copy(
            terminationCause = terminationCause,
            processAlive = processAlive,
        )

        val previous = runtimeStateCache[enriched.serverId]
        val networkInfo = handle?.engine?.advertisedNetworkInfo()

        runtimeStateCache[enriched.serverId] = (previous ?: ActiveServerRuntimeState(serverId = enriched.serverId)).copy(
            serverId = enriched.serverId,
            sessionId = if (enriched.status.canStart()) null else enriched.sessionId,
            status = enriched.status,
            terminationCause = enriched.terminationCause,
            processAlive = enriched.processAlive,
            startedAtMillis = handle?.engine?.getStartedAtMillis(),
            port = handle?.port ?: previous?.port,
            advertisedMinecraftVersion = networkInfo?.minecraftVersion,
            advertisedProtocol = networkInfo?.protocol
        )

        // Persist status to disk so it survives Android process death.
        try {
            val profile = profileRepositoryProvider?.invoke()?.firstOrNull { it.id == enriched.serverId }
            if (profile != null) {
                val serverDir = File(profile.serverDirectory)
                com.example.world.ServerRunStateStore.persistStatus(
                    serverDir,
                    enriched.status.name,
                    handle?.engineId ?: profile.engineId,
                    profile.id,
                )
            }
        } catch (_: Exception) { /* best-effort persistence */ }
        if (enriched.status == ServerStatus.ONLINE) {
            restartDispatches.remove(enriched.serverId, enriched.sessionId)
            wakeWatchdogs.remove(enriched.serverId)?.cancel()
        }
        if (enriched.status.canStart()) playerTrackers.remove(enriched.serverId)
        if (enriched.status == ServerStatus.ONLINE || enriched.status.canStart()) {
            idleSleepController.reset(enriched.serverId)
        }
        statusListeners.forEach { listener -> runCatching { listener(enriched) } }

        _events.tryEmit(
            ServerManagerEvent.StatusChanged(
                serverId = enriched.serverId,
                sessionId = enriched.sessionId,
                status = enriched.status,
                terminationCause = enriched.terminationCause,
                processAlive = enriched.processAlive
            )
        )
    }

    private fun trackPlayers(serverId: String, line: String) {
        val engineId = runtimes[serverId]?.engineId
            ?: profileRepositoryProvider?.invoke()?.firstOrNull { it.id == serverId }?.engineId
            ?: return
        
        val state = playerTrackers.getOrPut(serverId) { PlayerTrackerState() }
        val now = System.currentTimeMillis()
        
        synchronized(state) {
            if (state.pendingExpectedCount != null && now - state.pendingSince > PLAYER_LIST_FOLLOW_UP_TIMEOUT_MS) {
                state.pendingExpectedCount = null
                state.pendingSince = 0L
            }
            
            val parsed = EnginePlayerListParser.parse(engineId, line, state.pendingExpectedCount)
            when {
                parsed.authoritativeNames != null -> {
                    com.example.server.players.PlayerStateProvider.updateOnlinePlayers(serverId, parsed.authoritativeNames)
                    state.pendingExpectedCount = null
                    state.pendingSince = 0L
                    state.lastEvidenceAt = now
                }
                parsed.pendingExpectedCount != null -> {
                    state.pendingExpectedCount = parsed.pendingExpectedCount
                    state.pendingSince = now
                }
                parsed.joinedName != null -> {
                    com.example.server.players.PlayerStateProvider.playerJoined(serverId, parsed.joinedName)
                    state.lastEvidenceAt = now
                }
                parsed.leftName != null -> {
                    com.example.server.players.PlayerStateProvider.playerLeft(serverId, parsed.leftName)
                    state.lastEvidenceAt = now
                }
            }
        }
    }

    /** Requests an authoritative engine player list; parsed responses reconcile join/leave events. */
    fun requestPlayerRefresh(serverId: String) {
        val handle = runtimes[serverId] ?: return
        if (handle.engine.getStatus() == ServerStatus.ONLINE && handle.engine.isProcessAlive()) {
            val state = playerTrackers.getOrPut(serverId) { PlayerTrackerState() }
            synchronized(state) { state.lastRefreshRequestedAt = System.currentTimeMillis() }
            handle.engine.sendCommand("list")
        }
    }

    fun getRecentLogs(serverId: String, limit: Int = 200): List<String> {
        val queue = recentLogs[serverId] ?: return emptyList()
        return synchronized(queue) { queue.toList().takeLast(limit.coerceIn(1, ServerLogManager.MAX_ENTRIES)) }
    }

    fun getPlayerNames(serverId: String): List<String> {
        val state = com.example.server.players.PlayerStateProvider.getState(serverId).value
        return state.onlineNames.sortedWith(String.CASE_INSENSITIVE_ORDER)
    }

    fun isPlayerTrackingAvailable(serverId: String): Boolean {
        val state = com.example.server.players.PlayerStateProvider.getState(serverId).value
        val now = System.currentTimeMillis()
        return state.isTrackingAvailable && (now - state.lastEvidenceAt <= STALE_PLAYER_TIMEOUT_MS)
    }


    suspend fun requestConsistentSave(serverId: String, timeoutMs: Long = 20_000L): Result<Unit> {
        val handle = runtimes[serverId] ?: return Result.success(Unit)
        if (handle.engine.getStatus() != ServerStatus.ONLINE || !handle.engine.isProcessAlive()) {
            return Result.failure(IllegalStateException("The exact server is not online"))
        }
        val waiter = CompletableDeferred<Boolean>()
        val list = saveWaiters.getOrPut(serverId) { CopyOnWriteArrayList() }
        list.add(waiter)
        if (!commandRouter.send(serverId, "save-all")) {
            list.remove(waiter)
            return Result.failure(IllegalStateException("The exact server command writer is unavailable"))
        }
        val saved = withTimeoutOrNull(timeoutMs) { waiter.await() } == true
        list.remove(waiter)
        if (list.isEmpty()) saveWaiters.remove(serverId, list)
        return if (saved) Result.success(Unit)
        else Result.failure(IllegalStateException("The server did not confirm that world saving completed"))
    }

    private fun selectedProfile(): ServerProfile? = selectedProfileProvider?.invoke()

    fun canStartAnotherServer(): Boolean = true

    fun runningServerIds(): Set<String> = (runtimes.keys + portReservations.startingServerIds())
        .filterTo(linkedSetOf()) { getRuntimeSnapshot(it).status.isBlocking() }

    fun runningServerCount(): Int = runningServerIds().size

    fun getPublicAddress() = selectedRuntime()?.tunnelManager?.publicAddress ?: emptyPublicAddress

    fun checkIntegrity() {
        // Runtime/JAR integrity is authoritatively checked by BaseJavaEngine on start.
    }

    fun setTemplate(template: ServerTemplate, engineVersion: EngineVersion) {
        if (engineVersion.engineId != template.id) {
            throw IllegalArgumentException(
                "Mismatch: engineVersion.engineId (${engineVersion.engineId}) != template.id (${template.id})"
            )
        }
        activeTemplate = template
    }

    @Deprecated("Online mode is persisted per server profile")
    fun setOnlineMode(online: Boolean) {
        selectedRuntime()?.engine?.setOnlineMode(online)
    }

    fun switchProfile() {
        // Selection no longer destroys or replaces another profile's runtime.
    }

    suspend fun startServer(serverId: String, memoryMb: Int = 600): StartServerResult {
        val profiles = profileRepositoryProvider?.invoke().orEmpty()
        val profile = profiles.find { it.id == serverId }
            ?: return StartServerResult.ValidationFailed("Server profile not found.")

        // Starting a sleeping server wakes it: release the held sleep listener ports first.
        sleepingServers.remove(serverId)?.let { state ->
            sleepListeners.remove(serverId, state.listener)
            state.listener.stop()
        }
        sleepListeners[serverId]?.let { it.stop(); sleepListeners.remove(serverId) }
        sleepTransitions.remove(serverId)
        wakeWatchdogs.remove(serverId)?.cancel()
        wakeInProgress.remove(serverId)

        val existing = runtimes[serverId]
        if (existing?.engine?.getStatus()?.isBlocking() == true) {
            return StartServerResult.OperationBlocked("This server is already starting or running.")
        }

        val template = TemplateRegistry.getTemplate(profile.engineId)
            ?: return failValidation(serverId, "Server engine ${profile.engineId} is not registered.")
        if (!template.available) {
            return failValidation(serverId, template.unavailableReason ?: "This server engine is temporarily disabled.")
        }

        val version = versionCatalog?.findVersion(profile.engineVersionId)
            ?: return failValidation(serverId, "Engine build ${profile.engineVersionId} was not found in the catalog.")

        if (version.engineId != profile.engineId) {
            return failValidation(
                serverId,
                "Engine mismatch: profile uses ${profile.engineId}, build belongs to ${version.engineId}."
            )
        }

        val compatibility = versionCatalog?.let {
            EngineCompatibilityValidator.validate(profile, it)
        } ?: EngineCompatibilityValidator.Result(false, "Internal error: version catalog unavailable.")
        if (!compatibility.success) {
            return failValidation(serverId, compatibility.message)
        }

        if (version.downloadUrl.isBlank() || version.downloadUrl == "PLACEHOLDER") {
            return failValidation(serverId, "Invalid download URL for the selected engine build.")
        }

        val transport = profile.networkType.portTransport()
        val sessionId = UUID.randomUUID().toString()
        val runtimeBusy = runtimes[serverId]?.engine?.getStatus()?.isBlocking() == true
        val reservationResult = if (runtimeBusy) {
            RuntimePortReservationRegistry.ReserveResult.Rejected("This server is already starting or running", serverId)
        } else {
            portReservations.reserve(serverId, sessionId, profile.port, transport)
        }
        if (reservationResult !is RuntimePortReservationRegistry.ReserveResult.Acquired) {
            val reservedInts = portReservations.reservedPorts().filter { it.transport == transport }.mapTo(hashSetOf()) { it.port }
            val suggestion = PortAllocator.findAvailable(profile.port + 1, reservedInts, transport)
            val reason = (reservationResult as RuntimePortReservationRegistry.ReserveResult.Rejected).reason
            return StartServerResult.OperationBlocked(
                "$reason." + (suggestion?.let { " Suggested available ${transport.name} port: $it." } ?: ""),
            )
        }
        runtimeStateCache[serverId] = com.example.data.ActiveServerRuntimeState(
            serverId = serverId,
            sessionId = sessionId,
            status = ServerStatus.PREPARING,
            processAlive = false,
            port = profile.port,
        )

        val activePorts = runtimes.values
            .filter { it.serverId != serverId && it.transport == transport && it.engine.getStatus().isBlocking() }
            .mapTo(mutableSetOf()) { it.port }
        val portResult = PortAllocator.validatePort(profile.port, transport, activePorts)
        if (!portResult.available) {
            releaseStartReservation(serverId, sessionId, profile.port, transport)
            val suggestion = portResult.suggestedPort?.let { " Suggested available ${transport.name} port: $it." }.orEmpty()
            return failValidation(serverId, (portResult.reason ?: "${transport.name} port unavailable.") + suggestion)
        }

        if (existing != null) {
            // The old session must not remain command-addressable while a new
            // runtime is being created, including if creation below fails.
            commandRouter.detach(serverId, existing.sessionId)
            existing.engine.stopServer()
            existing.tunnelManager.stopTunnel()
        }

        val logCallback: (String) -> Unit = { line ->
            if (runtimes[serverId]?.sessionId == sessionId) emitLog(serverId, sessionId, line)
        }
        val statusCallback: (ServerStatus) -> Unit = statusCallback@{ status ->
            val handle = runtimes[serverId]
            if (handle?.sessionId != sessionId) return@statusCallback
            val cause = handle.engine.getTerminationCause()
            if (status.canStart() && sleepTransitions.remove(serverId, sessionId)) {
                // Captured stop for idle sleep: do not publish STOPPED; hold the port and
                // transition to SLEEPING once the runtime has fully released it.
                commandRouter.detach(serverId, sessionId)
                sleepScope.launch { enterSleep(serverId, sessionId, profile) }
                return@statusCallback
            }
            emitStatus(ServerRuntimeEvent(serverId, sessionId, status, cause))
            if (status.canStart() && runtimes[serverId]?.sessionId == sessionId) {
                saveWaiters.remove(serverId)?.forEach { it.complete(false) }
                commandRouter.detach(serverId, sessionId)
                releaseStartReservation(serverId, sessionId, profile.port, transport)
                mainHandler.post {
                    val removed = runtimes.remove(serverId)
                    if (removed?.sessionId == sessionId) {
                        restartDispatches.remove(serverId, sessionId)
                        removed.tunnelManager.close()
                        removed.engine.close()
                    } else if (removed != null) {
                        runtimes[serverId] = removed
                    }
                }
            }
        }

        val effectiveJavaStartFlags = if (profile.performanceMode == true && TemplateRegistry.isJavaEditionEngine(profile.engineId)) {
            withContext(Dispatchers.IO) {
                ServerPerformanceMode.effectiveJavaStartFlags(
                    userFlags = profile.javaStartFlags,
                    memoryMb = memoryMb,
                    performanceMode = true,
                )
            }
        } else {
            profile.javaStartFlags
        }

        return try {
            val serverConfig = com.example.server.engine.EngineServerConfig(
                port = profile.port,
                onlineMode = profile.onlineMode,
                levelName = profile.levelName,
                worldSeed = profile.worldSeed,
                worldSeedKnown = profile.worldSeedKnown,
                gameMode = profile.gameMode,
                difficulty = profile.difficulty,
                levelType = profile.levelType,
                maxPlayers = profile.maxPlayers,
                motd = profile.name,
                worldAdapterEnabled = profile.worldAdapterEnabled,
                viewDistance = profile.viewDistance,
                simulationDistance = profile.simulationDistance,
                hardcore = profile.hardcore,
                whitelistEnabled = profile.whitelistEnabled,
                javaStartFlags = effectiveJavaStartFlags,
                javaProgramArgs = profile.javaProgramArgs,
                customJarPath = profile.customJarPath,
                jreVersion = profile.jreVersion,
                geyserEnabled = profile.geyserEnabled == true,
            )

            val engine = ServerFactory.createEngine(
                context = context,
                serverDir = File(profile.serverDirectory),
                template = template,
                engineVersion = version,
                bedrockVersion = profile.bedrockVersion,
                port = profile.port,
                profileId = profile.id,
                runtimeSessionId = sessionId,
                serverConfig = serverConfig,
                minecraftEulaAccepted = profile.minecraftEulaAccepted,
                onLog = logCallback,
                onStatusChange = statusCallback
            )
            engine.setOnlineMode(profile.onlineMode)

            val handle = RuntimeHandle(
                serverId = serverId,
                sessionId = sessionId,
                port = profile.port,
                transport = transport,
                engineId = profile.engineId,
                engineVersionId = version.id,
                engine = engine,
                tunnelManager = TunnelManager(context, logCallback)
            )
            runtimes[serverId] = handle
            commandRouter.attach(serverId, sessionId, engine::sendCommand)
            
            // Part 18: Record session in profile
            profileRepositoryProvider?.invoke()?.find { it.id == serverId }?.let { profile ->
                // This is a bit awkward since ServerManager doesn't have direct access to the repository for writing
                // But it can emit an event or we can handle it in MainViewModel.
                // Actually, ServerManager is designed to be independent.
                // I'll emit a specific event for this.
            }
            
            _events.tryEmit(ServerManagerEvent.SessionStarted(serverId, sessionId))
            
            engine.startServer(memoryMb)
            check(portReservations.markStarted(serverId, sessionId)) {
                "Runtime reservation was lost before startup completed"
            }
            StartServerResult.Started
        } catch (error: Throwable) {
            commandRouter.detach(serverId, sessionId)
            runtimes.remove(serverId)?.let { removed ->
                removed.tunnelManager.close()
                removed.engine.close()
            }
            releaseStartReservation(serverId, sessionId, profile.port, transport)
            failValidation(serverId, error.message ?: "Unable to create the server runtime")
        }
    }

    private fun failValidation(serverId: String, reason: String): StartServerResult.ValidationFailed {
        val sessionId = UUID.randomUUID().toString()
        runtimeStateCache[serverId] = ActiveServerRuntimeState(serverId = serverId, status = ServerStatus.FAILED)
        emitLog(serverId, sessionId, "ERROR: $reason")
        emitStatus(ServerRuntimeEvent(serverId, sessionId, ServerStatus.FAILED))
        return StartServerResult.ValidationFailed(reason)
    }

    fun stopServer(serverId: String) {
        val sleeping = sleepingServers.remove(serverId)
        if (sleeping != null) {
            sleepListeners.remove(serverId, sleeping.listener)
            sleeping.listener.stop()
            sleepTransitions.remove(serverId)
            wakeWatchdogs.remove(serverId)?.cancel()
            wakeInProgress.remove(serverId)
            val sessionId = UUID.randomUUID().toString()
            runtimeStateCache[serverId] = ActiveServerRuntimeState(
                serverId = serverId,
                status = ServerStatus.STOPPED,
            )
            emitStatus(ServerRuntimeEvent(serverId, sessionId, ServerStatus.STOPPED))
            return
        }
        sleepTransitions.remove(serverId)
        wakeWatchdogs.remove(serverId)?.cancel()
        wakeInProgress.remove(serverId)
        runtimes[serverId]?.engine?.stopServer()
    }

    /**
     * Stops only the exact runtime session. Stale callers cannot stop a newer
     * session that replaced the one they observed.
     */
    fun stopServerForSession(serverId: String, sessionId: String): Boolean {
        val handle = runtimes[serverId] ?: return false
        if (handle.sessionId != sessionId) return false
        return try {
            handle.engine.stopServer()
            true
        } catch (error: Throwable) {
            emitLog(serverId, sessionId, "[Console] Failed to stop server: ${error.message}")
            false
        }
    }

    fun stopServer() {
        selectedProfile()?.id?.let(::stopServer)
    }

    fun stopAllServers() {
        runtimes.values.toList().forEach { it.engine.stopServer() }
    }

    fun restartServer(serverId: String) {
        restartServerWithResult(serverId)
    }

    fun restartServer() {
        selectedProfile()?.id?.let(::restartServer)
    }

    /**
     * Result-bearing restart dispatch for the scheduler. Returns false when no
     * verified live runtime session exists, when the exact session is already
     * restarting, or when the engine rejects dispatch.
     */
    fun restartServerWithResult(serverId: String): Boolean {
        val handle = runtimes[serverId] ?: return false
        val snapshot = getRuntimeSnapshot(serverId)
        if (snapshot.status != ServerStatus.ONLINE ||
            !snapshot.processAlive ||
            snapshot.sessionId == null ||
            snapshot.sessionId != handle.sessionId
        ) {
            return false
        }
        val existingRestartSession = restartDispatches[serverId]
        if (existingRestartSession == handle.sessionId) return false
        if (existingRestartSession != null) {
            restartDispatches.remove(serverId, existingRestartSession)
        }
        if (restartDispatches.putIfAbsent(serverId, handle.sessionId) != null) {
            return false
        }
        return try {
            handle.engine.restartServer()
            true
        } catch (error: Throwable) {
            restartDispatches.remove(serverId, handle.sessionId)
            emitLog(serverId, handle.sessionId, "[Console] Failed to dispatch restart: ${error.message}")
            false
        }
    }

    fun sendCommand(serverId: String, command: String) {
        sendCommandResult(serverId, command)
    }

    /** Result-bearing command dispatch through the exact-session command router. */
    fun sendCommandResult(serverId: String, command: String): Boolean {
        val sent = commandRouter.send(serverId, command)
        if (!sent) {
            emitLog(serverId, "none", "[Console] Cannot send command: runtime is not active.")
        }
        return sent
    }

    /** Emits a console line (e.g. from a scheduled task) into the live log stream for a server. */
    fun emitConsoleLine(serverId: String, line: String) {
        emitLog(serverId, "scheduler", line)
    }

    fun sendCommand(command: String) {
        selectedProfile()?.id?.let { sendCommand(it, command) }
    }

    suspend fun startTunnel(config: FrpTunnelConfig): Result<String> = runCatching {
        val handle = runtimes[config.serverId] ?: error("The exact server must be running before its tunnel can start")
        require(handle.engine.getStatus() == ServerStatus.ONLINE) { "Server ${config.serverId} is not online" }
        require(config.localUdpPort == handle.port) {
            "Tunnel local UDP port ${config.localUdpPort} does not match server port ${handle.port}"
        }
        check(handle.tunnelManager.startTunnel(config)) {
            handle.tunnelManager.health.value.lastError ?: "FRPC did not become ready"
        }
        handle.tunnelManager.publicAddress.value.ifBlank { error("FRPC did not provide a public address") }
    }

    fun stopTunnel(serverId: String) { runtimes[serverId]?.tunnelManager?.stopTunnel() }

    fun getTunnelStatus(serverId: String): TunnelStatus =
        runtimes[serverId]?.tunnelManager?.status?.value ?: TunnelStatus.STOPPED

    fun getTunnelHealth(serverId: String): TunnelHealth =
        runtimes[serverId]?.tunnelManager?.health?.value ?: TunnelHealth()

    fun getTunnelLogs(serverId: String): List<String> =
        runtimes[serverId]?.tunnelManager?.logs?.value.orEmpty()

    fun installTunnelBinary(serverId: String, source: File, expectedSha256: String): Result<Unit> {
        val existing = runtimes[serverId]?.tunnelManager
        if (existing != null) return existing.installVerifiedBinary(source, expectedSha256)
        val installer = TunnelManager(context) { line -> emitLog(serverId, "tunnel-config", line) }
        return try { installer.installVerifiedBinary(source, expectedSha256) } finally { installer.close() }
    }

    /** Exact profile lookup for a server id; never invents a profile. */
    fun findServerProfile(serverId: String): ServerProfile? =
        profileRepositoryProvider?.invoke()?.firstOrNull { it.id == serverId }

    /**
     * Resolves the exact server directory for a live runtime or a known profile.
     * Returns null when neither a runtime nor a profile exists, so callers that
     * must not write to a guessed directory can fail explicitly.
     */
    fun resolveServerDirectory(serverId: String): File? {
        val runtimeDir = runtimes[serverId]?.engine?.serverDir
        if (runtimeDir != null) return runtimeDir
        return findServerProfile(serverId)
            ?.takeIf { it.serverDirectory.isNotBlank() }
            ?.let { File(it.serverDirectory) }
    }

    fun getServerDir(serverId: String): File =
        resolveServerDirectory(serverId) ?: File(context.filesDir, "servers/$serverId")

    fun getServerDir(): File {
        val selectedId = selectedProfile()?.id
        return if (selectedId != null) getServerDir(selectedId)
        else File(context.filesDir, "servers")
    }


    fun getRuntimeSnapshot(serverId: String): ActiveServerRuntimeState {
        if (portReservations.reservationFor(serverId)?.starting == true) {
            return runtimeStateCache[serverId]
                ?: ActiveServerRuntimeState(serverId = serverId, status = ServerStatus.PREPARING)
        }
        val handle = runtimes[serverId]
            ?: return runtimeStateCache[serverId]
                ?: ActiveServerRuntimeState(serverId = serverId, status = ServerStatus.STOPPED)
        
        val networkInfo = handle.engine.advertisedNetworkInfo()
        val startedAt = handle.engine.getStartedAtMillis()
        val alive = handle.engine.isProcessAlive()
        val reported = handle.engine.getStatus()
        val cause = handle.engine.getTerminationCause()
        val authoritativeStatus = RuntimeStateTruth.reconcile(reported, alive)
        val reachedOnlineAt = handle.engine.getReachedOnlineAtMillis()
        val failureClass = handle.engine.getRuntimeFailureClass()

        val worldComp = when (authoritativeStatus) {
            ServerStatus.WORLD_VERIFIED,
            ServerStatus.ONLINE -> com.example.data.CompatibilityStatus.VERIFIED
            ServerStatus.WORLD_PROVISIONALLY_LOADED -> com.example.data.CompatibilityStatus.WARNING
            ServerStatus.WORLD_LOAD_FAILED -> com.example.data.CompatibilityStatus.FAILED
            else -> com.example.data.CompatibilityStatus.UNKNOWN
        }

        val networkComp = when {
            authoritativeStatus == ServerStatus.PORT_MISMATCH -> com.example.data.CompatibilityStatus.FAILED
            networkInfo.minecraftVersion != null || authoritativeStatus in setOf(
                ServerStatus.NETWORK_READY,
                ServerStatus.ENGINE_READY,
                ServerStatus.WORLD_PROVISIONALLY_LOADED,
                ServerStatus.WORLD_VERIFIED,
                ServerStatus.ONLINE,
            ) ->
                com.example.data.CompatibilityStatus.VERIFIED
            else -> com.example.data.CompatibilityStatus.UNKNOWN
        }

        val snapshot = ActiveServerRuntimeState(
            serverId = serverId,
            sessionId = if (authoritativeStatus.canStart()) null else handle.sessionId,
            status = authoritativeStatus,
            terminationCause = cause,
            processAlive = alive,
            startedAtMillis = startedAt,
            reachedOnlineAtMillis = reachedOnlineAt,
            runtimeFailureClass = failureClass,
            port = handle.port,
            uptimeMillis = startedAt?.let { (System.currentTimeMillis() - it).coerceAtLeast(0L) },
            advertisedMinecraftVersion = networkInfo.minecraftVersion,
            advertisedProtocol = networkInfo.protocol,
            worldCompatibility = worldComp,
            networkCompatibility = networkComp
        )
        runtimeStateCache[serverId] = snapshot
        return snapshot
    }

    fun getAllRuntimeSnapshots(serverIds: Collection<String>): Map<String, ActiveServerRuntimeState> =
        serverIds.associateWith(::getRuntimeSnapshot)

    fun getProcessId(serverId: String): Long? = runtimes[serverId]?.engine?.getProcessId()
    fun getProcessId(): Long? = selectedProfile()?.id?.let(::getProcessId)

    fun getStartedAtMillis(serverId: String): Long? = runtimes[serverId]?.engine?.getStartedAtMillis()
    fun getStartedAtMillis(): Long? = selectedProfile()?.id?.let(::getStartedAtMillis)

    fun getStatus(serverId: String): ServerStatus = getRuntimeSnapshot(serverId).status

    fun getCurrentStatus(): ServerStatus = selectedProfile()?.id?.let(::getStatus) ?: ServerStatus.STOPPED

    fun getRuntimeSessionId(serverId: String): String? = runtimes[serverId]?.sessionId

    /**
     * Verified-live ONLINE predicate for the scheduler: status ONLINE, process
     * alive, and an owned runtime session matching the snapshot session id.
     */
    fun isRuntimeVerifiedOnline(serverId: String): Boolean {
        val handle = runtimes[serverId] ?: return false
        val snapshot = getRuntimeSnapshot(serverId)
        return snapshot.status == ServerStatus.ONLINE &&
            snapshot.processAlive &&
            snapshot.sessionId != null &&
            snapshot.sessionId == handle.sessionId
    }

    fun getVerifiedRuntimeSessionId(serverId: String): String? =
        if (isRuntimeVerifiedOnline(serverId)) runtimes[serverId]?.sessionId else null

    fun getRuntimePort(serverId: String): Int? =
        runtimes[serverId]?.port ?: sleepingServers[serverId]?.profile?.port

    private fun selectedRuntime(): RuntimeHandle? = selectedProfile()?.id?.let(runtimes::get)

    private fun releaseStartReservation(serverId: String, sessionId: String, port: Int, transport: PortTransport) {
        portReservations.release(serverId, sessionId, port, transport)
    }

    fun close() {
        wakeWatchdogs.values.forEach { it.cancel() }
        wakeWatchdogs.clear()
        wakeInProgress.clear()
        sleepTransitions.clear()
        sleepListeners.values.toList().forEach { runCatching { it.stop() } }
        sleepListeners.clear()
        sleepingServers.clear()
        sleepScope.cancel()
        idleSleepController.clear()
        sleepProbeCaches.clear()
        saveWaiters.values.flatten().forEach { it.complete(false) }
        saveWaiters.clear()
        commandRouter.clear()
        restartDispatches.clear()
        runtimes.values.toList().forEach { handle ->
            handle.tunnelManager.close()
            handle.engine.close()
            releaseStartReservation(handle.serverId, handle.sessionId, handle.port, handle.transport)
        }
        runtimes.clear()
        playerTrackers.clear()
        portReservations.clear()
    }

    private data class AdvertisedNetworkInfo(
        val minecraftVersion: String?,
        val protocol: Int?,
    )

    private fun ServerEngine.advertisedNetworkInfo(): AdvertisedNetworkInfo {
        return when (val snapshot = getNetworkSnapshot()) {
            is BedrockNetworkSnapshot ->
                AdvertisedNetworkInfo(
                    snapshot.ping.minecraftVersion,
                    snapshot.ping.protocol,
                )

            is JavaNetworkSnapshot ->
                AdvertisedNetworkInfo(
                    snapshot.versionName,
                    snapshot.protocol,
                )

            null -> AdvertisedNetworkInfo(null, null)
        }
    }

    companion object {
        private const val PLAYER_LIST_FOLLOW_UP_TIMEOUT_MS = 5_000L
        private const val STALE_PLAYER_TIMEOUT_MS = 120_000L
        private val SAVE_COMPLETE = Regex(
            "(?:save(?:d| complete)|worlds? saved|saving.*done|all worlds.*saved)",
            RegexOption.IGNORE_CASE,
        )
    }

}
