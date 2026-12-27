package com.example.ui.screens.files

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.files.FileClipboard
import com.example.files.FileClipboardMode
import com.example.files.FileMeasure
import com.example.files.FilePresentation
import com.example.server.FileInfo
import com.example.ui.theme.AnvilSpaceGrotesk
import com.example.ui.theme.AnvilThemeTokens
import java.text.DateFormat
import java.util.Date

/** Shared recovered Anvil file browser components and sheets. */

private fun anvilStyle(size: Int, bold: Boolean = false, lineHeight: Int = 0): TextStyle = TextStyle(
    fontFamily = AnvilSpaceGrotesk,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = (if (lineHeight > 0) lineHeight else size + 4).sp,
)

/** Anvil sheet_file_* bottom sheet container (top corners 24dp, card background, no built-in handle). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileSheet(
    onDismissRequest: () -> Unit,
    fullHeight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        containerColor = colors.card,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (fullHeight) {
                        Modifier.fillMaxHeight(0.92f)
                    } else {
                        Modifier.verticalScroll(rememberScrollState())
                    }
                ),
            content = content,
        )
    }
}

@Composable
fun FileSheetHandle(bottomMargin: Dp = 18.dp) {
    val colors = AnvilThemeTokens.colors
    Column(Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(40.dp, 4.dp)
                .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
        )
        Spacer(Modifier.height(bottomMargin))
    }
}

@Composable
fun FileSheetHeader(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String?,
    bottomMargin: Dp = 20.dp,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, bottom = bottomMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.cardTinted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(24.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp),
        ) {
            Text(
                text = title,
                style = anvilStyle(20, bold = true, lineHeight = 24),
                color = colors.contrast,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = anvilStyle(12, lineHeight = 16),
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}

/** item_file_action_row */
@Composable
fun FileActionRow(
    @DrawableRes iconRes: Int,
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    tint: Color? = null,
    titleColor: Color? = null,
    enabled: Boolean = true,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint ?: colors.secondaryText,
            modifier = Modifier.size(22.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 20.dp),
        ) {
            Text(
                text = title,
                style = anvilStyle(15, lineHeight = 19),
                color = titleColor ?: colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = anvilStyle(12, lineHeight = 16),
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

/** item_filter_pill (sort and All subfolders filters). */
@Composable
fun FilePill(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    selectedColor: Color,
    selectedBackground: Color,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(50)
    val contentColor = if (selected) selectedColor else colors.secondaryText
    Row(
        modifier = Modifier
            .padding(end = 8.dp)
            .clip(shape)
            .background(if (selected) selectedBackground else colors.button)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) selectedColor else colors.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = anvilStyle(14, bold = true, lineHeight = 18),
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun FileSelectionPill(
    @DrawableRes iconRes: Int,
    label: String,
    danger: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(50)
    val contentColor = if (danger) colors.danger else colors.secondaryText
    Row(
        modifier = Modifier
            .padding(end = 8.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(shape)
            .background(colors.button)
            .border(1.dp, colors.border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            style = anvilStyle(14, bold = true, lineHeight = 18),
            color = contentColor,
            maxLines = 1,
        )
    }
}

/** fragment_files selection bar. */
@Composable
fun FileSelectionBar(
    selectedCount: Int,
    actionsEnabled: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onMove: () -> Unit,
    onZip: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.card)
            .padding(top = 8.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable(onClick = onClose)
                    .padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_close),
                    contentDescription = "Close selection",
                    tint = colors.primaryText,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = selectedCount.toString() + " selected",
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp),
                style = anvilStyle(16, bold = true, lineHeight = 20),
                color = colors.contrast,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .height(40.dp)
                    .clickable(onClick = onSelectAll)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Select all",
                    style = anvilStyle(14, bold = true, lineHeight = 18),
                    color = colors.accent,
                    maxLines = 1,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .horizontalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FileSelectionPill(R.drawable.anvil_ic_copy, "Copy", danger = false, enabled = actionsEnabled, onClick = onCopy)
            FileSelectionPill(R.drawable.anvil_ic_cut, "Cut", danger = false, enabled = actionsEnabled, onClick = onCut)
            FileSelectionPill(R.drawable.anvil_ic_folder_move, "Move to…", danger = false, enabled = actionsEnabled, onClick = onMove)
            FileSelectionPill(R.drawable.anvil_ic_archive, "Zip", danger = false, enabled = actionsEnabled, onClick = onZip)
            FileSelectionPill(R.drawable.anvil_ic_download, "Export", danger = false, enabled = actionsEnabled, onClick = onExport)
            FileSelectionPill(R.drawable.anvil_ic_trash, "Delete", danger = true, enabled = actionsEnabled, onClick = onDelete)
        }
    }
}

