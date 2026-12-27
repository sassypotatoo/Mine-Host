package com.example.ui.motd

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AnvilSpaceGrotesk
import com.example.ui.theme.AnvilThemeTokens

/** Renders [chars] with the recovered Compose span equivalents of Anvil's ForegroundColorSpan/FontStyle/
 * UnderlineSpan/StrikethroughSpan/BackgroundColorSpan(obfuscated) styling. */
fun buildMotdAnnotatedString(chars: List<MotdChar>): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < chars.size) {
        val style = chars[i].style
        var j = i + 1
        while (j < chars.size && chars[j].style == style) j += 1
        val run = buildString(j - i) {
            for (k in i until j) append(chars[k].char)
        }
        withStyle(style.toSpanStyle()) { append(run) }
        i = j
    }
}

private fun MotdStyle.toSpanStyle(): SpanStyle = SpanStyle(
    color = color?.let { Color(MotdBuilderLogic.colorArgb(it)) } ?: Color.White,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    textDecoration = when {
        underline && strikethrough -> TextDecoration.combine(
            listOf(TextDecoration.Underline, TextDecoration.LineThrough)
        )
        underline -> TextDecoration.Underline
        strikethrough -> TextDecoration.LineThrough
        else -> TextDecoration.None
    },
    background = if (obfuscated) Color(0x40FFFFFF) else Color.Unspecified,
)

