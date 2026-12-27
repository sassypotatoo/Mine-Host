package com.example.ui.screens.files

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.files.FilePresentation
import com.example.files.FileSortMode
import com.example.files.ShareFileProvider
import com.example.server.FileInfo
import com.example.server.ServerStatus
import com.example.server.isBlocking
import com.example.ui.components.AnvilConfirmDialog
import com.example.ui.components.AnvilDeleteItemDialog
import com.example.ui.components.AnvilTextInputDialog
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilSpaceGrotesk
import com.example.ui.theme.AnvilThemeTokens

private enum class CreateType { FOLDER, FILE }

private data class PendingExportRequest(
    val serverId: String,
    val relativePaths: List<String>,
    val zip: Boolean,
)

private data class MoveRequest(
    val targets: List<FileInfo>,
    val startDir: String,
)

private fun fileTextStyle(size: Int, bold: Boolean = false, lineHeight: Int = 0): TextStyle = TextStyle(
    fontFamily = AnvilSpaceGrotesk,
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = (if (lineHeight > 0) lineHeight else size + 4).sp,
)

/**
 * Recovered Anvil Files screen: real server storage browsing, search (with optional all
 * subfolders), sort persistence, selection actions, clipboard paste/undo cards, action/details/
 * move/add sheets, import/export/share/extract/compress/delete operations, and the recovered
 * conflict flow (Skip/Replace/Stop only, matching MineHost backend capabilities).
 */
