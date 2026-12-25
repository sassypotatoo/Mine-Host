package com.example.server.scheduling

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.data.ScheduledAction
import com.example.data.ScheduledTask
import com.example.data.ServerProfile
import com.example.server.ServerStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

/**
 * Direct port of Anvil MC's `LM1/i` (TaskScheduler) execution engine, recovered from
 * `anvil-decode/smali/M1/{i,h,c,d,e}.smali` and
 * `anvil-decode/smali/com/armmc/app/ui/servers/ScheduledTask.smali`.
 * Recovery doc: `anvil-re-notes/porting/scheduler-execution-recovery.md`.
 *
 * Threading adaptation: Anvil uses a dedicated `HandlerThread("ScheduleThread")` with
 * `postDelayed` chaining. MineHost uses a coroutine ticker on [scope] with `delay`
 * deltas — same 15000 ms tick, same busy gate, same sequential step semantics.
 *
 * Persisted state is identical: SharedPreferences "scheduled_tasks_state", key
 * `"<serverId>:<taskId>"`, value = last-run wall-clock millis, written BEFORE the
 * chain is dispatched; stale keys are garbage-collected every tick.
 *
 * Documented exclusions/adaptations (nothing silently dropped):
 * - NetherNet idle-restart check (`M1/i.smali:225-412`): NOT ported — it depends on
 *   Anvil's NetherNet relay state machine (`I1/y`, `I1/I`, `I1/b`), which MineHost
 *   does not have (MineHost uses FRP tunnels). Deferred to a relay/transport batch.
 * - Chunky pregen / benchmark suppression (`M1/i.smali:637-661`): NOT ported —
 *   F61 pre-generation now exists as `com.example.server.setup.ChunkyPregenOrchestrator`
 *   and runs during the startup preflight, but [TaskScheduler] callbacks still have no
 *   pregen-active gate, and MineHost still has no BenchmarkService equivalent.
 * - Sleeping/paused server states: no MineHost equivalents; selection is ONLINE only.
 * - Restart-waiter (`LM1/h` flag 0): Anvil polls for the server process to die and
 *   then re-starts it through its sleep controller (`O1/k`). MineHost's
 *   [TaskSchedulerCallbacks.restartServer] performs the whole stop+start cycle, so
 *   the waiter only keeps the busy gate held until the server leaves ONLINE, with
 *   Anvil's exact 1000 ms poll / 120000 ms timeout / timeout log message.
 * - `caps.G` (supported-action set): no MineHost equivalent — all 8 actions are
 *   constructible; `caps.E`/`caps.F` remain per-server gates via the callbacks.
 * - Backup execution: Anvil launches a LiveBackup coroutine job that does save-off →
 *   zip → upload to Google Drive → save-on, logging `scheduled_console_backup_*`
 *   strings to the console. MineHost routes through [TaskSchedulerCallbacks.createBackup]
 *   which performs the equivalent consistent-save + snapshot via `BackupManagerV2`.
 *
 * CLEAR_ITEMS warn message follows the SMALI, not the recovery doc's earlier
 * inference: when `warnMessage` is null/blank the default resource string
 * "Dropped items will be cleared in 30 seconds!" is used (`M1/i.smali:1144-1156`
 * keeps the preloaded default in v4 when v11 is null; `cond_27` overwrites v4
 * only when v11 is non-null).
 */
