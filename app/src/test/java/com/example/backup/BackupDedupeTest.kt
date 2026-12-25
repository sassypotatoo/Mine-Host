package com.example.backup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupDedupeTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun automaticBackupSkipsUnchangedAndRunsAfterFileChange() {
        val root = temporaryFolder.newFolder("server-auto")
        File(root, "worlds/world").mkdirs()
        val level = File(root, "worlds/world/level.dat")
        level.writeText("level")
        val manager = BackupManagerV2(root)

        val first = manager.createWithResult(metadata("server-auto"), "scheduled-backup")
        assertTrue(first.result.message, first.result.success)
        assertFalse(first.skipped)
        assertNotNull(first.archive)

        val second = manager.createWithResult(metadata("server-auto"), "scheduled-backup")
        assertTrue(second.result.message, second.result.success)
        assertTrue(second.skipped)
        assertNull(second.archive)

        val marker = BackupSafeguards.readMarker(File(root, "backups"), "server-auto")
        level.writeText("changed")
        level.setLastModified(marker + 5_000L)

        val changed = manager.createWithResult(metadata("server-auto"), "scheduled-backup")
        assertTrue(changed.result.message, changed.result.success)
        assertFalse(changed.skipped)
        assertNotNull(changed.archive)
    }

    @Test
    fun manualAndPreRestoreBypassDedupeWithoutMovingAutomaticMarker() {
        val root = temporaryFolder.newFolder("server-bypass")
        File(root, "worlds/world").mkdirs()
        File(root, "worlds/world/level.dat").writeText("level")
        val manager = BackupManagerV2(root)

        val automatic = manager.createWithResult(metadata("server-bypass"), "scheduled-backup")
        assertTrue(automatic.result.success)
        assertFalse(automatic.skipped)
        val markerAfterAutomatic = BackupSafeguards.readMarker(File(root, "backups"), "server-bypass")
        assertTrue(markerAfterAutomatic > 0L)

        val manual = manager.createWithResult(metadata("server-bypass"), "manual")
        assertTrue(manual.result.message, manual.result.success)
        assertFalse(manual.skipped)
        assertNotNull(manual.archive)
        // Manual backups are not "skipped" and leave marker unchanged.
        assertEquals(markerAfterAutomatic, BackupSafeguards.readMarker(File(root, "backups"), "server-bypass"))

        val preRestore = manager.createWithResult(metadata("server-bypass"), "before-restore")
        assertTrue(preRestore.result.message, preRestore.result.success)
        assertFalse(preRestore.skipped)
        assertNotNull(preRestore.archive)
        assertEquals(markerAfterAutomatic, BackupSafeguards.readMarker(File(root, "backups"), "server-bypass"))

        val stillUnchanged = manager.createWithResult(metadata("server-bypass"), "scheduled-backup")
        assertTrue(stillUnchanged.result.success)
        assertTrue(stillUnchanged.skipped)
    }

    @Test
    fun insufficientHeadroomFailsWithoutLeavingPartialFiles() {
        val root = temporaryFolder.newFolder("server-nospace")
        File(root, "worlds/world").mkdirs()
        File(root, "worlds/world/level.dat").writeText("0123456789")
        val backups = File(root, "backups")

        val creation = BackupManagerV2(root) { 0L }.createWithResult(metadata("server-nospace"), "manual")

        assertFalse(creation.result.success)
        assertTrue(creation.result.message.contains("free space"))
        assertTrue(creation.result.message.contains((10L + BackupSafeguards.HEADROOM_BYTES).toString()))
        assertFalse(backups.listFiles().orEmpty().any { it.name.endsWith(".part") })
    }

    @Test
    fun backupUidNamespacesAutomaticDedupe() {
        val root = temporaryFolder.newFolder("server-uid")
        File(root, "worlds/world").mkdirs()
        File(root, "worlds/world/level.dat").writeText("level")
        val manager = BackupManagerV2(root)

        val firstUid = manager.createWithResult(metadata("server-uid", "uid-a"), "scheduled-backup")
        assertTrue(firstUid.result.success)
        assertFalse(firstUid.skipped)

        val repeatUid = manager.createWithResult(metadata("server-uid", "uid-a"), "scheduled-backup")
        assertTrue(repeatUid.skipped)

        val otherUid = manager.createWithResult(metadata("server-uid", "uid-b"), "scheduled-backup")
        assertTrue(otherUid.result.success)
        assertFalse(otherUid.skipped)
        assertNotNull(otherUid.archive)
    }

    private fun metadata(uuid: String, backupUid: String? = null) = BackupManagerV2.Metadata(
        serverUuid = uuid,
        engineId = "powernukkitx",
        engineVersionId = "test-version",
        javaVersion = 21,
        levelName = "world",
        backupUid = backupUid,
    )
}
