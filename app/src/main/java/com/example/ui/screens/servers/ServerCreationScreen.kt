package com.example.ui.screens.servers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.data.ServerCreationDraft
import com.example.data.ServerProfileChanges
import com.example.server.Downloader
import com.example.server.ServerStatus
import com.example.server.engine.EngineCatalog
import com.example.server.template.TemplateRegistry
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.MineHostButton
import com.example.ui.components.MineHostPageTitle
import com.example.ui.components.PastelIcon
import com.example.ui.components.ServerInitialsIcon
import com.example.ui.components.ServerLandscapeIcon
import com.example.ui.servercreation.steps.GamemodeType
import com.example.data.ServerEdition
import com.example.server.version.EngineVersionCatalogRepository
import com.example.server.version.EngineInstallability
import com.example.server.version.installability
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
    var motdLine1 by remember(existingProfile) { mutableStateOf(motdLine(existingProfile?.motd, 0)) }
    var motdLine2 by remember(existingProfile) { mutableStateOf(motdLine(existingProfile?.motd, 1)) }
    var motdColor by remember(existingProfile) { mutableStateOf(parseMotdColor(existingProfile?.motd)) }
    var motdBold by remember(existingProfile) { mutableStateOf(parseMotdStyle(existingProfile?.motd).bold) }
    var motdItalic by remember(existingProfile) { mutableStateOf(parseMotdStyle(existingProfile?.motd).italic) }
    var motdObfuscated by remember(existingProfile) { mutableStateOf(parseMotdStyle(existingProfile?.motd).obfuscated) }
    var iconStyle by remember(existingProfile) {
        mutableStateOf(existingProfile?.iconStyle ?: if (existingProfile?.iconPath != null) "your_image" else "initials")
    }
    // MOTD is stored with § codes so engines render the same string the player sees here.
    val composedMotd = remember(motdLine1, motdLine2, motdColor, motdBold, motdItalic, motdObfuscated) {
        buildMotd(motdLine1, motdLine2, motdColor, motdBold, motdItalic, motdObfuscated).ifBlank { null }
    }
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

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> selectedIconUri = uri }
    )
    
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
                    Box(
                        modifier = Modifier
                            .size(120.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                if (iconStyle != "your_image") {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            selectedIconUri != null -> AsyncImage(
                                model = selectedIconUri,
                                contentDescription = "Selected icon",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                            iconStyle == "landscape" -> ServerLandscapeIcon(
                                modifier = Modifier.fillMaxSize(),
                                corner = 20.dp
                            )
                            iconStyle == "initials" -> ServerInitialsIcon(
                                serverName = if (serverName.isNotBlank()) serverName else existingProfile?.name.orEmpty(),
                                modifier = Modifier.fillMaxSize(),
                                corner = 20.dp
                            )
                            else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.PhotoLibrary,
                                    contentDescription = null,
                                    tint = MineHostBlue,
                                    modifier = Modifier.size(32.dp)
                                )
                                Spacer(Modifier.size(4.dp))
                                Text(
                                    "Pick Icon",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MineHostBlue
                                )
                            }
                        }
                    }
                    Spacer(Modifier.size(12.dp))
                    Text("Icon style", style = MaterialTheme.typography.titleMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = iconStyle == "initials",
                            onClick = { iconStyle = "initials" },
                            label = { Text("Initials") },
                            leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) }
                        )
                        FilterChip(
                            selected = iconStyle == "landscape",
                            onClick = { iconStyle = "landscape" },
                            label = { Text("Landscape") },
                            leadingIcon = { Icon(Icons.Outlined.Landscape, contentDescription = null) }
                        )
                        FilterChip(
                            selected = iconStyle == "your_image",
                            onClick = {
                                iconStyle = "your_image"
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            label = { Text("Your image") },
                            leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null) }
                        )
                    }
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
                    Text("Server MOTD", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Two lines, up to 45 characters each. The color and style you pick apply to both lines.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MineHostTextSecondary
                    )
                    Spacer(Modifier.size(10.dp))
                    OutlinedTextField(
                        value = motdLine1,
                        onValueChange = { if (it.length <= MOTD_MAX_LENGTH) motdLine1 = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("A Minecraft Server") },
                        label = { Text("Line 1") },
                        shape = RoundedCornerShape(16.dp),
                        supportingText = { Text("${motdLine1.length}/$MOTD_MAX_LENGTH") }
                    )
                    Spacer(Modifier.size(8.dp))
                    OutlinedTextField(
                        value = motdLine2,
                        onValueChange = { if (it.length <= MOTD_MAX_LENGTH) motdLine2 = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("Survival · Friendly · No griefing") },
                        label = { Text("Line 2") },
                        shape = RoundedCornerShape(16.dp),
                        supportingText = { Text("${motdLine2.length}/$MOTD_MAX_LENGTH") }
                    )
                    Spacer(Modifier.size(10.dp))
                    Text("MOTD color", style = MaterialTheme.typography.bodyMedium, color = MineHostTextSecondary)
                    Spacer(Modifier.size(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MOTD_COLORS.forEach { (code, label, argb) ->
                            FilterChip(
                                selected = motdColor == code,
                                onClick = { motdColor = code },
                                label = { Text(label) },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(14.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(Color(argb))
                                    ) }
                            )
                        }
                    }
                    Spacer(Modifier.size(10.dp))
                    Text("MOTD style", style = MaterialTheme.typography.bodyMedium, color = MineHostTextSecondary)
                    MotdStyleToggle("Bold (§l)", motdBold) { motdBold = it }
                    MotdStyleToggle("Italic (§o)", motdItalic) { motdItalic = it }
                    MotdStyleToggle("Obfuscated (§k)", motdObfuscated) { motdObfuscated = it }
                    Spacer(Modifier.size(10.dp))
                    Text("Preview", style = MaterialTheme.typography.bodyMedium, color = MineHostTextSecondary)
                    Spacer(Modifier.size(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1B1E24))
                            .padding(14.dp)
                    ) {
                        if (motdLine1.isBlank() && motdLine2.isBlank()) {
                            Text(
                                "Shown in the Minecraft server list once started.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF8A8F98)
                            )
                        } else {
                            Text(
                                text = motdPreviewText(motdLine1, motdLine2, motdColor, motdBold, motdItalic),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            if (motdObfuscated) {
                                Spacer(Modifier.size(6.dp))
                                Text(
                                    "Obfuscated text cycles random characters in game; this preview shows the plain message.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF8A8F98)
                                )
                            }
                        }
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
                                iconPath = if (iconStyle == "your_image") null else "",
                                motd = composedMotd,
                                iconStyle = composedIconStyle,
                                gamemodeType = if (edition == ServerEdition.JAVA) gamemodeType else null
                            ),
                            selectedIconUri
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
                                iconPath = if (iconStyle == "your_image") null else "",
                                motd = composedMotd,
                                iconStyle = composedIconStyle,
                                gamemodeType = if (edition == ServerEdition.JAVA) gamemodeType else null
                            ),
                            selectedIconUri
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
}

