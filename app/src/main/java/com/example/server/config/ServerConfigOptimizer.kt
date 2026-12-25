package com.example.server.config

import java.io.File

/**
 * Faithful port of Anvil's optimized-config tunables (F29, `Y1/y1`).
 *
 * Applying with [enabled] = true writes tuned values into `server.properties`,
 * and — only when [software] is exactly `"Paper"` — updates or creates
 * `spigot.yml` and `config/paper-world-defaults.yml`.
 *
 * Applying with [enabled] = false reverts only tunables marked revertable back
 * to their defaults; it never creates missing files.
 */
data class ConfigTunable(
    val path: List<String>,
    val optimized: String,
    val defaultValue: String,
    val revertable: Boolean,
)

object ServerConfigOptimizer {

    internal val serverPropertiesTunables = listOf(
        ConfigTunable(listOf("sync-chunk-writes"), "false", "true", true),
        ConfigTunable(listOf("max-chained-neighbor-updates"), "10000", "1000000", true),
    )

    internal val spigotTunables = listOf(
        ConfigTunable(listOf("world-settings", "default", "entity-activation-range", "animals"), "16", "32", true),
        ConfigTunable(listOf("world-settings", "default", "entity-activation-range", "monsters"), "24", "32", true),
        ConfigTunable(listOf("world-settings", "default", "entity-activation-range", "raiders"), "48", "64", true),
        ConfigTunable(listOf("world-settings", "default", "entity-activation-range", "misc"), "8", "16", true),
        ConfigTunable(listOf("world-settings", "default", "entity-activation-range", "water"), "8", "16", true),
        ConfigTunable(listOf("world-settings", "default", "entity-activation-range", "villagers"), "16", "32", true),
        ConfigTunable(listOf("world-settings", "default", "entity-activation-range", "flying-monsters"), "48", "32", true),
        ConfigTunable(listOf("world-settings", "default", "merge-radius", "item"), "3.5", "2.5", true),
        ConfigTunable(listOf("world-settings", "default", "merge-radius", "exp"), "4.0", "3.0", true),
        ConfigTunable(listOf("world-settings", "default", "mob-spawn-range"), "4", "8", true),
        ConfigTunable(
            listOf("world-settings", "default", "entity-activation-range", "tick-inactive-villagers"),
            "false",
            "true",
            true,
        ),
        ConfigTunable(listOf("world-settings", "default", "ticks-per", "hopper-check"), "8", "1", true),
    )

    internal val paperTunables = listOf(
        ConfigTunable(listOf("chunks", "max-auto-save-chunks-per-tick"), "8", "24", true),
        ConfigTunable(listOf("chunks", "prevent-moving-into-unloaded-chunks"), "true", "false", true),
        ConfigTunable(listOf("collisions", "max-entity-collisions"), "2", "8", true),
        ConfigTunable(listOf("environment", "optimize-explosions"), "true", "false", true),
        ConfigTunable(listOf("misc", "update-pathfinding-on-block-update"), "false", "true", true),
        ConfigTunable(listOf("misc", "redstone-implementation"), "ALTERNATE_CURRENT", "VANILLA", false),
        ConfigTunable(listOf("tick-rates", "grass-spread"), "4", "1", true),
        ConfigTunable(listOf("tick-rates", "mob-spawner"), "2", "1", true),
    )

    /** Anvil's optimizer distinguishes Paper by exact software name; other Java engines skip YAML. */
    fun softwareLabelForEngine(engineId: String): String? = when (engineId) {
        "java_paper" -> "Paper"
        "java_vanilla" -> "Vanilla"
        "java_fabric" -> "Fabric"
        else -> null
    }

    fun apply(serverDir: File, software: String, enabled: Boolean) {
        try {
            val file = File(serverDir, "server.properties")
            if (enabled || file.exists()) {
                val active = serverPropertiesTunables.filter { enabled || it.revertable }
                val updates = LinkedHashMap<String, String>()
                for (tunable in active) {
                    updates[tunable.path.last()] = if (enabled) tunable.optimized else tunable.defaultValue
                }
                updatePropertiesFile(file, updates)
            }
        } catch (_: Exception) {
            // Anvil ignores properties failures and still processes Paper YAML.
        }

        if (software != "Paper") return

        try {
            applyYamlFile(File(serverDir, "spigot.yml"), spigotTunables, enabled)
        } catch (_: Exception) {
        }
        try {
            applyYamlFile(File(serverDir, "config/paper-world-defaults.yml"), paperTunables, enabled)
        } catch (_: Exception) {
        }
    }

