package com.example.backup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRetentionTest {

    private fun tempServer(): File {
        val root = File(System.getProperty("java.io.tmpdir"), "minehost-retention-${System.nanoTime()}")
        File(root, "backups").mkdirs()
        return root
    }

    private fun backup(root: File, name: String, modified: Long): File {
        val file = File(File(root, "backups"), name)
        file.writeText("archive")
        file.setLastModified(modified)
        File(file.parentFile, "$name.sha256").writeText("checksum")
        File(file.parentFile, "$name.meta.json").writeText("{\"driveName\":\"$name\"}")
        return file
    }

    @Test
    fun effectiveKeepFallsBackToAnvilDefault() {
        assertEquals(5, BackupRetention.effectiveKeep(null))
        assertEquals(5, BackupRetention.effectiveKeep(0))
        assertEquals(5, BackupRetention.effectiveKeep(-3))
        assertEquals(2, BackupRetention.effectiveKeep(2))
    }

    @Test
    fun identifiesOnlyAutomaticBackupNames() {
        assertTrue(BackupRetention.isAutomaticBackup("minehost-v2-1700000000000-scheduled-backup.zip"))
        assertTrue(BackupRetention.isAutomaticBackup("minehost-v2-1700000000000-auto-backup-on-stop.zip"))
        assertFalse(BackupRetention.isAutomaticBackup("minehost-v2-1700000000000-manual.zip"))
        assertFalse(BackupRetention.isAutomaticBackup("minehost-v2-1700000000000-before-plugin-toggle.zip"))
        assertFalse(BackupRetention.isAutomaticBackup("minehost-v2-1700000000000-scheduled-backup.zip.part"))
    }

    @Test
    fun prunesOldestAutomaticBackupsAndPreservesManualAndSidecars() {
        val root = tempServer()
        val manualOld = backup(root, "minehost-v2-1000-manual.zip", 1_000)
        val auto1 = backup(root, "minehost-v2-2000-scheduled-backup.zip", 2_000)
        val auto2 = backup(root, "minehost-v2-3000-auto-backup-on-stop.zip", 3_000)
        val auto3 = backup(root, "minehost-v2-4000-scheduled-backup.zip", 4_000)

        val result = BackupRetention.pruneAutomaticBackups(root, 2)

        assertTrue(result.success)
        assertFalse(auto1.exists())
        assertFalse(File(auto1.parentFile, "${auto1.name}.sha256").exists())
        assertFalse(File(auto1.parentFile, "${auto1.name}.meta.json").exists())
        assertTrue(auto2.exists())
        assertTrue(File(auto2.parentFile, "${auto2.name}.meta.json").exists())
        assertTrue(auto3.exists())
        assertTrue(manualOld.exists())
        assertTrue(File(manualOld.parentFile, "${manualOld.name}.meta.json").exists())
    }

    @Test
    fun pruneIsNoOpWhenAtOrBelowLimit() {
        val root = tempServer()
        val auto = backup(root, "minehost-v2-2000-scheduled-backup.zip", 2_000)

        val result = BackupRetention.pruneAutomaticBackups(root, 5)

        assertTrue(result.success)
        assertTrue(auto.exists())
    }
}