/**
 * MOTD builder support: Minecraft-style § codes (color + style) stored as plain
 * text so engines and existing profile JSON can round-trip them unchanged.
 * Format stored per line: §<color>§<styles...><text>, two lines joined by \n.
 */
private data class MotdStyle(val bold: Boolean = false, val italic: Boolean = false, val obfuscated: Boolean = false)

private const val MOTD_DEFAULT_COLOR = "f"

/** Anvil's MOTD is two lines of ~45 characters; we cap at 45 to match. */
private const val MOTD_MAX_LENGTH = 45

/** (code, label, argb) for the Minecraft § color codes a player can pick. */
private val MOTD_COLORS: List<Triple<String, String, Long>> = listOf(
    Triple("0", "Black", 0xFF000000L),
    Triple("1", "Dark Blue", 0xFF0000AAL),
    Triple("2", "Dark Green", 0xFF00AA00L),
    Triple("3", "Dark Aqua", 0xFF00AAAAL),
    Triple("4", "Dark Red", 0xFFAA0000L),
    Triple("6", "Gold", 0xFFFFAA00L),
    Triple("7", "Gray", 0xFFAAAAAAL),
    Triple("9", "Blue", 0xFF5555FFL),
    Triple("a", "Green", 0xFF55FF55L),
    Triple("c", "Red", 0xFFFF5555L),
    Triple("d", "Pink", 0xFFFF55FFL),
    Triple("e", "Yellow", 0xFFFFFF55L),
    Triple("f", "White", 0xFFFFFFFFL),
)

