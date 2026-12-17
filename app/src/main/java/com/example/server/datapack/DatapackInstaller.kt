package com.example.server.datapack

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.OperationResult
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Installs, lists, enables, disables and removes Minecraft datapacks for one server.
 *
 * Two sources are supported, matching Anvil MC's `CreateServerFragment` Datapacks tab: the
 * built-in welcome pack that [installWelcomePack] generates on create, and user-supplied
 * `.zip` archives picked through the system document picker.
 *
 * Every write is staged into a `.part` file and moved into place only after the bytes are
 * written and flushed, so an interrupted install cannot leave a half-written archive that the
 * server would then try to load. Every path is checked against [DatapackPaths] so a crafted
 * file name cannot escape the server directory.
 */
class DatapackInstaller(
    private val serverRootProvider: () -> File,
    private val levelNameProvider: () -> String,
) {
    private val serverRoot: File get() = serverRootProvider().apply { mkdirs() }

    /** The world's `datapacks` folder, created on demand because the world itself may not exist yet. */
    private fun datapacksDir(): File =
        DatapackPaths.resolveDatapacksDirectory(serverRoot, levelNameProvider()).apply { mkdirs() }

    private fun resolve(fileName: String): File? {
        val candidate = File(datapacksDir(), fileName)
        if (!DatapackPaths.isInsideServerRoot(serverRoot, candidate)) return null
        return candidate.takeIf { it.exists() && it.isFile }
    }

    /** Installed packs, sorted by name. Disabled packs keep their `.disabled` suffix. */
    fun listDatapacks(): List<DatapackEntry> =
        datapacksDir().listFiles()
            ?.filter { it.isFile && Datapacks.isManagedFileName(it.name) }
            ?.sortedBy { it.name.lowercase() }
            ?.map {
                DatapackEntry(
                    fileName = it.name,
                    sizeBytes = it.length(),
                    enabled = !it.name.endsWith(Datapacks.DISABLED_SUFFIX, ignoreCase = true),
                    lastModified = it.lastModified(),
                )
            }
            ?: emptyList()

    fun hasDatapack(fileName: String): Boolean = resolve(fileName) != null

    /**
     * Generates and installs the welcome pack into the world's `datapacks` folder.
     *
     * The archive is built in memory rather than shipped as a checked-in binary so its contents
     * stay reviewable in git and the pack format can track the target Minecraft version. An
     * already-installed pack with the same name is replaced, so calling this twice (for example
     * after a create retry) is safe and idempotent.
     */
    fun installWelcomePack(
        packFormat: Int = DatapackPackMeta.FORMAT_1_20_5,
        replaceExisting: Boolean = true,
    ): OperationResult {
        val target = File(datapacksDir(), Datapacks.WELCOME_PACK_FILE_NAME)
        if (!replaceExisting && target.exists()) {
            return OperationResult(true, "Welcome datapack already installed")
        }
        if (!DatapackPaths.isInsideServerRoot(serverRoot, target)) {
            return OperationResult(false, "Unsafe datapack destination")
        }

        val container = WelcomePackContent(packFormat)
        return runCatching {
            val part = File(datapacksDir(), ".${target.name}.${System.nanoTime()}.part")
            try {
                FileOutputStream(part).use { fileOut ->
                    ZipOutputStream(BufferedOutputStream(fileOut)).use { zip ->
                        container.entries().forEach { entry ->
                            zip.putNextEntry(ZipEntry(entry.name))
                            zip.write(entry.bytes)
                            zip.closeEntry()
                        }
                    }
                    // Flush the descriptor once the zip structure is closed, so a crash before
                    // the rename cannot leave a truncated archive that the engine would load.
                    // A filesystem that refuses fsync still leaves a readable file, so this is
                    // best-effort rather than a hard failure.
                    runCatching { fileOut.fd.sync() }
                }
                renamesMove(part, target)
            } finally {
                if (part.exists()) part.delete()
            }
            OperationResult(true, "Welcome datapack installed (${target.name})")
        }.getOrElse { error ->
            OperationResult(false, error.message ?: "Unable to install the welcome datapack")
        }
    }

    /**
     * Imports a datapack `.zip` chosen through the system document picker.
     *
     * The archive is validated before it is installed: it must be a readable zip that actually
     * contains a `pack.mcmeta` at its root, because a zip without pack metadata is not a
     * datapack and copying it in would only surface later as an engine load error.
     */
    fun importDatapack(resolver: ContentResolver, uri: Uri): OperationResult {
        val displayName = queryDisplayName(resolver, uri)
            ?: return OperationResult(false, "Unable to read the selected file name")
        val fileName = sanitizeFileName(displayName)
        if (!fileName.endsWith(Datapacks.ZIP_SUFFIX, ignoreCase = true)) {
            return OperationResult(false, "Select a .zip datapack file")
        }
        val target = File(datapacksDir(), fileName)
        if (!DatapackPaths.isInsideServerRoot(serverRoot, target)) {
            return OperationResult(false, "Unsafe datapack destination")
        }
        if (target.exists()) {
            return OperationResult(false, "A datapack named $fileName is already installed")
        }
        return runCatching {
            val part = File(datapacksDir(), ".${target.name}.${System.nanoTime()}.part")
            try {
                FileOutputStream(part).use { fileOut ->
                    BufferedOutputStream(fileOut).use { output ->
                        resolver.openInputStream(uri)?.use { input -> input.copyTo(output) }
                            ?: return OperationResult(false, "Unable to open the selected datapack")
                    }
                    runCatching { fileOut.fd.sync() }
                }
                requireDatapackArchive(part)
                renamesMove(part, target)
            } finally {
                if (part.exists()) part.delete()
            }
            OperationResult(true, "Installed $fileName")
        }.getOrElse { error ->
            OperationResult(false, error.message ?: "Datapack import failed")
        }
    }

    /** Enables or disables a pack by renaming it to or from the `.disabled` suffix. */
    fun setEnabled(fileName: String, enabled: Boolean): OperationResult {
        val source = resolve(fileName)
            ?: return OperationResult(false, "Datapack not found")
        val currentlyEnabled = !source.name.endsWith(Datapacks.DISABLED_SUFFIX, ignoreCase = true)
        if (currentlyEnabled == enabled) {
            return OperationResult(true, if (enabled) "Datapack already enabled" else "Datapack already disabled")
        }
        val targetName = if (enabled) source.name.removeSuffix(Datapacks.DISABLED_SUFFIX) else source.name + Datapacks.DISABLED_SUFFIX
        val target = File(source.parentFile, targetName)
        if (target.exists()) return OperationResult(false, "A file named $targetName already exists")
        return if (source.renameTo(target)) {
            OperationResult(
                true,
                if (enabled) "Datapack enabled; restart the server to load it" else "Datapack disabled; restart the server to unload it",
            )
        } else {
            OperationResult(false, "Unable to update the datapack")
        }
    }

    /** Permanently removes an installed pack file. */
    fun deleteDatapack(fileName: String): OperationResult {
        val target = resolve(fileName) ?: return OperationResult(false, "Datapack not found")
        if (!target.delete()) return OperationResult(false, "Unable to remove ${target.name}")
        val isWelcomePack = target.name.removeSuffix(Datapacks.DISABLED_SUFFIX) == Datapacks.WELCOME_PACK_FILE_NAME
        return OperationResult(
            true,
            if (isWelcomePack) "Welcome datapack removed; reinstall it from server creation" else "Datapack removed",
        )
    }

    private fun renamesMove(part: File, target: File) {
        if (!part.renameTo(target)) {
            // renameTo across the same directory is atomic on every Android filesystem MineHost
            // supports; a failure here means the destination is genuinely unwritable.
            error("Unable to move the staged datapack into place")
        }
    }

    private fun requireDatapackArchive(file: File) {
        val entries = mutableSetOf<String>()
        java.util.zip.ZipFile(file).use { zip ->
            val enumeration = zip.entries()
            while (enumeration.hasMoreElements()) {
                entries.add(enumeration.nextElement().name.removePrefix("/"))
            }
        }
        val root = entries.firstOrNull { it == "pack.mcmeta" }
            ?: entries.filter { it.endsWith("pack.mcmeta") && !it.contains('/') }.firstOrNull()
            ?: throw IllegalStateException("Not a datapack: pack.mcmeta is missing")
        check(root == "pack.mcmeta") { "Not a datapack: pack.mcmeta must sit at the archive root" }
    }

    private fun sanitizeFileName(value: String): String = value.trim()
        .replace(Regex("""[^A-Za-z0-9_. ()\[\]-]"""), "_")
        .trim('.', ' ')
        .take(160)

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        var cursor: android.database.Cursor? = null
        return try {
            cursor = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) cursor.getString(0) else uri.lastPathSegment?.substringAfterLast('/')
        } finally {
            cursor?.close()
        }
    }
}

