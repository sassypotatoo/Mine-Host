package com.example.backup.cloud

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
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

/**
 * Cloud sync state enumeration.
 */
enum class CloudSyncState {
    DISCONNECTED, CONNECTING, CONNECTED, ERROR, SYNCING, STOPPING
}

/**
 * Progress callback interface for file transfers.
 */
interface CloudTransferProgress {
    fun onProgress(bytesTransferred: Long, totalBytes: Long)
    fun onComplete()
    fun onError(error: Exception)
}

/**
 * Cloud sync manager for handling backup/restore operations with Google Drive.
 * Ported from Anvil MC's cloud integration.
 */
class CloudSyncManager(
    private val backupProvider: CloudBackupProvider
) {
    val isConfigured: Boolean get() = backupProvider.isConfigured
    val unavailableReason: String? get() = backupProvider.unavailableReason

    private val _syncState = mutableStateOf(CloudSyncState.DISCONNECTED)
    val syncState: State<CloudSyncState> = _syncState

    /**
     * Uploads a backup archive to the cloud.
     */
    suspend fun uploadBackup(
        serverId: String,
        archive: File,
        progressCallback: CloudTransferProgress? = null
    ): CloudBackupResult {
        if (!backupProvider.isConfigured) {
            return CloudBackupResult.Unavailable(backupProvider.unavailableReason ?: "Provider not configured")
        }

        _syncState.value = CloudSyncState.SYNCING
        try {
            val result = backupProvider.upload(serverId, archive)
            _syncState.value = if (result is CloudBackupResult.Uploaded) {
                CloudSyncState.CONNECTED
            } else {
                CloudSyncState.ERROR
            }
            return result
        } catch (e: Exception) {
            _syncState.value = CloudSyncState.ERROR
            return CloudBackupResult.Failure("Upload failed: ${e.message}", e)
        }
    }

    /**
     * Downloads a backup from the cloud.
     */
    suspend fun downloadBackup(
        serverId: String,
        backupId: String,
        destination: File,
        progressCallback: CloudTransferProgress? = null
    ): CloudBackupResult {
        if (!backupProvider.isConfigured) {
            return CloudBackupResult.Unavailable(backupProvider.unavailableReason ?: "Provider not configured")
        }

        _syncState.value = CloudSyncState.SYNCING
        try {
            val result = backupProvider.download(serverId, backupId, destination)
            _syncState.value = if (result is CloudBackupResult.Restored) {
                CloudSyncState.CONNECTED
            } else {
                CloudSyncState.ERROR
            }
            return result
        } catch (e: Exception) {
            _syncState.value = CloudSyncState.ERROR
            return CloudBackupResult.Failure("Download failed: ${e.message}", e)
        }
    }

    /**
     * Lists available backups in the cloud.
     */
    suspend fun listBackups(serverId: String): CloudBackupResult {
        if (!backupProvider.isConfigured) {
            return CloudBackupResult.Unavailable(backupProvider.unavailableReason ?: "Provider not configured")
        }

        return backupProvider.list(serverId)
    }

    /**
     * Deletes a backup from the cloud.
     */
    suspend fun deleteBackup(serverId: String, backupId: String): CloudBackupResult {
        if (!backupProvider.isConfigured) {
            return CloudBackupResult.Unavailable(backupProvider.unavailableReason ?: "Provider not configured")
        }

        return backupProvider.delete(serverId, backupId)
    }

    /**
     * Binds a backup UID to a server.
     */
    fun bindBackup(serverId: String, backupUid: String) {
        backupProvider.bindBackupUid(serverId, backupUid)
    }

    /**
     * Gets the backup UID for a server.
     */
    fun getBackupUid(serverId: String): String? = backupProvider.backupUidFor(serverId)

    /**
     * Initiates connection to the cloud service.
     */
    fun connect() {
        if (_syncState.value == CloudSyncState.CONNECTED) {
            return
        }
        _syncState.value = CloudSyncState.CONNECTING
    }

    /**
     * Stops the sync process.
     */
    fun stop() {
        when (_syncState.value) {
            CloudSyncState.SYNCING, CloudSyncState.CONNECTING -> {
                _syncState.value = CloudSyncState.STOPPING
            }
            else -> {}
        }
    }

    /**
     * Resets the sync state to disconnected.
     */
    fun reset() {
        _syncState.value = CloudSyncState.DISCONNECTED
    }
}
