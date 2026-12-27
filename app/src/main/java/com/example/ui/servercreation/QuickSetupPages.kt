package com.example.ui.servercreation

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ServerEdition
import com.example.server.addons.ServerAddonSupport
import com.example.server.engine.WorldSeedMode
import com.example.server.setup.ChunkyPregenSupport
import com.example.server.template.TemplateRegistry
import com.example.server.version.BedrockVersionOption
import com.example.server.version.EngineInstallability
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilChip
import com.example.ui.components.AnvilDialog
import com.example.ui.components.AnvilSecondaryButton
import com.example.ui.components.AnvilSkeleton
import com.example.ui.components.AnvilSwitch
import com.example.ui.components.AnvilTextInput
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import com.example.world.SeedParseResult
import com.example.world.WorldSeedParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Recovered Anvil Quick Setup pages
// Evidence: anvil-decode/res/layout/fragment_quick_setup.xml,
// page_quick_setup_edition.xml, values/strings.xml, QuickSetupFragment.smali
// ---------------------------------------------------------------------------

data class GamemodeOption(
    val id: String,
    val name: String,
    val description: String,
    @DrawableRes val iconRes: Int,
)

val anvilGamemodeOptions: List<GamemodeOption> = listOf(
    GamemodeOption(
        id = "bskyblock",
        name = "SkyBlock",
        description = "Start on a tiny floating island with a chest of supplies. Expand your sky empire, one block at a time.",
        iconRes = R.drawable.anvil_ic_gamemode_bskyblock,
    ),
    GamemodeOption(
        id = "aoneblock",
        name = "OneBlock",
        description = "Everything begins with one magic block. Mine it forever. Each break spawns new blocks, mobs and biomes.",
        iconRes = R.drawable.anvil_ic_gamemode_aoneblock,
    ),
    GamemodeOption(
        id = "acidisland",
        name = "AcidIsland",
        description = "Surrounded by a sea of acid. Don't fall in. Build outward and stay above the surface to survive.",
        iconRes = R.drawable.anvil_ic_gamemode_acidisland,
    ),
    GamemodeOption(
        id = "caveblock",
        name = "CaveBlock",
        description = "Trapped deep underground. Clear out the rock, manage scarce resources, and carve out your own kingdom.",
        iconRes = R.drawable.anvil_ic_gamemode_caveblock,
    ),
)

fun gamemodeDisplayName(type: String?): String? = anvilGamemodeOptions.firstOrNull { it.id == type }?.name

internal fun formatQuickSetupGb(memoryMb: Int): String {
    return if (memoryMb % 1024 == 0) {
        "${memoryMb / 1024}.0 GB"
    } else {
        String.format(Locale.US, "%.1f GB", memoryMb / 1024f)
    }
}

@Composable
internal fun QuickPageScroll(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
        content = content,
    )
}

@Composable
internal fun QuickPageHeader(title: String, subtitle: String) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = title,
        style = AnvilTextStyles.ScreenTitle.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
        color = colors.primaryText,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = subtitle,
        style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
        color = colors.secondaryText,
    )
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun QuickSmallLabel(text: String, modifier: Modifier = Modifier) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = text,
        modifier = modifier,
        style = AnvilTextStyles.SectionLabel.copy(
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.06.sp,
        ),
        color = colors.secondaryText,
    )
}

@Composable
internal fun QuickSelectionIndicator(selected: Boolean, modifier: Modifier = Modifier) {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(CircleShape)
            .border(1.5.dp, if (selected) colors.accent else colors.border, CircleShape)
            .background(if (selected) colors.highlightTint else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(colors.accent))
        }
    }
}

// ---------------------------------------------------------------------------
// Page 0 — Name
// ---------------------------------------------------------------------------