    /** Anvil `y1.a`: update an existing YAML file or create it when enabling. */
    internal fun applyYamlFile(file: File, tunables: List<ConfigTunable>, enabled: Boolean) {
        val active = tunables.filter { enabled || it.revertable }
        if (file.exists()) {
            val lines = file.readLines()
            val updates = LinkedHashMap<List<String>, String>()
            for (tunable in active) {
                updates[tunable.path] = if (enabled) tunable.optimized else tunable.defaultValue
            }
            val updated = updateYamlLines(lines, updates)
            file.writeText(updated.joinToString("\n"))
            return
        }
        if (!enabled) return
        file.parentFile?.mkdirs()
        val updates = LinkedHashMap<List<String>, String>()
        for (tunable in tunables) {
            updates[tunable.path] = tunable.optimized
        }
        file.writeText(renderYaml(updates))
    }

    /** Anvil `F1.M`: rewrite matching property lines, then append new keys in order. */
    internal fun updatePropertiesFile(file: File, updates: Map<String, String>) {
        val remaining = LinkedHashMap(updates)
        val lines = if (file.exists()) file.readLines() else emptyList()
        val output = ArrayList<String>(lines.size + remaining.size)
        for (line in lines) {
            val eq = line.indexOf('=')
            if (eq > 0 && !line.trimStart().startsWith("#")) {
                val key = line.substring(0, eq).trim()
                val value = remaining.remove(key)
                if (value != null) {
                    output.add("$key=$value")
                } else {
                    output.add(line)
                }
            } else {
                output.add(line)
            }
        }
        for ((key, value) in remaining) {
            output.add("$key=$value")
        }
        file.writeText(output.joinToString("\n"))
    }

    /** Anvil `c8/b.A`: line-oriented YAML updater with an indent path stack. */
    internal fun updateYamlLines(lines: List<String>, updates: Map<List<String>, String>): List<String> {
        if (updates.isEmpty()) return lines
        val stack = ArrayList<Pair<Int, String>>()
        val output = ArrayList<String>(lines.size)
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("-")) {
                output.add(line)
                continue
            }
            val colon = trimmed.indexOf(':')
            if (colon <= 0) {
                output.add(line)
                continue
            }
            val indent = line.indexOfFirst { it != ' ' }
            while (stack.isNotEmpty() && stack.last().first >= indent) {
                stack.removeAt(stack.lastIndex)
            }
            val key = trimmed.substring(0, colon).trim()
                .removeSurrounding("\"")
                .removeSurrounding("'")
            val candidate = stack.map { it.second } + key
            stack.add(indent to key)
            val value = updates[candidate]
            if (value == null) {
                output.add(line)
                continue
            }
            val rest = trimmed.substring(colon + 1)
            val commentIndex = findCommentIndex(rest)
            val comment: String
            var content: String
            if (commentIndex >= 0) {
                comment = rest.substring(commentIndex)
                content = rest.substring(0, commentIndex)
            } else {
                comment = ""
                content = rest
            }
            if (content.isBlank()) {
                output.add(line)
                continue
            }
            val suffix = if (comment.isEmpty()) {
                " "
            } else {
                var lastIndex = content.lastIndex
                while (lastIndex >= 0) {
                    val c = content[lastIndex]
                    if (c != ' ' && c != '\t') break
                    lastIndex--
                }
                val trailing = if (lastIndex >= 0) content.substring(lastIndex + 1) else ""
                trailing.ifEmpty { " " }
            }
            output.add(
                " ".repeat(maxOf(indent, 0)) + key + ": " + value + suffix + comment,
            )
        }
        return output
    }

    /** Anvil `c8/b.T`: index of `#` outside single/double quotes, or -1. */
    internal fun findCommentIndex(text: String): Int {
        var quote: Char? = null
        for (index in text.indices) {
            val c = text[index]
            if (quote != null) {
                if (c == quote) quote = null
            } else if (c == '"' || c == '\'') {
                quote = c
            } else if (c == '#') {
                return index
            }
        }
        return -1
    }

    /** Anvil `c8/b.d`: render nested YAML keys sorted by space-joined path. */
    internal fun renderYaml(updates: Map<List<String>, String>): String {
        val sorted = updates.entries.sortedBy { it.key.joinToString(" ") }
        val seen = ArrayList<String>()
        val builder = StringBuilder()
        for ((path, value) in sorted) {
            val prefixCount = path.size - 1
            for (i in 0 until prefixCount) {
                val prefixPath = path.subList(0, i + 1).joinToString("/")
                if (prefixPath !in seen) {
                    builder.append("  ".repeat(i)).append(path[i]).append(":\n")
                    seen.add(prefixPath)
                }
            }
            builder.append("  ".repeat(prefixCount))
                .append(path.last())
                .append(": ")
                .append(value)
                .append("\n")
        }
        return builder.toString()
    }
}
