package com.example.backup

import com.example.data.LocalServerDataService
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupMetadataLifecycleTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun createWritesAnvilCompatibleSidecarAndManifestCustomName() {
        val root = serverRoot("server-meta")
        val manager = BackupManagerV2(root)

        val creation = manager.createWithResult(
            metadata("server-meta", serverName = "My Server"),
            "manual",
            customName = "  My:Backup  ",
        )

        assertTrue(creation.result.message, creation.result.success)
        val archive = requireNotNull(creation.archive)
        assertTrue(archive.name.matches(Regex("minehost-v2-\\d+-manual\\.zip")))
        val verification = manager.verify(archive, "server-meta")
        assertTrue(verification.message, verification.valid)
        val manifest = requireNotNull(verification.manifest)
        val timestamp = manifest.getLong("createdAt")
        assertEquals("My:Backup", manifest.getString("customName"))

        val sidecarFile = File(archive.parentFile, "${archive.name}.meta.json")
        assertTrue(sidecarFile.isFile)
        val sidecarJson = JSONObject(sidecarFile.readText())
        assertEquals("server-meta", sidecarJson.getString("serverId"))
        assertEquals("server-meta", sidecarJson.getString("uid"))
        assertEquals("MANUAL", sidecarJson.getString("trigger"))
        assertEquals(
            BackupMetadataSupport.displayName("My Server", "My:Backup", timestamp),
            sidecarJson.getString("driveName"),
        )
        val sidecar = requireNotNull(BackupMetadataSupport.readSidecar(archive))
        assertEquals(BackupTrigger.MANUAL, sidecar.trigger)
        assertEquals(sidecarJson.getString("driveName"), sidecar.driveName)
    }

    @Test
    fun automaticSidecarUsesEffectiveUidAndTriggerWithoutCustomName() {
        val root = serverRoot("server-auto-meta")
        val manager = BackupManagerV2(root)

        val creation = manager.createWithResult(
            metadata("server-auto-meta", backupUid = "uid-123", serverName = "Night Server"),
            "scheduled-backup",
        )

        assertTrue(creation.result.message, creation.result.success)
        val archive = requireNotNull(creation.archive)
        val manifest = requireNotNull(manager.verify(archive, "server-auto-meta").manifest)
        assertTrue(manifest.isNull("customName"))
        val sidecar = requireNotNull(BackupMetadataSupport.readSidecar(archive))
        assertEquals("server-auto-meta", sidecar.serverId)
        assertEquals("uid-123", sidecar.uid)
        assertEquals(BackupTrigger.SCHEDULE, sidecar.trigger)
        assertTrue(sidecar.driveName.startsWith("Night Server_"))
        assertTrue(sidecar.driveName.endsWith(".zip"))
        assertFalse(sidecar.driveName.contains("("))
    }

    @Test
    fun serviceListBackupsUsesSidecarDisplayNameAndFallsBackToFileName() {
        val root = serverRoot("server-list-meta")
        File(root, "server.properties").writeText("motd=Service Server\n")
        val service = LocalServerDataService(rootProvider = { root })

        val creation = service.createBackup("manual", "Custom:Name")
        assertTrue(creation.message, creation.success)
        val listed = service.listBackups()
        assertEquals(1, listed.size)
        assertTrue(listed.single().fileName.matches(Regex("minehost-v2-\\d+-manual\\.zip")))
        assertTrue(listed.single().displayName.startsWith("Service Server_"))
        assertTrue(listed.single().displayName.endsWith(" (CustomName).zip"))

        val legacyArchive = File(File(root, "backups"), "legacy.zip").apply { writeText("legacy") }
        assertTrue(legacyArchive.isFile)
        val legacy = service.listBackups().firstOrNull { it.fileName == "legacy.zip" }
        assertNotNull(legacy)
        assertEquals("legacy.zip", legacy?.displayName)
    }

    @Test
    fun deleteRemovesArchiveChecksumAndSidecar() {
        val root = serverRoot("server-delete-meta")
        val manager = BackupManagerV2(root)
        val first = requireNotNull(manager.createWithResult(metadata("server-delete-meta"), "manual").archive)
        val second = requireNotNull(manager.createWithResult(metadata("server-delete-meta"), "manual").archive)
        val firstSidecar = BackupMetadataSupport.sidecarFile(first)
        val secondSidecar = BackupMetadataSupport.sidecarFile(second)
        val firstChecksum = File(first.parentFile, "${first.name}.sha256")
        assertTrue(firstSidecar.isFile)
        assertTrue(firstChecksum.isFile)

        val result = manager.delete(first.name)

        assertTrue(result.message, result.success)
        assertFalse(first.exists())
        assertFalse(firstChecksum.exists())
        assertFalse(firstSidecar.exists())
        assertTrue(second.exists())
        assertTrue(secondSidecar.exists())
    }

    @Test
    fun stagingStaysIsolatedAndLeavesNoPartialFiles() {
        val root = serverRoot("server-staging")
        val manager = BackupManagerV2(root)
        val created = manager.createWithResult(metadata("server-staging"), "manual")
        assertTrue(created.result.message, created.result.success)
        val backups = File(root, "backups")
        assertTrue(File(backups, ".staging").isDirectory)
        assertTrue(backups.walkTopDown().none { it.isFile && it.name.contains(".part") })

        val failedRoot = serverRoot("server-staging-fail")
        val failed = BackupManagerV2(failedRoot) { 0L }
            .createWithResult(metadata("server-staging-fail"), "manual")
        assertFalse(failed.result.success)
        assertTrue(File(failedRoot, "backups").walkTopDown().none { it.isFile && it.name.contains(".part") })
    }

    @Test
    fun concurrentOperationReturnsBusyAndNestedRestoreSucceeds() {
        val root = serverRoot("server-lock")
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val blocking = BackupManagerV2(root) {
            entered.countDown()
            release.await(5, TimeUnit.SECONDS)
            root.usableSpace
        }
        val executor = Executors.newSingleThreadExecutor()
        val future = executor.submit<BackupManagerV2.Creation> {
            blocking.createWithResult(metadata("server-lock"), "manual")
        }
        try {
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            val busyCreate = BackupManagerV2(root).createWithResult(metadata("server-lock"), "manual")
            assertFalse(busyCreate.result.success)
            assertTrue(busyCreate.result.message.contains("in progress"))
            val busyRestore = BackupManagerV2(root).restore(File(root, "missing.zip"), metadata("server-lock"))
            assertFalse(busyRestore.success)
            assertTrue(busyRestore.message.contains("in progress"))

            release.countDown()
            val done = future.get(5, TimeUnit.SECONDS)
            assertTrue(done.result.message, done.result.success)

            val restoreRoot = serverRoot("server-nested-lock")
            val level = File(restoreRoot, "worlds/world/level.dat")
            val manager = BackupManagerV2(restoreRoot)
            val archive = requireNotNull(manager.createWithResult(metadata("server-nested-lock"), "manual").archive)
            level.writeText("changed")

            val restored = manager.restore(archive, metadata("server-nested-lock"))

            assertTrue(restored.message, restored.success)
            assertEquals("level", level.readText())
            val recoverySidecar = File(restoreRoot, "backups").listFiles().orEmpty()
                .single { it.name.endsWith("-before-restore.zip") }
            assertTrue(BackupMetadataSupport.sidecarFile(recoverySidecar).isFile)
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
    }

    private fun serverRoot(name: String): File {
        val root = temporaryFolder.newFolder(name)
        File(root, "worlds/world").mkdirs()
        File(root, "worlds/world/level.dat").writeText("level")
        File(root, "server.properties").writeText("level-name=world\n")
        return root
    }

    private fun metadata(
        uuid: String,
        backupUid: String? = null,
        serverName: String = "Test Server",
    ) = BackupManagerV2.Metadata(
        serverUuid = uuid,
        engineId = "powernukkitx",
        engineVersionId = "test-version",
        javaVersion = 21,
        levelName = "world",
        backupUid = backupUid,
        serverName = serverName,
    )
}
