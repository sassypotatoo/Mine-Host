package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class ServerSessionStatsLogicTest {

    @Test
    fun recordStoppedStoresFirstOnlineExitTimeAndKeepsPeak() {
        val current = ServerSessionStats(lastOnlineAtMillis = 100L, peakPlayers = 5)
        val updated = ServerSessionStatsLogic.recordStopped(current, 500L)
        assertEquals(500L, updated.lastOnlineAtMillis)
        assertEquals(5, updated.peakPlayers)
    }

    @Test
    fun recordStoppedIgnoresZeroAndOlderTimestamps() {
        val current = ServerSessionStats(lastOnlineAtMillis = 500L, peakPlayers = 2)
        assertSame(current, ServerSessionStatsLogic.recordStopped(current, 0L))
        assertSame(current, ServerSessionStatsLogic.recordStopped(current, 400L))
        assertSame(current, ServerSessionStatsLogic.recordStopped(current, 500L))
    }

    @Test
    fun recordStoppedCreatesEntryWithoutHistory() {
        val updated = ServerSessionStatsLogic.recordStopped(null, 1234L)
        assertEquals(1234L, updated.lastOnlineAtMillis)
        assertEquals(0, updated.peakPlayers)
    }

    @Test
    fun recordObservedPlayersOnlyRaisesPeak() {
        val current = ServerSessionStats(lastOnlineAtMillis = 100L, peakPlayers = 3)
        assertSame(current, ServerSessionStatsLogic.recordObservedPlayers(current, 2))
        assertSame(current, ServerSessionStatsLogic.recordObservedPlayers(current, 3))
        val raised = ServerSessionStatsLogic.recordObservedPlayers(current, 7)
        assertEquals(7, raised.peakPlayers)
        assertEquals(100L, raised.lastOnlineAtMillis)
    }

    @Test
    fun removeDeletesOnlyMatchingServer() {
        val map = mapOf(
            "a" to ServerSessionStats(100L, 2),
            "b" to ServerSessionStats(200L, 4),
        )
        val removed = ServerSessionStatsLogic.remove(map, "a")
        assertEquals(setOf("b"), removed.keys)
        assertSame(map, ServerSessionStatsLogic.remove(map, "missing"))
    }
}
