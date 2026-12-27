package com.example.ui.screens.backups

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.backup.BackupPresentation
import com.example.backup.cloud.UnavailableCloudBackupProvider
import com.example.data.BackupEntry
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilConfirmDialog
import com.example.ui.components.AnvilDeleteItemDialog
import com.example.ui.components.AnvilDialog
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilSkeleton
import com.example.ui.components.AnvilSwitch
import com.example.ui.components.AnvilTextInputDialog
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import java.text.DateFormat
import java.util.Date

/**
 * Recovered Anvil Backups screen (fragment_backups.xml, card_backup_group.xml, item_backup_row.xml,
 * sheet_backup_actions.xml). Lists MineHost's real local server snapshots with recovered grouping,
 * row artwork and action sheet. Google Drive is not configured in MineHost, so the Drive card
 * stays honestly "Not connected" and its connect button explains the missing backend.
 */
@Composable
fun BackupManagerScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
    serverId: String? = null,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val backups by viewModel.backups.collectAsStateWithLifecycle()
    val backupsLoading by viewModel.backupsLoading.collectAsStateWithLifecycle()
    val operationInProgress by viewModel.operationInProgress.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val selectedServerId by viewModel.selectedServerId.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val ownerId = serverId ?: selectedServerId
    val serverName = remember(ownerId, profiles) {
        profiles.firstOrNull { it.id == ownerId }?.name ?: "Server"
    }

    val backupPrefs = remember(context) {
        context.getSharedPreferences("backup_settings", Context.MODE_PRIVATE)
    }
    var wifiOnly by remember { mutableStateOf(backupPrefs.getBoolean("wifi_only", true)) }

    var started by remember(ownerId) { mutableStateOf(false) }
    var completed by remember(ownerId) { mutableStateOf(ownerId == null) }
    LaunchedEffect(ownerId) {
        if (ownerId != null) {
            if (serverId != null) viewModel.selectServer(ownerId)
            started = true
            viewModel.refreshBackups(ownerId)
        } else {
            started = false
            completed = true
        }
    }
    LaunchedEffect(backupsLoading, started) {
        if (started && !backupsLoading) completed = true
    }
    val showSkeleton = ownerId != null && !completed

    var actionTarget by remember { mutableStateOf<BackupEntry?>(null) }
    var restoreTarget by remember { mutableStateOf<BackupEntry?>(null) }
    var deleteTarget by remember { mutableStateOf<BackupEntry?>(null) }
    var renameTarget by remember { mutableStateOf<BackupEntry?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showDriveInfo by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AnvilTopBar(title = "Backups", onBack = onBack)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
        ) {
            DriveCard(
                wifiOnly = wifiOnly,
                onWifiOnlyChange = { enabled ->
                    wifiOnly = enabled
                    backupPrefs.edit().putBoolean("wifi_only", enabled).apply()
                },
                onConnect = { showDriveInfo = true },
            )

            AnvilPrimaryButton(
                text = "Back up now",
                onClick = { showCreateDialog = true },
                enabled = ownerId != null && !operationInProgress,
                leadingIconRes = R.drawable.anvil_ic_add,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
            )

            if (operationInProgress) {
                WorkingCard()
            }

            if (showSkeleton) {
                BackupsSkeleton()
            } else if (backups.isEmpty()) {
                Text(
                    text = "This server has no backups yet.",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 32.dp, start = 24.dp, end = 24.dp),
                    style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 19.sp),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                )
            } else {
                BackupGroupCard(
                    serverName = serverName,
                    backups = backups,
                    onBackupClick = { actionTarget = it },
                )
            }
        }
    }

    actionTarget?.let { backup ->
        val dateText = remember(backup.createdAt) { formatBackupDate(backup.createdAt) }
        val sizeText = remember(backup.sizeBytes) {
            Formatter.formatShortFileSize(context, backup.sizeBytes)
        }
        val subtitle = BackupPresentation.subtitle(dateText, backup.trigger, sizeText)
        BackupActionsSheet(
            backup = backup,
            subtitle = subtitle,
            busy = operationInProgress,
            onDismiss = { actionTarget = null },
            onRestore = {
                actionTarget = null
                if (appSettings.confirmDestructiveActions) restoreTarget = backup
                else viewModel.restoreBackup(backup, ownerId)
            },
            onRename = {
                actionTarget = null
                renameTarget = backup
            },
            onDelete = {
                actionTarget = null
                if (appSettings.confirmDestructiveActions) deleteTarget = backup
                else viewModel.deleteBackup(backup, ownerId)
            },
        )
    }

    if (showCreateDialog) {
        AnvilTextInputDialog(
            title = "Create backup",
            hint = "Name (optional)",
            confirmLabel = "Create",
            iconRes = R.drawable.anvil_ic_floppy_disk,
            confirmEnabled = { true },
            onConfirm = { value ->
                showCreateDialog = false
                viewModel.createBackup(ownerId, value.trim().takeIf { it.isNotEmpty() })
            },
            onDismiss = { showCreateDialog = false },
        )
    }

    renameTarget?.let { backup ->
        AnvilTextInputDialog(
            title = "Rename backup",
            hint = "Name",
            confirmLabel = "Rename",
            iconRes = R.drawable.anvil_ic_edit,
            initialValue = backup.displayName,
            selectBaseName = true,
            onConfirm = { value ->
                renameTarget = null
                viewModel.renameBackup(backup, value, ownerId)
            },
            onDismiss = { renameTarget = null },
        )
    }

    deleteTarget?.let { backup ->
        AnvilDeleteItemDialog(
            title = "Delete backup?",
            description = "${backup.displayName} is removed from this server for good.",
            confirmLabel = "Delete",
            onConfirm = {
                deleteTarget = null
                viewModel.deleteBackup(backup, ownerId)
            },
            onDismiss = { deleteTarget = null },
        )
    }

    restoreTarget?.let { backup ->
        val dateText = remember(backup.createdAt) { formatBackupDate(backup.createdAt) }
        AnvilConfirmDialog(
            title = "Replace $serverName?",
            message = "All files of this server, including the world, are replaced by the backup from $dateText.",
            confirmLabel = "Restore",
            iconRes = R.drawable.anvil_ic_history,
            danger = false,
            onConfirm = {
                restoreTarget = null
                viewModel.restoreBackup(backup, ownerId)
            },
            onDismiss = { restoreTarget = null },
        )
    }

    if (showDriveInfo) {
        AnvilDialog(
            title = "Google Drive",
            message = UnavailableCloudBackupProvider.unavailableReason,
            confirmLabel = "OK",
            onConfirm = { showDriveInfo = false },
            onDismissRequest = { showDriveInfo = false },
        )
    }
}

