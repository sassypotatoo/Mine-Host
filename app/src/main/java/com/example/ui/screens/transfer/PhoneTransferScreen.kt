package com.example.ui.screens.transfer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.example.MainViewModel
import com.example.MineHostApplication
import com.example.transfer.DiscoveredTransfer
import com.example.transfer.PhoneTransferManager
import com.example.transfer.PhoneTransferReceiveState
import com.example.transfer.PhoneTransferSendState
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.MineHostButton
import com.example.ui.components.MineHostScreen
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostGreen
import com.example.ui.theme.MineHostPurple
import com.example.ui.theme.MineHostRed
import com.example.ui.theme.MineHostTextPrimary
import com.example.ui.theme.MineHostTextSecondary
import com.example.ui.theme.PurpleSoft
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults

/**
 * F67 phone-to-phone transfer. The sending phone packages one real server and the
 * receiving phone restores it as a new local profile after verifying the archive
 * checksum. Transfer happens over the local network with a one-time pairing code.
 */
@Composable
fun PhoneTransferScreen(
    viewModel: MainViewModel,
    serverId: String? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as MineHostApplication
    val scope = rememberCoroutineScope()
    val manager = remember(app) {
        PhoneTransferManager(
            context = app,
            profileRepository = app.profileRepository,
            scope = scope,
        )
    }
    DisposableEffect(manager) {
        onDispose { manager.close() }
    }

    val profiles by viewModel.profiles.collectAsState()
    val sendState by manager.sendState.collectAsState()
    val receiveState by manager.receiveState.collectAsState()
    val devices by manager.devices.collectAsState()

    var mode by remember { mutableStateOf(0) }
    var selectedProfileId by remember { mutableStateOf(serverId.orEmpty()) }
    var pendingDevice by remember { mutableStateOf<DiscoveredTransfer?>(null) }
    var pairingCode by remember { mutableStateOf("") }

    LaunchedEffect(profiles, serverId) {
        if (selectedProfileId.isBlank() || profiles.none { it.id == selectedProfileId }) {
            selectedProfileId = serverId?.takeIf { id -> profiles.any { it.id == id } }
                ?: profiles.firstOrNull()?.id.orEmpty()
        }
    }
    LaunchedEffect(mode) {
        if (mode == 1 && receiveState is PhoneTransferReceiveState.Idle) {
            manager.startDiscovery()
        }
    }

    if (pendingDevice != null) {
        AlertDialog(
            onDismissRequest = {
                if (receiveState !is PhoneTransferReceiveState.Connecting &&
                    receiveState !is PhoneTransferReceiveState.Receiving &&
                    receiveState !is PhoneTransferReceiveState.Importing
                ) {
                    pendingDevice = null
                }
            },
            title = { Text("Pair with ${pendingDevice?.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter the 6-digit code shown on the sending phone.")
                    OutlinedTextField(
                        value = pairingCode,
                        onValueChange = { value -> pairingCode = value.filter(Char::isDigit).take(6) },
                        label = { Text("Pairing code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        shape = RoundedCornerShape(16.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pairingCode.length == 6,
                    onClick = {
                        val device = pendingDevice ?: return@TextButton
                        manager.resetReceive()
                        manager.receive(device, pairingCode)
                        pendingDevice = null
                    },
                ) { Text("Receive") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDevice = null }) { Text("Cancel") }
            },
        )
    }

    MineHostScreen(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)) {
        MineHostBrandHeader(showBack = true, onBack = onBack, compact = true)
        Box(Modifier.fillMaxWidth().height(110.dp)) {
            Column(Modifier.align(Alignment.CenterStart)) {
                Text("Phone transfer", style = MaterialTheme.typography.headlineMedium, color = MineHostTextPrimary)
                Spacer(Modifier.height(3.dp))
                Text(
                    "Move a full server between two phones on the same Wi-Fi network.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MineHostTextSecondary,
                )
            }
            Icon(
                imageVector = Icons.Outlined.PhoneAndroid,
                contentDescription = null,
                tint = MineHostPurple,
                modifier = Modifier.align(Alignment.CenterEnd).width(72.dp).height(72.dp),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = mode == 0,
                onClick = { mode = 0 },
                label = { Text("Send from this phone") },
                leadingIcon = { Icon(Icons.Outlined.Send, null) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PurpleSoft,
                    selectedLabelColor = MineHostPurple,
                ),
            )
            FilterChip(
                selected = mode == 1,
                onClick = { mode = 1 },
                label = { Text("Receive") },
                leadingIcon = { Icon(Icons.Outlined.Devices, null) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = GreenSoft,
                    selectedLabelColor = MineHostGreen,
                ),
            )
        }

        if (mode == 0) {
            SendPanel(
                profiles = profiles,
                selectedProfileId = selectedProfileId,
                onSelectProfile = { selectedProfileId = it },
                sendState = sendState,
                onStart = { manager.startSend(selectedProfileId) },
                onCancel = { manager.stopSend() },
            )
        } else {
            ReceivePanel(
                receiveState = receiveState,
                devices = devices,
                onStartDiscovery = { manager.startDiscovery() },
                onStopDiscovery = { manager.stopDiscovery() },
                onPickDevice = { device ->
                    pairingCode = ""
                    pendingDevice = device
                },
                onReset = {
                    manager.resetReceive()
                    manager.startDiscovery()
                },
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SendPanel(
    profiles: List<com.example.data.ServerProfile>,
    selectedProfileId: String,
    onSelectProfile: (String) -> Unit,
    sendState: PhoneTransferSendState,
    onStart: () -> Unit,
    onCancel: () -> Unit,
) {
    val busy = sendState is PhoneTransferSendState.Packaging ||
        sendState is PhoneTransferSendState.Waiting ||
        sendState is PhoneTransferSendState.Connected ||
        sendState is PhoneTransferSendState.Sending

    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("1. Choose a server", style = MaterialTheme.typography.titleMedium, color = MineHostTextPrimary)
            if (profiles.isEmpty()) {
                Text(
                    "No servers to send yet. Create a server first, then come back here.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MineHostTextSecondary,
                )
            } else {
                for (profile in profiles) {
                    val selected = profile.id == selectedProfileId
                    FilterChip(
                        selected = selected,
                        enabled = !busy,
                        onClick = { onSelectProfile(profile.id) },
                        label = { Text(profile.name) },
                        leadingIcon = { Icon(Icons.Outlined.PhoneAndroid, null) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PurpleSoft,
                            selectedLabelColor = MineHostPurple,
                        ),
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(10.dp))
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("2. Send to the other phone", style = MaterialTheme.typography.titleMedium, color = MineHostTextPrimary)
            when (sendState) {
                is PhoneTransferSendState.Idle -> {
                    Text(
                        "The server files and profile settings are packed into a verified archive. Keep this screen open while the other phone receives it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostTextSecondary,
                    )
                    MineHostButton(
                        text = "Start sending",
                        onClick = onStart,
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.Send,
                        enabled = selectedProfileId.isNotBlank() && profiles.isNotEmpty(),
                    )
                }
                is PhoneTransferSendState.Packaging -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.width(22.dp).height(22.dp), color = MineHostPurple)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Packaging ${sendState.serverName}…",
                            color = MineHostTextPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    MineHostButton(
                        text = "Cancel",
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        outlined = true,
                    )
                }
                is PhoneTransferSendState.Waiting -> {
                    Text(
                        "Waiting for another phone on the same Wi-Fi network…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostTextSecondary,
                    )
                    Text(
                        "Pairing code",
                        style = MaterialTheme.typography.labelLarge,
                        color = MineHostTextSecondary,
                    )
                    Text(
                        sendState.code,
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MineHostPurple,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "Sending ${sendState.serverName} from ${sendState.deviceName}. Enter this code on the receiving phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary,
                    )
                    if (sendState.note != null) {
                        Text(
                            sendState.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostRed,
                        )
                    }
                    MineHostButton(
                        text = "Stop sending",
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        outlined = true,
                    )
                }
                is PhoneTransferSendState.Connected -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Wifi, null, tint = MineHostGreen)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Connected to ${sendState.deviceName}. Preparing transfer…",
                            color = MineHostTextPrimary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    MineHostButton(
                        text = "Cancel",
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        outlined = true,
                    )
                }
                is PhoneTransferSendState.Sending -> {
                    Text(
                        "Sending ${sendState.serverName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostTextPrimary,
                    )
                    val progress = if (sendState.totalBytes > 0) {
                        (sendState.sentBytes.toFloat() / sendState.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MineHostPurple,
                    )
                    Text(
                        "${formatTransferBytes(sendState.sentBytes)} of ${formatTransferBytes(sendState.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary,
                    )
                    MineHostButton(
                        text = "Cancel",
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        outlined = true,
                    )
                }
                is PhoneTransferSendState.Completed -> {
                    Text(
                        "${sendState.serverName} was sent successfully.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostTextPrimary,
                    )
                    Text(
                        "The receiving phone imported it as a new server profile.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary,
                    )
                    MineHostButton(
                        text = "Send another",
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.Refresh,
                    )
                }
                is PhoneTransferSendState.Failed -> {
                    Text(
                        sendState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostRed,
                    )
                    MineHostButton(
                        text = "Back",
                        onClick = onCancel,
                        modifier = Modifier.fillMaxWidth(),
                        outlined = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceivePanel(
    receiveState: PhoneTransferReceiveState,
    devices: List<DiscoveredTransfer>,
    onStartDiscovery: () -> Unit,
    onStopDiscovery: () -> Unit,
    onPickDevice: (DiscoveredTransfer) -> Unit,
    onReset: () -> Unit,
) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (receiveState) {
                is PhoneTransferReceiveState.Idle -> {
                    Text(
                        "Find another phone that is sending a MineHost server on this Wi-Fi network.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostTextSecondary,
                    )
                    MineHostButton(
                        text = "Find nearby phones",
                        onClick = onStartDiscovery,
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.Wifi,
                    )
                }
                is PhoneTransferReceiveState.Discovering -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.width(22.dp).height(22.dp), color = MineHostGreen)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Looking for phones on your Wi-Fi network…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MineHostTextPrimary,
                        )
                    }
                    if (devices.isEmpty()) {
                        Text(
                            "Keep the sending phone on its Phone transfer screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostTextSecondary,
                        )
                    } else {
                        for (device in devices) {
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 18.dp,
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.PhoneAndroid, null, tint = MineHostGreen)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(device.displayName, color = MineHostTextPrimary)
                                        Text(
                                            device.host.hostAddress.orEmpty(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MineHostTextSecondary,
                                        )
                                    }
                                    TextButton(onClick = { onPickDevice(device) }) { Text("Receive") }
                                }
                            }
                        }
                    }
                    MineHostButton(
                        text = "Stop searching",
                        onClick = onStopDiscovery,
                        modifier = Modifier.fillMaxWidth(),
                        outlined = true,
                    )
                }
                is PhoneTransferReceiveState.Connecting -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.width(22.dp).height(22.dp), color = MineHostGreen)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Connecting to ${receiveState.serviceName}…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MineHostTextPrimary,
                        )
                    }
                }
                is PhoneTransferReceiveState.Receiving -> {
                    Text(
                        "Receiving ${receiveState.serverName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostTextPrimary,
                    )
                    val progress = if (receiveState.totalBytes > 0) {
                        (receiveState.receivedBytes.toFloat() / receiveState.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth(),
                        color = MineHostGreen,
                    )
                    Text(
                        "${formatTransferBytes(receiveState.receivedBytes)} of ${formatTransferBytes(receiveState.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary,
                    )
                }
                is PhoneTransferReceiveState.Importing -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.width(22.dp).height(22.dp), color = MineHostGreen)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Restoring ${receiveState.serverName} as a new server…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MineHostTextPrimary,
                        )
                    }
                }
                is PhoneTransferReceiveState.Completed -> {
                    Text(
                        "Imported ${receiveState.profileName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MineHostTextPrimary,
                    )
                    Text(
                        "The server is now in your server list. Start it from its server page.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostTextSecondary,
                    )
                    MineHostButton(
                        text = "Receive another",
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        icon = Icons.Outlined.Refresh,
                    )
                }
                is PhoneTransferReceiveState.Failed -> {
                    Text(
                        receiveState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MineHostRed,
                    )
                    MineHostButton(
                        text = "Back to devices",
                        onClick = onReset,
                        modifier = Modifier.fillMaxWidth(),
                        outlined = true,
                    )
                }
            }
        }
    }
}

private fun formatTransferBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.1f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
