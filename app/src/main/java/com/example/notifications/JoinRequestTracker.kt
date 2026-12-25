package com.example.notifications

/**
 * F41a / Anvil A-115 join-request dedupe: a player name is shown once per 10 minutes, and at
 * most five distinct unexpired names are tracked per server. (Anvil's 30-second window belongs
 * to its Floodgate UUID mapping cache, not to join-request dedupe.)
 */
class JoinRequestTracker(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxEntriesPerServer: Int = DEFAULT_MAX_ENTRIES,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val entriesByServer = mutableMapOf<String, LinkedHashMap<String, Long>>()

    @Synchronized
    fun shouldNotify(serverId: String, playerName: String): Boolean {
        val now = clock()
        val entries = entriesByServer.getOrPut(serverId) { LinkedHashMap() }
        val iterator = entries.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (now - entry.value >= windowMs) iterator.remove()
        }
        val key = playerName.lowercase()
        if (entries.containsKey(key)) return false
        if (entries.size >= maxEntriesPerServer) return false
        entries[key] = now
        return true
    }

    @Synchronized
    fun clear(serverId: String? = null) {
        if (serverId == null) entriesByServer.clear() else entriesByServer.remove(serverId)
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 600_000L
        const val DEFAULT_MAX_ENTRIES = 5
    }
}
