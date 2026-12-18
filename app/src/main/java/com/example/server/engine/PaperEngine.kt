package com.example.server.engine

import android.content.Context
import com.example.javaedition.PaperResolver
import com.example.server.ServerStatus
import com.example.server.version.EngineVersion
import java.io.File

class PaperEngine(
    context: Context,
    serverDir: File,
    engineVersion: EngineVersion,
    val minecraftVersion: String,
    port: Int = 25565,
    profileId: String,
    runtimeSessionId: String,
    serverConfig: EngineServerConfig,
    minecraftEulaAccepted: Boolean = false,
    onLog: (String) -> Unit,
    onStatusChange: (ServerStatus) -> Unit
) : JavaEditionEngineBase(
    context = context,
    serverDir = serverDir,
    engineVersion = engineVersion,
    port = port,
    profileId = profileId,
    runtimeSessionId = runtimeSessionId,
    initialConfig = serverConfig,
    initialEulaAccepted = minecraftEulaAccepted,
    onLog = onLog,
    onStatusChange = onStatusChange
) {

    override fun getEngineId(): String = "java_paper"

    override fun getRequiredJavaMajor(): Int {
        // B4b: respect the profile's jreVersion override when present.
        val override = serverConfig.jreVersion?.trim()
        if (!override.isNullOrBlank()) {
            val major = override.toIntOrNull()
                ?: override.removePrefix("jre").toIntOrNull()
                ?: override.removePrefix("java").toIntOrNull()
            if (major != null && major in com.example.server.JavaRuntimeManager.SUPPORTED_RUNTIME_MAJORS) {
                return major
            }
        }
        return PaperResolver.determineRequiredJavaMajor(minecraftVersion)
    }

    override suspend fun onPreflightCheck() {
        super.onPreflightCheck()
    }

    override fun onGetSelectedVersion(): String = minecraftVersion
}
