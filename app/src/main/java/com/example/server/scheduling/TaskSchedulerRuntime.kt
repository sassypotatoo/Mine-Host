package com.example.server.scheduling

import android.content.Context
import android.util.Log
import com.example.backup.BackupManagerV2
import com.example.data.ActiveServerRuntimeState
import com.example.data.ServerProfile
import com.example.data.ServerProfileRepository
import com.example.data.ServerRuntimeEvent
import com.example.server.ServerManager
import com.example.server.ServerStatus
import com.example.server.players.PlayerStateProvider
import com.example.server.version.EngineVersionCatalogRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Engine capability mapping used by the production scheduler callbacks.
 *
 * Java Edition engines accept `save-all` and modern JSON tellraw. Bedrock engines
 * use legacy rawtext tellraw and do not advertise the Java `save-all` capability.
 * Backup capability is derived from the real local server directory; no fabricated
 * capability is returned for a missing profile/directory.
 */
object EngineSchedulerCapabilities {
    private val JAVA_ENGINE_IDS = setOf(
        "java_paper",
        "java_vanilla",
        "java_fabric",
        "java_forge",
        "java_neoforge",
    )

    private val BEDROCK_ENGINE_IDS = setOf(
        "bedrock_power_nukkit_x",
        "bedrock_power_nukkit_x_experimental",
        "bedrock_power_nukkit",
        "bedrock_nukkit",
        "bedrock_cloudburst_nukkit",
        "nukkit-mot",
    )

    fun isJavaEngine(engineId: String?): Boolean =
        engineId != null && (engineId in JAVA_ENGINE_IDS || engineId.startsWith("java_"))

    fun supportsSaveAll(engineId: String?): Boolean = isJavaEngine(engineId)

    fun isLegacyTellraw(engineId: String?): Boolean =
        engineId != null && engineId.isNotBlank() &&
            (engineId in BEDROCK_ENGINE_IDS || !isJavaEngine(engineId))

    fun supportsBackup(profile: ServerProfile?): Boolean {
        if (profile == null) return false
        if (profile.serverDirectory.isBlank()) return false
        return runCatching { File(profile.serverDirectory).isDirectory }.getOrDefault(false)
    }
}

/**
 * Boundary between the scheduler runtime owner and MineHost's real components.
 * Production uses [ServerManagerSchedulerBackend]; tests use a recording double
 * to prove every callback is routed without placeholder values.
 */
interface TaskSchedulerBackend {
    fun emitLog(serverId: String, message: String)
    fun sendCommand(serverId: String, command: String): Boolean
    fun restartServer(serverId: String): Boolean
    suspend fun createBackup(serverId: String): Boolean

    fun profiles(): List<ServerProfile>
    fun serverStatus(serverId: String): ServerStatus
    fun runtimeSessionId(serverId: String): String?
    fun isVerifiedOnline(serverId: String): Boolean
    fun playerCount(serverId: String): Int?
    fun startedAt(serverId: String): Long?
    fun supportsSaveAll(serverId: String): Boolean
    fun supportsBackup(serverId: String): Boolean
    fun isLegacyTellraw(serverId: String): Boolean

    fun addStatusListener(listener: (ServerRuntimeEvent) -> Unit)
    fun removeStatusListener(listener: (ServerRuntimeEvent) -> Unit)
    fun runtimeSnapshots(serverIds: Collection<String>): Map<String, ActiveServerRuntimeState>
}

