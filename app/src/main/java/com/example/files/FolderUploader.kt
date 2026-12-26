package com.example.files

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

/** Read-only view of a picked phone folder so folder upload logic can be unit tested. */
interface FolderUploadNode {
    val name: String?
    val isDirectory: Boolean
    fun children(): List<FolderUploadNode>
    fun openInput(): InputStream?
}

data class FolderUploadResult(
    val success: Boolean,
    val message: String,
    val added: Int = 0,
    val skipped: Int = 0,
)

/**
 * F56 / Anvil `files_add_upload_folder`: copy a whole phone folder into a server folder.
 * Existing destination names are skipped (never overwritten); the uploaded folder keeps its name.
 */
object FolderUploader {
    private const val MAX_DEPTH = 32
    private const val MAX_ENTRIES = 10_000
    private const val MAX_FILE_BYTES = 512L * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024

    private class Planned(
        val name: String,
        val source: FolderUploadNode,
        val children: List<Planned>,
    )

    fun sanitizeName(value: String): String = value.trim()
        .replace(Regex("""[^A-Za-z0-9_. ()\[\]-]"""), "_")
        .trim('.', ' ')
        .take(160)

    fun upload(source: FolderUploadNode, destinationDir: File, folderLabel: String): FolderUploadResult {
        if (!source.isDirectory) return FolderUploadResult(false, "Selected item is not a folder")
        val rootName = sanitizeName(source.name ?: "Imported folder")
        if (rootName.isBlank()) return FolderUploadResult(false, "Selected folder has an invalid name")
        val rootTarget = File(destinationDir, rootName)
        if (rootTarget.exists() && !rootTarget.isDirectory) {
            return FolderUploadResult(false, "A file named $rootName already exists")
        }
        val rootExisted = rootTarget.exists()
        var entries = 0
        val plan = try {
            plan(source, rootName, 0) { entries++ }
        } catch (error: Throwable) {
            return FolderUploadResult(false, error.message ?: "Folder upload failed")
        }
        if (entries - 1 > MAX_ENTRIES) {
            return FolderUploadResult(false, "Selected folder contains too many files")
        }
        var added = 0
        var skipped = 0
        var totalBytes = 0L
        fun copy(node: Planned, target: File) {
            if (target.exists()) {
                skipped++
                return
            }
            if (node.source.isDirectory) {
                if (!target.mkdirs() && !target.isDirectory) error("Unable to create folder ${node.name}")
                node.children.forEach { child -> copy(child, File(target, child.name)) }
            } else {
                target.parentFile?.mkdirs()
                val part = File(target.parentFile, ".${target.name}.${UUID.randomUUID()}.part")
                try {
                    node.source.openInput()?.use { input ->
                        FileOutputStream(part).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            var fileBytes = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                fileBytes += read
                                totalBytes += read
                                check(fileBytes <= MAX_FILE_BYTES) { "Selected file exceeds the safety limit" }
                                check(totalBytes <= MAX_TOTAL_BYTES) { "Selected folder exceeds the upload size limit" }
                                output.write(buffer, 0, read)
                            }
                            output.fd.sync()
                        }
                    } ?: error("Unable to read ${node.name}")
                    try {
                        Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                    } catch (_: Throwable) {
                        Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                    }
                    check(target.isFile) { "Atomic file installation failed" }
                } finally {
                    if (part.exists()) part.delete()
                }
                added++
            }
        }
        return try {
            if (!rootTarget.exists() && !rootTarget.mkdirs() && !rootTarget.isDirectory) {
                error("Unable to create folder $rootName")
            }
            plan.children.forEach { child -> copy(child, File(rootTarget, child.name)) }
            val message = when {
                added == 0 && skipped == 0 ->
                    if (rootExisted) "No new files added to $folderLabel" else "Created folder $rootName in $folderLabel"
                added == 0 -> "No files added to $folderLabel: $skipped skipped"
                skipped > 0 -> "$added added to $folderLabel, $skipped skipped"
                else -> "$added added to $folderLabel"
            }
            FolderUploadResult(added > 0 || skipped == 0, message, added, skipped)
        } catch (error: Throwable) {
            rootTarget.deleteRecursively()
            FolderUploadResult(false, error.message ?: "Folder upload failed", added, skipped)
        }
    }

    private fun plan(
        node: FolderUploadNode,
        name: String,
        depth: Int,
        onEntry: () -> Unit,
    ): Planned {
        check(depth <= MAX_DEPTH) { "Selected folder is nested too deeply" }
        onEntry()
        if (!node.isDirectory) return Planned(name, node, emptyList())
        val usedNames = hashSetOf<String>()
        val children = node.children().map { child ->
            val original = child.name ?: "unnamed"
            val clean = sanitizeName(original)
            check(clean.isNotBlank()) { "Imported file has an invalid name" }
            val key = clean.lowercase(java.util.Locale.ROOT)
            check(usedNames.add(key)) {
                "Two imported entries resolve to the same safe filename: $clean"
            }
            plan(child, clean, depth + 1, onEntry)
        }
        return Planned(name, node, children)
    }
}
