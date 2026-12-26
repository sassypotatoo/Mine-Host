package com.example.server.engine

enum class WorldSeedMode {
    RANDOM,
    CUSTOM
}

data class EngineServerConfig(
    val port: Int = 19132,
    val onlineMode: Boolean = true,
    val levelName: String = "world",
    val worldSeed: Long,
    val worldSeedKnown: Boolean,
    val gameMode: String = "0",
    val difficulty: String = "1",
    val levelType: String = "DEFAULT",
    val maxPlayers: Int = 10,
    val motd: String = "A MineHost Java Server",
    val worldAdapterEnabled: Boolean = true,
    // B4: launch-time profile overrides (Anvil ServerData parity)
    val viewDistance: Int? = null,
    val simulationDistance: Int? = null,
    val hardcore: Boolean = false,
    val whitelistEnabled: Boolean = false,
    val javaStartFlags: String? = null,
    val javaProgramArgs: String? = null,
    val customJarPath: String? = null,
    val jreVersion: String? = null,
    // F73: inspect Geyser JAR and pass NetherNet/libdatachannel JVM properties at launch.
    val geyserEnabled: Boolean = false,
)