class ServerManagerSchedulerBackend(
    private val serverManager: ServerManager,
    private val profileRepository: ServerProfileRepository,
    private val catalogRepository: EngineVersionCatalogRepository? = null,
) : TaskSchedulerBackend {

    private fun profile(serverId: String): ServerProfile? =
        profileRepository.profiles.value.firstOrNull { it.id == serverId }

    override fun emitLog(serverId: String, message: String) {
        serverManager.emitConsoleLine(serverId, message)
    }

    override fun sendCommand(serverId: String, command: String): Boolean =
        serverManager.sendCommandResult(serverId, command)

    override fun restartServer(serverId: String): Boolean =
        serverManager.restartServerWithResult(serverId)

    override suspend fun createBackup(serverId: String): Boolean = withContext(Dispatchers.IO) {
        val profile = profile(serverId)
        if (profile == null) {
            emitLog(serverId, "[Anvil] Scheduled backup failed: server profile not found.")
            return@withContext false
        }
        val root = runCatching { File(profile.serverDirectory).canonicalFile }.getOrNull()
        if (root == null || !root.isDirectory) {
            emitLog(serverId, "[Anvil] Scheduled backup failed: server directory is unavailable.")
            return@withContext false
        }
        val metadata = BackupManagerV2.Metadata(
            serverUuid = profile.id,
            engineId = profile.engineId,
            engineVersionId = profile.engineVersionId,
            javaVersion = catalogRepository?.findVersion(profile.engineVersionId)?.runtimeJavaVersion ?: 17,
            levelName = profile.levelName,
            backupUid = profile.backupUid,
            serverName = profile.name,
        )
        val creation = runCatching {
            BackupManagerV2(root).createWithResult(metadata, "scheduled-backup")
        }.getOrElse { error ->
            Log.e(TAG, "Scheduled backup threw for $serverId", error)
            emitLog(serverId, "[Anvil] Scheduled backup failed: ${error.message ?: "unknown error"}")
            return@withContext false
        }
        if (!creation.result.success) {
            emitLog(serverId, "[Anvil] Scheduled backup failed: ${creation.result.message}")
        }
        creation.result.success
    }

    override fun profiles(): List<ServerProfile> = profileRepository.profiles.value

    override fun serverStatus(serverId: String): ServerStatus = serverManager.getStatus(serverId)

    override fun runtimeSessionId(serverId: String): String? = serverManager.getRuntimeSessionId(serverId)

    override fun isVerifiedOnline(serverId: String): Boolean =
        serverManager.isRuntimeVerifiedOnline(serverId)

    override fun playerCount(serverId: String): Int? {
        if (!serverManager.isPlayerTrackingAvailable(serverId)) return null
        val state = PlayerStateProvider.getState(serverId).value
        return if (state.isTrackingAvailable) state.onlineNames.size else null
    }

    override fun startedAt(serverId: String): Long? = serverManager.getStartedAtMillis(serverId)

    override fun supportsSaveAll(serverId: String): Boolean =
        EngineSchedulerCapabilities.supportsSaveAll(profile(serverId)?.engineId)

    override fun supportsBackup(serverId: String): Boolean =
        EngineSchedulerCapabilities.supportsBackup(profile(serverId))

    override fun isLegacyTellraw(serverId: String): Boolean =
        EngineSchedulerCapabilities.isLegacyTellraw(profile(serverId)?.engineId)

    override fun addStatusListener(listener: (ServerRuntimeEvent) -> Unit) {
        serverManager.addStatusListener(listener)
    }

    override fun removeStatusListener(listener: (ServerRuntimeEvent) -> Unit) {
        serverManager.removeStatusListener(listener)
    }

    override fun runtimeSnapshots(serverIds: Collection<String>): Map<String, ActiveServerRuntimeState> =
        serverManager.getAllRuntimeSnapshots(serverIds)

    private companion object {
        const val TAG = "ServerManagerScheduler"
    }
}

/**
 * Application-scoped owner of the single [TaskScheduler].
 *
 * Registers the lifecycle listener before any runtime start path can emit
 * events, reconciles existing runtime snapshots, processes duplicate/terminal
 * events idempotently, and keeps the ticker inactive unless at least one server
 * is verified ONLINE with an owned live runtime session.
 */