/** Styled two-line preview of the MOTD as the Minecraft server list renders it. */
private fun motdPreviewText(
    line1: String,
    line2: String,
    color: String,
    bold: Boolean,
    italic: Boolean,
): AnnotatedString = buildAnnotatedString {
    val span = SpanStyle(
        color = Color(motdColorArgb(color)),
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
    )
    listOf(line1, line2).filter { it.isNotBlank() }.forEachIndexed { index, line ->
        if (index > 0) append('\n')
        withStyle(span) { append(line) }
    }
}

/**
 * The [index]-th line of a stored MOTD (§ codes and all), or "" when absent. Splitting on the
 * raw newline keeps the codes attached, so editing an existing server never loses its colour.
 */
private fun motdLine(motd: String?, index: Int): String {
    if (motd.isNullOrEmpty()) return ""
    val lines = motd.split("\n")
    val raw = if (index == 0) lines.firstOrNull().orEmpty() else lines.getOrNull(1).orEmpty()
    // Strip the § codes [buildMotd] re-adds from the pickers, so re-saving an existing MOTD is
    // idempotent instead of stacking a second colour prefix.
    return stripMotdCodes(raw)
}

/** Drops every §<code> pair, leaving only the player-visible text. */
private fun stripMotdCodes(line: String): String =
    line.replace(Regex("§[0-9a-fk-or]", RegexOption.IGNORE_CASE), "")

private fun parseMotdColor(motd: String?): String {
    if (motd.isNullOrEmpty()) return MOTD_DEFAULT_COLOR
    val index = motd.indexOf('§')
    if (index < 0 || index + 1 >= motd.length) return MOTD_DEFAULT_COLOR
    val code = motd[index + 1]
    return if (code in '0'..'9' || code in 'a'..'f') code.toString() else MOTD_DEFAULT_COLOR
}

private fun parseMotdStyle(motd: String?): MotdStyle {
    if (motd.isNullOrEmpty()) return MotdStyle()
    return MotdStyle(
        bold = motd.contains("§l"),
        italic = motd.contains("§o"),
        obfuscated = motd.contains("§k"),
    )
}

private fun buildMotd(
    line1: String,
    line2: String,
    color: String,
    bold: Boolean,
    italic: Boolean,
    obfuscated: Boolean,
): String {
    val styles = buildString {
        if (bold) append('l')
        if (italic) append('o')
        if (obfuscated) append('k')
    }
    val prefix = "§$color" + if (styles.isEmpty()) "" else styles.map { "§$it" }.joinToString("")
    return listOf(line1, line2)
        .filter { it.isNotBlank() }
        .joinToString("\n") { "$prefix$it" }
}

/** Minecraft § color codes mapped to ARGB for preview rendering. */
private fun motdColorArgb(code: String): Long = when (code) {
    "0" -> 0xFF000000L
    "1" -> 0xFF0000AAL
    "2" -> 0xFF00AA00L
    "3" -> 0xFF00AAAAL
    "4" -> 0xFFAA0000L
    "5" -> 0xFFAA00AAL
    "6" -> 0xFFFFAA00L
    "7" -> 0xFFAAAAAAL
    "8" -> 0xFF555555L
    "9" -> 0xFF5555FFL
    "a" -> 0xFF55FF55L
    "b" -> 0xFF55FFFFL
    "c" -> 0xFFFF5555L
    "d" -> 0xFFFF55FFL
    "e" -> 0xFFFFFF55L
    else -> 0xFFFFFFFFL
}

@Composable
private fun MotdStyleToggle(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MineHostTextSecondary,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