/** Breadcrumb trail used by the browser and the move sheet. Last crumb is accent and not clickable. */
@Composable
fun FileBreadcrumb(
    crumbs: List<Pair<String, String>>,
    onCrumbClick: (String) -> Unit,
    horizontalPadding: Dp = 16.dp,
    topPadding: Dp = 0.dp,
) {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = topPadding, bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            crumbs.forEachIndexed { index, (label, target) ->
                val last = index == crumbs.lastIndex
                if (index > 0) {
                    Text(
                        text = " › ",
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                        style = anvilStyle(13, lineHeight = 17),
                        color = colors.secondaryText,
                        maxLines = 1,
                    )
                }
                Text(
                    text = label,
                    modifier = Modifier
                        .then(
                            if (last) Modifier else Modifier.clickable { onCrumbClick(target) }
                        )
                        .padding(4.dp),
                    style = anvilStyle(13, lineHeight = 17),
                    color = if (last) colors.accent else colors.secondaryText,
                    maxLines = 1,
                )
            }
        }
    }
}

/** item_file row. */
@Composable
fun FileRow(
    file: FileInfo,
    selected: Boolean,
    selectionMode: Boolean,
    queryActive: Boolean,
    currentPath: String,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val kind = FilePresentation.visualKind(file, selected = selected)
    val resolvedIcon: Int
    val resolvedColor: Color
    when (kind) {
        com.example.files.FileVisualKind.SELECTED -> {
            resolvedIcon = R.drawable.anvil_ic_check_circle
            resolvedColor = colors.accent
        }
        com.example.files.FileVisualKind.SERVER_JAR -> {
            resolvedIcon = R.drawable.anvil_ic_server
            resolvedColor = colors.accent
        }
        com.example.files.FileVisualKind.FOLDER -> {
            resolvedIcon = R.drawable.anvil_ic_folder
            resolvedColor = colors.accent
        }
        com.example.files.FileVisualKind.ARCHIVE -> {
            resolvedIcon = R.drawable.anvil_ic_archive
            resolvedColor = colors.warn
        }
        com.example.files.FileVisualKind.IMAGE -> {
            resolvedIcon = R.drawable.anvil_ic_document
            resolvedColor = colors.warn
        }
        com.example.files.FileVisualKind.CONFIG -> {
            resolvedIcon = R.drawable.anvil_ic_cog
            resolvedColor = colors.fileConfig
        }
        com.example.files.FileVisualKind.LIBRARY -> {
            resolvedIcon = R.drawable.anvil_ic_stack
            resolvedColor = colors.danger
        }
        com.example.files.FileVisualKind.DEFAULT -> {
            resolvedIcon = R.drawable.anvil_ic_document
            resolvedColor = colors.secondaryText
        }
    }
    val relativeTime = DateUtils.getRelativeTimeSpanString(
        file.lastModified,
        System.currentTimeMillis(),
        60_000L,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
    val formattedSize = Formatter.formatShortFileSize(context, file.size)
    val subtitle = FilePresentation.subtitle(
        file = file,
        formattedSize = formattedSize,
        relativeTime = relativeTime,
        queryActive = queryActive,
        currentPath = currentPath,
    )
    val shape = RoundedCornerShape(12.dp)
    val cardColor = if (selected) lerp(colors.card, colors.accent, 0x1a / 255f) else colors.card
    val strokeColor = if (selected) colors.accent else colors.border
    val strokeWidth = if (selected) 1.5.dp else 1.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(shape)
            .background(cardColor)
            .border(strokeWidth, strokeColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(resolvedColor.copy(alpha = 0x28 / 255f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(resolvedIcon),
                contentDescription = null,
                tint = resolvedColor,
                modifier = Modifier.size(24.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 8.dp),
        ) {
            Text(
                text = file.name,
                style = anvilStyle(14, bold = true, lineHeight = 18),
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = anvilStyle(12, lineHeight = 16),
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (!selectionMode) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onMore)
                    .padding(6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_more_vert),
                    contentDescription = "More options",
                    tint = colors.secondaryText,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

/** Folder-only row for the move sheet (MineHost only lists names, so no metadata subtitle). */
@Composable
private fun FileMoveFolderRow(name: String, onClick: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.accent.copy(alpha = 0x28 / 255f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_folder),
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = name,
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
            style = anvilStyle(14, bold = true, lineHeight = 18),
            color = colors.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** item_file_quick_action */
@Composable
private fun FileQuickAction(
    @DrawableRes iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .widthIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.cardTinted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.contrast,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = label,
            modifier = Modifier.padding(top = 6.dp),
            style = anvilStyle(12, lineHeight = 16),
            color = colors.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** item_backup_row used for sheet_file_list rows and details rows. */
@Composable
fun FileInfoRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    trailingIconRes: Int? = null,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.cardTinted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 8.dp),
        ) {
            Text(
                text = title,
                style = anvilStyle(14, lineHeight = 18),
                color = colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = anvilStyle(12, lineHeight = 16),
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (trailingIconRes != null) {
            Icon(
                painter = painterResource(trailingIconRes),
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun FileStatusCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.border, shape),
        content = content,
    )
}

@Composable
fun FilesRunningBanner(message: String) {
    val colors = AnvilThemeTokens.colors
    FileStatusCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.background),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_warning),
                    contentDescription = null,
                    tint = colors.warn,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = message,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
                style = anvilStyle(12, lineHeight = 16),
                color = colors.secondaryText,
            )
        }
    }
}

/**
 * Honest indeterminate job card: MineHost operations expose one shared in-flight flag rather than
 * per-file progress or cancellation, so no percentage or cancel action is fabricated.
 */
@Composable
fun FilesJobCard() {
    val colors = AnvilThemeTokens.colors
    FileStatusCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 12.dp),
        ) {
            Text(
                text = "Working…",
                style = anvilStyle(13, bold = true, lineHeight = 17),
                color = colors.contrast,
                maxLines = 1,
            )
            Text(
                text = "This operation runs as one job; per-file progress isn't available.",
                modifier = Modifier.padding(top = 1.dp),
                style = anvilStyle(11, lineHeight = 14),
                color = colors.secondaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = colors.highlight,
                trackColor = colors.border,
            )
        }
    }
}

