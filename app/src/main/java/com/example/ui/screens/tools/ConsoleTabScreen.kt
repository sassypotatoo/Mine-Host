package com.example.ui.screens.tools

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.R
import com.example.data.ServerEdition
import com.example.server.ServerStatus
import com.example.server.template.TemplateRegistry
import com.example.ui.components.AnvilCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.MineHostScreen
import com.example.ui.console.AnvilConsole
import com.example.ui.navigation.MineHostDestination
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import com.example.ui.theme.MineHostBackgroundTop
import java.util.concurrent.TimeUnit

@Composable
fun ConsoleTabScreen(viewModel: MainViewModel, onNavigate: (String) -> Unit) {
    val logsByServer by viewModel.logsByServer.collectAsState()
    val runtimeStates by viewModel.runtimeStates.collectAsState()
    val metricsByServer by viewModel.metricsByServer.collectAsState()
    val playersByServer by viewModel.playersByServer.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val colors = AnvilThemeTokens.colors

    MineHostScreen(
        scrollable = false,
        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
        modifier = Modifier.background(MineHostBackgroundTop),
    ) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            MineHostBrandHeader(
                compact = true,
                onProfile = { onNavigate(MineHostDestination.Profile.route) },
                onNotifications = { onNavigate(MineHostDestination.Notifications.route) },
                showNotifications = false,
            )

            if (profiles.isEmpty()) {
                Text(
                    "No servers available",
                    color = colors.secondaryText,
                    style = AnvilTextStyles.Body,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(profiles, key = { it.id }) { profile ->
                        val runtimeState = runtimeStates[profile.id]
                        val metrics = metricsByServer[profile.id]
                        val logs = logsByServer[profile.id].orEmpty()
                        val players = playersByServer[profile.id].orEmpty()
                        val status = runtimeState?.status ?: ServerStatus.STOPPED

                        ServerConsoleCard(
                            serverId = profile.id,
                            serverName = profile.name,
                            edition = profile.edition,
                            engineId = profile.engineId,
                            status = status,
                            logs = logs,
                            metrics = metrics,
                            playerCount = players.size,
                            playerNames = players.filter { it.online }.map { it.name },
                            uptimeMillis = runtimeState?.uptimeMillis,
                            onStart = { viewModel.requestServerStart(profile.id) },
                            onStop = { viewModel.stopServer(profile.id) },
                            onRestart = { viewModel.restartServer(profile.id) },
                            onSendCommand = { cmd -> viewModel.sendCommand(cmd, profile.id) },
                            onClearLogs = { viewModel.clearLogs(profile.id) },
                        )
                    }

                    item { Spacer(modifier = Modifier.height(110.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ServerConsoleCard(
    serverId: String,
    serverName: String,
    edition: ServerEdition,
    engineId: String,
    status: ServerStatus,
    logs: List<String>,
    metrics: com.example.data.RuntimeMetrics?,
    playerCount: Int,
    playerNames: List<String>,
    uptimeMillis: Long?,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onSendCommand: (String) -> Unit,
    onClearLogs: () -> Unit = {},
) {
    val colors = AnvilThemeTokens.colors
    var expanded by remember { mutableStateOf(false) }

    val engineName = TemplateRegistry.getTemplate(engineId)?.name ?: engineId
    val editionLabel = if (edition == ServerEdition.JAVA) "Java" else "Bedrock"
    val isRunning = status == ServerStatus.ONLINE || status == ServerStatus.WORLD_PROVISIONALLY_LOADED
    val isTransitioning = status == ServerStatus.STARTING || status == ServerStatus.STOPPING
    val statusColor = statusColor(status, colors)

    AnvilCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        containerColor = colors.card,
        borderColor = colors.border,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(statusColor),
                )
                Column(Modifier.weight(1f)) {
                    Text(
                        text = serverName,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp),
                        color = colors.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "$editionLabel • $engineName",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = status.name,
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 11.sp),
                    color = statusColor,
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { expanded = !expanded },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        modifier = Modifier.size(22.dp),
                        tint = colors.secondaryText,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            MetricChip(
                label = "CPU",
                value = metrics?.cpuPercent?.let { "${String.format("%.0f", it)}%" } ?: "—",
            )
            MetricChip(
                label = "RAM",
                value = metrics?.ramBytes?.let { formatBytes(it) } ?: "—",
            )
            MetricChip(
                label = "Players",
                value = if (isRunning) "$playerCount" else "—",
            )
            if (uptimeMillis != null && uptimeMillis > 0) {
                MetricChip(
                    label = "Up",
                    value = formatDuration(uptimeMillis),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!isRunning) {
                ConsoleControlButton(
                    label = "Start",
                    iconRes = R.drawable.anvil_ic_play_solid,
                    container = colors.accent,
                    contentColor = colors.background,
                    enabled = !isTransitioning,
                    onClick = onStart,
                )
            } else {
                ConsoleControlButton(
                    label = "Stop",
                    iconRes = R.drawable.anvil_ic_stop,
                    container = colors.cardTinted,
                    contentColor = colors.danger,
                    borderColor = colors.border,
                    enabled = !isTransitioning,
                    onClick = onStop,
                )
                ConsoleControlButton(
                    label = "Restart",
                    iconRes = null,
                    container = colors.cardTinted,
                    contentColor = colors.primaryText,
                    borderColor = colors.border,
                    enabled = !isTransitioning,
                    onClick = onRestart,
                )
            }
        }

        if (expanded) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
            ) {
                AnvilConsole(
                    serverId = serverId,
                    logs = logs,
                    status = status,
                    playerNames = playerNames,
                    onSendCommand = onSendCommand,
                    onClearLogs = onClearLogs,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            if (playerNames.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Online: ${playerNames.joinToString(", ")}",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ConsoleControlButton(
    label: String,
    iconRes: Int?,
    container: Color,
    contentColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    borderColor: Color? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .height(40.dp)
            .clip(shape)
            .background(if (enabled) container else container.copy(alpha = 0.5f))
            .then(
                if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier,
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = contentColor.copy(alpha = if (enabled) 1f else 0.4f),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp),
            color = contentColor.copy(alpha = if (enabled) 1f else 0.4f),
        )
    }
}

@Composable
private fun MetricChip(label: String, value: String) {
    val colors = AnvilThemeTokens.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp),
            color = colors.primaryText,
        )
        Text(
            text = label,
            style = AnvilTextStyles.BodySmall.copy(fontSize = 10.sp),
            color = colors.secondaryText,
        )
    }
}

private fun statusColor(status: ServerStatus, colors: com.example.ui.theme.AnvilColors): Color = when (status) {
    ServerStatus.ONLINE -> colors.accent
    ServerStatus.STOPPED -> colors.danger
    ServerStatus.STARTING -> colors.editionBedrock
    ServerStatus.STOPPING -> colors.danger.copy(alpha = 0.7f)
    ServerStatus.FAILED -> colors.danger
    ServerStatus.CRASHED -> colors.danger
    ServerStatus.WORLD_PROVISIONALLY_LOADED -> colors.accent.copy(alpha = 0.8f)
    else -> colors.secondaryText
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${String.format("%.0f", kb)} KB"
    val mb = kb / 1024.0
    if (mb < 1024) return "${String.format("%.1f", mb)} MB"
    val gb = mb / 1024.0
    return "${String.format("%.1f", gb)} GB"
}

private fun formatDuration(millis: Long): String {
    val hours = TimeUnit.MILLISECONDS.toHours(millis)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}
