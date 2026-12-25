package com.example.files

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * F56 / Anvil A-037: export stream writer matching `U1/H0` and `U1/O.p`.
 *
 * A single file is copied byte-for-byte. Folders and multi-selections are ZIP entries relative
 * to each source's parent, directories get trailing slashes, timestamps are preserved, and the
 * internal marker files Anvil excludes from exports are skipped.
 */
object FileExportSupport {

    /** Anvil `U1/O.c` skip list from `U1/O.<clinit>`. */
    val reservedFileNames: Set<String> = setOf(
        "pending_plugins.json",
        "pending_server_jar.json",
        "anvil_welcome_datapack.txt",
        "anvil_bar_players.txt",
        "anvil_bar_feedback.txt",
        "client_mods_checked.txt",
        "modpack_installed.txt",
        "modpack_missing_mods.txt",
        "modpack_server_skipped.json",
        "geyser_update.json",
        "nethernet_failed.txt",
    )

    fun write(
        sources: List<File>,
        output: OutputStream,
        zip: Boolean,
        rootName: String? = null,
    ) {
        if (!zip) {
            require(sources.size == 1) { "A direct export requires exactly one file" }
            FileInputStream(sources.single()).use { input -> input.copyTo(output) }
            return
        }
        ZipOutputStream(BufferedOutputStream(output)).use { zipOutput ->
            for (source in sources) {
                val parent = source.parentFile ?: continue
                source.walkTopDown().forEach { entry ->
                    if (entry.isFile && entry.name in reservedFileNames) {
                        return@forEach
                    }
                    val relativePath = entry.relativeTo(parent).path
                        .replace(File.separatorChar, '/')
                    val entryName = if (rootName != null && sources.size == 1) {
                        rootName + relativePath.removePrefix(source.name)
                    } else {
                        relativePath
                    }
                    if (entry.isDirectory) {
                        val zipEntry = ZipEntry("$entryName/")
                        zipEntry.time = entry.lastModified()
                        zipOutput.putNextEntry(zipEntry)
                        zipOutput.closeEntry()
                    } else {
                        val zipEntry = ZipEntry(entryName)
                        zipEntry.time = entry.lastModified()
                        zipOutput.putNextEntry(zipEntry)
                        FileInputStream(entry).use { input -> input.copyTo(zipOutput) }
                        zipOutput.closeEntry()
                    }
                }
            }
        }
    }
}