@Composable
fun FileManagerScreen(
    viewModel: MainViewModel,
    serverId: String? = null,
    onPreviewFile: ((serverId: String, relativePath: String) -> Unit)? = null,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val files by viewModel.currentFiles.collectAsStateWithLifecycle()
    val path by viewModel.currentPath.collectAsStateWithLifecycle()
    val pendingFileUndo by viewModel.pendingFileUndo.collectAsStateWithLifecycle()
    val fileClipboard by viewModel.fileClipboard.collectAsStateWithLifecycle()
    val pendingPasteConflict by viewModel.pendingPasteConflict.collectAsStateWithLifecycle()
    val pendingImportConflict by viewModel.pendingImportConflict.collectAsStateWithLifecycle()
    val operationInProgress by viewModel.operationInProgress.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val selectedServerId by viewModel.selectedServerId.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val runtimeStates by viewModel.runtimeStates.collectAsStateWithLifecycle()
    val ownerId = serverId ?: selectedServerId
    val profile = profiles.firstOrNull { it.id == ownerId }
    val serverName = profile?.name
    val status = ownerId?.let { runtimeStates[it]?.status } ?: ServerStatus.STOPPED
    val fileBrowserPrefs = remember(context) {
        context.getSharedPreferences("files_browser", Context.MODE_PRIVATE)
    }

    var query by remember(ownerId) { mutableStateOf("") }
    var sortMode by remember(ownerId) {
        mutableStateOf(
            runCatching {
                FileSortMode.valueOf(
                    fileBrowserPrefs.getString("sort", FileSortMode.NAME.name) ?: FileSortMode.NAME.name
                )
            }.getOrDefault(FileSortMode.NAME)
        )
    }
    var searchSubfolders by remember(ownerId) { mutableStateOf(false) }
    var createType by remember(ownerId) { mutableStateOf<CreateType?>(null) }
    var actionTarget by remember(ownerId) { mutableStateOf<FileInfo?>(null) }
    var detailsTarget by remember(ownerId) { mutableStateOf<FileInfo?>(null) }
    var moveRequest by remember(ownerId) { mutableStateOf<MoveRequest?>(null) }
    var showAddSheet by remember(ownerId) { mutableStateOf(false) }
    var renameTarget by remember(ownerId) { mutableStateOf<FileInfo?>(null) }
    var deleteTarget by remember(ownerId) { mutableStateOf<FileInfo?>(null) }
    var clearTarget by remember(ownerId) { mutableStateOf<FileInfo?>(null) }
    var deleteSelection by remember(ownerId) { mutableStateOf(false) }
    var serverJarConfirm by remember(ownerId) { mutableStateOf<FileInfo?>(null) }
    var pendingExport by remember(ownerId) { mutableStateOf<PendingExportRequest?>(null) }
    var selectionMode by remember(ownerId) { mutableStateOf(false) }
    var selectedPaths by remember(ownerId) { mutableStateOf<Set<String>>(emptySet()) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        val id = ownerId
        if (uris.isNotEmpty() && id != null) viewModel.requestImportFiles(uris, id)
    }
    val importFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val id = ownerId
        if (uri != null && id != null) viewModel.importFolder(uri, id)
    }
    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val request = pendingExport
        pendingExport = null
        if (uri != null && request != null && !request.zip) {
            viewModel.exportToDocuments(uri, request.relativePaths, request.serverId)
        }
    }
    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val request = pendingExport
        pendingExport = null
        if (uri != null && request != null && request.zip) {
            viewModel.exportToDocuments(uri, request.relativePaths, request.serverId)
        }
    }

    LaunchedEffect(ownerId) {
        ownerId?.let {
            if (serverId != null) viewModel.selectServer(it)
        }
    }

    LaunchedEffect(ownerId, query, sortMode, searchSubfolders) {
        ownerId?.let { viewModel.setFileBrowserOptions(query, sortMode, searchSubfolders, it) }
    }

    LaunchedEffect(ownerId, path, query) {
        selectionMode = false
        selectedPaths = emptySet()
    }

    DisposableEffect(ownerId) {
        onDispose {
            pendingExport = null
            viewModel.discardPendingFileUndo(ownerId)
        }
    }

    BackHandler(enabled = selectionMode) {
        selectionMode = false
        selectedPaths = emptySet()
    }

    val setSort: (FileSortMode) -> Unit = { mode ->
        sortMode = mode
        fileBrowserPrefs.edit().putString("sort", mode.name).apply()
    }

    val startExport: (List<String>, List<FileInfo>) -> Unit = { paths, source ->
        val id = ownerId
        if (id != null && paths.isNotEmpty() && !operationInProgress) {
            val single = if (paths.size == 1) source.firstOrNull { it.relativePath == paths.single() } else null
            val zip = !(single != null && !single.isDirectory)
            pendingExport = PendingExportRequest(id, paths, zip)
            if (zip) {
                exportZipLauncher.launch(if (single != null) single.name + ".zip" else "minehost-files.zip")
            } else {
                exportFileLauncher.launch(single?.name ?: "file")
            }
        }
    }

    val openFile: (FileInfo) -> Unit = { file ->
        val id = ownerId
        when {
            file.isDirectory -> {
                query = ""
                if (id != null) viewModel.navigateToFolder(file.relativePath, id)
            }
            !FilePresentation.isPreviewableFile(file.name) -> detailsTarget = file
            onPreviewFile != null && id != null -> onPreviewFile.invoke(id, file.relativePath)
            else -> detailsTarget = file
        }
    }

    val shareFile: (FileInfo) -> Unit = { file ->
        val id = ownerId
        val resolved = if (id != null) viewModel.resolveServerFile(id, file.relativePath) else null
        if (resolved == null) {
            Toast.makeText(context, "File is no longer available", Toast.LENGTH_SHORT).show()
        } else {
            runCatching { ShareFileProvider.createShareIntent(context, resolved) }
                .onSuccess { intent ->
                    context.startActivity(Intent.createChooser(intent, "Share " + file.name))
                }
                .onFailure {
                    Toast.makeText(context, "Unable to share this file", Toast.LENGTH_SHORT).show()
                }
        }
    }

    val backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val topBarBack: (() -> Unit)? = if (serverId != null) {
        {
            if (selectionMode) {
                selectionMode = false
                selectedPaths = emptySet()
            } else {
                backDispatcher?.onBackPressed()
            }
        }
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AnvilTopBar(
            title = "Files",
            subtitle = serverName,
            onBack = topBarBack,
        )

        // Search / select / add row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fieldShape = RoundedCornerShape(38.dp)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(fieldShape)
                    .background(colors.button)
                    .border(1.dp, colors.border, fieldShape)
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
                            text = "Search files…",
                            style = fileTextStyle(14, lineHeight = 18),
                            color = colors.secondaryText,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it.replace("\n", "") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = fileTextStyle(14, lineHeight = 18).copy(color = colors.primaryText),
                        cursorBrush = SolidColor(colors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    )
                }
            }
            if (files.isNotEmpty() && !selectionMode) {
                val buttonShape = RoundedCornerShape(38.dp)
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(48.dp)
                        .clip(buttonShape)
                        .background(colors.button)
                        .border(1.dp, colors.border, buttonShape)
                        .clickable {
                            selectionMode = true
                            selectedPaths = emptySet()
                        }
                        .padding(13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_list_checks),
                        contentDescription = "Select files",
                        tint = colors.primaryText,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            if (!selectionMode) {
                val buttonShape = RoundedCornerShape(38.dp)
                Box(
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .size(48.dp)
                        .clip(buttonShape)
                        .background(colors.button)
                        .border(1.dp, colors.border, buttonShape)
                        .clickable { showAddSheet = true }
                        .padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_add),
                        contentDescription = "Add files",
                        tint = colors.primaryText,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }

        if (selectionMode) {
            FileSelectionBar(
                selectedCount = selectedPaths.size,
                actionsEnabled = selectedPaths.isNotEmpty() && !operationInProgress,
                onClose = {
                    selectionMode = false
                    selectedPaths = emptySet()
                },
                onSelectAll = {
                    selectedPaths = files.map { it.relativePath }.toSet()
                },
                onCopy = {
                    val id = ownerId
                    if (id != null && selectedPaths.isNotEmpty()) {
                        viewModel.copyFilesToClipboard(selectedPaths.toList(), id)
                        selectionMode = false
                        selectedPaths = emptySet()
                    }
                },
                onCut = {
                    val id = ownerId
                    if (id != null && selectedPaths.isNotEmpty()) {
                        viewModel.cutFilesToClipboard(selectedPaths.toList(), id)
                        selectionMode = false
                        selectedPaths = emptySet()
                    }
                },
                onMove = {
                    val targets = files.filter { it.relativePath in selectedPaths }
                    if (targets.isNotEmpty()) {
                        moveRequest = MoveRequest(targets, path)
                    }
                },
                onZip = {
                    val id = ownerId
                    if (id != null && selectedPaths.isNotEmpty()) {
                        viewModel.compressPaths(selectedPaths.toList(), id)
                        selectionMode = false
                        selectedPaths = emptySet()
                    }
                },
                onExport = {
                    startExport(selectedPaths.toList(), files)
                },
                onDelete = {
                    val id = ownerId
                    if (id != null && selectedPaths.isNotEmpty()) {
                        if (appSettings.confirmDestructiveActions) {
                            deleteSelection = true
                        } else {
                            viewModel.deletePaths(selectedPaths.toList(), id)
                            selectionMode = false
                            selectedPaths = emptySet()
                        }
                    }
                },
            )
        }

        if (!selectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (query.isNotBlank()) {
                        FilePill(
                            iconRes = R.drawable.anvil_ic_folder,
                            label = "All subfolders",
                            selected = searchSubfolders,
                            onClick = { searchSubfolders = !searchSubfolders },
                            selectedColor = colors.accent,
                            selectedBackground = colors.accent.copy(alpha = 0x1a / 255f),
                        )
                    } else {
                        val selectedColor = colors.setupAccent
                        val selectedBackground = colors.setupAccent.copy(alpha = 0x1a / 255f)
                        FilePill(
                            iconRes = R.drawable.anvil_ic_document,
                            label = "Name",
                            selected = sortMode == FileSortMode.NAME,
                            onClick = { setSort(FileSortMode.NAME) },
                            selectedColor = selectedColor,
                            selectedBackground = selectedBackground,
                        )
                        FilePill(
                            iconRes = R.drawable.anvil_ic_clock,
                            label = "Newest",
                            selected = sortMode == FileSortMode.DATE,
                            onClick = { setSort(FileSortMode.DATE) },
                            selectedColor = selectedColor,
                            selectedBackground = selectedBackground,
                        )
                        FilePill(
                            iconRes = R.drawable.anvil_ic_stack,
                            label = "Largest",
                            selected = sortMode == FileSortMode.SIZE,
                            onClick = { setSort(FileSortMode.SIZE) },
                            selectedColor = selectedColor,
                            selectedBackground = selectedBackground,
                        )
                    }
                }
            }
        }

        val crumbs = remember(path) {
            val list = mutableListOf<Pair<String, String>>()
            list.add("Home" to "")
            var acc = ""
            for (segment in path.split('/')) {
                if (segment.isBlank()) continue
                acc = if (acc.isBlank()) segment else acc + "/" + segment
                list.add(segment to acc)
            }
            list
        }
        FileBreadcrumb(
            crumbs = crumbs,
            onCrumbClick = { target ->
                query = ""
                ownerId?.let { viewModel.navigateToFolder(target, it) }
            },
        )

        val runningMessage = when {
            status == ServerStatus.SLEEPING ->
                "This server is sleeping and wakes up when a player joins. Stop it before changing world files."
            status.isBlocking() ->
                "This server is running. Stop it before changing world files, or the server may overwrite your changes."
            else -> null
        }
        if (runningMessage != null) {
            FilesRunningBanner(runningMessage)
        }

        if (operationInProgress) {
            FilesJobCard()
        }

        fileClipboard?.takeIf { it.serverId == ownerId }?.let { clipboard ->
            FilesPasteCard(
                clipboard = clipboard,
                serverName = serverName,
                enabled = !operationInProgress && ownerId != null,
                onPaste = {
                    val id = ownerId
                    if (id != null) viewModel.requestPasteFileClipboard(path, id)
                },
                onClear = { viewModel.clearFileClipboard() },
            )
        }

        pendingFileUndo?.takeIf { it.serverId == ownerId }?.let { undo ->
            FilesUndoCard(
                message = undo.message,
                enabled = !operationInProgress,
                onUndo = { viewModel.undoLastFileDelete(ownerId) },
            )
        }

        Box(
            Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .height(1.dp)
                .background(colors.border),
        )

        if (files.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No files found",
                    style = fileTextStyle(14, lineHeight = 18),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 80.dp),
            ) {
                items(files, key = { it.relativePath }) { file ->
                    val selected = file.relativePath in selectedPaths
                    FileRow(
                        file = file,
                        selected = selected,
                        selectionMode = selectionMode,
                        queryActive = query.isNotBlank(),
                        currentPath = path,
                        onClick = {
                            if (selectionMode) {
                                selectedPaths = if (selected) selectedPaths - file.relativePath else selectedPaths + file.relativePath
                            } else if (FilePresentation.isServerJar(file)) {
                                serverJarConfirm = file
                            } else {
                                openFile(file)
                            }
                        },
                        onMore = {
                            if (selectionMode) {
                                selectedPaths = if (selected) selectedPaths - file.relativePath else selectedPaths + file.relativePath
                            } else {
                                actionTarget = file
                            }
                        },
                    )
                }
            }
        }
    }

    createType?.let { type ->
        AnvilTextInputDialog(
            title = if (type == CreateType.FOLDER) "New folder" else "New file",
            hint = "New name",
            confirmLabel = "Create",
            iconRes = if (type == CreateType.FOLDER) R.drawable.anvil_ic_folder_plus else R.drawable.anvil_ic_file_plus,
            initialValue = if (type == CreateType.FOLDER) "" else ".txt",
            selectBaseName = false,
            confirmEnabled = { it.isNotBlank() && !operationInProgress },
            onConfirm = { name ->
                val id = ownerId
                if (id != null) {
                    if (type == CreateType.FOLDER) viewModel.createFolder(name, id) else viewModel.createFile(name, id)
                }
                createType = null
            },
            onDismiss = { createType = null },
        )
    }

    renameTarget?.let { file ->
        AnvilTextInputDialog(
            title = if (file.isDirectory) "Rename folder" else "Rename file",
            hint = "New name",
            confirmLabel = "Rename",
            iconRes = R.drawable.anvil_ic_edit,
            initialValue = file.name,
            selectBaseName = !file.isDirectory,
            confirmEnabled = { it.isNotBlank() && it.trim() != file.name && !operationInProgress },
            onConfirm = { name ->
                val id = ownerId
                if (id != null) viewModel.renamePath(file.relativePath, name, id)
                renameTarget = null
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { file ->
        AnvilDeleteItemDialog(
            title = "Delete " + file.name + "?",
            description = "You can undo this right after deleting.",
            confirmLabel = if (file.isDirectory) "Delete folder" else "Delete file",
            onConfirm = {
                val id = ownerId
                if (id != null) viewModel.deletePath(file.relativePath, id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }

    clearTarget?.let { file ->
        AnvilDeleteItemDialog(
            title = "Clear " + file.name + "?",
            description = "Everything inside the folder is deleted, the folder itself stays. You can undo this right after.",
            confirmLabel = "Clear folder",
            onConfirm = {
                val id = ownerId
                if (id != null) viewModel.clearFolder(file.relativePath, id)
                clearTarget = null
            },
            onDismiss = { clearTarget = null },
        )
    }

    if (deleteSelection) {
        val selectedInfos = files.filter { it.relativePath in selectedPaths }
        val titleArg = selectedInfos.firstOrNull()?.name ?: (selectedPaths.size.toString() + " items")
        val first = selectedInfos.firstOrNull()
        val confirmLabel = when {
            first == null -> "Delete"
            first.isDirectory -> "Delete folder"
            else -> "Delete file"
        }
        AnvilDeleteItemDialog(
            title = "Delete " + titleArg + "?",
            description = "You can undo this right after deleting.",
            confirmLabel = confirmLabel,
            onConfirm = {
                val id = ownerId
                if (id != null && selectedPaths.isNotEmpty()) {
                    viewModel.deletePaths(selectedPaths.toList(), id)
                }
                deleteSelection = false
                selectionMode = false
                selectedPaths = emptySet()
            },
            onDismiss = { deleteSelection = false },
        )
    }

    serverJarConfirm?.let { file ->
        AnvilConfirmDialog(
            title = "This is the server's jar",
            message = "The server won't start without it. Continue anyway?",
            confirmLabel = "Continue",
            iconRes = R.drawable.anvil_ic_warning,
            danger = true,
            onConfirm = {
                serverJarConfirm = null
                openFile(file)
            },
            onDismiss = { serverJarConfirm = null },
        )
    }

    actionTarget?.let { file ->
        FileActionSheet(
            file = file,
            serverJar = FilePresentation.isServerJar(file),
            onDismiss = { actionTarget = null },
            onExport = {
                actionTarget = null
                startExport(listOf(file.relativePath), listOf(file))
            },
            onCopy = {
                actionTarget = null
                val id = ownerId
                if (id != null) viewModel.copyFilesToClipboard(listOf(file.relativePath), id)
            },
            onCut = {
                actionTarget = null
                val id = ownerId
                if (id != null) viewModel.cutFilesToClipboard(listOf(file.relativePath), id)
            },
            onMove = {
                actionTarget = null
                moveRequest = MoveRequest(listOf(file), path)
            },
            onShare = {
                actionTarget = null
                shareFile(file)
            },
            onZip = {
                actionTarget = null
                val id = ownerId
                if (id != null) viewModel.compressPath(file.relativePath, null, id)
            },
            onExtractHere = {
                actionTarget = null
                val id = ownerId
                if (id != null) viewModel.extractZip(file.relativePath, path, false, id)
            },
            onExtractTo = {
                actionTarget = null
                val id = ownerId
                if (id != null) viewModel.extractZipToNewFolder(
                    file.relativePath,
                    file.name.substringBeforeLast('.', file.name),
                    id,
                )
            },
            onRename = {
                actionTarget = null
                renameTarget = file
            },
            onSelect = {
                actionTarget = null
                selectionMode = true
                selectedPaths = setOf(file.relativePath)
            },
            onDetails = {
                actionTarget = null
                detailsTarget = file
            },
            onClear = {
                actionTarget = null
                val id = ownerId
                if (id != null) {
                    if (appSettings.confirmDestructiveActions) {
                        clearTarget = file
                    } else {
                        viewModel.clearFolder(file.relativePath, id)
                    }
                }
            },
            onDelete = {
                actionTarget = null
                val id = ownerId
                if (id != null) {
                    if (appSettings.confirmDestructiveActions) {
                        deleteTarget = file
                    } else {
                        viewModel.deletePath(file.relativePath, id)
                    }
                }
            },
        )
    }

    detailsTarget?.let { file ->
        FileDetailsSheet(
            file = file,
            isServerJar = FilePresentation.isServerJar(file),
            parentDisplay = folderDisplayPath(file.relativePath.substringBeforeLast('/', ""), serverName),
            onDismiss = { detailsTarget = null },
            loadMeasure = {
                val id = ownerId
                if (id == null) null else viewModel.measureServerFile(file.relativePath, id)
            },
        )
    }

    if (showAddSheet) {
        FileAddSheet(
            folderDisplay = folderDisplayPath(path, serverName),
            onDismiss = { showAddSheet = false },
            onUploadFiles = {
                showAddSheet = false
                importLauncher.launch(arrayOf("*/*"))
            },
            onUploadFolder = {
                showAddSheet = false
                importFolderLauncher.launch(null)
            },
            onNewFolder = {
                showAddSheet = false
                createType = CreateType.FOLDER
            },
            onNewFile = {
                showAddSheet = false
                createType = CreateType.FILE
            },
        )
    }

    moveRequest?.let { request ->
        FileMoveSheet(
            targets = request.targets,
            initialDir = request.startDir,
            serverName = serverName,
            loadSubfolders = { dir ->
                val id = ownerId
                if (id == null) emptyList() else viewModel.listSubfolders(dir, id)
            },
            onDismiss = { moveRequest = null },
            onMoveHere = { destination ->
                val id = ownerId
                if (id != null) {
                    val paths = request.targets.map { it.relativePath }
                    viewModel.cutFilesToClipboard(paths, id)
                    viewModel.requestPasteFileClipboard(destination, id)
                    selectionMode = false
                    selectedPaths = emptySet()
                }
                moveRequest = null
            },
        )
    }

    val importConflict = pendingImportConflict?.takeIf { it.serverId == ownerId }
    val pasteConflict = pendingPasteConflict?.takeIf { it.serverId == ownerId }
    val activeConflictNames = importConflict?.conflictNames ?: pasteConflict?.conflictNames
    if (activeConflictNames != null && activeConflictNames.isNotEmpty()) {
        val firstName = activeConflictNames.first()
        val isDirectory = files.firstOrNull { it.name == firstName }?.isDirectory ?: false
        FileConflictDialog(
            firstName = firstName,
            isDirectory = isDirectory,
            onReplace = {
                if (importConflict != null) {
                    viewModel.resolvePendingImportConflict(true)
                } else {
                    viewModel.resolvePendingPasteConflict(true)
                }
            },
            onSkip = {
                if (importConflict != null) {
                    viewModel.resolvePendingImportConflict(false)
                } else {
                    viewModel.resolvePendingPasteConflict(false)
                }
            },
            onStop = {
                if (importConflict != null) {
                    viewModel.dismissPendingImportConflict()
                } else {
                    viewModel.dismissPendingPasteConflict()
                }
            },
        )
    }
}
