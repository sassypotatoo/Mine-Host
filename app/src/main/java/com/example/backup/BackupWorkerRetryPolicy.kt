package com.example.backup

/**
 * F48 / Anvil `BackupSnapshotWorker`: a failed snapshot attempt is retried only while
 * `runAttemptCount < 3` (at most three attempts total), matching the worker's
 * `runAttemptCount < 3` retry branch.
 *
 * MineHost's `ScheduledBackupWorker` is a periodic WorkManager job rather than Anvil's
 * one-shot snapshot worker. Returning `Result.failure()` from a periodic worker stops the
 * periodic schedule permanently, so once the attempt cap is reached the worker stops
 * retrying this cycle with `Result.success()`; the next scheduled period will run again
 * normally.
 */
object BackupWorkerRetryPolicy {
    const val MAX_ATTEMPTS = 3

    fun shouldRetry(runAttemptCount: Int): Boolean = runAttemptCount < MAX_ATTEMPTS
}