class TaskSchedulerRuntime(
    context: Context,
    scope: CoroutineScope,
    private val backend: TaskSchedulerBackend,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lock = Any()
    private val verifiedSessions = linkedMapOf<String, String>()

    private val callbacks = object : TaskScheduler.TaskSchedulerCallbacks {
        override fun onLog(serverId: String, message: String) {
            backend.emitLog(serverId, message)
        }

        override fun sendCommand(serverId: String, command: String) {
            backend.sendCommand(serverId, command)
        }

        override fun dispatchCommand(serverId: String, command: String): Boolean =
            backend.sendCommand(serverId, command)

        override fun restartServer(serverId: String) {
            backend.restartServer(serverId)
        }

        override fun requestRestart(serverId: String): Boolean =
            backend.restartServer(serverId)

        override suspend fun createBackup(serverId: String) {
            backend.createBackup(serverId)
        }

        override suspend fun createBackupWithResult(serverId: String): Boolean =
            backend.createBackup(serverId)

        override fun getProfiles(): List<ServerProfile> = backend.profiles()

        override fun getServerStatus(serverId: String): ServerStatus =
            backend.serverStatus(serverId)

        override fun getPlayerCount(serverId: String): Int? =
            backend.playerCount(serverId)

        override fun getServerStartedAt(serverId: String): Long? =
            backend.startedAt(serverId)

        override fun supportsSaveAll(serverId: String): Boolean =
            backend.supportsSaveAll(serverId)

        override fun supportsBackup(serverId: String): Boolean =
            backend.supportsBackup(serverId)

        override fun isLegacyTellraw(serverId: String): Boolean =
            backend.isLegacyTellraw(serverId)

        override fun getRuntimeSessionId(serverId: String): String? =
            backend.runtimeSessionId(serverId)

        override fun isRuntimeVerifiedOnline(serverId: String): Boolean =
            backend.isVerifiedOnline(serverId)
    }

    val scheduler: TaskScheduler = TaskScheduler(context, scope, dispatcher, callbacks)

    private val statusListener: (ServerRuntimeEvent) -> Unit = { event ->
        onRuntimeEvent(event)
    }

    init {
        // Listener is attached before any runtime start path can emit events.
        backend.addStatusListener(statusListener)
        reconcile()
    }

    /**
     * Reconcile persisted/existing runtime snapshots. Must be called after
     * profiles load and may be called repeatedly; duplicate snapshots are
     * idempotent and never start a second ticker or chain.
     */
    fun reconcile() {
        val serverIds = runCatching { backend.profiles().map { it.id } }.getOrElse { emptyList() }
        if (serverIds.isEmpty()) {
            clearVerifiedSessions(emptyMap())
            return
        }
        val snapshots = runCatching { backend.runtimeSnapshots(serverIds) }.getOrElse { emptyMap() }
        synchronized(lock) {
            val previous = verifiedSessions.toMap()
            val next = linkedMapOf<String, String>()
            for ((serverId, snapshot) in snapshots) {
                val sessionId = snapshot.sessionId
                if (snapshot.status == ServerStatus.ONLINE &&
                    snapshot.processAlive &&
                    !sessionId.isNullOrBlank() &&
                    runCatching { backend.isVerifiedOnline(serverId) }.getOrDefault(false)
                ) {
                    val liveSession = runCatching { backend.runtimeSessionId(serverId) }.getOrNull()
                    if (liveSession == null || liveSession == sessionId) {
                        next[serverId] = sessionId
                    }
                }
            }
            // A concurrent in-flight ONLINE event may have arrived after the
            // snapshot was read. Keep it when the backend still proves it live.
            for ((serverId, oldSession) in previous) {
                if (next[serverId] != null) continue
                val stillVerified = runCatching { backend.isVerifiedOnline(serverId) }.getOrDefault(false)
                val liveSession = runCatching { backend.runtimeSessionId(serverId) }.getOrNull()
                if (stillVerified && (liveSession == null || liveSession == oldSession)) {
                    next[serverId] = oldSession
                }
            }
            verifiedSessions.clear()
            verifiedSessions.putAll(next)

            val invalidated = previous.entries
                .filter { (serverId, oldSession) -> next[serverId] != oldSession }
                .map { it.key to it.value }
            invalidateRemovedSnapshots(invalidated, snapshots)
        }
        updateTicker()
    }

    private fun clearVerifiedSessions(snapshots: Map<String, ActiveServerRuntimeState>) {
        synchronized(lock) {
            if (verifiedSessions.isEmpty()) return
            val invalidated = verifiedSessions.toList()
            verifiedSessions.clear()
            invalidateRemovedSnapshots(invalidated, snapshots)
        }
        updateTicker()
    }

    private fun invalidateRemovedSnapshots(
        invalidated: List<Pair<String, String>>,
        snapshots: Map<String, ActiveServerRuntimeState>,
    ) {
        for ((serverId, oldSession) in invalidated) {
            val status = snapshots[serverId]?.status ?: ServerStatus.STOPPED
            scheduler.onRuntimeStatus(serverId, oldSession, status)
        }
    }

    /**
     * Single serialized event handler. Duplicate ONLINE events for the same
     * server/session are idempotent; old-session events cannot remove or cancel
     * newer session ownership.
     */
    internal fun onRuntimeEvent(event: ServerRuntimeEvent) {
        var invalidateChain = false
        synchronized(lock) {
            val liveSession = runCatching { backend.runtimeSessionId(event.serverId) }.getOrNull()
            if (event.status == ServerStatus.ONLINE) {
                val verifiedNow = event.processAlive &&
                    event.sessionId.isNotBlank() &&
                    (liveSession == null || liveSession == event.sessionId) &&
                    runCatching { backend.isVerifiedOnline(event.serverId) }.getOrDefault(false)
                if (verifiedNow) {
                    // Never let a stale session overwrite a different live session.
                    val existing = verifiedSessions[event.serverId]
                    if (existing == null || existing == event.sessionId) {
                        verifiedSessions[event.serverId] = event.sessionId
                    }
                }
            } else {
                val existing = verifiedSessions[event.serverId]
                when {
                    existing == null -> {
                        // No verified online session tracked; still let the scheduler
                        // drop a chain only if the event matches its exact session.
                        invalidateChain = true
                    }
                    existing == event.sessionId -> {
                        verifiedSessions.remove(event.serverId)
                        invalidateChain = true
                    }
                    else -> {
                        // Stale event for an older session: ignore.
                    }
                }
            }
        }
        if (invalidateChain) {
            scheduler.onRuntimeStatus(event.serverId, event.sessionId, event.status)
        }
        updateTicker()
    }

    private fun updateTicker() {
        val hasVerifiedOnline = synchronized(lock) { verifiedSessions.isNotEmpty() }
        if (hasVerifiedOnline) {
            scheduler.resumeTicker()
        } else {
            scheduler.pauseTicker()
        }
    }

    internal fun verifiedOnlineServerIds(): Set<String> =
        synchronized(lock) { verifiedSessions.keys.toSet() }

    fun close() {
        backend.removeStatusListener(statusListener)
        scheduler.stop()
    }
}
