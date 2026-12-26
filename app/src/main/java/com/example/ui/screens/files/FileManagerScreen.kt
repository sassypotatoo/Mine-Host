package com.example.ui.screens.files

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DataObject
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SettingsSuggest
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.files.FileBrowser
import com.example.files.FileClipboardMode
import com.example.files.FileExportSupport
import com.example.files.FileSortMode
import com.example.files.ShareFileProvider
import com.example.server.FileInfo
import com.example.ui.components.EmptyState
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.MineHostButton
import com.example.ui.components.MineHostPageTitle
import com.example.ui.components.MineHostScreen
import com.example.ui.components.PastelIcon
import com.example.ui.components.RowLabelValue
import com.example.ui.components.ServerThumbnail
import com.example.ui.components.SoftIconButton
import com.example.ui.theme.BlueSoft
import com.example.ui.theme.MineHostBackgroundTop
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostDivider
import com.example.ui.theme.MineHostOrange
import com.example.ui.theme.MineHostRed
import com.example.ui.theme.MineHostTextSecondary
import com.example.ui.theme.OrangeSoft
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CreateType { FILE, FOLDER }

private data class PendingExportRequest(
    val serverId: String,
    val relativePaths: List<String>,
    val zip: Boolean,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileManagerScreen(
    viewModel: MainViewModel,
    serverId: String? = null,
    onPreviewFile: ((serverId: String, relativePath: String) -> Unit)? = null,
) {
    val files by viewModel.currentFiles.collectAsState()
    val path by viewModel.currentPath.collectAsState()
    val selectedFile by viewModel.selectedFilePath.collectAsState()
    val selectedContent by viewModel.selectedFileContent.collectAsState()
    val pendingFileUndo by viewModel.pendingFileUndo.collectAsState()
    val fileClipboard by viewModel.fileClipboard.collectAsState()
    val pendingPasteConflict by viewModel.pendingPasteConflict.collectAsState()
    val pendingImportConflict by viewModel.pendingImportConflict.collectAsState()
    val operationInProgress by viewModel.operationInProgress.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val selectedServerId by viewModel.selectedServerId.collectAsState()
    val ownerId = serverId ?: selectedServerId
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
    var createType by remember { mutableStateOf<CreateType?>(null) }
    var newName by remember { mutableStateOf("") }
    var selectedInfo by remember { mutableStateOf<FileInfo?>(null) }
    var renameTarget by remember { mutableStateOf<FileInfo?>(null) }
    var renameValue by remember { mutableStateOf("") }
    var deleteTarget by remember { mutableStateOf<FileInfo?>(null) }
    var transferTarget by remember { mutableStateOf<Pair<FileInfo, Boolean>?>(null) }
    var transferPath by remember { mutableStateOf("") }
    var transferOverwrite by remember { mutableStateOf(false) }
    var extractTarget by remember { mutableStateOf<FileInfo?>(null) }
    var extractOverwrite by remember { mutableStateOf(false) }
    var clearTarget by remember { mutableStateOf<FileInfo?>(null) }
    var pendingExport by remember { mutableStateOf<PendingExportRequest?>(null) }
    var selectionMode by remember(ownerId) { mutableStateOf(false) }
    var selectedPaths by remember(ownerId) { mutableStateOf<Set<String>>(emptySet()) }
    var deleteSelection by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) viewModel.requestImportFiles(uris, ownerId)
    }
    val importFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let { viewModel.importFolder(it, ownerId) }
    }
    val exportFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val request = pendingExport
        pendingExport = null
        if (uri != null && request != null && !request.zip) {
            viewModel.exportToDocuments(uri, request.relativePaths, request.serverId)
        }
    }
    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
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

    // Selection is scoped to the current folder/query; changing either ends selection mode.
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

    MineHostScreen(
        scrollable = false,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    ) {
        MineHostBrandHeader()

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(124.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PastelIcon(
                    icon = Icons.Outlined.FolderOpen,
                    tint = MineHostBlue,
                    background = BlueSoft,
                    size = 58.dp
                )
                Spacer(Modifier.size(13.dp))
                MineHostPageTitle(
                    title = "File Manager",
                    subtitle = "Browse and manage real server files"
                )
            }
            ServerThumbnail(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(105.dp),
                corner = 24.dp
            )
        }

        GlassCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
            Column(Modifier.padding(14.dp)) {
                RowLabelValue(
                    label = "Current path",
                    value = if (path.isBlank()) "/server" else "/server/$path"
                )
                Spacer(Modifier.height(8.dp))
                RowLabelValue(
                    label = "Storage",
                    value = "Local app-controlled server storage"
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Search files…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = Color.White.copy(alpha = 0.7f),
                    focusedContainerColor = Color.White
                )
            )
            SoftIconButton(
                icon = Icons.Outlined.FileUpload,
                contentDescription = "Import files",
                onClick = { importLauncher.launch(arrayOf("*/*")) }
            )
            SoftIconButton(
                icon = Icons.Outlined.FolderOpen,
                contentDescription = "Upload folder",
                onClick = { importFolderLauncher.launch(null) }
            )
            SoftIconButton(
                icon = Icons.Outlined.CreateNewFolder,
                contentDescription = "New folder",
                onClick = { createType = CreateType.FOLDER }
            )
        }

        if (query.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { searchSubfolders = !searchSubfolders },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = searchSubfolders,
                    onCheckedChange = { searchSubfolders = it }
                )
                Text("All subfolders", color = MineHostTextSecondary)
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SortPill(
                    label = "Name",
                    selected = sortMode == FileSortMode.NAME,
                    onClick = {
                        sortMode = FileSortMode.NAME
                        fileBrowserPrefs.edit().putString("sort", FileSortMode.NAME.name).apply()
                    }
                )
                SortPill(
                    label = "Newest",
                    selected = sortMode == FileSortMode.DATE,
                    onClick = {
                        sortMode = FileSortMode.DATE
                        fileBrowserPrefs.edit().putString("sort", FileSortMode.DATE.name).apply()
                    }
                )
                SortPill(
                    label = "Largest",
                    selected = sortMode == FileSortMode.SIZE,
                    onClick = {
                        sortMode = FileSortMode.SIZE
                        fileBrowserPrefs.edit().putString("sort", FileSortMode.SIZE.name).apply()
                    }
                )
            }
        }

        if (path.isNotBlank()) {
            Surface(
                onClick = {
                    query = ""
                    viewModel.navigateUp(ownerId)
                },
                color = BlueSoft,
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ArrowUpward,
                        contentDescription = null,
                        tint = MineHostBlue
                    )
                    Spacer(Modifier.size(8.dp))
                    Text("Go to parent folder", color = MineHostBlue)
                }
            }
        }

        if (selectionMode) {
            Surface(
                color = BlueSoft,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            selectionMode = false
                            selectedPaths = emptySet()
                        }
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close selection")
                    }
                    Text(
                        text = "${selectedPaths.size} selected",
                        modifier = Modifier.weight(1f),
                        color = MineHostTextSecondary
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            if (selectedPaths.isNotEmpty()) {
                                viewModel.copyFilesToClipboard(selectedPaths.toList(), ownerId)
                                selectionMode = false
                                selectedPaths = emptySet()
                            }
                        },
                        enabled = selectedPaths.isNotEmpty() && !operationInProgress,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("Copy", color = MineHostBlue)
                    }
                    TextButton(
                        onClick = {
                            if (selectedPaths.isNotEmpty()) {
                                viewModel.cutFilesToClipboard(selectedPaths.toList(), ownerId)
                                selectionMode = false
                                selectedPaths = emptySet()
                            }
                        },
                        enabled = selectedPaths.isNotEmpty() && !operationInProgress,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("Cut", color = MineHostBlue)
                    }
                    TextButton(
                        onClick = {
                            val targetId = ownerId
                            if (targetId != null && selectedPaths.isNotEmpty()) {
                                val paths = selectedPaths.toList()
                                val single = if (paths.size == 1) {
                                    files.firstOrNull { it.relativePath == paths.single() }
                                } else {
                                    null
                                }
                                val zip = !(single != null && !single.isDirectory)
                                pendingExport = PendingExportRequest(targetId, paths, zip)
                                if (zip) {
                                    exportZipLauncher.launch(
                                        if (single != null) "${single.name}.zip" else "minehost-files.zip"
                                    )
                                } else {
                                    exportFileLauncher.launch(single?.name ?: "file")
                                }
                            }
                        },
                        enabled = selectedPaths.isNotEmpty() && !operationInProgress && ownerId != null,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("Export", color = MineHostBlue)
                    }
                    TextButton(
                        onClick = {
                            if (selectedPaths.isNotEmpty()) {
                                if (appSettings.confirmDestructiveActions) {
                                    deleteSelection = true
                                } else {
                                    viewModel.deletePaths(selectedPaths.toList(), ownerId)
                                    selectionMode = false
                                    selectedPaths = emptySet()
                                }
                            }
                        },
                        enabled = selectedPaths.isNotEmpty() && !operationInProgress,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("Delete", color = MineHostRed)
                    }
                    TextButton(
                        onClick = {
                            val targetId = ownerId
                            if (targetId != null && selectedPaths.isNotEmpty()) {
                                val resolved = selectedPaths.mapNotNull { viewModel.resolveServerFile(targetId, it) }
                                if (resolved.size != selectedPaths.size) {
                                    Toast.makeText(context, "Some files are no longer available", Toast.LENGTH_SHORT).show()
                                } else if (resolved.all { it.isFile }) {
                                    runCatching {
                                        val uris = resolved.map { ShareFileProvider.uriFor(context, it) }
                                        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                            type = "*/*"
                                            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            clipData = ClipData.newUri(
                                                context.contentResolver,
                                                "Selected files",
                                                uris.first()
                                            ).apply {
                                                uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                                            }
                                        }
                                        context.startActivity(
                                            Intent.createChooser(intent, "Share ${resolved.size} files")
                                        )
                                    }.onFailure {
                                        Toast.makeText(context, "Unable to share selected files", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    scope.launch {
                                        val archive = runCatching {
                                            withContext(Dispatchers.IO) {
                                                val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                                                val file = File(dir, "share-${System.currentTimeMillis()}.zip")
                                                FileOutputStream(file).use { output ->
                                                    FileExportSupport.write(resolved, output, zip = true)
                                                }
                                                file
                                            }
                                        }.getOrNull()
                                        if (archive == null) {
                                            Toast.makeText(context, "Unable to share selected items", Toast.LENGTH_SHORT).show()
                                        } else {
                                            runCatching {
                                                val intent = ShareFileProvider.createShareIntent(context, archive)
                                                context.startActivity(Intent.createChooser(intent, "Share selected items"))
                                            }.onFailure {
                                                Toast.makeText(context, "Unable to share selected items", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        enabled = selectedPaths.isNotEmpty() && !operationInProgress && ownerId != null,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("Share", color = MineHostBlue)
                    }
                    TextButton(
                        onClick = {
                            if (selectedPaths.isNotEmpty()) {
                                viewModel.compressPaths(selectedPaths.toList(), ownerId)
                                selectionMode = false
                                selectedPaths = emptySet()
                            }
                        },
                        enabled = selectedPaths.isNotEmpty() && !operationInProgress,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("Zip", color = MineHostBlue)
                    }
                }
                }
            }
        }

        val activeClipboard = fileClipboard?.takeIf { it.serverId == ownerId }
        if (activeClipboard != null) {
            Surface(
                color = BlueSoft,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${activeClipboard.relativePaths.size} " +
                            (if (activeClipboard.mode == FileClipboardMode.CUT) "cut" else "copied"),
                        modifier = Modifier.weight(1f),
                        color = MineHostTextSecondary
                    )
                    TextButton(
                        onClick = { viewModel.requestPasteFileClipboard(path, ownerId) },
                        enabled = !operationInProgress && ownerId != null
                    ) {
                        Text("Paste here", color = MineHostBlue)
                    }
                    TextButton(onClick = { viewModel.clearFileClipboard() }) {
                        Text("Clear", color = MineHostTextSecondary)
                    }
                }
            }
        }

        GlassCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val visibleFiles = files
            if (visibleFiles.isEmpty()) {
                EmptyState(
                    title = if (query.isNotBlank()) "No files found" else "This folder is empty",
                    message = if (query.isNotBlank()) {
                        if (searchSubfolders) "Try a different search query." else "Try a different query or enable All subfolders."
                    } else {
                        "Create a folder or import a file to get started."
                    },
                    icon = Icons.Outlined.FolderOff,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(visibleFiles, key = { it.relativePath }) { file ->
                        FileRow(
                            file = file,
                            selectionMode = selectionMode,
                            selected = file.relativePath in selectedPaths,
                            onOpen = {
                                if (selectionMode) {
                                    selectedPaths = if (file.relativePath in selectedPaths) {
                                        selectedPaths - file.relativePath
                                    } else {
                                        selectedPaths + file.relativePath
                                    }
                                } else {
                                    when {
                                        file.isDirectory -> {
                                            query = ""
                                            viewModel.navigateToFolder(file.relativePath, ownerId)
                                        }
                                        isEditableText(file.name) -> viewModel.openTextFile(file.relativePath, ownerId)
                                        onPreviewFile != null && ownerId != null -> onPreviewFile(ownerId, file.relativePath)
                                        else -> selectedInfo = file
                                    }
                                }
                            },
                            onMore = {
                                if (selectionMode) {
                                    selectedPaths = if (file.relativePath in selectedPaths) {
                                        selectedPaths - file.relativePath
                                    } else {
                                        selectedPaths + file.relativePath
                                    }
                                } else {
                                    selectedInfo = file
                                }
                            }
                        )
                        HorizontalDivider(color = MineHostDivider)
                    }
                }
            }
        }

        pendingFileUndo?.takeIf { it.serverId == ownerId }?.let { undo ->
            Surface(
                color = BlueSoft,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = undo.message,
                        color = MineHostTextSecondary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    TextButton(
                        onClick = { viewModel.undoLastFileDelete(ownerId) },
                        enabled = !operationInProgress
                    ) {
                        Text("Undo", color = MineHostBlue)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            MineHostButton(
                text = "New File",
                onClick = { createType = CreateType.FILE },
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.NoteAdd,
                outlined = true
            )
            MineHostButton(
                text = "New Folder",
                onClick = { createType = CreateType.FOLDER },
                modifier = Modifier.weight(1f),
                icon = Icons.Filled.Add
            )
        }
        Spacer(Modifier.height(6.dp))
    }

    createType?.let { type ->
        AlertDialog(
            onDismissRequest = {
                createType = null
                newName = ""
            },
            title = {
                Text(if (type == CreateType.FOLDER) "Create folder" else "Create file")
            },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (type == CreateType.FOLDER) {
                            viewModel.createFolder(newName, ownerId)
                        } else {
                            viewModel.createFile(newName, ownerId)
                        }
                        createType = null
                        newName = ""
                    },
                    enabled = newName.isNotBlank() && !operationInProgress
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { createType = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (selectedFile != null && selectedContent != null) {
        var editorText by remember(selectedFile, selectedContent) {
            mutableStateOf(selectedContent.orEmpty())
        }
        ModalBottomSheet(
            onDismissRequest = viewModel::closeTextFile,
            containerColor = MineHostBackgroundTop
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 400.dp, max = 720.dp)
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        selectedFile.orEmpty().substringAfterLast('/'),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            viewModel.saveTextFile(editorText, ownerId)
                            viewModel.closeTextFile(ownerId)
                        }
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null)
                        Spacer(Modifier.size(5.dp))
                        Text("Save")
                    }
                }
                OutlinedTextField(
                    value = editorText,
                    onValueChange = { editorText = it },
                    modifier = Modifier.fillMaxSize(),
                    textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    }

    selectedInfo?.let { file ->
        ModalBottomSheet(
            onDismissRequest = { selectedInfo = null },
            containerColor = MineHostBackgroundTop
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PastelIcon(
                        icon = if (file.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
                        tint = if (file.isDirectory) MineHostOrange else MineHostBlue,
                        background = if (file.isDirectory) OrangeSoft else BlueSoft,
                        size = 60.dp
                    )
                    Spacer(Modifier.size(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(file.name, style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (file.isDirectory) FileBrowser.itemCountLabel(file.childCount) else formatSize(file.size),
                            color = MineHostTextSecondary
                        )
                    }
                }
                RowLabelValue("Path", file.relativePath)
                RowLabelValue(
                    "Modified",
                    SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                        .format(Date(file.lastModified))
                )
                if (file.isDirectory) {
                    MineHostButton(
                        text = "Open",
                        onClick = {
                            query = ""
                            viewModel.navigateToFolder(file.relativePath, ownerId)
                            selectedInfo = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.FolderOpen
                    )
                }
                if (!file.isDirectory && onPreviewFile != null && ownerId != null) {
                    MineHostButton(
                        text = "Preview",
                        onClick = {
                            val targetId = ownerId
                            val targetPath = file.relativePath
                            selectedInfo = null
                            onPreviewFile(targetId, targetPath)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.Description,
                        outlined = true
                    )
                }
                if (ownerId != null) {
                    MineHostButton(
                        text = "Export",
                        onClick = {
                            val targetId = ownerId
                            val request = PendingExportRequest(
                                serverId = targetId,
                                relativePaths = listOf(file.relativePath),
                                zip = file.isDirectory
                            )
                            pendingExport = request
                            selectedInfo = null
                            if (file.isDirectory) {
                                exportZipLauncher.launch("${file.name}.zip")
                            } else {
                                exportFileLauncher.launch(file.name)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.Save,
                        outlined = true
                    )
                }
                MineHostButton(
                    text = "Select",
                    onClick = {
                        selectionMode = true
                        selectedPaths = setOf(file.relativePath)
                        selectedInfo = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.Check,
                    outlined = true
                )
                if (!file.isDirectory) {
                    MineHostButton(
                        text = "Share",
                        onClick = {
                            val targetId = ownerId
                            val resolved = targetId?.let {
                                viewModel.resolveServerFile(it, file.relativePath)
                            }
                            if (resolved == null) {
                                Toast.makeText(context, "File is no longer available", Toast.LENGTH_SHORT).show()
                            } else {
                                runCatching { ShareFileProvider.createShareIntent(context, resolved) }
                                    .onSuccess { intent ->
                                        context.startActivity(
                                            Intent.createChooser(intent, "Share ${file.name}")
                                        )
                                    }
                                    .onFailure {
                                        Toast.makeText(context, "Unable to share this file", Toast.LENGTH_SHORT).show()
                                    }
                            }
                            selectedInfo = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.Share,
                        outlined = true
                    )
                }
                MineHostButton(
                    text = "Compress to ZIP",
                    onClick = {
                        viewModel.compressPath(file.relativePath, null, ownerId)
                        selectedInfo = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.Inventory2,
                    outlined = true
                )
                if (!file.isDirectory && isArchive(file.name)) {
                    MineHostButton(
                        text = "Extract here",
                        onClick = {
                            extractTarget = file
                            extractOverwrite = false
                            selectedInfo = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.FolderOpen,
                        outlined = true
                    )
                }
                MineHostButton(
                    text = "Copy to…",
                    onClick = {
                        transferTarget = file to false
                        transferPath = path
                        transferOverwrite = false
                        selectedInfo = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.FolderOpen,
                    outlined = true
                )
                MineHostButton(
                    text = "Move to…",
                    onClick = {
                        transferTarget = file to true
                        transferPath = path
                        transferOverwrite = false
                        selectedInfo = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.FolderOpen,
                    outlined = true
                )
                if (file.isDirectory) {
                    MineHostButton(
                        text = "Clear folder",
                        onClick = {
                            if (appSettings.confirmDestructiveActions) {
                                clearTarget = file
                            } else {
                                viewModel.clearFolder(file.relativePath, ownerId)
                            }
                            selectedInfo = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.FolderOff,
                        outlined = true
                    )
                }
                MineHostButton(
                    text = "Rename",
                    onClick = {
                        renameTarget = file
                        renameValue = file.name
                        selectedInfo = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.Edit,
                    outlined = true
                )
                MineHostButton(
                    text = "Delete",
                    onClick = {
                        if (appSettings.confirmDestructiveActions) {
                            deleteTarget = file
                        } else {
                            viewModel.deletePath(file.relativePath, ownerId)
                        }
                        selectedInfo = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Outlined.Delete,
                    containerColor = MineHostRed
                )
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    renameTarget?.let { file ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename ${if (file.isDirectory) "folder" else "file"}") },
            text = {
                OutlinedTextField(
                    value = renameValue,
                    onValueChange = { renameValue = it },
                    singleLine = true,
                    label = { Text("New name") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.renamePath(file.relativePath, renameValue, ownerId)
                        renameTarget = null
                    },
                    enabled = renameValue.isNotBlank() && renameValue != file.name
                ) {
                    Text("Rename")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    transferTarget?.let { (file, isMove) ->
        AlertDialog(
            onDismissRequest = { transferTarget = null },
            title = { Text(if (isMove) "Move ${file.name}" else "Copy ${file.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = transferPath,
                        onValueChange = { transferPath = it },
                        label = { Text("Destination folder relative to server root") },
                        placeholder = { Text("plugins") },
                        singleLine = true
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = transferOverwrite,
                            onCheckedChange = { transferOverwrite = it }
                        )
                        Text("Replace an existing copy")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val destination = transferPath.trim()
                        if (isMove) {
                            viewModel.movePath(file.relativePath, destination, transferOverwrite, ownerId)
                        } else {
                            viewModel.copyPath(file.relativePath, destination, transferOverwrite, ownerId)
                        }
                        transferTarget = null
                    },
                    enabled = !operationInProgress
                ) {
                    Text(if (isMove) "Move" else "Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { transferTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    extractTarget?.let { file ->
        AlertDialog(
            onDismissRequest = { extractTarget = null },
            title = { Text("Extract ${file.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Extract into the current folder: /server/${if (path.isBlank()) "" else "$path/"}")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = extractOverwrite,
                            onCheckedChange = { extractOverwrite = it }
                        )
                        Text("Replace existing files")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.extractZip(file.relativePath, path, extractOverwrite, ownerId)
                        extractTarget = null
                    },
                    enabled = !operationInProgress
                ) {
                    Text("Extract")
                }
            },
            dismissButton = {
                TextButton(onClick = { extractTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    clearTarget?.let { file ->
        AlertDialog(
            onDismissRequest = { clearTarget = null },
            title = { Text("Clear ${file.name}?") },
            text = {
                Text("Everything inside the folder is deleted, the folder itself stays. You can undo this right after.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearFolder(file.relativePath, ownerId)
                        clearTarget = null
                    }
                ) {
                    Text("Clear", color = MineHostRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { clearTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingImportConflict?.takeIf { it.serverId == ownerId }?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingImportConflict() },
            title = { Text("${pending.conflictNames.size} already exist") },
            text = {
                Text(
                    pending.conflictNames.take(5).joinToString("\n") +
                        if (pending.conflictNames.size > 5) "\n…" else ""
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { viewModel.resolvePendingImportConflict(false) }) {
                        Text("Skip")
                    }
                    TextButton(onClick = { viewModel.resolvePendingImportConflict(replace = true) }) {
                        Text("Replace", color = MineHostRed)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPendingImportConflict() }) {
                    Text("Cancel")
                }
            }
        )
    }

    pendingPasteConflict?.takeIf { it.serverId == ownerId }?.let { pending ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingPasteConflict() },
            title = { Text("${pending.conflictNames.size} already exist") },
            text = {
                Text(
                    pending.conflictNames.take(5).joinToString("\n") +
                        if (pending.conflictNames.size > 5) "\n…" else ""
                )
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { viewModel.resolvePendingPasteConflict(false) }) {
                        Text("Skip")
                    }
                    TextButton(onClick = { viewModel.resolvePendingPasteConflict(replace = true) }) {
                        Text("Replace", color = MineHostRed)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissPendingPasteConflict() }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (deleteSelection) {
        AlertDialog(
            onDismissRequest = { deleteSelection = false },
            title = { Text("Delete ${selectedPaths.size} items?") },
            text = {
                Text("This deletes the selected files and folders. You can undo this right after deleting.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePaths(selectedPaths.toList(), ownerId)
                        deleteSelection = false
                        selectionMode = false
                        selectedPaths = emptySet()
                    }
                ) {
                    Text("Delete", color = MineHostRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteSelection = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    deleteTarget?.let { file ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete ${file.name}?") },
            text = {
                Text(
                    if (file.isDirectory) {
                        "This deletes the folder and all files inside it. You can undo this right after deleting."
                    } else {
                        "This file will be deleted. You can undo this right after deleting."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePath(file.relativePath, ownerId)
                        deleteTarget = null
                    }
                ) {
                    Text("Delete", color = MineHostRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SortPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) BlueSoft else Color.White.copy(alpha = 0.7f),
        contentColor = if (selected) MineHostBlue else MineHostTextSecondary
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun FileRow(
    file: FileInfo,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onOpen: () -> Unit,
    onMore: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selectionMode) {
            Checkbox(
                checked = selected,
                onCheckedChange = { onOpen() }
            )
        }
        PastelIcon(
            icon = if (file.isDirectory) Icons.Outlined.Folder else fileIcon(file.name),
            tint = if (file.isDirectory) MineHostOrange else MineHostBlue,
            background = if (file.isDirectory) OrangeSoft else BlueSoft,
            size = 46.dp
        )
        Spacer(Modifier.size(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                file.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                    .format(Date(file.lastModified)),
                style = MaterialTheme.typography.bodySmall,
                color = MineHostTextSecondary
            )
        }
        Text(
            if (file.isDirectory) FileBrowser.itemCountLabel(file.childCount) else formatSize(file.size),
            style = MaterialTheme.typography.bodySmall,
            color = MineHostTextSecondary
        )
        if (!selectionMode) {
            IconButton(onClick = onMore) {
                Icon(Icons.Outlined.MoreVert, contentDescription = "More")
            }
        }
    }
}

private fun isArchive(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in setOf("zip", "mcworld")

private fun isEditableText(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in setOf(
        "txt", "yml", "yaml", "json", "properties", "conf", "log", "ini", "md", "xml"
    )

private fun fileIcon(name: String): ImageVector = when (
    name.substringAfterLast('.', "").lowercase()
) {
    "json" -> Icons.Outlined.DataObject
    "jar" -> Icons.Outlined.Inventory2
    "properties", "yml", "yaml" -> Icons.Outlined.SettingsSuggest
    else -> Icons.Outlined.Description
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824f)
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576f)
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024f)
    else -> "$bytes B"
}
