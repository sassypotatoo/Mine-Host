package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerIconSeedTest {

    @Test
    fun explicitIconSeedWins() {
        assertEquals(42, ServerIconSeed.resolve(42, "server-id"))
    }

    @Test
    fun missingIconSeedFallsBackToStableServerId() {
        val fromId = ServerIconSeed.resolve(null, "abc-server")
        assertEquals("abc-server".hashCode(), fromId)
        assertEquals(fromId, ServerIconSeed.resolve(null, "abc-server"))
        assertEquals(0, ServerIconSeed.resolve(null, null))
    }

    @Test
    fun paletteIndexIsAlwaysInRange() {
        assertEquals(0, ServerIconSeed.paletteIndex(-7, 5))
        assertEquals(2, ServerIconSeed.paletteIndex(-3, 5))
        assertEquals(3, ServerIconSeed.paletteIndex(3, 5))
        assertEquals(0, ServerIconSeed.paletteIndex(Int.MIN_VALUE, 5))
        assertEquals(0, ServerIconSeed.paletteIndex(10, 0))
    }
}
