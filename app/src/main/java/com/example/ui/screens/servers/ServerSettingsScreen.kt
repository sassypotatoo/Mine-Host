package com.example.ui.screens.servers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.data.ServerEdition
import com.example.server.ServerStatus
import com.example.server.addons.AddonFileSupport
import com.example.server.addons.ServerAddonSupport
import com.example.server.setup.ChunkyPregenSupport
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostButton
import com.example.ui.components.PastelIcon
import com.example.ui.components.SettingsRow
import com.example.ui.motd.AnvilMotdBuilderSheet
import com.example.ui.motd.MotdBuilderLogic
import com.example.ui.theme.BlueSoft
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostDivider
import com.example.ui.theme.MineHostGreen
import com.example.ui.theme.MineHostPurple
import com.example.ui.theme.MineHostTextSecondary
import com.example.ui.theme.PurpleSoft

@Composable
fun ServerSettingsScreen(viewModel: MainViewModel, serverId: String) {
    val saved by viewModel.serverSettings.collectAsState()
    val operationInProgress by viewModel.operationInProgress.collectAsState()
    val runtimeStates by viewModel.runtimeStates.collectAsState()
    val profiles by viewModel.profiles.collectAsState()
    val profile = profiles.firstOrNull { it.id == serverId }
    val isJavaEdition = profile?.edition == ServerEdition.JAVA
    val mapSupported = ServerAddonSupport.mapPlatform(profile?.engineId) != null
    val skinsAddon = ServerAddonSupport.skinsAddon(profile?.engineId)
    val geyserSupported = ServerAddonSupport.geyserPlatform(profile?.engineId) != null
    val status = runtimeStates[serverId]?.status ?: ServerStatus.STOPPED
    val canEdit = status == ServerStatus.STOPPED || status == ServerStatus.FAILED || status == ServerStatus.CRASHED
    LaunchedEffect(serverId) { viewModel.selectServer(serverId) }
    var draft by remember(saved) { mutableStateOf(saved) }
    var sleepMotdSheetOpen by remember { mutableStateOf(false) }
    var mapInstalled by remember(profile?.serverDirectory) { mutableStateOf(false) }
    var skinsInstalled by remember(profile?.serverDirectory) { mutableStateOf(false) }
    var geyserInstalled by remember(profile?.serverDirectory) { mutableStateOf(false) }
    LaunchedEffect(profile?.serverDirectory) {
        val dir = profile?.serverDirectory
        if (dir.isNullOrBlank()) {
            mapInstalled = false
            skinsInstalled = false
            geyserInstalled = false
        } else {
            val root = File(dir)
            val result = withContext(Dispatchers.IO) {
                Triple(
                    AddonFileSupport.isMapInstalled(root),
                    AddonFileSupport.isSkinsRestorerInstalled(root),
                    AddonFileSupport.isGeyserInstalled(root),
                )
            }
            mapInstalled = result.first
            skinsInstalled = result.second
            geyserInstalled = result.third
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Basic Settings", style = MaterialTheme.typography.titleLarge)
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 15.dp)) {
                EditableTextRow(
                    title = "Server Name",
                    subtitle = "Name shown in MineHost",
                    icon = Icons.Outlined.Dns,
                    value = draft.serverName,
                    onValue = { draft = draft.copy(serverName = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                ChoiceRow(
                    title = "Game Mode",
                    subtitle = "Default player mode",
                    icon = Icons.Outlined.SportsEsports,
                    value = draft.gameMode,
                    choices = listOf("survival", "creative", "adventure"),
                    onValue = { draft = draft.copy(gameMode = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                ChoiceRow(
                    title = "Difficulty",
                    subtitle = "World difficulty",
                    icon = Icons.Outlined.BarChart,
                    value = draft.difficulty,
                    choices = listOf("peaceful", "easy", "normal", "hard"),
                    onValue = { draft = draft.copy(difficulty = it) }
                )
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 15.dp)) {
                SliderRow(
                    title = "Max Players",
                    subtitle = "${draft.maxPlayers} players",
                    icon = Icons.Outlined.Group,
                    value = draft.maxPlayers.toFloat(),
                    range = 1f..100f,
                    onValue = { draft = draft.copy(maxPlayers = it.toInt()) }
                )
                HorizontalDivider(color = MineHostDivider)
                SwitchRow(
                    title = "Whitelist",
                    subtitle = "Only allow whitelisted players",
                    icon = Icons.Outlined.Shield,
                    checked = draft.whitelistEnabled,
                    onChecked = { draft = draft.copy(whitelistEnabled = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                SwitchRow(
                    title = "Online Mode",
                    subtitle = "Verify player identities where supported",
                    icon = Icons.Outlined.VerifiedUser,
                    checked = draft.onlineMode,
                    onChecked = { draft = draft.copy(onlineMode = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                SwitchRow(
                    title = "Join notifications",
                    subtitle = "Notify when a player joins this server",
                    icon = Icons.Outlined.Group,
                    checked = draft.joinNotifications,
                    onChecked = { draft = draft.copy(joinNotifications = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                SwitchRow(
                    title = "Join requests",
                    subtitle = "Allow whitelist-rejected players with one tap",
                    icon = Icons.Outlined.Shield,
                    checked = draft.joinRequests,
                    onChecked = { draft = draft.copy(joinRequests = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                SwitchRow(
                    title = "Auto-Restart",
                    subtitle = "Restart after unexpected process exit",
                    icon = Icons.Outlined.Refresh,
                    checked = draft.autoRestart,
                    onChecked = { draft = draft.copy(autoRestart = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                SwitchRow(
                    title = "World Adapter",
                    subtitle = "Bypass protected world copy for direct editing",
                    icon = Icons.Outlined.Build,
                    checked = draft.worldAdapterEnabled,
                    onChecked = { draft = draft.copy(worldAdapterEnabled = it) }
                )
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 15.dp)) {
                SliderRow(
                    title = "Startup Memory",
                    subtitle = "${draft.memoryMb} MB allocated",
                    icon = Icons.Outlined.Memory,
                    value = draft.memoryMb.toFloat(),
                    range = 384f..4096f,
                    onValue = {
                        draft = draft.copy(memoryMb = (it / 64).toInt() * 64)
                    }
                )
                HorizontalDivider(color = MineHostDivider)
                SliderRow(
                    title = "View Distance",
                    subtitle = "${draft.viewDistance} chunks",
                    icon = Icons.Outlined.Visibility,
                    value = draft.viewDistance.toFloat(),
                    range = 2f..24f,
                    onValue = { draft = draft.copy(viewDistance = it.toInt()) }
                )
                HorizontalDivider(color = MineHostDivider)
                EditableTextRow(
                    title = "Server Port",
                    subtitle = "Bedrock UDP port",
                    icon = Icons.Outlined.Router,
                    value = draft.port.toString(),
                    onValue = { value ->
                        value.toIntOrNull()?.let { port -> draft = draft.copy(port = port) }
                    }
                )
                HorizontalDivider(color = MineHostDivider)
                EditableTextRow(
                    title = "World Name",
                    subtitle = "Active level folder",
                    icon = Icons.Outlined.Public,
                    value = draft.levelName,
                    onValue = { draft = draft.copy(levelName = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                SwitchRow(
                    title = "Scheduled Backups",
                    subtitle = "Create automatic local backups",
                    icon = Icons.Outlined.CloudUpload,
                    checked = draft.autoBackup,
                    onChecked = { draft = draft.copy(autoBackup = it) }
                )
                if (isJavaEdition) {
                    HorizontalDivider(color = MineHostDivider)
                    SwitchRow(
                        title = "Optimized Config",
                        subtitle = "Tune server.properties on save (Paper YAML too)",
                        icon = Icons.Outlined.Build,
                        checked = draft.optimizedConfig,
                        onChecked = { draft = draft.copy(optimizedConfig = it) }
                    )
                    HorizontalDivider(color = MineHostDivider)
                    SwitchRow(
                        title = "Performance Mode",
                        subtitle = "Allocate more memory up front and tune JVM launch flags",
                        icon = Icons.Outlined.Speed,
                        checked = draft.performanceMode,
                        onChecked = { draft = draft.copy(performanceMode = it) }
                    )
                    HorizontalDivider(color = MineHostDivider)
                    SwitchRow(
                        title = "Live world map",
                        subtitle = "View your world in a browser",
                        icon = Icons.Outlined.Map,
                        checked = draft.mapEnabled && mapSupported,
                        onChecked = { if (mapSupported) draft = draft.copy(mapEnabled = it) }
                    )
                    if (!mapSupported) {
                        Text(
                            text = ServerAddonSupport.MAP_UNSUPPORTED_MESSAGE,
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostTextSecondary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    } else if (draft.mapEnabled) {
                        Text(
                            text = "Renders your world as a live map on a built-in web page. Best on high-end devices. It uses extra storage and CPU.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostTextSecondary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    if (mapSupported) {
                        Text(
                            text = if (mapInstalled) {
                                "Live world map is installed."
                            } else {
                                "Adds squaremap when saved."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostTextSecondary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    HorizontalDivider(color = MineHostDivider)
                    SwitchRow(
                        title = "Player skins",
                        subtitle = "Without it, everyone looks like Steve",
                        icon = Icons.Outlined.Face,
                        checked = draft.skinsRestorerEnabled && skinsAddon != null,
                        onChecked = { if (skinsAddon != null) draft = draft.copy(skinsRestorerEnabled = it) }
                    )
                    if (skinsAddon == null) {
                        Text(
                            text = ServerAddonSupport.MAP_UNSUPPORTED_MESSAGE,
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostTextSecondary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    } else {
                        Text(
                            text = if (skinsInstalled) {
                                "${skinsAddon.displayName} is installed. Players type ${skinsAddon.command} <name> to change skin."
                            } else {
                                "Adds ${skinsAddon.displayName}. Players type ${skinsAddon.command} <name> to change skin."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MineHostTextSecondary,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    HorizontalDivider(color = MineHostDivider)
                    SwitchRow(
                        title = "Bedrock crossplay",
                        subtitle = "Let Bedrock Edition players join via Geyser",
                        icon = Icons.Outlined.Public,
                        checked = draft.geyserEnabled && geyserSupported,
                        onChecked = { if (geyserSupported) draft = draft.copy(geyserEnabled = it) }
                    )
                    Text(
                        text = when {
                            !geyserSupported -> ServerAddonSupport.GEYSER_UNSUPPORTED_MESSAGE
                            draft.geyserEnabled && geyserInstalled ->
                                "Geyser and Floodgate are installed. Bedrock players connect on the Java port."
                            draft.geyserEnabled ->
                                "Adds Geyser and Floodgate (+ ViaVersion on Paper or Fabric API on Fabric when available) when saved."
                            geyserInstalled ->
                                "Geyser files are present. Turning crossplay off and saving removes Geyser, Floodgate and ViaVersion jars."
                            else ->
                                "Adds Geyser and Floodgate (+ ViaVersion on Paper or Fabric API on Fabric when available) when saved."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
            }
        }

        Text("Automation", style = MaterialTheme.typography.titleLarge)
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 15.dp)) {
                AutomationRow(
                    title = "Crash Auto-Restart",
                    subtitle = "Retry up to three times after an unexpected crash",
                    icon = Icons.Outlined.Refresh,
                    checked = draft.autoRestart,
                    onChecked = { draft = draft.copy(autoRestart = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                AutomationRow(
                    title = "Automatic Backup",
                    subtitle = "Create a local snapshot every six hours while MineHost is active",
                    icon = Icons.Outlined.Backup,
                    checked = draft.autoBackup,
                    onChecked = { draft = draft.copy(autoBackup = it) }
                )
                HorizontalDivider(color = MineHostDivider)
                AutomationRow(
                    title = "Backup on Stop",
                    subtitle = "Create a verified local backup whenever the server stops",
                    icon = Icons.Outlined.Backup,
                    checked = draft.autoBackupOnStop,
                    onChecked = { draft = draft.copy(autoBackupOnStop = it) }
                )
                if (draft.autoBackup || draft.autoBackupOnStop) {
                    HorizontalDivider(color = MineHostDivider)
                    SliderRow(
                        title = "Automatic Backup Retention",
                        subtitle = "Keep the newest ${draft.autoBackupKeep} automatic backup(s)",
                        icon = Icons.Outlined.Backup,
                        value = draft.autoBackupKeep.toFloat(),
                        range = 1f..20f,
                        onValue = { draft = draft.copy(autoBackupKeep = it.toInt().coerceIn(1, 20)) }
                    )
                }
                HorizontalDivider(color = MineHostDivider)
                AutomationRow(
                    title = "Cleanup Entities",
                    subtitle = "Run manually from Auto Optimization",
                    icon = Icons.Outlined.CleaningServices,
                    checked = false,
                    enabled = false,
                    onChecked = {}
                )
                HorizontalDivider(color = MineHostDivider)
                AutomationRow(
                    title = "Pre-generate World",
                    subtitle = "Run Chunky before the first Java server start",
                    icon = Icons.Outlined.Public,
                    checked = draft.pregenEnabled,
                    onChecked = { draft = draft.copy(pregenEnabled = it) }
                )
                if (draft.pregenEnabled) {
                    HorizontalDivider(color = MineHostDivider)
                    SliderRow(
                        title = "Pre-generation Radius",
                        subtitle = "${draft.pregenRadius} blocks · ${ChunkyPregenSupport.totalChunks(draft.pregenRadius)} chunks",
                        icon = Icons.Outlined.Public,
                        value = draft.pregenRadius.toFloat(),
                        range = 100f..5000f,
                        onValue = {
                            val snapped = ((it / 100).toInt() * 100).coerceIn(100, 5000)
                            draft = draft.copy(pregenRadius = snapped)
                        }
                    )
                }
            }
        }

        Text("Idle Sleep", style = MaterialTheme.typography.titleLarge)
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 15.dp)) {
                AutomationRow(
                    title = "Sleep When Idle",
                    subtitle = "Stop the server after a period with no players and wake it when someone joins",
                    icon = Icons.Outlined.Bedtime,
                    checked = draft.idleSleepMinutes > 0,
                    onChecked = { enabled ->
                        draft = draft.copy(idleSleepMinutes = if (enabled) 30 else 0)
                    }
                )
                if (draft.idleSleepMinutes > 0) {
                    HorizontalDivider(color = MineHostDivider)
                    SliderRow(
                        title = "Idle Timeout",
                        subtitle = "Sleep after ${draft.idleSleepMinutes} minute(s) without players",
                        icon = Icons.Outlined.Bedtime,
                        value = draft.idleSleepMinutes.coerceIn(1, 1440).toFloat(),
                        range = 1f..1440f,
                        onValue = {
                            draft = draft.copy(idleSleepMinutes = it.toInt().coerceIn(1, 1440))
                        }
                    )
                    HorizontalDivider(color = MineHostDivider)
                    SettingsRow(
                        title = "Sleeping MOTD",
                        subtitle = MotdBuilderLogic.displayTextFromMotd(draft.sleepMotd)
                            .ifBlank { "Shown while sleeping (blank uses the default)" },
                        icon = Icons.Outlined.Bedtime,
                        onClick = { sleepMotdSheetOpen = true }
                    )
                    HorizontalDivider(color = MineHostDivider)
                    EditableTextRow(
                        title = "Wake Kick Message",
                        subtitle = "Shown to a player whose join wakes the server (blank uses the default)",
                        icon = Icons.Outlined.Bedtime,
                        value = draft.sleepKickMessage,
                        onValue = { draft = draft.copy(sleepKickMessage = it) }
                    )
                }
            }
        }

        if (!canEdit) {
            Text(
                text = "Stop the server before changing settings.",
                style = MaterialTheme.typography.bodyMedium,
                color = MineHostTextSecondary
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MineHostButton(
                text = "Reset",
                onClick = { draft = saved },
                modifier = Modifier.weight(1f),
                icon = Icons.Outlined.RestartAlt,
                outlined = true,
                enabled = canEdit && !operationInProgress
            )
            MineHostButton(
                text = "Save Changes",
                onClick = { viewModel.saveServerSettings(draft, serverId) },
                modifier = Modifier.weight(1.5f),
                icon = Icons.Outlined.Save,
                enabled = canEdit && !operationInProgress && draft.serverName.isNotBlank()
            )
        }
    }
    if (sleepMotdSheetOpen) {
        AnvilMotdBuilderSheet(
            initialMotd = draft.sleepMotd,
            isSleepMode = true,
            onDismissRequest = { sleepMotdSheetOpen = false },
            onApply = { draft = draft.copy(sleepMotd = it) },
        )
    }
}

@Composable
private fun EditableTextRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    value: String,
    onValue: (String) -> Unit
) {
    var editing by remember { mutableStateOf(false) }
    if (editing) {
        OutlinedTextField(
            value = value,
            onValueChange = onValue,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            label = { Text(title) },
            supportingText = { Text(subtitle) },
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { editing = false }) {
                    Icon(Icons.Outlined.Check, contentDescription = "Done")
                }
            }
        )
    } else {
        SettingsRow(
            title = title,
            subtitle = value.ifBlank { subtitle },
            icon = icon,
            onClick = { editing = true }
        )
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    value: String,
    choices: List<String>,
    onValue: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    SettingsRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        trailing = {
            Box {
                TextButton(onClick = { expanded = true }) {
                    Text(value.replaceFirstChar { it.uppercase() })
                    Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null)
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    choices.forEach { choice ->
                        DropdownMenuItem(
                            text = { Text(choice.replaceFirstChar { it.uppercase() }) },
                            onClick = {
                                onValue(choice)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    )
}

@Composable
private fun SliderRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValue: (Float) -> Unit
) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Row {
            PastelIcon(icon, MineHostPurple, PurpleSoft, size = 42.dp)
            Spacer(Modifier.size(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MineHostTextSecondary
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValue,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MineHostBlue,
                activeTrackColor = MineHostBlue
            )
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onChecked: (Boolean) -> Unit
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        accent = MineHostGreen,
        soft = GreenSoft,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onChecked,
                colors = SwitchDefaults.colors(checkedTrackColor = MineHostBlue)
            )
        }
    )
}

@Composable
private fun AutomationRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    enabled: Boolean = true,
    onChecked: (Boolean) -> Unit
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        accent = MineHostBlue,
        soft = BlueSoft,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onChecked,
                enabled = enabled,
                colors = SwitchDefaults.colors(checkedTrackColor = MineHostBlue)
            )
        }
    )
}
