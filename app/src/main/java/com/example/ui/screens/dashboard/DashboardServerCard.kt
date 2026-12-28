package com.example.ui.screens.dashboard

import android.content.ActivityNotFoundException
import android.content.Intent
import android.text.format.DateUtils
import android.text.format.Formatter
import android.widget.Toast
import java.io.File
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.CompatibilityStatus
import com.example.data.DashboardServerCardUiModel
import com.example.connectionhelp.ConnectionHelpFacts
import com.example.connectionhelp.ConnectionHelpPresentation
import com.example.connectionhelp.ConnectionHelpSheet
import com.example.server.NetworkUtils
import com.example.server.ServerStatus
import com.example.server.isActiveOperation
import com.example.server.isBlocking
import com.example.server.isTransitioning
import com.example.ui.components.AnvilBottomSheet
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilCardRow
import com.example.ui.components.AnvilCardRowDivider
import com.example.ui.components.AnvilChip
import com.example.ui.components.AnvilIconButton
import com.example.ui.components.AnvilStatusDot
import com.example.ui.components.BlockTrackMode
import com.example.ui.components.BlockTrackView
import com.example.ui.components.SegmentBand
import com.example.ui.components.SegmentBandState
import com.example.ui.components.SegmentedProgressView
import com.example.ui.components.ServerWorldArtwork
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val AddressPillText = Color(0xFFFB923C)
private val AddressPillBg = Color(0x15FB923C)
private val AddressPillBorder = Color(0x40FB923C)

