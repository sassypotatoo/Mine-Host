package com.example.ui.motd

/**
 * Pure MOTD editor model and rules ported from Anvil's recovered Y1.O1 / Y1.F1 / Y1.N1 / Y1.M1 /
 * Y1.I1 / Y1.K1 / Y1.L1 / Y1.a0 behavior. No Android types so it runs as a JVM unit test.
 */
data class MotdStyle(
    val color: Char? = null,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val obfuscated: Boolean = false,
) {
    fun hasFlag(code: Char): Boolean = when (code.lowercaseChar()) {
        'l' -> bold
        'o' -> italic
        'n' -> underline
        'm' -> strikethrough
        'k' -> obfuscated
        else -> false
    }

    fun withFlag(code: Char, enabled: Boolean): MotdStyle = when (code.lowercaseChar()) {
        'l' -> copy(bold = enabled)
        'o' -> copy(italic = enabled)
        'n' -> copy(underline = enabled)
        'm' -> copy(strikethrough = enabled)
        'k' -> copy(obfuscated = enabled)
        else -> this
    }

    fun withColor(code: Char?): MotdStyle = copy(color = code)

    companion object {
        val Default = MotdStyle()
        val STYLE_CODES: List<Char> = listOf('l', 'o', 'n', 'm', 'k')
    }
}

data class MotdChar(
    val char: Char,
    val style: MotdStyle,
)

data class MotdEditorState(
    val chars: List<MotdChar> = emptyList(),
    val pendingStyle: MotdStyle? = null,
    val pendingIndex: Int = -1,
)

data class MotdCount(
    val label: String,
    val warning: Boolean,
)

data class SelectionResult(
    val state: MotdEditorState,
    val appliedToRange: Boolean,
)

data class TextChangeResult(
    val state: MotdEditorState,
    /** Extra-newline deletions in the order they were removed, each index relative to the text at that step. */
    val removedNewlineIndices: List<Int>,
)

data class MotdColorOption(val code: Char, val label: String, val argb: Long)

data class MotdStyleOption(val code: Char, val label: String)

object MotdBuilderLogic {
    const val MAX_STYLED_CHARS = 120
    const val MAX_ADVANCED_CHARS = 400
    const val MAX_LINE_CHARS = 45
    const val MAX_LINES = 2

    val COLORS: List<MotdColorOption> = listOf(
        MotdColorOption('0', "Black", 0xFF000000L),
        MotdColorOption('1', "Dark Blue", 0xFF0000AAL),
        MotdColorOption('2', "Dark Green", 0xFF00AA00L),
        MotdColorOption('3', "Dark Aqua", 0xFF00AAAAL),
        MotdColorOption('4', "Dark Red", 0xFFAA0000L),
        MotdColorOption('5', "Dark Purple", 0xFFAA00AAL),
        MotdColorOption('6', "Gold", 0xFFFFAA00L),
        MotdColorOption('7', "Gray", 0xFFAAAAAAL),
        MotdColorOption('8', "Dark Gray", 0xFF555555L),
        MotdColorOption('9', "Blue", 0xFF5555FFL),
        MotdColorOption('a', "Green", 0xFF55FF55L),
        MotdColorOption('b', "Aqua", 0xFF55FFFFL),
        MotdColorOption('c', "Red", 0xFFFF5555L),
        MotdColorOption('d', "Light Purple", 0xFFFF55FFL),
        MotdColorOption('e', "Yellow", 0xFFFFFF55L),
        MotdColorOption('f', "White", 0xFFFFFFFFL),
    )

    val STYLE_OPTIONS: List<MotdStyleOption> = listOf(
        MotdStyleOption('l', "Bold"),
        MotdStyleOption('o', "Italic"),
        MotdStyleOption('n', "Underline"),
        MotdStyleOption('m', "Strikethrough"),
        MotdStyleOption('k', "Obfuscated"),
        MotdStyleOption('r', "Reset"),
    )

    fun colorArgb(code: Char): Long =
        COLORS.firstOrNull { it.code == code.lowercaseChar() }?.argb ?: 0xFFFFFFFFL

