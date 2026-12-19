package com.example.ui.screens.network

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberScrollState
import androidx.compose.ui.platform.LocalContext
import com.example.server.engine.DiscoveredServer
import com.example.server.engine.ServerType
import com.example.server.engine.NetherNetProber
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.MineHostPageTitle
import com.example.ui.components.PastelIcon
import com.example.ui.components.StatusBadge
import com.example.ui.theme.*

@Composable
fun NetworkDiscoveryScreen(
    onBack: () -> Unit
) {
    var discoveredServers by remember { mutableStateOf<List<DiscoveredServer>>(emptyList()) }
    var isDiscovering by remember { mutableStateOf(false) }
    var discoveryError by remember { mutableStateOf<String?>(null) }
    var scanMode by remember { mutableStateOf(ScanMode.LAN) }

    val context = LocalContext.current

    // Get WiFi multicast lock capability
    val wifiManager = remember {
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
    }

    LaunchedEffect(isDiscovering) {
        if (isDiscovering && discoveredServers.isEmpty()) {
            discoverServers(context, wifiManager) { servers, error ->
                discoveredServers = servers
                if (error != null) {
                    discoveryError = error
                }
                isDiscovering = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MineHostBackgroundTop, MineHostBackgroundBottom)))
            .padding(horizontal = 16.dp)
    ) {
        MineHostBrandHeader(showBack = true, onBack = onBack, compact = true)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            MineHostPageTitle(
                title = "Network Discovery",
                subtitle = "Find Minecraft servers on your local network"
            )

            Spacer(Modifier.height(16.dp))

            // Scan mode selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Scan Mode:",
                    style = MaterialTheme.typography.titleSmall,
                    color = MineHostTextPrimary
                )

                // LAN Scan
                AssistChip(
                    selected = scanMode == ScanMode.LAN,
                    onSelectedChange = {
                        scanMode = ScanMode.LAN
                        discoveredServers = emptyList()
                        discoveryError = null
                    },
                    label = { Text("LAN Scan") },
                    colors = AssistChipDefaults.assistChipColors(
                        selectedContainerColor = MineHostBlue,
                        selectedLabelColor = Color.White
                    )
                )

                // Quick Scan
                AssistChip(
                    selected = scanMode == ScanMode.QUICK,
                    onSelectedChange = {
                        scanMode = ScanMode.QUICK
                        discoveredServers = emptyList()
                        discoveryError = null
                    },
                    label = { Text("Quick Scan") },
                    colors = AssistChipDefaults.assistChipColors(
                        selectedContainerColor = MineHostBlue,
                        selectedLabelColor = Color.White
                    )
                )
            }

            Spacer(Modifier.height(12.dp))

            // Start discovery button
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    isDiscovering = true
                    discoveryError = null
                    discoveredServers = emptyList()
                }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val icon = if (isDiscovering) Icons.Default.Hourglasses else Icons.Default.Search
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = if (isDiscovering) MineHostTextSecondary else MineHostBlue
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Start Network Discovery",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                            color = MineHostTextPrimary
                        )
                        Text(
                            if (isDiscovering) "Scanning for servers..." else
                                "Scan your local network for Minecraft servers",
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostTextSecondary
                        )
                    }
                    if (isDiscovering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MineHostBlue
                        )
                    } else {
                        Icon(
                            Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MineHostBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Error state
            discoveryError?.let { error ->
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Error,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Results header
            if (discoveredServers.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Discovered Servers (${discoveredServers.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MineHostTextPrimary
                    )
                    TextButton(onClick = {
                        discoveredServers = emptyList()
                        discoveryError = null
                    }) {
                        Text("Clear")
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Server list
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(discoveredServers, key = { "${it.host}:${it.port}" }) { server ->
                    ServerDiscoveryCard(
                        server = server,
                        onClick = {
                            // Navigate to server creation with discovered host/port
                        }
                    )
                }
            }

            // Empty state
            if (discoveredServers.isEmpty() && !isDiscovering) {
                GlassCard(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Wifi,
                            contentDescription = null,
                            tint = MineHostTextSecondary.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "No servers discovered",
                            style = MaterialTheme.typography.titleMedium,
                            color = MineHostTextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Start a scan to discover Minecraft servers on your local network. " +
                                "Make sure you're connected to the same WiFi network.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostTextSecondary,
                            textAlign = androidx.compose.ui.text.TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Refresh button
        if (discoveredServers.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(
                    onClick = {
                        isDiscovering = true
                        discoveredServers = emptyList()
                        discoveryError = null
                    },
                    enabled = !isDiscovering
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Refresh discovery",
                        tint = MineHostBlue
                    )
                }
            }
        }
    }
}

/**
 * Card displaying a discovered server's information.
 */
@Composable
private fun ServerDiscoveryCard(
    server: DiscoveredServer,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Type icon
                val typeIcon = when (server.serverType) {
                    ServerType.BEDROCK -> Icons.Default.Cube
                    ServerType.JAVA -> Icons.Default.Code
                    ServerType.NETHERNET -> Icons.Default.UsbDial
                    ServerType.UNKNOWN -> Icons.Outlined.Help
                }
                val typeColor = when (server.serverType) {
                    ServerType.BEDROCK -> MineHostGreen
                    ServerType.JAVA -> MineHostBlue
                    ServerType.NETHERNET -> MineHostOrange
                    ServerType.UNKNOWN -> MineHostTextSecondary
                }

                PastelIcon(
                    icon = typeIcon,
                    tint = typeColor,
                    background = typeColor.copy(alpha = 0.1f),
                    size = 40.dp
                )
                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${server.host}:${server.port}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MineHostTextPrimary
                    )
                    Text(
                        when (server.serverType) {
                            ServerType.BEDROCK -> "Bedrock Server"
                            ServerType.JAVA -> "Java Server"
                            ServerType.NETHERNET -> "NetherNet Server"
                            ServerType.UNKNOWN -> "Unknown Server Type"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary
                    )
                }

                // Status badge
                StatusBadge(
                    text = if (server.isResponding) "Online" else "Offline",
                    color = if (server.isResponding) MineHostGreen else MineHostTextSecondary,
                    background = if (server.isResponding) GreenSoft else MineHostTextSecondary.copy(alpha = 0.2f)
                )
            }

            // Server details
            Spacer(Modifier.height(8.dp))

            // Bedrock details
            server.bedrockRakNet?.let { result ->
                if (result.responded) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Sensor,
                            contentDescription = null,
                            tint = MineHostGreen.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Protocol: ${result.minecraftVersion}, Players: ${result.currentPlayers ?: 0}/${result.maxPlayers ?: 0}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MineHostTextSecondary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }

            // NetherNet details
            server.netherNet?.let { result ->
                if (result.responded) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.SignalCellular4Bar,
                            contentDescription = null,
                            tint = MineHostOrange.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "NetherNet v${result.dataVersion ?: "?"} • Transport: ${result.transportLayer ?: "?"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MineHostTextSecondary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }

            // Java details
            server.javaStatus?.let { result ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Code,
                        contentDescription = null,
                        tint = MineHostBlue.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Java ${result.versionName ?: "?"}: ${result.onlinePlayers ?: 0}/${result.maxPlayers ?: 0} players",
                        style = MaterialTheme.typography.labelSmall,
                        color = MineHostTextSecondary
                    )
                }
                Spacer(Modifier.height(4.dp))
            }

            // Error
            server.error?.let { error ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Error,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        error,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

/**
 * Discovery coroutine that probes discovered servers.
 */
private suspend fun discoverServers(
    context: android.content.Context,
    wifiManager: WifiManager?,
    onResult: (servers: List<DiscoveredServer>, error: String?) -> Unit
) {
    try {
        // Acquire multicast lock for discovery
        var acquiredLock = false
        wifiManager?.let {
            val lock = it.createMulticastLock("NetherNetProberDiscovery")
            if (lock?.isHeld == false) {
                lock.acquire()
                acquiredLock = true
            }
        }

        // Perform LAN discovery
        val servers = NetherNetProber.discoverOnLan(
            context = context,
            port = 19132,
            timeoutMs = 2000L
        )

        // Filter out loopback and invalid results
        val validServers = servers.filter { server ->
            !server.host.startsWith("127.") &&
            !server.host.startsWith("::1") &&
            server.responded
        }

        onResult(validServers, null)
    } catch (e: Exception) {
        onResult(emptyList(), "Discovery failed: ${e.message}")
    }
}

/**
 * Scan modes for network discovery.
 */
enum class ScanMode {
    LAN, QUICK
}

        // Filter out loopback and invalid results
        val validServers = servers.filter { server ->
            !server.host.startsWith("127.") &&
            !server.host.startsWith("::1") &&
            server.responded
        }

        onResult(validServers, null)
    } catch (e: Exception) {
        onResult(emptyList(), "Discovery failed: ${e.message}")
    }
}

/**
 * Scan modes for network discovery.
 */
enum class ScanMode {
    LAN, QUICK
}