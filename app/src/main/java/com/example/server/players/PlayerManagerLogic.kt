package com.example.server.players

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.example.R
import com.example.data.ServerEdition
import java.text.NumberFormat
import java.util.Locale

/** Player-manager filter order matches the recovered Anvil Filter enum (ONLINE, ALL, WHITELIST, ADMINS, BANNED). */
enum class PlayerFilter(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    ONLINE(R.string.players_filter_online, R.drawable.anvil_ic_circle_check_fill),
    ALL(R.string.players_filter_all, R.drawable.anvil_ic_person),
    WHITELIST(R.string.players_filter_whitelist, R.drawable.anvil_ic_check_box),
    ADMINS(R.string.players_filter_admins, R.drawable.anvil_ic_shield),
    BANNED(R.string.players_filter_banned, R.drawable.anvil_ic_block),
}

/** Recovered gamemode enum order and commands (survival, creative, adventure, spectator). */
enum class PlayerGameMode(
    val command: String,
    @StringRes val labelRes: Int,
) {
    SURVIVAL("survival", R.string.gamemode_survival),
    CREATIVE("creative", R.string.gamemode_creative),
    ADVENTURE("adventure", R.string.gamemode_adventure),
    SPECTATOR("spectator", R.string.gamemode_spectator);

    companion object {
        fun fromSaved(value: Int?): PlayerGameMode? = when (value) {
            0 -> SURVIVAL
            1 -> CREATIVE
            2 -> ADVENTURE
            3 -> SPECTATOR
            else -> null
        }
    }
}

data class PlayerPosition(
    val x: Double,
    val y: Double,
    val z: Double,
)

data class PlayerEntry(
    val name: String,
    val uuid: String?,
    val online: Boolean,
    val gameMode: PlayerGameMode?,
    val isOp: Boolean,
    val isWhitelisted: Boolean,
    val isBanned: Boolean,
    val position: PlayerPosition?,
)

object PlayerManagerLogic {
    fun visibleFilters(edition: ServerEdition): List<PlayerFilter> =
        if (edition == ServerEdition.BEDROCK) {
            listOf(PlayerFilter.ONLINE, PlayerFilter.WHITELIST, PlayerFilter.ADMINS)
        } else {
            listOf(
                PlayerFilter.ONLINE,
                PlayerFilter.ALL,
                PlayerFilter.WHITELIST,
                PlayerFilter.ADMINS,
                PlayerFilter.BANNED,
            )
        }

    fun countFor(
        filter: PlayerFilter,
        onlineCount: Int,
        directory: PlayerDirectoryData,
    ): Int = when (filter) {
        PlayerFilter.ONLINE -> onlineCount
        PlayerFilter.ALL -> directory.allEntries.size
        PlayerFilter.WHITELIST -> directory.whitelist.size
        PlayerFilter.ADMINS -> directory.ops.size
        PlayerFilter.BANNED -> directory.banned.size
    }

    fun displayName(name: String?, uuid: String?): String = name ?: when {
        uuid != null -> "Player-" + uuid.takeLast(8)
        else -> "Unknown"
    }

    fun entriesForFilter(
        filter: PlayerFilter,
        onlineEntries: List<PlayerEntry>,
        directory: PlayerDirectoryData,
        edition: ServerEdition,
    ): List<PlayerEntry> {
        if (filter == PlayerFilter.ONLINE) return onlineEntries
        val refs = when (filter) {
            PlayerFilter.ONLINE -> onlineEntries.map { PlayerRef(it.name, it.uuid) }
            PlayerFilter.ALL -> if (edition == ServerEdition.BEDROCK) emptyList() else directory.allEntries
            PlayerFilter.WHITELIST -> directory.whitelist
            PlayerFilter.ADMINS -> directory.ops
            PlayerFilter.BANNED -> directory.banned
        }
        return buildEntries(
            refs = refs,
            onlineNamesLower = onlineEntries.map { it.name.lowercase(Locale.ROOT) }.toSet(),
            opsNamesLower = lowercaseNames(directory.ops),
            whitelistNamesLower = lowercaseNames(directory.whitelist),
            bannedNamesLower = lowercaseNames(directory.banned),
        )
    }

    /**
     * Recovered non-ONLINE list mapping: flags/online are computed from the raw entry name
     * lowercased; a null raw name keeps every flag false. gameMode/position stay null outside ONLINE.
     */
    fun buildEntries(
        refs: List<PlayerRef>,
        onlineNamesLower: Set<String>,
        opsNamesLower: Set<String>,
        whitelistNamesLower: Set<String>,
        bannedNamesLower: Set<String>,
    ): List<PlayerEntry> = refs.map { ref ->
        val rawLower = ref.name?.lowercase(Locale.ROOT)
        if (rawLower == null) {
            PlayerEntry(
                name = displayName(ref.name, ref.uuid),
                uuid = ref.uuid,
                online = false,
                gameMode = null,
                isOp = false,
                isWhitelisted = false,
                isBanned = false,
                position = null,
            )
        } else {
            PlayerEntry(
                name = displayName(ref.name, ref.uuid),
                uuid = ref.uuid,
                online = rawLower in onlineNamesLower,
                gameMode = null,
                isOp = rawLower in opsNamesLower,
                isWhitelisted = rawLower in whitelistNamesLower,
                isBanned = rawLower in bannedNamesLower,
                position = null,
            )
        }
    }

