package com.example.server.logs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ServerLogManagerTest {

    @Test
    fun detectLogLevel_matchesAnvilPatterns() {
        val manager = ServerLogManager()

        assertEquals(LogLevel.ERROR, manager.detectLogLevel("ERROR: failed to bind"))
        assertEquals(LogLevel.ERROR, manager.detectLogLevel("SEVERE exception"))
        assertEquals(LogLevel.ERROR, manager.detectLogLevel("FATAL crash"))
        assertEquals(LogLevel.WARN, manager.detectLogLevel("WARN: low memory"))
        assertEquals(LogLevel.WARN, manager.detectLogLevel("WARNING something"))
        assertEquals(LogLevel.DEBUG, manager.detectLogLevel("DEBUG packet"))
        assertEquals(LogLevel.INFO, manager.detectLogLevel("[INFO] server started"))
        assertEquals(LogLevel.INFO, manager.detectLogLevel("errorish lowercase"))
    }

    @Test
    fun ringBufferKeepsLast2000Entries() {
        val manager = ServerLogManager()
        for (index in 1..2100) {
            manager.append("line-$index")
        }

        val snapshot = manager.snapshot()
        assertEquals(2000, snapshot.size)
        assertEquals("line-101", snapshot.first().message)
        assertEquals("line-2100", snapshot.last().message)
        assertTrue(snapshot.zipWithNext().all { (a, b) -> a.sequence < b.sequence })
    }

    @Test
    fun capLength_truncatesAt8192WithAnvilEllipsis() {
        val manager = ServerLogManager()
        val exact = "x".repeat(8192)
        assertEquals(exact, manager.capLength(exact))

        val longLine = "a".repeat(9000)
        val capped = manager.capLength(longLine)
        assertEquals(8193, capped.length)
        assertTrue(capped.endsWith("…"))
        assertEquals("a".repeat(8192), capped.dropLast(1))

        val entry = manager.append(longLine)
        assertEquals(capped, entry.message)
    }

    @Test
    fun lineTapsReceiveAppendedMessagesAndCanBeRemoved() {
        val manager = ServerLogManager()
        val seen = mutableListOf<String>()
        val tap: (String) -> Unit = { seen += it }

        manager.addLineTap(tap)
        manager.append("first")
        manager.removeLineTap(tap)
        manager.append("second")

        assertEquals(listOf("first"), seen)
    }

    @Test
    fun crashLogUsesErrorLevelAndPrefix() {
        val manager = ServerLogManager()
        val entry = manager.addCrashLog("OutOfMemoryError")
        assertEquals("💥 CRASH: OutOfMemoryError", entry.message)
        assertEquals(LogLevel.ERROR, entry.level)
        assertEquals(listOf("💥 CRASH: OutOfMemoryError"), manager.messages())
    }

    @Test
    fun clearLogsEmptiesBufferAndIncrementsEpoch() {
        val manager = ServerLogManager()
        manager.append("before")
        val initialEpoch = manager.epoch

        manager.clearLogs()

        assertEquals(0, manager.size())
        assertTrue(manager.messages().isEmpty())
        assertEquals(initialEpoch + 1, manager.epoch)
    }

    @Test
    fun persistAndLoadRoundTripPreservesFormattingAndEscapes() {
        val file = File(System.getProperty("java.io.tmpdir"), "minehost-logmanager-${System.nanoTime()}", ServerLogManager.PERSISTED_FILE_NAME)
        try {
            val manager = ServerLogManager(
                clock = { 1234L },
                timeFormatter = { "12:34:56" },
            )
            manager.append("ERROR: tab\there\nnewline\\slash\rreturn")
            manager.append("INFO plain")
            manager.persist(file)
            assertTrue(file.isFile)

            val encodedLines = file.readText().split("\n")
            assertEquals(2, encodedLines.size)
            assertTrue(encodedLines[0].startsWith("12:34:56\tERROR\t"))
            assertTrue(encodedLines[1].startsWith("12:34:56\tINFO\t"))

            val restored = ServerLogManager()
            assertEquals(2, restored.loadPersisted(file))
            assertEquals(1, restored.epoch)
            val entries = restored.snapshot()
            assertEquals(2, entries.size)
            assertEquals("12:34:56", entries[0].time)
            assertEquals(LogLevel.ERROR, entries[0].level)
            assertEquals("ERROR: tab\there\nnewline\\slash\rreturn", entries[0].message)
            assertEquals(LogLevel.INFO, entries[1].level)
            assertEquals("INFO plain", entries[1].message)
            assertEquals(0L, entries[0].timestamp)
        } finally {
            file.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun loadPersistedSkipsInvalidLinesAndKeepsLastEntries() {
        val file = File(System.getProperty("java.io.tmpdir"), "minehost-logmanager-${System.nanoTime()}", ServerLogManager.PERSISTED_FILE_NAME)
        try {
            file.parentFile?.mkdirs()
            val content = buildString {
                appendLine("bad line without tabs")
                for (index in 1..2105) {
                    appendLine("00:00:01\tINFO\tline-$index")
                }
                appendLine("12:00:00\tNOT_A_LEVEL\tfallback-info")
            }
            file.writeText(content)

            val manager = ServerLogManager()
            val loaded = manager.loadPersisted(file)

            assertEquals(2000, loaded)
            val entries = manager.snapshot()
            assertEquals(2000, entries.size)
            // Last 2000 non-empty lines: line-107 .. line-2105 plus the fallback line
            assertEquals("line-107", entries.first().message)
            assertEquals("line-2105", entries[entries.lastIndex - 1].message)
            assertEquals("fallback-info", entries.last().message)
            assertEquals(LogLevel.INFO, entries.last().level)
        } finally {
            file.parentFile?.deleteRecursively()
        }
    }

    @Test
    fun decodeReturnsNullForMalformedLine() {
        val manager = ServerLogManager()
        assertNull(manager.decode("no-tabs"))
        val entry = manager.decode("01:02:03\tDEBUG\thello")
        assertNotNull(entry)
        assertEquals(LogLevel.DEBUG, entry!!.level)
        assertEquals("hello", entry.message)
    }

    @Test
    fun persistEmptyBufferWritesEmptyFile() {
        val file = File(System.getProperty("java.io.tmpdir"), "minehost-logmanager-${System.nanoTime()}", ServerLogManager.PERSISTED_FILE_NAME)
        try {
            val manager = ServerLogManager()
            manager.persist(file)
            assertTrue(file.isFile)
            assertEquals("", file.readText())
            assertEquals(0, ServerLogManager().loadPersisted(file))
        } finally {
            file.parentFile?.deleteRecursively()
        }
    }
}
