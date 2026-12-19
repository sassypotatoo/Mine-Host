package com.example.backup.cloud

import com.example.backup.BackupManagerV2
import java.io.File

/**
 * Client-side interface for cloud backup upload and restore.
 *
 * IMPLEMENTATION STATUS: DEFERRED.
 *
 * Anvil MC implements this end-to-end against Google Drive:
 *   - `BackupUploadWorker` uploads a `.zip + .meta.json + .session` backup to Drive
 *     using a hard-coded Drive client (E1.j) and `drive_backup` SharedPreferences.
 *   - `RestoreWorker` downloads a backup from Drive, stages it in
 *     `filesDir/backup_staging`, performs a **safety backup before restore**, then
 *     swaps roots via `BackupManagerV2`-style transaction journal.
 *   - Upload target is Google Drive (SharedPreferences "drive_backup"/connected bool).
 *   - Auto/scheduled backups and retention/pruning do NOT exist in Anvil —
 *     MineHost already provides those locally via [SchedulePolicy] +
 *     [com.example.server.updates.ScheduledBackupWorker].
 *
 * MineHost does NOT yet have Google OAuth credentials, a Drive API client, or any
 * cloud account provisioning. Until that infrastructure exists this interface is
 * deliberately unimplemented: every method returns a [CloudBackupResult.Unavailable]
 * describing why, and no UI is allowed to show cloud backup as working.
 *
 * The interface is prepared so that when Drive OAuth/API are provisioned, a single
 * implementation can be swapped in (e.g. via DI or a provider registry) without
 * touching the UI or local backup code.
 */
sealed class CloudBackupResult {
    data class Uploaded(val backupId: String, val archive: File) : CloudBackupResult()
    data class Restored(val archive: File) : CloudBackupResult()
    data class Deleted(val fileName: String) : CloudBackupResult()
    object AlreadyInProgress : CloudBackupResult()
    data class Unavailable(val reason: String) : CloudBackupResult()
    data class Failure(val message: String, val cause: Throwable? = null) : CloudBackupResult()
}

/**
 * Contract for a cloud backup provider (Drive in Anvil).
 *
 * All suspending methods are safe to call from any coroutine context. An
 * implementation MUST NOT perform fake uploads/restores, fabricate backup IDs, or
 * report success without actually transferring data to and from the cloud service.
 */
interface CloudBackupProvider {

    /** Whether this provider is configured and ready to operate. */
    val isConfigured: Boolean

    /** A human-readable reason why the provider is unavailable, or null when configured. */
    val unavailableReason: String?

    /**
     * Uploads [archive] for [serverId] to the cloud service.
     * Returns the cloud backup id and the local archive on success.
     */
    suspend fun upload(serverId: String, archive: File): CloudBackupResult

    /**
     * Downloads the cloud backup identified by [backupId] to [destination],
     * performing any provider-specific safety checks before restoring.
     */
    suspend fun download(serverId: String, backupId: String, destination: File): CloudBackupResult

    /**
     * Lists available cloud backups for [serverId], most recent first.
     */
    suspend fun list(serverId: String): CloudBackupResult

    /** Deletes the cloud backup [backupId] for [serverId]. */
    suspend fun delete(serverId: String, backupId: String): CloudBackupResult

    /** The cloud backup identity currently bound to [serverId] (Anvil: `backupUid`). */
    fun backupUidFor(serverId: String): String?

    /** Binds a cloud backup identity to [serverId] (Anvil: `backupUid`). */
    fun bindBackupUid(serverId: String, backupUid: String)
}

/**
 * Default in-memory implementation that is intentionally unavailable.
 *
 * Use this until Google Drive OAuth/API credentials are provisioned. Every call
 * returns [CloudBackupResult.Unavailable] with an actionable reason, so callers
 * and UI can surface an honest "cloud backup not configured" state instead of
 * pretending backups succeed.
 */
object UnavailableCloudBackupProvider : CloudBackupProvider {
    override val isConfigured: Boolean = false
    override val unavailableReason: String =
        "Google Drive backup is not configured. Provision Drive OAuth credentials and the " +
        "Drive API client, then bind a CloudBackupProvider implementation."

    override suspend fun upload(serverId: String, archive: File): CloudBackupResult =
        CloudBackupResult.Unavailable(unavailableReason)

    override suspend fun download(serverId: String, backupId: String, destination: File): CloudBackupResult =
        CloudBackupResult.Unavailable(unavailableReason)

    override suspend fun list(serverId: String): CloudBackupResult =
        CloudBackupResult.Unavailable(unavailableReason)

    override suspend fun delete(serverId: String, backupId: String): CloudBackupResult =
        CloudBackupResult.Unavailable(unavailableReason)

    override fun backupUidFor(serverId: String): String? = null

    override fun bindBackupUid(serverId: String, backupUid: String) {
        // No-op: no cloud backend to persist the binding to.
    }
}
