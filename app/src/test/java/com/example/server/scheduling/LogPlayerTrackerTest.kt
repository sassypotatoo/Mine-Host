package com.example.server.scheduling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LogPlayerTrackerTest {

    @Test
    fun floodgateJoinLineYieldsJoinEventWithNameAndUuid() {
        val event = LogPlayerTracker.observe(
            "[Geyser-Spigot] Floodgate player who is logged in as Notch 5627dd98-e6be-3c21-b8a8-e92344183641 joined",
        )
        assertTrue(event is PlayerEvent.Join)
        val join = event as PlayerEvent.Join
        assertEquals("Notch", join.name)
        assertEquals("5627dd98-e6be-3c21-b8a8-e92344183641", join.uuid)
    }

    @Test
    fun disconnectBecauseLineYieldsLeaveEvent() {
        val event = LogPlayerTracker.observe(
            "Steve has disconnected from the Java server because of You are not white-listed!",
        )
        assertTrue(event is PlayerEvent.Leave)
        assertEquals("Steve", (event as PlayerEvent.Leave).name)
    }

    @Test
    fun disconnectingLineYieldsLeaveEvent() {
        val event = LogPlayerTracker.observe("Disconnecting Steve: You are not white-listed!")
        assertTrue(event is PlayerEvent.Leave)
        assertEquals("Steve", (event as PlayerEvent.Leave).name)
    }

    @Test
    fun lostConnectionLineYieldsLeaveEvent() {
        val event = LogPlayerTracker.observe("Steve lost connection: Timed out")
        assertTrue(event is PlayerEvent.Leave)
        assertEquals("Steve", (event as PlayerEvent.Leave).name)
    }

    @Test
    fun colorCodesAreStrippedFromNames() {
        val event = LogPlayerTracker.observe("§cNotch lost connection: quit")
        assertEquals("Notch", (event as PlayerEvent.Leave).name)
    }

    @Test
    fun ampersandColorCodesAreStripped() {
        val event = LogPlayerTracker.observe("&bSteve lost connection: quit")
        assertEquals("Steve", (event as PlayerEvent.Leave).name)
    }

    @Test
    fun unrelatedLinesReturnNone() {
        assertEquals(PlayerEvent.None, LogPlayerTracker.observe("Starting minecraft server version 1.20.4"))
        assertEquals(PlayerEvent.None, LogPlayerTracker.observe("[Server thread/INFO]: Done (1.234s)! For help, type \"help\""))
        assertEquals(PlayerEvent.None, LogPlayerTracker.observe(""))
    }

    @Test
    fun joinThenTwoDisconnectsDrivesRunningCount() {
        var count = 0
        fun apply(line: String) {
            when (val e = LogPlayerTracker.observe(line)) {
                is PlayerEvent.Join -> count++
                is PlayerEvent.Leave -> count = maxOf(0, count - 1)
                PlayerEvent.None -> {}
            }
        }
        apply("Floodgate player who is logged in as Notch 5627dd98-e6be-3c21-b8a8-e92344183641 joined")
        apply("Steve lost connection: quit")
        apply("Steve lost connection: quit")
        assertEquals("Join(+1) + Leave(-1) + Leave(-1, floored) = 0", 0, count)
    }
}
