package com.example.backup

import java.io.File

/**
 * F48 / Anvil A-004 trigger taxonomy.
 *
 * `MANUAL` and `PRE_RESTORE` bypass automatic change-dedupe and never move the
 * automatic change marker. `STOP`, `SLEEP` and `SCHEDULE` are automatic and
 * participate in dedupe/retention.
 */
enum class BackupTrigger {
    MANUAL,
    STOP,
    SLEEP,
    SCHEDULE,
    PRE_RESTORE;

    val isAutomatic: Boolean
        get() = this != MANUAL && this != PRE_RESTORE

    companion object {
        fun fromReason(reason: String): BackupTrigger = when (reason.trim().lowercase()) {
            "schedule", "scheduled", "scheduled-backup" -> SCHEDULE
            "stop", "auto-backup-on-stop" -> STOP
            "sleep", "auto-backup-on-sleep" -> SLEEP
            "pre-restore", "before-restore", "before-legacy-restore" -> PRE_RESTORE
            else -> MANUAL
        }
    }
}

/**
 * Pure, Android-free F48 backup safeguards matching Anvil A-004:
 * - automatic backups are skipped when no backup-relevant file changed since
 *   the last successful automatic backup for the same backup UID;
 * - every snapshot requires the estimated payload plus 200 MiB of free space.
 *
 * Marker files live inside `backups/` (which MineHost excludes from snapshots),
 * keyed by the server's `backupUid` or its stable server UUID when unset.
 */
object BackupSafeguards {
    /** Anvil constant `0xc800000` = 209,715,200 bytes (~200 MiB). */
    const val HEADROOM_BYTES = 209_715_200L

    data class Headroom(
        val canProceed: Boolean,
        val requiredBytes: Long,
    )

    fun headroom(snapshotBytes: Long, availableBytes: Long): Headroom {
        val payload = snapshotBytes.coerceAtLeast(0L)
        val required = payload + HEADROOM_BYTES
        return Headroom(canProceed = availableBytes >= required, requiredBytes = required)
    }

    fun shouldSkipAutomatic(
        trigger: BackupTrigger,
        latestChangeMs: Long,
        storedMarkerMs: Long,
    ): Boolean = trigger.isAutomatic &&
        storedMarkerMs > 0L &&
        latestChangeMs <= storedMarkerMs

    fun latestChangeMs(serverRoot: File, files: List<File>): Long {
        var latest = serverRoot.lastModified()
        for (file in files) {
            val modified = file.lastModified()
            if (modified > latest) latest = modified
        }
        return latest
    }

    fun markerFile(backupsDir: File, backupUid: String): File {
        val safe = backupUid.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(80)
            .ifBlank { "default" }
        return File(backupsDir, ".last_change_$safe")
    }

    fun readMarker(backupsDir: File, backupUid: String): Long =
        runCatching { markerFile(backupsDir, backupUid).readText().trim().toLong() }
            .getOrDefault(0L)

    fun writeMarker(backupsDir: File, backupUid: String, latestChangeMs: Long) {
        backupsDir.mkdirs()
        markerFile(backupsDir, backupUid).writeText(latestChangeMs.toString())
    }

    fun effectiveBackupUid(serverUuid: String, backupUid: String?): String =
        backupUid?.takeIf { it.isNotBlank() } ?: serverUuid
}