class TaskScheduler(
    context: Context,
    private val scope: CoroutineScope,
    /** Coroutine the ticker and step chain run on. Anvil: its `ScheduleThread`. */
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val callbacks: TaskSchedulerCallbacks,
    private val operationStore: TaskSchedulerOperationStore = TaskSchedulerOperationStore(context),
) {
    /**
     * Callback sink — replaces Anvil's `n4/b` console/socket sink plus the service
     * calls the engine makes. Implemented by the wiring layer (see MineHostApplication).
     */
    interface TaskSchedulerCallbacks {
        /** Console log line (Anvil `n4/b.h`). */
        fun onLog(serverId: String, message: String)

        /** Console command transport (Anvil Jar/Pumpkin EXECUTE_COMMAND intents). */
        fun sendCommand(serverId: String, command: String)

        /** Full stop+start cycle (Anvil `A1/b.b` + `u1/S` + sleep-controller restart). */
        fun restartServer(serverId: String)

        /**
         * Backup dispatch (Anvil LiveBackup job). Called as a suspend so the chain
         * coroutine waits for completion before releasing the busy gate, matching
         * Anvil's callback-driven `busy = false` in the LiveBackup completion handler.
         */
        suspend fun createBackup(serverId: String)

        /** All server profiles (Anvil `Y1/j4.l()`). */
        fun getProfiles(): List<ServerProfile>

        /** Runtime status for server selection and step re-checks. */
        fun getServerStatus(serverId: String): ServerStatus

        /** Online player count, or null when unavailable (Anvil `LM1/i.c`). */
        fun getPlayerCount(serverId: String): Int?

        /** Process start wall-clock millis, or null (Anvil `ServerData.getStartedAt`). */
        fun getServerStartedAt(serverId: String): Long?

        /** Anvil `caps.E` — server accepts the `save-all` console command. */
        fun supportsSaveAll(serverId: String): Boolean

        /** Anvil `caps.F` — server supports backup. */
        fun supportsBackup(serverId: String): Boolean

        /** Anvil `caps.b == Y1/m1.b` — legacy rawtext tellraw (Bedrock) vs modern JSON. */
        fun isLegacyTellraw(serverId: String): Boolean

        /**
         * Result-bearing command dispatch. Production wiring routes this through
         * `ServerManager.sendCommandResult` / `ServerCommandRouter` so a router
         * refusal is observable. The default preserves compatibility with older
         * test doubles by delegating to [sendCommand].
         */
        fun dispatchCommand(serverId: String, command: String): Boolean {
            sendCommand(serverId, command)
            return true
        }

        /** Result-bearing restart dispatch. False means the restart was not accepted. */
        fun requestRestart(serverId: String): Boolean {
            restartServer(serverId)
            return true
        }

        /** Result-bearing backup dispatch. False means the backup failed or was not run. */
        suspend fun createBackupWithResult(serverId: String): Boolean {
            createBackup(serverId)
            return true
        }

        /**
         * Current live runtime session id. Used for operation ownership and for
         * ignoring stale session events. Null when no live runtime is owned.
         */
        fun getRuntimeSessionId(serverId: String): String? = null

        /**
         * Verified-live ONLINE predicate: status ONLINE AND process alive AND an
         * owned runtime session exists. Defaults to the status check for legacy
         * scheduler tests; production wiring overrides this with the snapshot check.
         */
        fun isRuntimeVerifiedOnline(serverId: String): Boolean =
            getServerStatus(serverId) == ServerStatus.ONLINE
    }

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Anvil `i.f` — engine construction time, fallback floor when startedAt is null. */
    private val engineStartedAt: Long = System.currentTimeMillis()

    /** Anvil `i.g` — volatile shutdown flag. */
    @Volatile private var shutdown = false

    /** Anvil `i.h` — busy: true while a step chain / restart wait is in flight. */
    @Volatile private var busy = false

    private var tickerJob: Job? = null
    private var chainJob: Job? = null
    private var tickerStartCount: Int = 0

    @Volatile private var activeChainServerId: String? = null
    @Volatile private var activeChainSessionId: String? = null
    @Volatile private var activeChainOperationId: String? = null

    init {
        // Process-recreation recovery: a fresh scheduler instance must start idle.
        // It never restores busy=true and never replays the interrupted operation.
        recoverInterruptedOperation()
    }

    internal fun recoverInterruptedOperation(): SchedulerOperationRecord? {
        val record = operationStore.read() ?: return null
        operationStore.clear()
        val message = "[Anvil] Previous scheduled ${record.action.ifBlank { "operation" }} was interrupted; " +
            "abandoned without replay."
        Log.w(TAG, "$message server=${record.serverId} task=${record.taskId} session=${record.sessionId}")
        safeLog(record.serverId, message)
        return record
    }

    private fun safeLog(serverId: String, message: String) {
        runCatching { callbacks.onLog(serverId, message) }
            .onFailure { Log.e(TAG, "Scheduler log callback failed", it) }
    }

    // ── Lifecycle (Anvil DashboardSocketService start/stop) ───────────────

    /** Anvil: first tick posted with no delay, then self-reposts every 15000 ms. */
    fun start() {
        if (tickerJob?.isActive == true) return
        shutdown = false
        tickerStartCount += 1
        tickerJob = scope.launch(dispatcher) {
            Log.d(TAG, "TaskScheduler ticker started")
            while (isActive && !shutdown) {
                try {
                    tick()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Anvil `LM1/h` catches, logs "tick failed", and still reposts.
                    Log.e(TAG, "tick failed", e)
                }
                delay(TICK_INTERVAL_MS)
            }
        }
    }

    /** Pause only the ticker; an in-flight chain keeps its ownership. */
    fun pauseTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    /** Resume the ticker after [pauseTicker] (idempotent). */
    fun resumeTicker() = start()

    internal fun isTickerRunning(): Boolean = tickerJob?.isActive == true
    internal fun tickerStartCount(): Int = tickerStartCount
    internal fun isBusy(): Boolean = busy
    internal fun activeOperation(): SchedulerOperationRecord? = operationStore.read()

    /**
     * Terminal/status lifecycle observation hook from the runtime owner.
     * Invalidates the active chain ONLY when the event belongs to the exact
     * server/session that owns the chain. A stale old-session event therefore
     * cannot cancel or detach newer session ownership.
     */
    fun onRuntimeStatus(serverId: String, sessionId: String?, status: ServerStatus) {
        if (status == ServerStatus.ONLINE) return
        if (activeChainServerId != serverId) return
        val activeSession = activeChainSessionId
        if (activeSession != null && sessionId != null && activeSession != sessionId) return
        Log.i(TAG, "Runtime session $sessionId for $serverId is no longer ONLINE ($status); invalidating chain")
        chainJob?.cancel()
    }

    fun stop() {
        shutdown = true
        pauseTicker()
        val operationId = activeChainOperationId
        chainJob?.cancel()
        chainJob = null
        busy = false
        activeChainServerId = null
        activeChainSessionId = null
        activeChainOperationId = null
        if (operationId != null) {
            operationStore.clear()
        }
    }

    // ── Tick body (Anvil `LM1/i.a(i)`) ────────────────────────────────────

    internal fun tick() {
        // 1. Busy gate (M1/i.smali:114-118) — at most one chain at a time.
        if (busy) return

        // 2. Server selection (121-194): first online server. Anvil also excludes
        //    sleeping/paused servers; MineHost has no such states.
        val server = selectServer() ?: return

        // 3. Load tasks (416-430).
        val tasks = ScheduledTask.fromJson(server.scheduledTasks)

        // 4. Stale-key GC (432-584) — runs before filtering, even for empty lists.
        garbageCollectStateKeys(server.id, tasks.map { it.id }.toSet())

        // 5. Filter enabled + valid (587-625); empty -> return (628-634).
        val validTasks = tasks.filter { it.enabled && isValid(it) }
        if (validTasks.isEmpty()) return

        // 6. now / floor (663-681).
        val now = System.currentTimeMillis()
        val floor = callbacks.getServerStartedAt(server.id) ?: engineStartedAt

        var playerCountFetched = false
        var playerCount: Int? = null

        for (task in validTasks) {
            val lastRun = prefs.getLong(stateKey(server.id, task.id), 0L)
            if (!isDue(task, now, lastRun, floor)) continue

            // Player count: fetched lazily once per tick on the FIRST DUE task
            // (837-846), regardless of onlyWithPlayers, then cached for the tick.
            if (!playerCountFetched) {
                playerCount = callbacks.getPlayerCount(server.id)
                playerCountFetched = true
            }

            // onlyWithPlayers deferral: unavailable tracking (null) is NOT a
            // fabricated zero and is NOT evidence that players are online, so both
            // null and an authoritative 0 defer the task. An authoritative > 0 runs.
            if (task.onlyWithPlayers && (playerCount == null || playerCount == 0)) {
                prefs.edit().putLong(stateKey(server.id, task.id), now).apply()
                continue
            }

            // lastRun written BEFORE the chain is built/dispatched (901-923).
            prefs.edit().putLong(stateKey(server.id, task.id), now).apply()

            // hasPlayers = (count ?: 1) > 0 (925-944) — null counts as players.
            val hasPlayers = (playerCount ?: 1) > 0

            val steps = buildSteps(task, server, hasPlayers)

            // Empty steps -> the tick RETURNS (1504-1512: goto_1a); lastRun was
            // already stamped, so the task does not re-fire.
            if (steps.isEmpty()) return

            // Console line + busy flag + dispatch, then the tick returns.
            callbacks.onLog(server.id, "[Anvil] Scheduled task: ${actionLabel(task)}")
            executeChain(server, task, steps)
            return
        }
    }

    // ── Server selection (Anvil `M1/i.smali:121-194`) ─────────────────────

    private fun selectServer(): ServerProfile? {
        return callbacks.getProfiles().firstOrNull { profile ->
            runCatching { callbacks.isRuntimeVerifiedOnline(profile.id) }.getOrDefault(false)
        }
    }

    // ── Due evaluation (Anvil sections 4-5 of the recovery doc) ───────────

    internal fun isDue(task: ScheduledTask, now: Long, lastRun: Long, floor: Long): Boolean {
        val everyMin = task.everyMinutes ?: 0
        val dailyAt = task.dailyAtMinutes

        return when {
            // everyMinutes > 0 takes priority over dailyAtMinutes (734-746).
            everyMin > 0 -> {
                val effectiveLastRun = maxOf(lastRun, floor) // Math.max at 748
                now - effectiveLastRun >= everyMin * 60_000L // 0xea60 = 60000
            }
            dailyAt != null -> {
                val cal = Calendar.getInstance(TimeZone.getDefault())
                cal.timeInMillis = now
                cal.set(Calendar.HOUR_OF_DAY, dailyAt / 60)
                cal.set(Calendar.MINUTE, dailyAt % 60)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val sched = cal.timeInMillis
                // 5-minute window; daily compares RAW lastRun, not max(lastRun, floor).
                now >= sched && now < sched + DAILY_WINDOW_MS && lastRun < sched
            }
            else -> false
        }
    }

    // ── Task validation (Anvil `ScheduledTask.isValid`, 1063-1192) ────────

    internal fun isValid(task: ScheduledTask): Boolean {
        val action = task.actionEnum ?: return false

        // caps.G membership has no MineHost equivalent; all 8 actions are supported.
        // Non-blank payload required for ANNOUNCE and COMMAND (action.b()).
        if (action in setOf(ScheduledAction.ANNOUNCE, ScheduledAction.COMMAND)) {
            if (task.payload.isNullOrBlank()) return false
        }
        if (action == ScheduledAction.SET_TIME && task.payload !in ScheduledTask.TIME_PRESETS) {
            return false
        }
        if (action == ScheduledAction.SET_WEATHER && task.payload !in ScheduledTask.WEATHER_PRESETS) {
            return false
        }

        // everyMin > 0 || 0 <= dailyAtMinutes < 1440
        val everyMin = task.everyMinutes ?: 0
        val dailyAt = task.dailyAtMinutes
        return everyMin > 0 || (dailyAt != null && dailyAt in 0 until 1440)
    }

    // ── Step building (Anvil section 7 dispatch table) ────────────────────

    internal fun buildSteps(
        task: ScheduledTask,
        server: ServerProfile,
        hasPlayers: Boolean,
    ): List<ScheduledStep> {
        val action = task.actionEnum ?: return emptyList()
        // payload trimmed; blank becomes "" (993-1016).
        val payload = task.payload?.trim() ?: ""
        // warnFlag = hasPlayers && task.warn (1018-1031).
        val warnFlag = hasPlayers && task.warn
        // warnMessage trimmed, blank -> null (1034-1059).
        val warnMessage = task.warnMessage?.trim()?.takeIf { it.isNotEmpty() }
        val legacy = callbacks.isLegacyTellraw(server.id)
        val serverName = server.name

        return when (action) {
            ScheduledAction.ANNOUNCE -> {
                if (payload.isEmpty()) return emptyList()
                listOf(ScheduledStep.command(0, TellrawBuilder.build(serverName, payload, legacy)))
            }

            ScheduledAction.SAVE -> {
                // caps.E gate (pswitch_6).
                if (!callbacks.supportsSaveAll(server.id)) return emptyList()
                listOf(ScheduledStep.command(0, "save-all"))
            }

            ScheduledAction.RESTART ->
                buildRestartSteps(server, warnFlag, warnMessage, legacy)

            ScheduledAction.SET_TIME -> {
                if (payload !in ScheduledTask.TIME_PRESETS) return emptyList()
                listOf(ScheduledStep.command(0, "time set $payload"))
            }

            ScheduledAction.SET_WEATHER -> {
                if (payload !in ScheduledTask.WEATHER_PRESETS) return emptyList()
                listOf(ScheduledStep.command(0, "weather $payload"))
            }

            ScheduledAction.CLEAR_ITEMS -> {
                if (warnFlag) {
                    // SMALI-verified: null/blank warnMessage keeps the default
                    // resource string 0x7f140a55 (M1/i.smali:1144-1156).
                    val message = warnMessage ?: DEFAULT_CLEAR_ITEMS_WARNING
                    listOf(
                        ScheduledStep.command(0, TellrawBuilder.build(serverName, message, legacy)),
                        ScheduledStep.command(CLEAR_ITEMS_WARN_DELAY_MS, "kill @e[type=item]"),
                    )
                } else {
                    listOf(ScheduledStep.command(0, "kill @e[type=item]"))
                }
            }

            ScheduledAction.COMMAND -> {
                if (payload.isEmpty()) return emptyList()
                // removePrefix("/") — at most ONE leading slash stripped (1113-1117).
                listOf(ScheduledStep.command(0, payload.removePrefix("/")))
            }

            ScheduledAction.BACKUP -> {
                // caps.F gate (pswitch_0).
                if (!callbacks.supportsBackup(server.id)) return emptyList()
                listOf(ScheduledStep.backup(0))
            }
        }
    }

    /**
     * Anvil RESTART builder (pswitch_5, `M1/i.smali:1254-1457`).
     *
     * With warnFlag: tellraw "60"/"30"/"10" at deltas 0/30000/20000 ms, then
     * save-all after 10000 ms (caps.E only), restart after a further 3000 ms —
     * 0 s → 30 s → 50 s → 60 s → 63 s. Without caps.E the restart fires at the
     * 60 s mark (delay 10000, no +3 s).
     * Without warnFlag: caps.E -> save-all at 0 + restart at 3000; else restart at 0.
     */
    private fun buildRestartSteps(
        server: ServerProfile,
        warnFlag: Boolean,
        warnMessage: String?,
        legacy: Boolean,
    ): List<ScheduledStep> {
        val supportsSaveAll = callbacks.supportsSaveAll(server.id)
        val serverName = server.name

        if (!warnFlag) {
            return buildList {
                if (supportsSaveAll) {
                    add(ScheduledStep.command(0, "save-all"))
                    add(ScheduledStep.restart(RESTART_AFTER_SAVE_DELAY_MS))
                } else {
                    add(ScheduledStep.restart(0))
                }
            }
        }

        val steps = mutableListOf<ScheduledStep>()
        val countdown = TellrawBuilder.COUNTDOWN_SECONDS // {60, 30, 10}

        var previousSeconds = countdown[0]
        var index = 0
        for (secs in countdown) {
            // Anvil: first step delay 0, then (prev - cur) * 1000 deltas.
            val delayMs = if (index == 0) 0L else (previousSeconds - secs) * 1000L
            val message = if (warnMessage != null) {
                // p7/t.a0 replace-ALL of every literal {seconds} occurrence.
                warnMessage.replace(ScheduledTask.SECONDS_TOKEN, secs.toString())
            } else {
                // R.string.scheduled_restart_warning = "Server restarts in %1$d seconds!"
                "Server restarts in $secs seconds!"
            }
            steps.add(ScheduledStep.command(delayMs, TellrawBuilder.build(serverName, message, legacy)))
            previousSeconds = secs
            index++
        }

        // Tail: previousSeconds == 10 here, so 10000 ms to the 60 s mark.
        if (supportsSaveAll) {
            steps.add(ScheduledStep.command(previousSeconds * 1000L, "save-all"))
            steps.add(ScheduledStep.restart(RESTART_AFTER_SAVE_DELAY_MS))
        } else {
            steps.add(ScheduledStep.restart(previousSeconds * 1000L))
        }
        return steps
    }

    /** Anvil `ScheduledTask.actionLabel` resource strings (default locale, verbatim). */
    private fun actionLabel(task: ScheduledTask): String = when (task.actionEnum) {
        ScheduledAction.ANNOUNCE -> "Send announcement"
        ScheduledAction.SAVE -> "Save world"
        ScheduledAction.RESTART -> "Restart server"
        ScheduledAction.SET_TIME -> "Set time"
        ScheduledAction.SET_WEATHER -> "Set weather"
        ScheduledAction.CLEAR_ITEMS -> "Clear dropped items"
        ScheduledAction.COMMAND -> "Run command"
        ScheduledAction.BACKUP -> "Back up to Google Drive"
        null -> task.action
    }

    // ── Chain execution (Anvil `LM1/i.d` dispatcher + `LM1/e` executor) ────

    private fun executeChain(server: ServerProfile, task: ScheduledTask, steps: List<ScheduledStep>) {
        if (steps.isEmpty()) return
        if (busy) return

        val now = System.currentTimeMillis()
        val sessionId = runCatching { callbacks.getRuntimeSessionId(server.id) }.getOrNull()
        val deadline = now + steps.sumOf { it.delayMs } + RESTART_WAITER_TIMEOUT_MS
        val operation = SchedulerOperationRecord(
            operationId = UUID.randomUUID().toString(),
            serverId = server.id,
            taskId = task.id,
            action = task.action,
            phase = PHASE_RUNNING,
            sessionId = sessionId,
            startedAt = now,
            deadlineAt = deadline,
        )
        if (!operationStore.save(operation)) {
            safeLog(server.id, "[Anvil] Cannot persist scheduled task operation; task skipped.")
            Log.e(TAG, "Failed to persist scheduler operation for ${server.id}/${task.id}")
            return
        }

        busy = true
        activeChainServerId = server.id
        activeChainSessionId = sessionId
        activeChainOperationId = operation.operationId

        chainJob = scope.launch(dispatcher) {
            try {
                for (step in steps) {
                    if (shutdown) break
                    if (step.delayMs > 0) delay(step.delayMs)
                    if (shutdown) break

                    // Re-check a verified live runtime before EVERY step (M1/e.smali:66-114).
                    val online = runCatching { callbacks.isRuntimeVerifiedOnline(server.id) }.getOrDefault(false)
                    if (!online) {
                        // Anvil logs this to logcat (Log.i), NOT the console sink.
                        Log.i(TAG, "Server ${server.id} no longer running, dropping the rest of the task")
                        safeLog(server.id, "[Anvil] Server is no longer running; remaining scheduled steps dropped.")
                        break
                    }

                    when {
                        step.restart -> {
                            val liveSession = runCatching { callbacks.getRuntimeSessionId(server.id) }.getOrNull()
                            val restartAt = System.currentTimeMillis()
                            val restartOperation = operation.copy(
                                phase = PHASE_RESTART_DISPATCHING,
                                sessionId = liveSession ?: operation.sessionId,
                                startedAt = restartAt,
                                deadlineAt = restartAt + RESTART_WAITER_TIMEOUT_MS,
                            )
                            if (!operationStore.save(restartOperation)) {
                                safeLog(server.id, "[Anvil] Cannot persist restart operation; restart aborted.")
                                break
                            }
                            safeLog(server.id, "[Anvil] Scheduled restart in progress...")
                            val accepted = runCatching { callbacks.requestRestart(server.id) }.getOrElse { error ->
                                Log.e(TAG, "Restart dispatch failed for ${server.id}", error)
                                false
                            }
                            if (!accepted) {
                                safeLog(server.id, "[Anvil] Scheduled restart could not be dispatched.")
                                break
                            }
                            awaitRestart(server.id)
                            break // restart steps never chain further (M1/e:117-188)
                        }
                        step.backup -> {
                            // Anvil launches the LiveBackup job and returns without
                            // chaining; its completion callback releases the busy
                            // gate. Our suspending backup is the release point.
                            val backedUp = runCatching { callbacks.createBackupWithResult(server.id) }.getOrElse { error ->
                                Log.e(TAG, "Scheduled backup failed for ${server.id}", error)
                                false
                            }
                            if (!backedUp) {
                                safeLog(server.id, "[Anvil] Scheduled backup failed.")
                            }
                            break
                        }
                        step.command != null -> {
                            val dispatched = runCatching { callbacks.dispatchCommand(server.id, step.command) }.getOrElse { error ->
                                Log.e(TAG, "Command dispatch failed for ${server.id}", error)
                                false
                            }
                            if (!dispatched) {
                                safeLog(server.id, "[Anvil] Scheduled command failed to dispatch: ${step.command}")
                                break
                            }
                            // command steps chain to the next step (M1/e:295-297)
                        }
                        // null command + no flags: Anvil just chains the next step.
                    }
                }
            } catch (e: CancellationException) {
                Log.i(TAG, "Scheduled chain cancelled for ${server.id}")
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chain execution failed for ${server.id}", e)
                safeLog(server.id, "[Anvil] Scheduled task failed: ${e.message ?: "unknown error"}")
            } finally {
                val ownedOperation = activeChainOperationId
                if (ownedOperation == operation.operationId) {
                    val persisted = operationStore.read()
                    if (persisted?.operationId == operation.operationId) {
                        operationStore.clear()
                    }
                    activeChainOperationId = null
                    activeChainServerId = null
                    activeChainSessionId = null
                }
                busy = false
            }
        }
    }

    /**
     * Anvil restart-waiter (`LM1/h` flag 0, `smali/M1/h.smali:76-322`).
     * Anvil waits for the server process to die (its "sleeping" state) and then
     * restarts it via the sleep controller. MineHost's restartServer performs the
     * whole cycle, so this only holds the busy gate until the server leaves ONLINE.
     * Exact constants: 1000 ms poll, 120000 ms timeout, exact timeout log message.
     * A session replacement or cancellation ends the wait immediately.
     */
    private suspend fun awaitRestart(serverId: String) {
        val initiatedAt = System.currentTimeMillis()
        val expectedSession = activeChainSessionId
        while (!shutdown) {
            delay(RESTART_WAITER_POLL_MS)
            if (shutdown) return
            val currentSession = runCatching { callbacks.getRuntimeSessionId(serverId) }.getOrNull()
            if (expectedSession != null && currentSession != null && currentSession != expectedSession) return
            val online = runCatching { callbacks.isRuntimeVerifiedOnline(serverId) }.getOrDefault(false)
            if (!online) return
            if (System.currentTimeMillis() - initiatedAt > RESTART_WAITER_TIMEOUT_MS) {
                Log.w(TAG, "Restart never reached the sleeping state, leaving the server as it is")
                return
            }
        }
    }

    // ── State persistence ─────────────────────────────────────────────────

    private fun stateKey(serverId: String, taskId: String): String = "$serverId:$taskId"

    /** Anvil `M1/i.smali:432-584` — delete SP keys for tasks that no longer exist. */
    internal fun garbageCollectStateKeys(serverId: String, currentTaskIds: Set<String>) {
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

    companion object {
        private const val TAG = "TaskScheduler"
        private const val PREFS_NAME = "scheduled_tasks_state"
        private const val PHASE_RUNNING = "RUNNING"
        private const val PHASE_RESTART_DISPATCHING = "RESTART_DISPATCHING"

        /** Anvil `0x3a98` = 15000 ms tick interval. */
        const val TICK_INTERVAL_MS = 15_000L

        /** Anvil `0x493e0` = 300000 ms daily window (5 minutes). */
        const val DAILY_WINDOW_MS = 300_000L

        /** Anvil `0x7530` = 30000 ms CLEAR_ITEMS warn delay. */
        const val CLEAR_ITEMS_WARN_DELAY_MS = 30_000L

        /** Anvil `0xbb8` = 3000 ms restart delay after save-all. */
        const val RESTART_AFTER_SAVE_DELAY_MS = 3_000L

        /** Anvil restart-waiter poll `0x3e8` = 1000 ms. */
        const val RESTART_WAITER_POLL_MS = 1_000L

        /** Anvil restart-waiter timeout `0x1d4c0` = 120000 ms. */
        const val RESTART_WAITER_TIMEOUT_MS = 120_000L

        /** Anvil `R.string.scheduled_clear_items_warning` (0x7f140a55), verbatim. */
        const val DEFAULT_CLEAR_ITEMS_WARNING = "Dropped items will be cleared in 30 seconds!"
    }
}
