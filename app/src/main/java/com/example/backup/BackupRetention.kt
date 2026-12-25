package com.example.backup

import com.example.data.OperationResult
import java.io.File

/**
 * F43 / Anvil A-117 retention for automatic backups.
 *
 * Anvil keeps the newest `autoBackupKeep` cloud backups (default 5 when unset or non-positive)
 * and prunes older copies after a successful backup. MineHost applies the same count to local
 * automatic backups (`auto-backup-on-stop` and `scheduled-backup`) while never touching manual
 * or transactional safety backups.
 */
object BackupRetention {
    const val DEFAULT_KEEP = 5

    private val automaticName = Regex("^minehost-v2-\\d+-(?:scheduled-backup|auto-backup-on-stop)\\.zip$")

    fun effectiveKeep(configured: Int?): Int =
        configured?.takeIf { it > 0 } ?: DEFAULT_KEEP

    fun isAutomaticBackup(fileName: String): Boolean = automaticName.matches(fileName)

    fun pruneAutomaticBackups(serverRoot: File, keep: Int): OperationResult {
        val effective = effectiveKeep(keep.takeIf { it > 0 })
        val dir = File(serverRoot, "backups")
        if (!dir.isDirectory) return OperationResult(true, "No backups to prune")

        val automatic = dir.listFiles()
            .orEmpty()
            .filter { it.isFile && isAutomaticBackup(it.name) }
            .sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })

        val stale = automatic.drop(effective)
        if (stale.isEmpty()) return OperationResult(true, "No automatic backups needed pruning")

        var removed = 0
        stale.forEach { archive ->
            if (archive.delete()) {
                removed += 1
                File(dir, "${archive.name}.sha256").delete()
                BackupMetadataSupport.sidecarFile(archive).delete()
            }
        }
        val failed = stale.size - removed
        return OperationResult(
            success = failed == 0,
            message = if (failed == 0) {
                "Pruned $removed automatic backup(s); kept $effective"
            } else {
                "Pruned $removed automatic backup(s); $failed could not be removed"
            },
        )
    }
}
