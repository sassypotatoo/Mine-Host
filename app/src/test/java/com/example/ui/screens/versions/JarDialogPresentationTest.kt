package com.example.ui.screens.versions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarDialogPresentationTest {
    @Test
    fun customJarInfoUsesRecoveredCopyAndNoticeOrder() {
        assertEquals("Custom server JAR", JarDialogPresentation.CUSTOM_JAR_TITLE)
        assertEquals(
            "Custom JAR lets you run your own server build instead of an automatically verified MineHost engine. Here's what to know before you continue.",
            JarDialogPresentation.CUSTOM_JAR_SUBTITLE,
        )
        val notices = JarDialogPresentation.customJarNotices
        assertEquals(3, notices.size)
        assertEquals("HIGHER RAM USAGE", notices[0].title)
        assertTrue(notices[0].warning)
        assertEquals("MANUAL VERIFICATION", notices[1].title)
        assertFalse(notices[1].warning)
        assertEquals("PLUGINS & MODS", notices[2].title)
        assertFalse(notices[2].warning)
        assertTrue(notices[0].body.contains("significantly more RAM"))
        assertTrue(notices[1].body.contains("publisher SHA-256"))
        assertTrue(notices[2].body.contains("built-in file manager"))
    }

    @Test
    fun changeJarWarningUsesRecoveredCopyAndNoticeOrder() {
        assertEquals("Change server JAR?", JarDialogPresentation.CHANGE_JAR_TITLE)
        assertEquals("Select new JAR", JarDialogPresentation.CHANGE_JAR_CONFIRM)
        assertEquals("Cancel", JarDialogPresentation.CHANGE_JAR_CANCEL)
        val notices = JarDialogPresentation.changeJarNotices
        assertEquals(2, notices.size)
        assertEquals("RECOMMENDED USE", notices[0].title)
        assertFalse(notices[0].warning)
        assertEquals("RISK OF INCOMPATIBILITY", notices[1].title)
        assertTrue(notices[1].warning)
        assertTrue(notices[1].body.contains("Paper to a modded Fabric server"))
    }

    @Test
    fun updateDialogTitleAndLabelsMatchRecoveredCopy() {
        assertEquals("Update to PaperMC 1.21.4?", JarDialogPresentation.updateTitle("PaperMC 1.21.4"))
        assertEquals("BEFORE YOU UPDATE", JarDialogPresentation.UPDATE_RISK_LABEL)
        assertEquals("MAKE A BACKUP FIRST", JarDialogPresentation.UPDATE_BACKUP_LABEL)
        assertEquals("Update server", JarDialogPresentation.UPDATE_CONFIRM)
        assertEquals("Cancel", JarDialogPresentation.UPDATE_CANCEL)
        assertEquals(
            "The new engine build will be installed now while the server is stopped.",
            JarDialogPresentation.UPDATE_SUBTITLE,
        )
        assertEquals("Installed add-ons", JarDialogPresentation.UPDATE_ADDONS_LABEL)
    }

    @Test
    fun updateRiskBodyMatchesRecoveredSoftwareBranches() {
        assertEquals(JarDialogPresentation.UPDATE_RISK_PAPER, JarDialogPresentation.updateRiskBody("java_paper"))
        assertEquals(JarDialogPresentation.UPDATE_RISK_MODS, JarDialogPresentation.updateRiskBody("java_fabric"))
        assertEquals(JarDialogPresentation.UPDATE_RISK_MODS, JarDialogPresentation.updateRiskBody("java_forge"))
        assertEquals(JarDialogPresentation.UPDATE_RISK_MODS, JarDialogPresentation.updateRiskBody("java_neoforge"))
        assertEquals(JarDialogPresentation.UPDATE_RISK_VANILLA, JarDialogPresentation.updateRiskBody("java_vanilla"))
        assertEquals(JarDialogPresentation.UPDATE_RISK_VANILLA, JarDialogPresentation.updateRiskBody("bedrock_power_nukkit_x"))
        assertEquals(JarDialogPresentation.UPDATE_RISK_VANILLA, JarDialogPresentation.updateRiskBody(null))
        assertTrue(JarDialogPresentation.updateRiskBody("java_paper").contains("plugins"))
        assertTrue(JarDialogPresentation.updateRiskBody("java_fabric").contains("mods"))
        assertTrue(JarDialogPresentation.updateRiskBody("java_vanilla").contains("corrupt your world"))
    }
}
