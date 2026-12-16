package com.example.tutorial

/**
 * The tour's state, derived per current wizard step. Pure, so the whole flow is testable without
 * Compose or Robolectric; the overlay in [TutorialSpotlightOverlay] is a rendering of [WizardTourUiState].
 *
 * The tour is *step-following*, like Anvil's: it rides the wizard's own step index rather than
 * owning navigation. Advancing the tour advances the wizard, and stepping back past the first
 * script entry ends it.
 */
data class WizardTourUiState(
    val active: Boolean = false,
    val step: TutorialStep? = null,
    val stepIndex: Int = 0,
    val totalSteps: Int = 0,
) {
    val hasStep: Boolean get() = active && step != null
    val isFirstStep: Boolean get() = stepIndex <= 0
    val isLastStep: Boolean get() = totalSteps == 0 || stepIndex >= totalSteps - 1
}

/**
 * Resolves the tour card for [currentStepId] from [script], and reports it only when [active].
 * A step with no script entry yields an inactive state, which the caller should treat as "skip
 * this step silently" rather than showing an empty card.
 */
fun resolveTourUiState(
    script: List<TutorialStep>,
    currentStepId: String?,
    active: Boolean,
): WizardTourUiState {
    if (!active || script.isEmpty()) return WizardTourUiState()
    val index = script.indexOfFirst { it.stepId == currentStepId }
    if (index < 0) return WizardTourUiState()
    return WizardTourUiState(
        active = true,
        step = script[index],
        stepIndex = index,
        totalSteps = script.size,
    )
}

/** Which step the tour should move to when Next is pressed, given [currentStepId]. */
fun nextTourStepId(script: List<TutorialStep>, currentStepId: String?): String? {
    if (script.isEmpty()) return null
    val index = script.indexOfFirst { it.stepId == currentStepId }
    if (index < 0) return script.first().stepId
    return script.getOrNull(index + 1)?.stepId
}

/** Which step the tour should move to when Back is pressed, or null when already first. */
fun previousTourStepId(script: List<TutorialStep>, currentStepId: String?): String? {
    if (script.isEmpty()) return null
    val index = script.indexOfFirst { it.stepId == currentStepId }
    return when {
        index > 0 -> script[index - 1].stepId
        else -> null
    }
}