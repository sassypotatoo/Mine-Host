package com.example.ui.console

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.server.ServerStatus
import com.example.server.logs.ConsoleHistoryStore
import com.example.server.logs.ConsoleLevelFilter
import com.example.server.logs.ConsoleLogLine
import com.example.server.logs.ConsoleLogParser
import com.example.server.logs.LogLevel
import com.example.server.logs.LogShareUploader
import com.example.ui.components.AnvilShareLogsDialog
import com.example.ui.theme.AnvilNotoSansBold
import com.example.ui.theme.AnvilSpaceGrotesk
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.launch

data class QuickCommandChip(
    val label: String,
    val command: String,
    @DrawableRes val iconRes: Int,
    val danger: Boolean = false,
)

val anvilQuickCommands: List<QuickCommandChip> = listOf(
    QuickCommandChip("/stop", "stop", R.drawable.anvil_ic_stop_solid, danger = true),
    QuickCommandChip("/help", "help", R.drawable.anvil_ic_document),
    QuickCommandChip("/list", "list", R.drawable.anvil_ic_logs),
    QuickCommandChip("/op", "op ", R.drawable.anvil_ic_shield),
    QuickCommandChip("/kick", "kick ", R.drawable.anvil_ic_logout),
    QuickCommandChip("/ban", "ban ", R.drawable.anvil_ic_skull),
    QuickCommandChip("/say", "say ", R.drawable.anvil_ic_chat),
    QuickCommandChip("/time day", "time set day", R.drawable.anvil_ic_clock),
    QuickCommandChip("/time night", "time set night", R.drawable.anvil_ic_clock),
    QuickCommandChip("/weather clear", "weather clear", R.drawable.anvil_ic_bolt),
    QuickCommandChip("/tp", "tp ", R.drawable.anvil_ic_arrow_forward),
)

private data class FilterPillSpec(
    val filter: ConsoleLevelFilter,
    val label: String,
    @DrawableRes val iconRes: Int,
)

private val filterPillSpecs = listOf(
    FilterPillSpec(ConsoleLevelFilter.ALL, "All", R.drawable.anvil_ic_logs),
    FilterPillSpec(ConsoleLevelFilter.INFO, "Info", R.drawable.anvil_ic_chat),
    FilterPillSpec(ConsoleLevelFilter.WARN, "Warnings", R.drawable.anvil_ic_warning),
    FilterPillSpec(ConsoleLevelFilter.ERROR, "Errors", R.drawable.anvil_ic_error),
    FilterPillSpec(ConsoleLevelFilter.DEBUG, "Debug", R.drawable.anvil_ic_info),
)

/**
 * Recovered Anvil Logs screen (fragment_logs.xml + LogsFragment.smali + LV1 helpers):
 * - centered "— LIVE OUTPUT —" header with search/share actions,
 * - expandable find bar (match count + level filter pills with counts),
 * - quick command chips (hidden while search is open),
 * - player/history suggestion chips,
 * - level-coloured log rows with click-to-copy and search highlight,
 * - empty states, clear-filters action and jump-to-latest pill,
 * - command input with history popup and send button,
 * - real mclo.gs log upload with recovered share dialog.
 *
 * MineHost extensions kept explicit: optional clear/export actions (H2/H3 diagnostic log
 * retention) render as an extra action row above the input, matching existing MineHost
 * backend capabilities without altering Anvil's live console controls.
 */
