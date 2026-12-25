package com.example.server.logs

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong

/** Log levels detected by Anvil's LogManager from raw console text. */
enum class LogLevel { INFO, WARN, ERROR, DEBUG }

/**
 * Structured console log entry. [timestamp] is epoch millis for newly appended entries and
 * `0L` for entries restored from `console_logs.tmp` (the file keeps Anvil's `HH:mm:ss` text).
 */
data class ConsoleLogEntry(
    val timestamp: Long,
    val time: String,
    val level: LogLevel,
    val message: String,
    val sequence: Long,
)

/**
 * MineHost port of Anvil's `com.armmc.app.LogManager` (A-017 / F02):
 * - bounded 2000-entry ring buffer,
 * - `ERROR|SEVERE|FATAL`, `WARN(ING)?`, `DEBUG` word-boundary level detection,
 * - 8192-character message cap with Anvil's trailing ellipsis,
 * - line taps (stdout -> UI listeners),
 * - clear with epoch bump,
 * - `💥 CRASH: ` error-level crash entries,
 * - escaped `timestamp\tLEVEL\tmessage` persistence in `console_logs.tmp`.
 */
class ServerLogManager(
    private val maxEntries: Int = MAX_ENTRIES,
    private val maxMessageLength: Int = MAX_MESSAGE_LENGTH,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val timeFormatter: (Long) -> String = { formatTime(it) },
) {
    private val lock = Any()
    private val entries = ArrayDeque<ConsoleLogEntry>()
    private val lineTaps = CopyOnWriteArraySet<(String) -> Unit>()
    private val nextSequence = AtomicLong(1L)

    @Volatile
    private var epochValue: Int = 0

    /** Incremented on every clear and on persisted-log restore, matching Anvil's LogManager. */
    val epoch: Int
        get() = epochValue

    fun append(line: String, explicitLevel: LogLevel? = null): ConsoleLogEntry {
        val message = capLength(line)
        val level = explicitLevel ?: detectLogLevel(message)
        val timestamp = clock()
        val entry = ConsoleLogEntry(
            timestamp = timestamp,
            time = timeFormatter(timestamp),
            level = level,
            message = message,
            sequence = nextSequence.getAndIncrement(),
        )
        synchronized(lock) {
            entries.addLast(entry)
            while (entries.size > maxEntries) entries.removeFirst()
        }
        lineTaps.forEach { tap -> runCatching { tap(message) } }
        return entry
    }

    fun addCrashLog(message: String): ConsoleLogEntry =
        append(CRASH_PREFIX + message, LogLevel.ERROR)

    fun addLineTap(tap: (String) -> Unit) {
        lineTaps += tap
    }

    fun removeLineTap(tap: (String) -> Unit) {
        lineTaps -= tap
    }

    fun clearLogs() {
        synchronized(lock) {
            entries.clear()
            epochValue += 1
        }
    }

    fun snapshot(): List<ConsoleLogEntry> = synchronized(lock) { entries.toList() }

    fun messages(): List<String> = snapshot().map { it.message }

    fun size(): Int = synchronized(lock) { entries.size }

    fun detectLogLevel(line: String): LogLevel = when {
        ERROR_PATTERN.containsMatchIn(line) -> LogLevel.ERROR
        WARN_PATTERN.containsMatchIn(line) -> LogLevel.WARN
        DEBUG_PATTERN.containsMatchIn(line) -> LogLevel.DEBUG
        else -> LogLevel.INFO
    }

    fun capLength(line: String): String =
        if (line.length <= maxMessageLength) line else line.substring(0, maxMessageLength) + "…"

    fun encode(entry: ConsoleLogEntry): String =
        "${entry.time}\t${entry.level.name}\t${escape(entry.message)}"

    fun decode(line: String): ConsoleLogEntry? {
        val parts = line.split('\t', limit = 3)
        if (parts.size != 3) return null
        val level = runCatching { LogLevel.valueOf(parts[1]) }.getOrDefault(LogLevel.INFO)
        return ConsoleLogEntry(
            timestamp = 0L,
            time = parts[0],
            level = level,
            message = unescape(parts[2]),
            sequence = 0L,
        )
    }

    /** Writes the current bounded buffer to [file] using Anvil's `console_logs.tmp` format. */
    fun persist(file: File) {
        val payload = snapshot().joinToString("\n") { encode(it) }
        val parent = file.parentFile
        parent?.mkdirs()
        val temporary = File(parent, ".${file.name}.part")
        runCatching {
            temporary.writeText(payload)
            if (!temporary.renameTo(file)) {
                file.writeText(payload)
                temporary.delete()
            }
        }.onFailure {
            temporary.delete()
        }
    }

    /**
     * Replaces the buffer with the last [maxEntries] valid entries from [file].
     * Returns the number of restored entries. Invalid lines are skipped like Anvil's loader.
     */
    fun loadPersisted(file: File): Int {
        if (!file.isFile) return 0
        val text = runCatching { file.readText() }.getOrNull() ?: return 0
        val parsed = text.lineSequence()
            .filter { it.isNotEmpty() }
            .takeLast(maxEntries)
            .mapNotNull { decode(it) }
            .toList()
        if (parsed.isEmpty()) return 0
        synchronized(lock) {
            entries.clear()
            parsed.forEach { entries.addLast(it) }
            val next = parsed.size.toLong() + 1L
            if (nextSequence.get() < next) nextSequence.set(next)
            epochValue += 1
        }
        return parsed.size
    }

    fun escape(value: String): String {
        if (value.none { it == '\\' || it == '\n' || it == '\r' || it == '\t' }) return value
        val builder = StringBuilder(value.length + 8)
        for (char in value) {
            when (char) {
                '\\' -> builder.append("\\\\")
                '\n' -> builder.append("\\n")
                '\r' -> builder.append("\\r")
                '\t' -> builder.append("\\t")
                else -> builder.append(char)
            }
        }
        return builder.toString()
    }

    fun unescape(value: String): String {
        if (!value.contains('\\')) return value
        val builder = StringBuilder(value.length)
        var index = 0
        while (index < value.length) {
            val char = value[index]
            if (char == '\\' && index + 1 < value.length) {
                when (value[index + 1]) {
                    '\\' -> {
                        builder.append('\\')
                        index += 2
                    }
                    'n' -> {
                        builder.append('\n')
                        index += 2
                    }
                    'r' -> {
                        builder.append('\r')
                        index += 2
                    }
                    't' -> {
                        builder.append('\t')
                        index += 2
                    }
                    else -> {
                        builder.append(char)
                        index += 1
                    }
                }
            } else {
                builder.append(char)
                index += 1
            }
        }
        return builder.toString()
    }

    companion object {
        const val MAX_ENTRIES = 2000
        const val MAX_MESSAGE_LENGTH = 8192
        const val CRASH_PREFIX = "💥 CRASH: "
        const val PERSISTED_FILE_NAME = "console_logs.tmp"

        private val ERROR_PATTERN = Regex("\\b(ERROR|SEVERE|FATAL)\\b")
        private val WARN_PATTERN = Regex("\\bWARN(ING)?\\b")
        private val DEBUG_PATTERN = Regex("\\bDEBUG\\b")
        private val timeFormatLock = Any()
        private val sharedTimeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

        fun formatTime(timestamp: Long): String = synchronized(timeFormatLock) {
            sharedTimeFormatter.format(Date(timestamp))
        }
    }
}
