package com.example.server.setup

import com.example.data.StartServerResult
import com.example.server.ServerStatus
import java.util.concurrent.CopyOnWriteArrayList

internal class FakeSetupController : ServerSetupController {
    var status: ServerStatus = ServerStatus.STOPPED
    var startResult: StartServerResult = StartServerResult.Started
    var onStart: (FakeSetupController) -> Unit = { it.status = ServerStatus.ONLINE }
    var onStop: (FakeSetupController) -> Unit = { it.status = ServerStatus.STOPPED }
    var onCommand: (String) -> Boolean = { true }

    val started = mutableListOf<String>()
    val stopped = mutableListOf<String>()
    val commands = mutableListOf<String>()
    val emitted = mutableListOf<String>()

    private val listeners = CopyOnWriteArrayList<(String, String, String) -> Unit>()

    override suspend fun startServer(serverId: String, memoryMb: Int): StartServerResult {
        started += serverId
        status = ServerStatus.STARTING
        val result = startResult
        if (result is StartServerResult.Started) {
            onStart(this)
        } else {
            status = ServerStatus.STOPPED
        }
        return result
    }

    override fun stopServer(serverId: String) {
        stopped += serverId
        onStop(this)
    }

    override fun getStatus(serverId: String): ServerStatus = status

    override fun sendCommand(serverId: String, command: String): Boolean {
        commands += command
        return onCommand(command)
    }

    override fun addLogListener(listener: (String, String, String) -> Unit) {
        listeners += listener
    }

    override fun removeLogListener(listener: (String, String, String) -> Unit) {
        listeners -= listener
    }

    override fun emitConsoleLine(serverId: String, line: String) {
        emitted += line
    }

    fun emitLog(line: String, serverId: String = "server") {
        listeners.forEach { it(serverId, "session", line) }
    }
}