@Composable
fun DashboardServerCard(
    server: DashboardServerCardUiModel,
    onStart: (String) -> Unit,
    onStop: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClick: (String) -> Unit,
    onFiles: (String) -> Unit = {},
    onSettings: (String) -> Unit = {},
    onMap: (String) -> Unit = {},
    onConsole: (String) -> Unit = {},
    onNetworkAccess: (String) -> Unit = {},
    startupStatus: String? = null,
    pregenRunning: Boolean = false,
    onViewPregenMap: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val colors = AnvilThemeTokens.colors
    val isBusy = server.status.isActiveOperation()
    val isSleeping = server.status == ServerStatus.SLEEPING
    val holdsRuntime = server.status.isBlocking()
    val canStop = holdsRuntime && !isSleeping
    val isStopped = server.status == ServerStatus.STOPPED
    val isOnline = server.status == ServerStatus.ONLINE
    val statsCard = DashboardStatsPresentation.cardFor(
        server.status,
        isSleeping,
        server.offlineLastOnlineAtMillis,
    )
    var showMore by remember(server.serverId) { mutableStateOf(false) }
    var showConnectionHelp by remember(server.serverId) { mutableStateOf(false) }

    val connectionString = if (server.ipAddress != null) "${server.ipAddress}:${server.port}" else "127.0.0.1:${server.port}"

    val statusColor = when (server.status) {
        ServerStatus.ONLINE,
        ServerStatus.WORLD_VERIFIED -> colors.statusOnline
        ServerStatus.STOPPED -> colors.statusOffline
        ServerStatus.SLEEPING -> colors.setupBlue
        ServerStatus.STARTING,
        ServerStatus.PREPARING,
        ServerStatus.DOWNLOADING,
        ServerStatus.PROCESS_STARTED,
        ServerStatus.NETWORK_READY,
        ServerStatus.ENGINE_READY,
        ServerStatus.WORLD_PROVISIONALLY_LOADED,
        ServerStatus.STOPPING -> colors.statusYellow
        else -> colors.statusRed
    }
    val statusText = when (server.status) {
        ServerStatus.ONLINE -> "ONLINE"
        ServerStatus.SLEEPING -> "SLEEPING"
        ServerStatus.STOPPED -> "OFFLINE"
        ServerStatus.STARTING -> "STARTING…"
        ServerStatus.STOPPING -> "STOPPING…"
        else -> server.status.name
    }

    if (showMore) {
        AnvilBottomSheet(
            onDismissRequest = { showMore = false },
            title = server.serverName,
            subtitle = server.engineName
        ) {
            AnvilCard(contentPadding = PaddingValues(0.dp)) {
                AnvilCardRow(
                    iconRes = R.drawable.anvil_ic_map,
                    title = "Live map",
                    subtitle = "Open the world map viewer",
                    onClick = {
                        showMore = false
                        onMap(server.serverId)
                    },
                    containerColor = colors.cardTinted,
                    iconTint = colors.primaryText
                )
                AnvilCardRowDivider()
                AnvilCardRow(
                    iconRes = R.drawable.anvil_ic_trash,
                    title = "Delete server",
                    subtitle = if (holdsRuntime || isBusy) "Stop the server before deleting" else "Remove this server and its files",
                    onClick = {
                        if (!holdsRuntime && !isBusy) {
                            showMore = false
                            onDelete(server.serverId)
                        }
                    },
                    enabled = !holdsRuntime && !isBusy,
                    containerColor = colors.danger.copy(alpha = 0.14f),
                    iconTint = colors.danger,
                    showChevron = false
                )
            }
        }
    }

    if (showConnectionHelp) {
        val helpAddress = if (server.status == ServerStatus.ONLINE) {
            server.ipAddress?.takeIf { it.isNotBlank() }
        } else {
            NetworkUtils.getLocalIpAddress(context)
        }
        ConnectionHelpSheet(
            facts = ConnectionHelpFacts(
                serverName = server.serverName,
                isJavaEdition = server.isJavaEdition,
                serverStatus = server.status,
                address = helpAddress,
                port = server.port,
                currentPlayers = server.currentPlayers,
                maxPlayers = server.maxPlayers,
                minecraftVersion = server.minecraftVersion,
                whitelistEnabled = server.whitelistEnabled,
                geyserEnabled = server.geyserEnabled,
                onlineMode = server.onlineMode,
            ),
            onDismiss = { showConnectionHelp = false },
            onOpenSettings = { onSettings(server.serverId) },
            onOpenConsole = { onConsole(server.serverId) },
            onOpenNetworkAccess = { onNetworkAccess(server.serverId) },
            onOpenOverview = { onClick(server.serverId) },
            onStartServer = { onStart(server.serverId) },
        )
    }

    AnvilCard(
        modifier = modifier.fillMaxWidth(),
        onClick = { onClick(server.serverId) }
    ) {
        // Status + uptime + recovered connection-help entry chip
        Box(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnvilStatusDot(color = statusColor, size = 12.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = AnvilTextStyles.BodySmall.copy(
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = colors.secondaryText,
                    maxLines = 1
                )
                if (!isStopped && !isSleeping && server.uptimeMillis != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = formatUptime(server.uptimeMillis),
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (ConnectionHelpPresentation.shouldShowEntry(server.status)) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(y = (-14).dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { showConnectionHelp = true }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_help_circle),
                        contentDescription = null,
                        tint = colors.secondaryText,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = ConnectionHelpPresentation.ENTRY_LABEL,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = colors.secondaryText,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Server icon + name/engine
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.cardTinted)
            ) {
                ServerWorldArtwork(
                    customIconPath = server.customIconPath,
                    activeWorldPath = server.activeWorldPath,
                    modifier = Modifier.fillMaxSize(),
                    corner = 8.dp,
                    iconStyle = server.iconStyle,
                    serverName = server.serverName,
                    iconSeed = server.iconSeed,
                    serverId = server.serverId
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = server.serverName,
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    color = colors.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = server.engineName,
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!server.compatibilitySummary.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = server.compatibilitySummary,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = if (server.compatibilitySummary.startsWith("Compatibility warning")) colors.warn else colors.secondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (server.status != ServerStatus.STOPPED) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CompatibilityChip(label = "Net", status = server.networkCompatibility)
                CompatibilityChip(label = "World", status = server.worldCompatibility)
            }
        }

        // Connection address card (real address only while ONLINE)
        if (isOnline) {
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.cardElevated)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            clipboardManager.setText(AnnotatedString(connectionString))
                            Toast.makeText(context, "Address copied", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(AddressPillBg)
                            .border(1.dp, AddressPillBorder, RoundedCornerShape(50))
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "SERVER IP",
                            style = AnvilTextStyles.CardTitle.copy(fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
                            color = AddressPillText,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = connectionString,
                        style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, "Join my Minecraft server at $connectionString")
                                    type = "text/plain"
                                }
                                try {
                                    context.startActivity(Intent.createChooser(sendIntent, null))
                                } catch (_: ActivityNotFoundException) {
                                    Toast.makeText(context, "No app available to share the address", Toast.LENGTH_SHORT).show()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_share_nodes),
                            contentDescription = "Share address",
                            tint = colors.secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // Real startup setup progress (BentoBox / Chunky pre-generation preflight)
        if (!startupStatus.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            StartupProgressBlock(
                statusText = startupStatus,
                pregenRunning = pregenRunning,
                onViewPregenMap = { onViewPregenMap(server.serverId) }
            )
        }

        // Recovered stats switcher: live stats, offline history, saving card, or nothing.
        AnimatedContent(
            targetState = statsCard,
            transitionSpec = {
                fadeIn(tween(DashboardStatsPresentation.FADE_IN_MS)) togetherWith
                    fadeOut(tween(DashboardStatsPresentation.FADE_OUT_MS))
            },
            label = "dashboard_stats_card"
        ) { card ->
            when (card) {
                DashboardStatsCard.SAVING -> {
                    Spacer(Modifier.height(12.dp))
                    SavingWorldCard()
                }
                DashboardStatsCard.OFFLINE -> {
                    Spacer(Modifier.height(12.dp))
                    val serverId = server.serverId
                    val lastOnlineAt = server.offlineLastOnlineAtMillis
                    var worldSizeBytes by remember(serverId, lastOnlineAt) {
                        mutableStateOf(DashboardWorldSize.cachedBytes(serverId, lastOnlineAt))
                    }
                    LaunchedEffect(serverId, lastOnlineAt) {
                        if (worldSizeBytes == null) {
                            val worldsPath = server.worldsDirectoryPath?.takeIf { it.isNotBlank() }
                            val computed = withContext(Dispatchers.IO) {
                                if (worldsPath == null) {
                                    0L
                                } else {
                                    DashboardWorldSize.directorySizeBytes(File(worldsPath))
                                }
                            }
                            DashboardWorldSize.storeBytes(serverId, lastOnlineAt, computed)
                            worldSizeBytes = computed
                        }
                    }
                    OfflineStatsCard(
                        lastOnlineAtMillis = lastOnlineAt,
                        peakPlayers = server.offlinePeakPlayers,
                        worldSizeBytes = worldSizeBytes,
                    )
                }
                DashboardStatsCard.LIVE -> {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.cardElevated)
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatCell(
                            iconRes = R.drawable.anvil_ic_bench_cpu,
                            label = "CPU",
                            value = server.cpuPercent?.let { "${it.toInt()}%" } ?: "-",
                            valueColor = colors.contrast,
                            modifier = Modifier.weight(1f)
                        )
                        Box(Modifier.width(1.dp).height(32.dp).background(colors.border))
                        StatCell(
                            iconRes = R.drawable.anvil_ic_bench_tps,
                            label = "TPS",
                            value = server.tps?.let { "%.1f".format(it) } ?: "-",
                            valueColor = colors.highlight,
                            modifier = Modifier.weight(1f)
                        )
                        Box(Modifier.width(1.dp).height(32.dp).background(colors.border))
                        StatCell(
                            iconRes = R.drawable.anvil_ic_memory,
                            label = "RAM",
                            value = server.ramUsedBytes?.let { formatBytes(it) } ?: "-",
                            valueColor = colors.contrast,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                DashboardStatsCard.NONE -> Unit
            }
        }

        if (isSleeping) {
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.cardElevated)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardTinted),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_moon),
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Saving battery",
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
                        color = colors.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Wakes up when a player joins",
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.accent.copy(alpha = if (server.isStartEnabled) 1f else 0.35f))
                        .clickable(enabled = server.isStartEnabled) { onStart(server.serverId) }
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_play_solid),
                        contentDescription = null,
                        tint = colors.background,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Wake now",
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp, lineHeight = 16.sp),
                        color = colors.background,
                        maxLines = 1
                    )
                }
            }
        }

        if (!server.blockingReason.isNullOrBlank() && !isOnline) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = server.blockingReason,
                style = AnvilTextStyles.BodySmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.danger
            )
        }

        Spacer(Modifier.height(16.dp))

        // Action row: Start/Stop + Files + Settings + More
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val primaryEnabled = if (canStop) server.isStopEnabled else server.isStartEnabled
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(43.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(colors.cardTinted.copy(alpha = if (primaryEnabled) 1f else 0.55f))
                    .clickable(enabled = primaryEnabled) {
                        if (canStop) onStop(server.serverId) else onStart(server.serverId)
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = colors.accent,
                        strokeWidth = 2.dp
                    )
                } else {
                    val actionTint = if (primaryEnabled) colors.accent else colors.accent.copy(alpha = 0.45f)
                    Icon(
                        painter = painterResource(if (canStop) R.drawable.anvil_ic_stop else R.drawable.anvil_ic_play_solid),
                        contentDescription = null,
                        tint = actionTint,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    val buttonText = when {
                        canStop -> "Stop"
                        isSleeping -> "Wake"
                        server.blockingReason != null -> "Unavailable"
                        else -> "Start"
                    }
                    Text(
                        text = buttonText,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
                        color = actionTint,
                        maxLines = 1,
                        overflow = TextOverflow.Clip
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            AnvilIconButton(
                iconRes = R.drawable.anvil_ic_folder,
                contentDescription = "Files",
                onClick = { onFiles(server.serverId) }
            )
            Spacer(Modifier.width(4.dp))
            AnvilIconButton(
                iconRes = R.drawable.anvil_ic_settings,
                contentDescription = "Settings",
                onClick = { onSettings(server.serverId) }
            )
            Spacer(Modifier.width(4.dp))
            AnvilIconButton(
                iconRes = R.drawable.anvil_ic_more_vert,
                contentDescription = "More actions",
                onClick = { showMore = true }
            )
        }
    }
}

