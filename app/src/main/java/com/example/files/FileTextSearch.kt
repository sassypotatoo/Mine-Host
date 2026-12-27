package com.example.files

import java.util.Locale

/** A single case-insensitive substring match inside preview content. */
data class TextMatch(val start: Int, val end: Int)

enum class SyntaxToken { COMMENT, KEY, KEYWORD, NUMBER, SECTION, STRING }

data class SyntaxSpan(val start: Int, val end: Int, val token: SyntaxToken)

/** Pure search and syntax-highlighting helpers recovered from Anvil's FilePreviewFragment. */
object FileTextSearch {
    fun findMatches(text: String, query: String): List<TextMatch> {
        if (query.isEmpty() || text.isEmpty()) return emptyList()
        val matches = ArrayList<TextMatch>()
        var index = 0
        while (index <= text.length - query.length) {
            val found = text.indexOf(query, index, ignoreCase = true)
            if (found < 0) break
            matches += TextMatch(found, found + query.length)
            index = found + query.length
        }
        return matches
    }

    fun stepMatch(current: Int, delta: Int, count: Int): Int {
        if (count <= 0) return -1
        if (current !in 0 until count) return if (delta >= 0) 0 else count - 1
        return ((current + delta) % count + count) % count
    }

    /** Line number (0-based) containing the given character offset; useful for scroll-to-match. */
    fun lineAt(text: String, offset: Int): Int {
        val limit = offset.coerceIn(0, text.length)
        var line = 0
        var index = 0
        while (index < limit) {
            if (text[index] == '\n') line++
            index++
        }
        return line
    }

