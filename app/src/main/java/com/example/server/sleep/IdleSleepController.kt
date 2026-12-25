package com.example.server.sleep

import java.util.concurrent.ConcurrentHashMap

/**
 * Pure idle-sleep timing policy recovered from Anvil's `O1.k.a` probe loop:
 *  - a non-null probe with `online > 0` resets the empty timer
 *  - a non-null probe with `online == 0` starts/advances it
 *  - a failed probe (`null`) changes nothing
 *  - once `now - emptySince >= idleSleepMinutes * 60_000` the server should sleep
 *
 * Time is injected so threshold behavior is deterministic in unit tests.
 */
class IdleSleepController(
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private data class Tracker(
        var thresholdMs: Long = 0L,
        var emptySince: Long? = null,
    )

    private val trackers = ConcurrentHashMap<String, Tracker>()

    fun reset(serverId: String) {
        trackers.remove(serverId)
    }

    fun clear() {
        trackers.clear()
    }

    fun emptySince(serverId: String): Long? = trackers[serverId]?.emptySince

    /**
     * Evaluates one probe outcome for [serverId]. Returns true exactly when the server
     * has been continuously empty for at least [thresholdMs] (when threshold > 0).
     */
    fun evaluate(serverId: String, onlinePlayers: Int?, thresholdMs: Long): Boolean {
        if (onlinePlayers == null || thresholdMs <= 0L) return false
        val now = nowMs()
        val tracker = trackers.getOrPut(serverId) { Tracker(thresholdMs) }
        synchronized(tracker) {
            // Anvil recreates its tracker when the configured threshold changes, which
            // restarts the empty-duration window.
            if (tracker.thresholdMs != thresholdMs) {
                tracker.thresholdMs = thresholdMs
                tracker.emptySince = null
            }
            if (onlinePlayers > 0) {
                tracker.emptySince = null
                return false
            }
            val since = tracker.emptySince ?: now.also { tracker.emptySince = it }
            return now - since >= thresholdMs
        }
    }

    companion object {
        const val POLL_INTERVAL_MS = 20_000L

        fun thresholdMs(minutes: Int?): Long {
            val safe = minutes ?: 0
            return if (safe <= 0) 0L else safe.toLong() * 60_000L
        }

        fun isEnabled(minutes: Int?): Boolean = (minutes ?: 0) > 0

        /**
         * Anvil suppression rules: disabled threshold, pre-generation for the same server,
         * an active benchmark, or pending BentoBox gamemode setup all keep the server awake.
         */
        fun isSuppressed(
            idleSleepMinutes: Int?,
            pregenRunning: Boolean,
            benchmarkActive: Boolean,
            bentoboxSetupPending: Boolean,
        ): Boolean =
            !isEnabled(idleSleepMinutes) || pregenRunning || benchmarkActive || bentoboxSetupPending
    }
}
