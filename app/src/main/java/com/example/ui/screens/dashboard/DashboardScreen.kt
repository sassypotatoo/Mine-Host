package com.example.ui.screens.dashboard

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.data.DashboardServerCardUiModel
import com.example.data.ServerEdition
import com.example.server.ServerStatus
import com.example.server.canStart
import com.example.server.isBlocking
import com.example.server.isTransitioning
import com.example.server.template.TemplateRegistry
import com.example.server.version.EngineProtocolCompatibility
import com.example.server.version.EngineProtocolCompatibilityState
import com.example.ui.components.AnvilBackdrop
import com.example.ui.components.AnvilBannerCard
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilTopBar
import com.example.ui.components.ConfirmationDialog
import com.example.ui.navigation.MineHostDestination
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    onNavigate: (String) -> Unit
) {
    val runtimeStates by viewModel.runtimeStates.collectAsStateWithLifecycle()
    val metricsByServer by viewModel.metricsByServer.collectAsStateWithLifecycle()
    val playersByServer by viewModel.playersByServer.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val setupStatusByServer by viewModel.setupStatusByServer.collectAsStateWithLifecycle()
    val pregenRunningServerIds by viewModel.pregenRunningServerIds.collectAsStateWithLifecycle()
    val sessionStats by viewModel.sessionStats.collectAsStateWithLifecycle()

    val hasProfile = profiles.isNotEmpty()

    // Every card observes its own UUID-owned runtime. Selection is only navigation.
    val serverCards = profiles.map { serverProfile ->
        val profileTemplate = TemplateRegistry.ALL_TEMPLATES.find { it.id == serverProfile.engineId }
            ?: TemplateRegistry.BEDROCK_POWER_NUKKIT_X
        val runtime = runtimeStates[serverProfile.id]
            ?: com.example.data.ActiveServerRuntimeState(serverId = serverProfile.id, status = ServerStatus.STOPPED)
        val metrics = metricsByServer[serverProfile.id]
        val version = viewModel.engineVersionFor(serverProfile.engineVersionId)
        val profileStatus = runtime.status
        val protocolCheck = version?.let {
            EngineProtocolCompatibility.evaluate(
                selectedBedrockVersion = serverProfile.bedrockVersion,
                advertisedBedrockVersion = runtime.advertisedMinecraftVersion,
                advertisedProtocol = runtime.advertisedProtocol,
                expectedProtocols = it.protocolVersions
            )
        }
        val runtimeCompatibilitySummary = when (protocolCheck?.state) {
            EngineProtocolCompatibilityState.VERSION_MISMATCH,
            EngineProtocolCompatibilityState.PROTOCOL_MISMATCH -> "Compatibility warning: ${protocolCheck?.message.orEmpty()}"
            EngineProtocolCompatibilityState.VERIFIED -> buildString {
                append("Advertised ")
                append(runtime.advertisedMinecraftVersion ?: serverProfile.bedrockVersion)
                runtime.advertisedProtocol?.let { append(" • protocol $it") }
            }
            else -> version?.compatibilitySummary ?: version?.compatibilityLabel
        }
        val blockingReason = when {
            !profileTemplate.available -> profileTemplate.unavailableReason ?: "Temporarily unavailable"
            version?.available == false -> version.unavailableReason ?: "This engine build is unavailable"
            else -> null
        }

        DashboardServerCardUiModel(
            serverId = serverProfile.id,
            serverName = serverProfile.name,
            engineName = profileTemplate.name,
            status = profileStatus,
            currentPlayers = if (profileStatus == ServerStatus.ONLINE) playersByServer[serverProfile.id].orEmpty().size else null,
            maxPlayers = serverProfile.maxPlayers,
            cpuPercent = metrics?.cpuPercent,
            ramUsedBytes = metrics?.ramBytes,
            ramLimitBytes = serverProfile.memoryMb * 1024L * 1024L,
            tps = metrics?.tps,
            uptimeMillis = runtime.uptimeMillis ?: metrics?.uptimeMillis,
            ipAddress = if (profileStatus == ServerStatus.ONLINE) viewModel.ipAddress.value else null,
            port = runtime.port ?: serverProfile.port,
            compatibilitySummary = runtimeCompatibilitySummary,
            customIconPath = serverProfile.iconPath,
            iconStyle = serverProfile.iconStyle,
            iconSeed = serverProfile.iconSeed,
            activeWorldPath = "${serverProfile.serverDirectory}/worlds/${serverProfile.levelName}",
            worldsDirectoryPath = "${serverProfile.serverDirectory}/worlds",
            offlineLastOnlineAtMillis = sessionStats[serverProfile.id]?.lastOnlineAtMillis ?: 0L,
            offlinePeakPlayers = sessionStats[serverProfile.id]?.peakPlayers ?: 0,
            isActiveRuntime = profileStatus.isBlocking(),
            isProcessAlive = runtime.processAlive,
            activeOperationServerId = if (profileStatus.isBlocking()) serverProfile.id else null,
            isStartEnabled = profileStatus.canStart() && blockingReason == null && profileTemplate.available,
            isStopEnabled = profileStatus == ServerStatus.ONLINE || profileStatus.isTransitioning(),
            networkCompatibility = runtime.networkCompatibility,
            worldCompatibility = runtime.worldCompatibility,
            blockingReason = blockingReason,
            isJavaEdition = serverProfile.edition == ServerEdition.JAVA,
            minecraftVersion = if (serverProfile.edition == ServerEdition.JAVA) {
                serverProfile.minecraftVersion?.takeIf { it.isNotBlank() }
                    ?: version?.versionName?.takeIf { it.isNotBlank() }
            } else {
                serverProfile.bedrockVersion.takeIf { it.isNotBlank() }
                    ?: version?.versionName?.takeIf { it.isNotBlank() }
            },
            whitelistEnabled = serverProfile.whitelistEnabled,
            geyserEnabled = serverProfile.geyserEnabled == true,
            onlineMode = serverProfile.onlineMode
        )
    }

    var showDeleteDialog by remember { mutableStateOf<String?>(null) }
    val serverToDelete = remember(showDeleteDialog, profiles) { profiles.find { it.id == showDeleteDialog } }
    var pregenMapServerId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pregenMapServerId, pregenRunningServerIds) {
        val openId = pregenMapServerId
        if (openId != null && openId !in pregenRunningServerIds) {
            pregenMapServerId = null
        }
    }

    val pregenMapServerIdOpen = pregenMapServerId
    if (pregenMapServerIdOpen != null && pregenMapServerIdOpen in pregenRunningServerIds) {
        PregenMapSheet(
            statusText = setupStatusByServer[pregenMapServerIdOpen].orEmpty(),
            onDismissRequest = { pregenMapServerId = null }
        )
    }

    if (showDeleteDialog != null && serverToDelete != null) {
        ConfirmationDialog(
            title = "Delete Server",
            message = "Are you sure you want to delete \"${serverToDelete.name}\"? This action cannot be undone.",
            confirmText = "Delete",
            destructive = true,
            onConfirm = {
                viewModel.deleteServer(serverToDelete.id)
                showDeleteDialog = null
            },
            onDismiss = { showDeleteDialog = null }
        )
    }

    AnvilBackdrop {
        Column(Modifier.fillMaxSize()) {
            AnvilTopBar(title = "My Servers")
            if (!hasProfile) {
                DashboardEmptyState(
                    onCreate = { onNavigate(MineHostDestination.SetupType.route) },
                    onDownload = { onNavigate(MineHostDestination.BatchDownload.route) }
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(top = 16.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AnvilBannerCard(
                        iconRes = R.drawable.anvil_ic_download,
                        title = "Download Required Files",
                        subtitle = "Prepare all runtimes and engines for faster offline setup.",
                        onClick = { onNavigate(MineHostDestination.BatchDownload.route) }
                    )
                    serverCards.forEach { server ->
                        DashboardServerCard(
                            server = server,
                            onStart = { serverId ->
                                viewModel.requestServerStart(serverId)
                            },
                            onStop = { serverId ->
                                viewModel.stopServer(serverId)
                            },
                            onDelete = { serverId ->
                                showDeleteDialog = serverId
                            },
                            onClick = { serverId ->
                                viewModel.selectServer(serverId)
                                onNavigate(MineHostDestination.ServerOverview.createRoute(serverId))
                            },
                            onFiles = { serverId ->
                                viewModel.selectServer(serverId)
                                onNavigate(MineHostDestination.ServerFiles.createRoute(serverId))
                            },
                            onSettings = { serverId ->
                                viewModel.selectServer(serverId)
                                onNavigate(MineHostDestination.ServerEdit.createRoute(serverId))
                            },
                            onMap = { serverId ->
                                viewModel.selectServer(serverId)
                                onNavigate(MineHostDestination.ServerMapViewer.createRoute(serverId))
                            },
                            onConsole = { serverId ->
                                viewModel.selectServer(serverId)
                                onNavigate(MineHostDestination.Console.route)
                            },
                            onNetworkAccess = { serverId ->
                                viewModel.selectServer(serverId)
                                onNavigate(MineHostDestination.ServerNetworkAccess.createRoute(serverId))
                            },
                            startupStatus = setupStatusByServer[server.serverId],
                            pregenRunning = server.serverId in pregenRunningServerIds,
                            onViewPregenMap = { serverId ->
                                pregenMapServerId = serverId
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DashboardEmptyState(
    onCreate: () -> Unit,
    onDownload: () -> Unit
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 20.dp, bottom = 24.dp)
    ) {
        Text(
            text = buildAnnotatedString {
                append("Your Minecraft server, ")
                withStyle(SpanStyle(color = colors.accent)) {
                    append("on your phone.")
                }
            },
            style = AnvilTextStyles.Hero,
            color = colors.primaryText,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Your phone runs it. Friends join from anywhere.",
            style = AnvilTextStyles.HeroSubtitle,
            color = colors.secondaryText,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(12.dp))
        AnvilPrimaryButton(
            text = "Create your first server",
            onClick = onCreate,
            leadingIconRes = R.drawable.anvil_ic_add_circle,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = "Takes about 2 minutes",
            style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = colors.secondaryText,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(Modifier.height(28.dp))
        AnvilCard(
            onClick = {
                Toast.makeText(context, "Tutorial video is not available in this build", Toast.LENGTH_SHORT).show()
            },
            contentPadding = PaddingValues(0.dp)
        ) {
            Box(Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(R.drawable.anvil_yt_thumb),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_play_solid),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Watch on YouTube",
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = colors.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_open_in_new),
                    contentDescription = null,
                    tint = colors.secondaryText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        AnvilBannerCard(
            iconRes = R.drawable.anvil_ic_download,
            title = "Download Required Files",
            subtitle = "Prepare all runtimes and engines for faster offline setup.",
            onClick = onDownload
        )
    }
}
