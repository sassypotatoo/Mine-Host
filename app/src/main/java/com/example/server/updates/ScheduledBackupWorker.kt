package com.example.server.updates

import android.content.Context
import androidx.work.*
import com.example.MineHostApplication
import com.example.backup.BackupManagerV2
import com.example.data.NotificationSettingsState
import com.example.notifications.MineHostNotificationManager
import com.example.server.ServerStatus
import com.example.server.server.isBlocking
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * WorkManager replacement for the app-process-scoped scheduled-backup loop that used to live in
 * [com.example.MainViewModel]. A periodic worker survives process death, so scheduled backups
 * keep running when the app has been swiped away or the OS reclaims it.
 *
 * Behaviour is intentionally identical to the old in-app loop so the two paths can coexist:
 * - only profiles with `autoBackup` are considered;
 * - a profile is skipped while it is blocking (starting/stopping/crashed);
 * - an online profile gets an authoritative save confirmation before the snapshot;
 * - the shared `last_auto_backup_ms_<serverId>` timestamp marker dedupes this worker against the
 *   foreground loop, so a backup still happens at most once per six hours.
 */
class ScheduledBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val application = applicationContext as? MineHostApplication ?: return Result.failure()
        application.profileRepository.loadProfiles()
        val profiles = application.profileRepository.profiles.value.filter { it.autoBackup }
        if (profiles.isEmpty()) return Result.success()

        val uiPrefs = applicationContext.getSharedPreferences("minehost_ui_prefs", Context.MODE_PRIVATE)
        val notificationSettings = NotificationSettingsState(
            serverOfflineAlerts = uiPrefs.getBoolean("notify_offline", true),
            crashAlerts = uiPrefs.getBoolean("notify_crash", true),
            backupReminders = uiPrefs.getBoolean("notify_backup", true),
            pluginUpdateAlerts = uiPrefs.getBoolean(com.example.data.MineHostPreferenceKeys.NOTIFY_PLUGINS, false),
            marketplaceAnnouncements = uiPrefs.getBoolean("notify_marketplace", false),
            sound = uiPrefs.getBoolean("notify_sound", true),
            vibration = uiPrefs.getBoolean("notify_vibration", true),
            quietHoursEnabled = uiPrefs.getBoolean(com.example.data.MineHostPreferenceKeys.QUIET_HOURS, false),
        )

        val now = System.currentTimeMillis()
        var anyFailure = false

        for (profile in profiles) {
            if (runAttemptCount >= MAX_RUN_ATTEMPTS) break
            val key = "last_auto_backup_ms_${profile.id}"
            val last = uiPrefs.getLong(key, 0L)
            if (now - last < BACKUP_INTERVAL_MS) continue

            val root = File(profile.serverDirectory).canonicalFile
            if (!root.exists()) continue

            val status = application.serverManager.getStatus(profile.id)
            if (status == ServerStatus.ONLINE) {
                val saved = application.serverManager.requestConsistentSave(profile.id)
                if (saved.isFailure) {
                    anyFailure = true
                    continue
                }
            } else if (status.isBlocking()) {
                continue
            }

            val metadata = BackupManagerV2.Metadata(
                serverUuid = profile.id,
                engineId = profile.engineId,
                engineVersionId = profile.engineVersionId,
                javaVersion = application.catalogRepository
                    .findVersion(profile.engineVersionId)?.runtimeJavaVersion ?: 17,
                levelName = profile.levelName,
            )
            val result = BackupManagerV2(root).create(metadata, "scheduled-backup")
            if (result.success) {
                uiPrefs.edit().putLong(key, now).apply()
                MineHostNotificationManager(applicationContext)
                    .notifyBackupCompleted(result.message, notificationSettings)
            } else {
                anyFailure = true
            }
        }

        return if (anyFailure) Result.retry() else Result.success()
    }

    companion object {
        const val WORK_NAME = "MineHostScheduledBackup"

        /** WorkManager only guarantees a periodic run every 15 minutes; the real cadence is the
         *  six-hour per-profile marker checked inside [doWork]. */
        private val PERIODIC_INTERVAL_MS = 15L * 60 * 1000L
        private val BACKUP_INTERVAL_MS = 6L * 60 * 60 * 1000L
        private const val MAX_RUN_ATTEMPTS = 3

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(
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
    }
}