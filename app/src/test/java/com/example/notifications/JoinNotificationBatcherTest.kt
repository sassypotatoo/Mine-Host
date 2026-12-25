package com.example.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoinNotificationBatcherTest {

    @Test
    fun suppressesDuplicatesForTenMinutesWithSlidingTimestamp() {
        var now = 1_000L
        val batcher = JoinNotificationBatcher(clock = { now })

        assertTrue(batcher.enqueue("srv", "Server", "Steve", countIncreased = true))
        assertFalse(batcher.flush("srv") == null)

        now += 599_999L
        assertFalse(batcher.enqueue("srv", "Server", "steve", countIncreased = true))
        // The skipped duplicate refreshed the timestamp (sliding window), so a join
        // that would have passed the original 10-minute window is still suppressed.
        now += 599_999L
        assertFalse(batcher.enqueue("srv", "Server", "Steve", countIncreased = true))
        now += 600_000L
        assertTrue(batcher.enqueue("srv", "Server", "Steve", countIncreased = true))
        assertNull(batcher.flush("other"))
    }

    @Test
    fun allowsExactlyAtTenMinuteBoundary() {
        var now = 1_000L
        val batcher = JoinNotificationBatcher(clock = { now })
        assertTrue(batcher.enqueue("srv", "Server", "Steve", countIncreased = true))
        batcher.flush("srv")

        now += 599_999L
        assertFalse(batcher.enqueue("srv", "Server", "Steve", countIncreased = true))
        // Timestamp is now 600_999; 600_000ms later is the boundary.
        now += 600_000L
        assertTrue(batcher.enqueue("srv", "Server", "Steve", countIncreased = true))
    }

    @Test
    fun suppressesCaseInsensitiveDuplicatesInsidePendingBatch() {
        val batcher = JoinNotificationBatcher(clock = { 1_000L })
        assertTrue(batcher.enqueue("srv", "Server", "Steve", countIncreased = true))
        assertFalse(batcher.enqueue("srv", "Server", "STEVE", countIncreased = true))
        val batch = batcher.flush("srv")!!
        assertEquals(listOf("Steve"), batch.playerNames)
    }

    @Test
    fun schedulesOnlyOnZeroToOneTransitionAndKeepsAllNames() {
        val batcher = JoinNotificationBatcher(clock = { 1_000L })
        assertTrue(batcher.enqueue("srv", "Server", "Steve", countIncreased = true))
        assertFalse(batcher.enqueue("srv", "Server", "Alex", countIncreased = false))
        assertEquals(listOf("Steve", "Alex"), batcher.flush("srv")!!.playerNames)

        assertTrue(batcher.enqueue("srv", "Server", "Kai", countIncreased = true))
        assertEquals(listOf("Kai"), batcher.flush("srv")!!.playerNames)
        assertNull(batcher.flush("srv"))
    }

    @Test
    fun firstTimeOnlyForSingleNameCountIncreaseNotQuieted() {
        val batcher = JoinNotificationBatcher(clock = { 1_000L })
        assertTrue(batcher.enqueue("srv", "Server", "Steve", countIncreased = true))
        assertTrue(batcher.flush("srv")!!.firstTime)

        assertTrue(batcher.enqueue("srv", "Server", "Alex", countIncreased = false))
        assertFalse(batcher.flush("srv")!!.firstTime)

        assertTrue(batcher.enqueue("srv", "Server", "Kai", countIncreased = true, quietMilestones = true))
        assertFalse(batcher.flush("srv")!!.firstTime)

        assertTrue(batcher.enqueue("srv", "Server", "Mia", countIncreased = true))
        assertFalse(batcher.enqueue("srv", "Server", "Noah", countIncreased = true))
        // Multi-name batches never use the first-time wording.
        assertFalse(batcher.flush("srv")!!.firstTime)
    }

    @Test
    fun tracksServersIndependentlyAndClearResetsState() {
        val batcher = JoinNotificationBatcher(clock = { 1_000L })
        assertTrue(batcher.enqueue("one", "One", "Steve", countIncreased = true))
        assertTrue(batcher.enqueue("two", "Two", "Steve", countIncreased = true))
        assertFalse(batcher.flush("one") == null)
        assertFalse(batcher.flush("two") == null)

        assertTrue(batcher.enqueue("one", "One", "Alex", countIncreased = true))
        batcher.clear("one")
        assertNull(batcher.flush("one"))
        assertTrue(batcher.enqueue("one", "One", "Alex", countIncreased = true))

        // Clearing only "one" leaves "two"'s dedupe state intact.
        assertFalse(batcher.enqueue("two", "Two", "Steve", countIncreased = true))
        assertTrue(batcher.enqueue("two", "Two", "Alex", countIncreased = true))
        batcher.clear()
        assertNull(batcher.flush("two"))
        assertTrue(batcher.enqueue("two", "Two", "Steve", countIncreased = true))
    }
}
