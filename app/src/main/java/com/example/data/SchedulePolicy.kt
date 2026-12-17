package com.example.data

import org.json.JSONObject

/**
 * Configurable schedule for automated backups and restarts.
 *
 * [everyMinutes] and [dailyAtMinutes] are mutually exclusive: if [everyMinutes]
 * is non-null it takes precedence; otherwise a non-null [dailyAtMinutes] means
 * "run at this wall-clock minute-of-day (0-1439) once per day."
 *
 * When both are null the policy defaults to the legacy six-hour backup cadence
 * (the old `BACKUP_INTERVAL_MS = 6h` marker), so profiles that never configured
 * a schedule keep their existing behaviour.
 *
 * [onlyWithPlayers] skips a scheduled action while the server has no players
 * online. [warnSeconds] posts a pre-action notification N seconds before the
 * scheduled action fires.
 */
data class SchedulePolicy(
    val everyMinutes: Int? = null,
    val dailyAtMinutes: Int? = null,
    val onlyWithPlayers: Boolean = false,
    val warnSeconds: Int = 0,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("everyMinutes", everyMinutes)
        put("dailyAtMinutes", dailyAtMinutes)
        put("onlyWithPlayers", onlyWithPlayers)
        put("warnSeconds", warnSeconds)
    }

    companion object {
        fun fromJson(obj: JSONObject?): SchedulePolicy = SchedulePolicy(
            everyMinutes = if (obj != null && !obj.isNull("everyMinutes")) obj.getInt("everyMinutes") else null,
            dailyAtMinutes = if (obj != null && !obj.isNull("dailyAtMinutes")) obj.getInt("dailyAtMinutes") else null,
            onlyWithPlayers = obj?.optBoolean("onlyWithPlayers", false) ?: false,
            warnSeconds = obj?.optInt("warnSeconds", 0) ?: 0,
        )

        /** Legacy default: six-hour backup cadence. */
        val DEFAULT = SchedulePolicy(everyMinutes = 360)
    }
}

/**
 * Computes the next scheduled run time in epoch milliseconds from now.
 *
 * When [everyMinutes] is set the result is `now + everyMinutes * 60_000`.
 * When [dailyAtMinutes] is set the result is the next wall-clock occurrence
 * of that minute (today if it is still in the future, otherwise tomorrow).
 * When neither is set the legacy six-hour cadence applies.
 */
fun SchedulePolicy.nextDueMs(now: Long): Long {
    val minutes = everyMinutes
    if (minutes != null && minutes > 0) return now + minutes * 60_000L

    val daily = dailyAtMinutes
    if (daily != null && daily in 0..1439) {
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
        val target = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, daily / 60)
            set(java.util.Calendar.MINUTE, daily % 60)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= now) {
            target.add(java.util.Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis
    }

    return now + 6L * 60 * 60 * 1000L
}
