package com.example.server.logs

import android.content.Context
import org.json.JSONArray

/**
 * Anvil console command history (LV1/a): SharedPreferences file `console_history`, JSON array
 * under key `commands`, leading `/` stripped, trimmed, deduplicated, newest first, capped at 50.
 */
class ConsoleHistoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): List<String> = parse(prefs.getString(KEY_COMMANDS, null))

    fun save(commands: List<String>) {
        prefs.edit().putString(KEY_COMMANDS, encode(commands.take(MAX_HISTORY))).apply()
    }

    fun add(command: String): List<String> {
        val next = merge(load(), command)
        if (next.isNotEmpty()) {
            prefs.edit().putString(KEY_COMMANDS, encode(next)).apply()
        }
        return next
    }

    fun clear() {
        prefs.edit().remove(KEY_COMMANDS).apply()
    }

    companion object {
        const val PREFS_NAME = "console_history"
        const val KEY_COMMANDS = "commands"
        const val MAX_HISTORY = 50

        fun normalize(command: String): String = command.trim().removePrefix("/").trim()

        fun merge(existing: List<String>, command: String): List<String> {
            val normalized = normalize(command)
            if (normalized.isEmpty()) return existing
            return (listOf(normalized) + existing.filterNot { it == normalized }).take(MAX_HISTORY)
        }

        fun parse(json: String?): List<String> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(json)
                buildList {
                    for (index in 0 until array.length()) {
                        val value = array.optString(index, "")
                        if (value.isNotBlank()) add(value)
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun encode(commands: List<String>): String {
            val array = JSONArray()
            commands.forEach { array.put(it) }
            return array.toString()
        }
    }
}
