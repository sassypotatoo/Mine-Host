package com.example.ui.onboarding

import com.example.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingPresentationTest {

    @Test
    fun pagerHasThreeRecoveredPages() {
        assertEquals(3, OnboardingPresentation.PAGE_COUNT)
        assertEquals(0, OnboardingPresentation.PAGE_WELCOME)
        assertEquals(1, OnboardingPresentation.PAGE_FEATURES)
        assertEquals(2, OnboardingPresentation.PAGE_ACCOUNT)
    }

    @Test
    fun nextAndBackClampAtTheEnds() {
        assertEquals(1, OnboardingPresentation.nextPage(0))
        assertEquals(2, OnboardingPresentation.nextPage(1))
        assertEquals(2, OnboardingPresentation.nextPage(2))
        assertEquals(0, OnboardingPresentation.previousPage(0))
        assertEquals(0, OnboardingPresentation.previousPage(1))
        assertEquals(1, OnboardingPresentation.previousPage(2))
    }

    @Test
    fun progressMatchesRecoveredStepFractions() {
        assertEquals(1f / 3f, OnboardingPresentation.progressFraction(0), 0.0001f)
        assertEquals(2f / 3f, OnboardingPresentation.progressFraction(1), 0.0001f)
        assertEquals(1f, OnboardingPresentation.progressFraction(2), 0.0001f)
        assertEquals(1f, OnboardingPresentation.progressFraction(99), 0.0001f)
    }

    @Test
    fun controlsFollowRecoveredVisibilityAndLabels() {
        assertFalse(OnboardingPresentation.backVisible(0))
        assertTrue(OnboardingPresentation.backVisible(1))
        assertTrue(OnboardingPresentation.backVisible(2))

        assertTrue(OnboardingPresentation.nextButtonVisible(0))
        assertTrue(OnboardingPresentation.nextButtonVisible(1))
        assertFalse(OnboardingPresentation.nextButtonVisible(2))

        assertEquals(R.string.onboarding_get_started, OnboardingPresentation.nextButtonLabelRes(0))
        assertEquals(R.string.action_next, OnboardingPresentation.nextButtonLabelRes(1))
        assertEquals(R.string.action_next, OnboardingPresentation.nextButtonLabelRes(2))

        assertEquals(1, OnboardingPresentation.stepNumber(0))
        assertEquals(2, OnboardingPresentation.stepNumber(1))
        assertEquals(3, OnboardingPresentation.stepNumber(2))
        assertTrue(OnboardingPresentation.isLastPage(2))
        assertFalse(OnboardingPresentation.isLastPage(1))
    }
}
