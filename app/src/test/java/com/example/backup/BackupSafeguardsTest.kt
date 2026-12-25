package com.example.backup

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSafeguardsTest {

    @Test
    fun mapsAnvilTriggerNamesAndReasons() {
        assertEquals(BackupTrigger.MANUAL, BackupTrigger.fromReason("manual"))
        assertEquals(BackupTrigger.STOP, BackupTrigger.fromReason("auto-backup-on-stop"))
        assertEquals(BackupTrigger.SLEEP, BackupTrigger.fromReason("sleep"))
        assertEquals(BackupTrigger.SCHEDULE, BackupTrigger.fromReason("scheduled-backup"))
        assertEquals(BackupTrigger.PRE_RESTORE, BackupTrigger.fromReason("before-restore"))
        assertEquals(BackupTrigger.PRE_RESTORE, BackupTrigger.fromReason("before-legacy-restore"))
        assertEquals(BackupTrigger.MANUAL, BackupTrigger.fromReason("before-plugin-toggle"))
    }

    @Test
    fun onlyStopSleepAndScheduleAreAutomatic() {
        assertFalse(BackupTrigger.MANUAL.isAutomatic)
        assertFalse(BackupTrigger.PRE_RESTORE.isAutomatic)
        assertTrue(BackupTrigger.STOP.isAutomatic)
        assertTrue(BackupTrigger.SLEEP.isAutomatic)
        assertTrue(BackupTrigger.SCHEDULE.isAutomatic)
    }

    @Test
    fun unchangedAutomaticBackupsAreSkippedOnlyAfterAStoredMarker() {
        assertFalse(BackupSafeguards.shouldSkipAutomatic(BackupTrigger.SCHEDULE, 100L, 0L))
        assertTrue(BackupSafeguards.shouldSkipAutomatic(BackupTrigger.SCHEDULE, 100L, 100L))
        assertTrue(BackupSafeguards.shouldSkipAutomatic(BackupTrigger.STOP, 50L, 100L))
        assertTrue(BackupSafeguards.shouldSkipAutomatic(BackupTrigger.SLEEP, 100L, 100L))
        assertFalse(BackupSafeguards.shouldSkipAutomatic(BackupTrigger.SCHEDULE, 101L, 100L))
        assertFalse(BackupSafeguards.shouldSkipAutomatic(BackupTrigger.MANUAL, 50L, 100L))
        assertFalse(BackupSafeguards.shouldSkipAutomatic(BackupTrigger.PRE_RESTORE, 50L, 100L))
    }

    @Test
    fun headroomRequiresPayloadPlusAnvil200MiB() {
        val exactlyEnough = BackupSafeguards.headroom(1_000L, 1_000L + BackupSafeguards.HEADROOM_BYTES)
        assertTrue(exactlyEnough.canProceed)
        assertEquals(1_000L + 209_715_200L, exactlyEnough.requiredBytes)

        val oneByteShort = BackupSafeguards.headroom(1_000L, 1_000L + BackupSafeguards.HEADROOM_BYTES - 1L)
        assertFalse(oneByteShort.canProceed)
        assertEquals(1_000L + 209_715_200L, oneByteShort.requiredBytes)

        val negativePayload = BackupSafeguards.headroom(-50L, BackupSafeguards.HEADROOM_BYTES)
        assertTrue(negativePayload.canProceed)
        assertEquals(BackupSafeguards.HEADROOM_BYTES, negativePayload.requiredBytes)
    }

    @Test
    fun latestChangeUsesRootAndRelevantFiles() {
        val root = File(System.getProperty("java.io.tmpdir"), "minehost-change-${System.nanoTime()}")
        root.mkdirs()
        try {
            val file = File(root, "level.dat")
            file.writeText("level")
            root.setLastModified(1_000L)
            file.setLastModified(2_000L)
            assertEquals(2_000L, BackupSafeguards.latestChangeMs(root, listOf(file)))

            root.setLastModified(3_000L)
            assertEquals(3_000L, BackupSafeguards.latestChangeMs(root, listOf(file)))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun markerRoundTripsAndSanitizesUidPathCharacters() {
        val dir = File(System.getProperty("java.io.tmpdir"), "minehost-marker-${System.nanoTime()}")
        dir.mkdirs()
        try {
            assertEquals(0L, BackupSafeguards.readMarker(dir, "../uid/unsafe"))
            BackupSafeguards.writeMarker(dir, "../uid/unsafe", 123_456L)
            assertEquals(123_456L, BackupSafeguards.readMarker(dir, "../uid/unsafe"))
            assertEquals(0L, BackupSafeguards.readMarker(dir, "another-uid"))

            val marker = BackupSafeguards.markerFile(dir, "../uid/unsafe")
            assertEquals(dir.canonicalFile, marker.parentFile.canonicalFile)
            assertTrue(marker.name.startsWith(".last_change_"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun effectiveBackupUidFallsBackToServerUuid() {
        assertEquals("server-id", BackupSafeguards.effectiveBackupUid("server-id", null))
        assertEquals("server-id", BackupSafeguards.effectiveBackupUid("server-id", "  "))
        assertEquals("backup-uid", BackupSafeguards.effectiveBackupUid("server-id", "backup-uid"))
    }
}
