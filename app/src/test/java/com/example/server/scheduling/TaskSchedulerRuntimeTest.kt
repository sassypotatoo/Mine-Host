package com.example.server.scheduling

import android.content.Context
import com.example.data.ActiveServerRuntimeState
import com.example.data.ScheduledTask
import com.example.data.ServerProfile
import com.example.data.ServerRuntimeEvent
import com.example.server.ServerStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TaskSchedulerRuntimeTest {

    private class FakeBackend : TaskSchedulerBackend {
        val listeners = mutableListOf<(ServerRuntimeEvent) -> Unit>()
        val profilesList = mutableListOf<ServerProfile>()
        val statuses = mutableMapOf<String, ServerStatus>()
        val sessions = mutableMapOf<String, String?>()
        val verified = mutableMapOf<String, Boolean>()
        val playerCounts = mutableMapOf<String, Int?>()
        val startedAt = mutableMapOf<String, Long?>()
        val saveAll = mutableMapOf<String, Boolean>()
        val backupSupported = mutableMapOf<String, Boolean>()
        val legacy = mutableMapOf<String, Boolean>()
        val snapshots = mutableMapOf<String, ActiveServerRuntimeState>()

        val logs = mutableListOf<String>()
        val commands = mutableListOf<Pair<String, String>>()
        val restarts = mutableListOf<String>()
        val backups = mutableListOf<String>()

        var commandAccepted = true
        var restartAccepted = true
        var backupAccepted = true
        var restartStopsServer = false

        override fun emitLog(serverId: String, message: String) {
            logs.add("$serverId:$message")
        }

        override fun sendCommand(serverId: String, command: String): Boolean {
            if (!commandAccepted) return false
            commands.add(serverId to command)
            return true
        }

        override fun restartServer(serverId: String): Boolean {
            if (!restartAccepted) return false
            restarts.add(serverId)
            if (restartStopsServer) {
                statuses[serverId] = ServerStatus.STOPPED
                verified[serverId] = false
            }
            return true
        }

        override suspend fun createBackup(serverId: String): Boolean {
            if (!backupAccepted) return false
            backups.add(serverId)
            return true
        }

        override fun profiles(): List<ServerProfile> = profilesList.toList()
        override fun serverStatus(serverId: String): ServerStatus =
            statuses[serverId] ?: ServerStatus.STOPPED
        override fun runtimeSessionId(serverId: String): String? = sessions[serverId]
        override fun isVerifiedOnline(serverId: String): Boolean = verified[serverId] == true
        override fun playerCount(serverId: String): Int? = playerCounts[serverId]
        override fun startedAt(serverId: String): Long? = startedAt[serverId]
        override fun supportsSaveAll(serverId: String): Boolean = saveAll[serverId] == true
        override fun supportsBackup(serverId: String): Boolean = backupSupported[serverId] == true
        override fun isLegacyTellraw(serverId: String): Boolean = legacy[serverId] == true
        override fun addStatusListener(listener: (ServerRuntimeEvent) -> Unit) {
            listeners += listener
        }
        override fun removeStatusListener(listener: (ServerRuntimeEvent) -> Unit) {
            listeners -= listener
        }
        override fun runtimeSnapshots(serverIds: Collection<String>): Map<String, ActiveServerRuntimeState> =
            serverIds.mapNotNull { id -> snapshots[id]?.let { id to it } }.toMap()

        fun emit(event: ServerRuntimeEvent) {
            listeners.toList().forEach { it(event) }
        }
    }

    private fun profile(id: String = "srv-1", tasks: String? = null): ServerProfile =
        ServerProfile(
            id = id,
            name = "Test Server",
            engineId = "java_paper",
            engineVersionId = "ev1",
            bedrockVersion = "1.21",
            serverDirectory = "/sdcard/servers/$id",
            levelName = "world",
            worldSeed = 0L,
            worldSeedMode = com.example.server.engine.WorldSeedMode.RANDOM,
            worldSeedKnown = true,
            scheduledTasks = tasks,
        )

    private fun tasks(vararg tasks: ScheduledTask): String =
        ScheduledTask.toJson(tasks.toList())!!

    private fun clearState(context: Context) {
        TaskSchedulerOperationStore(context).clear()
        context.getSharedPreferences("scheduled_tasks_state", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun markOnline(
        backend: FakeBackend,
        id: String = "srv-1",
        session: String = "session-1",
    ) {
        backend.statuses[id] = ServerStatus.ONLINE
        backend.sessions[id] = session
        backend.verified[id] = true
        backend.snapshots[id] = ActiveServerRuntimeState(
            serverId = id,
            sessionId = session,
            status = ServerStatus.ONLINE,
            processAlive = true,
        )
    }

    @Test
    fun `listener registered before start and already online snapshot starts one ticker`() {
        val context = RuntimeEnvironment.application
        clearState(context)
        val backend = FakeBackend()
        val p = profile()
        backend.profilesList += p
        markOnline(backend)
        val dispatcher = UnconfinedTestDispatcher()
        val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
        try {
            assertEquals(1, backend.listeners.size)
            assertTrue(runtime.scheduler.isTickerRunning())
            assertEquals(1, runtime.scheduler.tickerStartCount())
            assertEquals(setOf("srv-1"), runtime.verifiedOnlineServerIds())
            // Repeated reconciliation is idempotent.
            runtime.reconcile()
            runtime.reconcile()
            assertEquals(1, runtime.scheduler.tickerStartCount())
        } finally {
            runtime.close()
        }
    }

    @Test
    fun `duplicate online events create only one ticker`() {
        val context = RuntimeEnvironment.application
        clearState(context)
        val backend = FakeBackend()
        backend.profilesList += profile()
        val dispatcher = UnconfinedTestDispatcher()
        val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
        try {
            assertFalse(runtime.scheduler.isTickerRunning())
            markOnline(backend)
            val event = ServerRuntimeEvent("srv-1", "session-1", ServerStatus.ONLINE, processAlive = true)
            backend.emit(event)
            backend.emit(event)
            assertTrue(runtime.scheduler.isTickerRunning())
            assertEquals(1, runtime.scheduler.tickerStartCount())
        } finally {
            runtime.close()
        }
    }

    @Test
    fun `terminal event stops only when no verified server remains and stale session is ignored`() {
        val context = RuntimeEnvironment.application
        clearState(context)
        val backend = FakeBackend()
        backend.profilesList += profile("srv-1")
        backend.profilesList += profile("srv-2")
        val dispatcher = UnconfinedTestDispatcher()
        val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
        try {
            markOnline(backend, "srv-1", "session-a")
            markOnline(backend, "srv-2", "session-b")
            backend.emit(ServerRuntimeEvent("srv-1", "session-a", ServerStatus.ONLINE, processAlive = true))
            backend.emit(ServerRuntimeEvent("srv-2", "session-b", ServerStatus.ONLINE, processAlive = true))
            assertTrue(runtime.scheduler.isTickerRunning())

            // Stale session event for srv-1 must not remove srv-1's newer claimed session.
            backend.emit(ServerRuntimeEvent("srv-1", "old-session", ServerStatus.STOPPED))
            assertEquals(setOf("srv-1", "srv-2"), runtime.verifiedOnlineServerIds())
            assertTrue(runtime.scheduler.isTickerRunning())

            // Stopping srv-1 leaves srv-2 online -> ticker remains.
            backend.statuses["srv-1"] = ServerStatus.STOPPED
            backend.verified["srv-1"] = false
            backend.emit(ServerRuntimeEvent("srv-1", "session-a", ServerStatus.STOPPED))
            assertTrue(runtime.scheduler.isTickerRunning())
            assertEquals(setOf("srv-2"), runtime.verifiedOnlineServerIds())

            // Stopping last online server stops ticker.
            backend.statuses["srv-2"] = ServerStatus.CRASHED
            backend.verified["srv-2"] = false
            backend.emit(ServerRuntimeEvent("srv-2", "session-b", ServerStatus.CRASHED))
            assertFalse(runtime.scheduler.isTickerRunning())
            assertTrue(runtime.verifiedOnlineServerIds().isEmpty())
        } finally {
            runtime.close()
        }
    }

    @Test
    fun `non online lease status and unverified online snapshot never start ticker or commands`() {
        val context = RuntimeEnvironment.application
        clearState(context)
        val backend = FakeBackend()
        backend.profilesList += profile(
            "srv-1",
            tasks(ScheduledTask(id = "t1", action = "command".uppercase(), payload = "say hi", everyMinutes = 1)),
        )
        backend.startedAt["srv-1"] = 0L
        backend.playerCounts["srv-1"] = 1
        val dispatcher = UnconfinedTestDispatcher()
        val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
        try {
            // Lease acquired / process started but not ONLINE.
            backend.statuses["srv-1"] = ServerStatus.PROCESS_STARTED
            backend.sessions["srv-1"] = "session-1"
            backend.verified["srv-1"] = false
            backend.emit(ServerRuntimeEvent("srv-1", "session-1", ServerStatus.PROCESS_STARTED, processAlive = true))
            assertFalse(runtime.scheduler.isTickerRunning())

            // ONLINE status but no live runtime session / processAlive false.
            backend.statuses["srv-1"] = ServerStatus.ONLINE
            backend.sessions["srv-1"] = null
            backend.verified["srv-1"] = false
            backend.snapshots["srv-1"] = ActiveServerRuntimeState(
                serverId = "srv-1",
                sessionId = null,
                status = ServerStatus.ONLINE,
                processAlive = false,
            )
            runtime.reconcile()
            backend.emit(ServerRuntimeEvent("srv-1", "session-1", ServerStatus.ONLINE, processAlive = false))
            assertFalse(runtime.scheduler.isTickerRunning())
            assertTrue(backend.commands.isEmpty())
        } finally {
            runtime.close()
        }
    }

    @Test
    fun `process recreation with persisted status but no live runtime stays idle and abandons operation`() {
        val context = RuntimeEnvironment.application
        clearState(context)
        context.getSharedPreferences("scheduled_tasks_state", Context.MODE_PRIVATE)
            .edit().putLong("srv-1:t1", 111L).commit()
        TaskSchedulerOperationStore(context).save(
            SchedulerOperationRecord(
                operationId = "op-1",
                serverId = "srv-1",
                taskId = "t1",
                action = "RESTART",
                phase = "RESTART_DISPATCHING",
                sessionId = "dead-session",
                startedAt = 1L,
                deadlineAt = 120_001L,
            ),
        )
        val backend = FakeBackend()
        backend.profilesList += profile(
            "srv-1",
            tasks(ScheduledTask(id = "t1", action = "command".uppercase(), payload = "say hi", everyMinutes = 1)),
        )
        backend.statuses["srv-1"] = ServerStatus.ONLINE // persisted status only
        backend.sessions["srv-1"] = null
        backend.verified["srv-1"] = false
        backend.snapshots["srv-1"] = ActiveServerRuntimeState(
            serverId = "srv-1",
            status = ServerStatus.STOPPED,
            processAlive = false,
        )
        val dispatcher = UnconfinedTestDispatcher()
        val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
        try {
            assertFalse(runtime.scheduler.isTickerRunning())
            assertFalse(runtime.scheduler.isBusy())
            assertEquals(null, runtime.scheduler.activeOperation())
            assertTrue(backend.commands.isEmpty())
            assertTrue(backend.restarts.isEmpty())
            assertTrue(backend.backups.isEmpty())
            assertTrue(backend.logs.any { it.contains("abandoned without replay") })
            assertEquals(
                111L,
                context.getSharedPreferences("scheduled_tasks_state", Context.MODE_PRIVATE)
                    .getLong("srv-1:t1", -1L),
            )
        } finally {
            runtime.close()
        }
    }

    @Test
    fun `delayed chain aborts on exact session stop and stale session cannot cancel it`() = runTest {
        val context = RuntimeEnvironment.application
        clearState(context)
        val backend = FakeBackend()
        backend.profilesList += profile(
            "srv-1",
            tasks(ScheduledTask(id = "t1", action = "clear_items".uppercase(), everyMinutes = 1, warn = true)),
        )
        backend.startedAt["srv-1"] = 0L
        backend.playerCounts["srv-1"] = 1
        val dispatcher = StandardTestDispatcher(testScheduler)
        val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
        try {
            markOnline(backend, "srv-1", "new-session")
            backend.emit(ServerRuntimeEvent("srv-1", "new-session", ServerStatus.ONLINE, processAlive = true))
            runCurrent()
            // Tick + first tellraw command; second kill command is delayed 30 s.
            assertEquals(1, backend.commands.size)
            assertTrue(backend.commands.first().second.contains("tellraw"))
            assertTrue(runtime.scheduler.isBusy())

            // Stale old session terminal event cannot cancel the new-session chain.
            backend.emit(ServerRuntimeEvent("srv-1", "old-session", ServerStatus.STOPPED))
            assertTrue(runtime.scheduler.isBusy())
            advanceTimeBy(TaskScheduler.CLEAR_ITEMS_WARN_DELAY_MS)
            runCurrent()
            assertEquals(2, backend.commands.size)
            assertEquals("kill @e[type=item]", backend.commands[1].second)
            assertFalse(runtime.scheduler.isBusy())
        } finally {
            runtime.close()
        }
    }

    @Test
    fun `exact session terminal event cancels delayed step and clears busy`() = runTest {
        val context = RuntimeEnvironment.application
        clearState(context)
        val backend = FakeBackend()
        backend.profilesList += profile(
            "srv-1",
            tasks(ScheduledTask(id = "t1", action = "clear_items".uppercase(), everyMinutes = 1, warn = true)),
        )
        backend.startedAt["srv-1"] = 0L
        backend.playerCounts["srv-1"] = 1
        val dispatcher = StandardTestDispatcher(testScheduler)
        val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
        try {
            markOnline(backend, "srv-1", "session-1")
            backend.emit(ServerRuntimeEvent("srv-1", "session-1", ServerStatus.ONLINE, processAlive = true))
            runCurrent()
            assertEquals(1, backend.commands.size)
            assertTrue(runtime.scheduler.isBusy())

            backend.statuses["srv-1"] = ServerStatus.STOPPED
            backend.verified["srv-1"] = false
            backend.emit(ServerRuntimeEvent("srv-1", "session-1", ServerStatus.STOPPED))
            runCurrent()
            assertFalse(runtime.scheduler.isBusy())
            assertFalse(runtime.scheduler.isTickerRunning())
            advanceTimeBy(TaskScheduler.CLEAR_ITEMS_WARN_DELAY_MS)
            runCurrent()
            // The delayed kill command must not dispatch after the terminal event.
            assertEquals(1, backend.commands.size)
        } finally {
            runtime.close()
        }
    }

    @Test
    fun `all eight actions route through production backend boundary`() = runTest {
        val context = RuntimeEnvironment.application
        val dispatcher = StandardTestDispatcher(testScheduler)

        fun runSingle(action: String, payload: String? = null, warn: Boolean = true, configure: (FakeBackend) -> Unit = {}): FakeBackend {
            clearState(context)
            val backend = FakeBackend()
            backend.profilesList += profile(
                "srv-1",
                tasks(ScheduledTask(id = "t1", action = action.uppercase(), payload = payload, everyMinutes = 1, warn = warn)),
            )
            backend.startedAt["srv-1"] = 0L
            backend.playerCounts["srv-1"] = 1
            backend.saveAll["srv-1"] = true
            backend.backupSupported["srv-1"] = true
            markOnline(backend, "srv-1", "session-1")
            configure(backend)
            val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
            try {
                runtime.scheduler.tick()
                runCurrent()
                if (action == "restart") {
                    advanceTimeBy(TaskScheduler.RESTART_AFTER_SAVE_DELAY_MS)
                    runCurrent()
                    advanceTimeBy(TaskScheduler.RESTART_WAITER_POLL_MS)
                    runCurrent()
                }
            } finally {
                runtime.close()
            }
            return backend
        }

        // ANNOUNCE
        var backend = runSingle("announce", "hello")
        assertTrue(backend.commands.single().second.contains("tellraw @a"))
        assertTrue(backend.commands.single().second.contains("hello"))

        // SAVE
        backend = runSingle("save")
        assertEquals("save-all", backend.commands.single().second)

        // SET_TIME
        backend = runSingle("set_time", "day")
        assertEquals("time set day", backend.commands.single().second)

        // SET_WEATHER
        backend = runSingle("set_weather", "rain")
        assertEquals("weather rain", backend.commands.single().second)

        // CLEAR_ITEMS
        backend = runSingle("clear_items", warn = false)
        assertEquals("kill @e[type=item]", backend.commands.single().second)

        // COMMAND strips one leading slash
        backend = runSingle("command", "/say hi")
        assertEquals("say hi", backend.commands.single().second)

        // BACKUP
        backend = runSingle("backup")
        assertEquals(listOf("srv-1"), backend.backups)
        assertTrue(backend.commands.isEmpty())

        // RESTART (dispatch accepted; server leaves ONLINE, await returns, busy clears)
        backend = runSingle("restart", warn = false) { it.restartStopsServer = true }
        assertEquals(listOf("srv-1"), backend.restarts)
        assertTrue(backend.logs.any { it.contains("Scheduled restart in progress") })
    }

    @Test
    fun `capability false skips save and backup without fake success`() = runTest {
        val context = RuntimeEnvironment.application
        clearState(context)
        val backend = FakeBackend()
        backend.profilesList += profile(
            "srv-1",
            tasks(
                ScheduledTask(id = "t1", action = "save".uppercase(), everyMinutes = 1),
                ScheduledTask(id = "t2", action = "backup".uppercase(), everyMinutes = 1),
            ),
        )
        backend.startedAt["srv-1"] = 0L
        backend.playerCounts["srv-1"] = 1
        backend.saveAll["srv-1"] = false
        backend.backupSupported["srv-1"] = false
        markOnline(backend, "srv-1", "session-1")
        val dispatcher = StandardTestDispatcher(testScheduler)
        val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
        try {
            runtime.scheduler.tick()
            runCurrent()
            assertTrue(backend.commands.isEmpty())
            assertTrue(backend.backups.isEmpty())
            assertFalse(runtime.scheduler.isBusy())
        } finally {
            runtime.close()
        }
    }

    @Test
    fun `busy gate prevents second chain while delayed chain is active`() = runTest {
        val context = RuntimeEnvironment.application
        clearState(context)
        val backend = FakeBackend()
        backend.profilesList += profile(
            "srv-1",
            tasks(ScheduledTask(id = "t1", action = "clear_items".uppercase(), everyMinutes = 1, warn = true)),
        )
        backend.startedAt["srv-1"] = 0L
        backend.playerCounts["srv-1"] = 1
        markOnline(backend, "srv-1", "session-1")
        val dispatcher = StandardTestDispatcher(testScheduler)
        val runtime = TaskSchedulerRuntime(context, CoroutineScope(dispatcher), backend, dispatcher)
        try {
            runtime.scheduler.tick()
            runCurrent()
            assertEquals(1, backend.commands.size)
            assertTrue(runtime.scheduler.isBusy())
            // A second tick while busy must be a no-op.
            runtime.scheduler.tick()
            runCurrent()
            assertEquals(1, backend.commands.size)
            advanceTimeBy(TaskScheduler.CLEAR_ITEMS_WARN_DELAY_MS)
            runCurrent()
            assertFalse(runtime.scheduler.isBusy())
            assertEquals(2, backend.commands.size)
        } finally {
            runtime.close()
        }
    }
}
