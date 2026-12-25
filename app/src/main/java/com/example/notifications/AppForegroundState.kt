package com.example.notifications

import android.app.ActivityManager
import android.content.Context

/**
 * F40 / Anvil S3/f.e parity: join notifications are suppressed while the app is in the
 * foreground (ActivityManager process importance == 100), but dedupe timestamps are still
 * recorded before the flush-time check, matching Anvil's H1/h order.
 */
object AppForegroundState {
    const val IMPORTANCE_FOREGROUND = 100

    data class ProcessSnapshot(
        val processName: String,
        val importance: Int,
    )

    fun isForegroundProcess(processes: List<ProcessSnapshot>, packageName: String): Boolean =
        processes.any { it.processName == packageName && it.importance == IMPORTANCE_FOREGROUND }

    fun isInForeground(context: Context): Boolean = runCatching {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val processes = activityManager.runningAppProcesses.orEmpty().map { process ->
            ProcessSnapshot(
                processName = process.processName,
                importance = process.importance,
            )
        }
        isForegroundProcess(processes, context.packageName)
    }.getOrDefault(false)
}