    fun syntaxSpans(fileName: String, text: String): List<SyntaxSpan> {
        if (text.isEmpty()) return emptyList()
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "json" -> jsonSpans(text)
            "yaml", "yml" -> yamlSpans(text)
            "toml" -> tomlSpans(text)
            "properties", "ini", "cfg", "conf", "lang" -> propertiesSpans(text)
            else -> emptyList()
        }
    }

    private val yamlLiteralRegex = Regex("^(true|false|yes|no|null|~)$", RegexOption.IGNORE_CASE)
    private val numberRegex = Regex("^-?\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?$")

    private val jsonRegex = Regex(
        """("(?:\\.|[^"\\])*")|(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)|(\btrue\b|\bfalse\b|\bnull\b)|([{}\[\]:,])"""
    )

    private fun jsonSpans(text: String): List<SyntaxSpan> {
        val spans = ArrayList<SyntaxSpan>()
        for (match in jsonRegex.findAll(text)) {
            val start = match.range.first
            val end = match.range.last + 1
            val stringGroup = match.groups[1]
            val numberGroup = match.groups[2]
            val keywordGroup = match.groups[3]
            when {
                stringGroup != null -> {
                    val after = text.substring(end).trimStart()
                    val token = if (after.startsWith(":")) SyntaxToken.KEY else SyntaxToken.STRING
                    spans += SyntaxSpan(start, end, token)
                }
                numberGroup != null -> spans += SyntaxSpan(start, end, SyntaxToken.NUMBER)
                keywordGroup != null -> spans += SyntaxSpan(start, end, SyntaxToken.KEYWORD)
                else -> Unit
            }
        }
        return spans
    }

    private fun yamlSpans(text: String): List<SyntaxSpan> {
        val spans = ArrayList<SyntaxSpan>()
        forEachLine(text) { lineStart, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachLine
            val baseIndent = line.indexOfFirst { !it.isWhitespace() }
            if (trimmed.startsWith("#")) {
                spans += SyntaxSpan(lineStart + baseIndent, lineStart + line.length, SyntaxToken.COMMENT)
                return@forEachLine
            }
            var offset = baseIndent
            while (line.startsWith("- ", offset)) {
                offset += 2
                while (offset < line.length && (line[offset] == ' ' || line[offset] == '\t')) offset++
            }
            if (offset >= line.length) return@forEachLine
            val rest = line.substring(offset)
            if (rest.startsWith("#")) {
                spans += SyntaxSpan(lineStart + offset, lineStart + line.length, SyntaxToken.COMMENT)
                return@forEachLine
            }
            val colon = findYamlColon(line, offset)
            if (colon > offset) {
                val rawKey = line.substring(offset, colon)
                val key = rawKey.trimEnd()
                if (key.isNotEmpty()) {
                    spans += SyntaxSpan(lineStart + offset, lineStart + offset + key.length, SyntaxToken.KEY)
                }
                var valueStart = colon + 1
                while (valueStart < line.length && (line[valueStart] == ' ' || line[valueStart] == '\t')) valueStart++
                addYamlValueSpans(spans, line, lineStart, valueStart)
            } else {
                addYamlValueSpans(spans, line, lineStart, offset)
            }
        }
        return spans
    }

    private fun addYamlValueSpans(spans: MutableList<SyntaxSpan>, line: String, lineStart: Int, valueStart: Int) {
        if (valueStart >= line.length) return
        if (line[valueStart] == '#') {
            spans += SyntaxSpan(lineStart + valueStart, lineStart + line.length, SyntaxToken.COMMENT)
            return
        }
        val inline = findInlineHash(line, valueStart)
        val valueEnd = if (inline >= 0) inline else line.length
        val valuePart = line.substring(valueStart, valueEnd).trimEnd()
        if (valuePart.isEmpty()) {
            if (inline >= 0) spans += SyntaxSpan(lineStart + inline, lineStart + line.length, SyntaxToken.COMMENT)
            return
        }
        val token = when {
            yamlLiteralRegex.matches(valuePart) -> SyntaxToken.KEYWORD
            numberRegex.matches(valuePart) -> SyntaxToken.NUMBER
            else -> SyntaxToken.STRING
        }
        spans += SyntaxSpan(lineStart + valueStart, lineStart + valueStart + valuePart.length, token)
        if (inline >= 0) {
            spans += SyntaxSpan(lineStart + inline, lineStart + line.length, SyntaxToken.COMMENT)
        }
    }

    private fun findYamlColon(line: String, from: Int): Int {
        var inSingle = false
        var inDouble = false
        var index = from
        while (index < line.length) {
            val ch = line[index]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                ch == ':' && !inSingle && !inDouble -> {
                    val next = line.getOrNull(index + 1)
                    if (next == null || next == ' ' || next == '\t' || next == '#') return index
                }
            }
            index++
        }
        return -1
    }

    /** Finds an inline comment marker outside quotes, preceded by a space or at value start. */
    private fun findInlineHash(line: String, from: Int): Int {
        var inSingle = false
        var inDouble = false
        var index = from
        while (index < line.length) {
            val ch = line[index]
            when {
                ch == '\'' && !inDouble -> inSingle = !inSingle
                ch == '"' && !inSingle -> inDouble = !inDouble
                ch == '#' && !inSingle && !inDouble -> {
                    if (index == from || line[index - 1] == ' ' || line[index - 1] == '\t') return index
                }
            }
            index++
        }
        return -1
    }

    private fun tomlSpans(text: String): List<SyntaxSpan> {
        val spans = ArrayList<SyntaxSpan>()
        forEachLine(text) { lineStart, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachLine
            val lead = line.indexOfFirst { !it.isWhitespace() }
            if (trimmed.startsWith("#")) {
                spans += SyntaxSpan(lineStart + lead, lineStart + line.length, SyntaxToken.COMMENT)
                return@forEachLine
            }
            if (trimmed.startsWith("[")) {
                val inline = findInlineHash(line, lead)
                val end = if (inline >= 0) inline else line.length
                val section = line.substring(lead, end).trimEnd()
                if (section.isNotEmpty()) {
                    spans += SyntaxSpan(lineStart + lead, lineStart + lead + section.length, SyntaxToken.SECTION)
                }
                if (inline >= 0) spans += SyntaxSpan(lineStart + inline, lineStart + line.length, SyntaxToken.COMMENT)
                return@forEachLine
            }
            val equals = line.indexOf('=', lead)
            if (equals <= lead) return@forEachLine
            val key = line.substring(lead, equals).trimEnd()
            if (key.isNotEmpty()) {
                spans += SyntaxSpan(lineStart + lead, lineStart + lead + key.length, SyntaxToken.KEY)
            }
            var valueStart = equals + 1
            while (valueStart < line.length && (line[valueStart] == ' ' || line[valueStart] == '\t')) valueStart++
            if (valueStart >= line.length) return@forEachLine
            if (line[valueStart] == '#') {
                spans += SyntaxSpan(lineStart + valueStart, lineStart + line.length, SyntaxToken.COMMENT)
                return@forEachLine
            }
            val inline = findInlineHash(line, valueStart)
            val valueEnd = if (inline >= 0) inline else line.length
            val valuePart = line.substring(valueStart, valueEnd).trimEnd()
            if (valuePart.isNotEmpty() && !valuePart.startsWith("{") && !valuePart.startsWith("[")) {
                val token = when {
                    valuePart.startsWith("\"") || valuePart.startsWith("'") -> SyntaxToken.STRING
                    valuePart == "true" || valuePart == "false" -> SyntaxToken.KEYWORD
                    numberRegex.matches(valuePart) -> SyntaxToken.NUMBER
                    else -> SyntaxToken.STRING
                }
                spans += SyntaxSpan(lineStart + valueStart, lineStart + valueStart + valuePart.length, token)
            }
            if (inline >= 0) spans += SyntaxSpan(lineStart + inline, lineStart + line.length, SyntaxToken.COMMENT)
        }
        return spans
    }

    private fun propertiesSpans(text: String): List<SyntaxSpan> {
        val spans = ArrayList<SyntaxSpan>()
        forEachLine(text) { lineStart, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachLine
            val lead = line.indexOfFirst { !it.isWhitespace() }
            if (trimmed.startsWith("#") || trimmed.startsWith("!")) {
                spans += SyntaxSpan(lineStart + lead, lineStart + line.length, SyntaxToken.COMMENT)
                return@forEachLine
            }
            var separator = -1
            for (index in lead until line.length) {
                val ch = line[index]
                if (ch == '=' || ch == ':') {
                    separator = index
                    break
                }
            }
            if (separator <= lead) return@forEachLine
            val key = line.substring(lead, separator).trim()
            if (key.isNotEmpty()) {
                spans += SyntaxSpan(lineStart + lead, lineStart + lead + key.length, SyntaxToken.KEY)
            }
            var valueStart = separator + 1
            while (valueStart < line.length && (line[valueStart] == ' ' || line[valueStart] == '\t')) valueStart++
            val value = line.substring(valueStart).trimEnd()
            if (value.isNotEmpty()) {
                spans += SyntaxSpan(lineStart + valueStart, lineStart + valueStart + value.length, SyntaxToken.STRING)
            }
        }
        return spans
    }

    private inline fun forEachLine(text: String, block: (lineStart: Int, line: String) -> Unit) {
        var index = 0
        while (index <= text.length) {
            val nextBreak = text.indexOf('\n', index)
            val lineEnd = if (nextBreak < 0) text.length else nextBreak
            var contentEnd = lineEnd
            if (contentEnd > index && text[contentEnd - 1] == '\r') contentEnd--
            block(index, text.substring(index, contentEnd))
            if (nextBreak < 0) break
            index = nextBreak + 1
        }
    }
}
