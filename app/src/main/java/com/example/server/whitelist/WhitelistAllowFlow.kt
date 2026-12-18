package com.example.server.whitelist

import com.example.data.WhitelistEntry
import java.io.File
import java.util.Locale

/**
 * Direct port of Anvil MC's `JarServerService` `JAR_ACTION_WHITELIST_ALLOW`
 * branch (smali ~4844–5370), including the `H1/z` validators it uses.
 *
 * Semantics:
 *  - With a player UUID (Bedrock/Floodgate join request): validate the name with
 *    `^[^\s\p{Cntrl}\\"]{1,16}$` (`H1/z.k`) and the UUID with the full dashed-UUID
 *    regex (`H1/z.l`); lowercase the UUID (Locale.ROOT), write whitelist.json
 *    directly, then issue console `whitelist reload`.
 *  - Without a UUID: validate the Java player name with `^[A-Za-z0-9_]{1,16}$`
 *    (`H1/z.f`). If server.properties has an explicit `online-mode=false`
 *    (`T4/c.t` == Boolean.FALSE; null does NOT qualify), derive the offline
 *    UUID (`WhitelistEntry.offlineUuidForName`) and write whitelist.json +
 *    `whitelist reload`. Otherwise issue console `whitelist add <name>` and let
 *    the server resolve the UUID itself.
 *  - Any validation or write failure: no commands, no success log.
 *
 * Branding adaptation: Anvil's success log prefix "[Anvil]" becomes "[MineHost]";
 * the message body is unchanged.
 */
object WhitelistAllowFlow {

    const val CONSOLE_WHITELIST_RELOAD = "whitelist reload"

    /** `H1/z.k` — join-request player name (allows Floodgate-style names with dots etc.). */
    private val JOIN_REQUEST_NAME_REGEX = Regex("""^[^\s\p{Cntrl}\\"]{1,16}$""")

    /** `H1/z.l` — dashed UUID. */
    private val UUID_REGEX =
        Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

    /** `H1/z.f` — vanilla Java player name. */
    private val JAVA_NAME_REGEX = Regex("^[A-Za-z0-9_]{1,16}$")

    data class Outcome(
        /** True when the player was added (file write succeeded or console add was chosen). */
        val allowed: Boolean,
        /** Console commands the caller must dispatch to the running server, in order. */
        val consoleCommands: List<String> = emptyList(),
        /** Success log line to emit after the commands succeed; null when not allowed. */
        val successLog: String? = null,
    )

    fun allowPlayer(playerName: String, playerUuid: String?, serverDir: File): Outcome {
        val whitelistJson = File(serverDir, "whitelist.json")

        if (playerUuid != null) {
            if (!JOIN_REQUEST_NAME_REGEX.matches(playerName)) return Outcome(allowed = false)
            if (!UUID_REGEX.matches(playerUuid)) return Outcome(allowed = false)
            val normalizedUuid = playerUuid.lowercase(Locale.ROOT)
            if (!WhitelistFileStore.addEntry(playerName, normalizedUuid, whitelistJson)) {
                return Outcome(allowed = false)
            }
            return Outcome(
                allowed = true,
                consoleCommands = listOf(CONSOLE_WHITELIST_RELOAD),
                successLog = successLog(playerName),
            )
        }

        if (!JAVA_NAME_REGEX.matches(playerName)) return Outcome(allowed = false)
        return if (WhitelistFileStore.readOnlineMode(serverDir) == false) {
            val offlineUuid = WhitelistEntry.offlineUuidForName(playerName)
            if (!WhitelistFileStore.addEntry(playerName, offlineUuid, whitelistJson)) {
                Outcome(allowed = false)
            } else {
                Outcome(
                    allowed = true,
                    consoleCommands = listOf(CONSOLE_WHITELIST_RELOAD),
                    successLog = successLog(playerName),
                )
            }
        } else {
            Outcome(
                allowed = true,
                consoleCommands = listOf("whitelist add $playerName"),
                successLog = successLog(playerName),
            )
        }
    }

    private fun successLog(name: String): String =
        "[MineHost] Added $name to the whitelist, they can join now"
}
