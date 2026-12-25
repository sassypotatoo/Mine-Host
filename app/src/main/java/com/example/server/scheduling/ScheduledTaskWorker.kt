package com.example.server.scheduling

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MineHostApplication
import com.example.backup.BackupManagerV2
import com.example.data.ScheduledAction
import com.example.data.ScheduledTask
import com.example.data.ServerProfile
import com.example.server.ServerStatus
import kotlinx.coroutines.delay
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * WorkManager-based worker for executing scheduled server tasks.
 *
 * This worker replaces the coroutine-based ticker in the original TaskScheduler.
 * It performs the same 15-second tick checks and executes scheduled tasks when due.
 *
 * This Worker handles ALL eight scheduled action types:
 * - ANNOUNCE: Send a tellraw announcement to all players
 * - SAVE: Execute save-all command
 * - RESTART: Restart the server with optional countdown
 * - SET_TIME: Set the server time to a preset (day, noon, night, midnight)
 * - SET_WEATHER: Set weather to clear, rain, or thunder
 * - CLEAR_ITEMS: Clear dropped items with optional warning
 * - COMMAND: Execute a custom console command
 * - BACKUP: Create a consistent server backup
 *
 * Scheduling is done via PeriodicWorkRequest with 15-minute intervals.
 * The real cadence is checked inside [doWork] using each profile's
 * [SchedulePolicy] or [ServerProfile.scheduledTasks].
 *
 * Persistence: Uses SharedPreferences "scheduled_tasks_state", key
 * "<serverId>:<taskId>", value = last-run wall-clock millis.
 */
class ScheduledTaskWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val application = applicationContext as? MineHostApplication ?: return Result.failure()
        application.profileRepository.loadProfiles()
        val profiles = application.profileRepository.profiles.value

        // Load scheduled tasks state from SharedPreferences
        val scheduledTasksPrefs = applicationContext.getSharedPreferences(
            SCHEDULED_TASKS_PREFS,
            Context.MODE_PRIVATE
        )

        // Process each online server
        for (profile in profiles) {
            val status = application.serverManager.getStatus(profile.id)
            if (status != ServerStatus.ONLINE) continue

            val tasksJson = profile.scheduledTasks
            val tasks = ScheduledTask.fromJson(tasksJson)
            if (tasks.isEmpty()) continue

            // Garbage collect stale keys for this server
            garbageCollectStateKeys(scheduledTasksPrefs, profile.id, tasks.map { it.id }.toSet())

            // Evaluate each task for due check
            val now = System.currentTimeMillis()
            val engineStartedAt = application.serverManager.getStartedAtMillis(profile.id) ?: System.currentTimeMillis()

            for (task in tasks) {
                if (!task.enabled) continue
                if (!isValidTask(task)) continue

                val lastRun = scheduledTasksPrefs.getLong(stateKey(profile.id, task.id), 0L)
                val floor = maxOf(lastRun, engineStartedAt)

                if (!isDue(task, now, lastRun, floor)) continue

                // Get player count if needed
                val playerCount = if (task.onlyWithPlayers) {
                    getPlayerCount(profile.id)
                } else {
                    null
                }

                // onlyWithPlayers deferral
                if (task.onlyWithPlayers && playerCount != null && playerCount == 0) {
                    scheduledTasksPrefs.edit().putLong(stateKey(profile.id, task.id), now).apply()
                    continue
                }

                // Stamp lastRun BEFORE dispatch
                scheduledTasksPrefs.edit().putLong(stateKey(profile.id, task.id), now).apply()

                // Build and execute steps
                val hasPlayers = (playerCount ?: 1) > 0
                val steps = buildSteps(task, profile, hasPlayers)

                if (steps.isEmpty()) continue

                // Execute the step chain
                return executeChain(application, profile, steps).let { result ->
                    if (result) {
                        Result.success()
                    } else {
                        Result.retry()
                    }
                }
            }
        }

        return Result.success()
    }

    private suspend fun executeChain(
        application: MineHostApplication,
        server: ServerProfile,
        steps: List<ScheduledStep>
    ): Boolean {
        for (step in steps) {
            if (step.delayMs > 0) {
                delay(step.delayMs)
            }

            // Re-check server status
            if (application.serverManager.getStatus(server.id) != ServerStatus.ONLINE) {
                Log.i(TAG, "Server ${server.id} no longer running, dropping the rest of the task")
                return true // Not a failure, just stopped
            }

            when {
                step.restart -> {
                    Log.i(TAG, "Scheduled restart in progress for ${server.id}")
                    application.serverManager.restartServer(server.id)
                    awaitRestart(application, server.id)
                    break
                }
                step.backup -> {
                    // Perform backup
                    val root = File(server.serverDirectory).canonicalFile
                    if (root.exists()) {
                        val metadata = BackupManagerV2.Metadata(
                            serverUuid = server.id,
                            engineId = server.engineId,
                            engineVersionId = server.engineVersionId,
                            javaVersion = application.catalogRepository.findVersion(server.engineVersionId)?.runtimeJavaVersion ?: 17,
                            levelName = server.levelName,
                            backupUid = server.backupUid,
                            serverName = server.name,
                        )
                        val result = BackupManagerV2(root).create(metadata, "scheduled-backup")
                        if (!result.success) {
                            Log.e(TAG, "Scheduled backup failed for ${server.id}: ${result.message}")
                            return false
                        }
                    }
                    break
                }
                step.command != null -> {
                    application.serverManager.sendCommand(server.id, step.command)
                }
            }
        }
        return true
    }

    private suspend fun awaitRestart(application: MineHostApplication, serverId: String) {
        val initiatedAt = System.currentTimeMillis()
        while (true) {
            delay(RESTART_WAITER_POLL_MS)
            if (application.serverManager.getStatus(serverId) != ServerStatus.ONLINE) return
            if (System.currentTimeMillis() - initiatedAt > RESTART_WAITER_TIMEOUT_MS) {
                Log.w(TAG, "Restart never reached the sleeping state, leaving the server as it is")
                return
            }
        }
    }

    private fun isValidTask(task: ScheduledTask): Boolean {
        val action = task.actionEnum ?: return false

        // Non-blank payload required for ANNOUNCE and COMMAND
        if (action == ScheduledAction.ANNOUNCE ||
            action == ScheduledAction.COMMAND) {
            if (task.payload.isNullOrBlank()) return false
        }

        if (action == ScheduledAction.SET_TIME && task.payload !in TIME_PRESETS) {
            return false
        }

        if (action == ScheduledAction.SET_WEATHER && task.payload !in WEATHER_PRESETS) {
            return false
        }

        // everyMin > 0 || 0 <= dailyAtMinutes < 1440
        val everyMin = task.everyMinutes ?: 0
        val dailyAt = task.dailyAtMinutes
        return everyMin > 0 || (dailyAt != null && dailyAt in 0 until 1440)
    }

    private fun isDue(
        task: ScheduledTask,
        now: Long,
        lastRun: Long,
        floor: Long,
    ): Boolean {
        val everyMin = task.everyMinutes
        val dailyAt = task.dailyAtMinutes

        return when {
            // everyMinutes > 0 takes priority over dailyAtMinutes
            everyMin != null && everyMin > 0 -> {
                now - maxOf(lastRun, floor) >= everyMin * 60_000L
            }
            dailyAt != null && dailyAt in 0..1439 -> {
                val cal = Calendar.getInstance(TimeZone.getDefault())
                cal.timeInMillis = now
                cal.set(Calendar.HOUR_OF_DAY, dailyAt / 60)
                cal.set(Calendar.MINUTE, dailyAt % 60)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val sched = cal.timeInMillis
                // 5-minute window; daily compares RAW lastRun, not max(lastRun, floor)
                now >= sched && now < sched + DAILY_WINDOW_MS && lastRun < sched
            }
            else -> false
        }
    }

    private fun buildSteps(
        task: ScheduledTask,
        server: ServerProfile,
        hasPlayers: Boolean,
    ): List<ScheduledStep> {
        val action = task.actionEnum ?: return emptyList()
        val payload = task.payload?.trim() ?: ""
        val warnFlag = hasPlayers && task.warn
        val warnMessage = task.warnMessage?.trim()?.takeIf { it.isNotEmpty() }

        return when (action) {
            ScheduledAction.ANNOUNCE -> {
                if (payload.isEmpty()) return emptyList()
                val legacy = applicationIsLegacyTellraw(server.id)
                listOf(ScheduledStep.command(0, TellrawBuilder.build(server.name, payload, legacy)))
            }
            ScheduledAction.SAVE -> {
                listOf(ScheduledStep.command(0, "save-all"))
            }
            ScheduledAction.RESTART ->
                buildRestartSteps(server, warnFlag, warnMessage)
            ScheduledAction.SET_TIME -> {
                if (payload !in TIME_PRESETS) return emptyList()
                listOf(ScheduledStep.command(0, "time set $payload"))
            }
            ScheduledAction.SET_WEATHER -> {
                if (payload !in WEATHER_PRESETS) return emptyList()
                listOf(ScheduledStep.command(0, "weather $payload"))
            }
            ScheduledAction.CLEAR_ITEMS -> {
                if (warnFlag) {
                    val message = warnMessage ?: DEFAULT_CLEAR_ITEMS_WARNING
                    listOf(
                        ScheduledStep.command(0, TellrawBuilder.build(server.name, message, false)),
                        ScheduledStep.command(CLEAR_ITEMS_WARN_DELAY_MS, "kill @e[type=item]"),
                    )
                } else {
                    listOf(ScheduledStep.command(0, "kill @e[type=item]"))
                }
            }
            ScheduledAction.COMMAND -> {
                if (payload.isEmpty()) return emptyList()
                listOf(ScheduledStep.command(0, payload.removePrefix("/")))
            }
            ScheduledAction.BACKUP -> {
                listOf(ScheduledStep.backup(0))
            }
        }
    }

    private fun applicationIsLegacyTellraw(serverId: String): Boolean {
        // TODO: Implement legacy tellraw support based on server configuration
        return false
    }

    private fun buildRestartSteps(
        server: ServerProfile,
        warnFlag: Boolean,
        warnMessage: String?,
    ): List<ScheduledStep> {
        val serverName = server.name

        if (!warnFlag) {
            return buildList {
                add(ScheduledStep.command(0, "save-all"))
                add(ScheduledStep.restart(RESTART_AFTER_SAVE_DELAY_MS))
            }
        }

        val steps = mutableListOf<ScheduledStep>()
        val countdown = COUNTDOWN_SECONDS

        var previousSeconds = countdown[0]
        var index = 0
        for (secs in countdown) {
            val delayMs = if (index == 0) 0L else (previousSeconds - secs) * 1000L
            val message = if (warnMessage != null) {
                warnMessage.replace("{seconds}", secs.toString())
            } else {
                "Server restarts in $secs seconds!"
            }
            steps.add(ScheduledStep.command(delayMs, TellrawBuilder.build(serverName, message, false)))
            previousSeconds = secs
            index++
        }

        steps.add(ScheduledStep.command(previousSeconds * 1000L, "save-all"))
        steps.add(ScheduledStep.restart(RESTART_AFTER_SAVE_DELAY_MS))
        return steps
    }

    private fun garbageCollectStateKeys(
        prefs: android.content.SharedPreferences,
        serverId: String,
        currentTaskIds: Set<String>
    ) {
        val prefix = "$serverId:"
        val editor = prefs.edit()
        var changed = false
        for (key in prefs.all.keys) {
            if (key.startsWith(prefix) && key.removePrefix(prefix) !in currentTaskIds) {
                editor.remove(key)
                changed = true
            }
        }
        if (changed) editor.apply()
    }

    private fun getPlayerCount(serverId: String): Int? {
        val state = com.example.server.players.PlayerStateProvider.getState(serverId).value
        return if (state.isTrackingAvailable) state.onlineNames.size else null
    }

    private fun stateKey(serverId: String, taskId: String): String = "$serverId:$taskId"

    companion object {
        private const val TAG = "ScheduledTaskWorker"
        const val SCHEDULED_TASKS_PREFS = "scheduled_tasks_state"

        private val TIME_PRESETS = listOf("day", "noon", "night", "midnight")
        private val WEATHER_PRESETS = listOf("clear", "rain", "thunder")

        const val DAILY_WINDOW_MS = 300_000L  // 5 minutes
        const val CLEAR_ITEMS_WARN_DELAY_MS = 30_000L
        const val RESTART_AFTER_SAVE_DELAY_MS = 3_000L
        const val RESTART_WAITER_POLL_MS = 1_000L
        const val RESTART_WAITER_TIMEOUT_MS = 120_000L
        const val DEFAULT_CLEAR_ITEMS_WARNING = "Dropped items will be cleared in 30 seconds!"

        val COUNTDOWN_SECONDS = intArrayOf(60, 30, 10)

        const val WORK_NAME = "MineHostScheduledTaskScheduler"

        /**
         * Schedule the periodic worker.
         * WorkManager only guarantees a periodic run every 15 minutes; the real cadence
         * is checked inside [doWork].
         */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ScheduledTaskWorker>(
                TICK_INTERVAL_MS, TimeUnit.MILLISECONDS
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

        // WorkManager PeriodicWorkRequest enforces a 15-minute minimum interval.
        const val TICK_INTERVAL_MS = 15 * 60 * 1000L
    }
}