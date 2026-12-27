package com.example.ui.screens.servers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.data.ScheduledTask
import com.example.data.ServerCreationDraft
import com.example.data.ServerProfileChanges
import com.example.server.Downloader
import com.example.server.ServerStatus
import com.example.server.engine.EngineCatalog
import com.example.server.template.TemplateRegistry
import com.example.ui.components.AnvilScheduledTaskSheet
import com.example.ui.components.AnvilScheduledTasksSection
import com.example.ui.components.AnvilVersionChoice
import com.example.ui.components.AnvilVersionPickerSheet
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.MineHostButton
import com.example.ui.components.MineHostPageTitle
import com.example.ui.components.PastelIcon
import com.example.data.ServerIconPresets
import com.example.ui.components.IconPickerPalette
import com.example.ui.components.ServerIconPicker
import com.example.ui.motd.AnvilMotdBuilderSheet
import com.example.ui.motd.MotdBuilderLogic
import com.example.ui.motd.buildMotdAnnotatedString
import com.example.ui.servercreation.steps.GamemodeType
import com.example.data.ServerEdition
import com.example.server.version.EngineVersionCatalogRepository
import com.example.server.version.EngineInstallability
import com.example.server.version.EngineVersion
import com.example.server.version.installability
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import com.example.ui.theme.BlueSoft
import com.example.ui.theme.MineHostBackgroundBottom
import com.example.ui.theme.MineHostBackgroundTop
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostTextSecondary

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerCreationScreen(
    viewModel: MainViewModel,
    serverId: String? = null,
    onBack: () -> Unit,
    onDone: () -> Unit
) {
    val profiles by viewModel.profiles.collectAsState()
    val isEditMode = serverId != null
    val existingProfile = remember(serverId, profiles) { profiles.find { it.id == serverId } }
    
    val status by viewModel.status.collectAsState()
    val saveResult by viewModel.saveResult.collectAsState()
    val canConfigure = status == ServerStatus.STOPPED || status == ServerStatus.FAILED || status == ServerStatus.CRASHED
    
    var serverName by remember(existingProfile) { mutableStateOf(existingProfile?.name ?: "") }
    var engineId by remember(existingProfile) { mutableStateOf(existingProfile?.engineId ?: TemplateRegistry.BEDROCK_POWER_NUKKIT_X.id) }
    var engineVersionId by remember(existingProfile) { mutableStateOf(existingProfile?.engineVersionId ?: "") }
    var bedrockVersion by remember(existingProfile) { mutableStateOf(existingProfile?.bedrockVersion ?: "") }
    var levelName by remember(existingProfile) { mutableStateOf(existingProfile?.levelName ?: "world") }
    var memoryMb by remember(existingProfile) { mutableStateOf(existingProfile?.memoryMb ?: 600) }
    var maxPlayers by remember(existingProfile) { mutableStateOf(existingProfile?.maxPlayers ?: 10) }
    var port by remember(existingProfile) { mutableStateOf(existingProfile?.port ?: 19132) }
    var motdRaw by remember(existingProfile) { mutableStateOf(existingProfile?.motd) }
    var motdSheetOpen by remember { mutableStateOf(false) }
    var showVersionPicker by remember { mutableStateOf(false) }
    var scheduledTasks by remember(existingProfile) {
        mutableStateOf(ScheduledTask.fromJson(existingProfile?.scheduledTasks))
    }
    var scheduledSheetOpen by remember { mutableStateOf(false) }
    var scheduledSheetTask by remember { mutableStateOf<ScheduledTask?>(null) }
    var iconStyle by remember(existingProfile) {
        mutableStateOf(
            existingProfile?.iconStyle
                ?: if (existingProfile?.iconPath != null) {
                    ServerIconPresets.STYLE_YOUR_IMAGE
                } else {
                    ServerIconPresets.STYLE_INITIALS
                }
        )
    }
    var iconSeed by remember(existingProfile) { mutableStateOf(existingProfile?.iconSeed) }
    val composedMotd = remember(motdRaw) { motdRaw?.takeIf { it.isNotBlank() } }
    val composedIconStyle = remember(iconStyle) { iconStyle.takeIf { it.isNotBlank() } }
    var selectedIconUri by remember { mutableStateOf<Uri?>(null) }
    var edition by remember(existingProfile) {
        mutableStateOf(existingProfile?.edition ?: ServerEdition.BEDROCK)
    }
    // F37: Anvil BentoBox gamemode marker (canonical lowercase id) for Java profiles.
    var gamemodeType by remember(existingProfile) {
        mutableStateOf(existingProfile?.gamemodeType)
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val catalog = (context.applicationContext as? com.example.MineHostApplication)?.catalogRepository
    val catalogVersions by remember(catalog) {
        catalog?.versions ?: MutableStateFlow(emptyList<EngineVersion>())
    }.collectAsState()
    val versionOptions = remember(catalogVersions, engineId, isEditMode) {
        if (isEditMode) {
            emptyList()
        } else {
            ServerCreationVersionPresentation.selectableVersions(catalogVersions, engineId)
        }
    }
    val selectedVersionLabel = remember(versionOptions, engineVersionId, bedrockVersion) {
        ServerCreationVersionPresentation.selectedLabel(versionOptions, engineVersionId, bedrockVersion)
    }

    androidx.compose.runtime.LaunchedEffect(saveResult) {
        if (saveResult is MainViewModel.SaveServerResult.Success) {
            viewModel.clearSaveResult()
            onDone()
        }
    }

    // Logic for engine change (Part 1)
    val onEngineChange: (String) -> Unit = { newEngineId ->
        if (engineId != newEngineId) {
            engineId = newEngineId
            val defaultVersion = catalog?.getDefaultVersion(newEngineId)
            engineVersionId = defaultVersion?.id ?: ""
            bedrockVersion = defaultVersion?.recommendedBedrockVersion ?: ""
        }
    }

    // Reset engine when edition changes — pick first available for new edition
    LaunchedEffect(edition) {
        val firstEngine = TemplateRegistry.ALL_TEMPLATES.firstOrNull { template ->
            val isJava = TemplateRegistry.isJavaEditionEngine(template.id)
            val matchesEdition = (edition == ServerEdition.JAVA) == isJava
            matchesEdition && catalog?.getVersionsForEngine(template.id)?.any { version ->
                version.installability() != EngineInstallability.UNAVAILABLE &&
                    Downloader.getTrustedChecksumForInstall(context, version) != null
            } == true
        }
        if (firstEngine != null && engineId != firstEngine.id) {
            engineId = firstEngine.id
            val defaultVersion = catalog?.getDefaultVersion(firstEngine.id)
            engineVersionId = defaultVersion?.id ?: ""
            bedrockVersion = defaultVersion?.recommendedBedrockVersion ?: ""
            // Set default port based on edition
            val spec = EngineCatalog.getSpec(firstEngine.id)
            port = spec?.defaultPort ?: if (edition == ServerEdition.JAVA) 25565 else 19132
        }
    }

    // Initialize version if empty (e.g. first create)
    remember(engineId) {
        if (engineVersionId.isEmpty()) {
            val defaultVersion = catalog?.getDefaultVersion(engineId)
            engineVersionId = defaultVersion?.id ?: ""
            bedrockVersion = defaultVersion?.recommendedBedrockVersion ?: ""
        }
        Unit
    }

    val selectedTemplate = remember(engineId) { 
        TemplateRegistry.ALL_TEMPLATES.find { it.id == engineId } ?: TemplateRegistry.BEDROCK_POWER_NUKKIT_X 
    }
    val selectedEngineVersion = catalog?.findVersion(engineVersionId)
    val selectedEngineReady = selectedEngineVersion != null &&
        selectedEngineVersion.installability() != EngineInstallability.UNAVAILABLE &&
        Downloader.getTrustedChecksumForInstall(context, selectedEngineVersion) != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(MineHostBackgroundTop, MineHostBackgroundBottom)
                )
            )
            .padding(horizontal = 16.dp)
    ) {
        MineHostBrandHeader(showBack = true, onBack = onBack, compact = true)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MineHostPageTitle(
                title = if (isEditMode) "Edit Server Profile" else "Create New Server",
                subtitle = if (isEditMode) {
                    "Modify the configuration of '${existingProfile?.name ?: "this server"}'."
                } else {
                    "Set up a new isolated Minecraft server profile."
                }
            )

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Server Artwork", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.size(12.dp))
                    val iconPalette = IconPickerPalette(
                        surface = MaterialTheme.colorScheme.surfaceVariant,
                        title = MaterialTheme.colorScheme.onSurface,
                        secondaryText = MineHostTextSecondary,
                        accent = MineHostBlue,
                        border = MineHostTextSecondary.copy(alpha = 0.3f),
                        selectedContainer = BlueSoft,
                    )
                    ServerIconPicker(
                        serverName = serverName.ifBlank { existingProfile?.name.orEmpty() }.ifBlank { "Server" },
                        iconStyle = iconStyle,
                        iconSeed = iconSeed,
                        palette = iconPalette,
                        existingIconPath = existingProfile?.iconPath?.takeIf {
                            iconStyle == ServerIconPresets.STYLE_YOUR_IMAGE
                        },
                        customIconUri = selectedIconUri,
                        onIconChange = { selection ->
                            iconStyle = selection.style
                            iconSeed = selection.seed
                            selectedIconUri = if (selection.style == ServerIconPresets.STYLE_YOUR_IMAGE) {
                                selection.customIconUri
                            } else {
                                null
                            }
                        },
                    )
                    Spacer(Modifier.size(15.dp))
                    Text("Server name", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.size(7.dp))
                    OutlinedTextField(
                        value = serverName,
                        onValueChange = { serverName = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("e.g. My Survival Server") },
                        shape = RoundedCornerShape(16.dp)
                    )
                    Spacer(Modifier.size(15.dp))
                    val motdChars = remember(motdRaw) {
                        MotdBuilderLogic.parseAndNormalize(motdRaw.orEmpty())
                    }
                    Text("Server MOTD", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Two lines, up to 45 characters each. Tap the preview to open the MOTD builder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary
                    )
                    Spacer(Modifier.size(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1B1E24))
                            .clickable { motdSheetOpen = true }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (motdChars.isEmpty()) {
                            Text(
                                "Shown in the Minecraft server list once started.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF8A8F98),
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Text(
                                text = buildMotdAnnotatedString(motdChars),
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.size(10.dp))
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "Edit MOTD",
                            tint = MineHostTextSecondary
                        )
                    }
                    Spacer(Modifier.size(15.dp))
                    Text("Server edition", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.size(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = edition == ServerEdition.BEDROCK,
                            onClick = { edition = ServerEdition.BEDROCK },
                            label = { Text("Bedrock Edition") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Dns, contentDescription = null)
                            }
                        )
                        FilterChip(
                            selected = edition == ServerEdition.JAVA,
                            onClick = { edition = ServerEdition.JAVA },
                            label = { Text("Java Edition") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Dns, contentDescription = null)
                            }
                        )
                    }
                    Spacer(Modifier.size(15.dp))
                    Text("Server engine", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.size(8.dp))
                    val isJavaEdition = edition == ServerEdition.JAVA
                    val availableTemplates = remember(catalog, isEditMode, existingProfile?.engineId, isJavaEdition) {
                        TemplateRegistry.ALL_TEMPLATES.filter { template ->
                            val templateIsJava = TemplateRegistry.isJavaEditionEngine(template.id)
                            val matchesEdition = isJavaEdition == templateIsJava
                            if (!matchesEdition) return@filter false
                            val hasInstallableBuild = catalog?.getVersionsForEngine(template.id)?.any { version ->
                                version.installability() != EngineInstallability.UNAVAILABLE &&
                                    Downloader.getTrustedChecksumForInstall(context, version) != null
                            } == true
                            hasInstallableBuild || (isEditMode && existingProfile?.engineId == template.id)
                        }
                    }
                    if (availableTemplates.isEmpty() && !isEditMode) {
                        Text(
                            "No engine build is currently authorized for installation in this screen. Use the guided creation flow to provide and verify a manual JAR when publisher checksums are unavailable.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    availableTemplates.forEach { template ->
                        FilterChip(
                            selected = engineId == template.id,
                            onClick = { onEngineChange(template.id) },
                            label = { Text(template.name) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Dns, contentDescription = null)
                            }
                        )
                    }
                    if (!isEditMode && versionOptions.isNotEmpty()) {
                        val anvilColors = AnvilThemeTokens.colors
                        Spacer(Modifier.size(15.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = ServerCreationVersionPresentation.FIELD_LABEL,
                                    style = AnvilTextStyles.Body.copy(
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    color = anvilColors.contrast,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = selectedVersionLabel
                                        ?: ServerCreationVersionPresentation.FIELD_HINT,
                                    style = AnvilTextStyles.BodySmall.copy(
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    color = anvilColors.secondaryText,
                                )
                            }
                            Spacer(Modifier.size(12.dp))
                            Button(
                                onClick = { showVersionPicker = true },
                                modifier = Modifier.height(40.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Color.Transparent,
                                    contentColor = anvilColors.primaryText,
                                ),
                                border = BorderStroke(1.dp, anvilColors.border),
                                contentPadding = PaddingValues(start = 14.dp, end = 10.dp),
                            ) {
                                Text(
                                    text = ServerCreationVersionPresentation.CHOOSE_LABEL,
                                    style = AnvilTextStyles.Body.copy(
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                )
                                Spacer(Modifier.size(8.dp))
                                Icon(
                                    painter = painterResource(R.drawable.anvil_ic_arrow_down),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = anvilColors.secondaryText,
                                )
                            }
                        }
                    }
                    if (isJavaEdition) {
                        Spacer(Modifier.size(15.dp))
                        Text("BentoBox gamemode", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.size(8.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = gamemodeType == null,
                                onClick = { gamemodeType = null },
                                label = { Text("None") }
                            )
                            GamemodeType.entries.forEach { gamemode ->
                                FilterChip(
                                    selected = gamemodeType == gamemode.id,
                                    onClick = { gamemodeType = gamemode.id },
                                    label = { Text(gamemode.label) },
                                    leadingIcon = {
                                        Icon(gamemode.icon, contentDescription = null)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text("Resources", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "Memory: ${memoryMb} MB",
                        color = MineHostTextSecondary
                    )
                    Slider(
                        value = memoryMb.toFloat(),
                        onValueChange = {
                            memoryMb = (it / 64).toInt() * 64
                        },
                        valueRange = 384f..4096f
                    )
                    Text(
                        "Max players: ${maxPlayers}",
                        color = MineHostTextSecondary
                    )
                    Slider(
                        value = maxPlayers.toFloat(),
                        onValueChange = {
                            maxPlayers = it.toInt()
                        },
                        valueRange = 1f..100f
                    )
                    Text("Port", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = port.toString(),
                        onValueChange = { value ->
                            value.toIntOrNull()?.let { p ->
                                port = p
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }

            AnvilScheduledTasksSection(
                tasks = scheduledTasks,
                onAdd = {
                    scheduledSheetTask = null
                    scheduledSheetOpen = true
                },
                onEdit = { task ->
                    scheduledSheetTask = task
                    scheduledSheetOpen = true
                },
                onRemove = { task ->
                    scheduledTasks = ScheduledTasksPresentation.remove(scheduledTasks, task.id)
                }
            )

            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(15.dp)) {
                    PastelIcon(
                        icon = Icons.Outlined.Info,
                        tint = MineHostBlue,
                        background = BlueSoft,
                        size = 44.dp
                    )
                    Spacer(Modifier.size(12.dp))
                    Text(
                        if (canConfigure) {
                            if (isEditMode) "Updating settings might require a server restart to take effect."
                            else if (!selectedEngineReady) {
                                "Profile creation is blocked here because this build has neither a trusted publisher SHA-256 nor an exact verified cached JAR. Use the guided creation flow for manual verification."
                            } else "Each server profile has its own isolated directory and settings. You can switch between them from the server list."
                        } else {
                            "Stop the running server before changing its configuration."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary
                    )
                }
            }

            MineHostButton(
                text = if (isEditMode) "Save Changes" else "Create Profile",
                onClick = {
                    if (isEditMode) {
                        viewModel.updateServer(
                            serverId!!,
                            ServerProfileChanges(
                                name = serverName,
                                engineId = engineId,
                                memoryMb = memoryMb,
                                maxPlayers = maxPlayers,
                                port = port,
                                engineVersionId = engineVersionId,
                                bedrockVersion = bedrockVersion,
                                edition = edition,
                                networkType = if (edition == ServerEdition.JAVA)
                                    com.example.data.ServerNetworkType.JAVA_TCP
                                else
                                    com.example.data.ServerNetworkType.BEDROCK_RAKNET_UDP,
                                // Keep a stale uploaded icon from outliving the chosen style.
                                iconPath = if (iconStyle == ServerIconPresets.STYLE_YOUR_IMAGE) null else "",
                                motd = composedMotd,
                                iconStyle = composedIconStyle,
                                iconSeed = iconSeed.takeIf { iconStyle == ServerIconPresets.STYLE_PRESET },
                                gamemodeType = if (edition == ServerEdition.JAVA) gamemodeType else null,
                                scheduledTasks = ScheduledTask.toJson(scheduledTasks),
                                clearScheduledTasks = scheduledTasks.isEmpty()
                            ),
                            selectedIconUri.takeIf { iconStyle == ServerIconPresets.STYLE_YOUR_IMAGE }
                        )
                    } else {
                        viewModel.createServer(
                            ServerCreationDraft(
                                name = serverName,
                                engineId = engineId,
                                memoryMb = memoryMb,
                                maxPlayers = maxPlayers,
                                port = port,
                                engineVersionId = engineVersionId,
                                bedrockVersion = bedrockVersion,
                                worldSeed = com.example.world.WorldSeedFactory.next(),
                                worldSeedMode = com.example.server.engine.WorldSeedMode.RANDOM,
                                worldSeedKnown = true,
                                edition = edition,
                                networkType = if (edition == ServerEdition.JAVA)
                                    com.example.data.ServerNetworkType.JAVA_TCP
                                else
                                    com.example.data.ServerNetworkType.BEDROCK_RAKNET_UDP,
                                iconPath = if (iconStyle == ServerIconPresets.STYLE_YOUR_IMAGE) null else "",
                                motd = composedMotd,
                                iconStyle = composedIconStyle,
                                iconSeed = iconSeed.takeIf { iconStyle == ServerIconPresets.STYLE_PRESET },
                                gamemodeType = if (edition == ServerEdition.JAVA) gamemodeType else null,
                                scheduledTasks = scheduledTasks
                            ),
                            selectedIconUri.takeIf { iconStyle == ServerIconPresets.STYLE_YOUR_IMAGE }
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Outlined.Save,
                enabled = serverName.isNotBlank() && canConfigure &&
                    (isEditMode || selectedEngineReady)
            )
            Spacer(Modifier.size(22.dp))
        }
    }
    if (showVersionPicker && !isEditMode && versionOptions.isNotEmpty()) {
        AnvilVersionPickerSheet(
            choices = versionOptions.map { AnvilVersionChoice(it.version.id, it.label) },
            selectedKey = engineVersionId,
            title = ServerCreationVersionPresentation.PICKER_TITLE,
            subtitle = ServerCreationVersionPresentation.PICKER_SUBTITLE,
            onSelect = { key ->
                versionOptions.firstOrNull { it.version.id == key }?.let { option ->
                    val selection = ServerCreationVersionPresentation.selectionFor(option.version)
                    engineVersionId = selection.engineVersionId
                    bedrockVersion = selection.bedrockVersion
                }
            },
            onDismissRequest = { showVersionPicker = false },
        )
    }
    if (motdSheetOpen) {
        AnvilMotdBuilderSheet(
            initialMotd = motdRaw,
            onDismissRequest = { motdSheetOpen = false },
            onApply = { motdRaw = it },
        )
    }
    if (scheduledSheetOpen) {
        AnvilScheduledTaskSheet(
            existing = scheduledSheetTask,
            onDismissRequest = {
                scheduledSheetOpen = false
                scheduledSheetTask = null
            },
            onSave = { saved ->
                scheduledTasks = ScheduledTasksPresentation.saveInto(scheduledTasks, saved)
                scheduledSheetOpen = false
                scheduledSheetTask = null
            },
        )
    }
}