@Composable
fun FilesPasteCard(
    clipboard: FileClipboard,
    serverName: String?,
    enabled: Boolean,
    onPaste: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val firstPath = clipboard.relativePaths.firstOrNull().orEmpty()
    val firstName = firstPath.substringAfterLast('/')
    val titleItem = if (firstName.isNotBlank()) firstName else clipboard.relativePaths.size.toString() + " items"
    val title = if (clipboard.mode == FileClipboardMode.CUT) "Cut: " + titleItem else "Copied: " + titleItem
    val parent = firstPath.substringBeforeLast('/', "")
    val subtitle = "From " + folderDisplayPath(parent, serverName)
    FileStatusCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.background),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_copy),
                    contentDescription = null,
                    tint = colors.contrast,
                    modifier = Modifier.size(14.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Text(
                    text = title,
                    style = anvilStyle(13, bold = true, lineHeight = 17),
                    color = colors.contrast,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    modifier = Modifier.padding(top = 1.dp),
                    style = anvilStyle(11, lineHeight = 14),
                    color = colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val pasteShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .height(32.dp)
                    .alpha(if (enabled) 1f else 0.4f)
                    .clip(pasteShape)
                    .background(colors.accent)
                    .clickable(enabled = enabled, onClick = onPaste)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Paste here",
                    style = anvilStyle(12, bold = true, lineHeight = 16),
                    color = colors.background,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .padding(start = 4.dp)
                    .size(32.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onClear)
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_close),
                    contentDescription = "Clear clipboard",
                    tint = colors.secondaryText,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
fun FilesUndoCard(
    message: String,
    enabled: Boolean,
    onUndo: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    FileStatusCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.background),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_trash),
                    contentDescription = null,
                    tint = colors.danger,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = message,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
                style = anvilStyle(13, bold = true, lineHeight = 17),
                color = colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val buttonShape = RoundedCornerShape(16.dp)
            Box(
                modifier = Modifier
                    .padding(start = 8.dp)
                    .height(32.dp)
                    .alpha(if (enabled) 1f else 0.4f)
                    .clip(buttonShape)
                    .background(colors.button)
                    .border(1.dp, colors.border, buttonShape)
                    .clickable(enabled = enabled, onClick = onUndo)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Undo",
                    style = anvilStyle(12, bold = true, lineHeight = 16),
                    color = colors.primaryText,
                    maxLines = 1,
                )
            }
        }
    }
}

