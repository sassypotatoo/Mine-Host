package com.example.ui.motd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotdBuilderLogicTest {

    @Test
    fun parsesLegacyColorStyleAndResetCodes() {
        val chars = MotdBuilderLogic.parse("§a§lHi §r§cThere")
        assertEquals("Hi There", MotdBuilderLogic.displayText(chars))
        val greenBold = MotdStyle(color = 'a', bold = true)
        assertEquals(greenBold, chars[0].style)
        assertEquals(greenBold, chars[1].style)
        val red = MotdStyle(color = 'c')
        assertEquals(red, chars[3].style)
        assertEquals(red, chars[7].style)
    }

    @Test
    fun colorCodeClearsFlagsAndStyleCodeSetsOneFlag() {
        val chars = MotdBuilderLogic.parse("§l§oA§b§nB")
        assertEquals(MotdStyle(bold = true, italic = true), chars[0].style)
        assertEquals(MotdStyle(color = 'b', underline = true), chars[1].style)
    }

    @Test
    fun parsesAmpersandAndUppercaseCodes() {
        val chars = MotdBuilderLogic.parse("&A&LB")
        assertEquals("B", MotdBuilderLogic.displayText(chars))
        assertEquals(MotdStyle(color = 'a', bold = true), chars[0].style)
    }

    @Test
    fun parsesAllFlagCodesInModelOrder() {
        val chars = MotdBuilderLogic.parse("§l§o§n§m§kX")
        val style = chars.single().style
        assertTrue(style.bold)
        assertTrue(style.italic)
        assertTrue(style.underline)
        assertTrue(style.strikethrough)
        assertTrue(style.obfuscated)
        assertNull(style.color)
    }

    @Test
    fun newlineEscapesAndCarriageReturnAndInvalidSequences() {
        val chars = MotdBuilderLogic.parse("§aA\\nB\\NC\r§z§")
        assertEquals("A\nB\nC§z§", MotdBuilderLogic.displayText(chars))
        val newline = chars.first { it.char == '\n' }
        assertEquals(MotdStyle(color = 'a'), newline.style)
        assertEquals(MotdStyle(color = 'a'), chars[2].style)
    }

    @Test
    fun serializeRoundTripsAndResetsOnNewline() {
        // F1.m resets its current style after emitting a newline, so following styled chars re-emit codes.
        val chars = MotdBuilderLogic.parse("§a§lGreen\nPlain")
        assertEquals("§a§lGreen\n§a§lPlain", MotdBuilderLogic.serialize(chars))
        // A reset before the newline makes the following text default, so no codes are re-emitted.
        val reset = MotdBuilderLogic.parse("§a§lGreen§r\nPlain")
        assertEquals("§a§lGreen\nPlain", MotdBuilderLogic.serialize(reset))
    }

    @Test
    fun serializeAddsOnlyNewFlagsWhenColorMatches() {
        val chars = listOf(
            MotdChar('A', MotdStyle(color = 'a', bold = true)),
            MotdChar('B', MotdStyle(color = 'a', bold = true, italic = true)),
        )
        assertEquals("§a§lA§oB", MotdBuilderLogic.serialize(chars))
        val chars2 = listOf(
            MotdChar('A', MotdStyle(color = 'a', bold = true)),
            MotdChar('B', MotdStyle(color = 'a', italic = true)),
        )
        // Removing bold forces a color reset prefix rather than a delta.
        assertEquals("§a§lA§a§oB", MotdBuilderLogic.serialize(chars2))
    }

    @Test
    fun serializeUsesResetWhenColorIsNullAfterColorChange() {
        val chars = listOf(
            MotdChar('A', MotdStyle(color = 'a')),
            MotdChar('B', MotdStyle(color = null)),
        )
        assertEquals("§aA§rB", MotdBuilderLogic.serialize(chars))
    }

    @Test
    fun serializeFlagOrderIsLonmk() {
        val style = MotdStyle(obfuscated = true, strikethrough = true, underline = true, italic = true, bold = true)
        assertEquals("§l§o§n§m§kX", MotdBuilderLogic.serialize(listOf(MotdChar('X', style))))
    }

    @Test
    fun normalizeKeepsOneNewlineAnd120CharsWithoutCountingExtraNewlines() {
        val raw = "A\n\n\n" + "B".repeat(130)
        val normalized = MotdBuilderLogic.parseAndNormalize(raw)
        assertEquals("A\n", MotdBuilderLogic.displayText(normalized).take(2))
        assertEquals(120, normalized.size)
        val newlineCount = normalized.count { it.char == '\n' }
        assertEquals(1, newlineCount)
        // 1 'A' + newline + 118 B's = 120.
        assertEquals(118, normalized.count { it.char == 'B' })
    }

    @Test
    fun advancedTextCapsAt400BeforeParsing() {
        val raw = "§a" + "X".repeat(500)
        val state = MotdBuilderLogic.applyAdvancedText(raw)
        assertEquals(120, state.chars.size)
        assertNull(state.pendingStyle)
        // 400 raw chars = 2 code chars + 398 X's, normalized to 120 X's.
        assertTrue(state.chars.all { it.style.color == 'a' })
        assertEquals(120, MotdBuilderLogic.serialize(state.chars).removePrefix("§a").length)
    }

    @Test
    fun countShowsSingleLineAndMultiLineWarnings() {
        val short = MotdBuilderLogic.parse("hello")
        val shortCount = MotdBuilderLogic.count(short)
        assertEquals("5/45", shortCount.label)
        assertFalse(shortCount.warning)

        val lines = MotdBuilderLogic.parse("A".repeat(45) + "\n" + "B".repeat(46))
        val linesCount = MotdBuilderLogic.count(lines)
        assertEquals("Line 1: 45/45  Line 2: 46/45", linesCount.label)
        assertTrue(linesCount.warning)
    }

    @Test
    fun colorSelectionAppliesToRangeButSkipsNewlines() {
        val state = MotdEditorState(MotdBuilderLogic.parse("AB\nCD"))
        val result = MotdBuilderLogic.colorSelection(state, 0, 5, 'c')
        assertTrue(result.appliedToRange)
        assertNull(result.state.pendingStyle)
        assertEquals(MotdStyle(color = 'c'), result.state.chars[0].style)
        assertEquals(MotdStyle(color = 'c'), result.state.chars[1].style)
        assertEquals(MotdStyle.Default, result.state.chars[2].style)
        assertEquals('\n', result.state.chars[2].char)
        assertEquals(MotdStyle(color = 'c'), result.state.chars[3].style)
    }

    @Test
    fun colorSelectionOnCollapsedCursorStoresPendingWithoutChangingText() {
        val state = MotdEditorState(MotdBuilderLogic.parse("ABC"))
        val result = MotdBuilderLogic.colorSelection(state, 1, 1, 'e')
        assertFalse(result.appliedToRange)
        assertEquals(MotdEditorState(chars = state.chars, pendingStyle = MotdStyle(color = 'e'), pendingIndex = 1), result.state)
    }

    @Test
    fun styleToggleTurnsOnOrOffBasedOnWholeSelection() {
        val base = MotdEditorState(MotdBuilderLogic.parse("§lAB"))
        // All selected already bold -> toggles off.
        val off = MotdBuilderLogic.styleSelection(base, 0, 2, 'l')
        assertFalse(off.state.chars.any { it.style.bold })
        // Mixed selection -> toggles on.
        val mixed = MotdEditorState(MotdBuilderLogic.parse("§lA§rB"))
        val on = MotdBuilderLogic.styleSelection(mixed, 0, 2, 'l')
        assertTrue(on.state.chars.all { it.style.bold })
    }

    @Test
    fun resetSelectionRestoresDefaultStyleIncludingPending() {
        val state = MotdEditorState(MotdBuilderLogic.parse("§c§lA"))
        val ranged = MotdBuilderLogic.styleSelection(state, 0, 1, 'r')
        assertEquals(MotdStyle.Default, ranged.state.chars.single().style)
        val pendingState = MotdEditorState(chars = state.chars, pendingStyle = MotdStyle(color = 'c'), pendingIndex = 0)
        val pending = MotdBuilderLogic.styleSelection(pendingState, 0, 0, 'r')
        assertEquals(MotdStyle.Default, pending.state.pendingStyle)
    }

    @Test
    fun cursorStyleUsesPendingThenPreviousThenFirstThenDefault() {
        val state = MotdEditorState(
            chars = MotdBuilderLogic.parse("§aA§bB"),
            pendingStyle = MotdStyle(color = 'e'),
            pendingIndex = 1,
        )
        assertEquals(MotdStyle(color = 'e'), MotdBuilderLogic.cursorStyle(state, 1))
        assertEquals(MotdStyle(color = 'b'), MotdBuilderLogic.cursorStyle(state, 2))
        assertEquals(MotdStyle(color = 'a'), MotdBuilderLogic.cursorStyle(state, 3))
        assertEquals(MotdStyle(color = 'a'), MotdBuilderLogic.cursorStyle(state, 99))
        assertEquals(MotdStyle.Default, MotdBuilderLogic.cursorStyle(MotdEditorState(), 0))
    }

    @Test
    fun selectedStyleForRangeUsesCharAtSelectionStartOrDefault() {
        val state = MotdEditorState(MotdBuilderLogic.parse("§aAB§cC"))
        assertEquals(MotdStyle(color = 'a'), MotdBuilderLogic.selectedStyle(state, 0, 2))
        assertEquals(MotdStyle(color = 'c'), MotdBuilderLogic.selectedStyle(state, 2, 3))
        assertEquals(MotdStyle.Default, MotdBuilderLogic.selectedStyle(state, 9, 10))
    }

    @Test
    fun flagCheckIncludesNewlineCharsInRange() {
        // F1.K: an actual newline carries the current style until reset.
        val current = MotdEditorState(MotdBuilderLogic.parse("§lA\nB"))
        assertTrue(MotdBuilderLogic.hasFlagForSelection(current, 0, 2, 'l'))
        assertTrue(MotdBuilderLogic.hasFlagForSelection(current, 1, 2, 'l'))
        // Reset before the newline gives it the Default style.
        val reset = MotdEditorState(MotdBuilderLogic.parse("§lA§r\nB"))
        assertFalse(MotdBuilderLogic.hasFlagForSelection(reset, 0, 2, 'l'))
        assertTrue(MotdBuilderLogic.hasFlagForSelection(reset, 0, 1, 'l'))
        assertFalse(MotdBuilderLogic.hasFlagForSelection(reset, 1, 2, 'l'))
    }

    @Test
    fun selectionChangeClearsPendingOnlyWhenStartMoves() {
        val state = MotdEditorState(
            chars = MotdBuilderLogic.parse("ABC"),
            pendingStyle = MotdStyle(color = 'a'),
            pendingIndex = 1,
        )
        assertEquals(state, MotdBuilderLogic.onSelectionChanged(state, 1))
        assertNull(MotdBuilderLogic.onSelectionChanged(state, 2).pendingStyle)
    }

    @Test
    fun typingWithPendingStyleInsertsAndAdvancesPending() {
        val state = MotdEditorState(
            chars = MotdBuilderLogic.parse("AB"),
            pendingStyle = MotdStyle(color = 'e'),
            pendingIndex = 1,
        )
        val result = MotdBuilderLogic.applyTextChange(state, "AXB", 1, 0, 1)
        assertEquals("AXB", MotdBuilderLogic.displayText(result.state.chars))
        assertEquals(MotdStyle(color = 'e'), result.state.chars[1].style)
        assertEquals(MotdStyle(color = 'e'), result.state.pendingStyle)
        assertEquals(2, result.state.pendingIndex)
    }

    @Test
    fun typingInheritsStyleFromPreviousFirstRemovedOrDefault() {
        val styled = MotdEditorState(MotdBuilderLogic.parse("§aAB§cCD"))
        // Insert at end inherits previous char (C, red).
        val end = MotdBuilderLogic.applyTextChange(styled, "ABCDE", 4, 0, 1)
        assertEquals(MotdStyle(color = 'c'), end.state.chars[4].style)
        // Replace B at index 1 inherits removed char B (green).
        val replaced = MotdBuilderLogic.applyTextChange(styled, "AXCD", 1, 1, 1)
        assertEquals(MotdStyle(color = 'a'), replaced.state.chars[1].style)
        // Insert at 0 inherits first char style (green).
        val start = MotdBuilderLogic.applyTextChange(styled, "XABCD", 0, 0, 1)
        assertEquals(MotdStyle(color = 'a'), start.state.chars[0].style)
        // Empty document -> default.
        val empty = MotdBuilderLogic.applyTextChange(MotdEditorState(), "X", 0, 0, 1)
        assertEquals(MotdStyle.Default, empty.state.chars.single().style)
    }

    @Test
    fun typingClearsPendingWhenInsertedStyleDiffers() {
        val state = MotdEditorState(
            chars = MotdBuilderLogic.parse("§aA"),
            pendingStyle = MotdStyle(color = 'e'),
            pendingIndex = 1,
        )
        // Typing at index 1 uses pending (same) -> pending kept.
        val kept = MotdBuilderLogic.applyTextChange(state, "AX", 1, 0, 1)
        assertEquals(MotdStyle(color = 'e'), kept.state.pendingStyle)
        // Typing at index 0 is not at pendingIndex -> insertStyle = first char 'a', clears pending.
        val cleared = MotdBuilderLogic.applyTextChange(state, "XA", 0, 0, 1)
        assertNull(cleared.state.pendingStyle)
        assertEquals(MotdStyle(color = 'a'), cleared.state.chars[0].style)
    }

    @Test
    fun positionalFallbackReindexesStylesWhenCharsShorterThanRemovedRange() {
        val state = MotdEditorState(chars = listOf(MotdChar('A', MotdStyle(color = 'a'))))
        // Simulates the watcher receiving start=0, count=3 while only 1 char is tracked.
        val result = MotdBuilderLogic.applyTextChange(state, "§c§lXYZ", 0, 3, 7)
        val displayed = MotdBuilderLogic.displayText(result.state.chars)
        assertTrue(displayed.startsWith("§c§l"))
        // Positional styles: index 0 keeps old green, rest default.
        assertEquals(MotdStyle(color = 'a'), result.state.chars[0].style)
        assertEquals(MotdStyle.Default, result.state.chars[1].style)
    }

    @Test
    fun extraNewlinesAreStrippedAndSelectionIndicesReported() {
        val state = MotdEditorState(MotdBuilderLogic.parse("AB"))
        val result = MotdBuilderLogic.applyTextChange(state, "A\n\nB", 1, 0, 2)
        assertEquals("A\nB", MotdBuilderLogic.displayText(result.state.chars))
        assertEquals(listOf(2), result.removedNewlineIndices)
    }

    @Test
    fun extraNewlineRemovalUsesNestedEditSemanticsForPending() {
        val state = MotdEditorState(
            chars = MotdBuilderLogic.parse("AB"),
            pendingStyle = MotdStyle(color = 'c'),
            pendingIndex = 1,
        )
        // Inserting two newlines at pending index uses pending style for both newlines.
        val result = MotdBuilderLogic.applyTextChange(state, "A\n\nB", 1, 0, 2)
        assertEquals("A\nB", MotdBuilderLogic.displayText(result.state.chars))
        // Nested delete removed second newline (style = pending, since both inherited pending), so pending survived.
        assertEquals(MotdStyle(color = 'c'), result.state.pendingStyle)
    }

    @Test
    fun diffReturnsWatcherStyleStartCountAfter() {
        assertEquals(Triple(1, 0, 1), MotdBuilderLogic.diff("AB", "AXB"))
        assertEquals(Triple(1, 1, 1), MotdBuilderLogic.diff("AB", "AX"))
        assertEquals(Triple(0, 1, 0), MotdBuilderLogic.diff("AB", "B"))
        assertEquals(Triple(2, 0, 1), MotdBuilderLogic.diff("AB", "ABC"))
    }

    @Test
    fun displayFromMotdStripsCodesAndNormalizes() {
        assertEquals("Hello\nWorld", MotdBuilderLogic.displayTextFromMotd("§aHello\n\n§bWorld"))
        assertEquals("", MotdBuilderLogic.displayTextFromMotd(null))
    }
}
