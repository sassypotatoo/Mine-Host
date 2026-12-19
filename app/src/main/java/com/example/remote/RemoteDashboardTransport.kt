package com.example.remote

import kotlinx.coroutines.flow.Flow

/**
 * Client-side interface for remote dashboard and cloud-based server management.
 *
 * IMPLEMENTATION STATUS: DEFERRED.
 *
 * Anvil MC implements this end-to-end against a cloud relay:
 *   - `DashboardSocketService` (3260 smali lines) connects via socket.io to
 *     `wss://api.anvil-mc.com/device` and emits `console_output`, `server_info`,
 *     `server_status` events to the remote dashboard.
 *   - The remote dashboard can issue start/stop/console commands back to the device.
 *   - Anvil also falls back to a Supabase polling queue for device commands.
 *
 * MineHost does NOT yet have a remote dashboard backend, socket.io endpoint, or
 * device registration service. Until that infrastructure exists this interface is
 * deliberately unimplemented: [isConnected] is false and [connect]/[sendConsoleOutput]
 * return [RemoteDashboardResult.Unavailable]. No UI is allowed to show remote
 * management as working.
 *
 * The interface is prepared so that when a dashboard backend is provisioned, a
 * single implementation can be swapped in (e.g. via DI or a provider registry)
 * without touching the local server management code.
 */
sealed class RemoteDashboardResult {
    object Connected : RemoteDashboardResult()
    object AlreadyConnected : RemoteDashboardResult()
    data class Disconnected(val reason: String? = null) : RemoteDashboardResult()
    data class Sent(val event: String) : RemoteDashboardResult()
    object NotConfigured : RemoteDashboardResult()
    data class Unavailable(val reason: String) : RemoteDashboardResult()
    data class Failure(val message: String, val cause: Throwable? = null) : RemoteDashboardResult()
}

/**
 * Events the local server can publish to a remote dashboard (recovered from
 * Anvil's `DashboardSocketService` socket.io event names).
 */
enum class RemoteDashboardEvent {
    CONSOLE_OUTPUT,
    SERVER_INFO,
    SERVER_STATUS
}

/**
 * Contract for a remote dashboard transport (socket.io + Supabase polling in Anvil).
 *
 * All suspending methods are safe to call from any coroutine context. An
 * implementation MUST NOT simulate a connected dashboard or fabricate device IDs.
 */
interface RemoteDashboardTransport {

    /** Whether this transport is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the transport is unavailable, or null when configured. */
    val unavailableReason: String?

    /** Whether a remote dashboard session is currently connected. */
    val isConnected: Boolean

    /** A stream of inbound commands from the remote dashboard (start, stop, console). */
    fun commandStream(): Flow<RemoteDashboardCommand>

    /**
     * Connects to the remote dashboard backend and registers this device.
     * Returns [RemoteDashboardResult.Connected] on success.
     */
    suspend fun connect(deviceId: String): RemoteDashboardResult

    /** Disconnects from the remote dashboard. */
    suspend fun disconnect(): RemoteDashboardResult

    /**
     * Publishes a local server event to the remote dashboard.
     * Returns [RemoteDashboardResult.Sent] when the event is actually delivered.
     */
    suspend fun publish(event: RemoteDashboardEvent, payload: Map<String, String>): RemoteDashboardResult

    /** The cloud device id bound to this installation, or null when unregistered. */
    fun deviceId(): String?
}

/**
 * A command received from the remote dashboard.
 */
data class RemoteDashboardCommand(
    val type: RemoteDashboardCommandType,
    val serverId: String?,
    val payload: Map<String, String> = emptyMap()
)

enum class RemoteDashboardCommandType {
    START_SERVER,
    STOP_SERVER,
    EXECUTE_COMMAND,
    RESTART_SERVER
}

/**
 * Default in-memory implementation that is intentionally unavailable.
 *
 * Use this until a remote dashboard backend and device registration service are
 * provisioned. Every call returns [RemoteDashboardResult.Unavailable] with an
 * actionable reason, so callers and UI can surface an honest "remote management
 * not configured" state instead of pretending a dashboard is connected.
 */
object UnavailableRemoteDashboardTransport : RemoteDashboardTransport {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Remote dashboard and cloud server management are not configured. Provision a " +
        "socket.io / Supabase polling backend and device registration, then bind a " +
        "RemoteDashboardTransport implementation."

    override val isConnected: Boolean = false

    override fun commandStream(): Flow<RemoteDashboardCommand> =
        kotlinx.coroutines.flow.flowOf()

    override suspend fun connect(deviceId: String): RemoteDashboardResult =
        RemoteDashboardResult.Unavailable(unavailableReason)

    override suspend fun disconnect(): RemoteDashboardResult =
        RemoteDashboardResult.Disconnected("Never connected")

    override suspend fun publish(
        event: RemoteDashboardEvent,
        payload: Map<String, String>
    ): RemoteDashboardResult = RemoteDashboardResult.Unavailable(unavailableReason)

    override fun deviceId(): String? = null
}