@Composable
private fun OfflineStatsCard(
    lastOnlineAtMillis: Long,
    peakPlayers: Int,
    worldSizeBytes: Long?,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val lastOnlineText = remember(lastOnlineAtMillis) {
        val now = System.currentTimeMillis()
        if (DashboardStatsPresentation.isJustNow(now, lastOnlineAtMillis)) {
            DashboardStatsPresentation.JUST_NOW
        } else {
            DateUtils.getRelativeTimeSpanString(
                lastOnlineAtMillis,
                now,
                DashboardStatsPresentation.JUST_NOW_THRESHOLD_MS,
                DateUtils.FORMAT_ABBREV_RELATIVE,
            ).toString()
        }
    }
    val peakText = DashboardStatsPresentation.formatPeakPlayers(peakPlayers)
    val worldText = if (worldSizeBytes != null && worldSizeBytes > 0L) {
        Formatter.formatShortFileSize(context, worldSizeBytes)
    } else {
        DashboardStatsPresentation.UNAVAILABLE
    }
    val description = DashboardStatsPresentation.contentDescription(lastOnlineText, peakText)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardElevated)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(vertical = 12.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically
    ) {
        OfflineStatCell(
            iconRes = R.drawable.anvil_ic_history,
            label = DashboardStatsPresentation.LAST_ONLINE_LABEL,
            value = lastOnlineText,
            modifier = Modifier.weight(1f)
        )
        Box(Modifier.width(1.dp).height(32.dp).background(colors.border))
        OfflineStatCell(
            iconRes = R.drawable.anvil_ic_lucide_users,
            label = DashboardStatsPresentation.PEAK_LABEL,
            value = peakText,
            modifier = Modifier.weight(1f)
        )
        Box(Modifier.width(1.dp).height(32.dp).background(colors.border))
        OfflineStatCell(
            iconRes = R.drawable.anvil_ic_bench_world,
            label = DashboardStatsPresentation.WORLD_LABEL,
            value = worldText,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun OfflineStatCell(
    iconRes: Int,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier.padding(horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = AnvilTextStyles.BodySmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.33.sp
                ),
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            style = AnvilTextStyles.CardTitle.copy(
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold
            ),
            color = colors.contrast,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SavingWorldCard() {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardElevated)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 10.dp)
    ) {
        Text(
            text = DashboardStatsPresentation.SAVING_TITLE,
            style = AnvilTextStyles.CardTitle.copy(
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold
            ),
            color = colors.contrast,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(6.dp))
        BlockTrackView(
            mode = BlockTrackMode.SAVING,
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .clearAndSetSemantics {}
        )
    }
}

