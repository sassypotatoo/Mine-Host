package com.example.server.updates

import android.content.Context
import androidx.work.*
import com.example.MineHostApplication
import com.example.server.ServerManager
import com.example.server.ServerStatus
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * WorkManager safety net for auto-restart after the app process has died.
 *
 * The immediate five-second retry (up to three attempts) still lives in the activity-scoped
 * coroutine, because WorkManager's minimum periodic interval is fifteen minutes and cannot
 * express that cadence. That in-app path is lost when Android reclaims or the user swipes away
 * the process, which is exactly the case this worker covers: it periodically finds servers that
 * were persisted as running, are marked `autoRestart`, and have no live runtime, then restarts
 * them if they have not already exhausted their three attempts.
 *
 * The attempt budget is stored per server in shared preferences so a server cannot be restarted
 * forever across process deaths; it is cleared whenever the server is deliberately stopped.
 */
class ServerAutoRestartWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val application = applicationContext as? MineHostApplication ?: return Result.failure()
        application.profileRepository.loadProfiles()

        val uiPrefs = applicationContext.getSharedPreferences("minehost_ui_prefs", Context.MODE_PRIVATE)
        var anyFailure = false

        for (profile in application.profileRepository.profiles.value) {
            if (!profile.autoRestart) continue
            val root = File(profile.serverDirectory).canonicalFile
            if (!root.exists()) continue

            // Only recover servers the app itself last recorded as running; a deliberate stop
            // clears the persisted marker, so a stopped server is never resurrected.
            if (!com.example.world.ServerRunStateStore.isRunning(root)) continue
            // A server this process still owns a live runtime for must never be restarted.
            if (application.serverManager.getStatus(profile.id) != ServerStatus.STOPPED) continue

            val attempts = uiPrefs.getInt("auto_restart_attempts_${profile.id}", 0)
            if (attempts >= MAX_ATTEMPTS) continue
            uiPrefs.edit()
                .putInt("auto_restart_attempts_${profile.id}", attempts + 1)
                .apply()

            if (application.serverManager.startServer(profile.id, profile.memoryMb)
                    is com.example.data.StartServerResult.Failed
            ) {
                anyFailure = true
            }
        }

        return if (anyFailure) Result.retry() else Result.success()
    }

    companion object {
        const val WORK_NAME = "MineHostServerAutoRestart"

        private val PERIODIC_INTERVAL_MS = 15L * 60 * 1000L
        private const val MAX_ATTEMPTS = 3

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ServerAutoRestartWorker>(
                PERIODIC_INTERVAL_MS, TimeUnit.MILLISECONDS
            )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        /** Called when a server is deliberately stopped so the crash-recovery budget resets. */
        fun resetAttempts(context: Context, serverId: String) {
            context.getSharedPreferences("minehost_ui_prefs", Context.MODE_PRIVATE)
                .edit()
                .remove("auto_restart_attempts_$serverId")
                .apply()
        }
    }
}