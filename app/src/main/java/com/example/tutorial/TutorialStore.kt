package com.example.tutorial

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the guided tour has been shown, and the one-shot signal that asks for a replay.
 *
 * Mirrors [com.example.referral.ReferralStore]: a small, self-contained `SharedPreferences` store
 * with an observable head. Prefs live in their own `minehost_tutorial_prefs` file rather than the
 * `minehost_ui_prefs` bag `MainViewModel` keeps for app settings, so a future settings migration
 * cannot silently reset tour state.
 */
class TutorialStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _hasSeenTutorial = MutableStateFlow(read())
    val hasSeenTutorial: StateFlow<Boolean> = _hasSeenTutorial.asStateFlow()

    /**
     * Increments on every replay request. The wizard consumes it as a one-shot (reading and
     * resetting), so a request is not replayed twice; the value itself is only a change signal,
     * never read for its magnitude.
     */
    private val _replayRequests = MutableStateFlow(0)
    val replayRequests: StateFlow<Int> = _replayRequests.asStateFlow()

    /** True once the tour has been run to completion or skipped at least once. */
    val seen: Boolean get() = _hasSeenTutorial.value

    /** Marks the tour as shown so it is not auto-presented again. */
    fun markSeen() {
        if (_hasSeenTutorial.value) return
        prefs.edit().putBoolean(KEY_SEEN, true).apply()
        _hasSeenTutorial.value = true
    }

    /**
     * Asks for the tour to be shown again. Callable from anywhere that reaches the application,
     * so the "Guided tour" replay row does not need the wizard's own state.
     */
    fun requestReplay() {
        _replayRequests.value += 1
    }

    /** Returns the current replay counter, clearing it. Idempotent: a second call yields 0. */
    fun consumeReplayRequest(): Int {
        val value = _replayRequests.value
        _replayRequests.value = 0
        return value
    }

    private fun read(): Boolean = prefs.getBoolean(KEY_SEEN, false)

    private companion object {
        const val PREFS_NAME = "minehost_tutorial_prefs"
        const val KEY_SEEN = "tutorial_seen"
    }
}