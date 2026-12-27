package com.example.server.logs

import java.util.Locale

/** Anvil Logs level filter pills, recovered from LogsFragment's LV1/l enum + level pill list. */
enum class ConsoleLevelFilter(val level: LogLevel?) {
    ALL(null),
    INFO(LogLevel.INFO),
    WARN(LogLevel.WARN),
    ERROR(LogLevel.ERROR),
    DEBUG(LogLevel.DEBUG),
}

/**
 * One rendered console row. Anvil's LogEntry carries a separate timestamp because its
 * LogManager stamps every line. MineHost stores raw engine stdout lines (message-only), so
 * [timestamp] is parsed from an embedded leading `HH:mm:ss` when the engine provides one and
 * is left blank otherwise — never fabricated.
 */
data class ConsoleLogLine(
    val timestamp: String,
    val message: String,
    val level: LogLevel,
    val raw: String,
)

object ConsoleLogParser {
    private val detector = ServerLogManager()

    /** Matches a leading timestamp such as `[10:23:41]`, `[10:23:41 INFO]:`, or `10:23:41 `. */
    private val TIMESTAMP_PREFIX = Regex("^\\s*\\[?(\\d{1,2}:\\d{2}:\\d{2})\\]?[\\s:：]*")

    fun parseLine(raw: String): ConsoleLogLine {
        val match = TIMESTAMP_PREFIX.find(raw)
        val consumedEnd = match?.range?.last ?: -1
        val hasBodyAfterTimestamp = match != null && consumedEnd < raw.lastIndex
        val timestamp = if (hasBodyAfterTimestamp) match!!.groupValues[1] else ""
        val message = if (hasBodyAfterTimestamp) {
            raw.substring(consumedEnd + 1).trimStart()
        } else {
            raw
        }
        return ConsoleLogLine(
            timestamp = timestamp,
            message = message.ifEmpty { raw },
            level = detector.detectLogLevel(raw),
            raw = raw,
        )
    }

    fun parseLines(rawLines: List<String>): List<ConsoleLogLine> = rawLines.map(::parseLine)

    fun filter(
        lines: List<ConsoleLogLine>,
        level: ConsoleLevelFilter,
        query: String,
    ): List<ConsoleLogLine> {
        val needle = query.trim()
        return lines.filter { line ->
            val levelMatches = level.level == null || line.level == level.level
            val queryMatches = needle.isEmpty() || line.message.contains(needle, ignoreCase = true)
            levelMatches && queryMatches
        }
    }

    fun countByLevel(lines: List<ConsoleLogLine>): Map<LogLevel, Int> {
        val counts = mutableMapOf(
            LogLevel.INFO to 0,
            LogLevel.WARN to 0,
            LogLevel.ERROR to 0,
            LogLevel.DEBUG to 0,
        )
        lines.forEach { line -> counts[line.level] = (counts[line.level] ?: 0) + 1 }
        return counts
    }

    fun pillCount(level: ConsoleLevelFilter, lines: List<ConsoleLogLine>, counts: Map<LogLevel, Int> = countByLevel(lines)): Int =
        if (level == ConsoleLevelFilter.ALL) lines.size else counts[level.level] ?: 0

    /** Recovered LogsFragment count formatting: `%.1fk` at 1000+, plain integer otherwise. */
    fun formatPillCount(count: Int): String =
        if (count >= 1000) String.format(Locale.getDefault(), "%.1fk", count / 1000.0)
        else count.toString()

    fun lineCountLabel(count: Int): String = if (count == 1) "1 line" else "$count lines"

    fun newLinesLabel(count: Int): String = if (count == 1) "1 new line" else "$count new lines"

    /** Case-insensitive, non-overlapping match ranges used for the accent search highlight. */
    fun highlightRanges(text: String, query: String): List<IntRange> {
        val needle = query.trim()
        if (needle.isEmpty()) return emptyList()
        val ranges = mutableListOf<IntRange>()
        var index = text.indexOf(needle, ignoreCase = true)
        while (index >= 0) {
            ranges += index until (index + needle.length)
            index = text.indexOf(needle, startIndex = index + needle.length.coerceAtLeast(1), ignoreCase = true)
        }
        return ranges
    }

    private val playerTargetCommands = setOf(
        "op", "deop", "kick", "ban", "ban-ip", "pardon", "pardon-ip", "tp", "teleport",
        "give", "kill", "whitelist add", "whitelist remove", "gamemode", "effect",
    )

    /** Player-name suggestions for player-targeting commands, derived from real online players. */
    fun playerSuggestions(command: String, playerNames: List<String>, limit: Int = 8): List<String> {
        val trimmed = command.trimStart()
        val lower = trimmed.lowercase(Locale.ROOT)
        val matchedPrefix = playerTargetCommands
            .filter { lower == it || lower.startsWith("$it ") }
            .maxByOrNull { it.length }
            ?: return emptyList()
        val remainder = trimmed.substring(matchedPrefix.length).trimStart()
        if (remainder.contains(' ')) return emptyList()
        return playerNames
            .filter { it.isNotBlank() && it.startsWith(remainder, ignoreCase = true) }
            .distinct()
            .take(limit)
    }

    /** History suggestions matching the current input, newest first. */
    fun historySuggestions(input: String, history: List<String>, limit: Int = 8): List<String> {
        val needle = input.trim().removePrefix("/").trim()
        if (needle.isEmpty()) return history.distinct().take(limit)
        return history
            .filter { it.startsWith(needle, ignoreCase = true) && !it.equals(needle, ignoreCase = true) }
            .distinct()
            .take(limit)
    }
}
