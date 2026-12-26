package com.example.backup

import com.example.server.ServerStatus
import com.example.server.engine.TerminationCause

/**
 * F42 / A-116: decides whether an automatic backup-on-stop should run for a
 * server transition. Only requested/graceful stops create a stop backup;
 * crash and failure exits never do.
 */
object AutoBackupOnStopPolicy {

    private val ACTIVE_STATUSES = setOf(
        ServerStatus.ONLINE,
        ServerStatus.STARTING,
        ServerStatus.PREPARING,
        ServerStatus.STOPPING,
        ServerStatus.WORLD_PROVISIONALLY_LOADED,
    )

    private val GRACEFUL_STOP_CAUSES = setOf(
        TerminationCause.USER_GRACEFUL_STOP,
        TerminationCause.USER_SIGTERM,
        TerminationCause.USER_FORCE_KILL,
        TerminationCause.NORMAL_STOP,
    )

    fun shouldBackup(
        previous: ServerStatus,
        newStatus: ServerStatus,
        terminationCause: TerminationCause,
        requestedStop: Boolean,
    ): Boolean {
        if (previous !in ACTIVE_STATUSES) return false
        if (newStatus != ServerStatus.STOPPED) return false
        if (terminationCause in GRACEFUL_STOP_CAUSES) return true
        // A requested stop whose engine never reported a cause (for example an
        // engine that stops before the process session is created) still counts.
        return requestedStop && terminationCause == TerminationCause.NONE
    }
}
