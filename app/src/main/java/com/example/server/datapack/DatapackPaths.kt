package com.example.server.datapack

import java.io.File

/**
 * Resolves where a server's world datapacks live, and keeps every write inside the server root.
 *
 * Java Edition servers load `datapacks` from the folder named by `level-name` in
 * `server.properties` (the default `world` folder at the server root). MineHost's Bedrock worlds
 * are managed under a sibling `worlds/<name>` folder instead. An existing world folder always wins,
 * so installing a pack into a running Bedrock server lands next to that world rather than in a
 * second, ignored copy; a fresh server has no world folder yet, so it falls back to Anvil MC's
 * `server_<id>/<level-name>/datapacks` convention, which is also correct for Java at create time.
 */
object DatapackPaths {

    private const val WORLDS_DIRECTORY = "worlds"
    private const val DEFAULT_LEVEL_NAME = "world"

    /** The world folder that [levelName] resolves to, or null when none has been created yet. */
    fun resolveWorldDirectory(serverRoot: File, levelName: String?): File? {
        val name = normaliseLevelName(levelName)
        val root = serverRoot
        val direct = File(root, name)
        if (direct.isDirectory) return direct
        val managed = File(File(root, WORLDS_DIRECTORY), name)
        if (managed.isDirectory) return managed
        return null
    }

    /**
     * The `datapacks` folder for [levelName]. The directory is not created here; callers that
     * write into it create it explicitly so a pure lookup never has side effects.
     */
    fun resolveDatapacksDirectory(serverRoot: File, levelName: String?): File {
        val name = normaliseLevelName(levelName)
        val world = resolveWorldDirectory(serverRoot, name)
        val worldRoot = when {
            world != null -> world
            File(serverRoot, WORLDS_DIRECTORY).isDirectory -> File(File(serverRoot, WORLDS_DIRECTORY), name)
            else -> File(serverRoot, name)
        }
        return File(worldRoot, Datapacks.DIRECTORY_NAME)
    }

    /**
     * True when [candidate] sits inside [serverRoot] after canonicalisation. Every datapack write
     * goes through this so a crafted file name or an unsanitised level name cannot escape the
     * server directory.
     */
    fun isInsideServerRoot(serverRoot: File, candidate: File): Boolean {
        val base = serverRoot.canonicalFile
        val target = candidate.canonicalFile
        return target.path == base.path || target.path.startsWith(base.path + File.separator)
    }

    private fun normaliseLevelName(levelName: String?): String {
        val trimmed = levelName?.trim().orEmpty()
        if (trimmed.isBlank()) return DEFAULT_LEVEL_NAME
        // Path separators and traversal are stripped so a level name can never redirect the
        // datapacks folder outside the server root.
        val sanitised = trimmed.replace('/', '_').replace('\\', '_').replace("..", "_")
        return sanitised.ifBlank { DEFAULT_LEVEL_NAME }
    }
}