package com.example.ui.screens.servers

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.MainViewModel
import com.example.server.ServerStatus
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilSecondaryButton
import com.example.ui.console.AnvilConsole
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

@Composable
fun ServerConsoleScreen(viewModel: MainViewModel, serverId: String) {
    val logsByServer by viewModel.logsByServer.collectAsState()
    val runtimeStates by viewModel.runtimeStates.collectAsState()
    val playersByServer by viewModel.playersByServer.collectAsState()
    val logs = logsByServer[serverId].orEmpty()
    val status = runtimeStates[serverId]?.status ?: ServerStatus.STOPPED
    val playerNames = playersByServer[serverId].orEmpty().filter { it.online }.map { it.name }
    val commandHint = if (status == ServerStatus.WORLD_PROVISIONALLY_LOADED) {
        "minehost claim-imported-player <player>"
    } else {
        "Enter command…"
    }
    var showLogDialog by remember { mutableStateOf(false) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        uri?.let { viewModel.performLogExport(it, serverId) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnvilConsole(
            serverId = serverId,
            logs = logs,
            status = status,
            playerNames = playerNames,
            onSendCommand = { command -> viewModel.sendCommand(command, serverId) },
            commandPlaceholder = commandHint,
            onExportLogs = { showLogDialog = true },
            modifier = Modifier.fillMaxSize(),
        )
    }

    if (showLogDialog) {
        LogManagementDialog(
            onDismiss = { showLogDialog = false },
            onClearUiOnly = {
                viewModel.clearAndExportLogs(MainViewModel.LogClearChoice.UI_ONLY, serverId)
                showLogDialog = false
            },
            onClearUiAndFile = {
                viewModel.clearAndExportLogs(MainViewModel.LogClearChoice.UI_AND_FILE, serverId)
                showLogDialog = false
            },
            onExportBundle = {
                exportLauncher.launch("minehost-logs-${serverId.take(8)}.zip")
                showLogDialog = false
            },
        )
    }
}

@Composable
private fun LogManagementDialog(
    onDismiss: () -> Unit,
    onClearUiOnly: () -> Unit,
    onClearUiAndFile: () -> Unit,
    onExportBundle: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.card)
                    .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Clear and Export Logs",
                    style = AnvilTextStyles.ToolbarTitle,
                    color = colors.primaryText,
                )
                Text(
                    text = "Choose how you want to manage logs for this server. Exporting creates a redacted diagnostic ZIP for support.",
                    style = AnvilTextStyles.Body,
                    color = colors.secondaryText,
                    textAlign = TextAlign.Start,
                )
                Spacer(Modifier.height(2.dp))
                AnvilSecondaryButton(
                    text = "Clear UI Logs Only",
                    onClick = onClearUiOnly,
                    modifier = Modifier.fillMaxWidth(),
                )
                AnvilSecondaryButton(
                    text = "Clear UI and Real logs.txt",
                    onClick = onClearUiAndFile,
                    modifier = Modifier.fillMaxWidth(),
                )
                AnvilPrimaryButton(
                    text = "Export Redacted Log Bundle",
                    onClick = onExportBundle,
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }
    }
}
