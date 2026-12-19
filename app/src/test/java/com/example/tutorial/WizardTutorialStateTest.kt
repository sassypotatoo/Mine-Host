package com.example.tutorial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure state-machine tests for the guided tour. No Compose or Robolectric: these cover the
 * decisions the overlay renders, which is where the wiring bugs would actually live.
 */
class WizardTutorialStateTest {

    @Test fun scriptCoversEveryWizardStepInOrder() {
        val expected = listOf(
            "BASICS", "MOTD", "GAMEMODE", "EDITION", "VERSION", "ENGINE",
            "WORLD", "DATAPACKS", "PERFORMANCE", "NETWORK", "REVIEW"
        )
        assertEquals(expected, WizardTutorialScript.steps.map { it.stepId })
    }

    @Test fun scriptHasExactlyOneEntryPerWizardStep() {
        // Guards the drift that bites when a step is added to the wizard: the tour would silently
        // skip it and the wizard card would never be highlighted for it.
        val stepIds = com.example.ui.servercreation.WizardStep.entries.map { it.name }
        val scriptIds = WizardTutorialScript.steps.map { it.stepId }
        assertEquals(stepIds, scriptIds)
        assertEquals(stepIds.size, scriptIds.distinct().size)
        stepIds.forEach { id ->
            assertEquals(id, WizardTutorialScript.stepFor(id)?.stepId)
        }
        assertNull(WizardTutorialScript.stepFor("NOT_A_STEP"))
    }

    @Test fun everyStepHasNonBlankCopyAndAKnownAnchor() {
        WizardTutorialScript.steps.forEach { step ->
            assertTrue("blank title for ${step.stepId}", step.title.isNotBlank())
            assertTrue("blank message for ${step.stepId}", step.message.isNotBlank())
            assertTrue(
                "unknown anchor ${step.anchorKey} for ${step.stepId}",
                step.anchorKey == TutorialAnchor.WIZARD_CARD ||
                    step.anchorKey == TutorialAnchor.PRIMARY_ACTION,
            )
        }
    }

    @Test fun inactiveTourHasNoStepAndIsSafeToRender() {
        val state = resolveTourUiState(WizardTutorialScript.steps, "BASICS", active = false)
        assertFalse(state.hasStep)
        assertNull(state.step)
        assertEquals(0, state.totalSteps)
    }

    @Test fun resolvingYieldsTheMatchingStepAndPosition() {
        val state = resolveTourUiState(WizardTutorialScript.steps, "PERFORMANCE", active = true)
        assertTrue(state.hasStep)
        assertEquals("PERFORMANCE", state.step?.stepId)
        // DATAPACKS sits between WORLD and PERFORMANCE, so PERFORMANCE is index 8 of 11.
        assertEquals(8, state.stepIndex)
        assertEquals(11, state.totalSteps)
        assertFalse(state.isFirstStep)
        assertFalse(state.isLastStep)
    }

    @Test fun firstAndLastFlagsAreCorrect() {
        val first = resolveTourUiState(WizardTutorialScript.steps, "BASICS", active = true)
        assertTrue(first.isFirstStep)
        val last = resolveTourUiState(WizardTutorialScript.steps, "REVIEW", active = true)
        assertTrue(last.isLastStep)
    }

    @Test fun stepWithoutScriptEntryResolvesInactiveSoNothingRenders() {
        val script = listOf(WizardTutorialScript.steps.first())
        val state = resolveTourUiState(script, "PERFORMANCE", active = true)
        assertFalse(state.hasStep)
    }

    @Test fun nextAdvancesThroughTheScriptThenEndsIt() {
        val script = WizardTutorialScript.steps
        assertEquals("MOTD", nextTourStepId(script, "BASICS"))
        assertEquals("NETWORK", nextTourStepId(script, "PERFORMANCE"))
        assertNull(nextTourStepId(script, "REVIEW"))
    }

    @Test fun previousWalksBackwardsAndHasNoneBeforeTheFirst() {
        val script = WizardTutorialScript.steps
        assertEquals("NETWORK", previousTourStepId(script, "REVIEW"))
        assertNull(previousTourStepId(script, "BASICS"))
        assertNull(previousTourStepId(script, "NOT_A_STEP"))
    }

    @Test fun nextFromAnUnknownStepFallsBackToTheFirstEntry() {
        assertEquals("BASICS", nextTourStepId(WizardTutorialScript.steps, "NOT_A_STEP"))
    }

    @Test fun emptyScriptEndsImmediatelyRatherThanBlockingTheWizard() {
        assertNull(nextTourStepId(emptyList(), "BASICS"))
        assertNull(previousTourStepId(emptyList(), "BASICS"))
        assertFalse(resolveTourUiState(emptyList(), "BASICS", active = true).hasStep)
    }
}