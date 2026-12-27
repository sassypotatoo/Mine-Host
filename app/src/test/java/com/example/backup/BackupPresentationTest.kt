package com.example.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupPresentationTest {
    @Test
    fun triggerLabelsUseRecoveredStrings() {
        assertEquals("World only", BackupPresentation.triggerLabel(null))
        assertEquals("Manual", BackupPresentation.triggerLabel(BackupTrigger.MANUAL))
        assertEquals("When stopped", BackupPresentation.triggerLabel(BackupTrigger.STOP))
        assertEquals("When asleep", BackupPresentation.triggerLabel(BackupTrigger.SLEEP))
        assertEquals("Scheduled", BackupPresentation.triggerLabel(BackupTrigger.SCHEDULE))
        assertEquals("Before a restore", BackupPresentation.triggerLabel(BackupTrigger.PRE_RESTORE))
    }

    @Test
    fun subtitleJoinsDateTriggerAndSizeWithRecoveredSeparator() {
        assertEquals(
            "Dec 27, 2026, 3:00 AM · Manual · 1.5 MB",
            BackupPresentation.subtitle("Dec 27, 2026, 3:00 AM", BackupTrigger.MANUAL, "1.5 MB"),
        )
        assertEquals(
            "Dec 27, 2026 · Scheduled · 1.21.4 · 2 MB",
            BackupPresentation.subtitle("Dec 27, 2026", BackupTrigger.SCHEDULE, "2 MB", "1.21.4"),
        )
        assertEquals(
            "Manual · 12 KB",
            BackupPresentation.subtitle("", BackupTrigger.MANUAL, "12 KB"),
        )
    }
}
