package com.example.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinRequestTrackerTest {
    @Test
    fun suppressesSamePlayerForTenMinutesAndAllowsAfterExpiry() {
        var now = 1_000L
        val tracker = JoinRequestTracker(clock = { now })
        assertTrue(tracker.shouldNotify("srv", "Steve"))
        now += 599_999L
        assertFalse(tracker.shouldNotify("srv", "steve"))
        now += 1L
        assertTrue(tracker.shouldNotify("srv", "Steve"))
    }

    @Test
    fun capsDistinctRequestsAtFivePerServerAndDoesNotConsumeSlotWhenRejected() {
        var now = 1_000L
        val tracker = JoinRequestTracker(clock = { now })
        listOf("a", "b", "c", "d", "e").forEach {
            assertTrue(tracker.shouldNotify("srv", it))
        }
        assertFalse(tracker.shouldNotify("srv", "f"))
        now += JoinRequestTracker.DEFAULT_WINDOW_MS
        assertTrue(tracker.shouldNotify("srv", "f"))
        assertTrue(tracker.shouldNotify("srv", "a"))
    }

    @Test
    fun tracksServersIndependently() {
        val tracker = JoinRequestTracker(clock = { 1_000L })
        assertTrue(tracker.shouldNotify("one", "Steve"))
        assertTrue(tracker.shouldNotify("two", "Steve"))
        assertFalse(tracker.shouldNotify("one", "Steve"))
        assertFalse(tracker.shouldNotify("two", "Steve"))
    }

    @Test
    fun clearRemovesOnlyRequestedServerOrAll() {
        val tracker = JoinRequestTracker(clock = { 1_000L })
        assertTrue(tracker.shouldNotify("one", "Steve"))
        assertTrue(tracker.shouldNotify("two", "Alex"))
        tracker.clear("one")
        assertTrue(tracker.shouldNotify("one", "Steve"))
        assertFalse(tracker.shouldNotify("two", "Alex"))
        tracker.clear()
        assertTrue(tracker.shouldNotify("two", "Alex"))
    }
}
