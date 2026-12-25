package com.example.notifications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FloodgateJoinCacheTest {

    @Test
    fun keepsEntriesForExactlyThirtySeconds() {
        var now = 1_000L
        val cache = FloodgateJoinCache(clock = { now })
        cache.record("srv", "Steve", "123E4567-E89B-12D3-A456-426614174000")

        now += 30_000L
        assertEquals("Steve", cache.findJavaName("srv", "Steve")?.javaName)
        assertEquals("123e4567-e89b-12d3-a456-426614174000", cache.findJavaName("srv", "Steve")?.uuid)

        now += 1L
        assertNull(cache.findJavaName("srv", "Steve"))
    }

    @Test
    fun capsAtTwentyEntriesAndEvictsOldest() {
        val cache = FloodgateJoinCache(clock = { 1_000L })
        repeat(21) { index ->
            cache.record("srv", "Player$index", "00000000-0000-0000-0000-0000000000${
                index.toString().padStart(2, '0')
            }")
        }
        assertNull(cache.findJavaName("srv", "Player0"))
        assertEquals("Player1", cache.findJavaName("srv", "Player1")?.javaName)
        assertEquals("Player20", cache.findJavaName("srv", "Player20")?.javaName)
    }

    @Test
    fun mapsGamertagToJavaNameWithSpaceUnderscoreAndTruncation() {
        val cache = FloodgateJoinCache(clock = { 1_000L })
        cache.record("srv", "prefixSome_One12", "123e4567-e89b-12d3-a456-426614174000")
        // "Some One123" normalizes to "Some_One123"; prefix "prefix" + it truncated to 16
        // equals the recorded Java name, matching Anvil's H1/g prefix search.
        val mapped = cache.findJavaName("srv", "Some One123")
        assertEquals("prefixSome_One12", mapped?.javaName)
        assertNull(cache.findJavaName("srv", "Other"))
    }

    @Test
    fun tracksServersIndependentlyAndClearWorks() {
        val cache = FloodgateJoinCache(clock = { 1_000L })
        cache.record("one", "Steve", "123e4567-e89b-12d3-a456-426614174000")
        assertEquals("Steve", cache.findJavaName("one", "Steve")?.javaName)
        assertNull(cache.findJavaName("two", "Steve"))

        cache.clear("one")
        assertNull(cache.findJavaName("one", "Steve"))
        cache.record("one", "Steve", "123e4567-e89b-12d3-a456-426614174000")
        cache.clear()
        assertNull(cache.findJavaName("one", "Steve"))
    }
}
