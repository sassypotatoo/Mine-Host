package com.example.data

import java.util.UUID
import org.json.JSONObject
import com.example.server.engine.WorldSeedMode
import com.example.server.version.ResolvedEngineVersion

enum class ServerEdition {
    BEDROCK,
    JAVA
}

enum class ServerNetworkType {
    BEDROCK_RAKNET_UDP,
    JAVA_TCP
}

fun ServerNetworkType.portTransport(): PortTransport = when (this) {
    ServerNetworkType.BEDROCK_RAKNET_UDP -> PortTransport.UDP
    ServerNetworkType.JAVA_TCP -> PortTransport.TCP
}

enum class PortTransport {
    UDP,
    TCP
}

data class ServerProfile(
    val id: String,
    val name: String,
    val engineId: String,
    val engineVersionId: String,
    val bedrockVersion: String,
    val serverDirectory: String,
    val levelName: String,
    val worldSeed: Long,
    val worldSeedMode: WorldSeedMode,
    val worldSeedKnown: Boolean,
    val gameMode: String = "0",
    val difficulty: String = "1",
    val levelType: String = "DEFAULT",
    val iconPath: String? = null,
    val port: Int = 19132,
    val memoryMb: Int = 1024,
    val maxPlayers: Int = 20,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val onlineMode: Boolean = true,
    val autoRestart: Boolean = true,
    val autoBackup: Boolean = false,
    val lastStartedSessionId: String? = null,
    val lastStartedAt: Long? = null,
    val edition: ServerEdition = ServerEdition.BEDROCK,
    val networkType: ServerNetworkType = ServerNetworkType.BEDROCK_RAKNET_UDP,
    val minecraftVersion: String? = null,
    val resolvedIdentity: ResolvedEngineVersion? = null,
    val minecraftEulaAccepted: Boolean = false,
    val worldAdapterEnabled: Boolean = true,
    val motd: String? = null,
    val iconStyle: String? = null,
    val backupSchedule: SchedulePolicy = SchedulePolicy.DEFAULT,
    val viewDistance: Int? = null,
    val simulationDistance: Int? = null,
    val hardcore: Boolean = false,
    val whitelistEnabled: Boolean = false,
    val whitelistEntries: String? = null,
    val scheduledTasks: String? = null,
    val javaStartFlags: String? = null,
    val javaProgramArgs: String? = null,
    val customJarPath: String? = null,
    val gameRules: String? = null,
    val jreVersion: String? = null,
    // B5 service-backed fields (ported from Anvil ServerData)
    val geyserEnabled: Boolean? = false,
    val mapEnabled: Boolean? = false,
    val skinsRestorerEnabled: Boolean? = false,
    val optimizedConfig: Boolean? = false,
    val performanceMode: Boolean? = false,
    val pregenEnabled: Boolean? = false,
    val pregenRadius: Int? = null,
    val idleSleepMinutes: Int? = 0,
    val sleepMotd: String? = null,
    val sleepKickMessage: String? = null,
    val armMrpJarPath: String? = null,
    val gamemodeType: String? = null,
    val iconSeed: Int? = null,
    // B6 backend-adapted fields (ported from Anvil ServerData)
    val backupUid: String? = null,
    val joinNotifications: Boolean? = null,
    val joinRequests: Boolean? = null,
    val autoBackupOnStop: Boolean? = false,
    val autoBackupKeep: Int? = null,
    val libraryKey: String? = null,
) {
    fun toJson(): String {
        val obj = JSONObject().apply {
            put("id", id)
            put("name", name)
            put("engineId", engineId)
            put("engineVersionId", engineVersionId)
            put("bedrockVersion", bedrockVersion)
            put("serverDirectory", serverDirectory)
            put("levelName", levelName)
            put("worldSeed", worldSeed)
            put("worldSeedMode", worldSeedMode.name)
            put("worldSeedKnown", worldSeedKnown)
            put("gameMode", gameMode)
            put("difficulty", difficulty)
            put("levelType", levelType)
            put("iconPath", iconPath)
            put("port", port)
            put("memoryMb", memoryMb)
            put("maxPlayers", maxPlayers)
            put("createdAt", createdAt)
            put("updatedAt", updatedAt)
            put("isFavorite", isFavorite)
            put("onlineMode", onlineMode)
            put("autoRestart", autoRestart)
            put("autoBackup", autoBackup)
            put("lastStartedSessionId", lastStartedSessionId)
            put("lastStartedAt", lastStartedAt ?: -1L)
            put("edition", edition.name)
            put("networkType", networkType.name)
            put("minecraftVersion", minecraftVersion)
            put("minecraftEulaAccepted", minecraftEulaAccepted)
            put("worldAdapterEnabled", worldAdapterEnabled)
            put("motd", motd)
            put("iconStyle", iconStyle)
            put("backupSchedule", backupSchedule.toJson())
            put("viewDistance", viewDistance)
            put("simulationDistance", simulationDistance)
            put("hardcore", hardcore)
            put("whitelistEnabled", whitelistEnabled)
            put("whitelistEntries", whitelistEntries)
            put("scheduledTasks", scheduledTasks)
            put("javaStartFlags", javaStartFlags)
            put("javaProgramArgs", javaProgramArgs)
            put("customJarPath", customJarPath)
            put("gameRules", gameRules)
            put("jreVersion", jreVersion)
            // B5 service-backed fields
            put("geyserEnabled", geyserEnabled)
            put("mapEnabled", mapEnabled)
            put("skinsRestorerEnabled", skinsRestorerEnabled)
            put("optimizedConfig", optimizedConfig)
            put("performanceMode", performanceMode)
            put("pregenEnabled", pregenEnabled)
            put("pregenRadius", pregenRadius)
            put("idleSleepMinutes", idleSleepMinutes)
            put("sleepMotd", sleepMotd)
            put("sleepKickMessage", sleepKickMessage)
            put("armMrpJarPath", armMrpJarPath)
            put("gamemodeType", gamemodeType)
            put("iconSeed", iconSeed)
            // B6 backend-adapted fields
            put("backupUid", backupUid)
            put("joinNotifications", joinNotifications)
            put("joinRequests", joinRequests)
            put("autoBackupOnStop", autoBackupOnStop)
            put("autoBackupKeep", autoBackupKeep)
            put("libraryKey", libraryKey)
            resolvedIdentity?.let { identity ->
                put("resolvedIdentity", JSONObject().apply {
                    put("resolvedBuildNumber", identity.resolvedBuildNumber)
                    put("sourceRepository", identity.sourceRepository)
                    put("generatorId", identity.generatorId)
                    put("generatorRevision", identity.generatorRevision)
                    put("resolvedAt", identity.resolvedAt)
                })
            }
        }
        return obj.toString(2)
    }

    companion object {
        const val MIN_MEMORY_MB = 384
        const val MAX_MEMORY_MB = 4096

        fun createDraft(
            name: String,
            engineId: String,
            engineVersionId: String,
            bedrockVersion: String,
            serverDirectory: String,
            worldSeed: Long,
            worldSeedMode: WorldSeedMode,
            worldSeedKnown: Boolean,
            levelName: String = "world",
            gameMode: String = "0",
            difficulty: String = "1",
            levelType: String = "DEFAULT",
            port: Int = 19132,
            memoryMb: Int = 600,
            maxPlayers: Int = 10,
            iconPath: String? = null,
            onlineMode: Boolean = true,
            autoRestart: Boolean = true,
            autoBackup: Boolean = false,
            edition: ServerEdition = ServerEdition.BEDROCK,
            networkType: ServerNetworkType = ServerNetworkType.BEDROCK_RAKNET_UDP,
            minecraftVersion: String? = null,
            minecraftEulaAccepted: Boolean = false,
            worldAdapterEnabled: Boolean = true,
            motd: String? = null,
            iconStyle: String? = null,
            iconSeed: Int? = null,
            backupSchedule: SchedulePolicy = SchedulePolicy.DEFAULT,
        ): ServerProfile {
            val now = System.currentTimeMillis()
            return ServerProfile(
                id = UUID.randomUUID().toString(),
                name = name,
                engineId = engineId,
                engineVersionId = engineVersionId,
                bedrockVersion = bedrockVersion,
                serverDirectory = serverDirectory,
                levelName = levelName,
                worldSeed = worldSeed,
                worldSeedMode = worldSeedMode,
                worldSeedKnown = worldSeedKnown,
                gameMode = gameMode,
                difficulty = difficulty,
                levelType = levelType,
                iconPath = iconPath,
                port = port,
                memoryMb = memoryMb.coerceIn(MIN_MEMORY_MB, MAX_MEMORY_MB),
                maxPlayers = maxPlayers,
                createdAt = now,
                updatedAt = now,
                onlineMode = onlineMode,
                autoRestart = autoRestart,
                autoBackup = autoBackup,
                edition = edition,
                networkType = networkType,
                minecraftVersion = minecraftVersion,
                minecraftEulaAccepted = minecraftEulaAccepted,
                worldAdapterEnabled = worldAdapterEnabled,
                motd = motd,
                iconStyle = iconStyle,
                iconSeed = iconSeed,
                backupSchedule = backupSchedule,
            )
        }
    }
}

