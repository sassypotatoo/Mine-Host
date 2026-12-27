package com.example.server.logs

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConsoleLogModelTest {

    @Test
    fun parseLineExtractsEmbeddedTimestampWithoutFabricating() {
        val stamped = ConsoleLogParser.parseLine("[10:23:41] [Server thread/INFO]: Done (1.2s)")
        assertEquals("10:23:41", stamped.timestamp)
        assertEquals("[Server thread/INFO]: Done (1.2s)", stamped.message)
        assertEquals(LogLevel.INFO, stamped.level)
        assertEquals("[10:23:41] [Server thread/INFO]: Done (1.2s)", stamped.raw)

        val bare = ConsoleLogParser.parseLine("ERROR: failed to bind")
        assertEquals("", bare.timestamp)
        assertEquals("ERROR: failed to bind", bare.message)
        assertEquals(LogLevel.ERROR, bare.level)

        val onlyTime = ConsoleLogParser.parseLine("10:23:41")
        assertEquals("", onlyTime.timestamp)
        assertEquals("10:23:41", onlyTime.message)
    }

    @Test
    fun parseLinesDetectsAllRecoveredLevels() {
        val lines = ConsoleLogParser.parseLines(
            listOf(
                "[INFO] started",
                "WARN: low memory",
                "SEVERE crash",
                "DEBUG packet",
            ),
        )
        assertEquals(
            listOf(LogLevel.INFO, LogLevel.WARN, LogLevel.ERROR, LogLevel.DEBUG),
            lines.map { it.level },
        )
    }

    @Test
    fun filterCombinesLevelAndCaseInsensitiveQuery() {
        val lines = ConsoleLogParser.parseLines(
            listOf(
                "Player Steve joined",
                "WARN steve is flying",
                "ERROR steve broke",
                "DEBUG tick",
            ),
        )
        assertEquals(3, ConsoleLogParser.filter(lines, ConsoleLevelFilter.ALL, "STEVE").size)
        assertEquals(1, ConsoleLogParser.filter(lines, ConsoleLevelFilter.WARN, "steve").size)
        assertEquals(0, ConsoleLogParser.filter(lines, ConsoleLevelFilter.WARN, "joined").size)
        assertEquals(4, ConsoleLogParser.filter(lines, ConsoleLevelFilter.ALL, "  ").size)
    }

    @Test
    fun countsAndPillFormattingMatchRecoveredBehaviour() {
        val lines = ConsoleLogParser.parseLines(
            listOf("ok", "ok2", "WARN: x", "ERROR: y", "DEBUG: z"),
        )
        val counts = ConsoleLogParser.countByLevel(lines)
        assertEquals(2, counts[LogLevel.INFO])
        assertEquals(1, counts[LogLevel.WARN])
        assertEquals(1, counts[LogLevel.ERROR])
        assertEquals(1, counts[LogLevel.DEBUG])

        assertEquals(5, ConsoleLogParser.pillCount(ConsoleLevelFilter.ALL, lines, counts))
        assertEquals(2, ConsoleLogParser.pillCount(ConsoleLevelFilter.INFO, lines, counts))
        assertEquals(1, ConsoleLogParser.pillCount(ConsoleLevelFilter.DEBUG, lines, counts))

        assertEquals("999", ConsoleLogParser.formatPillCount(999))
        assertEquals(String.format(Locale.getDefault(), "%.1fk", 1.0), ConsoleLogParser.formatPillCount(1000))
        assertEquals(String.format(Locale.getDefault(), "%.1fk", 12.5), ConsoleLogParser.formatPillCount(12500))
        assertEquals("1 line", ConsoleLogParser.lineCountLabel(1))
        assertEquals("3 lines", ConsoleLogParser.lineCountLabel(3))
        assertEquals("1 new line", ConsoleLogParser.newLinesLabel(1))
        assertEquals("2 new lines", ConsoleLogParser.newLinesLabel(2))
    }

    @Test
    fun highlightRangesAreCaseInsensitiveAndNonOverlapping() {
        assertEquals(emptyList<IntRange>(), ConsoleLogParser.highlightRanges("Player joined", "  "))
        val ranges = ConsoleLogParser.highlightRanges("Steve steve STeve", "steve")
        assertEquals(3, ranges.size)
        assertEquals("Steve", "Steve steve STeve".substring(ranges[0].first, ranges[0].last + 1))
        assertEquals("STeve", "Steve steve STeve".substring(ranges[2].first, ranges[2].last + 1))
        assertTrue(ranges.zipWithNext().all { (a, b) -> a.last < b.first })
    }

    @Test
    fun playerSuggestionsOnlyForPlayerCommands() {
        val players = listOf("Steve", "Alex", "Stone")
        assertEquals(listOf("Steve", "Alex", "Stone"), ConsoleLogParser.playerSuggestions("op ", players))
        assertEquals(listOf("Steve", "Stone"), ConsoleLogParser.playerSuggestions("op St", players))
        assertEquals(listOf("Alex"), ConsoleLogParser.playerSuggestions("kick al", players))
        assertEquals(emptyList<String>(), ConsoleLogParser.playerSuggestions("say hi", players))
        assertEquals(emptyList<String>(), ConsoleLogParser.playerSuggestions("op Steve extra", players))
        assertEquals(emptyList<String>(), ConsoleLogParser.playerSuggestions("list", players))
    }

    @Test
    fun historySuggestionsMatchPrefixNewestFirst() {
        val history = listOf("say hello", "time set day", "say help", "stop")
        assertEquals(listOf("say hello", "say help"), ConsoleLogParser.historySuggestions("say", history))
        assertEquals(listOf("say hello", "say help"), ConsoleLogParser.historySuggestions("/say ", history).filter { it.startsWith("say") })
        assertEquals(emptyList<String>(), ConsoleLogParser.historySuggestions("say hello", history))
    }
}