@Composable
fun AnvilConsole(
    serverId: String,
    logs: List<String>,
    status: ServerStatus,
    playerNames: List<String>,
    onSendCommand: (String) -> Unit,
    modifier: Modifier = Modifier,
    commandPlaceholder: String = "Enter command…",
    canSendCommandsOverride: Boolean? = null,
    onClearLogs: (() -> Unit)? = null,
    onExportLogs: (() -> Unit)? = null,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val historyStore = remember(context) { ConsoleHistoryStore(context) }
    val shareUploader = remember { LogShareUploader() }

    val canSendCommands = canSendCommandsOverride ?: (
        status == ServerStatus.ONLINE || status == ServerStatus.WORLD_PROVISIONALLY_LOADED
        )

    val parsedLogs = remember(logs) { ConsoleLogParser.parseLines(logs) }
    val levelCounts = remember(parsedLogs) { ConsoleLogParser.countByLevel(parsedLogs) }

    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selectedLevel by remember { mutableStateOf(ConsoleLevelFilter.ALL) }
    var command by remember { mutableStateOf("") }
    var history by remember { mutableStateOf(historyStore.load()) }
    var showHistory by remember { mutableStateOf(false) }
    var shareUploading by remember { mutableStateOf(false) }
    var shareUrl by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()
    val inputFocusRequester = remember { FocusRequester() }

    val visibleLogs = remember(parsedLogs, selectedLevel, query) {
        ConsoleLogParser.filter(parsedLogs, selectedLevel, query)
    }
    val filtersActive = query.isNotBlank() || selectedLevel != ConsoleLevelFilter.ALL
    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }
    val nearBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) true else {
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
                lastVisible >= total - 1 - 21 || lastVisible < 0
            }
        }
    }

    var previousLogCount by remember { mutableStateOf(logs.size) }
    LaunchedEffect(logs.size, visibleLogs.size) {
        if (logs.size > previousLogCount && visibleLogs.isNotEmpty() && nearBottom) {
            listState.animateScrollToItem(visibleLogs.lastIndex)
        }
        previousLogCount = logs.size
    }

    val suggestions = remember(command, playerNames, history, searchOpen) {
        if (searchOpen || command.isBlank()) {
            emptyList()
        } else {
            val trimmedStart = command.trimStart()
            val players = ConsoleLogParser.playerSuggestions(trimmedStart, playerNames)
            val playerPrefix = if (trimmedStart.contains(' ')) {
                trimmedStart.substringBeforeLast(' ').trimEnd() + " "
            } else {
                trimmedStart.trimEnd() + " "
            }
            val playerCompletions = players.map { name -> playerPrefix + name }
            val historyMatches = ConsoleLogParser.historySuggestions(trimmedStart, history)
            (playerCompletions + historyMatches).distinct().take(8)
        }
    }

    fun openSearch() {
        searchOpen = true
    }

    fun closeSearch() {
        searchOpen = false
        query = ""
        selectedLevel = ConsoleLevelFilter.ALL
    }

    fun resetFilters() {
        query = ""
        selectedLevel = ConsoleLevelFilter.ALL
    }

    fun fillCommand(text: String) {
        command = text
        focusManager.clearFocus()
        scope.launch {
            runCatching { inputFocusRequester.requestFocus() }
        }
    }

    fun submitCommand(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        if (!canSendCommands) {
            Toast.makeText(context, "Server not running", Toast.LENGTH_SHORT).show()
            return
        }
        val updated = historyStore.add(trimmed)
        history = updated
        onSendCommand(trimmed)
        command = ""
        showHistory = false
        if (visibleLogs.isNotEmpty()) {
            scope.launch { listState.animateScrollToItem(visibleLogs.lastIndex) }
        }
    }

    fun startShare() {
        if (logs.isEmpty()) {
            Toast.makeText(context, "No logs to share", Toast.LENGTH_SHORT).show()
            return
        }
        if (shareUploading) return
        shareUploading = true
        scope.launch {
            val result = shareUploader.upload(logs)
            shareUploading = false
            result.onSuccess { link -> shareUrl = link }
                .onFailure { error ->
                    val detail = error.message?.takeIf { it.isNotBlank() } ?: "unknown error"
                    Toast.makeText(context, "Upload failed: $detail", Toast.LENGTH_LONG).show()
                }
        }
    }

    Column(modifier = modifier.fillMaxSize().background(colors.background)) {
        // ---- top border + LIVE OUTPUT header ----
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
        Spacer(Modifier.height(8.dp))
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Text(
                text = "— LIVE OUTPUT —",
                modifier = Modifier.align(Alignment.Center),
                style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp, letterSpacing = 1.2.sp),
                color = colors.primaryText,
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeaderIconButton(
                    iconRes = if (searchOpen) R.drawable.anvil_ic_close else R.drawable.anvil_ic_search,
                    contentDescription = if (searchOpen) "Close search" else "Search console",
                    tint = if (searchOpen) colors.accent else colors.secondaryText,
                    modifier = Modifier.padding(end = 4.dp),
                    onClick = { if (searchOpen) closeSearch() else openSearch() },
                )
                HeaderIconButton(
                    iconRes = R.drawable.anvil_ic_share,
                    contentDescription = "Share logs",
                    tint = colors.primaryText,
                    enabled = !shareUploading,
                    modifier = Modifier.alpha(if (shareUploading) 0.4f else 1f),
                    onClick = { startShare() },
                )
            }
        }
        DashedDivider(
            color = colors.contrast.copy(alpha = 0.3f),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )

        // ---- find bar ----
        if (searchOpen) {
            Column(
                modifier = Modifier.fillMaxWidth().background(colors.card).padding(vertical = 8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f).height(40.dp),
                        singleLine = true,
                        textStyle = AnvilTextStyles.Body.copy(fontSize = 14.sp, color = colors.primaryText),
                        cursorBrush = SolidColor(colors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        decorationBox = { innerTextField ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(38.dp))
                                    .background(colors.button)
                                    .border(1.dp, colors.border, RoundedCornerShape(38.dp))
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.anvil_ic_search),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = colors.secondaryText,
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.weight(1f)) {
                                    if (query.isEmpty()) {
                                        Text(
                                            text = "Search console…",
                                            style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                                            color = colors.secondaryText,
                                            maxLines = 1,
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        },
                    )
                    if (query.isNotBlank()) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = ConsoleLogParser.lineCountLabel(visibleLogs.size),
                            style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = colors.secondaryText,
                            maxLines = 1,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 4.dp),
                ) {
                    filterPillSpecs.forEach { spec ->
                        val count = ConsoleLogParser.pillCount(spec.filter, parsedLogs, levelCounts)
                        if (spec.filter == ConsoleLevelFilter.DEBUG && count == 0 && selectedLevel != ConsoleLevelFilter.DEBUG) {
                            return@forEach
                        }
                        LevelFilterPill(
                            spec = spec,
                            count = count,
                            selected = selectedLevel == spec.filter,
                            onClick = { selectedLevel = spec.filter },
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }
            }
        }

        // ---- command chips (hidden while search open) ----
        if (!searchOpen) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.card)
                    .padding(top = 8.dp, bottom = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 6.dp, end = 6.dp),
                ) {
                    anvilQuickCommands.forEach { chip ->
                        QuickCommandChipView(
                            chip = chip,
                            enabled = true,
                            onClick = { fillCommand(chip.command) },
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }
                Box(
                    modifier = Modifier.padding(top = 6.dp).fillMaxWidth().height(1.dp).background(colors.contrast.copy(alpha = 0.15f)),
                )
            }
        }

        // ---- log list + empty state + jump pill ----
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (visibleLogs.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        painter = painterResource(
                            if (filtersActive) R.drawable.anvil_ic_close else R.drawable.anvil_ic_chat,
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = colors.secondaryText,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (filtersActive) "No lines match" else "Start a server to see its output here",
                        style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                        color = colors.secondaryText,
                        textAlign = TextAlign.Center,
                    )
                    if (filtersActive) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Clear filters",
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { resetFilters() }
                                .padding(8.dp),
                            style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp),
                            color = colors.accent,
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(8.dp),
                ) {
                    items(visibleLogs) { line ->
                        AnvilLogRow(
                            line = line,
                            query = query,
                            onCopy = {
                                clipboardManager.setText(AnnotatedString(line.raw))
                                Toast.makeText(context, "Line copied", Toast.LENGTH_SHORT).show()
                            },
                        )
                    }
                }
            }
            if (visibleLogs.isNotEmpty() && canScrollForward) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.cardElevated)
                        .border(1.dp, colors.border, RoundedCornerShape(50))
                        .clickable {
                            scope.launch { listState.animateScrollToItem(visibleLogs.lastIndex) }
                        }
                        .padding(start = 12.dp, end = 14.dp)
                        .height(36.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_arrow_downward),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.accent,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Latest",
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp),
                        color = colors.primaryText,
                    )
                }
            }
        }

        // ---- suggestion chips ----
        if (suggestions.isNotEmpty() && !searchOpen) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 4.dp, bottom = 2.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                suggestions.forEach { suggestion ->
                    Box(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(colors.highlightTint)
                            .border(1.dp, colors.accent, RoundedCornerShape(50))
                            .clickable { fillCommand(suggestion) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = suggestion,
                            style = AnvilTextStyles.BodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                            color = colors.accent,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // ---- MineHost extension: clear/export actions (documented) ----
        if (onClearLogs != null || onExportLogs != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onClearLogs != null) {
                    Text(
                        text = "Clear",
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onClearLogs)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp),
                        color = colors.secondaryText,
                    )
                }
                if (onExportLogs != null) {
                    Text(
                        text = "Clear & Export…",
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onExportLogs)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }

        // ---- command input row ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 0.dp)
                .padding(bottom = 12.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.card)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "/",
                style = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp),
                color = colors.accent,
                modifier = Modifier.padding(end = 4.dp),
            )
            BasicTextField(
                value = command,
                onValueChange = { command = it; showHistory = false },
                modifier = Modifier.weight(1f).height(44.dp).focusRequester(inputFocusRequester),
                singleLine = true,
                textStyle = AnvilTextStyles.Body.copy(fontSize = 15.sp, color = colors.contrast),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submitCommand(command) }),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (command.isEmpty()) {
                            Text(
                                text = commandPlaceholder,
                                style = AnvilTextStyles.Body.copy(fontSize = 15.sp),
                                color = colors.secondaryText.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (history.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(width = 40.dp, height = 44.dp)
                        .clip(CircleShape)
                        .clickable { showHistory = !showHistory },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_clock),
                        contentDescription = "Recent commands",
                        modifier = Modifier.size(20.dp),
                        tint = colors.secondaryText,
                    )
                }
            }
            val sendEnabled = command.isNotBlank()
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 44.dp)
                    .clip(CircleShape)
                    .clickable(enabled = sendEnabled) { submitCommand(command) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_send),
                    contentDescription = "Send command",
                    modifier = Modifier.size(22.dp).alpha(if (command.isBlank()) 0.4f else 1f),
                    tint = colors.accent,
                )
            }
        }
    }

    // ---- history popup overlay ----
    if (showHistory && history.isNotEmpty()) {
        AnvilHistoryPopup(
            history = history,
            onSelect = { item ->
                showHistory = false
                fillCommand(item)
            },
            onClear = {
                historyStore.clear()
                history = emptyList()
                showHistory = false
            },
            onDismiss = { showHistory = false },
        )
    }

    shareUrl?.let { link ->
        AnvilShareLogsDialog(url = link, onDismiss = { shareUrl = null })
    }
}

