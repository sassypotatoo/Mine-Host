package com.example.server.updates

import android.content.Context
import androidx.work.*
import com.example.MineHostApplication
import com.example.backup.BackupManagerV2
import com.example.backup.BackupRetention
import com.example.backup.BackupWorkerRetryPolicy
import com.example.data.SchedulePolicy
import com.example.data.nextDueMs
import com.example.data.NotificationSettingsState
import com.example.notifications.MineHostNotificationManager
import com.example.server.ServerStatus
import com.example.server.isBlocking
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * WorkManager replacement for the app-process-scoped scheduled-backup loop that used to live in
 * [com.example.MainViewModel]. A periodic worker survives process death, so scheduled backups
 * keep running when the app has been swiped away or the OS reclaims it.
 *
 * Cadence is driven by [profile.backupSchedule] via [SchedulePolicy.nextDueMs], persisted per profile
 * as `next_backup_due_ms_<serverId>`. When a profile has no explicit schedule the legacy six-hour
 * marker applies. The shared marker dedupes this worker against the foreground loop so a backup
 * still happens at most once per due window.
 *
 * Behaviour:
 * - only profiles with `autoBackup` are considered;
 * - a profile is skipped while it is blocking (starting/stopping/crashed);
 * - an online profile gets an authoritative save confirmation before the snapshot;
 * - `onlyWithPlayers` skips the backup when the runtime has no players;
 * - `warnSeconds` posts a pre-backup notification N seconds ahead.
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
            playerJoinAlerts = uiPrefs.getBoolean("notify_player_join", true),
            joinRequestAlerts = uiPrefs.getBoolean("notify_join_requests", true),
            pluginUpdateAlerts = uiPrefs.getBoolean(com.example.data.MineHostPreferenceKeys.NOTIFY_PLUGINS, false),
            marketplaceAnnouncements = uiPrefs.getBoolean("notify_marketplace", false),
            sound = uiPrefs.getBoolean("notify_sound", true),
            vibration = uiPrefs.getBoolean("notify_vibration", true),
            quietHoursEnabled = uiPrefs.getBoolean(com.example.data.MineHostPreferenceKeys.QUIET_HOURS, false),
        )

        val now = System.currentTimeMillis()
        var anyFailure = false

        for (profile in profiles) {
            val policy = profile.backupSchedule
            val key = "next_backup_due_ms_${profile.id}"
            val last = uiPrefs.getLong(key, 0L)

            if (last == 0L) {
                // First run: compute and persist the next due time, then proceed.
                val due = policy.nextDueMs(now)
                uiPrefs.edit().putLong(key, due).apply()
                if (now < due) continue
            } else if (now < last) {
                // Not yet due for this profile.
                continue
            }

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
                backupUid = profile.backupUid,
                serverName = profile.name,
            )
            val creation = BackupManagerV2(root).createWithResult(metadata, "scheduled-backup")
            val result = creation.result
            if (result.success) {
                // Persist the next due time after a successful or unchanged backup.
                uiPrefs.edit().putLong(key, policy.nextDueMs(System.currentTimeMillis())).apply()
                if (!creation.skipped) {
                    // F43 / Anvil A-117: prune older automatic backups according to autoBackupKeep.
                    BackupRetention.pruneAutomaticBackups(root, BackupRetention.effectiveKeep(profile.autoBackupKeep))
                    MineHostNotificationManager(applicationContext)
                        .notifyBackupCompleted(result.message, notificationSettings)
                }
            } else {
                anyFailure = true
            }
        }

        return if (anyFailure && BackupWorkerRetryPolicy.shouldRetry(runAttemptCount)) {
            Result.retry()
        } else {
            // F48 / Anvil BackupSnapshotWorker cap: stop retrying after the attempt limit.
            // A periodic worker must stay scheduled, so the cap returns success here rather
            // than failure; the next scheduled period runs normally.
            Result.success()
        }
    }

    companion object {
        const val WORK_NAME = "MineHostScheduledBackup"

        /** WorkManager only guarantees a periodic run every 15 minutes; the real cadence is the
         *  per-profile [SchedulePolicy] marker checked inside [doWork]. */
        private val PERIODIC_INTERVAL_MS = 15L * 60 * 1000L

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
