package com.example.tutorial

import com.example.ui.servercreation.QuickSetupPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickSetupTutorialStateTest {

    @Test
    fun scriptCoversEveryQuickSetupPageInOrder() {
        assertEquals(
            listOf("NAME", "EDITION", "SOFTWARE", "VERSION", "RAM", "SETTINGS", "ADDONS", "CONNECT", "SUMMARY"),
            QuickSetupTutorialScript.steps.map { it.stepId },
        )
        assertEquals(
            QuickSetupPage.entries.map { it.name },
            QuickSetupTutorialScript.steps.map { it.stepId },
        )
    }

    @Test
    fun everyQuickSetupStepHasCopyAndThePageAnchor() {
        QuickSetupTutorialScript.steps.forEach { step ->
            assertTrue("blank title for ${step.stepId}", step.title.isNotBlank())
            assertTrue("blank message for ${step.stepId}", step.message.isNotBlank())
            assertEquals(TutorialAnchor.QUICK_SETUP_PAGE, step.anchorKey)
        }
        assertNull(QuickSetupTutorialScript.stepFor("NOT_A_PAGE"))
    }

    @Test
    fun resolvingQuickSetupStepReportsPosition() {
        val state = resolveTourUiState(
            script = QuickSetupTutorialScript.steps,
            currentStepId = "ADDONS",
            active = true,
        )
        assertTrue(state.hasStep)
        assertEquals("ADDONS", state.step?.stepId)
        assertEquals(6, state.stepIndex)
        assertEquals(9, state.totalSteps)
        assertFalse(state.isFirstStep)
        assertFalse(state.isLastStep)
    }

    @Test
    fun firstAndLastQuickSetupFlagsAreCorrect() {
        val first = resolveTourUiState(QuickSetupTutorialScript.steps, "NAME", active = true)
        assertTrue(first.isFirstStep)
        val last = resolveTourUiState(QuickSetupTutorialScript.steps, "SUMMARY", active = true)
        assertTrue(last.isLastStep)
    }

    @Test
    fun nextAndBackWalkTheQuickSetupScript() {
        val script = QuickSetupTutorialScript.steps
        assertEquals("EDITION", nextTourStepId(script, "NAME"))
        assertEquals("SUMMARY", nextTourStepId(script, "CONNECT"))
        assertNull(nextTourStepId(script, "SUMMARY"))
        assertEquals("CONNECT", previousTourStepId(script, "SUMMARY"))
        assertNull(previousTourStepId(script, "NAME"))
    }
}
