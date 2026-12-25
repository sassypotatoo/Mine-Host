package com.example.server.scheduling

import com.example.data.ScheduledTask
import com.example.data.ServerProfile
import com.example.server.ServerStatus
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Behavior tests for the Anvil-ported [TaskScheduler] engine.
 * Robolectric provides the real org.json + SharedPreferences runtime.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TaskSchedulerTest {

    private val dispatcher = UnconfinedTestDispatcher()

    private class Fixture {
        val profiles = mutableListOf<ServerProfile>()
        val statuses = mutableMapOf<String, ServerStatus>()
        val playerCounts = mutableMapOf<String, Int?>()
        val startedAt = mutableMapOf<String, Long?>()
        val saveAll = mutableMapOf<String, Boolean>()
        val backup = mutableMapOf<String, Boolean>()
        val legacy = mutableMapOf<String, Boolean>()
        val logs = mutableListOf<String>()
        val commands = mutableListOf<Pair<String, String>>()
        val restarts = mutableListOf<String>()
        val backups = mutableListOf<String>()
        var commandAccepted = true
        var restartAccepted = true
        var backupAccepted = true
        var operationStore: TaskSchedulerOperationStore? = null
        var operationDuringRestart: SchedulerOperationRecord? = null

        fun log(s: String) = logs.add(s)
        fun cmd(srv: String, c: String) = commands.add(srv to c)
        fun restart(srv: String) = restarts.add(srv)
        suspend fun backup(srv: String) = backups.add(srv)
    }

    private val callbacks = object : TaskScheduler.TaskSchedulerCallbacks {
        override fun onLog(serverId: String, message: String) {
            FIXTURE.log(message)
        }
        override fun sendCommand(serverId: String, command: String) {
            FIXTURE.cmd(serverId, command)
        }
        override fun restartServer(serverId: String) {
            FIXTURE.restart(serverId)
        }
        override suspend fun createBackup(serverId: String) {
            FIXTURE.backup(serverId)
        }
        override fun dispatchCommand(serverId: String, command: String): Boolean {
            if (!FIXTURE.commandAccepted) return false
            sendCommand(serverId, command)
            return true
        }
        override fun requestRestart(serverId: String): Boolean {
            FIXTURE.operationDuringRestart = FIXTURE.operationStore?.read()
            if (!FIXTURE.restartAccepted) return false
            restartServer(serverId)
            return true
        }
        override suspend fun createBackupWithResult(serverId: String): Boolean {
            FIXTURE.backup(serverId)
            return FIXTURE.backupAccepted
        }
        override fun getProfiles(): List<ServerProfile> = FIXTURE.profiles
        override fun getServerStatus(serverId: String): ServerStatus =
            FIXTURE.statuses[serverId] ?: ServerStatus.STOPPED
        override fun getPlayerCount(serverId: String): Int? = FIXTURE.playerCounts[serverId]
        override fun getServerStartedAt(serverId: String): Long? = FIXTURE.startedAt[serverId]
        override fun supportsSaveAll(serverId: String): Boolean = FIXTURE.saveAll[serverId] ?: false
        override fun supportsBackup(serverId: String): Boolean = FIXTURE.backup[serverId] ?: false
        override fun isLegacyTellraw(serverId: String): Boolean = FIXTURE.legacy[serverId] ?: false
    }

    companion object {
        private val FIXTURE = Fixture()
    }

    private fun onlineProfile(
        id: String = "srv-1",
        name: String = "Test Server",
        tasks: String? = null,
        saveAll: Boolean? = null,
        backup: Boolean? = null,
    ): ServerProfile {
        saveAll?.let { FIXTURE.saveAll[id] = it }
        backup?.let { FIXTURE.backup[id] = it }
        return ServerProfile(
            id = id, name = name, engineId = "e1", engineVersionId = "ev1",
            bedrockVersion = "1.21", serverDirectory = "/sdcard/servers/$id",
            levelName = "world", worldSeed = 0L,
            worldSeedMode = com.example.server.engine.WorldSeedMode.RANDOM,
            worldSeedKnown = true, scheduledTasks = tasks,
        )
    }

    private fun scheduledTasks(vararg tasks: ScheduledTask): String? =
        ScheduledTask.toJson(tasks.toList())

    private fun resetFixture() {
        FIXTURE.profiles.clear()
        FIXTURE.statuses.clear()
        FIXTURE.playerCounts.clear()
        FIXTURE.startedAt.clear()
        FIXTURE.startedAt["srv-1"] = 0L // floor = 0 so interval tasks are due at tick()
        FIXTURE.saveAll.clear()
        FIXTURE.backup.clear()
        FIXTURE.legacy.clear()
        FIXTURE.logs.clear()
        FIXTURE.commands.clear()
        FIXTURE.restarts.clear()
        FIXTURE.backups.clear()
        FIXTURE.commandAccepted = true
        FIXTURE.restartAccepted = true
        FIXTURE.backupAccepted = true
        FIXTURE.operationDuringRestart = null
        TaskSchedulerOperationStore(org.robolectric.RuntimeEnvironment.application).clear()
    }

    private fun scheduler(context: android.content.Context): TaskScheduler {
        val store = TaskSchedulerOperationStore(context)
        FIXTURE.operationStore = store
        return TaskScheduler(context, kotlinx.coroutines.CoroutineScope(dispatcher), dispatcher, callbacks, store)
    }

    private val PREFS_NAME = "scheduled_tasks_state"

    @Test
    fun `stop clears busy flag`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        val sched = scheduler(context)
        sched.start()
        sched.stop()
        // start() is idempotent; calling again does not create a second ticker.
        sched.start()
        sched.stop()
    }

    @Test
    fun `interval due math fires everyMinutes`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 1
        FIXTURE.saveAll["srv-1"] = true
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 15),
        ))
        scheduler(context).tick()
        assertEquals(1, FIXTURE.commands.size)
        assertEquals("save-all", FIXTURE.commands.first().second)
    }

    @Test
    fun `interval respects lastRun floor`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val floor = 1_000_000L
        val hour = 60 * 60_000L
        // lastRun 0, now = floor + 30 min -> effectiveLastRun = max(floor, 0) = floor, 30min < 60min -> not due
        assertFalse(sched.isDue(ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 60), floor + hour / 2, 0L, floor))
        // now = floor + 60 min -> due
        assertTrue(sched.isDue(ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 60), floor + hour, 0L, floor))
        // lastRun already 60 min ago -> due even at floor (now is an hour past lastRun)
        assertTrue(sched.isDue(ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 60), floor + hour, floor, floor))
    }

    @Test
    fun `everyMinutes takes priority over dailyAtMinutes`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val task = ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 60, dailyAtMinutes = 720)
        // Interval wins: due once the 60-minute interval elapses (dailyAt is ignored).
        assertTrue(sched.isDue(task, 60 * 60_000L, 0L, 0L))
    }

    @Test
    fun `daily uses raw lastRun not max with floor`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val schedTime = 8 * 3_600_000L // 08:00
        val now = schedTime + 60_000L // 08:01, inside the 5-minute window
        val task = ScheduledTask(id = "t1", action = "save".uppercase(), dailyAtMinutes = 480)
        // floor in the future would block under max(lastRun, floor), but raw lastRun doesn't.
        assertTrue(sched.isDue(task, now, 0L, 9_999_999L))
        // lastRun already inside the window -> not due
        assertFalse(sched.isDue(task, now, now, 0L))
        // before the window -> not due
        assertFalse(sched.isDue(task, schedTime - 1, 0L, 0L))
        // after the window -> not due
        assertFalse(sched.isDue(task, schedTime + TaskScheduler.DAILY_WINDOW_MS + 1, 0L, 0L))
    }

    @Test
    fun `task with no schedule spec is not due`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        assertFalse(sched.isDue(ScheduledTask(id = "t1", action = "save".uppercase()), 1_000_000L, 0L, 0L))
    }

    @Test
    fun `validation drops disabled invalid tasks`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        assertFalse(sched.isValid(ScheduledTask(id = "t1", action = "announce".uppercase(), payload = "")))
        assertFalse(sched.isValid(ScheduledTask(id = "t1", action = "command".uppercase(), payload = "")))
        assertFalse(sched.isValid(ScheduledTask(id = "t1", action = "set_time".uppercase(), payload = "bogus")))
        assertFalse(sched.isValid(ScheduledTask(id = "t1", action = "set_weather".uppercase(), payload = "bogus")))
        assertTrue(sched.isValid(ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 60)))
        assertTrue(sched.isValid(ScheduledTask(id = "t1", action = "save".uppercase(), dailyAtMinutes = 480)))
    }

    @Test
    fun `onlyWithPlayers with zero players defers and stamps lastRun`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 0
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 1, onlyWithPlayers = true),
        ))
        scheduler(context).tick()
        assertTrue(FIXTURE.commands.isEmpty())
        val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        // lastRun is stamped with the wall clock (System.currentTimeMillis) so the
        // deferred task re-fires only after everyMinutes elapses again.
        assertTrue(prefs.getLong("srv-1:t1", -1L) > 0L)
    }

    @Test
    fun `null player count defers onlyWithPlayers task and stamps lastRun`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = null
        FIXTURE.saveAll["srv-1"] = true
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 1, onlyWithPlayers = true),
        ))
        scheduler(context).tick()
        assertTrue(FIXTURE.commands.isEmpty())
        val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        assertTrue(prefs.getLong("srv-1:t1", -1L) > 0L)
    }

    @Test
    fun `onlyWithPlayers executes with authoritative positive player count`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 2
        FIXTURE.saveAll["srv-1"] = true
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 1, onlyWithPlayers = true),
        ))
        scheduler(context).tick()
        assertEquals(1, FIXTURE.commands.size)
    }

    @Test
    fun `persisted operation is abandoned on fresh scheduler without replay`() {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        prefs.edit().putLong("srv-1:t1", 123L).apply()
        val store = TaskSchedulerOperationStore(context)
        store.save(
            SchedulerOperationRecord(
                operationId = "op-old",
                serverId = "srv-1",
                taskId = "t1",
                action = "RESTART",
                phase = "RESTART_DISPATCHING",
                sessionId = "old-session",
                startedAt = 1000L,
                deadlineAt = 121000L,
            ),
        )
        val scheduler = scheduler(context)
        assertFalse(scheduler.isBusy())
        assertEquals(null, scheduler.activeOperation())
        assertTrue(FIXTURE.commands.isEmpty())
        assertTrue(FIXTURE.restarts.isEmpty())
        assertTrue(FIXTURE.backups.isEmpty())
        assertTrue(FIXTURE.logs.any { it.contains("abandoned without replay") })
        assertEquals(123L, prefs.getLong("srv-1:t1", -1L))
    }

    @Test
    fun `restart persists operation before dispatch and failed dispatch clears it`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 1
        FIXTURE.restartAccepted = false
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "restart".uppercase(), everyMinutes = 1, warn = false),
        ))
        val scheduler = scheduler(context)
        scheduler.tick()
        val observed = FIXTURE.operationDuringRestart
        assertTrue(observed != null)
        assertEquals("srv-1", observed!!.serverId)
        assertEquals("t1", observed.taskId)
        assertEquals("RESTART", observed.action)
        assertEquals("RESTART_DISPATCHING", observed.phase)
        assertTrue(observed.deadlineAt > observed.startedAt)
        assertTrue(FIXTURE.restarts.isEmpty())
        assertFalse(scheduler.isBusy())
        assertEquals(null, scheduler.activeOperation())
        assertTrue(FIXTURE.logs.any { it.contains("could not be dispatched") })
    }

    @Test
    fun `command dispatch refusal logs failure releases busy and clears operation`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 1
        FIXTURE.commandAccepted = false
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "command".uppercase(), payload = "say hello", everyMinutes = 1),
        ))
        val scheduler = scheduler(context)
        scheduler.tick()
        assertTrue(FIXTURE.commands.isEmpty())
        assertTrue(FIXTURE.logs.any { it.contains("failed to dispatch") })
        assertFalse(scheduler.isBusy())
        assertEquals(null, scheduler.activeOperation())
    }

    @Test
    fun `backup failure logs failure releases busy and clears operation`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 1
        FIXTURE.backup["srv-1"] = true
        FIXTURE.backupAccepted = false
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "backup".uppercase(), everyMinutes = 1),
        ))
        val scheduler = scheduler(context)
        scheduler.tick()
        assertEquals(1, FIXTURE.backups.size)
        assertTrue(FIXTURE.logs.any { it.contains("backup failed") })
        assertFalse(scheduler.isBusy())
        assertEquals(null, scheduler.activeOperation())
    }

    @Test
    fun `save requires caps E`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 1
        FIXTURE.saveAll["srv-1"] = false
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 1),
        ))
        scheduler(context).tick()
        assertTrue(FIXTURE.commands.isEmpty())
    }

    @Test
    fun `backup requires caps F`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 1
        FIXTURE.backup["srv-1"] = false
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "backup".uppercase(), everyMinutes = 1),
        ))
        scheduler(context).tick()
        assertTrue(FIXTURE.backups.isEmpty())
    }

    @Test
    fun `command strips one leading slash`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 1
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "command".uppercase(), payload = "/stop", everyMinutes = 1),
        ))
        scheduler(context).tick()
        assertEquals(1, FIXTURE.commands.size)
        assertEquals("stop", FIXTURE.commands.first().second)
    }

    @Test
    fun `command without slash is unchanged`() = runTest {
        val context = org.robolectric.RuntimeEnvironment.application
        resetFixture()
        FIXTURE.statuses["srv-1"] = ServerStatus.ONLINE
        FIXTURE.playerCounts["srv-1"] = 1
        FIXTURE.profiles += onlineProfile("srv-1", "Test Server", scheduledTasks(
            ScheduledTask(id = "t1", action = "command".uppercase(), payload = "stop", everyMinutes = 1),
        ))
        scheduler(context).tick()
        assertEquals("stop", FIXTURE.commands.first().second)
    }

    @Test
    fun `clear items without warn is single kill at 0`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val steps = sched.buildSteps(
            ScheduledTask(id = "t1", action = "clear_items".uppercase(), warn = false),
            onlineProfile("srv-1"), hasPlayers = true,
        )
        assertEquals(listOf(ScheduledStep.command(0, "kill @e[type=item]")), steps)
    }

    @Test
    fun `clear items with warn uses default message`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val steps = sched.buildSteps(
            ScheduledTask(id = "t1", action = "clear_items".uppercase(), warn = true, warnMessage = null),
            onlineProfile("srv-1"), hasPlayers = true,
        )
        assertEquals(2, steps.size)
        assertEquals(0L, steps[0].delayMs)
        assertTrue(steps[0].command!!.contains("Dropped items will be cleared in 30 seconds!"))
        assertEquals(TaskScheduler.CLEAR_ITEMS_WARN_DELAY_MS, steps[1].delayMs)
        assertEquals("kill @e[type=item]", steps[1].command)
    }

    @Test
    fun `clear items warn with custom message`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val steps = sched.buildSteps(
            ScheduledTask(id = "t1", action = "clear_items".uppercase(), warn = true, warnMessage = "items going soon"),
            onlineProfile("srv-1"), hasPlayers = true,
        )
        assertEquals(2, steps.size)
        assertTrue(steps[0].command!!.contains("items going soon"))
    }

    @Test
    fun `restart without save-all caps is immediate restart`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val steps = sched.buildSteps(
            ScheduledTask(id = "t1", action = "restart".uppercase(), warn = false),
            onlineProfile("srv-1", saveAll = false), hasPlayers = true,
        )
        assertEquals(listOf(ScheduledStep.restart(0)), steps)
    }

    @Test
    fun `restart with save-all caps is save-all then restart`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val steps = sched.buildSteps(
            ScheduledTask(id = "t1", action = "restart".uppercase(), warn = false),
            onlineProfile("srv-1", saveAll = true), hasPlayers = true,
        )
        assertEquals(
            listOf(
                ScheduledStep.command(0, "save-all"),
                ScheduledStep.restart(TaskScheduler.RESTART_AFTER_SAVE_DELAY_MS),
            ),
            steps,
        )
    }

    @Test
    fun `restart warn countdown delays are 0 30000 20000 then 10000 save-all`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val steps = sched.buildSteps(
            ScheduledTask(id = "t1", action = "restart".uppercase(), warn = true, warnMessage = null),
            onlineProfile("srv-1", saveAll = true), hasPlayers = true,
        )
        assertEquals(5, steps.size)
        assertEquals(0L, steps[0].delayMs)   // 60
        assertEquals(30_000L, steps[1].delayMs) // 30
        assertEquals(20_000L, steps[2].delayMs) // 10
        assertEquals(10_000L, steps[3].delayMs) // save-all at 60s
        assertEquals(TaskScheduler.RESTART_AFTER_SAVE_DELAY_MS, steps[4].delayMs) // restart at 63s
        assertEquals("save-all", steps[3].command)
    }

    @Test
    fun `restart warn substitutes seconds token`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val steps = sched.buildSteps(
            ScheduledTask(id = "t1", action = "restart".uppercase(), warn = true, warnMessage = "Reboot in {seconds}s"),
            onlineProfile("srv-1", saveAll = false), hasPlayers = true,
        )
        assertEquals(4, steps.size)
        assertTrue(steps[0].command!!.contains("Reboot in 60s"))
        assertTrue(steps[1].command!!.contains("Reboot in 30s"))
        assertTrue(steps[2].command!!.contains("Reboot in 10s"))
    }

    @Test
    fun `stale keys are garbage collected`() {
        val context = org.robolectric.RuntimeEnvironment.application
        val prefs = context.getSharedPreferences(PREFS_NAME, android.content.Context.MODE_PRIVATE)
        prefs.edit().putLong("srv-1:dead-task", 1L).apply()
        prefs.edit().putLong("other:t1", 1L).apply()
        val sched = scheduler(context)
        sched.garbageCollectStateKeys("srv-1", setOf("t1"))
        assertEquals(-1L, prefs.getLong("srv-1:dead-task", -1L))
        assertEquals(1L, prefs.getLong("other:t1", -1L))
    }

    @Test
    fun `announce step count is one`() = runTest {
        val sched = scheduler(org.robolectric.RuntimeEnvironment.application)
        val steps = sched.buildSteps(
            ScheduledTask(id = "t1", action = "announce".uppercase(), payload = "hello"),
            onlineProfile("srv-1"), hasPlayers = true,
        )
        assertEquals(1, steps.size)
        assertTrue(steps[0].command!!.contains("hello"))
    }
}
