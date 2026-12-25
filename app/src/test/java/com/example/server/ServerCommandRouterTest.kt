package com.example.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerCommandRouterTest {
    @Test
    fun commandsAlwaysGoToExactUuid() {
        val router = ServerCommandRouter()
        val a = mutableListOf<String>()
        val b = mutableListOf<String>()
        router.attach("server-a", "session-a", a::add)
        router.attach("server-b", "session-b", b::add)

        assertTrue(router.send("server-b", "stop"))
        assertEquals(emptyList<String>(), a)
        assertEquals(listOf("stop"), b)
    }

    @Test
    fun staleSessionCannotDetachNewWriter() {
        val router = ServerCommandRouter()
        val delivered = mutableListOf<String>()
        router.attach("server-a", "old", {})
        router.attach("server-a", "new", delivered::add)

        assertFalse(router.detach("server-a", "old"))
        assertTrue(router.send("server-a", "list"))
        assertEquals(listOf("list"), delivered)
    }

    @Test
    fun sendReturnsFalseWithoutLiveSessionAndAfterDetach() {
        val router = ServerCommandRouter()
        assertFalse(router.send("server-a", "list"))

        val delivered = mutableListOf<String>()
        router.attach("server-a", "session-1", delivered::add)
        assertTrue(router.detach("server-a", "session-1"))
        assertFalse(router.send("server-a", "list"))
        assertTrue(delivered.isEmpty())
    }

    @Test
    fun matchingDetachRemovesOnlyExactSessionAndAllowsNewWriter() {
        val router = ServerCommandRouter()
        val old = mutableListOf<String>()
        val new = mutableListOf<String>()
        router.attach("server-a", "old", old::add)
        router.attach("server-a", "new", new::add)

        assertFalse(router.detach("server-a", "old"))
        assertEquals("new", router.sessionId("server-a"))
        assertTrue(router.detach("server-a", "new"))
        assertEquals(null, router.sessionId("server-a"))

        router.attach("server-a", "replacement", new::add)
        assertTrue(router.send("server-a", "say hi"))
        assertEquals(listOf("say hi"), new)
        assertTrue(old.isEmpty())
    }

    @Test
    fun writerFailureReportsFalseWithoutThrowing() {
        val router = ServerCommandRouter()
        router.attach("server-a", "session-1") { error("process gone") }
        assertFalse(router.send("server-a", "list"))
        assertEquals("session-1", router.sessionId("server-a"))
    }
}