/** The file name and bytes of one entry inside the generated welcome pack. */
data class DatapackArchiveEntry(val name: String, val bytes: ByteArray) {
    override fun equals(other: Any?): Boolean = other is DatapackArchiveEntry && name == other.name && bytes.contentEquals(other.bytes)
    override fun hashCode(): Int = 31 * name.hashCode() + bytes.contentHashCode()
}

/**
 * The contents of the MineHost welcome pack.
 *
 * Mirrors Anvil MC's `AnvilWelcome.zip`: a `pack.mcmeta` declaring pack_format 80 with an
 * 80..9999 compatibility window (Minecraft 1.20.5+/1.21 and newer), plus a small first-join
 * dialog function. Kept separate from the installer so the bytes can be asserted in unit tests
 * without touching the filesystem.
 */
class WelcomePackContent(packFormat: Int = DatapackPackMeta.FORMAT_1_20_5) {

    private val metaJson: String = Datapacks.welcomePackMeta(packFormat).toJson()

    private val namespace = "minehost"

    fun entries(): List<DatapackArchiveEntry> = listOf(
        DatapackArchiveEntry("pack.mcmeta", metaJson.toByteArray(Charsets.UTF_8)),
        DatapackArchiveEntry("data/$namespace/function/welcome.mcfunction", WELCOME_FUNCTION.toByteArray(Charsets.UTF_8)),
        DatapackArchiveEntry("data/$namespace/tags/function/welcome.json", WELCOME_TAG_JSON.toByteArray(Charsets.UTF_8)),
        DatapackArchiveEntry("README.txt", README.toByteArray(Charsets.UTF_8)),
    )

    private companion object {
        val WELCOME_FUNCTION = """
            # MineHost welcome function - runs once per player on their first join.
            tellraw @a [{"text":"[MineHost] ","color":"aqua"},{"text":"Welcome to your own server!","color":"gold","bold":true}]
            tellraw @a [{"text":"[MineHost] ","color":"aqua"},{"text":"This world ships with a starter datapack you can edit, replace or remove.","color":"gray"}]
            give @a minecraft:bread 8

        """.trimIndent()

        val WELCOME_TAG_JSON = """
            {
              "values": [
                "minehost:welcome"
              ]
            }

        """.trimIndent()

        val README = """
            MineHost welcome datapack
            =========================

            Installed automatically when you create a server with the welcome datapack enabled.

            pack.mcmeta declares pack_format 80 with a minimum of 80 and a maximum of 9999, so it
            loads on Minecraft 1.20.5+ and newer releases.

            Contents
            - data/minehost/function/welcome.mcfunction  greeting and starter items on first join
            - data/minehost/tags/function/welcome.json   #minehost:welcome function tag

            You can edit, replace or delete this pack from the server's Datapacks screen.
            Changes load on a server restart.
        """.trimIndent()
    }
}