/** folderDisplayPath / p0: server display name, optionally prefixed with the current relative path. */
fun folderDisplayPath(relativePath: String, serverName: String?): String {
    val name = serverName?.takeIf { it.isNotBlank() }
    if (relativePath.isBlank()) return name ?: "Home"
    return if (name != null) name + "/" + relativePath else relativePath
}

private fun fileDate(timestamp: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestamp))

private fun sheetIconFor(file: FileInfo, serverJar: Boolean): Int {
    if (serverJar) return R.drawable.anvil_ic_server
    if (file.isDirectory) return R.drawable.anvil_ic_folder
    val ext = FilePresentation.extension(file.name)
    return when {
        FilePresentation.isExtractableArchive(file.name) -> R.drawable.anvil_ic_archive
        ext in setOf("json5", "yaml", "toml", "json", "conf", "yml", "ini", "cfg", "properties", "mcmeta") -> R.drawable.anvil_ic_cog
        ext in setOf("lock", "pid", "lck", "jar", "dat", "so") -> R.drawable.anvil_ic_stack
        else -> R.drawable.anvil_ic_document
    }
}

private data class QuickAction(
    @DrawableRes val iconRes: Int,
    val label: String,
    val onClick: () -> Unit,
)

@Composable
private fun FileGroupDivider() {
    val colors = AnvilThemeTokens.colors
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border),
        )
        Spacer(Modifier.height(6.dp))
    }
}

/** sheet_file_actions (w0). */
@Composable
fun FileActionSheet(
    file: FileInfo,
    serverJar: Boolean,
    onDismiss: () -> Unit,
    onExport: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onMove: () -> Unit,
    onShare: () -> Unit,
    onZip: () -> Unit,
    onExtractHere: () -> Unit,
    onExtractTo: () -> Unit,
    onRename: () -> Unit,
    onSelect: () -> Unit,
    onDetails: () -> Unit,
    onClear: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val iconRes = sheetIconFor(file, serverJar)
    val subtitle = if (file.isDirectory) {
        FilePresentation.itemCountLabel(file.childCount) + " · " + fileDate(file.lastModified)
    } else {
        Formatter.formatShortFileSize(context, file.size) + " · " + fileDate(file.lastModified)
    }
    val extractable = !file.isDirectory && FilePresentation.isExtractableArchive(file.name)
    val quickActions = if (serverJar) {
        emptyList()
    } else {
        val list = mutableListOf(
            QuickAction(R.drawable.anvil_ic_download, "Export", onExport),
            QuickAction(R.drawable.anvil_ic_copy, "Copy", onCopy),
            QuickAction(R.drawable.anvil_ic_cut, "Cut", onCut),
            QuickAction(R.drawable.anvil_ic_folder_move, "Move", onMove),
        )
        if (file.isDirectory) {
            list.add(QuickAction(R.drawable.anvil_ic_archive, "Zip", onZip))
        } else {
            list.add(QuickAction(R.drawable.anvil_ic_share, "Share", onShare))
        }
        list
    }
    FileSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 16.dp),
        ) {
            FileSheetHandle()
            FileSheetHeader(iconRes = iconRes, title = file.name, subtitle = subtitle)
            if (quickActions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    quickActions.forEachIndexed { index, action ->
                        if (index > 0) Spacer(Modifier.weight(1f))
                        FileQuickAction(
                            iconRes = action.iconRes,
                            label = action.label,
                            onClick = action.onClick,
                        )
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.border),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
            ) {
                if (serverJar) {
                    FileActionRow(
                        iconRes = R.drawable.anvil_ic_download,
                        title = "Export",
                        subtitle = "Save a copy to your phone",
                        onClick = onExport,
                    )
                    FileActionRow(
                        iconRes = R.drawable.anvil_ic_info,
                        title = "Details",
                        onClick = onDetails,
                    )
                } else {
                    if (extractable) {
                        val baseName = file.name.substringBeforeLast('.', file.name)
                        FileActionRow(
                            iconRes = R.drawable.anvil_ic_archive_extract,
                            title = "Extract to \"" + baseName + "\"",
                            onClick = onExtractTo,
                        )
                        FileActionRow(
                            iconRes = R.drawable.anvil_ic_archive,
                            title = "Extract here",
                            onClick = onExtractHere,
                        )
                        FileGroupDivider()
                    }
                    FileActionRow(
                        iconRes = R.drawable.anvil_ic_edit,
                        title = "Rename",
                        onClick = onRename,
                    )
                    FileActionRow(
                        iconRes = R.drawable.anvil_ic_download,
                        title = "Export",
                        subtitle = "Save a copy to your phone",
                        onClick = onExport,
                    )
                    FileActionRow(
                        iconRes = R.drawable.anvil_ic_list_checks,
                        title = "Select",
                        onClick = onSelect,
                    )
                    FileActionRow(
                        iconRes = R.drawable.anvil_ic_info,
                        title = "Details",
                        onClick = onDetails,
                    )
                    FileGroupDivider()
                    if (file.isDirectory) {
                        FileActionRow(
                            iconRes = R.drawable.anvil_ic_x,
                            title = "Clear folder",
                            onClick = onClear,
                        )
                    }
                    FileActionRow(
                        iconRes = R.drawable.anvil_ic_trash,
                        title = "Delete",
                        onClick = onDelete,
                        tint = colors.danger,
                        titleColor = colors.danger,
                    )
                }
            }
        }
    }
}