private fun formatBackupDate(timestamp: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(timestamp))

@Composable
private fun DriveCard(
    wifiOnly: Boolean,
    onWifiOnlyChange: (Boolean) -> Unit,
    onConnect: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(14.dp)
    AnvilCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        shape = shape,
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_google_drive),
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                    tint = Color.Unspecified,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Google Drive",
                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Not connected",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
        }

        Button(
            onClick = onConnect,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .height(52.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.background,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            Text(
                text = "Connect Google Drive",
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
            ) {
                Text(
                    text = "Upload on Wi-Fi only",
                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Backups wait until you are on Wi-Fi.",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
            AnvilSwitch(
                checked = wifiOnly,
                onCheckedChange = onWifiOnlyChange,
            )
        }
    }
}

@Composable
private fun WorkingCard() {
    val colors = AnvilThemeTokens.colors
    AnvilCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = colors.accent,
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Working…",
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                color = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun BackupsSkeleton() {
    val colors = AnvilThemeTokens.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
        ) {
            AnvilSkeleton(
                modifier = Modifier.size(width = 52.dp, height = 37.dp),
                shape = RoundedCornerShape(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            AnvilSkeleton(
                modifier = Modifier.size(width = 112.dp, height = 37.dp),
                shape = RoundedCornerShape(18.dp),
            )
        }
        AnvilCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnvilSkeleton(Modifier.size(20.dp), RoundedCornerShape(6.dp))
                Spacer(Modifier.width(10.dp))
                AnvilSkeleton(Modifier.size(width = 120.dp, height = 12.dp))
                Spacer(Modifier.weight(1f))
                AnvilSkeleton(Modifier.size(width = 60.dp, height = 10.dp))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.border),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                repeat(3) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnvilSkeleton(Modifier.size(40.dp), RoundedCornerShape(8.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            AnvilSkeleton(Modifier.size(width = 150.dp, height = 12.dp))
                            Spacer(Modifier.height(8.dp))
                            AnvilSkeleton(Modifier.size(width = 210.dp, height = 10.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BackupGroupCard(
    serverName: String,
    backups: List<BackupEntry>,
    onBackupClick: (BackupEntry) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    AnvilCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_cloud_upload),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.accent,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = serverName,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                style = AnvilTextStyles.Body.copy(
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.78.sp,
                ),
                color = colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = backups.size.toString(),
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            backups.forEach { backup ->
                BackupRow(backup = backup, onClick = { onBackupClick(backup) })
            }
        }
    }
}

@Composable
private fun BackupRow(
    backup: BackupEntry,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val dateText = remember(backup.createdAt) { formatBackupDate(backup.createdAt) }
    val sizeText = remember(backup.sizeBytes) { Formatter.formatShortFileSize(context, backup.sizeBytes) }
    val subtitle = remember(backup.trigger, dateText, sizeText) {
        BackupPresentation.subtitle(dateText, backup.trigger, sizeText)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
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
                painter = painterResource(BackupPresentation.iconRes(backup.trigger)),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = colors.secondaryText,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 8.dp),
        ) {
            Text(
                text = backup.displayName,
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            painter = painterResource(R.drawable.anvil_ic_arrow_forward),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.secondaryText,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupActionsSheet(
    backup: BackupEntry,
    subtitle: String,
    busy: Boolean,
    onDismiss: () -> Unit,
    onRestore: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.background,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 40.dp, height = 4.dp)
                    .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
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
                        painter = painterResource(BackupPresentation.iconRes(backup.trigger)),
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                        tint = colors.secondaryText,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 14.dp),
                ) {
                    Text(
                        text = backup.displayName,
                        style = AnvilTextStyles.ToolbarTitle,
                        color = colors.contrast,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            BackupSheetButton(
                label = "Restore",
                iconRes = R.drawable.anvil_ic_history,
                containerColor = colors.accent,
                contentColor = colors.background,
                borderColor = null,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                enabled = !busy,
                onClick = onRestore,
                height = 52.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BackupSheetButton(
                    label = "Rename",
                    iconRes = R.drawable.anvil_ic_edit,
                    containerColor = Color.Transparent,
                    contentColor = colors.secondaryText,
                    borderColor = colors.border,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    enabled = !busy,
                    onClick = onRename,
                    modifier = Modifier.weight(1f),
                )
                BackupSheetButton(
                    label = "Delete",
                    iconRes = R.drawable.anvil_ic_trash,
                    containerColor = Color.Transparent,
                    contentColor = colors.danger,
                    borderColor = colors.danger,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    enabled = !busy,
                    onClick = onDelete,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BackupSheetButton(
    label: String,
    iconRes: Int,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color?,
    fontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 50.dp,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height),
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = containerColor.copy(alpha = 0.35f),
            disabledContentColor = contentColor.copy(alpha = 0.5f),
        ),
        border = borderColor?.let { BorderStroke(1.dp, it) },
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = contentColor,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            style = AnvilTextStyles.Body.copy(fontSize = fontSize, fontWeight = fontWeight),
            maxLines = 1,
        )
    }
}
