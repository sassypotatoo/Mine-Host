package com.example.server.engine

import android.content.Context
import android.util.Log
import com.example.javaedition.JavaServerPropertiesAdapter
import com.example.javaedition.JavaStatusPingProbe
import com.example.javaedition.JavaStatusResult
import com.example.server.ServerStatus
import com.example.server.addons.AddonFileSupport
import com.example.server.health.HealthEvent
import com.example.server.nethernet.NetherNetSupport
import com.example.server.version.EngineVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.Properties
import com.example.server.JavaRuntimeManager

abstract class JavaEditionEngineBase(
    context: Context,
    serverDir: File,
    engineVersion: EngineVersion,
    port: Int,
    profileId: String,
    runtimeSessionId: String,
    val initialConfig: EngineServerConfig,
    val initialEulaAccepted: Boolean = false,
    onLog: (String) -> Unit,
    onStatusChange: (ServerStatus) -> Unit
) : JvmServerEngineBase(
    context = context,
    serverDir = serverDir,
    engineVersion = engineVersion,
    port = port,
    profileId = profileId,
    runtimeSessionId = runtimeSessionId,
    onLog = onLog,
    onStatusChange = onStatusChange
) {

    @Volatile var minecraftEulaAccepted: Boolean = initialEulaAccepted
    @Volatile var serverConfig: EngineServerConfig = initialConfig

    init {
        this.onlineModeEnabled = initialConfig.onlineMode
    }

    @Volatile protected var lastJavaPingResult: JavaStatusResult? = null

    override fun setOnlineMode(online: Boolean) {
        super.setOnlineMode(online)
        serverConfig = serverConfig.copy(onlineMode = online)
    }

    override suspend fun onPreflightCheck() {
        super.onPreflightCheck()

        if (!minecraftEulaAccepted) {
            onLog("[EULA] FATAL: Minecraft EULA has not been accepted for profile $profileId.")
            throw IllegalStateException("[EULA] Minecraft EULA acceptance required before starting Java Edition server.")
        }

        val eulaFile = File(serverDir, "eula.txt")
        var fileEulaAccepted = false

        if (eulaFile.isFile && eulaFile.length() > 0L) {
            runCatching {
                val props = Properties()
                FileInputStream(eulaFile).use { props.load(it) }
                fileEulaAccepted = props.getProperty("eula", "false").trim().lowercase() == "true"
            }
        }

        // Ensure eula.txt is committed with eula=true
        if (!fileEulaAccepted) {
            onLog("[EULA] Writing eula.txt with eula=true...")
            runCatching {
                FileOutputStream(eulaFile).use { out ->
                    out.write("#By changing the setting below to TRUE you are indicating your agreement to our EULA (https://aka.ms/MinecraftEULA).\n".toByteArray())
                    out.write("eula=true\n".toByteArray())
                }
            }.onFailure { err ->
                throw IOException("Failed to write eula.txt: ${err.message}", err)
            }
        }
        onLog("[EULA] Minecraft EULA accepted and verified.")
    }

    override suspend fun onApplyEngineConfig() {
        onLog("[Config] Writing Java server.properties (TCP port $port)...")
        JavaServerPropertiesAdapter.applyProperties(
            serverDir = serverDir,
            port = port,
            onlineMode = onlineModeEnabled,
            levelName = serverConfig.levelName,
            gameMode = serverConfig.gameMode,
            difficulty = serverConfig.difficulty,
            maxPlayers = serverConfig.maxPlayers,
            motd = serverConfig.motd,
            viewDistance = serverConfig.viewDistance,
            simulationDistance = serverConfig.simulationDistance,
            hardcore = serverConfig.hardcore,
            whitelistEnabled = serverConfig.whitelistEnabled
        )
        onLog("[Config] Java server.properties committed successfully.")
    }

    override fun onProcessStartedHook(session: ServerProcessSession) {
        super.onProcessStartedHook(session)
        startJavaStatusProbeLoop(session)
    }

    // ── B4b: Launch-time profile overrides (Anvil ServerData parity) ──────

    /**
     * Anvil: `jreVersion` selects the Java runtime. MineHost supports {17, 21, 25}.
     * Falls back to the engine version's runtimeJavaVersion if the override is
     * absent or unrecognised — runtime integrity verification still applies.
     */
    override fun getRequiredJavaMajor(): Int {
        val override = serverConfig.jreVersion?.trim()
        if (!override.isNullOrBlank()) {
            val major = override.toIntOrNull()
                ?: override.removePrefix("jre").toIntOrNull()
                ?: override.removePrefix("java").toIntOrNull()
            if (major != null && major in SUPPORTED_JRE_MAJORS) {
                return major
            }
            onLog("[Runtime] Ignoring unsupported jreVersion override '$override'; using engine default.")
        }
        return super.getRequiredJavaMajor()
    }

    /**
     * Anvil: `javaStartFlags` are user-supplied JVM flags tokenised on whitespace.
     * They are appended after the built-in G1/Aikar-style preset (deduped by the
     * JVM itself — last flag wins for conflicting options).
     */
    override fun additionalJvmArguments(): List<String> {
        val arguments = mutableListOf<String>()
        val flags = serverConfig.javaStartFlags?.trim().orEmpty()
        if (flags.isNotEmpty()) {
            val parsed = flags.split(WHITESPACE_REGEX).filter { it.isNotBlank() }
            arguments += parsed
            if (parsed.isNotEmpty()) {
                onLog("[Launch] Applying ${parsed.size} user JVM flag(s) from javaStartFlags.")
            }
        }
        if (serverConfig.geyserEnabled) {
            arguments += resolveNetherNetArguments()
        }
        return arguments
    }

    /**
     * F73: match the Geyser plugin/mod JAR's bundled `tel.schich.libdatachannel` classes
     * against the shipped native interface manifests and pass the selected library path +
     * Geyser transport system properties to the Java server JVM.
     */
    private fun resolveNetherNetArguments(): List<String> {
        val nonePath = File(context.filesDir, "natives/none").absolutePath
        return try {
            val geyserJar = AddonFileSupport.geyserStackJars(serverDir)
                .filter { it.name.contains("geyser", ignoreCase = true) }
                .sortedBy { it.name }
                .firstOrNull()
            val customJar = serverConfig.customJarPath?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { path ->
                    val file = File(path)
                    if (file.isAbsolute) file else File(serverDir, path)
                }
                ?.takeIf { it.isFile && it.length() > 0L }
            val candidate = geyserJar ?: customJar
            val resolution = NetherNetSupport.resolve(context, candidate)
            resolution.warning?.let { onLog("[NetherNet] $it; using RakNet transport.") }
            if (resolution.transport == NetherNetSupport.Transport.NETHERNET) {
                onLog("[NetherNet] libdatachannel interface ${resolution.compatibleIface} selected for ${candidate?.name}")
            }
            NetherNetSupport.buildJvmArguments(
                resolution = resolution,
                nonePath = nonePath,
                geyserUdpPort = 19132,
            )
        } catch (error: Exception) {
            onLog("[NetherNet] Resolution failed (${error.message}); using RakNet transport.")
            NetherNetSupport.buildJvmArguments(
                resolution = NetherNetSupport.Resolution(
                    transport = NetherNetSupport.Transport.RAKNET,
                    compatibleIface = null,
                    libraryPath = null,
                    warning = error.message,
                ),
                nonePath = nonePath,
                geyserUdpPort = 19132,
            )
        }
    }

    /**
     * Anvil: `javaProgramArgs` are appended after `-jar <jar>` as program arguments.
     * Tokenised on whitespace (same as javaStartFlags).
     */
    override fun additionalApplicationArguments(): List<String> {
        val args = serverConfig.javaProgramArgs?.trim() ?: return emptyList()
        if (args.isEmpty()) return emptyList()
        return args.split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }
            .also {
                if (it.isNotEmpty()) {
                    onLog("[Launch] Applying ${it.size} program argument(s) from javaProgramArgs.")
                }
            }
    }

    /**
     * Anvil: `customJarPath` overrides the engine JAR used at launch.
     * The path may be absolute or relative to the server directory.
     * Falls back to the provisioned engine JAR if the custom path is absent
     * or does not exist.
     */
    override suspend fun onPrepareWorldAndLaunchJar(serverJar: File): File {
        val customPath = serverConfig.customJarPath?.trim()
        if (!customPath.isNullOrBlank()) {
            val customFile = File(customPath).let {
                if (it.isAbsolute) it else File(serverDir, customPath)
            }.canonicalFile
            if (customFile.isFile && customFile.length() > 0L) {
                onLog("[Launch] Using custom JAR: ${customFile.absolutePath}")
                return customFile
            }
            onLog("[Launch] customJarPath '$customPath' not found or empty; using provisioned engine JAR.")
        }
        return super.onPrepareWorldAndLaunchJar(serverJar)
    }

    protected open fun startJavaStatusProbeLoop(session: ServerProcessSession) {
        session.probeJob?.cancel()
        session.probeJob = scope.launch(Dispatchers.IO) {
            onLog("[Readiness] Starting TCP & Java status ping probe for port $port...")
            var lastPingSuccessTime = 0L

            while (isActive && isCurrentProcessSession(session) && session.process?.isAlive == true) {
                if (session.onlineModeConfirmed) {
                    // Once online, perform periodic background ping refresh every 5s
                    delay(5000)
                } else {
                    delay(1000)
                }

                if (!isCurrentProcessSession(session) || session.process?.isAlive != true) break

                // Probe 1: Direct TCP Socket connection test
                val tcpSuccess = testTcpConnect("127.0.0.1", port, 1000)
                if (tcpSuccess) {
                    session.boundPort = port
                }

                // Probe 2: Java Server List Ping
                val pingRes = JavaStatusPingProbe.ping("127.0.0.1", port, 1500)
                if (pingRes.isSuccess) {
                    val status = pingRes.getOrNull()
                    if (status != null) {
                        lastJavaPingResult = status
                        session.networkReady = true
                        lastPingSuccessTime = System.currentTimeMillis()

                        if (!session.onlineModeConfirmed) {
                            onLog("[Readiness] Received valid Java Status Ping response from server!")
                            maybeMarkJavaOnline(session)
                        }
                    }
                }
            }
        }
    }

    private fun testTcpConnect(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }

    override fun onHealthEvent(event: HealthEvent, line: String, session: ServerProcessSession) {
        if (!isCurrentProcessSession(session)) return

        when (event) {
            HealthEvent.ENGINE_READY -> {
                onLog("[Readiness] Engine 'Done' log pattern observed.")
                session.engineReady = true
                maybeMarkJavaOnline(session)
            }
            HealthEvent.SERVER_STOPPING -> {
                session.onlineModeConfirmed = false
                if (getStatus() != ServerStatus.FAILED && getStatus() != ServerStatus.CRASHED) {
                    healthMonitor.setStatus(ServerStatus.STOPPING)
                }
                onLog("[Runtime] Java server process is stopping.")
            }
            else -> super.onHealthEvent(event, line, session)
        }
    }

    protected open fun maybeMarkJavaOnline(session: ServerProcessSession) {
        if (!isCurrentProcessSession(session)) return
        if (session.process?.isAlive != true) return
        if (session.terminationCause != TerminationCause.NONE) return
        if (!minecraftEulaAccepted) return
        if (!session.engineReady) {
            onLog("[Readiness] TCP/Status probe ready; waiting for engine 'Done' log...")
            return
        }
        if (!session.networkReady) {
            onLog("[Readiness] Engine 'Done' log received; waiting for TCP Status Ping probe...")
            return
        }
        if (session.onlineModeConfirmed) return

        session.onlineModeConfirmed = true
        session.reachedOnlineAtMillis = System.currentTimeMillis()
        onLog("[Readiness] Java server profile $profileId is now ONLINE on TCP port $port!")
        healthMonitor.setStatus(ServerStatus.ONLINE)
    }

    override fun getNetworkSnapshot(): ServerNetworkSnapshot? {
        val ping = lastJavaPingResult ?: return null
        return JavaNetworkSnapshot(
            port = port,
            versionName = ping.versionName,
            protocol = ping.protocol,
            description = ping.description,
            onlinePlayers = ping.onlinePlayers,
            maxPlayers = ping.maxPlayers
        )
    }

    companion object {
        /** Matches [JavaRuntimeManager.SUPPORTED_RUNTIME_MAJORS]. */
        protected val SUPPORTED_JRE_MAJORS = JavaRuntimeManager.SUPPORTED_RUNTIME_MAJORS
        private val WHITESPACE_REGEX = Regex("\\s+")
    }
}
