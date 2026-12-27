package com.example.onboarding

import android.content.Context

/**
 * First-run onboarding state. Uses the recovered preference names so the onboarding flag has
 * the same meaning as Anvil's (`onboarding_prefs` / `onboarding_completed`).
 */
class OnboardingStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isCompleted(): Boolean = prefs.getBoolean(KEY_COMPLETED, false)

    fun markCompleted() {
        prefs.edit().putBoolean(KEY_COMPLETED, true).apply()
    }

    companion object {
        const val PREFS_NAME = "onboarding_prefs"
        const val KEY_COMPLETED = "onboarding_completed"
    }
}
