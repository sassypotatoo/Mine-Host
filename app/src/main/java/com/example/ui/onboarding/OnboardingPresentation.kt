package com.example.ui.onboarding

import com.example.R

/**
 * Pure page/progress rules recovered from Anvil's `OnboardingFragment`:
 * three pages (welcome, console/features, account), progress fill = (index + 1) / 3,
 * "Get started" on the first page, "Next" on the middle page, no bottom button on the last page
 * (its own auth controls replace it), and a back arrow only after the first page.
 */
object OnboardingPresentation {
    const val PAGE_COUNT = 3
    const val PAGE_WELCOME = 0
    const val PAGE_FEATURES = 1
    const val PAGE_ACCOUNT = 2

    fun nextPage(page: Int): Int = (page + 1).coerceAtMost(PAGE_COUNT - 1)

    fun previousPage(page: Int): Int = (page - 1).coerceAtLeast(0)

    fun isLastPage(page: Int): Boolean = page >= PAGE_COUNT - 1

    fun progressFraction(page: Int): Float {
        val safe = page.coerceIn(0, PAGE_COUNT - 1)
        return (safe + 1).toFloat() / PAGE_COUNT.toFloat()
    }

    fun backVisible(page: Int): Boolean = page > 0

    fun nextButtonVisible(page: Int): Boolean = !isLastPage(page)

    fun nextButtonLabelRes(page: Int): Int =
        if (page == PAGE_WELCOME) R.string.onboarding_get_started else R.string.action_next

    fun stepNumber(page: Int): Int = page.coerceIn(0, PAGE_COUNT - 1) + 1
}