@Composable
private fun HeaderIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = tint.copy(alpha = if (enabled) 1f else 0.4f),
        )
    }
}

@Composable
private fun DashedDivider(
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.height(2.dp)) {
        val dash = 4.dp.toPx()
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2f),
            end = Offset(size.width, size.height / 2f),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), 0f),
        )
    }
}

@Composable
private fun LevelFilterPill(
    spec: FilterPillSpec,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(50)
    val foreground = if (selected) colors.accent else colors.secondaryText
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.accent.copy(alpha = 0.1f) else colors.button)
            .border(
                BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) colors.accent else colors.border),
                shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(spec.iconRes),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = foreground,
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = spec.label,
            style = AnvilTextStyles.CardTitle.copy(
                fontFamily = AnvilSpaceGrotesk,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = foreground,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 22.dp)
                .clip(shape)
                .background(if (selected) colors.accent else colors.border)
                .padding(horizontal = 7.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = ConsoleLogParser.formatPillCount(count),
                style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = if (selected) colors.background else colors.secondaryText,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuickCommandChipView(
    chip: QuickCommandChip,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(8.dp)
    val accent = if (chip.danger) colors.danger else colors.secondaryText
    Row(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(if (chip.danger) colors.danger.copy(alpha = 0.15f) else colors.card)
            .border(0.5.dp, if (chip.danger) colors.danger.copy(alpha = 0.47f) else colors.border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(start = 10.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(chip.iconRes),
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = accent.copy(alpha = if (enabled) 1f else 0.4f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = chip.label,
            style = AnvilTextStyles.Body.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                letterSpacing = 0.24.sp,
            ),
            color = accent.copy(alpha = if (enabled) 1f else 0.4f),
            maxLines = 1,
        )
    }
}

@Composable
private fun AnvilLogRow(
    line: ConsoleLogLine,
    query: String,
    onCopy: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val levelColor = when (line.level) {
        LogLevel.INFO -> colors.secondaryText
        LogLevel.WARN -> colors.warn
        LogLevel.ERROR -> colors.danger
        LogLevel.DEBUG -> colors.accent
    }
    val iconRes = when (line.level) {
        LogLevel.INFO -> R.drawable.anvil_ic_chat
        LogLevel.WARN -> R.drawable.anvil_ic_warning
        LogLevel.ERROR -> R.drawable.anvil_ic_error
        LogLevel.DEBUG -> R.drawable.anvil_ic_info
    }
    val shape = RoundedCornerShape(8.dp)
    val hasContainer = line.level != LogLevel.INFO
    val containerModifier = if (hasContainer) {
        Modifier
            .clip(shape)
            .background(levelColor.copy(alpha = 0.10f))
            .border(1.dp, levelColor, shape)
    } else {
        Modifier
    }
    val message = remember(line.message, query) {
        if (query.isBlank()) AnnotatedString(line.message)
        else buildAnnotatedString {
            append(line.message)
            ConsoleLogParser.highlightRanges(line.message, query).forEach { range ->
                if (range.first >= 0 && range.last < line.message.length) {
                    addStyle(
                        SpanStyle(background = colors.accent.copy(alpha = 0x55 / 255f)),
                        range.first,
                        range.last + 1,
                    )
                }
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .then(containerModifier)
            .clickable(onClick = onCopy)
            .padding(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp).padding(top = 1.dp),
            tint = levelColor,
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(modifier = Modifier.padding(bottom = 2.dp)) {
                if (line.timestamp.isNotEmpty()) {
                    Text(
                        text = line.timestamp,
                        style = AnvilTextStyles.BodySmall.copy(
                            fontFamily = AnvilNotoSansBold,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                        ),
                        color = levelColor,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = line.level.name,
                    style = AnvilTextStyles.BodySmall.copy(
                        fontFamily = AnvilNotoSansBold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                    ),
                    color = levelColor,
                )
            }
            Text(
                text = message,
                style = AnvilTextStyles.BodySmall.copy(
                    fontFamily = AnvilNotoSansBold,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                ),
                color = colors.contrast,
            )
        }
    }
}

@Composable
private fun AnvilHistoryPopup(
    history: List<String>,
    onSelect: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.cardElevated)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Recent commands",
                        modifier = Modifier.weight(1f),
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp, letterSpacing = 0.72.sp),
                        color = colors.secondaryText,
                    )
                    Text(
                        text = "Clear",
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClear)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp),
                        color = colors.accent,
                    )
                }
                history.take(50).forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clickable { onSelect(item) }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_clock),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = colors.secondaryText,
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = item,
                            style = AnvilTextStyles.Body.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                            ),
                            color = colors.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
