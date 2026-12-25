package com.example.server.sleep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IdleSleepControllerTest {

    @Test
    fun thresholdConversionAndEnablement() {
        assertEquals(0L, IdleSleepController.thresholdMs(null))
        assertEquals(0L, IdleSleepController.thresholdMs(0))
        assertEquals(0L, IdleSleepController.thresholdMs(-5))
        assertEquals(30L * 60_000L, IdleSleepController.thresholdMs(30))
        assertFalse(IdleSleepController.isEnabled(null))
        assertFalse(IdleSleepController.isEnabled(0))
        assertTrue(IdleSleepController.isEnabled(1))
    }

    @Test
    fun failedProbeDoesNotStartOrAdvanceTimer() {
        var now = 0L
        val controller = IdleSleepController { now }
        assertFalse(controller.evaluate("s1", null, 60_000L))
        assertNull(controller.emptySince("s1"))
        now = 120_000L
        assertFalse(controller.evaluate("s1", null, 60_000L))
        assertNull(controller.emptySince("s1"))
    }

    @Test
    fun emptyServerSleepsAtThreshold() {
        var now = 1_000L
        val controller = IdleSleepController { now }
        assertFalse(controller.evaluate("s1", 0, 120_000L))
        assertEquals(1_000L, controller.emptySince("s1"))
        now = 120_999L
        assertFalse(controller.evaluate("s1", 0, 120_000L))
        now = 121_000L
        assertTrue(controller.evaluate("s1", 0, 120_000L))
    }

    @Test
    fun playerJoinResetsEmptyTimer() {
        var now = 0L
        val controller = IdleSleepController { now }
        assertFalse(controller.evaluate("s1", 0, 60_000L))
        now = 60_000L
        assertTrue(controller.evaluate("s1", 0, 60_000L))

        assertFalse(controller.evaluate("s1", 2, 60_000L))
        assertNull(controller.emptySince("s1"))

        now = 90_000L
        assertFalse(controller.evaluate("s1", 0, 60_000L))
        assertEquals(90_000L, controller.emptySince("s1"))
        now = 149_999L
        assertFalse(controller.evaluate("s1", 0, 60_000L))
        now = 150_000L
        assertTrue(controller.evaluate("s1", 0, 60_000L))
    }

    @Test
    fun thresholdChangeRestartsEmptyWindow() {
        var now = 0L
        val controller = IdleSleepController { now }
        assertFalse(controller.evaluate("s1", 0, 60_000L))
        now = 50_000L
        assertFalse(controller.evaluate("s1", 0, 60_000L))
        assertEquals(0L, controller.emptySince("s1"))

        // Raising the threshold recreates Anvil's tracker and restarts the window at now.
        assertFalse(controller.evaluate("s1", 0, 120_000L))
        assertEquals(50_000L, controller.emptySince("s1"))
        now = 169_999L
        assertFalse(controller.evaluate("s1", 0, 120_000L))
        now = 170_000L
        assertTrue(controller.evaluate("s1", 0, 120_000L))
    }

    @Test
    fun serversTrackedIndependentlyAndCanBeResetOrCleared() {
        var now = 0L
        val controller = IdleSleepController { now }
        assertFalse(controller.evaluate("a", 0, 60_000L))
        now = 30_000L
        assertFalse(controller.evaluate("b", 0, 60_000L))
        now = 60_000L
        assertTrue(controller.evaluate("a", 0, 60_000L))
        assertFalse(controller.evaluate("b", 0, 60_000L))

        controller.reset("a")
        assertNull(controller.emptySince("a"))
        assertEquals(30_000L, controller.emptySince("b"))

        controller.clear()
        assertNull(controller.emptySince("b"))
    }

    @Test
    fun disabledThresholdNeverSleeps() {
        val controller = IdleSleepController { 10_000_000L }
        assertFalse(controller.evaluate("s1", 0, 0L))
        assertNull(controller.emptySince("s1"))
    }

    @Test
    fun suppressionMatrixMatchesAnvil() {
        assertTrue(IdleSleepController.isSuppressed(null, false, false, false))
        assertTrue(IdleSleepController.isSuppressed(0, false, false, false))
        assertTrue(IdleSleepController.isSuppressed(-1, false, false, false))
        assertTrue(IdleSleepController.isSuppressed(10, true, false, false))
        assertTrue(IdleSleepController.isSuppressed(10, false, true, false))
        assertTrue(IdleSleepController.isSuppressed(10, false, false, true))
        assertFalse(IdleSleepController.isSuppressed(10, false, false, false))
    }
}
