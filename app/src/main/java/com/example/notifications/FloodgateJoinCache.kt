package com.example.notifications

import java.util.Locale

/**
 * F40/F41a / Anvil H1/g Floodgate login cache: remembers Floodgate Java account/UUID
 * pairs seen in the last 30 seconds (max 20 per server) so a Bedrock whitelist
 * rejection can be mapped back to the real Java name and Floodgate UUID.
 */
class FloodgateJoinCache(
    private val windowMs: Long = DEFAULT_WINDOW_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Entry(val javaName: String, val uuid: String)

    private data class Cached(val javaName: String, val uuid: String, val timestamp: Long)

    private val entriesByServer = mutableMapOf<String, ArrayDeque<Cached>>()

    @Synchronized
    fun record(serverId: String, javaName: String, uuid: String) {
        val now = clock()
        val entries = entriesByServer.getOrPut(serverId) { ArrayDeque() }
        prune(entries, now)
        while (entries.size >= maxEntries) entries.removeFirst()
        entries.addLast(Cached(javaName, uuid.lowercase(Locale.ROOT), now))
    }

    @Synchronized
    fun findJavaName(serverId: String, gamertag: String): Entry? {
        val entries = entriesByServer[serverId] ?: return null
        prune(entries, clock())
        val normalized = gamertag.replace(' ', '_')
        return entries.asReversed()
            .firstOrNull { entry -> matchesJavaName(entry.javaName, normalized) }
            ?.let { Entry(it.javaName, it.uuid) }
    }

    @Synchronized
    fun clear(serverId: String? = null) {
        if (serverId == null) entriesByServer.clear() else entriesByServer.remove(serverId)
    }

    private fun prune(entries: ArrayDeque<Cached>, now: Long) {
        while (entries.firstOrNull()?.let { now - it.timestamp > windowMs } == true) {
            entries.removeFirst()
        }
    }

    private fun matchesJavaName(javaName: String, normalizedGamertag: String): Boolean {
        // Safe deviation from Anvil H1/g: its IntRange is inclusive at javaName.length(),
        // which makes any 16-char Java name match every gamertag. Keeping the bound
        // exclusive still supports prefix/truncation matching without false mappings.
        for (prefixLength in 0 until javaName.length) {
            if ((javaName.take(prefixLength) + normalizedGamertag).take(16) == javaName) return true
        }
        return false
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 30_000L
        const val DEFAULT_MAX_ENTRIES = 20
    }
}
