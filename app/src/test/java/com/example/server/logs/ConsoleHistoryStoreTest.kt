package com.example.server.logs

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ConsoleHistoryStoreTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences(ConsoleHistoryStore.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun normalizeTrimsAndStripsLeadingSlash() {
        assertEquals("stop", ConsoleHistoryStore.normalize("  /stop  "))
        assertEquals("say hello", ConsoleHistoryStore.normalize("/say hello"))
        assertEquals("list", ConsoleHistoryStore.normalize("list"))
        assertEquals("", ConsoleHistoryStore.normalize("   /   "))
    }

    @Test
    fun mergeDeduplicatesNewestFirstAndCapsAt50() {
        assertEquals(listOf("list", "stop"), ConsoleHistoryStore.merge(listOf("stop", "list"), "/list"))
        assertEquals(emptyList<String>(), ConsoleHistoryStore.merge(emptyList(), "   "))
        var current = emptyList<String>()
        for (index in 1..60) {
            current = ConsoleHistoryStore.merge(current, "cmd $index")
        }
        assertEquals(50, current.size)
        assertEquals("cmd 60", current.first())
        assertEquals("cmd 11", current.last())
    }

    @Test
    fun parseAndEncodeRoundTripAndIgnoreMalformedJson() {
        assertEquals(emptyList<String>(), ConsoleHistoryStore.parse(null))
        assertEquals(emptyList<String>(), ConsoleHistoryStore.parse("not json"))
        assertEquals(emptyList<String>(), ConsoleHistoryStore.parse("{\"a\":1}"))
        val encoded = ConsoleHistoryStore.encode(listOf("say hi", "op Steve"))
        assertEquals(listOf("say hi", "op Steve"), ConsoleHistoryStore.parse(encoded))
    }

    @Test
    fun storePersistsAddsAndClears() {
        val store = ConsoleHistoryStore(context)
        assertTrue(store.load().isEmpty())
        store.add("/say hello")
        store.add("op Steve")
        assertEquals(listOf("op Steve", "say hello"), store.load())
        assertEquals(listOf("say hello", "op Steve"), store.add("say hello"))
        assertEquals(listOf("say hello", "op Steve"), ConsoleHistoryStore(context).load())
        store.clear()
        assertTrue(store.load().isEmpty())
    }
}