@Composable
private fun StartupProgressBlock(
    statusText: String,
    pregenRunning: Boolean,
    onViewPregenMap: () -> Unit
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardElevated)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(
            text = statusText,
            style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
            color = colors.contrast,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        SegmentedProgressView(
            bands = listOf(SegmentBand("startup", SegmentBandState.ACTIVE)),
            currentStep = 0,
            stalled = false,
            activeColor = colors.accent,
            completedColor = colors.accent,
            pendingColor = colors.border
        )
        if (pregenRunning) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .offset(x = (-8).dp)
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onViewPregenMap)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_map),
                    contentDescription = null,
                    tint = colors.secondaryText,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "View map",
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp, lineHeight = 16.sp),
                    color = colors.secondaryText,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CompatibilityChip(label: String, status: CompatibilityStatus) {
    val colors = AnvilThemeTokens.colors
    val text: String
    val textColor: Color
    val borderColor: Color
    val containerColor: Color
    when (status) {
        CompatibilityStatus.VERIFIED,
        CompatibilityStatus.COMPATIBLE -> {
            text = "$label: OK"
            textColor = colors.accent
            borderColor = colors.accent
            containerColor = colors.highlightTint
        }
        CompatibilityStatus.WARNING -> {
            text = "$label: Check"
            textColor = colors.warn
            borderColor = colors.warn
            containerColor = colors.warn.copy(alpha = 0.12f)
        }
        CompatibilityStatus.FAILED,
        CompatibilityStatus.INCOMPATIBLE -> {
            text = "$label: Fail"
            textColor = colors.danger
            borderColor = colors.danger
            containerColor = colors.danger.copy(alpha = 0.12f)
        }
        CompatibilityStatus.UNKNOWN -> {
            text = "$label: ..."
            textColor = colors.secondaryText
            borderColor = colors.border
            containerColor = colors.cardTinted
        }
    }
    AnvilChip(
        text = text,
        containerColor = containerColor,
        borderColor = borderColor,
        textColor = textColor
    )
}

@Composable
private fun StatCell(
    iconRes: Int,
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = AnvilThemeTokens.colors
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = AnvilTextStyles.BodySmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.33.sp
                ),
                color = colors.secondaryText,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            style = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp, lineHeight = 22.sp),
            color = valueColor,
            maxLines = 1
        )
    }
}

private fun formatUptime(millis: Long): String {
    val seconds = (millis / 1000) % 60
    val minutes = (millis / (1000 * 60)) % 60
    val hours = millis / (1000 * 60 * 60)
    return "%02d:%02d:%02d".format(hours, minutes, seconds)
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024 * 1024 -> "%.1f GB".format(bytes / (1024f * 1024 * 1024))
    bytes >= 1024L * 1024 -> "%.0f MB".format(bytes / (1024f * 1024))
    else -> "${bytes / 1024} KB"
}
