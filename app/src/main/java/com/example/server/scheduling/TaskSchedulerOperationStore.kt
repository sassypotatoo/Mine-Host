package com.example.server.scheduling

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * Durable scheduler operation metadata used for process-recreation recovery.
 *
 * At most one operation exists because [TaskScheduler] is a single global chain
 * owner. The record is written with SharedPreferences.commit() BEFORE a
 * state-changing dispatch (in particular before restart dispatch) and removed
 * with commit() only after terminal completion or explicit abandonment.
 */
data class SchedulerOperationRecord(
    val operationId: String,
    val serverId: String,
    val taskId: String,
    val action: String,
    val phase: String,
    val sessionId: String?,
    val startedAt: Long,
    val deadlineAt: Long,
) {
    fun toJson(): String = JSONObject()
        .put("operationId", operationId)
        .put("serverId", serverId)
        .put("taskId", taskId)
        .put("action", action)
        .put("phase", phase)
        .put("sessionId", sessionId ?: JSONObject.NULL)
        .put("startedAt", startedAt)
        .put("deadlineAt", deadlineAt)
        .toString()

    companion object {
        fun fromJson(json: String?): SchedulerOperationRecord? {
            if (json.isNullOrBlank()) return null
            return try {
                val obj = JSONObject(json)
                val operationId = obj.optString("operationId", "")
                val serverId = obj.optString("serverId", "")
                val startedAt = obj.optLong("startedAt", -1L)
                val deadlineAt = obj.optLong("deadlineAt", -1L)
                if (operationId.isBlank() || serverId.isBlank() || startedAt <= 0L || deadlineAt <= 0L) {
                    null
                } else {
                    SchedulerOperationRecord(
                        operationId = operationId,
                        serverId = serverId,
                        taskId = obj.optString("taskId", ""),
                        action = obj.optString("action", ""),
                        phase = obj.optString("phase", ""),
                        sessionId = if (obj.isNull("sessionId")) null else obj.optString("sessionId"),
                        startedAt = startedAt,
                        deadlineAt = deadlineAt,
                    )
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

class TaskSchedulerOperationStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun save(record: SchedulerOperationRecord): Boolean =
        prefs.edit().putString(KEY_ACTIVE_OPERATION, record.toJson()).commit()

    fun read(): SchedulerOperationRecord? =
        SchedulerOperationRecord.fromJson(prefs.getString(KEY_ACTIVE_OPERATION, null))

    fun clear(): Boolean =
        prefs.edit().remove(KEY_ACTIVE_OPERATION).commit()

    companion object {
        const val PREFS_NAME = "scheduled_tasks_operations"
        private const val KEY_ACTIVE_OPERATION = "active_operation"
    }
}
