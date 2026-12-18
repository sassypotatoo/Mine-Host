package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Direct port of Anvil MC's `com.armmc.app.ui.servers.ScheduledTask`
 * (anvil-mc 2.3.6, recovered from `ScheduledTask.smali` + companion `Y1/u3`
 * + action enum `Y1/s3` + Gson adapter `Y1/t3`).
 *
 * This is the per-server scheduled-task model (announce / save / restart /
 * set-time / set-weather / clear-items / command / backup). It complements —
 * and does not replace — MineHost's [SchedulePolicy], which only drives
 * automatic backups. Execution wiring is a later batch; this file ports the
 * model and its exact persistence semantics.
 *
 * Serialization uses org.json instead of Gson but preserves the original wire
 * format: all nine keys are always written (Anvil's Gson has serializeNulls
 * enabled), null-valued keys are skipped on read so constructor defaults
 * apply, unknown action strings are dropped on read, and empty lists
 * serialize to null.
 */
data class ScheduledTask(
    val id: String = UUID.randomUUID().toString(),
    val action: String,
    val payload: String? = null,
    val everyMinutes: Int? = null,
    val dailyAtMinutes: Int? = null,
    val onlyWithPlayers: Boolean = false,
    val enabled: Boolean = true,
    val warn: Boolean = true,
    val warnMessage: String? = null,
) {
    /** Anvil `getActionEnum()` — exact (case-sensitive) enum-name match, null for unknown actions. */
    val actionEnum: ScheduledAction?
        get() = ScheduledAction.entries.firstOrNull { it.name == action }

    companion object {
        const val SECONDS_TOKEN = "{seconds}"

        val TIME_PRESETS: List<String> = listOf("day", "noon", "night", "midnight")
        val WEATHER_PRESETS: List<String> = listOf("clear", "rain", "thunder")
        val EVERY_MINUTE_OPTIONS: IntArray = intArrayOf(15, 30, 60, 120, 240, 360, 720)

        /** Anvil companion `d()` — empty list serializes to null, otherwise all nine keys per task (nulls included). */
        fun toJson(tasks: List<ScheduledTask>): String? {
            if (tasks.isEmpty()) return null
            val array = JSONArray()
            for (task in tasks) {
                array.put(
                    JSONObject()
                        .put("id", task.id)
                        .put("action", task.action)
                        .put("payload", task.payload ?: JSONObject.NULL)
                        .put("everyMinutes", task.everyMinutes ?: JSONObject.NULL)
                        .put("dailyAtMinutes", task.dailyAtMinutes ?: JSONObject.NULL)
                        .put("onlyWithPlayers", task.onlyWithPlayers)
                        .put("enabled", task.enabled)
                        .put("warn", task.warn)
                        .put("warnMessage", task.warnMessage ?: JSONObject.NULL),
                )
            }
            return array.toString()
        }

        /**
         * Anvil companion `b()` + Gson read adapter — null/blank/malformed input yields an empty
         * list; JSON null values keep constructor defaults; a missing id gets a fresh random UUID;
         * tasks whose action string is not a known [ScheduledAction] name are dropped.
         */
        fun fromJson(json: String?): List<ScheduledTask> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val array = JSONArray(json)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val task = ScheduledTask(
                            id = if (obj.isNull("id")) UUID.randomUUID().toString() else obj.getString("id"),
                            action = if (obj.isNull("action")) "" else obj.getString("action"),
                            payload = if (obj.isNull("payload")) null else obj.getString("payload"),
                            everyMinutes = if (obj.isNull("everyMinutes")) null else obj.getInt("everyMinutes"),
                            dailyAtMinutes = if (obj.isNull("dailyAtMinutes")) null else obj.getInt("dailyAtMinutes"),
                            onlyWithPlayers = if (obj.isNull("onlyWithPlayers")) false else obj.getBoolean("onlyWithPlayers"),
                            enabled = if (obj.isNull("enabled")) true else obj.getBoolean("enabled"),
                            warn = if (obj.isNull("warn")) true else obj.getBoolean("warn"),
                            warnMessage = if (obj.isNull("warnMessage")) null else obj.getString("warnMessage"),
                        )
                        if (task.actionEnum != null) add(task)
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

/** Anvil `Y1/s3`. */
enum class ScheduledAction { ANNOUNCE, SAVE, RESTART, SET_TIME, SET_WEATHER, CLEAR_ITEMS, COMMAND, BACKUP }
