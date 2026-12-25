package com.example.notifications

/**
 * F40 / Anvil H1/h + H1/j join-notification batching and 10-minute name dedupe.
 *
 * - Repeated joins by the same lowercase name within 10 minutes are suppressed;
 *   every join updates the timestamp (sliding window), matching Anvil's put-before-check.
 * - Names are deduplicated case-insensitively inside the pending 4-second batch.
 * - [enqueue] returns true only on the 0-to-1 transition so the caller schedules one
 *   4-second flush without extending the timer for later joins.
 * - First-time wording is only selected for a single-name batch whose join increased
 *   the online roster and was not quieted.
 */
class JoinNotificationBatcher(
    private val windowMs: Long = 600_000L,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Batch(
        val serverId: String,
        val serverName: String,
        val playerNames: List<String>,
        val firstTime: Boolean,
    )

    private data class Pending(
        var serverName: String,
        val names: MutableList<String> = mutableListOf(),
        val firstTimeNames: MutableSet<String> = mutableSetOf(),
    )

    private val lastNotifiedByServer = mutableMapOf<String, MutableMap<String, Long>>()
    private val pendingByServer = mutableMapOf<String, Pending>()

    /** Returns true when the caller must schedule the 4-second flush for [serverId]. */
    @Synchronized
    fun enqueue(
        serverId: String,
        serverName: String,
        playerName: String,
        countIncreased: Boolean,
        quietMilestones: Boolean = false,
    ): Boolean {
        val now = clock()
        val key = playerName.lowercase()
        val seen = lastNotifiedByServer.getOrPut(serverId) { mutableMapOf() }
        val previous = seen[key]
        seen[key] = now
        if (previous != null && now - previous < windowMs) return false

        val existing = pendingByServer[serverId]
        if (existing != null && existing.names.any { it.equals(playerName, ignoreCase = true) }) {
            return false
        }
        val batch = existing ?: Pending(serverName).also { pendingByServer[serverId] = it }
        batch.serverName = serverName
        batch.names += playerName
        if (countIncreased && !quietMilestones) batch.firstTimeNames += key
        return existing == null
    }

    @Synchronized
    fun flush(serverId: String): Batch? {
        val batch = pendingByServer.remove(serverId) ?: return null
        if (batch.names.isEmpty()) return null
        val firstTime = batch.names.size == 1 &&
            batch.firstTimeNames.contains(batch.names.single().lowercase())
        return Batch(serverId, batch.serverName, batch.names.toList(), firstTime)
    }

    @Synchronized
    fun clear(serverId: String? = null) {
        if (serverId == null) {
            lastNotifiedByServer.clear()
            pendingByServer.clear()
        } else {
            lastNotifiedByServer.remove(serverId)
            pendingByServer.remove(serverId)
        }
    }
}
