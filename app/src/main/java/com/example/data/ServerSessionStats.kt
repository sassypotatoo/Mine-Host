package com.example.data

import android.content.Context
import android.util.Log
import com.example.server.updates.AtomicJsonFileStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Persisted per-server offline stats (recovered H1/p.b last online, H1/p.c peak). */
data class ServerSessionStats(
    val lastOnlineAtMillis: Long = 0L,
    val peakPlayers: Int = 0,
)

/** Pure merge rules for the offline stats card so they are JVM-testable. */
object ServerSessionStatsLogic {
    fun recordStopped(current: ServerSessionStats?, atMillis: Long): ServerSessionStats {
        val base = current ?: ServerSessionStats()
        if (atMillis <= 0L || atMillis <= base.lastOnlineAtMillis) return base
        return base.copy(lastOnlineAtMillis = atMillis)
    }

    fun recordObservedPlayers(current: ServerSessionStats?, onlineCount: Int): ServerSessionStats {
        val base = current ?: ServerSessionStats()
        if (onlineCount <= base.peakPlayers) return base
        return base.copy(peakPlayers = onlineCount)
    }

    fun remove(current: Map<String, ServerSessionStats>, serverId: String): Map<String, ServerSessionStats> =
        if (current.containsKey(serverId)) current - serverId else current
}

/**
 * Crash-safe local history for the recovered dashboard offline stats card.
 *
 * Only real events are recorded: the moment an ONLINE server leaves ONLINE, and the highest
 * concurrent player count observed from MineHost's authoritative player roster. Nothing is
 * fabricated for servers that have never run.
 */
class ServerSessionStatsStore(context: Context) {
    private val serversDir = File(context.applicationContext.filesDir, "servers").apply { mkdirs() }
    private val store = AtomicJsonFileStore(File(serversDir, FILE_NAME))
    private val mutex = Mutex()

    private val _stats = MutableStateFlow<Map<String, ServerSessionStats>>(emptyMap())
    val stats: StateFlow<Map<String, ServerSessionStats>> = _stats.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val loaded = readLocked()
            val inMemory = _stats.value
            _stats.value = if (inMemory.isEmpty()) loaded else loaded + inMemory
        }
    }

    suspend fun recordServerStopped(serverId: String, atMillis: Long) = update { current ->
        val existing = current[serverId]
        val updated = ServerSessionStatsLogic.recordStopped(existing, atMillis)
        if (updated == existing) current else current + (serverId to updated)
    }

    suspend fun recordOnlinePlayers(serverId: String, onlineCount: Int) = update { current ->
        val existing = current[serverId]
        val updated = ServerSessionStatsLogic.recordObservedPlayers(existing, onlineCount)
        if (updated == existing) current else current + (serverId to updated)
    }

    suspend fun remove(serverId: String) = update { current ->
        ServerSessionStatsLogic.remove(current, serverId)
    }

    private suspend fun update(
        transform: (Map<String, ServerSessionStats>) -> Map<String, ServerSessionStats>,
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _stats.value
            val next = transform(current)
            if (next != current) {
                _stats.value = next
                writeLocked(next)
            }
        }
    }

    private fun readLocked(): Map<String, ServerSessionStats> {
        val raw = when (val result = store.loadRaw()) {
            is StorageResult.Success -> result.value
            is StorageResult.Recovered -> result.value
            is StorageResult.Missing -> return emptyMap()
            is StorageResult.Corrupt -> {
                Log.w(TAG, "Session stats unreadable: ${result.warning}")
                return emptyMap()
            }
            is StorageResult.Failure -> {
                Log.w(TAG, "Session stats load failed: ${result.message}")
                return emptyMap()
            }
        }
        return runCatching {
            val root = JSONObject(raw)
            val servers = root.optJSONObject(KEY_SERVERS) ?: return emptyMap()
            val parsed = linkedMapOf<String, ServerSessionStats>()
            servers.keys().forEach { serverId ->
                val entry = servers.optJSONObject(serverId) ?: return@forEach
                val lastOnline = entry.optLong(KEY_LAST_ONLINE, 0L).coerceAtLeast(0L)
                val peak = entry.optInt(KEY_PEAK, 0).coerceAtLeast(0)
                if (lastOnline > 0L || peak > 0) {
                    parsed[serverId] = ServerSessionStats(lastOnline, peak)
                }
            }
            parsed
        }.getOrElse {
            Log.w(TAG, "Session stats JSON invalid: ${it.message}")
            emptyMap()
        }
    }

    private fun writeLocked(stats: Map<String, ServerSessionStats>) {
        val servers = JSONObject()
        stats.forEach { (serverId, item) ->
            servers.put(
                serverId,
                JSONObject()
                    .put(KEY_LAST_ONLINE, item.lastOnlineAtMillis)
                    .put(KEY_PEAK, item.peakPlayers),
            )
        }
        val payload = JSONObject()
            .put(KEY_VERSION, 1)
            .put(KEY_SERVERS, servers)
            .toString()
        val result = store.save(payload)
        if (result !is StorageResult.Success) {
            val message = (result as? StorageResult.Failure)?.message
                ?: (result as? StorageResult.Corrupt)?.warning
                ?: "unknown storage error"
            Log.w(TAG, "Failed to persist session stats: $message")
        }
    }

    private companion object {
        const val TAG = "ServerSessionStats"
        const val FILE_NAME = "session_stats.json"
        const val KEY_VERSION = "version"
        const val KEY_SERVERS = "servers"
        const val KEY_LAST_ONLINE = "lastOnlineAtMillis"
        const val KEY_PEAK = "peakPlayers"
    }
}
