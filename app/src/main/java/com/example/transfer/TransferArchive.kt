package com.example.transfer

import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Builds and restores MineHost phone-transfer archives. */
object TransferArchive {
    const val FORMAT = "minehost-phone-transfer"
    const val VERSION = 1
    const val MANIFEST_ENTRY = "manifest.json"
    const val SERVER_PREFIX = "server/"
    const val PROFILE_METADATA_PATH = ".minehost/profile.json"
    const val MAX_ENTRIES = 200_000
    const val MAX_TOTAL_BYTES = TransferProtocol.MAX_ARCHIVE_BYTES

    data class ArchiveInfo(
        val archiveFile: File,
        val profileJson: JSONObject,
        val serverName: String,
        val archiveBytes: Long,
        val archiveSha256: String,
        val fileCount: Int,
        val totalBytes: Long,
    )

    data class ExtractedTransfer(
        val profileJson: JSONObject,
        val serverName: String,
        val fileCount: Int,
        val totalBytes: Long,
    )

    private data class ServerFile(val file: File, val relativePath: String)

    fun buildArchive(serverDir: File, archiveFile: File): ArchiveInfo {
        val root = serverDir.canonicalFile
        if (!root.isDirectory) throw IOException("Server directory is missing")
        val metadataFile = File(root, PROFILE_METADATA_PATH)
        if (!metadataFile.isFile) throw IOException("Server profile metadata is missing")
        val profileJson = JSONObject(metadataFile.readText(Charsets.UTF_8))
        val serverName = profileJson.optString("name").ifBlank { "MineHost Server" }

        val files = collectServerFiles(root)
        val totalBytes = files.sumOf { it.file.length() }

        archiveFile.parentFile?.mkdirs()
        val temporary = File(archiveFile.parentFile, archiveFile.name + ".part")
        if (temporary.exists()) temporary.delete()
        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(temporary))).use { zip ->
                val manifest = JSONObject().apply {
                    put("format", FORMAT)
                    put("version", VERSION)
                    put("createdAt", System.currentTimeMillis())
                    put("serverName", serverName)
                    put("fileCount", files.size)
                    put("totalBytes", totalBytes)
                    put("profile", profileJson)
                }
                zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
                zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                val buffer = ByteArray(TransferProtocol.BUFFER_SIZE)
                for (entry in files) {
                    zip.putNextEntry(ZipEntry(SERVER_PREFIX + entry.relativePath))
                    entry.file.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            if (read > 0) zip.write(buffer, 0, read)
                        }
                    }
                    zip.closeEntry()
                }
            }
            if (archiveFile.exists()) archiveFile.delete()
            if (!temporary.renameTo(archiveFile)) {
                throw IOException("Unable to finalize the transfer archive")
            }
            val archiveBytes = archiveFile.length()
            return ArchiveInfo(
                archiveFile = archiveFile,
                profileJson = profileJson,
                serverName = serverName,
                archiveBytes = archiveBytes,
                archiveSha256 = TransferProtocol.sha256(archiveFile),
                fileCount = files.size,
                totalBytes = totalBytes,
            )
        } catch (error: Throwable) {
            runCatching { temporary.delete() }
            throw if (error is IOException) error else IOException(error.message ?: "Unable to build transfer archive", error)
        }
    }

    fun extractArchive(archiveFile: File, destinationDir: File): ExtractedTransfer {
        if (!archiveFile.isFile) throw IOException("Transfer archive is missing")
        destinationDir.mkdirs()
        val destination = destinationDir.canonicalFile
        if (!destination.isDirectory) throw IOException("Unable to create restore directory")

        var manifest: JSONObject? = null
        val extractedFiles = HashSet<String>()
        var fileCount = 0
        var totalBytes = 0L

        try {
            ZipInputStream(archiveFile.inputStream()).use { zip ->
                var entries = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entries += 1
                    if (entries > MAX_ENTRIES) throw IOException("Transfer archive has too many entries")
                    val name = entry.name
                    if (name == MANIFEST_ENTRY) {
                        if (manifest != null) throw IOException("Transfer archive has duplicate manifests")
                        val text = zip.readBytes().toString(Charsets.UTF_8)
                        manifest = JSONObject(text)
                        zip.closeEntry()
                        continue
                    }
                    if (manifest == null) {
                        throw IOException("Transfer archive must start with manifest.json")
                    }
                    if (!entry.isDirectory && !name.startsWith(SERVER_PREFIX)) {
                        throw IOException("Unexpected archive entry: $name")
                    }
                    val relative = name.removePrefix(SERVER_PREFIX)
                    if (entry.isDirectory) {
                        zip.closeEntry()
                        continue
                    }
                    validateRelativePath(relative)
                    if (!extractedFiles.add(relative)) {
                        throw IOException("Duplicate archive entry: $name")
                    }
                    val target = File(destination, relative).canonicalFile
                    val destinationPrefix = destination.path + File.separator
                    if (target == destination || !target.path.startsWith(destinationPrefix)) {
                        throw IOException("Unsafe archive entry: $name")
                    }
                    target.parentFile?.mkdirs()
                    val declaredTotalBytes = manifestDeclaredTotalBytesOrNull(manifest)
                    val buffer = ByteArray(TransferProtocol.BUFFER_SIZE)
                    var written = 0L
                    FileOutputStream(target).use { output ->
                        while (true) {
                            val read = zip.read(buffer)
                            if (read < 0) break
                            if (read == 0) continue
                            written += read
                            totalBytes += read
                            if (totalBytes > MAX_TOTAL_BYTES) {
                                throw IOException("Transfer archive is too large")
                            }
                            if (declaredTotalBytes != null && totalBytes > declaredTotalBytes) {
                                throw IOException("Transfer archive exceeds its declared size")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                    if (written < 0) throw IOException("Invalid entry size")
                    fileCount += 1
                    if (fileCount > MAX_ENTRIES) throw IOException("Transfer archive has too many files")
                    zip.closeEntry()
                }
            }
            val parsed = manifest ?: throw IOException("Transfer archive has no manifest")
            if (parsed.optString("format") != FORMAT) throw IOException("Not a MineHost transfer archive")
            if (parsed.optInt("version", -1) != VERSION) throw IOException("Unsupported transfer archive version")
            val declaredCount = parsed.optInt("fileCount", -1)
            val declaredBytes = parsed.optLong("totalBytes", -1L)
            if (declaredCount < 0 || declaredBytes < 0) throw IOException("Transfer archive manifest is incomplete")
            if (fileCount != declaredCount || totalBytes != declaredBytes) {
                throw IOException("Transfer archive contents do not match its manifest")
            }
            val profileJson = parsed.optJSONObject("profile")
                ?: throw IOException("Transfer archive has no server profile")
            val serverName = parsed.optString("serverName").ifBlank {
                profileJson.optString("name").ifBlank { "MineHost Server" }
            }
            return ExtractedTransfer(
                profileJson = profileJson,
                serverName = serverName,
                fileCount = fileCount,
                totalBytes = totalBytes,
            )
        } catch (error: Throwable) {
            throw if (error is IOException) error else IOException(error.message ?: "Unable to restore transfer archive", error)
        }
    }

    private fun manifestDeclaredTotalBytesOrNull(manifest: JSONObject?): Long? {
        val current = manifest ?: return null
        val declared = current.optLong("totalBytes", -1L)
        return declared.takeIf { it >= 0 }
    }

    private fun validateRelativePath(relative: String) {
        if (relative.isBlank()) throw IOException("Archive entry has an empty path")
        if (relative.startsWith("/") || relative.contains('\\')) {
            throw IOException("Unsafe archive entry path")
        }
        val segments = relative.split('/')
        if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
            throw IOException("Unsafe archive entry path")
        }
    }

    private fun collectServerFiles(root: File): List<ServerFile> {
        val result = mutableListOf<ServerFile>()
        fun visit(directory: File, prefix: String) {
            val children = directory.listFiles()?.sortedBy { it.name } ?: return
            for (child in children) {
                val relative = if (prefix.isEmpty()) child.name else "$prefix/${child.name}"
                if (prefix.isEmpty() && child.name == ".minehost") continue
                if (Files.isSymbolicLink(child.toPath())) continue
                val canonical = child.canonicalFile
                if (!canonical.path.startsWith(root.path + File.separator)) {
                    throw IOException("Server contains a file outside its directory: $relative")
                }
                if (child.isDirectory) {
                    visit(child, relative)
                } else if (child.isFile) {
                    result += ServerFile(child, relative)
                }
            }
        }
        visit(root, "")
        if (result.size > MAX_ENTRIES) throw IOException("Server has too many files to transfer")
        return result
    }
}
