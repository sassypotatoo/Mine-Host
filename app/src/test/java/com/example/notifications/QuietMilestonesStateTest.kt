package com.example.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuietMilestonesStateTest {

    @Test
    fun freshSessionIsNotQuiet() {
        val state = QuietMilestonesState()
        assertFalse(state.isQuiet("srv"))
    }

    @Test
    fun marksRestoredSessionAndResetsOnFreshStart() {
        val state = QuietMilestonesState()
        state.markRestoredSession("srv")
        assertTrue(state.isQuiet("srv"))
        assertFalse(state.isQuiet("other"))

        state.reset("srv")
        assertFalse(state.isQuiet("srv"))
    }

    @Test
    fun clearResetsAllServers() {
        val state = QuietMilestonesState()
        state.markRestoredSession("one")
        state.markRestoredSession("two")
        state.clear()
        assertFalse(state.isQuiet("one"))
        assertFalse(state.isQuiet("two"))
    }
}