data class ServerProfileChanges(
    val name: String? = null,
    val engineId: String? = null,
    val engineVersionId: String? = null,
    val bedrockVersion: String? = null,
    val levelName: String? = null,
    val worldSeed: Long? = null,
    val worldSeedMode: WorldSeedMode? = null,
    val worldSeedKnown: Boolean? = null,
    val gameMode: String? = null,
    val difficulty: String? = null,
    val levelType: String? = null,
    val iconPath: String? = null,
    val port: Int? = null,
    val memoryMb: Int? = null,
    val maxPlayers: Int? = null,
    val isFavorite: Boolean? = null,
    val onlineMode: Boolean? = null,
    val autoRestart: Boolean? = null,
    val autoBackup: Boolean? = null,
    val lastStartedSessionId: String? = null,
    val lastStartedAt: Long? = null,
    val edition: ServerEdition? = null,
    val networkType: ServerNetworkType? = null,
    val minecraftVersion: String? = null,
    val resolvedIdentity: ResolvedEngineVersion? = null,
    val minecraftEulaAccepted: Boolean? = null,
    val worldAdapterEnabled: Boolean? = null,
    val motd: String? = null,
    val iconStyle: String? = null,
    val backupSchedule: SchedulePolicy? = null,
    val viewDistance: Int? = null,
    val simulationDistance: Int? = null,
    val hardcore: Boolean? = null,
    val whitelistEnabled: Boolean? = null,
    val whitelistEntries: String? = null,
    val scheduledTasks: String? = null,
    /** Explicitly persists an empty task list (empty JSON serializes to null). */
    val clearScheduledTasks: Boolean = false,
    val javaStartFlags: String? = null,
    val javaProgramArgs: String? = null,
    val customJarPath: String? = null,
    val gameRules: String? = null,
    val jreVersion: String? = null,
    // B5 service-backed fields
    val geyserEnabled: Boolean? = null,
    val mapEnabled: Boolean? = null,
    val skinsRestorerEnabled: Boolean? = null,
    val optimizedConfig: Boolean? = null,
    val performanceMode: Boolean? = null,
    val pregenEnabled: Boolean? = null,
    val pregenRadius: Int? = null,
    val idleSleepMinutes: Int? = null,
    val sleepMotd: String? = null,
    val sleepKickMessage: String? = null,
    val armMrpJarPath: String? = null,
    val gamemodeType: String? = null,
    val iconSeed: Int? = null,
    // B6 backend-adapted fields
    val backupUid: String? = null,
    val joinNotifications: Boolean? = null,
    val joinRequests: Boolean? = null,
    val autoBackupOnStop: Boolean? = null,
    val autoBackupKeep: Int? = null,
    val libraryKey: String? = null,
)
