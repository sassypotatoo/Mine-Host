package com.example.ui.screens.files

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.files.FilePreview
import com.example.files.FilePresentation
import com.example.files.FileTextSearch
import com.example.files.ShareFileProvider
import com.example.files.SyntaxToken
import com.example.ui.components.AnvilDialog
import com.example.ui.theme.AnvilColors
import com.example.ui.theme.AnvilNotoSansBold
import com.example.ui.theme.AnvilSpaceGrotesk
import com.example.ui.theme.AnvilThemeTokens
import java.io.File
import java.util.Locale

/**
 * Recovered Anvil file preview: text with syntax/search highlighting, optional in-place editing
 * with unsaved-change guard, image preview, and honest error states. Gzipped logs are shown as
 * their bounded newest tail (the service decompresses and marks truncation).
 */
@Composable
fun FilePreviewScreen(
    viewModel: MainViewModel,
    serverId: String,
    relativePath: String,
    onBack: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val state by viewModel.filePreview.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val density = LocalDensity.current

    LaunchedEffect(serverId, relativePath) {
        viewModel.openFilePreview(relativePath, serverId)
    }
    DisposableEffect(serverId, relativePath) {
        onDispose { viewModel.closeFilePreview(serverId) }
    }

    val current = state?.takeIf { it.serverId == serverId && it.relativePath == relativePath }
    val preview = current?.preview
    val textPreview = preview as? FilePreview.Text
    val displayName = preview?.name ?: relativePath.substringAfterLast('/')
    val isLogGzip = FilePresentation.isLogGzip(displayName)
    val readOnly = textPreview != null && FilePresentation.isReadOnlyTextFile(textPreview.name)
    val editable = textPreview != null &&
        FilePresentation.isEditableTextFile(textPreview.name) &&
        !textPreview.truncated
    val truncatedRegular = textPreview?.truncated == true && !isLogGzip
    val logTailNote = "This log is long. Showing the newest part.\n\n"
    val displayedText = when {
        textPreview == null || truncatedRegular -> ""
        isLogGzip && textPreview.truncated -> logTailNote + textPreview.content
        else -> textPreview.content
    }

    var editing by remember(serverId, relativePath) { mutableStateOf(false) }
    var originalText by remember(serverId, relativePath) { mutableStateOf("") }
    var editText by remember(serverId, relativePath) { mutableStateOf("") }
    var saving by remember(serverId, relativePath) { mutableStateOf(false) }
    var showDiscard by remember(serverId, relativePath) { mutableStateOf(false) }
    var pendingBack by remember(serverId, relativePath) { mutableStateOf(false) }
    var query by remember(serverId, relativePath) { mutableStateOf("") }
    var matchIndex by remember(serverId, relativePath) { mutableStateOf(0) }

    val dirty = editing && editText != originalText
    val activeContent = if (editing) editText else displayedText
    val matches = remember(activeContent, query, editing) {
        if (query.isBlank()) emptyList() else FileTextSearch.findMatches(activeContent, query)
    }
    val safeIndex = if (matches.isEmpty()) -1 else matchIndex.coerceIn(0, matches.lastIndex)

    LaunchedEffect(query) {
        matchIndex = 0
    }

    val textScroll = rememberScrollState()
    val editScroll = rememberScrollState()
    LaunchedEffect(safeIndex, query, editing) {
        if (safeIndex in matches.indices) {
            val line = FileTextSearch.lineAt(activeContent, matches[safeIndex].start)
            val lineHeightPx = with(density) { 18.sp.toPx() }
            val target = (line * lineHeightPx - lineHeightPx * 4f).coerceAtLeast(0f).toInt()
            if (editing) editScroll.animateScrollTo(target) else textScroll.animateScrollTo(target)
        }
    }

    BackHandler(enabled = editing) {
        if (dirty) {
            pendingBack = false
            showDiscard = true
        } else {
            editing = false
        }
    }

    val handleBack: () -> Unit = {
        if (editing && dirty) {
            pendingBack = true
            showDiscard = true
        } else {
            onBack()
        }
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(colors.card)
                .padding(start = 8.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clickable(onClick = handleBack)
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_arrow_back),
                    contentDescription = "Back",
                    tint = colors.primaryText,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp, end = 8.dp),
            ) {
                Text(
                    text = displayName,
                    style = TextStyle(
                        fontFamily = AnvilSpaceGrotesk,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                    ),
                    color = colors.contrast,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when {
                    editing -> if (dirty) "Unsaved changes" else "Editing"
                    preview != null -> {
                        val ext = displayName.substringAfterLast('.', "").uppercase(Locale.ROOT)
                            .ifBlank { "File" }
                        val sizeLabel = Formatter.formatShortFileSize(context, preview.size)
                        val third = if (readOnly) "Read only" else relativeTime(preview.lastModified)
                        "$ext · $sizeLabel · $third"
                    }
                    else -> ""
                }
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = TextStyle(
                            fontFamily = AnvilSpaceGrotesk,
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        ),
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
            }
            if (preview != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .padding(end = 4.dp)
                        .clickable {
                            val file = viewModel.resolveServerFile(serverId, relativePath)
                            if (file == null) {
                                Toast.makeText(context, "File is no longer available", Toast.LENGTH_SHORT).show()
                            } else {
                                runCatching { ShareFileProvider.createShareIntent(context, file) }
                                    .onSuccess { intent ->
                                        context.startActivity(Intent.createChooser(intent, "Share ${preview.name}"))
                                    }
                                    .onFailure {
                                        Toast.makeText(context, "Unable to share this file", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        }
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_share),
                        contentDescription = "Share",
                        tint = colors.primaryText,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (editable && !editing) {
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .background(colors.button, RoundedCornerShape(17.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(17.dp))
                        .clickable {
                            originalText = textPreview?.content.orEmpty()
                            editText = originalText
                            editing = true
                        }
                        .padding(start = 12.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_edit),
                        contentDescription = null,
                        tint = colors.primaryText,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Edit",
                        style = TextStyle(
                            fontFamily = AnvilSpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                        ),
                        color = colors.primaryText,
                    )
                }
            }
            if (editing) {
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clickable {
                            if (dirty) {
                                pendingBack = false
                                showDiscard = true
                            } else {
                                editing = false
                            }
                        }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        style = TextStyle(
                            fontFamily = AnvilSpaceGrotesk,
                            fontWeight = FontWeight.Normal,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                        ),
                        color = colors.secondaryText,
                    )
                }
                val saveEnabled = dirty && !saving
                Row(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .height(34.dp)
                        .alpha(if (saveEnabled) 1f else 0.5f)
                        .background(colors.accent, RoundedCornerShape(17.dp))
                        .clickable(enabled = saveEnabled) {
                            saving = true
                            val submitted = editText
                            viewModel.savePreviewText(relativePath, submitted, serverId) { saved ->
                                saving = false
                                if (saved) {
                                    originalText = submitted
                                    editing = false
                                }
                            }
                        }
                        .padding(start = 12.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_check),
                        contentDescription = null,
                        tint = colors.background,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Save",
                        style = TextStyle(
                            fontFamily = AnvilSpaceGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                        ),
                        color = colors.background,
                    )
                }
            }
        }

        if (textPreview != null && !truncatedRegular) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card)
                    .padding(start = 16.dp, end = 12.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .background(colors.button, RoundedCornerShape(38.dp))
                        .border(1.dp, colors.border, RoundedCornerShape(38.dp))
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_search),
                        contentDescription = null,
                        tint = colors.secondaryText,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search in file…",
                                style = TextStyle(
                                    fontFamily = AnvilSpaceGrotesk,
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                ),
                                color = colors.secondaryText,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it.replace("\n", "") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = AnvilSpaceGrotesk,
                                fontSize = 14.sp,
                                lineHeight = 18.sp,
                                color = colors.primaryText,
                            ),
                            cursorBrush = SolidColor(colors.accent),
                        )
                    }
                }
                if (query.isNotBlank() && matches.isNotEmpty()) {
                    Text(
                        text = "${safeIndex + 1}/${matches.size}",
                        style = TextStyle(
                            fontFamily = AnvilNotoSansBold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        ),
                        color = colors.secondaryText,
                        modifier = Modifier.padding(start = 10.dp),
                    )
                }
                if (query.isNotBlank()) {
                    val navEnabled = matches.isNotEmpty()
                    Box(
                        modifier = Modifier
                            .padding(start = 2.dp)
                            .size(36.dp)
                            .alpha(if (navEnabled) 1f else 0.4f)
                            .clickable(enabled = navEnabled) {
                                matchIndex = FileTextSearch.stepMatch(safeIndex, -1, matches.size)
                            }
                            .padding(7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_arrow_up),
                            contentDescription = "Previous match",
                            tint = colors.primaryText,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .alpha(if (navEnabled) 1f else 0.4f)
                            .clickable(enabled = navEnabled) {
                                matchIndex = FileTextSearch.stepMatch(safeIndex, 1, matches.size)
                            }
                            .padding(7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_arrow_down),
                            contentDescription = "Next match",
                            tint = colors.primaryText,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = colors.border)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            when {
                current == null || current.loading -> {
                    CircularProgressIndicator(color = colors.accent)
                }
                current?.error != null -> {
                    Text(
                        text = current?.error.orEmpty(),
                        style = TextStyle(
                            fontFamily = AnvilSpaceGrotesk,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                        ),
                        color = colors.secondaryText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
                textPreview != null -> {
                    if (truncatedRegular) {
                        val kb = (textPreview.size / 1024L).coerceAtLeast(1L)
                        Text(
                            text = "File too large to preview ($kb KB)\n\nMaximum preview size is 512 KB.",
                            style = TextStyle(
                                fontFamily = AnvilSpaceGrotesk,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                            ),
                            color = colors.secondaryText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    } else if (editing) {
                        val transformation = remember(editText, matches, safeIndex, query, colors, displayName) {
                            highlightTransformation(
                                fileName = displayName,
                                matches = matches,
                                currentIndex = safeIndex,
                                colors = colors,
                                searchActive = query.isNotBlank(),
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(editScroll),
                        ) {
                            BasicTextField(
                                value = editText,
                                onValueChange = { editText = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                enabled = !saving,
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = colors.primaryText,
                                ),
                                cursorBrush = SolidColor(colors.accent),
                                visualTransformation = transformation,
                            )
                        }
                    } else {
                        val annotated = remember(activeContent, query, matches, safeIndex, colors, displayName) {
                            buildHighlightedText(
                                text = activeContent,
                                fileName = displayName,
                                matches = matches,
                                currentIndex = safeIndex,
                                colors = colors,
                                searchActive = query.isNotBlank(),
                            )
                        }
                        Box(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(textScroll),
                        ) {
                            SelectionContainer {
                                Text(
                                    text = annotated,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        color = colors.primaryText,
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                )
                            }
                        }
                    }
                }
                preview is FilePreview.Image -> {
                    val bitmap = remember(preview.file.absolutePath, preview.lastModified) {
                        runCatching { decodeSampledBitmap(preview.file, 2048) }.getOrNull()
                    }
                    if (bitmap != null) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Preview of ${preview.name}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        Text(
                            text = "Failed to load image",
                            style = TextStyle(
                                fontFamily = AnvilSpaceGrotesk,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                            ),
                            color = colors.secondaryText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    }
                }
                else -> {
                    Text(
                        text = "Preview not available for this file type",
                        style = TextStyle(
                            fontFamily = AnvilSpaceGrotesk,
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
                        ),
                        color = colors.secondaryText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    )
                }
            }
        }
    }

    if (showDiscard) {
        AnvilDialog(
            title = "Discard changes?",
            message = "Your edits to this file haven't been saved.",
            confirmLabel = "Discard",
            onConfirm = {
                showDiscard = false
                editing = false
                editText = originalText
                if (pendingBack) {
                    pendingBack = false
                    onBack()
                }
            },
            dismissLabel = "Keep editing",
            onDismiss = {
                showDiscard = false
                pendingBack = false
            },
            onDismissRequest = {
                showDiscard = false
                pendingBack = false
            },
            destructive = true,
        )
    }
}

private fun buildHighlightedText(
    text: String,
    fileName: String,
    matches: List<com.example.files.TextMatch>,
    currentIndex: Int,
    colors: AnvilColors,
    searchActive: Boolean,
): AnnotatedString = buildAnnotatedString {
    append(text)
    for (span in FileTextSearch.syntaxSpans(fileName, text)) {
        val start = span.start.coerceIn(0, text.length)
        val end = span.end.coerceIn(start, text.length)
        if (end <= start) continue
        val color = when (span.token) {
            SyntaxToken.COMMENT -> colors.syntaxComment
            SyntaxToken.KEY -> colors.syntaxKey
            SyntaxToken.KEYWORD -> colors.syntaxKeyword
            SyntaxToken.NUMBER -> colors.syntaxNumber
            SyntaxToken.SECTION -> colors.syntaxSection
            SyntaxToken.STRING -> colors.syntaxString
        }
        addStyle(SpanStyle(color = color), start, end)
    }
    if (searchActive) {
        matches.forEachIndexed { index, match ->
            val start = match.start.coerceIn(0, text.length)
            val end = match.end.coerceIn(start, text.length)
            if (end <= start) return@forEachIndexed
            val background = if (index == currentIndex) {
                colors.accent.copy(alpha = 0.4f)
            } else {
                colors.highlightTint
            }
            addStyle(SpanStyle(background = background), start, end)
        }
    }
}

private fun highlightTransformation(
    fileName: String,
    matches: List<com.example.files.TextMatch>,
    currentIndex: Int,
    colors: AnvilColors,
    searchActive: Boolean,
): VisualTransformation = VisualTransformation { text ->
    TransformedText(
        buildHighlightedText(
            text = text.text,
            fileName = fileName,
            matches = matches,
            currentIndex = currentIndex,
            colors = colors,
            searchActive = searchActive,
        ),
        OffsetMapping.Identity,
    )
}

private fun relativeTime(timestamp: Long): String =
    DateUtils.getRelativeTimeSpanString(
        timestamp,
        System.currentTimeMillis(),
        60_000L,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()

private fun decodeSampledBitmap(file: File, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeFile(file.absolutePath, options)
}
