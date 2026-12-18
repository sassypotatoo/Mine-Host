package com.example.server.whitelist

import com.example.data.WhitelistEntry
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/**
 * Direct port of Anvil MC's whitelist persistence helpers
 * (`T4/c.a`, `T4/c.t`) and the screen-side save flow (`Y1/P2`).
 *
 * Uses MineHost's org.json stack instead of Anvil's bundled JSON classes.
 * Atomic tmp+rename write preserved exactly; dedup comparison is null-safe
 * `equalsIgnoreCase` (Anvil `p7/t.W`). A malformed existing whitelist.json
 * fails the add without overwriting the file (Anvil's JSONArray constructor
 * throws and the catch returns false).
 */
object WhitelistFileStore {

    /** Anvil `T4/c.t` — reads `online-mode=` from serverDir/server.properties.
     *  Finds the first line whose trim starts with "online-mode=", takes the
     *  substring after '=' from the raw line, trims, lowercases; true only for
     *  "true". Null when the file or the key is absent, or on any error. */
    fun readOnlineMode(serverDir: File): Boolean? {
        return try {
            val props = File(serverDir, "server.properties")
            if (!props.isFile) return null
            val line = props.readLines().firstOrNull { it.trim().startsWith("online-mode=") }
                ?: return null
            line.substringAfter('=', line).trim().lowercase() == "true"
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Anvil `T4/c.a` — add a whitelist entry to `whitelist.json`.
     * Dedup: any existing entry whose name OR uuid equals (ignoreCase) the new
     * one means "already present" → returns true without writing.
     * Returns false on malformed existing JSON or any write failure.
     */
    fun addEntry(name: String, uuid: String, whitelistJson: File): Boolean {
        return try {
            val existing = if (whitelistJson.isFile) {
                val text = whitelistJson.readText()
                // Anvil: blank file is treated as "[]"; malformed JSON throws -> false.
                parseStrict(if (text.isBlank()) "[]" else text)
            } else {
                emptyList()
            }
            val alreadyPresent = existing.any { entry ->
                entry.name.equals(name, ignoreCase = true) ||
                    entry.uuid.equals(uuid, ignoreCase = true)
            }
            if (!alreadyPresent) {
                writeAtomic(existing + WhitelistEntry(name = name, uuid = uuid), whitelistJson)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Screen-side save flow: serialize the full list to `whitelist.json` atomically. */
    fun saveAll(entries: List<WhitelistEntry>, whitelistJson: File): Boolean {
        return try {
            writeAtomic(entries, whitelistJson)
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Read entries from an existing whitelist.json (null/blank/missing -> empty). */
    fun readEntries(whitelistJson: File): List<WhitelistEntry> =
        WhitelistEntry.fromJson(
            if (whitelistJson.isFile) whitelistJson.readText() else null,
        )

    /** Strict parse used only by the file writer path: missing name/uuid keys default to "". */
    private fun parseStrict(json: String): List<WhitelistEntry> {
        val array = JSONArray(json)
        return buildList {
            for (i in 0 until array.length()) {
                val obj: JSONObject = array.getJSONObject(i)
                add(
                    WhitelistEntry(
                        name = obj.optString("name", ""),
                        uuid = obj.optString("uuid", ""),
                    ),
                )
            }
        }
    }

    /** Anvil's exact write sequence: write `<name>.tmp`, renameTo(target);
     *  on rename failure write the target directly and delete the tmp file. */
    private fun writeAtomic(entries: List<WhitelistEntry>, target: File) {
        val json = WhitelistEntry.toJson(entries) ?: "[]"
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(target)) {
            target.writeText(json)
            tmp.delete()
        }
    }
}
