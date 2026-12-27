package com.example.ui.screens.servers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.R
import com.example.data.ServerEdition
import com.example.server.ServerStatus
import com.example.server.addons.AddonFileSupport
import com.example.server.addons.ServerAddonSupport
import com.example.server.setup.ChunkyPregenSupport
import com.example.ui.components.AnvilOfflineRiskCallout
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilSecondaryButton
import com.example.ui.components.AnvilSettingsActionRow
import com.example.ui.components.AnvilSettingsCard
import com.example.ui.components.AnvilSettingsChoiceRow
import com.example.ui.components.AnvilSettingsDivider
import com.example.ui.components.AnvilSettingsInfoRow
import com.example.ui.components.AnvilSettingsSectionHeader
import com.example.ui.components.AnvilSettingsSliderRow
import com.example.ui.components.AnvilSettingsTextFieldRow
import com.example.ui.components.AnvilSettingsToggleRow
import com.example.ui.motd.AnvilMotdBuilderSheet
import com.example.ui.motd.MotdBuilderLogic
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Server settings in recovered Anvil card styling (fragment_create_server.xml card/row
 * patterns and view_offline_risk_callout). Every field and action is wired to the existing
 * MineHost settings state and saveServerSettings backend flow.
 */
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
    val colors = AnvilThemeTokens.colors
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

    val offlineCallout = ServerSettingsPresentation.offlineRiskCallout(
        onlineMode = draft.onlineMode,
        whitelistEnabled = draft.whitelistEnabled,
    )
    val gameModeChoices = ServerSettingsPresentation.gameModeChoices()
    val difficultyChoices = ServerSettingsPresentation.difficultyChoices()
    val sleepMotdText = MotdBuilderLogic.displayTextFromMotd(draft.sleepMotd)
    val sleepMotdDescription = if (sleepMotdText.isNotBlank()) {
        sleepMotdText
    } else {
        stringResource(R.string.create_server_desc_sleep_motd)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 2.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_lucide_users,
                title = stringResource(R.string.create_server_section_who_can_join),
            )
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = stringResource(R.string.create_server_label_block_cracked),
                description = stringResource(R.string.create_server_online_mode_desc),
                checked = draft.onlineMode,
                onCheckedChange = { draft = draft.copy(onlineMode = it) },
                iconRes = R.drawable.anvil_ic_shield,
            )
            if (offlineCallout != null) {
                AnvilOfflineRiskCallout(
                    warning = offlineCallout.warning,
                    text = stringResource(
                        if (offlineCallout.warning) {
                            R.string.create_server_online_mode_risk
                        } else {
                            R.string.create_server_whitelist_protects
                        },
                    ),
                    actionLabel = if (offlineCallout.showWhitelistAction) {
                        stringResource(R.string.create_server_turn_on_whitelist)
                    } else {
                        null
                    },
                    onAction = if (offlineCallout.showWhitelistAction) {
                        { draft = draft.copy(whitelistEnabled = true) }
                    } else {
                        null
                    },
                    modifier = Modifier.padding(start = 56.dp, end = 16.dp, bottom = 14.dp),
                )
            }
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = stringResource(R.string.create_server_label_whitelist),
                description = stringResource(R.string.create_server_whitelist_desc),
                checked = draft.whitelistEnabled,
                onCheckedChange = { draft = draft.copy(whitelistEnabled = it) },
                iconRes = R.drawable.anvil_ic_lucide_users,
            )
        }

        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_cog,
                title = stringResource(R.string.create_server_section_gameplay_rules),
            )
            AnvilSettingsDivider()
            AnvilSettingsTextFieldRow(
                iconRes = R.drawable.anvil_ic_edit,
                title = stringResource(R.string.quick_setup_label_server_name),
                value = draft.serverName,
                onValueChange = { draft = draft.copy(serverName = it) },
                fieldWidth = 140.dp,
            )
            AnvilSettingsDivider(startIndent = 16.dp)
            AnvilSettingsChoiceRow(
                title = stringResource(R.string.create_server_label_gamemode),
                value = ServerSettingsPresentation.capitalize(draft.gameMode),
                choices = gameModeChoices.map(ServerSettingsPresentation::capitalize),
                onSelect = { draft = draft.copy(gameMode = it.lowercase()) },
            )
            AnvilSettingsDivider(startIndent = 16.dp)
            AnvilSettingsChoiceRow(
                title = stringResource(R.string.create_server_label_difficulty),
                value = ServerSettingsPresentation.capitalize(draft.difficulty),
                choices = difficultyChoices.map(ServerSettingsPresentation::capitalize),
                onSelect = { draft = draft.copy(difficulty = it.lowercase()) },
            )
            AnvilSettingsDivider(startIndent = 16.dp)
            AnvilSettingsTextFieldRow(
                iconRes = R.drawable.anvil_ic_folder,
                title = "World name",
                value = draft.levelName,
                onValueChange = { draft = draft.copy(levelName = it) },
                fieldWidth = 128.dp,
            )
        }

        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_server,
                title = stringResource(R.string.create_server_section_server_tuning),
            )
            AnvilSettingsDivider()
            if (isJavaEdition) {
                AnvilSettingsToggleRow(
                    title = stringResource(R.string.optimize_toggle_title),
                    description = stringResource(R.string.optimize_toggle_desc),
                    checked = draft.optimizedConfig,
                    onCheckedChange = { draft = draft.copy(optimizedConfig = it) },
                )
                AnvilSettingsDivider()
                AnvilSettingsToggleRow(
                    title = stringResource(R.string.performance_mode_title),
                    description = stringResource(R.string.performance_mode_desc),
                    checked = draft.performanceMode,
                    onCheckedChange = { draft = draft.copy(performanceMode = it) },
                    iconRes = R.drawable.anvil_ic_bolt,
                )
                AnvilSettingsDivider()
            }
            AnvilSettingsSliderRow(
                title = stringResource(R.string.create_server_label_max_players),
                valueText = stringResource(R.string.create_server_format_players, draft.maxPlayers),
                value = draft.maxPlayers.toFloat(),
                range = 1f..100f,
                onValueChange = { draft = draft.copy(maxPlayers = it.toInt().coerceIn(1, 100)) },
            )
            AnvilSettingsDivider()
            AnvilSettingsSliderRow(
                title = stringResource(R.string.create_server_label_view_distance),
                valueText = stringResource(R.string.create_server_format_chunks, draft.viewDistance),
                value = draft.viewDistance.toFloat(),
                range = 2f..24f,
                onValueChange = { draft = draft.copy(viewDistance = it.toInt().coerceIn(2, 24)) },
            )
            if (draft.viewDistance > 12) {
                AnvilSettingsInfoRow(
                    text = stringResource(R.string.create_server_distance_warning_high),
                    tint = colors.warn,
                )
            }
        }

        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_memory,
                title = stringResource(R.string.create_server_section_memory),
            )
            AnvilSettingsDivider()
            AnvilSettingsSliderRow(
                title = stringResource(R.string.create_server_label_allocated_ram),
                valueText = ServerSettingsPresentation.memoryLabel(draft.memoryMb),
                value = draft.memoryMb.toFloat(),
                range = 384f..4096f,
                onValueChange = {
                    draft = draft.copy(
                        memoryMb = ServerSettingsPresentation.snapMemoryMb(it),
                    )
                },
            )
        }

        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_link,
                title = stringResource(R.string.create_server_section_connection),
            )
            AnvilSettingsDivider()
            AnvilSettingsTextFieldRow(
                iconRes = R.drawable.anvil_ic_network,
                title = stringResource(R.string.create_server_label_server_port),
                value = draft.port.toString(),
                onValueChange = { value ->
                    value.toIntOrNull()?.let { port -> draft = draft.copy(port = port) }
                },
                placeholder = "25565",
                fieldWidth = 96.dp,
                keyboardType = KeyboardType.Number,
                maxLength = 5,
            )
            if (isJavaEdition) {
                AnvilSettingsDivider()
                AnvilSettingsToggleRow(
                    title = stringResource(R.string.create_server_label_bedrock_support),
                    description = stringResource(R.string.create_server_bedrock_desc),
                    checked = draft.geyserEnabled && geyserSupported,
                    onCheckedChange = { if (geyserSupported) draft = draft.copy(geyserEnabled = it) },
                    iconRes = R.drawable.anvil_ic_globe,
                )
                val geyserNote = when {
                    !geyserSupported -> stringResource(R.string.create_server_bedrock_unsupported)
                    draft.geyserEnabled && geyserInstalled ->
                        "Geyser and Floodgate are installed. Bedrock players connect on the Java port."
                    draft.geyserEnabled ->
                        "Adds Geyser and Floodgate (+ ViaVersion on Paper or Fabric API on Fabric when available) when saved."
                    geyserInstalled ->
                        "Geyser files are present. Turning crossplay off and saving removes Geyser, Floodgate and ViaVersion jars."
                    else ->
                        "Adds Geyser and Floodgate (+ ViaVersion on Paper or Fabric API on Fabric when available) when saved."
                }
                AnvilSettingsInfoRow(
                    text = geyserNote,
                    tint = if (!geyserSupported) colors.warn else null,
                    startPadding = 56.dp,
                )
                AnvilSettingsDivider()
                AnvilSettingsToggleRow(
                    title = stringResource(R.string.map_toggle_title),
                    description = stringResource(R.string.map_toggle_desc),
                    checked = draft.mapEnabled && mapSupported,
                    onCheckedChange = { if (mapSupported) draft = draft.copy(mapEnabled = it) },
                    iconRes = R.drawable.anvil_ic_map,
                )
                if (!mapSupported) {
                    AnvilSettingsInfoRow(
                        text = stringResource(R.string.map_unsupported_version),
                        tint = colors.warn,
                        startPadding = 56.dp,
                    )
                } else if (draft.mapEnabled) {
                    AnvilSettingsInfoRow(
                        text = stringResource(R.string.map_warning),
                        startPadding = 56.dp,
                    )
                }
                if (mapSupported) {
                    AnvilSettingsInfoRow(
                        text = if (mapInstalled) {
                            "Live world map is installed."
                        } else {
                            "Adds squaremap when saved."
                        },
                        startPadding = 56.dp,
                    )
                }
                AnvilSettingsDivider()
                AnvilSettingsToggleRow(
                    title = stringResource(R.string.skinsrestorer_title),
                    description = stringResource(R.string.skinsrestorer_desc),
                    checked = draft.skinsRestorerEnabled && skinsAddon != null,
                    onCheckedChange = { if (skinsAddon != null) draft = draft.copy(skinsRestorerEnabled = it) },
                    iconRes = R.drawable.anvil_ic_person,
                )
                if (skinsAddon == null) {
                    AnvilSettingsInfoRow(
                        text = ServerAddonSupport.MAP_UNSUPPORTED_MESSAGE,
                        tint = colors.warn,
                        startPadding = 56.dp,
                    )
                } else {
                    AnvilSettingsInfoRow(
                        text = if (skinsInstalled) {
                            "${skinsAddon.displayName} is installed. Players type ${skinsAddon.command} <name> to change skin."
                        } else {
                            "Adds ${skinsAddon.displayName}. Players type ${skinsAddon.command} <name> to change skin."
                        },
                        startPadding = 56.dp,
                    )
                }
            }
        }

        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_cloud_upload,
                title = stringResource(R.string.create_server_section_backups),
            )
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = stringResource(R.string.backup_auto_title),
                description = "Create automatic local backups",
                checked = draft.autoBackup,
                onCheckedChange = { draft = draft.copy(autoBackup = it) },
                iconRes = R.drawable.anvil_ic_cloud_upload,
            )
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = "Backup on Stop",
                description = "Create a verified local backup whenever the server stops",
                checked = draft.autoBackupOnStop,
                onCheckedChange = { draft = draft.copy(autoBackupOnStop = it) },
                iconRes = R.drawable.anvil_ic_archive,
            )
            if (draft.autoBackup || draft.autoBackupOnStop) {
                AnvilSettingsDivider()
                AnvilSettingsSliderRow(
                    title = stringResource(R.string.backup_keep_title),
                    valueText = draft.autoBackupKeep.toString(),
                    value = draft.autoBackupKeep.toFloat(),
                    range = 1f..20f,
                    onValueChange = {
                        draft = draft.copy(
                            autoBackupKeep = ServerSettingsPresentation.autoBackupKeep(it),
                        )
                    },
                )
                AnvilSettingsInfoRow(
                    text = stringResource(R.string.backup_keep_desc),
                )
            }
        }

        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_refresh,
                title = stringResource(R.string.crash_restart_section),
            )
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = stringResource(R.string.crash_restart_title),
                description = stringResource(R.string.crash_restart_desc),
                checked = draft.autoRestart,
                onCheckedChange = { draft = draft.copy(autoRestart = it) },
                iconRes = R.drawable.anvil_ic_refresh,
            )
        }

        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_notifications,
                title = stringResource(R.string.join_notif_section),
            )
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = stringResource(R.string.join_notif_title),
                description = stringResource(R.string.join_notif_desc),
                checked = draft.joinNotifications,
                onCheckedChange = { draft = draft.copy(joinNotifications = it) },
                iconRes = R.drawable.anvil_ic_lucide_users,
            )
            AnvilSettingsDivider(startIndent = 56.dp)
            AnvilSettingsToggleRow(
                title = stringResource(R.string.join_requests_title),
                description = stringResource(R.string.join_requests_desc),
                checked = draft.joinRequests,
                onCheckedChange = { draft = draft.copy(joinRequests = it) },
                iconRes = R.drawable.anvil_ic_person,
            )
        }

        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_moon,
                title = stringResource(R.string.create_server_section_idle_sleep),
            )
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = stringResource(R.string.create_server_label_idle_sleep),
                description = "Stop the server after a period with no players and wake it when someone joins",
                checked = ServerSettingsPresentation.idleTimeoutEnabled(draft.idleSleepMinutes),
                onCheckedChange = { enabled ->
                    draft = draft.copy(
                        idleSleepMinutes = ServerSettingsPresentation.idleTimeoutAfterToggle(
                            enabled = enabled,
                            currentMinutes = draft.idleSleepMinutes,
                        ),
                    )
                },
                iconRes = R.drawable.anvil_ic_moon,
            )
            if (ServerSettingsPresentation.idleTimeoutEnabled(draft.idleSleepMinutes)) {
                AnvilSettingsDivider()
                AnvilSettingsSliderRow(
                    title = stringResource(R.string.create_server_label_sleep_after),
                    valueText = stringResource(
                        R.string.create_server_minutes_format,
                        draft.idleSleepMinutes,
                    ),
                    value = draft.idleSleepMinutes.coerceIn(1, 1440).toFloat(),
                    range = 1f..1440f,
                    onValueChange = {
                        draft = draft.copy(idleSleepMinutes = it.toInt().coerceIn(1, 1440))
                    },
                )
                AnvilSettingsInfoRow(
                    text = stringResource(R.string.quick_setup_idle_sleep_hint),
                )
                AnvilSettingsDivider()
                AnvilSettingsActionRow(
                    iconRes = R.drawable.anvil_ic_edit,
                    title = stringResource(R.string.create_server_label_sleep_motd),
                    description = sleepMotdDescription,
                    onClick = { sleepMotdSheetOpen = true },
                )
                AnvilSettingsDivider()
                AnvilSettingsTextFieldRow(
                    iconRes = R.drawable.anvil_ic_timer,
                    title = stringResource(R.string.create_server_label_sleep_kick),
                    value = draft.sleepKickMessage,
                    onValueChange = { draft = draft.copy(sleepKickMessage = it) },
                    placeholder = stringResource(R.string.sleep_kick_waking),
                    fieldWidth = 132.dp,
                )
                AnvilSettingsInfoRow(
                    text = stringResource(R.string.create_server_desc_sleep_kick),
                    startPadding = 56.dp,
                )
            }
        }

        AnvilSettingsCard {
            AnvilSettingsSectionHeader(
                iconRes = R.drawable.anvil_ic_settings,
                title = stringResource(R.string.create_server_hub_group_upkeep).uppercase(),
            )
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = "World Adapter",
                description = "Bypass protected world copy for direct editing",
                checked = draft.worldAdapterEnabled,
                onCheckedChange = { draft = draft.copy(worldAdapterEnabled = it) },
                iconRes = R.drawable.anvil_ic_swap,
            )
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = "Cleanup Entities",
                description = "Run manually from Auto Optimization",
                checked = false,
                onCheckedChange = {},
                iconRes = R.drawable.anvil_ic_trash,
                enabled = false,
            )
            AnvilSettingsDivider()
            AnvilSettingsToggleRow(
                title = stringResource(R.string.pregen_toggle_title),
                description = stringResource(R.string.pregen_toggle_desc),
                checked = draft.pregenEnabled,
                onCheckedChange = { draft = draft.copy(pregenEnabled = it) },
                iconRes = R.drawable.anvil_ic_globe,
            )
            if (draft.pregenEnabled) {
                AnvilSettingsDivider()
                AnvilSettingsSliderRow(
                    title = "Pre-generation radius",
                    valueText = "${draft.pregenRadius} blocks · ${ChunkyPregenSupport.totalChunks(draft.pregenRadius)} chunks",
                    value = draft.pregenRadius.toFloat(),
                    range = 100f..5000f,
                    onValueChange = {
                        draft = draft.copy(
                            pregenRadius = ServerSettingsPresentation.snapPregenRadius(it),
                        )
                    },
                )
            }
        }

        if (!canEdit) {
            Text(
                text = "Stop the server before changing settings.",
                style = AnvilTextStyles.BodySmall,
                color = colors.warn,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnvilSecondaryButton(
                text = "Reset",
                onClick = { draft = saved },
                modifier = Modifier.weight(1f),
                enabled = canEdit && !operationInProgress,
            )
            AnvilPrimaryButton(
                text = stringResource(R.string.create_server_btn_save),
                onClick = { viewModel.saveServerSettings(draft, serverId) },
                modifier = Modifier.weight(1.5f),
                enabled = ServerSettingsPresentation.canSave(
                    canEdit = canEdit,
                    operationInProgress = operationInProgress,
                    serverName = draft.serverName,
                ),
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