/** sheet_file_list details sheet. */
@Composable
fun FileDetailsSheet(
    file: FileInfo,
    isServerJar: Boolean,
    parentDisplay: String,
    onDismiss: () -> Unit,
    loadMeasure: suspend () -> FileMeasure?,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    var measure by remember(file.relativePath) { mutableStateOf<FileMeasure?>(null) }
    var measured by remember(file.relativePath) { mutableStateOf(false) }
    LaunchedEffect(file.relativePath) {
        measure = loadMeasure()
        measured = true
    }
    val sizeValue = when {
        !measured -> "Calculating…"
        measure != null -> Formatter.formatFileSize(context, measure!!.totalSize)
        else -> "Unavailable"
    }
    val containsValue = when {
        !file.isDirectory -> null
        !measured -> "Calculating…"
        measure != null -> FilePresentation.fileCountLabel(measure!!.fileCount)
        else -> "Unavailable"
    }
    val location = if (isServerJar) "Home" else parentDisplay
    FileSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        ) {
            FileSheetHandle()
            Text(
                text = file.name,
                style = anvilStyle(20, bold = true, lineHeight = 24),
                color = colors.contrast,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                FileInfoRow(
                    iconRes = R.drawable.anvil_ic_folder,
                    title = "Location",
                    subtitle = location,
                )
                FileInfoRow(
                    iconRes = R.drawable.anvil_ic_stack,
                    title = "Size",
                    subtitle = sizeValue,
                )
                if (containsValue != null) {
                    FileInfoRow(
                        iconRes = R.drawable.anvil_ic_document,
                        title = "Contains",
                        subtitle = containsValue,
                    )
                }
                FileInfoRow(
                    iconRes = R.drawable.anvil_ic_clock,
                    title = "Modified",
                    subtitle = fileDate(file.lastModified),
                )
            }
        }
    }
}

/** sheet_file_list Add sheet. */
@Composable
fun FileAddSheet(
    folderDisplay: String,
    onDismiss: () -> Unit,
    onUploadFiles: () -> Unit,
    onUploadFolder: () -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    FileSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        ) {
            FileSheetHandle()
            Text(
                text = "Add to " + folderDisplay,
                style = anvilStyle(20, bold = true, lineHeight = 24),
                color = colors.contrast,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                FileInfoRow(
                    iconRes = R.drawable.anvil_ic_upload,
                    title = "Upload files",
                    subtitle = "Pick one or more files from your phone",
                    onClick = onUploadFiles,
                    trailingIconRes = R.drawable.anvil_ic_arrow_forward,
                )
                FileInfoRow(
                    iconRes = R.drawable.anvil_ic_folder,
                    title = "Upload a folder",
                    subtitle = "Copy a whole folder from your phone",
                    onClick = onUploadFolder,
                    trailingIconRes = R.drawable.anvil_ic_arrow_forward,
                )
                FileInfoRow(
                    iconRes = R.drawable.anvil_ic_folder_plus,
                    title = "New folder",
                    subtitle = "An empty folder in this place",
                    onClick = onNewFolder,
                    trailingIconRes = R.drawable.anvil_ic_arrow_forward,
                )
                FileInfoRow(
                    iconRes = R.drawable.anvil_ic_file_plus,
                    title = "New text file",
                    subtitle = "An empty file you can edit",
                    onClick = onNewFile,
                    trailingIconRes = R.drawable.anvil_ic_arrow_forward,
                )
            }
        }
    }
}

