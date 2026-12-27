package com.example.backup

import com.example.data.LocalServerDataService
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupRenameTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun renameMovesArchiveChecksumAndSidecarAndUpdatesDisplayName() {
        val root = serverRoot("server-rename")
        val manager = BackupManagerV2(root)
        val archive = requireNotNull(
            manager.createWithResult(metadata("server-rename", serverName = "My Server"), "manual").archive,
        )
        val oldChecksum = File(archive.parentFile, "${archive.name}.sha256")
        val oldSidecar = BackupMetadataSupport.sidecarFile(archive)
        assertTrue(oldChecksum.isFile)
        assertTrue(oldSidecar.isFile)

        val result = manager.rename(archive.name, "  Before Upgrade.zip  ")

        assertTrue(result.message, result.success)
        val renamed = File(archive.parentFile, "Before Upgrade.zip")
        assertTrue(renamed.isFile)
        assertFalse(archive.exists())
        assertFalse(oldChecksum.exists())
        assertFalse(oldSidecar.exists())
        val newChecksum = File(renamed.parentFile, "Before Upgrade.zip.sha256")
        val newSidecar = BackupMetadataSupport.sidecarFile(renamed)
        assertTrue(newChecksum.isFile)
        assertTrue(newSidecar.isFile)
        assertTrue(newChecksum.readText().trim().endsWith("  Before Upgrade.zip"))
        assertEquals("Before Upgrade.zip", BackupMetadataSupport.readSidecar(renamed)?.driveName)
        assertTrue(manager.verify(renamed, "server-rename").valid)

        val listed = LocalServerDataService(rootProvider = { root }).listBackups().single()
        assertEquals("Before Upgrade.zip", listed.fileName)
        assertEquals("Before Upgrade.zip", listed.displayName)
        assertEquals(BackupTrigger.MANUAL, listed.trigger)
    }

    @Test
    fun renameRejectsBlankDuplicateAndMissingTarget() {
        val root = serverRoot("server-rename-guard")
        val manager = BackupManagerV2(root)
        val first = requireNotNull(manager.createWithResult(metadata("server-rename-guard"), "manual").archive)
        val second = requireNotNull(manager.createWithResult(metadata("server-rename-guard"), "manual").archive)

        assertFalse(manager.rename(first.name, "   ").success)
        assertFalse(manager.rename(first.name, "..").success)
        assertFalse(manager.rename(first.name, second.name).success)
        assertFalse(manager.rename("missing.zip", "Anything").success)
        assertTrue(first.isFile)
        assertTrue(second.isFile)
    }

    private fun serverRoot(name: String): File {
        val root = temporaryFolder.newFolder(name)
        File(root, "worlds/world").mkdirs()
        File(root, "worlds/world/level.dat").writeText("level")
        File(root, "server.properties").writeText("level-name=world\n")
        return root
    }

    private fun metadata(uuid: String, serverName: String = "Test Server") = BackupManagerV2.Metadata(
        serverUuid = uuid,
        engineId = "powernukkitx",
        engineVersionId = "test-version",
        javaVersion = 21,
        levelName = "world",
        serverName = serverName,
    )
}