    /**
     * Live ONLINE list preserves the engine roster order. UUID, saved gamemode and saved
     * position come from the server directory (saved Java playerdata NBT fallback).
     */
    fun buildOnlineEntries(
        onlineNames: List<String>,
        directory: PlayerDirectoryData,
        edition: ServerEdition,
    ): List<PlayerEntry> {
        val opsLower = lowercaseNames(directory.ops)
        val whitelistLower = lowercaseNames(directory.whitelist)
        val bannedLower = lowercaseNames(directory.banned)
        return onlineNames.map { rawName ->
            val nameLower = rawName.lowercase(Locale.ROOT)
            val uuid = directory.uuidForName(nameLower)
            val saved = uuid?.let { directory.playerData[it.lowercase(Locale.ROOT)] }
            PlayerEntry(
                name = rawName,
                uuid = uuid,
                online = true,
                gameMode = saved?.gameMode,
                isOp = nameLower in opsLower,
                isWhitelisted = nameLower in whitelistLower,
                isBanned = nameLower in bannedLower,
                position = saved?.position,
            )
        }
    }

    /** Raw untrimmed query match against the display name; empty query returns the list unchanged. */
    fun search(entries: List<PlayerEntry>, rawQuery: String): List<PlayerEntry> =
        if (rawQuery.isEmpty()) entries else entries.filter { it.name.contains(rawQuery, ignoreCase = true) }

    fun lowercaseNames(refs: List<PlayerRef>): Set<String> =
        refs.mapNotNull { it.name?.lowercase(Locale.ROOT) }.toSet()

    fun distanceMeters(cm: Long): Double = cm / 100.0

    fun isKilometerDistance(cm: Long): Boolean = distanceMeters(cm) >= 1000.0

    fun playTimeParts(ticks: Long): Pair<Long, Long> {
        val totalMinutes = ticks / 20L / 60L
        return (totalMinutes / 60L) to (totalMinutes % 60L)
    }

    fun formatCount(value: Long): String = NumberFormat.getIntegerInstance().format(value)

    fun formatPosition(position: PlayerPosition): String =
        String.format(Locale.ROOT, "%.0f, %.0f, %.0f", position.x, position.y, position.z)
}

/** Recovered command builders from Y1/i: Bedrock (edition BEDROCK) quotes unsafe names, Java sends raw names. */
object PlayerCommandBuilder {
    fun sanitizePlayerName(raw: String): String? {
        val cleaned = raw.filterNot { it == '\r' || it == '\n' || it == '\u0000' }
        return cleaned.takeIf { it.isNotBlank() && it.length <= 64 }
    }

    private fun quotedName(name: String): String {
        val withoutQuotes = name.replace("\"", "")
        val needsQuotes = withoutQuotes.any { ch -> !ch.isLetterOrDigit() && ch != '_' }
        return if (needsQuotes) "\"" + withoutQuotes + "\"" else withoutQuotes
    }

    private fun cleanName(raw: String): String? = sanitizePlayerName(raw)

    private fun playerArg(name: String, bedrock: Boolean): String =
        if (bedrock) quotedName(name) else name

    fun teleport(name: String, target: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        val t = cleanName(target) ?: return null
        val bedrock = edition == ServerEdition.BEDROCK
        return "tp " + playerArg(n, bedrock) + " " + playerArg(t, bedrock)
    }

    fun whitelistRemove(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return "whitelist remove " + playerArg(n, edition == ServerEdition.BEDROCK)
    }

    fun whisper(name: String, message: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        if (message.isBlank()) return null
        return if (edition == ServerEdition.BEDROCK) {
            val body = message
                .replace('"', '\'')
                .replace('\n', ' ')
                .replace('\r', ' ')
            "tell " + quotedName(n) + " " + body
        } else {
            val escaped = message
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
            "tellraw " + n + " [{\"text\":\"[\",\"color\":\"dark_gray\"},{\"text\":\"ADMIN\",\"color\":\"green\",\"bold\":true},{\"text\":\"] \",\"color\":\"dark_gray\"},{\"text\":\"" + escaped + "\",\"color\":\"white\"}]"
        }
    }

    fun kick(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return "kick " + playerArg(n, edition == ServerEdition.BEDROCK)
    }

    fun feed(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return if (edition == ServerEdition.BEDROCK) {
            "effect " + quotedName(n) + " saturation 1 255"
        } else {
            "effect give " + n + " minecraft:saturation 1 255"
        }
    }

    fun whitelistAdd(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return "whitelist add " + playerArg(n, edition == ServerEdition.BEDROCK)
    }

    fun heal(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return if (edition == ServerEdition.BEDROCK) {
            "effect " + quotedName(n) + " instant_health 1 10"
        } else {
            "effect give " + n + " minecraft:instant_health 1 10"
        }
    }

    fun ban(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return if (edition == ServerEdition.BEDROCK) {
            "ban " + quotedName(n) + " \"Banned by an operator\""
        } else {
            "ban " + n
        }
    }

    fun kill(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return "kill " + playerArg(n, edition == ServerEdition.BEDROCK)
    }

    fun pardon(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return "pardon " + playerArg(n, edition == ServerEdition.BEDROCK)
    }

    fun deop(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return "deop " + playerArg(n, edition == ServerEdition.BEDROCK)
    }

    fun op(name: String, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return "op " + playerArg(n, edition == ServerEdition.BEDROCK)
    }

    fun gamemode(name: String, mode: PlayerGameMode, edition: ServerEdition): String? {
        val n = cleanName(name) ?: return null
        return "gamemode " + mode.command + " " + playerArg(n, edition == ServerEdition.BEDROCK)
    }
}