/**
 * Recovered Anvil MOTD builder (dialog_motd_builder.xml + view_motd_editor.xml + Y1.N1/H1).
 * Parent receives the serialized MOTD only on Apply; Cancel/dismiss discards the draft.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun AnvilMotdBuilderSheet(
    initialMotd: String?,
    onDismissRequest: () -> Unit,
    onApply: (String) -> Unit,
    isSleepMode: Boolean = false,
) {
    val colors = AnvilThemeTokens.colors
    val keyboardController = LocalSoftwareKeyboardController.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialState = remember { MotdBuilderLogic.initialState(initialMotd) }
    var state by remember { mutableStateOf(initialState) }
    var advancedText by remember { mutableStateOf(MotdBuilderLogic.initialAdvancedText(initialMotd)) }
    var advancedVisible by remember { mutableStateOf(false) }
    var editorValue by remember {
        mutableStateOf(
            TextFieldValue(
                annotatedString = buildMotdAnnotatedString(initialState.chars),
                selection = TextRange(initialState.chars.size),
            )
        )
    }

    fun updateEditor(
        newState: MotdEditorState,
        selectionStart: Int,
        selectionEnd: Int,
        composition: TextRange? = null,
    ) {
        state = newState
        val length = newState.chars.size
        editorValue = TextFieldValue(
            annotatedString = buildMotdAnnotatedString(newState.chars),
            selection = TextRange(
                selectionStart.coerceIn(0, length),
                selectionEnd.coerceIn(0, length),
            ),
            composition = composition,
        )
    }

    val count = MotdBuilderLogic.count(state.chars)
    val selectionStart = editorValue.selection.start.coerceIn(0, state.chars.size)
    val selectionEnd = editorValue.selection.end.coerceIn(0, state.chars.size)
    val selectedStyle = MotdBuilderLogic.selectedStyle(state, selectionStart, selectionEnd)

    val editorFontSize: TextUnit = if (isSleepMode) 14.sp else 16.sp
    val editorPadding: Dp = if (isSleepMode) 12.dp else 14.dp
    val swatchSize: Dp = if (isSleepMode) 28.dp else 36.dp
    val swatchPadding: Dp = if (isSleepMode) 4.dp else 6.dp
    val styleHeight: Dp = if (isSleepMode) 32.dp else 40.dp
    val styleHorizontalPadding: Dp = if (isSleepMode) 12.dp else 18.dp
    val styleSpacing: Dp = if (isSleepMode) 6.dp else 8.dp
    val styleFontSize: TextUnit = if (isSleepMode) 12.sp else 13.sp

    fun hideKeyboardOnEnter() {
        keyboardController?.hide()
    }

    val enterKeyHandler: (androidx.compose.ui.input.key.KeyEvent) -> Boolean = { event ->
        if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
            hideKeyboardOnEnter()
            true
        } else {
            false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = colors.background,
        contentColor = colors.contrast,
        tonalElevation = 0.dp,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFF606060)),
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.motd_builder_title),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                color = colors.contrast,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Default,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.motd_builder_subtitle),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                color = colors.secondaryText,
                fontSize = 14.sp,
                fontFamily = FontFamily.Default,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))

            BasicTextField(
                value = editorValue,
                onValueChange = { newValue ->
                    val oldText = MotdBuilderLogic.displayText(state.chars)
                    val incomingText = newValue.text
                    if (incomingText == oldText) {
                        val newState = MotdBuilderLogic.onSelectionChanged(state, newValue.selection.start)
                        state = newState
                        editorValue = TextFieldValue(
                            annotatedString = buildMotdAnnotatedString(newState.chars),
                            selection = newValue.selection,
                            composition = newValue.composition,
                        )
                    } else {
                        var newText = incomingText
                        var diff = MotdBuilderLogic.diff(oldText, newText)
                        var start = diff.first
                        var count = diff.second
                        var after = diff.third
                        val maxAllowed = MotdBuilderLogic.MAX_STYLED_CHARS
                        if (oldText.length - count + after > maxAllowed) {
                            val maxAfter = (maxAllowed - (oldText.length - count)).coerceAtLeast(0)
                            val clampedAfter = after.coerceAtMost(maxAfter)
                            val replacement = newText.substring(start, start + clampedAfter)
                            newText = oldText.removeRange(start, start + count)
                                .replaceRange(start, start, replacement)
                            diff = MotdBuilderLogic.diff(oldText, newText)
                            start = diff.first
                            count = diff.second
                            after = diff.third
                        }
                        val result = MotdBuilderLogic.applyTextChange(state, newText, start, count, after)
                        var newSelStart = newValue.selection.start
                        var newSelEnd = newValue.selection.end
                        for (index in result.removedNewlineIndices) {
                            if (newSelStart > index) newSelStart -= 1
                            if (newSelEnd > index) newSelEnd -= 1
                        }
                        val newState = result.state
                        state = newState
                        advancedText = MotdBuilderLogic.serialize(newState.chars)
                        updateEditor(newState, newSelStart, newSelEnd)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onPreviewKeyEvent(enterKeyHandler)
                    .background(Color(0xFF1E1E1E), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp))
                    .padding(editorPadding),
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = editorFontSize,
                    fontFamily = FontFamily.Monospace,
                ),
                cursorBrush = SolidColor(Color.White),
                minLines = 2,
                maxLines = 2,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { hideKeyboardOnEnter() }),
                decorationBox = { innerTextField ->
                    Box(Modifier.fillMaxWidth()) {
                        if (editorValue.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.motd_builder_editor_hint),
                                color = Color(0x80FFFFFF),
                                fontSize = editorFontSize,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                        innerTextField()
                    }
                },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.motd_builder_select_hint),
                    modifier = Modifier.weight(1f),
                    color = colors.secondaryText,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Default,
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = count.label,
                    color = if (count.warning) colors.danger else colors.secondaryText,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }

            if (!isSleepMode) {
                Text(
                    text = stringResource(R.string.motd_builder_colors_label),
                    modifier = Modifier.padding(top = 16.dp),
                    color = colors.contrast,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Default,
                    letterSpacing = 1.2.sp,
                )
            }
            Spacer(Modifier.height(if (isSleepMode) 10.dp else 8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.Start,
            ) {
                for (option in MotdBuilderLogic.COLORS) {
                    val selected = selectedStyle.color == option.code
                    Box(
                        modifier = Modifier
                            .padding(swatchPadding)
                            .size(swatchSize)
                            .clip(CircleShape)
                            .background(Color(option.argb))
                            .border(
                                width = if (selected) 3.dp else 2.dp,
                                color = if (selected) colors.accent else colors.border,
                                shape = CircleShape,
                            )
                            .semantics { contentDescription = option.label }
                            .clickable {
                                val result = MotdBuilderLogic.colorSelection(
                                    state = state,
                                    selectionStart = selectionStart,
                                    selectionEnd = selectionEnd,
                                    colorCode = option.code,
                                )
                                if (result.appliedToRange) {
                                    advancedText = MotdBuilderLogic.serialize(result.state.chars)
                                    updateEditor(result.state, selectionStart, selectionEnd)
                                } else {
                                    state = result.state
                                    updateEditor(result.state, selectionStart, selectionEnd)
                                }
                            },
                    )
                }
            }

            if (!isSleepMode) {
                Text(
                    text = stringResource(R.string.motd_builder_styles_label),
                    modifier = Modifier.padding(top = 16.dp),
                    color = colors.contrast,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Default,
                    letterSpacing = 1.2.sp,
                )
            }
            Spacer(Modifier.height(if (isSleepMode) 4.dp else 8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.Start,
            ) {
                for (option in MotdBuilderLogic.STYLE_OPTIONS) {
                    val selected = option.code != 'r' && MotdBuilderLogic.hasFlagForSelection(
                        state = state,
                        selectionStart = selectionStart,
                        selectionEnd = selectionEnd,
                        code = option.code,
                    )
                    val label = when (option.code) {
                        'l' -> stringResource(R.string.motd_style_bold)
                        'o' -> stringResource(R.string.motd_style_italic)
                        'n' -> stringResource(R.string.motd_style_underline)
                        'm' -> stringResource(R.string.motd_style_strikethrough)
                        'k' -> stringResource(R.string.motd_style_obfuscated)
                        else -> stringResource(R.string.motd_style_reset)
                    }
                    val pillShape = RoundedCornerShape(50)
                    val fontWeight = if (option.code == 'l') FontWeight.Bold else FontWeight.Normal
                    val fontStyle = if (option.code == 'o') FontStyle.Italic else FontStyle.Normal
                    val decoration = when (option.code) {
                        'n' -> TextDecoration.Underline
                        'm' -> TextDecoration.LineThrough
                        else -> TextDecoration.None
                    }
                    Box(
                        modifier = Modifier
                            .padding(end = styleSpacing)
                            .height(styleHeight)
                            .clip(pillShape)
                            .background(
                                if (selected) Color(0x1A4ADE80) else colors.button
                            )
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) Color(0xFF4ADE80) else colors.border,
                                shape = pillShape,
                            )
                            .clickable {
                                val result = MotdBuilderLogic.styleSelection(
                                    state = state,
                                    selectionStart = selectionStart,
                                    selectionEnd = selectionEnd,
                                    code = option.code,
                                )
                                if (result.appliedToRange) {
                                    advancedText = MotdBuilderLogic.serialize(result.state.chars)
                                    updateEditor(result.state, selectionStart, selectionEnd)
                                } else {
                                    state = result.state
                                    updateEditor(result.state, selectionStart, selectionEnd)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            modifier = Modifier.padding(horizontal = styleHorizontalPadding),
                            color = colors.contrast,
                            fontSize = styleFontSize,
                            fontWeight = fontWeight,
                            fontStyle = fontStyle,
                            textDecoration = decoration,
                            fontFamily = AnvilSpaceGrotesk,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (!isSleepMode) {
                Text(
                    text = stringResource(R.string.motd_builder_limit_hint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    color = colors.secondaryText,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Default,
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(
                    if (advancedVisible) R.string.motd_builder_advanced_hide
                    else R.string.motd_builder_advanced_show
                ),
                modifier = Modifier.clickable {
                    advancedVisible = !advancedVisible
                }.padding(vertical = 6.dp),
                color = colors.accent,
                fontSize = if (isSleepMode) 12.sp else 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Default,
            )

            if (advancedVisible) {
                Spacer(Modifier.height(4.dp))
                BasicTextField(
                    value = advancedText,
                    onValueChange = { raw ->
                        val capped = raw.take(MotdBuilderLogic.MAX_ADVANCED_CHARS)
                        advancedText = capped
                        val newState = MotdBuilderLogic.applyAdvancedText(capped)
                        updateEditor(newState, newState.chars.size, newState.chars.size)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent(enterKeyHandler)
                        .background(colors.button, RoundedCornerShape(12.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    textStyle = TextStyle(
                        color = colors.contrast,
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                    ),
                    cursorBrush = SolidColor(colors.contrast),
                    minLines = 2,
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { hideKeyboardOnEnter() }),
                    decorationBox = { innerTextField ->
                        Box(Modifier.fillMaxWidth()) {
                            if (advancedText.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.motd_builder_hint),
                                    color = colors.secondaryText,
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                            innerTextField()
                        }
                    },
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val shape = RoundedCornerShape(50)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(shape)
                        .background(colors.button)
                        .border(1.dp, colors.border, shape)
                        .clickable(onClick = onDismissRequest),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = colors.contrast,
                        fontSize = 15.sp,
                        fontFamily = AnvilSpaceGrotesk,
                        fontWeight = FontWeight.Normal,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .clip(shape)
                        .background(colors.accent)
                        .clickable {
                            onApply(MotdBuilderLogic.serialize(state.chars))
                            onDismissRequest()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.action_apply),
                        color = colors.background,
                        fontSize = 15.sp,
                        fontFamily = AnvilSpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
