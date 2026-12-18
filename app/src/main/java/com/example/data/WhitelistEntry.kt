package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Direct port of Anvil MC's `com.armmc.app.ui.servers.WhitelistEntry`
 * (anvil-mc 2.3.6, recovered from `WhitelistEntry.smali` + companion `Y1/h6`
 * + kind enum `Y1/i6`).
 *
 * Serialization uses MineHost's org.json stack instead of Gson; the JSON shape
 * (`[{"name": ..., "uuid": ...}]`), null/empty-list handling and tolerant-parse
 * semantics are preserved exactly.
 */
data class WhitelistEntry(
    val name: String,
    val uuid: String,
) {
    /** Anvil `getKind()` — blank/Floodgate UUIDs are Bedrock, name-derived offline UUIDs are offline, everything else is a Mojang account. */
    val kind: WhitelistKind
        get() = when {
            uuid.isBlank() || uuid.startsWith(FLOODGATE_UUID_PREFIX) -> WhitelistKind.BEDROCK
            uuid.equals(offlineUuidForName(name), ignoreCase = true) -> WhitelistKind.OFFLINE
            else -> WhitelistKind.MOJANG
        }

    /** Anvil `matches()` — UUID comparison wins when both sides have one; otherwise fall back to the (case-insensitive) name. */
    fun matches(other: WhitelistEntry): Boolean =
        if (uuid.isNotBlank() && other.uuid.isNotBlank()) {
            uuid.equals(other.uuid, ignoreCase = true)
        } else {
            name.equals(other.name, ignoreCase = true)
        }

    companion object {
        const val FLOODGATE_UUID_PREFIX = "00000000-0000-0000-"

        /** Anvil companion `a()` — expands a 32-char undashed UUID to canonical dashed form; anything else is returned unchanged. */
        fun normalizeUuid(raw: String): String =
            if (!raw.contains("-") && raw.length == 32) {
                raw.substring(0, 8) + "-" +
                    raw.substring(8, 12) + "-" +
                    raw.substring(12, 16) + "-" +
                    raw.substring(16, 20) + "-" +
                    raw.substring(20)
            } else {
                raw
            }

        /** Anvil companion `c()` — vanilla offline-mode UUID derivation: MD5 name-UUID of "OfflinePlayer:<name>" (case-sensitive name). */
        fun offlineUuidForName(name: String): String =
            UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray(Charsets.UTF_8)).toString()

        /** Anvil companion `b()` — null/blank/malformed input yields an empty list; missing fields default to "". */
        fun fromJson(json: String?): List<WhitelistEntry> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(json)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        add(
                            WhitelistEntry(
                                name = if (obj.isNull("name")) "" else obj.optString("name", ""),
                                uuid = if (obj.isNull("uuid")) "" else obj.optString("uuid", ""),
                            ),
                        )
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        /** Anvil companion `d()` — an empty list serializes to null, otherwise to a JSON array. */
        fun toJson(entries: List<WhitelistEntry>): String? {
            if (entries.isEmpty()) return null
            val array = JSONArray()
            for (entry in entries) {
                array.put(
                    JSONObject()
                        .put("name", entry.name)
                        .put("uuid", entry.uuid),
                )
            }
            return array.toString()
        }
    }
}

/** Anvil `Y1/i6`. */
enum class WhitelistKind { MOJANG, OFFLINE, BEDROCK }
