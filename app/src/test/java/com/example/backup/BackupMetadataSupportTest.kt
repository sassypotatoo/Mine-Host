package com.example.backup

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupMetadataSupportTest {

    @Test
    fun displayNameMatchesAnvilServerAndCustomNameSanitization() {
        val timestamp = 1_700_000_000_000L
        val time = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date(timestamp))

        assertEquals(
            "My Server_${time} (TestName).zip",
            BackupMetadataSupport.displayName("My Server!?", " Test:Name? ", timestamp),
        )
        assertEquals(
            "server_${time}.zip",
            BackupMetadataSupport.displayName("***", " // ", timestamp),
        )
        assertEquals(
            "Server_${time} (Backup).zip",
            BackupMetadataSupport.displayName("Server", "  Backup  ", timestamp),
        )
    }

    @Test
    fun manifestCustomNameTrimsWithoutRewritingRawText() {
        assertEquals("Test/Name", BackupMetadataSupport.manifestCustomName("  Test/Name  "))
        assertNull(BackupMetadataSupport.manifestCustomName("   "))
        assertNull(BackupMetadataSupport.manifestCustomName(null))
        assertEquals("TestName", BackupMetadataSupport.sanitizeCustomName(" Test/Name "))
    }

    @Test
    fun malformedSidecarIsIgnored() {
        val dir = File(System.getProperty("java.io.tmpdir"), "minehost-sidecar-${System.nanoTime()}").apply { mkdirs() }
        val archive = File(dir, "backup.zip").apply { writeText("zip") }
        File(dir, "${archive.name}.meta.json").writeText("{not-json")

        assertNull(BackupMetadataSupport.readSidecar(archive))
    }
}
