package com.example.server.addons

import java.io.File

/**
 * Conservative Geyser/Floodgate config handling adapted from Anvil:
 *  - `I1/e`: candidate Geyser config paths are `plugins/Geyser-Spigot/config.yml`,
 *    `config/Geyser-Fabric/config.yml`, `config/Geyser-NeoForge/config.yml`, in that order.
 *  - `Q1/z`: once a Geyser config exists, Floodgate auth sets `auth-type: floodgate` and
 *    disables `enforce-secure-profile` in `server.properties`.
 *
 * MineHost intentionally does not implement Anvil's YAML damage repair or NetherNet
 * trusted-proxy sections because production MineHost does not run NetherNet HTTP transport.
 */
object GeyserConfigSupport {
    val CONFIG_PATHS = listOf(
        "plugins/Geyser-Spigot/config.yml",
        "config/Geyser-Fabric/config.yml",
        "config/Geyser-NeoForge/config.yml",
    )

    data class ConfigResult(
        val configFound: Boolean,
        val configChanged: Boolean,
        val serverPropertiesChanged: Boolean,
        val warning: String? = null,
    )

    fun findConfig(serverRoot: File): File? =
        CONFIG_PATHS
            .map { File(serverRoot, it) }
            .firstOrNull { it.isFile }

    fun configureFloodgateAuth(serverRoot: File): ConfigResult {
        val config = findConfig(serverRoot) ?: return ConfigResult(
            configFound = false,
            configChanged = false,
            serverPropertiesChanged = false,
        )
        return try {
            val original = config.readText()
            val updated = ensureFloodgateAuthType(original)
            val configChanged = updated != original
            if (configChanged) config.writeText(updated)
            val propertiesChanged = ensureSecureProfileDisabled(File(serverRoot, "server.properties"))
            ConfigResult(
                configFound = true,
                configChanged = configChanged,
                serverPropertiesChanged = propertiesChanged,
            )
        } catch (error: Exception) {
            ConfigResult(
                configFound = true,
                configChanged = false,
                serverPropertiesChanged = false,
                warning = "failed to configure Geyser Floodgate auth: ${error.message ?: "I/O error"}",
            )
        }
    }

    /**
     * Replaces a top-level `auth-type:` value, or inserts the key if a generated config
     * does not contain one yet. Indented keys and comments are left untouched.
     */
    internal fun ensureFloodgateAuthType(text: String): String {
        val lines = text.split("\n").toMutableList()
        var replaced = false
        for (index in lines.indices) {
            val line = lines[index]
            if (line.trimEnd('\r').startsWith("auth-type:")) {
                val suffix = if (line.endsWith("\r")) "\r" else ""
                lines[index] = "auth-type: floodgate$suffix"
                replaced = true
                break
            }
        }
        if (!replaced) {
            // Keep leading YAML markers/comments in place and insert before the first key.
            var insertAt = 0
            while (insertAt < lines.size) {
                val trimmed = lines[insertAt].trim()
                if (trimmed.startsWith("#") || trimmed == "---") insertAt++ else break
            }
            lines.add(insertAt, "auth-type: floodgate")
        }
        return lines.joinToString("\n")
    }

    /**
     * Ensures `server.properties` explicitly disables secure profiles for Floodgate
     * clients. Updates an existing key in place or appends it while preserving line
     * endings and other properties.
     */
    internal fun ensureSecureProfileDisabled(file: File): Boolean {
        if (!file.isFile) {
            file.parentFile?.mkdirs()
            file.writeText("enforce-secure-profile=false\n")
            return true
        }
        val original = file.readText()
        if (original.isEmpty()) {
            file.writeText("enforce-secure-profile=false\n")
            return true
        }
        val rawLines = original.split("\n")
        val hasTrailingNewline = original.endsWith("\n")
        val lines = rawLines.toMutableList()
        var found = false
        for (index in lines.indices) {
            val line = lines[index]
            val normalized = line.trimEnd('\r')
            if (normalized.startsWith("enforce-secure-profile=")) {
                val suffix = if (line.endsWith("\r")) "\r" else ""
                lines[index] = "enforce-secure-profile=false$suffix"
                found = true
            }
        }
        if (!found) {
            val property = "enforce-secure-profile=false"
            if (hasTrailingNewline) {
                lines.add(lines.lastIndex, property)
            } else {
                lines.add(property)
            }
        }
        val updated = lines.joinToString("\n")
        if (updated == original) return false
        file.writeText(updated)
        return true
    }
}
