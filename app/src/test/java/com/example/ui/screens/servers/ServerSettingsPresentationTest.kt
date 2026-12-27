package com.example.ui.screens.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerSettingsPresentationTest {
    @Test
    fun calloutHiddenWhenOnlineMode() {
        assertNull(ServerSettingsPresentation.offlineRiskCallout(onlineMode = true, whitelistEnabled = false))
        assertNull(ServerSettingsPresentation.offlineRiskCallout(onlineMode = true, whitelistEnabled = true))
    }

    @Test
    fun offlineWithoutWhitelistShowsWarningAndAction() {
        val state = ServerSettingsPresentation.offlineRiskCallout(onlineMode = false, whitelistEnabled = false)
        assertEquals(OfflineRiskCalloutState(warning = true, showWhitelistAction = true), state)
    }

    @Test
    fun offlineWithWhitelistShowsProtectedInfoWithoutAction() {
        val state = ServerSettingsPresentation.offlineRiskCallout(onlineMode = false, whitelistEnabled = true)
        assertEquals(OfflineRiskCalloutState(warning = false, showWhitelistAction = false), state)
    }

    @Test
    fun choicesMatchLegacySettingsValues() {
        assertEquals(listOf("survival", "creative", "adventure"), ServerSettingsPresentation.gameModeChoices())
        assertEquals(listOf("peaceful", "easy", "normal", "hard"), ServerSettingsPresentation.difficultyChoices())
        assertEquals("Survival", ServerSettingsPresentation.capitalize("survival"))
    }

    @Test
    fun memorySnapsTo64MbWithinBounds() {
        assertEquals(384, ServerSettingsPresentation.snapMemoryMb(100f))
        assertEquals(576, ServerSettingsPresentation.snapMemoryMb(600f))
        assertEquals(1024, ServerSettingsPresentation.snapMemoryMb(1040f))
        assertEquals(4096, ServerSettingsPresentation.snapMemoryMb(9000f))
    }

    @Test
    fun pregenRadiusSnapsTo100BlocksWithinBounds() {
        assertEquals(100, ServerSettingsPresentation.snapPregenRadius(10f))
        assertEquals(500, ServerSettingsPresentation.snapPregenRadius(560f))
        assertEquals(5000, ServerSettingsPresentation.snapPregenRadius(9999f))
    }

    @Test
    fun backupKeepIsClamped() {
        assertEquals(1, ServerSettingsPresentation.autoBackupKeep(0f))
        assertEquals(20, ServerSettingsPresentation.autoBackupKeep(99f))
        assertEquals(7, ServerSettingsPresentation.autoBackupKeep(7.9f))
    }

    @Test
    fun idleTimeoutToggleKeepsExistingValueOrUsesDefault() {
        assertFalse(ServerSettingsPresentation.idleTimeoutEnabled(0))
        assertTrue(ServerSettingsPresentation.idleTimeoutEnabled(30))
        assertEquals(0, ServerSettingsPresentation.idleTimeoutAfterToggle(false, 45))
        assertEquals(45, ServerSettingsPresentation.idleTimeoutAfterToggle(true, 45))
        assertEquals(30, ServerSettingsPresentation.idleTimeoutAfterToggle(true, 0))
    }

    @Test
    fun canSaveRequiresEditPermissionAndName() {
        assertTrue(ServerSettingsPresentation.canSave(true, false, "Smoke"))
        assertFalse(ServerSettingsPresentation.canSave(false, false, "Smoke"))
        assertFalse(ServerSettingsPresentation.canSave(true, true, "Smoke"))
        assertFalse(ServerSettingsPresentation.canSave(true, false, "   "))
    }

    @Test
    fun memoryLabelFormatsMegabytes() {
        assertEquals("600 MB", ServerSettingsPresentation.memoryLabel(600))
    }
}
