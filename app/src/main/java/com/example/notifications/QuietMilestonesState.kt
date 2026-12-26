package com.example.notifications

/**
 * F40 / Anvil `H1/n.p` (`LiveState.quietMilestones`): runtime-only, per-live-session flag.
 *
 * Anvil stores this on the live session state (`H1/n`), not on `ServerData`/the server
 * profile. `H1/i` sets it true when a live session is seeded from existing player data
 * (restored/attached session), and `H1/h` reads it so a join in that session is not
 * labelled "joined for the first time" in the batched notification copy.
 *
 * A fresh start resets the server's flag so first joins on a newly started session keep
 * the normal first-time copy. State is cleared when the session leaves the live state.
 */
class QuietMilestonesState {
    private val quietServers = mutableSetOf<String>()

    @Synchronized
    fun markRestoredSession(serverId: String) {
        quietServers += serverId
    }

    @Synchronized
    fun reset(serverId: String) {
        quietServers -= serverId
    }

    @Synchronized
    fun isQuiet(serverId: String): Boolean = serverId in quietServers

    @Synchronized
    fun clear() {
        quietServers.clear()
    }
}