@Composable
internal fun QuickSetupNamePage(
    draft: CreateServerDraft,
    wizardViewModel: CreateServerWizardViewModel,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    var motdEditorOpen by rememberSaveable { mutableStateOf(false) }
    QuickPageScroll(modifier) {
        QuickPageHeader(
            title = "Name your server",
            subtitle = "Only you see this name. Friends see the message below in their server list.",
        )
        QuickSmallLabel("Server name")
        Spacer(Modifier.height(8.dp))
        AnvilTextInput(
            value = draft.serverName,
            onValueChange = { value ->
                wizardViewModel.updateDraft { it.copy(serverName = value.take(40)) }
            },
            placeholder = "e.g. Survival World",
        )
        Spacer(Modifier.height(16.dp))
        QuickSmallLabel("Suggestions")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Survival World", "Creative Hub", "SMP Server").forEach { suggestion ->
                AnvilChip(
                    text = suggestion,
                    onClick = {
                        wizardViewModel.updateDraft { it.copy(serverName = suggestion) }
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Mini Games", "Modded World").forEach { suggestion ->
                AnvilChip(
                    text = suggestion,
                    onClick = {
                        wizardViewModel.updateDraft { it.copy(serverName = suggestion) }
                    },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        QuickSmallLabel("Description (optional)")
        Spacer(Modifier.height(8.dp))
        AnvilCard(
            onClick = { motdEditorOpen = true },
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = draft.motdLine1.ifBlank { "Server description" },
                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp),
                    color = if (draft.motdLine1.isBlank()) colors.secondaryText else colors.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_edit),
                    contentDescription = "Edit description",
                    modifier = Modifier.size(18.dp),
                    tint = colors.secondaryText,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Shown to players in their server list.",
            style = AnvilTextStyles.BodySmall,
            color = colors.secondaryText,
        )
    }

    if (motdEditorOpen) {
        var line1 by remember(draft.motdLine1) { mutableStateOf(draft.motdLine1) }
        var line2 by remember(draft.motdLine2) { mutableStateOf(draft.motdLine2) }
        var colorCode by remember(draft.motdColor) { mutableStateOf(draft.motdColor) }
        val colorOptions = listOf(
            "§f" to "White",
            "§a" to "Green",
            "§e" to "Yellow",
            "§b" to "Aqua",
            "§6" to "Gold",
            "§c" to "Red",
            "§d" to "Light purple",
        )
        AnvilDialog(
            title = "Server description",
            onDismissRequest = { motdEditorOpen = false },
            confirmLabel = "Save",
            onConfirm = {
                wizardViewModel.updateDraft {
                    it.copy(motdLine1 = line1.trim(), motdLine2 = line2.trim(), motdColor = colorCode)
                }
                motdEditorOpen = false
            },
            dismissLabel = "Cancel",
            onDismiss = { motdEditorOpen = false },
        ) {
            Column {
                AnvilTextInput(
                    value = line1,
                    onValueChange = { line1 = it.take(60) },
                    label = "Line 1",
                    placeholder = "Welcome to my server!",
                )
                Spacer(Modifier.height(10.dp))
                AnvilTextInput(
                    value = line2,
                    onValueChange = { line2 = it.take(60) },
                    label = "Line 2 (optional)",
                    placeholder = "Shown below line 1",
                )
                Spacer(Modifier.height(14.dp))
                QuickSmallLabel("TEXT COLOR")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (option in colorOptions.take(4)) {
                        AnvilChip(
                            text = option.second,
                            selected = colorCode == option.first,
                            onClick = { colorCode = option.first },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (option in colorOptions.drop(4)) {
                        AnvilChip(
                            text = option.second,
                            selected = colorCode == option.first,
                            onClick = { colorCode = option.first },
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Page 9 — Edition (fragment order: second visible page)
// ---------------------------------------------------------------------------

@Composable
internal fun QuickSetupEditionPage(
    editionChoice: String,
    gamemodeMode: Boolean,
    onSelect: (String) -> Unit,
    onUnavailable: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    fun selectChoice(choice: String) {
        if (gamemodeMode && choice != "JAVA") {
            onUnavailable("Gamemode setup uses Java Edition only")
        } else {
            onSelect(choice)
        }
    }
    QuickPageScroll(modifier) {
        QuickPageHeader(
            title = "Which Minecraft do your friends play?",
            subtitle = "Java and Bedrock are two separate versions of Minecraft. With cross-play, players from both can play together.",
        )
        AnvilCard(
            onClick = { selectChoice("EVERYONE") },
            modifier = Modifier.alpha(if (gamemodeMode) 0.55f else 1f),
            borderColor = if (editionChoice == "EVERYONE") colors.accent else colors.border,
            borderWidth = if (editionChoice == "EVERYONE") 2.dp else 1.dp,
            contentPadding = PaddingValues(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(90.dp).height(64.dp)) {
                    Box(
                        modifier = Modifier
                            .padding(start = 2.dp, top = 2.dp)
                            .size(44.dp)
                            .rotate(-8f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (editionChoice == "EVERYONE") colors.setupOrangeTint else colors.cardTinted),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_edition_java),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = colors.editionJava,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .padding(start = 38.dp, top = 12.dp)
                            .size(50.dp)
                            .rotate(6f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (editionChoice == "EVERYONE") colors.setupBlueTint else colors.cardTinted),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_edition_bedrock),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = colors.editionBedrock,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "RECOMMENDED",
                        style = AnvilTextStyles.SectionLabel.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.08.sp),
                        color = colors.accent,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Cross-play",
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Java and Bedrock players in one world",
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (editionChoice == "EVERYONE") {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_check_circle),
                        contentDescription = "Selected",
                        modifier = Modifier.size(22.dp),
                        tint = colors.accent,
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        QuickSmallLabel("Or one edition only")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) {
                EditionSmallCard(
                    title = "Java Edition",
                    description = "Minecraft Launcher on PC and Mac",
                    iconRes = R.drawable.anvil_ic_edition_java,
                    iconTint = colors.editionJava,
                    selected = editionChoice == "JAVA",
                    filtered = false,
                    onClick = { selectChoice("JAVA") },
                )
            }
            Box(Modifier.weight(1f)) {
                EditionSmallCard(
                    title = "Bedrock Edition",
                    description = "Phones, consoles and Microsoft Store",
                    iconRes = R.drawable.anvil_ic_edition_bedrock,
                    iconTint = colors.editionBedrock,
                    selected = editionChoice == "BEDROCK",
                    filtered = gamemodeMode,
                    onClick = { selectChoice("BEDROCK") },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        val impactLines = when (editionChoice) {
            "EVERYONE" -> listOf(
                "Adds Geyser, a free add-on that lets Bedrock players in",
                "Bedrock players get their own address and port",
                "Xbox, PlayStation and Switch join with a free app like BedrockTogether",
                "Modded blocks and items may not show for Bedrock players",
            )
            "BEDROCK" -> listOf(
                "Pick PowerNukkitX next for Bedrock only, or a Geyser server so Java can join too",
                "Bedrock players get their own address and port",
                "Xbox, PlayStation and Switch join with a free app like BedrockTogether",
            )
            else -> listOf(
                "Only players on Java Edition can join",
                "You can add Bedrock later in the server's Network settings",
            )
        }
        AnvilCard(
            containerColor = colors.cardTinted,
            borderColor = colors.border,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
        ) {
            QuickSmallLabel("What this means")
            Spacer(Modifier.height(6.dp))
            for (line in impactLines) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_check_circle),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp).padding(top = 1.dp),
                        tint = colors.accent,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = line,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
                        color = colors.primaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun EditionSmallCard(
    title: String,
    description: String,
    @DrawableRes iconRes: Int,
    iconTint: Color,
    selected: Boolean,
    filtered: Boolean,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    AnvilCard(
        onClick = onClick,
        modifier = Modifier.alpha(if (filtered) 0.55f else 1f),
        borderColor = if (selected) colors.accent else colors.border,
        borderWidth = if (selected) 2.dp else 1.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) colors.highlightTint else colors.cardTinted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = iconTint,
                )
            }
            Spacer(Modifier.weight(1f))
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_check_circle),
                    contentDescription = "Selected",
                    modifier = Modifier.size(22.dp),
                    tint = colors.accent,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
            color = colors.primaryText,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = description,
            style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = colors.secondaryText,
        )
    }
}

// ---------------------------------------------------------------------------
// Page 1 — Software
// ---------------------------------------------------------------------------

private data class SoftwareOption(
    val key: String,
    val engineId: String?,
    val name: String,
    val description: String,
    @DrawableRes val iconRes: Int,
    val tags: List<String>,
    val supportedInBuild: Boolean,
    val optimized: Boolean = false,
    val unavailableMessage: String? = null,
)

@Composable
internal fun QuickSetupSoftwarePage(
    draft: CreateServerDraft,
    editionChoice: String,
    gamemodeMode: Boolean,
    gamemodeName: String?,
    availableEngineIds: Set<String>,
    onSelectEngine: (engineId: String, optimized: Boolean) -> Unit,
    onUnavailable: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val javaEdition = editionChoice != "BEDROCK"
    val crossPlay = editionChoice == "EVERYONE"

    val options: List<SoftwareOption> = when {
        gamemodeMode -> listOf(
            SoftwareOption(
                key = "java_paper",
                engineId = "java_paper",
                name = "Paper",
                description = "High performance, best for survival and plugins",
                iconRes = R.drawable.anvil_ic_software_paper,
                tags = listOf("Plugins", "Recommended"),
                supportedInBuild = true,
            ),
        )
        !javaEdition -> listOf(
            SoftwareOption(
                key = "bedrock_power_nukkit_x",
                engineId = "bedrock_power_nukkit_x",
                name = "PowerNukkitX",
                description = "Bedrock Edition only, for phones, tablets and consoles",
                iconRes = R.drawable.anvil_ic_software_powernukkitx,
                tags = listOf("Experimental"),
                supportedInBuild = true,
            ),
        )
        else -> listOf(
            SoftwareOption(
                key = "java_paper",
                engineId = "java_paper",
                name = "Paper",
                description = "High performance, best for survival and plugins",
                iconRes = R.drawable.anvil_ic_software_paper,
                tags = listOf("Plugins", "Recommended"),
                supportedInBuild = true,
            ),
            SoftwareOption(
                key = "java_vanilla",
                engineId = "java_vanilla",
                name = "Vanilla",
                description = "Pure Minecraft, exactly as Mojang ships it, no mods or plugins",
                iconRes = R.drawable.anvil_ic_software_vanilla,
                tags = listOf("No mods"),
                supportedInBuild = true,
            ),
            SoftwareOption(
                key = "java_fabric",
                engineId = "java_fabric",
                name = "Fabric",
                description = "Plain mod loader, setup your own modpack or pick one from Modrinth",
                iconRes = R.drawable.anvil_ic_software_fabric,
                tags = listOf("Mods"),
                supportedInBuild = true,
            ),
            SoftwareOption(
                key = "neoforge",
                engineId = null,
                name = "NeoForge",
                description = "Modern Forge fork, for NeoForge mods and newer modpacks",
                iconRes = R.drawable.anvil_ic_software_neoforge,
                tags = listOf("Mods"),
                supportedInBuild = false,
                unavailableMessage = "NeoForge is not available in this build",
            ),
            SoftwareOption(
                key = "forge",
                engineId = null,
                name = "Forge",
                description = "The original mod loader, for Forge mods and most 1.20.1 modpacks",
                iconRes = R.drawable.anvil_ic_software_forge,
                tags = listOf("Mods"),
                supportedInBuild = false,
                unavailableMessage = "Forge is not available in this build",
            ),
            SoftwareOption(
                key = "purpur",
                engineId = null,
                name = "Purpur",
                description = "Paper with extra gameplay settings, same plugins",
                iconRes = R.drawable.anvil_ic_software_purpur,
                tags = listOf("Plugins"),
                supportedInBuild = false,
                unavailableMessage = "Purpur is not available in this build",
            ),
        )
    }

    val optimizedSelected = draft.engine?.id == "java_fabric" && draft.optimizedConfig
    val optimizedAvailable = availableEngineIds.contains("java_fabric")
    val optimizedBlocked = crossPlay && ServerAddonSupport.geyserPlatform("java_fabric") == null

    QuickPageScroll(modifier) {
        QuickPageHeader(
            title = "Choose software",
            subtitle = "Pick the server software that fits your needs.",
        )
        if (gamemodeMode) {
            AnvilCard(
                containerColor = colors.cardTinted,
                borderColor = colors.border,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.padding(bottom = 16.dp),
            ) {
                Text(
                    text = "Paper is preselected for gamemode setup",
                    style = AnvilTextStyles.CardTitle,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "BentoBox and the ${gamemodeName ?: "gamemode"} addon are not downloaded automatically in this build. Place the BentoBox addon JAR files in the server's plugins/BentoBox/addons folder after setup to finish.",
                    style = AnvilTextStyles.BodySmall.copy(lineHeight = 17.sp),
                    color = colors.secondaryText,
                )
            }
        }

        if (javaEdition && !gamemodeMode) {
            val optimizedEnabled = optimizedAvailable && !optimizedBlocked
            AnvilCard(
                onClick = {
                    if (optimizedEnabled) {
                        onSelectEngine("java_fabric", true)
                    } else {
                        onUnavailable(
                            if (optimizedBlocked) {
                                "Bedrock players can't join Fabric servers without Geyser support"
                            } else {
                                "Optimized Fabric is not available right now"
                            },
                        )
                    }
                },
                modifier = Modifier.alpha(if (optimizedEnabled) 1f else 0.55f).padding(bottom = 20.dp),
                borderColor = if (optimizedSelected) colors.accent else colors.border,
                borderWidth = if (optimizedSelected) 2.dp else 1.dp,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.anvil_ic_software_fabric),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Optimized Fabric",
                                style = AnvilTextStyles.CardTitle.copy(fontWeight = FontWeight.Bold),
                                color = colors.primaryText,
                            )
                            Spacer(Modifier.width(8.dp))
                            AnvilChip(text = "Mods")
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = "Fabric with optimized server config tuning. No performance mods or plugins are installed automatically.",
                            style = AnvilTextStyles.BodySmall,
                            color = colors.secondaryText,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    QuickSelectionIndicator(selected = optimizedSelected)
                }
            }
            QuickSmallLabel("Or pick the software yourself")
            Spacer(Modifier.height(10.dp))
        }

        AnvilCard(contentPadding = PaddingValues(0.dp)) {
            options.forEachIndexed { index, option ->
                val available = option.engineId != null && availableEngineIds.contains(option.engineId)
                val geyserBlocked = crossPlay && javaEdition && option.engineId != null &&
                    ServerAddonSupport.geyserPlatform(option.engineId) == null
                val enabled = option.supportedInBuild && available && !geyserBlocked
                val reason = when {
                    !option.supportedInBuild -> option.unavailableMessage ?: "${option.name} is not available in this build"
                    geyserBlocked -> "Bedrock players can't join ${option.name} servers. The Bedrock add-on doesn't work on it."
                    option.engineId != null && !available -> "${option.name} is not available right now"
                    else -> null
                }
                val description = if (geyserBlocked) {
                    "Bedrock players can't join ${option.name} servers. The Bedrock add-on doesn't work on it."
                } else {
                    option.description
                }
                val selected = option.engineId != null && draft.engine?.id == option.engineId &&
                    !(option.engineId == "java_fabric" && draft.optimizedConfig)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (enabled) 1f else 0.5f)
                        .clickable {
                            if (enabled && option.engineId != null) {
                                onSelectEngine(option.engineId, option.optimized)
                            } else {
                                onUnavailable(reason ?: "${option.name} is not available")
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        painter = painterResource(option.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(36.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = option.name,
                                style = AnvilTextStyles.CardTitle,
                                color = colors.primaryText,
                            )
                            Spacer(Modifier.width(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                option.tags.forEach { tag ->
                                    AnvilChip(text = tag)
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = description,
                            style = AnvilTextStyles.BodySmall,
                            color = colors.secondaryText,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    QuickSelectionIndicator(selected = selected)
                }
                if (index != options.lastIndex) {
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Page 2 — Version / JAR
// ---------------------------------------------------------------------------

@Composable
internal fun QuickSetupVersionPage(
    draft: CreateServerDraft,
    wizardViewModel: CreateServerWizardViewModel,
    dynamicState: CreateServerWizardViewModel.DynamicVersionState,
    versionOptions: List<BedrockVersionOption>,
    installability: EngineInstallability,
    gamemodeMode: Boolean,
    gamemodeName: String?,
    onUnavailable: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = draft.engine
    val isPaper = engine?.id == "java_paper"
    val manualRequired = installability == EngineInstallability.MANUAL_VERIFICATION_REQUIRED

    val manualLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val hash = withContext(Dispatchers.IO) { sha256Hex(context, uri) }
                if (hash != null) {
                    wizardViewModel.updateDraft {
                        it.copy(
                            manualEngineJarUri = uri,
                            manualEngineSha256 = hash,
                            manualEngineInstallAcknowledged = false,
                        )
                    }
                    Toast.makeText(context, "SHA-256 calculated from the selected JAR", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Could not read the selected JAR", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    QuickPageScroll(modifier) {
        QuickPageHeader(
            title = "Choose your version",
            subtitle = if (engine != null) {
                "Which Minecraft version your ${engine.name} server runs. We set it up for you on the first start."
            } else {
                "Download the JAR file for your server software."
            },
        )

        if (gamemodeMode) {
            AnvilCard(
                containerColor = colors.cardTinted,
                borderColor = colors.border,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.padding(bottom = 16.dp),
            ) {
                Text(
                    text = "Paper will be preselected for ${gamemodeName ?: "your gamemode"}",
                    style = AnvilTextStyles.CardTitle,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "BentoBox and the ${gamemodeName ?: "gamemode"} addon are not downloaded automatically in this build; place the BentoBox addon JAR files in the server's plugins/BentoBox/addons folder to finish setup.",
                    style = AnvilTextStyles.BodySmall.copy(lineHeight = 17.sp),
                    color = colors.secondaryText,
                )
            }
        }

        if (engine == null) {
            AnvilCard(contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "Select software first",
                    style = AnvilTextStyles.CardTitle,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Go back to the Software step and pick a server type.",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
        } else if (isPaper) {
            when (dynamicState) {
                is CreateServerWizardViewModel.DynamicVersionState.IDLE,
                is CreateServerWizardViewModel.DynamicVersionState.LOADING -> {
                    AnvilSkeleton(Modifier.fillMaxWidth().height(78.dp))
                    Spacer(Modifier.height(12.dp))
                    AnvilSkeleton(Modifier.fillMaxWidth().height(54.dp))
                    Spacer(Modifier.height(12.dp))
                    AnvilSkeleton(Modifier.fillMaxWidth().height(54.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Loading versions…",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
                is CreateServerWizardViewModel.DynamicVersionState.ERROR -> {
                    AnvilCard(contentPadding = PaddingValues(16.dp)) {
                        Text(
                            text = "Could not load versions. Check your connection.",
                            style = AnvilTextStyles.CardTitle,
                            color = colors.primaryText,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = dynamicState.message,
                            style = AnvilTextStyles.BodySmall,
                            color = colors.secondaryText,
                        )
                        Spacer(Modifier.height(14.dp))
                        AnvilSecondaryButton(
                            text = "Retry",
                            onClick = { wizardViewModel.retryPaperFetch() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                is CreateServerWizardViewModel.DynamicVersionState.LOADED -> {
                    if (dynamicState.versions.isEmpty()) {
                        AnvilCard(contentPadding = PaddingValues(16.dp)) {
                            Text(
                                text = "No Paper versions found",
                                style = AnvilTextStyles.CardTitle,
                                color = colors.primaryText,
                            )
                            Spacer(Modifier.height(10.dp))
                            AnvilSecondaryButton(
                                text = "Retry",
                                onClick = { wizardViewModel.retryPaperFetch() },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    } else {
                        VersionOptionList(
                            options = dynamicState.versions,
                            selectedVersion = draft.bedrockVersion,
                            onSelect = { wizardViewModel.selectBedrockVersion(it) },
                        )
                    }
                }
            }
        } else {
            if (versionOptions.isEmpty()) {
                AnvilCard(contentPadding = PaddingValues(16.dp)) {
                    Text(
                        text = "No versions found for this server type.",
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Check your connection or pick another server software.",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
            } else {
                VersionOptionList(
                    options = versionOptions,
                    selectedVersion = draft.bedrockVersion,
                    onSelect = { wizardViewModel.selectBedrockVersion(it) },
                )
            }
        }

        if (manualRequired) {
            Spacer(Modifier.height(16.dp))
            AnvilCard(
                containerColor = colors.warningCardBackground,
                borderColor = colors.border,
                contentPadding = PaddingValues(16.dp),
            ) {
                Text(
                    text = "Manual engine verification required",
                    style = AnvilTextStyles.CardTitle.copy(fontWeight = FontWeight.Bold),
                    color = colors.statusYellow,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "This build has no trusted publisher checksum for the selected engine. Select the exact publisher JAR, enter a SHA-256 obtained independently from the publisher, and confirm verification.",
                    style = AnvilTextStyles.BodySmall.copy(lineHeight = 17.sp),
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(12.dp))
                AnvilSecondaryButton(
                    text = if (draft.manualEngineJarUri == null) "Select exact engine JAR" else "Replace selected JAR",
                    onClick = {
                        manualLauncher.launch(
                            arrayOf(
                                "application/java-archive",
                                "application/octet-stream",
                                "application/zip",
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (draft.manualEngineJarUri != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Selected: ${draft.manualEngineJarUri.lastPathSegment?.substringAfterLast('/') ?: "engine JAR"}",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.statusYellow,
                    )
                }
                Spacer(Modifier.height(12.dp))
                val shaValid = draft.manualEngineSha256.matches(Regex("^[A-Fa-f0-9]{64}$"))
                AnvilTextInput(
                    value = draft.manualEngineSha256,
                    onValueChange = { value ->
                        wizardViewModel.updateDraft {
                            it.copy(
                                manualEngineSha256 = value.filter { ch -> ch.isLetterOrDigit() }.take(64),
                                manualEngineInstallAcknowledged = false,
                            )
                        }
                    },
                    label = "Independent SHA-256",
                    isError = draft.manualEngineSha256.isNotEmpty() && !shaValid,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${draft.manualEngineSha256.length}/64 hexadecimal characters",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AnvilSwitch(
                        checked = draft.manualEngineInstallAcknowledged,
                        onCheckedChange = { checked ->
                            wizardViewModel.updateDraft { it.copy(manualEngineInstallAcknowledged = checked) }
                        },
                        enabled = draft.manualEngineJarUri != null && shaValid,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "I confirm this checksum was obtained independently and matches the exact selected JAR.",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.primaryText,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun VersionOptionList(
    options: List<BedrockVersionOption>,
    selectedVersion: String?,
    onSelect: (BedrockVersionOption) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val latest = options.firstOrNull { it.recommended } ?: options.firstOrNull()
    val others = options.filter { it != latest }
    if (latest != null) {
        val latestSelected = selectedVersion == latest.bedrockVersion
        AnvilCard(
            onClick = { onSelect(latest) },
            borderColor = if (latestSelected) colors.accent else colors.border,
            borderWidth = if (latestSelected) 2.dp else 1.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Minecraft ${latest.bedrockVersion}",
                        style = AnvilTextStyles.CardTitle.copy(fontWeight = FontWeight.Bold),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (latest.recommended) "Latest version, recommended" else latest.engineBuildName,
                        style = AnvilTextStyles.BodySmall,
                        color = if (latest.recommended) colors.accent else colors.secondaryText,
                    )
                }
                Spacer(Modifier.width(10.dp))
                if (latestSelected) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_check_circle),
                        contentDescription = "Selected",
                        modifier = Modifier.size(22.dp),
                        tint = colors.accent,
                    )
                } else {
                    QuickSelectionIndicator(selected = false)
                }
            }
        }
    }
    if (others.isNotEmpty()) {
        Spacer(Modifier.height(20.dp))
        QuickSmallLabel("Choose another version")
        Spacer(Modifier.height(10.dp))
        AnvilCard(contentPadding = PaddingValues(0.dp)) {
            others.forEachIndexed { index, option ->
                val selected = selectedVersion == option.bedrockVersion
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(option) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Minecraft ${option.bedrockVersion}",
                            style = AnvilTextStyles.CardTitle,
                            color = colors.primaryText,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = option.engineBuildName,
                            style = AnvilTextStyles.BodySmall,
                            color = colors.secondaryText,
                        )
                    }
                    QuickSelectionIndicator(selected = selected)
                }
                if (index != others.lastIndex) {
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                }
            }
        }
    }
    if (latest != null && !latest.recommended) {
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Select a version to continue.",
            style = AnvilTextStyles.BodySmall,
            color = colors.secondaryText,
        )
    }
}

private fun sha256Hex(context: Context, uri: Uri): String? {
    return runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
        input.use { stream ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = stream.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { byteValue -> "%02x".format(byteValue) }
    }.getOrNull()
}

// ---------------------------------------------------------------------------
// Page 4 — Memory
// ---------------------------------------------------------------------------

@Composable
internal fun QuickSetupMemoryPage(
    draft: CreateServerDraft,
    wizardViewModel: CreateServerWizardViewModel,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val memoryInfo = remember(context) {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(info)
        info
    }
    val totalRamMb = (memoryInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(1)
    val availableRamMb = (memoryInfo.availMem / (1024L * 1024L)).toInt().coerceAtLeast(0)
    val memoryMb = draft.memoryMb
    val sliderStep = ((memoryMb - 512) / 512f).coerceIn(0f, 23f)
    val overThreshold = memoryMb > totalRamMb * 0.7

    QuickPageScroll(modifier) {
        QuickPageHeader(
            title = "Memory",
            subtitle = "How much of your phone's memory the server can use. Recommended fits most servers.",
        )
        AnvilCard(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Allocated RAM",
                    style = AnvilTextStyles.CardTitle,
                    color = colors.primaryText,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatQuickSetupGb(memoryMb),
                    style = AnvilTextStyles.CardTitle.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent,
                )
            }
            Spacer(Modifier.height(10.dp))
            Slider(
                value = sliderStep,
                onValueChange = { raw ->
                    val step = raw.roundToInt().coerceIn(0, 23)
                    val newMb = 512 + step * 512
                    wizardViewModel.updateDraft { it.copy(memoryMb = newMb) }
                },
                valueRange = 0f..23f,
                steps = 22,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent,
                    inactiveTrackColor = colors.border,
                ),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("0.5 GB", style = AnvilTextStyles.BodySmall, color = colors.secondaryText)
                Spacer(Modifier.weight(1f))
                Text("12 GB", style = AnvilTextStyles.BodySmall, color = colors.secondaryText)
            }
            if (memoryMb > availableRamMb) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Only about ${formatQuickSetupGb(availableRamMb)} is free right now, so the server will use around that much.",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
            Spacer(Modifier.height(16.dp))
            QuickSmallLabel("Quick presets")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple("Low", 768, "Low"),
                    Triple("Recommended", 1024, "Recommended"),
                    Triple("High", 2048, "High"),
                ).forEach { (label, presetMb, _) ->
                    AnvilChip(
                        text = label,
                        selected = memoryMb == presetMb,
                        onClick = {
                            wizardViewModel.updateDraft { it.copy(memoryMb = presetMb) }
                        },
                    )
                }
            }
        }
        if (overThreshold) {
            Spacer(Modifier.height(14.dp))
            AnvilCard(
                containerColor = colors.warningCardBackground,
                borderColor = colors.border,
                contentPadding = PaddingValues(14.dp),
            ) {
                Text(
                    text = "⚠️ Allocating over 70% of device RAM may cause instability. This is not recommended.",
                    style = AnvilTextStyles.BodySmall.copy(lineHeight = 17.sp),
                    color = colors.statusYellow,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        AnvilCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Performance mode",
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Allocates more memory up front for smoother, more consistent performance.",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.width(10.dp))
                AnvilSwitch(
                    checked = draft.performanceMode,
                    onCheckedChange = { checked ->
                        wizardViewModel.updateDraft { it.copy(performanceMode = checked) }
                    },
                )
            }
            if (draft.performanceMode) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Only recommended for devices with plenty of free memory. On low-RAM devices, the system may stop the server if it runs out of memory.",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.warn,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Page 5 — Settings
// ---------------------------------------------------------------------------

@Composable
private fun QuickSettingRow(
    @DrawableRes iconRes: Int,
    title: String,
    value: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (enabled) colors.secondaryText else colors.secondaryText.copy(alpha = 0.4f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            style = AnvilTextStyles.CardTitle,
            color = if (enabled) colors.primaryText else colors.secondaryText,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
            color = if (enabled) colors.primaryText else colors.secondaryText,
            maxLines = 1,
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            painter = painterResource(R.drawable.anvil_ic_chevron_right),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = if (enabled) colors.secondaryText else colors.secondaryText.copy(alpha = 0.4f),
        )
    }
}

@Composable
private fun QuickToggleRow(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (enabled) colors.secondaryText else colors.secondaryText.copy(alpha = 0.4f),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle,
                color = if (enabled) colors.primaryText else colors.secondaryText,
            )
            if (description.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        AnvilSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
internal fun QuickSetupSettingsPage(
    draft: CreateServerDraft,
    wizardViewModel: CreateServerWizardViewModel,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    var selectorDialog by rememberSaveable { mutableStateOf<String?>(null) }
    var addPlayerOpen by rememberSaveable { mutableStateOf(false) }
    var newPlayerName by rememberSaveable { mutableStateOf("") }
    val engineId = draft.engine?.id
    val isJava = TemplateRegistry.isJavaEditionEngine(engineId)
    val canChangeSkin = isJava && !draft.onlineMode && ServerAddonSupport.skinsAddon(engineId) != null
    val whitelist = draft.whitelistEntries.orEmpty()
        .split('\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    val seedError = if (draft.worldSeedMode == WorldSeedMode.CUSTOM) {
        (WorldSeedParser.parse(draft.seedInput) as? SeedParseResult.Invalid)?.message
    } else {
        null
    }
    val isFlat = draft.worldType == WorldType.FLAT
    val gamemodeLabel = when (draft.worldType) {
        WorldType.CREATIVE -> "Creative"
        WorldType.ADVENTURE -> "Adventure"
        else -> "Survival"
    }

    fun updateWhitelist(entries: List<String>) {
        wizardViewModel.updateDraft {
            it.copy(whitelistEntries = entries.joinToString("\n").takeIf { joined -> joined.isNotBlank() })
        }
    }

    QuickPageScroll(modifier) {
        QuickPageHeader(
            title = "Server settings",
            subtitle = "Customize your world and gameplay experience.",
        )
        Text(
            text = "World",
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(10.dp))
        AnvilCard(contentPadding = PaddingValues(0.dp)) {
            QuickSettingRow(
                iconRes = R.drawable.anvil_ic_gamemode,
                title = "Gamemode",
                value = if (isFlat) "Survival" else gamemodeLabel,
                enabled = !isFlat,
                onClick = {
                    if (isFlat) {
                        Toast.makeText(context, "Flat world uses Survival gamemode in this build", Toast.LENGTH_SHORT).show()
                    } else {
                        selectorDialog = "gamemode"
                    }
                },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickSettingRow(
                iconRes = R.drawable.anvil_ic_difficulty,
                title = "Difficulty",
                value = draft.difficulty.label,
                onClick = { selectorDialog = "difficulty" },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickSettingRow(
                iconRes = R.drawable.anvil_ic_globe,
                title = "World type",
                value = if (isFlat) "Flat" else "Default",
                onClick = { selectorDialog = "worldtype" },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_seed),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp).padding(top = 2.dp),
                    tint = colors.secondaryText,
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "World seed",
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(6.dp))
                    AnvilTextInput(
                        value = draft.seedInput,
                        onValueChange = { value ->
                            wizardViewModel.updateDraft {
                                it.copy(
                                    seedInput = value,
                                    worldSeedMode = if (value.isBlank()) WorldSeedMode.RANDOM else WorldSeedMode.CUSTOM,
                                )
                            }
                        },
                        placeholder = "Random",
                        isError = seedError != null,
                    )
                    if (seedError != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = seedError,
                            style = AnvilTextStyles.BodySmall,
                            color = colors.danger,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Server options",
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(10.dp))
        AnvilCard(contentPadding = PaddingValues(0.dp)) {
            QuickToggleRow(
                iconRes = R.drawable.anvil_ic_shield,
                title = "Block cracked players",
                description = "Verify users with Mojang (online mode)",
                checked = draft.onlineMode,
                onCheckedChange = { checked ->
                    wizardViewModel.updateDraft { it.copy(onlineMode = checked) }
                },
            )
            if (!draft.onlineMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 16.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_warning),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp).padding(top = 1.dp),
                        tint = colors.statusYellow,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Anyone can join using any name. Use a whitelist to stay safe.",
                            style = AnvilTextStyles.BodySmall.copy(lineHeight = 17.sp),
                            color = colors.primaryText,
                        )
                        if (!draft.whitelistEnabled) {
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.accent)
                                    .clickable {
                                        wizardViewModel.updateDraft { it.copy(whitelistEnabled = true) }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "Turn on whitelist",
                                    style = AnvilTextStyles.BodySmall.copy(fontWeight = FontWeight.Bold),
                                    color = colors.background,
                                )
                            }
                        }
                    }
                }
            }
            if (canChangeSkin) {
                HorizontalDivider(thickness = 1.dp, color = colors.border)
                QuickToggleRow(
                    iconRes = R.drawable.anvil_ic_person,
                    title = "Player skins",
                    description = "Without it, everyone looks like Steve",
                    checked = draft.skinsRestorerEnabled,
                    onCheckedChange = { checked ->
                        wizardViewModel.updateDraft { it.copy(skinsRestorerEnabled = checked) }
                    },
                )
            }
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickToggleRow(
                iconRes = R.drawable.anvil_ic_lucide_users,
                title = "Whitelist",
                description = "Only allow specific players to join",
                checked = draft.whitelistEnabled,
                onCheckedChange = { checked ->
                    wizardViewModel.updateDraft { it.copy(whitelistEnabled = checked) }
                },
            )
            if (draft.whitelistEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                ) {
                    HorizontalDivider(thickness = 1.dp, color = colors.border)
                    Spacer(Modifier.height(10.dp))
                    QuickSmallLabel("ALLOWED PLAYERS")
                    Spacer(Modifier.height(8.dp))
                    if (whitelist.isEmpty()) {
                        Text(
                            text = "No players added yet",
                            style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                            color = colors.secondaryText,
                        )
                    } else {
                        whitelist.forEach { player ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = player,
                                    style = AnvilTextStyles.Body,
                                    color = colors.primaryText,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    painter = painterResource(R.drawable.anvil_ic_trash),
                                    contentDescription = "Remove $player",
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            updateWhitelist(whitelist - player)
                                        }
                                        .padding(6.dp),
                                    tint = colors.secondaryText,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                            .clickable {
                                newPlayerName = ""
                                addPlayerOpen = true
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_add),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = colors.secondaryText,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Add player",
                            style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                            color = colors.secondaryText,
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickToggleRow(
                iconRes = R.drawable.anvil_ic_moon,
                title = "Sleep when empty",
                description = if (draft.idleSleepMinutes > 0) {
                    "Goes to sleep after ${draft.idleSleepMinutes} min with nobody online"
                } else {
                    "Server stays awake when empty"
                },
                checked = draft.idleSleepMinutes > 0,
                onCheckedChange = { checked ->
                    wizardViewModel.updateDraft { it.copy(idleSleepMinutes = if (checked) 30 else 0) }
                },
            )
            if (draft.idleSleepMinutes > 0) {
                Text(
                    text = "Frees up RAM and saves battery. Your server address keeps working, so players still see the server as online. The first player to join wakes it up, and the server is ready to join about a minute later.",
                    style = AnvilTextStyles.BodySmall.copy(lineHeight = 17.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                )
            }
        }
    }

    if (selectorDialog != null) {
        val dialogKey = selectorDialog
        val dialogTitle: String
        val optionLabels: List<String>
        var currentValue: String
        when (dialogKey) {
            "gamemode" -> {
                dialogTitle = "Gamemode"
                optionLabels = listOf("Survival", "Creative", "Adventure")
                currentValue = gamemodeLabel
            }
            "difficulty" -> {
                dialogTitle = "Difficulty"
                optionLabels = Difficulty.entries.map { it.label }
                currentValue = draft.difficulty.label
            }
            else -> {
                dialogTitle = "World type"
                optionLabels = listOf("Default", "Flat")
                currentValue = if (isFlat) "Flat" else "Default"
            }
        }
        AnvilDialog(
            title = dialogTitle,
            onDismissRequest = { selectorDialog = null },
            confirmLabel = "Close",
            onConfirm = { selectorDialog = null },
        ) {
            Column {
                optionLabels.forEach { label ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                when (dialogKey) {
                                    "gamemode" -> {
                                        val target = when (label) {
                                            "Creative" -> WorldType.CREATIVE
                                            "Adventure" -> WorldType.ADVENTURE
                                            else -> WorldType.SURVIVAL
                                        }
                                        wizardViewModel.updateDraft { it.copy(worldType = target) }
                                    }
                                    "difficulty" -> {
                                        val target = Difficulty.entries.firstOrNull { it.label == label }
                                        if (target != null) {
                                            wizardViewModel.updateDraft { it.copy(difficulty = target) }
                                        }
                                    }
                                    else -> {
                                        if (label == "Flat") {
                                            wizardViewModel.updateDraft { it.copy(worldType = WorldType.FLAT) }
                                        } else {
                                            wizardViewModel.updateDraft {
                                                if (it.worldType == WorldType.FLAT) it.copy(worldType = WorldType.SURVIVAL) else it
                                            }
                                        }
                                    }
                                }
                                selectorDialog = null
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuickSelectionIndicator(selected = label == currentValue)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = label,
                            style = AnvilTextStyles.Body,
                            color = colors.primaryText,
                        )
                    }
                }
            }
        }
    }

    if (addPlayerOpen) {
        AnvilDialog(
            title = "Add player",
            onDismissRequest = {
                addPlayerOpen = false
                newPlayerName = ""
            },
            confirmLabel = "Add",
            confirmEnabled = newPlayerName.isNotBlank(),
            onConfirm = {
                val name = newPlayerName.trim()
                if (name.isNotEmpty()) {
                    if (whitelist.any { it.equals(name, ignoreCase = true) }) {
                        Toast.makeText(context, "$name is already on the whitelist", Toast.LENGTH_SHORT).show()
                    } else {
                        updateWhitelist(whitelist + name)
                    }
                }
                addPlayerOpen = false
                newPlayerName = ""
            },
            dismissLabel = "Cancel",
            onDismiss = {
                addPlayerOpen = false
                newPlayerName = ""
            },
        ) {
            AnvilTextInput(
                value = newPlayerName,
                onValueChange = { newPlayerName = it.take(32) },
                label = "Player name",
                placeholder = "e.g. Steve",
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Page 8 — Add-ons
// ---------------------------------------------------------------------------

@Composable
private fun QuickAddonCard(
    title: String,
    tag: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    supportedText: String? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val colors = AnvilThemeTokens.colors
    AnvilCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.width(8.dp))
                    AnvilChip(text = tag)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = description,
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
            Spacer(Modifier.width(10.dp))
            AnvilSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        }
        if (!enabled && supportedText != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = supportedText,
                style = AnvilTextStyles.BodySmall,
                color = colors.warn,
            )
        }
        content()
    }
}

@Composable
internal fun QuickSetupAddonsPage(
    draft: CreateServerDraft,
    wizardViewModel: CreateServerWizardViewModel,
    editionChoice: String,
    onEditionChoiceChange: (String) -> Unit,
    gamemodeMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val engineId = draft.engine?.id
    val geyserSupported = engineId != null && ServerAddonSupport.geyserPlatform(engineId) != null
    val mapSupported = engineId != null && ServerAddonSupport.mapPlatform(engineId) != null
    val pregenSupported = TemplateRegistry.isJavaEditionEngine(engineId)

    QuickPageScroll(modifier) {
        QuickPageHeader(
            title = "Optional extras",
            subtitle = "Add-ons, installed the first time your server starts.",
        )
        Text(
            text = "Play together",
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(10.dp))
        QuickAddonCard(
            title = "Bedrock support",
            tag = "Geyser",
            description = if (engineId == null) "Select server software first." else "Let Bedrock Edition players join your server",
            checked = geyserSupported && draft.geyserEnabled,
            enabled = geyserSupported,
            onCheckedChange = { checked ->
                if (checked) {
                    wizardViewModel.updateDraft { it.copy(edition = ServerEdition.JAVA, geyserEnabled = true) }
                    onEditionChoiceChange("EVERYONE")
                } else {
                    wizardViewModel.updateDraft { it.copy(geyserEnabled = false) }
                    onEditionChoiceChange("JAVA")
                }
            },
            supportedText = ServerAddonSupport.GEYSER_UNSUPPORTED_MESSAGE,
        ) {
            if (geyserSupported && draft.geyserEnabled) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Bedrock players connect on a different IP than Java",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
                if (engineId == "java_paper") {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "ViaVersion will be added so older Java clients can connect",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Geyser will be installed on the next server start",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.accent,
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            text = "Your world",
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(10.dp))
        QuickAddonCard(
            title = "Live world map",
            tag = "squaremap",
            description = if (engineId == null) "Select server software first." else "View your world in a browser",
            checked = mapSupported && draft.mapEnabled,
            enabled = mapSupported,
            onCheckedChange = { checked ->
                wizardViewModel.updateDraft { it.copy(mapEnabled = checked) }
            },
            supportedText = ServerAddonSupport.MAP_UNSUPPORTED_MESSAGE,
        ) {
            if (mapSupported && draft.mapEnabled) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Renders your world as a live map on a built-in web page. Best on high-end devices. It uses extra storage and CPU.",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        QuickAddonCard(
            title = "Pre-generate world",
            tag = "Chunky",
            description = if (engineId == null) "Select server software first." else "Builds the world in advance so it won't lag when players explore",
            checked = pregenSupported && draft.pregenEnabled,
            enabled = pregenSupported,
            onCheckedChange = { checked ->
                wizardViewModel.updateDraft { it.copy(pregenEnabled = checked) }
            },
            supportedText = "Not available for this loader or version",
        ) {
            if (pregenSupported && draft.pregenEnabled) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Radius: ${draft.pregenRadius} blocks",
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                    color = colors.primaryText,
                )
                Slider(
                    value = ((draft.pregenRadius - 250) / 50f).coerceIn(0f, 25f),
                    onValueChange = { raw ->
                        val step = raw.roundToInt().coerceIn(0, 25)
                        wizardViewModel.updateDraft { it.copy(pregenRadius = 250 + step * 50) }
                    },
                    valueRange = 0f..25f,
                    steps = 24,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent,
                        inactiveTrackColor = colors.border,
                    ),
                )
                Text(
                    text = "${ChunkyPregenSupport.totalChunks(draft.pregenRadius)} chunks",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Runs once before the server opens. Bigger areas take longer and use more storage.",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Page 6 — Connect players
// ---------------------------------------------------------------------------

@Composable
internal fun QuickSetupConnectPage(
    draft: CreateServerDraft,
    wizardViewModel: CreateServerWizardViewModel,
    onUnavailable: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val regions = listOf(
        "Europe" to "Frankfurt, Germany",
        "North America" to "Denver, United States",
        "Asia" to "Singapore",
        "South America" to "São Paulo, Brazil",
    )
    QuickPageScroll(modifier) {
        QuickPageHeader(
            title = "Connect players",
            subtitle = "Choose how players connect to your server.",
        )
        AnvilCard(contentPadding = PaddingValues(16.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_globe),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.accent,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Local network only",
                        style = AnvilTextStyles.CardTitle.copy(fontWeight = FontWeight.Bold),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Public tunnels and internet play are not available in this build. Players on the same Wi-Fi can join your server.",
                        style = AnvilTextStyles.BodySmall.copy(lineHeight = 17.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        val localSelected = draft.networkMode == NetworkMode.LOCAL
        AnvilCard(
            onClick = {
                wizardViewModel.updateDraft { it.copy(networkMode = NetworkMode.LOCAL) }
            },
            borderColor = if (localSelected) colors.accent else colors.border,
            borderWidth = if (localSelected) 2.dp else 1.dp,
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.highlightTint),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_wifi),
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                        tint = colors.accent,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Local network",
                        style = AnvilTextStyles.CardTitle,
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Players on your Wi-Fi only",
                        style = AnvilTextStyles.BodySmall,
                        color = colors.secondaryText,
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (localSelected) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_check_circle),
                        contentDescription = "Selected",
                        modifier = Modifier.size(22.dp),
                        tint = colors.accent,
                    )
                } else {
                    QuickSelectionIndicator(selected = false)
                }
            }
        }
        for ((name, location) in regions) {
            Spacer(Modifier.height(14.dp))
            AnvilCard(
                onClick = { onUnavailable("Regional tunnels are not available in this build") },
                modifier = Modifier.alpha(0.55f),
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = name,
                            style = AnvilTextStyles.CardTitle,
                            color = colors.primaryText,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$location — Unavailable in this build",
                            style = AnvilTextStyles.BodySmall,
                            color = colors.secondaryText,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    QuickSelectionIndicator(selected = false)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Page 7 — Summary
// ---------------------------------------------------------------------------

@Composable
private fun QuickSummaryRow(
    label: String,
    value: String,
    note: String? = null,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
            color = colors.secondaryText,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = value,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (note != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = note,
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                    color = colors.warn,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun QuickSetupSummaryPage(
    draft: CreateServerDraft,
    editionChoice: String,
    gamemodeMode: Boolean,
    gamemodeName: String?,
    onNavigate: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val engineId = draft.engine?.id
    val isJava = TemplateRegistry.isJavaEditionEngine(engineId)
    val crossPlay = editionChoice == "EVERYONE" && draft.geyserEnabled &&
        ServerAddonSupport.geyserPlatform(engineId) != null
    val softwareLabel = when {
        draft.engine == null -> "Not selected"
        engineId == "java_fabric" && draft.optimizedConfig -> "Optimized Fabric"
        else -> draft.engine.name
    }
    val versionLabel = draft.bedrockVersion?.let { "Minecraft $it" } ?: "Not selected"
    val gamemodeLabel = when (draft.worldType) {
        WorldType.CREATIVE -> "Creative"
        WorldType.ADVENTURE -> "Adventure"
        WorldType.FLAT -> "Flat World"
        else -> "Survival"
    }
    val playersLabel = when {
        crossPlay -> "Java + Bedrock"
        isJava -> "Java"
        else -> "Bedrock"
    }
    val motdPreview = buildString {
        append(draft.motdLine1.ifBlank { "Welcome to my server!" })
        if (draft.motdLine2.isNotBlank()) {
            append('\n')
            append(draft.motdLine2)
        }
    }

    QuickPageScroll(modifier) {
        QuickPageHeader(
            title = "All set!",
            subtitle = "Tap a row to change it. You can also change everything later in settings.",
        )
        AnvilCard(
            containerColor = Color(0xFF1C1C1F),
            borderColor = Color(0xFF2E2E33),
            contentPadding = PaddingValues(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF2E2E33)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_lucide_server),
                        contentDescription = null,
                        modifier = Modifier.size(22.dp),
                        tint = Color.White,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = draft.serverName.ifBlank { "Server name" },
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = motdPreview,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = Color(0xFFAAAAAA),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "How friends see it in their server list",
            style = AnvilTextStyles.BodySmall,
            color = colors.secondaryText,
        )
        Spacer(Modifier.height(18.dp))

        AnvilCard(contentPadding = PaddingValues(0.dp)) {
            QuickSummaryRow(
                label = "Name",
                value = draft.serverName.ifBlank { "Not set" },
                onClick = { onNavigate(0) },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickSummaryRow(
                label = "Software",
                value = softwareLabel,
                onClick = { onNavigate(2) },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickSummaryRow(
                label = "Version",
                value = versionLabel,
                onClick = { onNavigate(3) },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickSummaryRow(
                label = "RAM",
                value = formatQuickSetupGb(draft.memoryMb),
                onClick = { onNavigate(4) },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickSummaryRow(
                label = "Gamemode",
                value = gamemodeLabel,
                onClick = { onNavigate(5) },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickSummaryRow(
                label = "Difficulty",
                value = draft.difficulty.label,
                onClick = { onNavigate(5) },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickSummaryRow(
                label = "Players",
                value = playersLabel,
                note = if (crossPlay) "Bedrock players get their own address and port" else null,
                onClick = { onNavigate(6) },
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            QuickSummaryRow(
                label = "Connection",
                value = "Local only",
                onClick = { onNavigate(7) },
            )
        }

        if (gamemodeMode) {
            Spacer(Modifier.height(14.dp))
            AnvilCard(
                containerColor = colors.cardTinted,
                borderColor = colors.border,
                contentPadding = PaddingValues(14.dp),
            ) {
                Text(
                    text = "Gamemode add-on setup",
                    style = AnvilTextStyles.CardTitle,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Paper will be created for ${gamemodeName ?: "your gamemode"}. BentoBox and the gamemode addon JARs are not downloaded automatically in this build; place the BentoBox addon JAR files in the server's plugins/BentoBox/addons folder after setup to finish.",
                    style = AnvilTextStyles.BodySmall.copy(lineHeight = 17.sp),
                    color = colors.secondaryText,
                )
            }
        }
    }
}