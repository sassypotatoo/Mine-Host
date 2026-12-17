package com.example.server.engine

import java.io.File

/**
 * Finds the `*_args.txt` file a Forge/NeoForge server install writes under its
 * `libraries/` folder, so the JVM can be launched with `java @<argsFile>` instead of
 * `java -jar <serverJar>`.
 *
 * Modern Forge (1.17+) and NeoForge do not launch through the server jar. Their installer
 * downloads every dependency and writes `unix_args.txt` (plus a Windows-only
 * `win_args.txt`) somewhere under `libraries/net/...`; the documented launch line is
 * `java @user_jvm_args.txt @libraries/.../unix_args.txt`. MineHost builds its own JVM
 * memory and system-property arguments, so only the second arg file is needed.
 *
 * The path is version-dependent, so it is resolved by walking `libraries/` rather than
 * rebuilt from a version string. Resolution is deterministic: an unambiguous match wins
 * immediately, `unix_args.txt` is preferred over any other `*_args.txt`, and only when
 * both rules still leave several candidates (for example a Forge and a NeoForge install
 * in one server directory) is the most recently modified one chosen.
 */
object EngineArgsFileResolver {

    const val PREFERRED_FILE_NAME = "unix_args.txt"

    private const val LIBRARIES_DIRECTORY = "libraries"
    private const val ARGS_FILE_SUFFIX = "_args.txt"
    private const val WINDOWS_ARGS_FILE = "win_args.txt"

    /** True for an argument file the Linux launcher can use; Windows-only files are excluded. */
    fun isUsableArgsFile(name: String): Boolean =
        name.endsWith(ARGS_FILE_SUFFIX, ignoreCase = true) &&
            !name.equals(WINDOWS_ARGS_FILE, ignoreCase = true)

    /**
     * The argument file to launch with, or null when no Forge/NeoForge install has produced
     * one (for example the installer has not been run yet).
     */
    fun resolve(root: File): File? {
        val libraries = File(root, LIBRARIES_DIRECTORY)
        if (!libraries.isDirectory) return null
        val candidates = libraries.walkTopDown()
            .filter { it.isFile && isUsableArgsFile(it.name) }
            .toList()
        if (candidates.isEmpty()) return null
        val preferred = candidates.filter { it.name.equals(PREFERRED_FILE_NAME, ignoreCase = true) }
        val pool = preferred.ifEmpty { candidates }
        return if (pool.size == 1) {
            pool.first()
        } else {
            pool.maxByOrNull { it.lastModified() }
        }
    }
}