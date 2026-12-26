package com.example.backup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupWorkerRetryPolicyTest {

    @Test
    fun retriesFirstThreeAttemptsOnly() {
        assertTrue(BackupWorkerRetryPolicy.shouldRetry(0))
        assertTrue(BackupWorkerRetryPolicy.shouldRetry(1))
        assertTrue(BackupWorkerRetryPolicy.shouldRetry(2))
    }

    @Test
    fun stopsRetryingAtCap() {
        assertFalse(BackupWorkerRetryPolicy.shouldRetry(3))
        assertFalse(BackupWorkerRetryPolicy.shouldRetry(4))
    }
}
