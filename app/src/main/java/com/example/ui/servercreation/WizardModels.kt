package com.example.ui.servercreation

import android.net.Uri
import com.example.data.ServerEdition
import com.example.server.template.ServerTemplate

import com.example.server.engine.WorldSeedMode
import java.security.SecureRandom

enum class WizardStep(val title: String) {
    BASICS("Basics"),
    MOTD("MOTD"),
    GAMEMODE("Gamemode"),
    EDITION("Edition"),
    VERSION("Version"),
    ENGINE("Engine"),
    WORLD("World"),
    DATAPACKS("Datapacks"),
    PERFORMANCE("Performance"),
    NETWORK("Network"),
    REVIEW("Review")
}

enum class WorldType(val label: String, val description: String) {
    SURVIVAL("Survival", "Gather resources, build, and survive in a challenging world."),
    CREATIVE("Creative", "Unlimited blocks and flying. Build without limits."),
    ADVENTURE("Adventure", "Explore custom maps and enjoy player-created stories."),
    FLAT("Flat World", "A completely flat world, perfect for building big projects.")
}

enum class Difficulty(val label: String) {
    EASY("Easy"),
    NORMAL("Normal"),
    HARD("Hard")
}

enum class PerformanceProfile(val label: String, val description: String, val tag: String, val ramMb: Int) {
    LOW_RESOURCE("Low Resource", "Best for low-end devices.", "Lower performance", 768),
    BALANCED("Balanced", "Best balance of performance & stability.", "Recommended", 1024),
    PERFORMANCE("Performance", "Higher performance for powerful devices.", "Higher resource use", 2048)
}

enum class NetworkMode(val label: String, val description: String) {
    LOCAL("Local Only", "Only playable on your local network."),
    PUBLIC("Public Access (Coming Soon)", "Open to anyone over the internet."),
    TUNNEL("Tunnel (Preview)", "Secure access through a tunnel connection.")
}

enum class TunnelProvider(val label: String, val description: String) {
    LOCAL_TUNNEL("Local Tunnel (Preview)", "Expose your server via your machine."),
    REGION_TUNNEL("Region Tunnel (Coming Soon)", "Use a nearby relay for better latency."),
    PRIVATE_INVITE("Private Invite (Coming Soon)", "Invite-only access via a secure link.")
}

data class CreateServerDraft(
    val artworkUri: Uri? = null,
    /** Anvil SetupIconStack style: initials, landscape, your_image or preset. */
    val iconStyle: String = com.example.data.ServerIconPresets.STYLE_INITIALS,
    /** Selected preset index when [iconStyle] is "preset"; null otherwise. */
    val iconSeed: Int? = null,
    val serverName: String = "",
    val description: String = "",
    val engine: ServerTemplate? = null,
    val engineVersionId: String? = null,
    val bedrockVersion: String? = null,
    val worldType: WorldType = WorldType.SURVIVAL,
    val difficulty: Difficulty = Difficulty.NORMAL,
    val worldSeedMode: WorldSeedMode = WorldSeedMode.RANDOM,
    val worldSeed: Long = SecureRandom().nextLong(),
    val seedInput: String = "",
    val seed: String = "",
    val worldName: String = "",
    val memoryMb: Int = 1024,
    val maxPlayers: Int = 10,
    val performanceProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val cpuPriorityEnabled: Boolean = true,
    val autoRestartEnabled: Boolean = false,
    val startupOptimizationEnabled: Boolean = true,
    val optimizedConfig: Boolean = false,
    val performanceMode: Boolean = false,
    /** Anvil F27: install the squaremap live world map addon on creation (Java only). */
    val mapEnabled: Boolean = false,
    /** Anvil F28: install the SkinsRestorer / Skin Restorer addon on creation (Java only). */
    val skinsRestorerEnabled: Boolean = false,
    /** Anvil F26: install Geyser/Floodgate Bedrock crossplay on creation (Java only). */
    val geyserEnabled: Boolean = false,
    val networkMode: NetworkMode = NetworkMode.LOCAL,
    val tunnelProvider: TunnelProvider = TunnelProvider.LOCAL_TUNNEL,
    val port: Int = 19132,
    val visibility: String = "Invite Only",
    val minecraftEulaAccepted: Boolean = false,
    val manualEngineInstallAcknowledged: Boolean = false,
    val manualEngineJarUri: Uri? = null,
    val manualEngineSha256: String = "",
    val edition: ServerEdition? = null,
    /**
     * The server MOTD line 1 (displayed in the server list).
     */
    val motdLine1: String = "",
    /**
     * The server MOTD line 2 (displayed below line 1).
     */
    val motdLine2: String = "",
    /**
     * MOTD color code (§-style), e.g. "§a" for green.
     */
    val motdColor: String = "§f",
    /**
     * The selected gamemode type (AcidIsland/OneBlock/SkyBlock/CaveBlock).
     */
    val gamemodeType: String? = null,
    /**
     * Whether the generated first-join welcome datapack is written into the new world on create.
     * Defaults to true: a brand-new server is exactly when a welcome pack is useful, and the user
     * can turn it off on the Datapacks step.
     */
    val installWelcomePack: Boolean = true,
    /** Anvil quick setup: verify players with Mojang (online mode). */
    val onlineMode: Boolean = true,
    /** Anvil quick setup: whitelist allow-list. */
    val whitelistEnabled: Boolean = false,
    val whitelistEntries: String? = null,
    /** Anvil quick setup: Chunky world pre-generation. */
    val pregenEnabled: Boolean = false,
    val pregenRadius: Int = 500,
    /** Anvil quick setup: idle sleep timeout in minutes (0 disables). */
    val idleSleepMinutes: Int = 30,
    /** Anvil MOTD builder raw serialized MOTD (color/style codes). Preferred over legacy lines. */
    val motdRaw: String? = null,
)
