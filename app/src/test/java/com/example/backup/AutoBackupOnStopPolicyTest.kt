package com.example.backup

import com.example.server.ServerStatus
import com.example.server.engine.TerminationCause
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupOnStopPolicyTest {

    @Test
    fun requestedGracefulStopTriggersBackup() {
        assertTrue(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.ONLINE,
                ServerStatus.STOPPED,
                TerminationCause.USER_GRACEFUL_STOP,
                requestedStop = true,
            )
        )
        assertTrue(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.STOPPING,
                ServerStatus.STOPPED,
                TerminationCause.NORMAL_STOP,
                requestedStop = false,
            )
        )
    }

    @Test
    fun requestedStopWithoutCauseTriggersBackup() {
        assertTrue(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.STARTING,
                ServerStatus.STOPPED,
                TerminationCause.NONE,
                requestedStop = true,
            )
        )
    }

    @Test
    fun crashAndFailureExitsNeverTriggerBackup() {
        assertFalse(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.ONLINE,
                ServerStatus.CRASHED,
                TerminationCause.UNEXPECTED_EXIT,
                requestedStop = false,
            )
        )
        assertFalse(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.ONLINE,
                ServerStatus.FAILED,
                TerminationCause.RUNTIME_FAILURE_STOP,
                requestedStop = false,
            )
        )
        assertFalse(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.STARTING,
                ServerStatus.STOPPED,
                TerminationCause.STARTUP_FAILURE_STOP,
                requestedStop = true,
            )
        )
        assertFalse(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.ONLINE,
                ServerStatus.STOPPED,
                TerminationCause.UNEXPECTED_EXIT,
                requestedStop = true,
            )
        )
    }

    @Test
    fun nonActiveOrNonStoppedTransitionsDoNotTriggerBackup() {
        assertFalse(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.STOPPED,
                ServerStatus.STOPPED,
                TerminationCause.USER_GRACEFUL_STOP,
                requestedStop = true,
            )
        )
        assertFalse(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.ONLINE,
                ServerStatus.STOPPING,
                TerminationCause.USER_GRACEFUL_STOP,
                requestedStop = true,
            )
        )
        assertFalse(
            AutoBackupOnStopPolicy.shouldBackup(
                ServerStatus.ONLINE,
                ServerStatus.STOPPED,
                TerminationCause.NONE,
                requestedStop = false,
            )
        )
    }
}
