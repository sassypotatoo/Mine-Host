package com.example.server.scheduling

/**
 * Direct port of Anvil MC's player join/disconnect log-line detection
 * (`H1/z` regexes b/h/i and their named capture groups), used by the scheduled
 * task engine's `onlyWithPlayers` guard to track live player count.
 *
 * Anvil detects:
 *   - Floodgate/Bedrock join: "Floodgate player who is logged in as <name> (<uuid>) joined"
 *   - disconnect announced by the server: "<name> has disconnected from the Java server because of <reason>"
 *   - "Disconnecting <name>: <reason>" / "<name> lost connection: <reason>"
 *
 * Color codes (§/&) are stripped from extracted names; names are matched
 * case-insensitively.
 */
sealed class PlayerEvent {
    data class Join(val name: String, val uuid: String? = null) : PlayerEvent()
    data class Leave(val name: String) : PlayerEvent()
    object None : PlayerEvent()
}

/**
 * Stateless line observer ported from Anvil `H1/z`. Feed raw server log lines;
 * returns a [PlayerEvent] when the line is a join or disconnect announcement.
 *
 * Usage for `onlyWithPlayers`: keep a running counter (Join +1, Leave −1,
 * floored at 0) and compare against 0 when a task is due.
 */
object LogPlayerTracker {

    /** `^Floodgate player who is logged in as (\S{1,16}) (<uuid>) joined$` — H1/z field i */
    private val FLOODGATE_JOIN = Regex(
        "^(?:\\[[^\\]]+\\]\\s*)?Floodgate player who is logged in as (\\S{1,16}) " +
            "([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}) joined\$",
    )

    /** "<name> has disconnected from the Java server because of <reason>" — H1/z field h */
    private val DISCONNECT_BECAUSE = Regex(
        "^(?:\\[[^\\]]+\\]\\s*)?(.+?) has disconnected from the Java server because of (.+)\$",
    )

    /** "Disconnecting <name>: <reason>" — H1/z field b */
    private val DISCONNECTING = Regex("^Disconnecting (.+?): (.+)\$")

    /** "<name> lost connection: <reason>" — H1/z field c */
    private val LOST_CONNECTION = Regex("^(.+?) lost connection: (.+)\$")

    /** §/& Minecraft color codes — H1/z field g */
    private val COLOR_CODE = Regex("[\\u00a7&][0-9a-fk-orA-FK-OR]")

    /** Trim surrounding matching quotes and unescape doubled quotes — port of H1/z.b's dequoting */
    private fun dequote(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.length >= 2 &&
            ((trimmed.first() == '\'' && trimmed.last() == '\'') ||
                (trimmed.first() == '"' && trimmed.last() == '"'))) {
            trimmed.substring(1, trimmed.length - 1).replace(if (trimmed.first() == '\'') "''" else "\"\"", trimmed.first().toString())
        } else trimmed
    }

    private fun stripColorCodes(name: String): String = COLOR_CODE.replace(name, "")

    fun observe(line: String): PlayerEvent {
        line.trim()
            .let { it ->
                FLOODGATE_JOIN.matchEntire(it)?.let { mt ->
                    return PlayerEvent.Join(
                        name = stripColorCodes(dequote(mt.groupValues[1])).trim(),
                        uuid = mt.groupValues[2],
                    )
                }
                DISCONNECT_BECAUSE.matchEntire(it)?.let { mt ->
                    return PlayerEvent.Leave(name = stripColorCodes(mt.groupValues[1]).trim())
                }
                DISCONNECTING.matchEntire(it)?.let { mt ->
                    return PlayerEvent.Leave(name = stripColorCodes(mt.groupValues[1]).trim())
                }
                LOST_CONNECTION.matchEntire(it)?.let { mt ->
                    return PlayerEvent.Leave(name = stripColorCodes(mt.groupValues[1]).trim())
                }
            }
        return PlayerEvent.None
    }
}