/** sheet_file_move full-height folder picker. */
@Composable
fun FileMoveSheet(
    targets: List<FileInfo>,
    initialDir: String,
    serverName: String?,
    loadSubfolders: suspend (String) -> List<String>,
    onDismiss: () -> Unit,
    onMoveHere: (String) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    var currentDir by remember(initialDir) { mutableStateOf(initialDir) }
    var folders by remember(initialDir) { mutableStateOf<List<String>>(emptyList()) }
    var loading by remember(initialDir) { mutableStateOf(true) }
    LaunchedEffect(currentDir) {
        loading = true
        folders = loadSubfolders(currentDir)
        loading = false
    }
    val titleArg = targets.firstOrNull()?.name ?: targets.size.toString() + " items"
    val crumbs = remember(currentDir) {
        val list = mutableListOf<Pair<String, String>>()
        list.add("Home" to "")
        var acc = ""
        for (segment in currentDir.split('/')) {
            if (segment.isBlank()) continue
            acc = if (acc.isBlank()) segment else acc + "/" + segment
            list.add(segment to acc)
        }
        list
    }
    val canMove = !loading && targets.isNotEmpty() && targets.none { target ->
        val parent = target.relativePath.substringBeforeLast('/', "")
        currentDir == parent ||
            currentDir == target.relativePath ||
            currentDir.startsWith(target.relativePath + "/")
    }
    FileSheet(onDismissRequest = onDismiss, fullHeight = true) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(top = 16.dp, bottom = 24.dp),
        ) {
            FileSheetHandle()
            Text(
                text = "Move " + titleArg + " to…",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp),
                style = anvilStyle(20, bold = true, lineHeight = 24),
                color = colors.contrast,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            FileBreadcrumb(
                crumbs = crumbs,
                onCrumbClick = { target -> currentDir = target },
                horizontalPadding = 24.dp,
                topPadding = 8.dp,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
                    .height(1.dp)
                    .background(colors.border),
            )
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = colors.accent, strokeWidth = 2.dp)
                }
            } else if (folders.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "No folders in here",
                        style = anvilStyle(14, lineHeight = 18),
                        color = colors.secondaryText,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 8.dp),
                ) {
                    items(folders, key = { it }) { name ->
                        val nextPath = if (currentDir.isBlank()) name else currentDir + "/" + name
                        FileMoveFolderRow(name = name, onClick = { currentDir = nextPath })
                    }
                }
            }
            val buttonShape = RoundedCornerShape(50)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 8.dp)
                    .height(56.dp)
                    .alpha(if (canMove) 1f else 0.4f)
                    .clip(buttonShape)
                    .background(colors.accent)
                    .clickable(enabled = canMove) { onMoveHere(currentDir) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_folder_move),
                    contentDescription = null,
                    tint = colors.background,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Move here",
                    style = anvilStyle(16, bold = true, lineHeight = 20),
                    color = colors.background,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * dialog_file_conflict recovered as a non-cancelable bottom dialog. MineHost's backend supports
 * only whole-batch Replace/Skip, so Merge, Keep both and apply-all are documented omissions.
 */
@Composable
fun FileConflictDialog(
    firstName: String,
    isDirectory: Boolean,
    onReplace: () -> Unit,
    onSkip: () -> Unit,
    onStop: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .background(colors.card)
                    .verticalScroll(rememberScrollState())
                    .padding(top = 16.dp, bottom = 12.dp),
            ) {
                FileSheetHandle()
                FileSheetHeader(
                    iconRes = if (isDirectory) R.drawable.anvil_ic_folder else R.drawable.anvil_ic_document,
                    title = firstName + " already exists",
                    subtitle = if (isDirectory) {
                        "A folder with this name is already here."
                    } else {
                        "A file with this name is already here."
                    },
                    bottomMargin = 12.dp,
                )
                FileActionRow(
                    iconRes = R.drawable.anvil_ic_swap,
                    title = "Replace",
                    subtitle = if (isDirectory) {
                        "Delete the folder that is here and put the new one in its place"
                    } else {
                        "Overwrite the file that is here"
                    },
                    onClick = onReplace,
                    tint = colors.danger,
                    titleColor = colors.danger,
                )
                FileActionRow(
                    iconRes = R.drawable.anvil_ic_arrow_forward,
                    title = "Skip",
                    subtitle = "Leave the one that is here and don't add the new one",
                    onClick = onSkip,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .height(48.dp)
                        .clickable(onClick = onStop),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Stop",
                        style = anvilStyle(14, lineHeight = 18),
                        color = colors.secondaryText,
                    )
                }
            }
        }
    }
}
