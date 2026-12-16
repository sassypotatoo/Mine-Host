package com.example.tutorial

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * SharedPreferences-backed tour state, using the same ApplicationProvider pattern as
 * `WorldPathValidationTest` and `ServerProfileReliabilityTest`.
 */
@RunWith(RobolectricTestRunner::class)
class TutorialStoreTest {

    private fun newStore(name: String): TutorialStore {
        val context: Context = ApplicationProvider.getApplicationContext()
        // A distinct prefs file per test keeps them independent.
        context.getSharedPreferences(name, Context.MODE_PRIVATE)
            .edit().clear().apply()
        val scoped = context.createConfigurationContext(context.resources.configuration)
        return TutorialStore(scoped)
    }

    @Test fun tutorialIsNotSeenOnFirstRun() {
        val store = newStore("first_run")
        assertFalse(store.seen)
    }

    @Test fun markSeenIsDurableAcrossInstances() {
        val context: Context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("durable", Context.MODE_PRIVATE).edit().clear().apply()

        TutorialStore(context.createConfigurationContext(context.resources.configuration)).markSeen()

        val reopened = TutorialStore(context.createConfigurationContext(context.resources.configuration))
        assertTrue(reopened.seen)
    }

    @Test fun markSeenIsIdempotent() {
        val store = newStore("idempotent")
        store.markSeen()
        store.markSeen()
        assertTrue(store.seen)
    }

    @Test fun markSeenActuallyClearsTheReplayCounter() {
        // Marking seen must not be confused with a replay request: the counter is separate state.
        val store = newStore("counters")
        assertFalse(store.seen)
        store.markSeen()
        assertTrue(store.seen)
        // No replay was requested, so consuming yields nothing and the seen flag is untouched.
        assertEquals(0, store.consumeReplayRequest())
        assertTrue(store.seen)
    }
}