    /** F1.K: parse legacy § / & codes, literal \n / \N newlines, skip \r, keep invalid pairs literal. */
    fun parse(text: String): List<MotdChar> {
        val out = ArrayList<MotdChar>(text.length)
        var current = MotdStyle.Default
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            val next = if (i + 1 < text.length) text[i + 1].lowercaseChar() else null
            if ((ch == '§' || ch == '&') && next != null) {
                if (isColorCode(next)) {
                    current = MotdStyle(color = next)
                    i += 2
                    continue
                }
                if (next in "lonmk") {
                    current = current.withFlag(next, true)
                    i += 2
                    continue
                }
                if (next == 'r') {
                    current = MotdStyle.Default
                    i += 2
                    continue
                }
            }
            if (ch == '\\' && next == 'n') {
                out.add(MotdChar('\n', current))
                i += 2
                continue
            }
            i += 1
            if (ch == '\r') {
                continue
            }
            out.add(MotdChar(ch, current))
        }
        return out
    }

    private fun isColorCode(c: Char): Boolean = c in '0'..'9' || c in 'a'..'f'

    /** N1.k: at most one newline and at most 120 kept chars (including the first newline). */
    fun normalize(chars: List<MotdChar>): List<MotdChar> {
        val out = ArrayList<MotdChar>(chars.size.coerceAtMost(MAX_STYLED_CHARS))
        var newlines = 0
        var kept = 0
        for (c in chars) {
            if (c.char == '\n') {
                newlines += 1
                if (newlines >= MAX_LINES) continue
            }
            kept += 1
            if (kept > MAX_STYLED_CHARS) continue
            out.add(c)
        }
        return out
    }

    fun parseAndNormalize(text: String): List<MotdChar> = normalize(parse(text))

    /** F1.m: serialize styles back to § codes. */
    fun serialize(chars: List<MotdChar>): String {
        val sb = StringBuilder(chars.size * 2)
        var current = MotdStyle.Default
        for (c in chars) {
            if (c.char == '\n') {
                sb.append('\n')
                current = MotdStyle.Default
                continue
            }
            val style = c.style
            if (style != current) {
                val sameColor = style.color == current.color
                val removesFlag = MotdStyle.STYLE_CODES.any { code ->
                    current.hasFlag(code) && !style.hasFlag(code)
                }
                if (sameColor && !removesFlag) {
                    appendNewFlags(sb, style, current)
                } else {
                    sb.append('§')
                    sb.append(style.color ?: 'r')
                    current = MotdStyle.Default
                    appendNewFlags(sb, style, current)
                }
            }
            sb.append(c.char)
            current = style
        }
        return sb.toString()
    }

    private fun appendNewFlags(sb: StringBuilder, style: MotdStyle, current: MotdStyle) {
        for (code in MotdStyle.STYLE_CODES) {
            if (style.hasFlag(code) && !current.hasFlag(code)) {
                sb.append('§').append(code)
            }
        }
    }

    /** F1.N: plain text shown in the styled editor. */
    fun displayText(chars: List<MotdChar>): String = buildString(chars.size) {
        for (c in chars) append(c.char)
    }

    fun displayTextFromMotd(motd: String?): String =
        if (motd.isNullOrEmpty()) "" else displayText(parseAndNormalize(motd))

    fun initialState(initialMotd: String?): MotdEditorState =
        MotdEditorState(chars = if (initialMotd.isNullOrEmpty()) emptyList() else parseAndNormalize(initialMotd))

    /** Initial advanced color-code field value. */
    fun initialAdvancedText(initialMotd: String?): String =
        serialize(initialState(initialMotd).chars)

    /** N1.m: char count label and whether any line exceeds 45 chars. */
    fun count(chars: List<MotdChar>): MotdCount {
        val lengths = ArrayList<Int>(2)
        var length = 0
        for (c in chars) {
            if (c.char == '\n') {
                lengths.add(length)
                length = 0
            } else {
                length += 1
            }
        }
        lengths.add(length)
        val label = if (lengths.size == 1) {
            "${lengths[0]}/$MAX_LINE_CHARS"
        } else {
            lengths.mapIndexed { index, len -> "Line ${index + 1}: $len/$MAX_LINE_CHARS" }
                .joinToString("  ")
        }
        return MotdCount(label = label, warning = lengths.any { it > MAX_LINE_CHARS })
    }

    /** N1.i: style used when inserting at a collapsed cursor. */
    fun cursorStyle(state: MotdEditorState, selectionStart: Int): MotdStyle {
        val pending = state.pendingStyle
        if (pending != null && selectionStart == state.pendingIndex) return pending
        val chars = state.chars
        if (selectionStart > 0 && selectionStart <= chars.size) return chars[selectionStart - 1].style
        if (chars.isNotEmpty()) return chars[0].style
        return MotdStyle.Default
    }

    /** N1.l: style used to highlight swatches / style pills. */
    fun selectedStyle(state: MotdEditorState, selectionStart: Int, selectionEnd: Int): MotdStyle {
        if (selectionStart == selectionEnd) return cursorStyle(state, selectionStart)
        return state.chars.getOrNull(selectionStart)?.style ?: MotdStyle.Default
    }

    /** N1.h: whether every char in the selection has the flag (or cursor style does). */
    fun hasFlagForSelection(
        state: MotdEditorState,
        selectionStart: Int,
        selectionEnd: Int,
        code: Char,
    ): Boolean {
        val chars = state.chars
        val start = selectionStart.coerceIn(0, chars.size)
        val end = selectionEnd.coerceIn(0, chars.size)
        if (start == end) return cursorStyle(state, start).hasFlag(code)
        if (start > end) return true
        for (i in start until end) {
            if (!chars[i].style.hasFlag(code)) return false
        }
        return true
    }

    /** P1/n0 selection callback: clear pending style when selection start moves away. */
    fun onSelectionChanged(state: MotdEditorState, selectionStart: Int): MotdEditorState {
        val pending = state.pendingStyle ?: return state
        if (selectionStart != state.pendingIndex) return state.copy(pendingStyle = null)
        return state
    }

    /** N1.b: apply a style transform to the collapsed cursor (pending) or selected range. */
    fun applySelectionTransform(
        state: MotdEditorState,
        selectionStart: Int,
        selectionEnd: Int,
        transform: (MotdStyle) -> MotdStyle,
    ): SelectionResult {
        val chars = state.chars
        val start = selectionStart.coerceIn(0, chars.size)
        val end = selectionEnd.coerceIn(0, chars.size)
        if (start == end) {
            val pending = transform(cursorStyle(state, start))
            return SelectionResult(
                state = state.copy(pendingStyle = pending, pendingIndex = start),
                appliedToRange = false,
            )
        }
        val updated = chars.toMutableList()
        var i = start
        while (i < end) {
            val c = updated[i]
            if (c.char != '\n') {
                updated[i] = MotdChar(c.char, transform(c.style))
            }
            i += 1
        }
        return SelectionResult(
            state = state.copy(chars = updated, pendingStyle = null),
            appliedToRange = true,
        )
    }

    fun colorSelection(
        state: MotdEditorState,
        selectionStart: Int,
        selectionEnd: Int,
        colorCode: Char,
    ): SelectionResult = applySelectionTransform(state, selectionStart, selectionEnd) {
        it.withColor(colorCode)
    }

    fun styleSelection(
        state: MotdEditorState,
        selectionStart: Int,
        selectionEnd: Int,
        code: Char,
    ): SelectionResult {
        if (code == 'r') {
            return applySelectionTransform(state, selectionStart, selectionEnd) { MotdStyle.Default }
        }
        val wantEnabled = !hasFlagForSelection(state, selectionStart, selectionEnd, code)
        return applySelectionTransform(state, selectionStart, selectionEnd) {
            it.withFlag(code, wantEnabled)
        }
    }

    /**
     * M1.onTextChanged: incremental edit merge, with positional fallback when the tracked chars are
     * shorter than the removed range.
     */
    private fun applyOnTextChanged(
        chars: List<MotdChar>,
        pendingStyle: MotdStyle?,
        pendingIndex: Int,
        newText: CharSequence,
        start: Int,
        count: Int,
        after: Int,
    ): Triple<List<MotdChar>, MotdStyle?, Int> {
        if (chars.size < start + count) {
            val old = chars
            val reindexed = ArrayList<MotdChar>(newText.length)
            for (i in newText.indices) {
                reindexed.add(MotdChar(newText[i], old.getOrNull(i)?.style ?: MotdStyle.Default))
            }
            return Triple(reindexed, pendingStyle, pendingIndex)
        }
        val insertStyle = when {
            pendingStyle != null && start == pendingIndex && count == 0 -> pendingStyle
            count > 0 -> chars[start].style
            start > 0 -> chars[start - 1].style
            chars.isNotEmpty() -> chars[0].style
            else -> MotdStyle.Default
        }
        val updated = chars.toMutableList()
        repeat(count) {
            if (start < updated.size) updated.removeAt(start)
        }
        var i = 0
        while (i < after) {
            val at = (start + i).coerceAtMost(updated.size)
            updated.add(at, MotdChar(newText[start + i], insertStyle))
            i += 1
        }
        return if (pendingStyle != null && pendingStyle == insertStyle) {
            Triple(updated, pendingStyle, start + after)
        } else {
            Triple(updated, null, pendingIndex)
        }
    }

    /**
     * M1.onTextChanged + afterTextChanged for the styled editor: merges the edit then strips extra
     * newlines with the same nested deletion semantics (each delete is another one-char edit).
     */
    fun applyTextChange(
        state: MotdEditorState,
        newText: CharSequence,
        start: Int,
        count: Int,
        after: Int,
    ): TextChangeResult {
        var chars = state.chars
        var pendingStyle = state.pendingStyle
        var pendingIndex = state.pendingIndex
        run {
            val merged = applyOnTextChanged(chars, pendingStyle, pendingIndex, newText, start, count, after)
            chars = merged.first
            pendingStyle = merged.second
            pendingIndex = merged.third
        }
        val removed = ArrayList<Int>(0)
        while (true) {
            var firstNewline = -1
            for (i in chars.indices) {
                if (chars[i].char == '\n') {
                    firstNewline = i
                    break
                }
            }
            if (firstNewline < 0) break
            var secondNewline = -1
            for (i in (firstNewline + 1) until chars.size) {
                if (chars[i].char == '\n') {
                    secondNewline = i
                    break
                }
            }
            if (secondNewline < 0) break
            removed.add(secondNewline)
            val textAfterDelete = displayText(chars).removeRange(secondNewline, secondNewline + 1)
            val merged = applyOnTextChanged(
                chars = chars,
                pendingStyle = pendingStyle,
                pendingIndex = pendingIndex,
                newText = textAfterDelete,
                start = secondNewline,
                count = 1,
                after = 0,
            )
            chars = merged.first
            pendingStyle = merged.second
            pendingIndex = merged.third
        }
        return TextChangeResult(
            state = MotdEditorState(chars = chars, pendingStyle = pendingStyle, pendingIndex = pendingIndex),
            removedNewlineIndices = removed,
        )
    }

    /** Advanced color-code field edit: parse raw text up to 400 chars, normalize, clear pending. */
    fun applyAdvancedText(raw: String): MotdEditorState {
        val capped = raw.take(MAX_ADVANCED_CHARS)
        return MotdEditorState(chars = parseAndNormalize(capped), pendingStyle = null, pendingIndex = -1)
    }

    /** Index where the changed range starts/counts for a plain-text diff (TextWatcher semantics). */
    fun diff(oldText: String, newText: String): Triple<Int, Int, Int> {
        val minLen = minOf(oldText.length, newText.length)
        var prefix = 0
        while (prefix < minLen && oldText[prefix] == newText[prefix]) prefix += 1
        var suffix = 0
        while (suffix < minLen - prefix &&
            oldText[oldText.length - 1 - suffix] == newText[newText.length - 1 - suffix]
        ) {
            suffix += 1
        }
        return Triple(prefix, oldText.length - prefix - suffix, newText.length - prefix - suffix)
    }
}
