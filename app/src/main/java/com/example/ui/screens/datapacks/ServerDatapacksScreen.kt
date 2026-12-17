package com.example.ui.screens.datapacks

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.server.datapack.DatapackEntry
import com.example.server.ServerStatus
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun ServerDatapacksScreen(
    viewModel: MainViewModel,
    serverId: String,
    onBack: () -> Unit,
) {
    val datapacks by viewModel.datapacks.collectAsState()
    val operation by viewModel.operationInProgress.collectAsState()
    val runtimeStates by viewModel.runtimeStates.collectAsState()
    val status = runtimeStates[serverId]?.status ?: ServerStatus.STOPPED
    val canModify = status != ServerStatus.ONLINE && status != ServerStatus.STARTING && status != ServerStatus.PREPARING && status != ServerStatus.DOWNLOADING
    var query by remember { mutableStateOf("") }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { viewModel.importDatapack(it, serverId) }
    }
    LaunchedEffect(serverId) {
        viewModel.selectServer(serverId)
        viewModel.refreshDatapacks(serverId)
    }
    val visible = datapacks.filter { it.displayName.contains(query, true) }

    MineHostScreen(scrollable = false, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)) {
        MineHostBrandHeader(showBack = true, onBack = onBack, compact = true)
        Box(Modifier.fillMaxWidth().height(110.dp)) {
            MineHostPageTitle("Datapacks", "World datapacks load on the next server restart.", Modifier.align(Alignment.CenterStart))
            PastelIcon(Icons.Outlined.Inventory2, MineHostPurple, PurpleSoft, Modifier.align(Alignment.CenterEnd), 80.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftIconButton(
                Icons.Outlined.Add, "Import .zip",
                { if (canModify) launcher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                tint = if (canModify) MineHostTextPrimary else MineHostTextSecondary,
            )
            Spacer(Modifier.weight(1f))
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
            placeholder = { Text("Search installed datapacks…") },
            leadingIcon = { Icon(Icons.Outlined.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = Color.White.copy(alpha = 0.65f),
                focusedContainerColor = Color.White
            )
        )
        if (visible.isEmpty()) {
            GlassCard(Modifier.weight(1f).fillMaxWidth()) {
                EmptyState(
                    "No datapacks installed",
                    "Import a .zip datapack (it must contain pack.mcmeta at its root). Changes load on restart.",
                    icon = Icons.Outlined.Inventory2,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                items(visible, key = { it.fileName }) { pack ->
                    DatapackRow(
                        pack = pack,
                        busy = operation,
                        canModify = canModify,
                        onToggle = { enabled -> viewModel.setDatapackEnabled(pack.fileName, enabled, serverId) },
                        onDelete = { viewModel.deleteDatapack(pack.fileName, serverId) },
                    )
                }
                item {
                    MineHostButton("Regenerate welcome pack",
                        { viewModel.installWelcomeDatapack(serverId) },
                        Modifier.fillMaxWidth(), icon = Icons.Outlined.AutoFixHigh, outlined = true, enabled = canModify)
                }
            }
        }
    }
}

@Composable
private fun DatapackRow(
    pack: DatapackEntry,
    busy: Boolean,
    canModify: Boolean,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 20.dp) {
        Row(modifier = Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            PastelIcon(
                icon = Icons.Outlined.Inventory2,
                tint = if (pack.enabled) MineHostPurple else MineHostTextSecondary,
                background = if (pack.enabled) PurpleSoft else MineHostSurfaceVariant,
                size = 54.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(pack.displayName, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(
                        text = if (pack.enabled) "Enabled" else "Disabled",
                        color = if (pack.enabled) MineHostPurple else MineHostTextSecondary,
                        background = if (pack.enabled) PurpleSoft else MineHostSurfaceVariant,
                        showDot = false
                    )
                }
                Text(pack.fileName, style = MaterialTheme.typography.bodySmall, color = MineHostTextSecondary)
                Text(
                    "${formatSize(pack.sizeBytes)} • " + if (canModify) "stop server to change" else "changes load on restart",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (canModify) MineHostBlue else MineHostOrange
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Switch(
                    checked = pack.enabled,
                    onCheckedChange = if (canModify) onToggle else null,
                    enabled = canModify && !busy,
                    colors = SwitchDefaults.colors(checkedTrackColor = MineHostPurple)
                )
                OutlinedButton(onClick = onDelete, enabled = canModify && !busy) {
                    Text("Remove")
                }
            }
        }
    }
}

private fun formatSize(b: Long) = if (b >= 1_048_576) "%.1f MB".format(b / 1_048_576f) else "${b / 1024} KB"
