package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import org.json.JSONObject
import com.example.backup.BackupManagerV2
import com.example.backup.BackupMetadataSupport
import com.example.files.FileBrowser
import com.example.files.FileConflictPolicy
import com.example.files.FileDeleteOutcome
import com.example.files.FileExportSupport
import com.example.files.FilePreview
import com.example.files.FilePreviewOutcome
import com.example.files.FileSortMode
import com.example.files.FileTrashStore
import com.example.files.FolderUploadNode
import com.example.files.FolderUploader
import com.example.server.datapack.DatapackInstaller
import com.example.server.version.InstalledEngineVersionRepository
import com.example.server.updates.AtomicJsonFileStore
import com.example.world.WorldManagerV2
import com.example.plugins.LocalPluginInstallRequest
import com.example.plugins.PluginInstallResult
import com.example.plugins.PluginInstaller
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Properties
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import com.example.server.template.TemplateRegistry

class LocalServerDataService(
    private val rootProvider: () -> File,
    private val contextProvider: (() -> Context)? = null,
    private val profileProvider: (() -> ServerProfile?)? = null,
    private val trashStoreOverride: FileTrashStore? = null,
) {
    private val root: File get() = rootProvider().apply { mkdirs() }

    private fun trashStore(): FileTrashStore? =
        trashStoreOverride
            ?: contextProvider?.invoke()?.let { context ->
                FileTrashStore.shared(File(context.cacheDir, "files_trash"))
            }

    private fun resolve(relativePath: String): File? {
        return runCatching {
            val base = root.canonicalFile
            val file = File(base, relativePath).canonicalFile
            if (file.path == base.path || file.path.startsWith(base.path + File.separator)) file else null
        }.getOrNull()
    }

    /** Resolves an existing file strictly inside this server's root, or null. */
    fun resolveExistingFile(relativePath: String): File? =
        resolve(relativePath)?.takeIf { it.isFile }

    fun list(relativePath: String = ""): List<File> =
        resolve(relativePath)?.takeIf { it.isDirectory }?.listFiles()
            ?.sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))
            ?: emptyList()

    /**
     * Lists, filters and sorts entries using real filesystem data. Recursive search only runs when
     * the query is non-blank and [subfolders] is enabled, matching Anvil's browser behavior.
     */
    fun browse(
        relativePath: String = "",
        query: String = "",
        sort: FileSortMode = FileSortMode.NAME,
        subfolders: Boolean = false,
    ): List<File> {
        val directory = resolve(relativePath)?.takeIf { it.isDirectory } ?: return emptyList()
        return FileBrowser.browse(
            baseDirectory = directory,
            currentEntries = list(relativePath),
            query = query,
            sort = sort,
            subfolders = subfolders,
        )
    }

    /** Returns a canonical server-root-relative path using '/' separators, or null if outside. */
    fun relativePathOf(file: File): String? {
        val base = runCatching { root.canonicalFile }.getOrNull() ?: return null
        val target = runCatching { file.canonicalFile }.getOrNull() ?: return null
        if (target.path == base.path) return ""
        if (!target.path.startsWith(base.path + File.separator)) return null
        return target.relativeTo(base).path.replace(File.separatorChar, '/')
    }

    fun readText(relativePath: String, maxBytes: Long = 2L * 1024 * 1024): OperationResult {
        val file = resolve(relativePath) ?: return OperationResult(false, "Unsafe file path")
        if (!file.isFile) return OperationResult(false, "File does not exist")
        if (file.length() > maxBytes) return OperationResult(false, "File is too large to edit")
        return runCatching { OperationResult(true, file.readText()) }
            .getOrElse { OperationResult(false, it.message ?: "Unable to read file") }
    }

    /**
     * Reads a bounded, real preview of an existing server file. Never follows paths outside the
     * server root, never loads an unbounded file, and classifies by extension without inventing data.
     */
    fun readPreview(
        relativePath: String,
        maxTextBytes: Int = DEFAULT_PREVIEW_TEXT_BYTES,
        maxBinaryBytes: Int = DEFAULT_PREVIEW_BINARY_BYTES,
        maxLogGzipBytes: Int = LOG_TAIL_PREVIEW_BYTES,
    ): FilePreviewOutcome {
        val resolved = resolve(relativePath) ?: return FilePreviewOutcome.Failure("Unsafe file path")
        if (!resolved.isFile) {
            return FilePreviewOutcome.Failure(if (resolved.exists()) "Not a file" else "File does not exist")
        }
        val file = resolved
        val extension = file.extension.lowercase(Locale.ROOT)
        return runCatching {
            when {
                isGzipLogFile(file.name) -> {
                    val (content, truncated) = readGzipTail(file, maxLogGzipBytes)
                    FilePreviewOutcome.Success(
                        FilePreview.Text(
                            relativePath = relativePath,
                            name = file.name,
                            size = file.length(),
                            lastModified = file.lastModified(),
                            content = content,
                            truncated = truncated,
                        )
                    )
                }
                extension in TEXT_PREVIEW_EXTENSIONS -> {
                    val (bytes, truncated) = readLeadingBytes(file, maxTextBytes)
                    FilePreviewOutcome.Success(
                        FilePreview.Text(
                            relativePath = relativePath,
                            name = file.name,
                            size = file.length(),
                            lastModified = file.lastModified(),
                            content = String(bytes, Charsets.UTF_8),
                            truncated = truncated,
                        )
                    )
                }
                extension in IMAGE_PREVIEW_EXTENSIONS -> {
                    if (file.length() > MAX_PREVIEW_IMAGE_BYTES) {
                        FilePreviewOutcome.Failure("Image is too large to preview")
                    } else {
                        FilePreviewOutcome.Success(
                            FilePreview.Image(
                                relativePath = relativePath,
                                name = file.name,
                                size = file.length(),
                                lastModified = file.lastModified(),
                                file = file,
                            )
                        )
                    }
                }
                else -> {
                    val (bytes, truncated) = readLeadingBytes(file, maxBinaryBytes)
                    FilePreviewOutcome.Success(
                        FilePreview.Binary(
                            relativePath = relativePath,
                            name = file.name,
                            size = file.length(),
                            lastModified = file.lastModified(),
                            hexDump = formatHexDump(bytes),
                            truncated = truncated,
                        )
                    )
                }
            }
        }.getOrElse { FilePreviewOutcome.Failure(it.message ?: "Unable to preview file") }
    }

    private fun isGzipLogFile(name: String): Boolean =
        name.lowercase(Locale.ROOT).endsWith(".log.gz")

    /**
     * Streams a gzipped log and keeps its newest bytes up to [limit]. Gzip cannot be read from
     * the end, so the whole stream is decompressed but only the bounded tail is retained. When
     * the log exceeds the limit the partial first line is dropped so the preview starts on a
     * real line boundary.
     */
    private fun readGzipTail(file: File, limit: Int): Pair<String, Boolean> {
        require(limit > 0) { "Preview limit must be positive" }
        val ring = ByteArray(limit)
        var write = 0
        var size = 0
        var total = 0L
        java.util.zip.GZIPInputStream(file.inputStream().buffered()).use { input ->
            val chunk = ByteArray(8192)
            while (true) {
                val read = input.read(chunk)
                if (read < 0) break
                total += read
                var source = 0
                var remaining = read
                while (remaining > 0) {
                    val first = minOf(remaining, limit - write)
                    System.arraycopy(chunk, source, ring, write, first)
                    write = (write + first) % limit
                    source += first
                    remaining -= first
                    size = minOf(limit, size + first)
                }
            }
        }
        val truncated = total > limit
        val bytes = ByteArray(size)
        if (size < limit || write == 0) {
            System.arraycopy(ring, 0, bytes, 0, size)
        } else {
            val first = limit - write
            System.arraycopy(ring, write, bytes, 0, first)
            System.arraycopy(ring, 0, bytes, first, write)
        }
        var content = String(bytes, Charsets.UTF_8)
        if (truncated) {
            val newline = content.indexOf('\n')
            if (newline >= 0 && newline + 1 < content.length) content = content.substring(newline + 1)
        }
        return content to truncated
    }

    private fun readLeadingBytes(file: File, limit: Int): Pair<ByteArray, Boolean> {
        require(limit > 0) { "Preview limit must be positive" }
        val buffer = ByteArray(limit)
        var total = 0
        var truncated = false
        file.inputStream().use { input ->
            while (total < limit) {
                val read = input.read(buffer, total, limit - total)
                if (read < 0) break
                total += read
            }
            if (total == limit && input.read() != -1) truncated = true
        }
        return buffer.copyOf(total) to truncated
    }

    private fun formatHexDump(bytes: ByteArray): String {
        if (bytes.isEmpty()) return "(empty file)"
        val builder = StringBuilder()
        var offset = 0
        while (offset < bytes.size) {
            val end = minOf(offset + 16, bytes.size)
            builder.append(String.format(Locale.ROOT, "%08x  ", offset))
            for (index in offset until offset + 16) {
                if (index < end) {
                    builder.append(String.format(Locale.ROOT, "%02x ", bytes[index].toInt() and 0xFF))
                } else {
                    builder.append("   ")
                }
            }
            builder.append(' ')
            for (index in offset until end) {
                val value = bytes[index].toInt() and 0xFF
                builder.append(if (value in 32..126) value.toChar() else '.')
            }
            offset = end
            if (offset < bytes.size) builder.append('\n')
        }
        return builder.toString()
    }

    fun writeText(relativePath: String, content: String): OperationResult {
        val file = resolve(relativePath) ?: return OperationResult(false, "Unsafe file path")
        return runCatching {
            file.parentFile?.mkdirs()
            atomicWrite(file, content.toByteArray(Charsets.UTF_8))
            OperationResult(true, "Saved ${file.name}")
        }.getOrElse { OperationResult(false, it.message ?: "Unable to save file") }
    }

    fun createFolder(parentPath: String, name: String): OperationResult {
        val cleanName = name.trim().replace('/', '_').replace('\\', '_')
        if (cleanName.isBlank()) return OperationResult(false, "Enter a folder name")
        val folder = resolve(if (parentPath.isBlank()) cleanName else "$parentPath/$cleanName")
            ?: return OperationResult(false, "Unsafe folder path")
        return if (folder.mkdirs()) OperationResult(true, "Folder created")
        else OperationResult(false, if (folder.exists()) "Folder already exists" else "Unable to create folder")
    }

    fun createFile(parentPath: String, name: String): OperationResult {
        val cleanName = name.trim().replace('/', '_').replace('\\', '_')
        if (cleanName.isBlank()) return OperationResult(false, "Enter a file name")
        val file = resolve(if (parentPath.isBlank()) cleanName else "$parentPath/$cleanName")
            ?: return OperationResult(false, "Unsafe file path")
        return runCatching {
            file.parentFile?.mkdirs()
            if (!file.createNewFile()) return OperationResult(false, "File already exists")
            OperationResult(true, "File created")
        }.getOrElse { OperationResult(false, it.message ?: "Unable to create file") }
    }

    fun rename(relativePath: String, newName: String): OperationResult {
        val source = resolve(relativePath) ?: return OperationResult(false, "Unsafe file path")
        val cleanName = newName.trim().replace('/', '_').replace('\\', '_')
        if (cleanName.isBlank()) return OperationResult(false, "Enter a new name")
        val target = File(source.parentFile, cleanName)
        if (!target.canonicalPath.startsWith(root.canonicalPath + File.separator)) {
            return OperationResult(false, "Unsafe destination")
        }
        return if (source.renameTo(target)) OperationResult(true, "Renamed to $cleanName")
        else OperationResult(false, "Unable to rename")
    }

    /** F56 / Anvil A-037: delete with a latest-only 8s cache-backed undo batch. */
    fun deleteWithUndo(relativePath: String): FileDeleteOutcome {
        val target = resolve(relativePath) ?: return FileDeleteOutcome(false, "Unsafe file path")
        if (target.canonicalPath == root.canonicalPath) {
            return FileDeleteOutcome(false, "Cannot delete server root")
        }
        if (!target.exists()) return FileDeleteOutcome(false, "Unable to delete ${target.name}")
        val store = trashStore()
            ?: return run {
                val ok = if (target.isDirectory) target.deleteRecursively() else target.delete()
                FileDeleteOutcome(ok, if (ok) "Deleted ${target.name}" else "Unable to delete ${target.name}")
            }
        val moved = store.moveToTrash(listOf(target))
        val ok = moved.deletedCount > 0
        return FileDeleteOutcome(
            success = ok,
            message = if (ok) "Deleted ${target.name}" else "Unable to delete ${target.name}",
            undoToken = moved.token,
            undoWindowMs = if (moved.token != null) FileTrashStore.UNDO_WINDOW_MS else 0L,
            replacedPreviousUndo = true,
        )
    }

    /** F56 / Anvil A-037: delete several selected paths as one latest-only undo batch. */
    fun deletePathsWithUndo(relativePaths: List<String>): FileDeleteOutcome {
        if (relativePaths.isEmpty()) return FileDeleteOutcome(false, "Select a file or folder to delete")
        val resolved = ArrayList<File>(relativePaths.size)
        for (relativePath in relativePaths) {
            val target = resolve(relativePath) ?: return FileDeleteOutcome(false, "Unsafe file path")
            if (target.canonicalPath == root.canonicalPath) {
                return FileDeleteOutcome(false, "Cannot delete server root")
            }
            if (!target.exists()) return FileDeleteOutcome(false, "Unable to delete ${target.name}")
            if (resolved.none { it.canonicalPath == target.canonicalPath }) resolved += target
        }
        // Drop children whose parent folder is also selected so the batch count stays exact.
        val targets = resolved.filter { target ->
            resolved.none { other ->
                other !== target && target.canonicalPath.startsWith(other.canonicalPath + File.separator)
            }
        }
        val label = if (targets.size == 1) targets.single().name else "${targets.size} items"
        val store = trashStore()
            ?: return run {
                val ok = targets.all { if (it.isDirectory) it.deleteRecursively() else it.delete() }
                FileDeleteOutcome(ok, if (ok) "Deleted $label" else "Unable to delete $label")
            }
        val moved = store.moveToTrash(targets)
        val ok = moved.deletedCount == targets.size
        return FileDeleteOutcome(
            success = ok,
            message = if (ok) "Deleted $label" else "Unable to delete $label",
            undoToken = moved.token,
            undoWindowMs = if (moved.token != null) FileTrashStore.UNDO_WINDOW_MS else 0L,
            replacedPreviousUndo = true,
        )
    }

    fun delete(relativePath: String): OperationResult = deleteWithUndo(relativePath).toOperationResult()

    /** F56 / Anvil A-037: restore the latest deleted batch with collision-safe names. */
    fun undoDelete(undoToken: Long? = null): OperationResult {
        val store = trashStore() ?: return OperationResult(false, "Undo is unavailable")
        val restored = store.restore(undoToken)
        return if (restored > 0) {
            OperationResult(true, "$restored restored")
        } else {
            OperationResult(false, "Nothing to undo")
        }
    }

    fun expireUndo(undoToken: Long): Boolean = trashStore()?.expire(undoToken) ?: false

    fun discardUndo(undoToken: Long? = null) {
        val store = trashStore() ?: return
        val pendingToken = undoToken
        if (pendingToken == null) store.clearPending() else store.discard(pendingToken)
    }

    /** F56 / Anvil A-037: copy a file or folder into another folder inside the server root. */
    fun copy(relativePath: String, destinationParent: String, overwrite: Boolean = false): OperationResult {
        val source = resolve(relativePath) ?: return OperationResult(false, "Unsafe file path")
        if (!source.exists()) return OperationResult(false, "File does not exist")
        if (source.canonicalPath == root.canonicalPath) return OperationResult(false, "Cannot copy server root")
        val parent = resolve(destinationParent) ?: return OperationResult(false, "Unsafe destination folder")
        if (!parent.isDirectory) return OperationResult(false, "Destination folder does not exist")
        val target = File(parent, source.name).canonicalFile
        if (source.canonicalPath == target.path) return OperationResult(false, "Source and destination are the same")
        if (source.isDirectory && target.path.startsWith(source.canonicalPath + File.separator)) {
            return OperationResult(false, "Cannot copy a folder into itself")
        }
        if (target.exists() && !overwrite) return OperationResult(false, "Destination already exists: ${target.name}")
        val staged = File(parent, ".${source.name}.${java.util.UUID.randomUUID()}.part")
        return try {
            copyTree(source, staged)
            if (!replaceTarget(staged, target)) {
                staged.deleteRecursively()
                OperationResult(false, "Unable to copy ${source.name}")
            } else {
                OperationResult(true, "Copied ${source.name}")
            }
        } catch (error: Exception) {
            staged.deleteRecursively()
            OperationResult(false, error.message ?: "Copy failed")
        }
    }

    /** F56 / Anvil A-037: move a file or folder into another folder inside the server root. */
    fun move(relativePath: String, destinationParent: String, overwrite: Boolean = false): OperationResult {
        val source = resolve(relativePath) ?: return OperationResult(false, "Unsafe file path")
        if (!source.exists()) return OperationResult(false, "File does not exist")
        if (source.canonicalPath == root.canonicalPath) return OperationResult(false, "Cannot move server root")
        val parent = resolve(destinationParent) ?: return OperationResult(false, "Unsafe destination folder")
        if (!parent.isDirectory) return OperationResult(false, "Destination folder does not exist")
        val target = File(parent, source.name).canonicalFile
        if (source.canonicalPath == target.path) return OperationResult(false, "Source and destination are the same")
        if (source.isDirectory && target.path.startsWith(source.canonicalPath + File.separator)) {
            return OperationResult(false, "Cannot move a folder into itself")
        }
        if (target.exists() && !overwrite) return OperationResult(false, "Destination already exists: ${target.name}")
        return try {
            if (target.exists() && target.isDirectory) target.deleteRecursively()
            if (target.exists() && target.isFile) target.delete()
            if (source.renameTo(target)) {
                OperationResult(true, "Moved ${source.name}")
            } else {
                val staged = File(parent, ".${source.name}.${java.util.UUID.randomUUID()}.part")
                try {
                    copyTree(source, staged)
                    if (!replaceTarget(staged, target)) {
                        staged.deleteRecursively()
                        return OperationResult(false, "Unable to move ${source.name}")
                    }
                    source.deleteRecursively()
                    OperationResult(true, "Moved ${source.name}")
                } catch (error: Exception) {
                    staged.deleteRecursively()
                    OperationResult(false, error.message ?: "Move failed")
                }
            }
        } catch (error: Exception) {
            OperationResult(false, error.message ?: "Move failed")
        }
    }

    /**
     * F56 / Anvil: paste copied (or cut/moved) paths into a destination folder.
     * Existing destination names and self/child destinations are skipped, never overwritten.
     */
    fun findPasteConflicts(relativePaths: List<String>, destinationParent: String): List<String> {
        val parent = resolve(destinationParent)?.takeIf { it.isDirectory } ?: return emptyList()
        val resolved = relativePaths.mapNotNull { resolve(it)?.takeIf { file -> file.exists() } }
            .distinctBy { it.canonicalPath }
        val sources = resolved.filter { source ->
            resolved.none { other ->
                other !== source && source.canonicalPath.startsWith(other.canonicalPath + File.separator)
            }
        }
        return sources.map { File(parent, it.name) }.filter { it.exists() }.map { it.name }.sorted()
    }

    fun pastePaths(
        relativePaths: List<String>,
        destinationParent: String,
        move: Boolean,
        conflictPolicy: FileConflictPolicy = FileConflictPolicy.SKIP,
    ): OperationResult {
        if (relativePaths.isEmpty()) return OperationResult(false, "Clipboard is empty")
        val parent = resolve(destinationParent) ?: return OperationResult(false, "Unsafe destination folder")
        if (!parent.isDirectory) return OperationResult(false, "Destination folder does not exist")
        val resolved = ArrayList<File>()
        for (relativePath in relativePaths) {
            val source = resolve(relativePath) ?: return OperationResult(false, "Unsafe file path")
            if (!source.exists()) return OperationResult(false, "File does not exist: ${source.name}")
            if (source.canonicalPath == root.canonicalPath) return OperationResult(false, "Cannot paste server root")
            if (resolved.none { it.canonicalPath == source.canonicalPath }) resolved += source
        }
        // Selecting both a folder and its child pastes the folder once.
        val sources = resolved.filter { source ->
            resolved.none { other ->
                other !== source && source.canonicalPath.startsWith(other.canonicalPath + File.separator)
            }
        }
        var done = 0
        var skipped = 0
        var failed = 0
        for (source in sources) {
            val relativePath = source.relativeTo(root.canonicalFile).invariantSeparatorsPath
            val overwrite = conflictPolicy == FileConflictPolicy.REPLACE
            val result = if (move) move(relativePath, destinationParent, overwrite) else copy(relativePath, destinationParent, overwrite)
            when {
                result.success -> done++
                result.message.startsWith("Destination already exists:") ||
                    result.message == "Source and destination are the same" ||
                    result.message.startsWith("Cannot copy a folder into itself") ||
                    result.message.startsWith("Cannot move a folder into itself") -> skipped++
                else -> failed++
            }
        }
        val verb = if (move) "moved" else "copied"
        if (done == 0) {
            val details = buildList {
                if (skipped > 0) add("$skipped skipped")
                if (failed > 0) add("$failed failed")
            }.joinToString(", ")
            return OperationResult(
                false,
                if (details.isEmpty()) "No files $verb" else "No files $verb: $details"
            )
        }
        val message = buildString {
            append("$done $verb")
            if (skipped > 0) append(", $skipped skipped")
            if (failed > 0) append(", $failed failed")
        }
        return OperationResult(true, message)
    }

    /** F56 / Anvil A-037: compress a file or folder to a .zip beside it. */
    fun compress(relativePath: String, outputName: String? = null): OperationResult {
        val source = resolve(relativePath) ?: return OperationResult(false, "Unsafe file path")
        if (!source.exists()) return OperationResult(false, "File does not exist")
        if (source.canonicalPath == root.canonicalPath) return OperationResult(false, "Cannot compress server root")
        val parent = source.parentFile ?: return OperationResult(false, "Source has no parent folder")
        val rawName = outputName?.trim()?.takeIf { it.isNotBlank() } ?: "${source.name}.zip"
        val safeName = rawName.replace('/', '_').replace('\\', '_').trim().let {
            if (it.endsWith(".zip", ignoreCase = true)) it else "$it.zip"
        }
        if (safeName.isBlank() || safeName == ".zip") return OperationResult(false, "Enter a valid archive name")
        val target = File(parent, safeName).canonicalFile
        if (!target.path.startsWith(root.canonicalPath + File.separator)) {
            return OperationResult(false, "Unsafe destination")
        }
        if (target.exists()) return OperationResult(false, "Destination already exists: $safeName")
        val staged = File(parent, ".$safeName.${java.util.UUID.randomUUID()}.part")
        return try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(staged))).use { zip ->
                addToZip(zip, source, source.name)
            }
            moveAtomically(staged, target)
            OperationResult(true, "Compressed to $safeName")
        } catch (error: Exception) {
            staged.delete()
            OperationResult(false, error.message ?: "Compression failed")
        }
    }

    /** F56 / Anvil A-037: zip several selected files/folders (or one) into the current folder. */
    fun compressPaths(relativePaths: List<String>, destinationParent: String, outputName: String? = null): OperationResult {
        if (relativePaths.isEmpty()) return OperationResult(false, "Select files to compress")
        val parent = resolve(destinationParent) ?: return OperationResult(false, "Unsafe destination folder")
        if (!parent.isDirectory) return OperationResult(false, "Destination folder does not exist")
        val resolved = ArrayList<File>()
        for (relativePath in relativePaths) {
            val source = resolve(relativePath) ?: return OperationResult(false, "Unsafe file path")
            if (!source.exists()) return OperationResult(false, "File does not exist")
            if (source.canonicalPath == root.canonicalPath) return OperationResult(false, "Cannot compress server root")
            if (resolved.none { it.canonicalPath == source.canonicalPath }) resolved += source
        }
        val sources = resolved.filter { source ->
            resolved.none { other ->
                other !== source && source.canonicalPath.startsWith(other.canonicalPath + File.separator)
            }
        }
        val usedNames = hashSetOf<String>()
        for (source in sources) {
            if (!usedNames.add(source.name.lowercase(Locale.ROOT))) {
                return OperationResult(false, "Two selected entries have the same name: ${source.name}")
            }
        }
        val rawName = outputName?.trim()?.takeIf { it.isNotBlank() }
            ?: if (sources.size == 1) "${sources.single().name}.zip" else "archive.zip"
        val safeName = rawName.replace('/', '_').replace('\\', '_').trim().let {
            if (it.endsWith(".zip", ignoreCase = true)) it else "$it.zip"
        }
        if (safeName.isBlank() || safeName == ".zip") return OperationResult(false, "Enter a valid archive name")
        val target = File(parent, safeName).canonicalFile
        if (!target.path.startsWith(root.canonicalPath + File.separator)) {
            return OperationResult(false, "Unsafe destination")
        }
        if (target.exists()) return OperationResult(false, "Destination already exists: $safeName")
        val staged = File(parent, ".$safeName.${java.util.UUID.randomUUID()}.part")
        return try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(staged))).use { zip ->
                sources.forEach { addToZip(zip, it, it.name) }
            }
            moveAtomically(staged, target)
            OperationResult(true, "Created $safeName")
        } catch (error: Exception) {
            staged.delete()
            OperationResult(false, error.message ?: "Compression failed")
        }
    }

    /**
     * F56 / Anvil A-037: export one file directly or folders/multiple selections as a ZIP to a
     * user-chosen SAF document. Matching Anvil `U1/H0` + `U1/O.p`, single files are streamed,
     * folders and multi-selection are zipped, Anvil's internal marker files are skipped, and a
     * failed write removes the chosen document before reporting the error.
     */
    fun exportDocument(
        resolver: ContentResolver,
        destinationUri: Uri,
        relativePaths: List<String>,
        rootName: String? = null,
    ): OperationResult {
        if (relativePaths.isEmpty()) return OperationResult(false, "Select a file or folder to export")
        val sources = ArrayList<File>(relativePaths.size)
        for (relativePath in relativePaths) {
            val source = resolve(relativePath) ?: return OperationResult(false, "Unsafe file path")
            if (!source.exists()) return OperationResult(false, "File does not exist")
            if (source.canonicalPath == root.canonicalPath) {
                return OperationResult(false, "Cannot export server root")
            }
            sources += source
        }
        val zip = !(sources.size == 1 && sources.single().isFile)
        try {
            resolver.openOutputStream(destinationUri)?.use { output ->
                FileExportSupport.write(sources, output, zip, rootName)
            } ?: throw IOException("Cannot write to the chosen file")
        } catch (error: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, destinationUri) }
            return OperationResult(false, error.message ?: "Export failed")
        }
        val exportedName = runCatching { queryDisplayName(resolver, destinationUri) }
            .getOrNull()
            ?: sources.first().name
        return OperationResult(true, "Exported $exportedName")
    }

    /** F56 / Anvil A-037: extract a zip into a folder with zip-slip and conflict protection. */
    fun extract(
        zipRelativePath: String,
        destinationParent: String,
        overwrite: Boolean = false,
    ): OperationResult {
        val archiveFile = resolve(zipRelativePath) ?: return OperationResult(false, "Unsafe archive path")
        if (!archiveFile.isFile) return OperationResult(false, "Archive does not exist")
        val extension = archiveFile.extension.lowercase(Locale.ROOT)
        if (extension != "zip" && extension != "mcworld") return OperationResult(false, "Select a .zip archive")
        val destination = resolve(destinationParent) ?: return OperationResult(false, "Unsafe destination folder")
        if (!destination.isDirectory) return OperationResult(false, "Destination folder does not exist")
        return try {
            ZipFile(archiveFile).use { archive ->
                val entries = archive.entries().toList()
                if (entries.size > MAX_EXTRACT_ENTRIES) {
                    return OperationResult(false, "Archive contains too many files")
                }
                val safeTargets = mutableListOf<Pair<ZipEntry, File>>()
                for (entry in entries) {
                    val target = safeZipTarget(destination, entry.name)
                        ?: return OperationResult(false, "Archive contains an unsafe path: ${entry.name}")
                    if (target.exists() && !overwrite) {
                        return OperationResult(false, "Destination already exists: ${target.name}")
                    }
                    safeTargets += entry to target
                }
                var totalBytes = 0L
                for ((entry, target) in safeTargets) {
                    if (entry.isDirectory) {
                        if (!target.mkdirs() && !target.isDirectory) {
                            return OperationResult(false, "Unable to create folder ${target.name}")
                        }
                        continue
                    }
                    target.parentFile?.mkdirs()
                    archive.getInputStream(entry).use { input ->
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                totalBytes += read
                                if (totalBytes > MAX_EXTRACTED_BYTES) {
                                    return OperationResult(false, "Archive exceeds the extraction size limit")
                                }
                                output.write(buffer, 0, read)
                            }
                        }
                    }
                }
                OperationResult(true, "Extracted ${entries.size} item(s)")
            }
        } catch (error: Exception) {
            OperationResult(false, error.message ?: "Extraction failed")
        }
    }

    /** F56 / Anvil A-037: empty a folder with the same latest-only undo batch as delete. */
    fun clearFolderWithUndo(relativePath: String): FileDeleteOutcome {
        val folder = resolve(relativePath) ?: return FileDeleteOutcome(false, "Unsafe folder path")
        if (!folder.isDirectory) return FileDeleteOutcome(false, "Folder does not exist")
        if (folder.canonicalPath == root.canonicalPath) {
            return FileDeleteOutcome(false, "Cannot clear server root")
        }
        val children = folder.listFiles().orEmpty()
        val store = trashStore()
            ?: return run {
                if (children.isEmpty()) return@run FileDeleteOutcome(true, "Folder is already empty")
                val ok = children.all { it.deleteRecursively() }
                FileDeleteOutcome(
                    ok,
                    if (ok) "Cleared ${folder.name}" else "Unable to clear ${folder.name}",
                )
            }
        val moved = store.moveToTrash(children.toList())
        if (children.isEmpty()) {
            return FileDeleteOutcome(
                success = true,
                message = "Folder is already empty",
                replacedPreviousUndo = true,
            )
        }
        val ok = moved.deletedCount == children.size
        return FileDeleteOutcome(
            success = ok,
            message = if (ok) "Cleared ${folder.name}" else "Unable to clear ${folder.name}",
            undoToken = moved.token,
            undoWindowMs = if (moved.token != null) FileTrashStore.UNDO_WINDOW_MS else 0L,
            replacedPreviousUndo = true,
        )
    }

    /** F56 / Anvil A-037: empty a folder without deleting the folder itself. */
    fun clearFolder(relativePath: String): OperationResult =
        clearFolderWithUndo(relativePath).toOperationResult()

    private fun safeZipTarget(destination: File, rawName: String): File? {
        val normalized = rawName.replace('\\', '/').trimStart('/')
        if (normalized.isBlank()) return null
        val parts = normalized.split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.isEmpty() || parts.any { it == ".." }) return null
        val base = destination.canonicalFile
        val target = File(base, parts.joinToString(File.separator)).canonicalFile
        return target.takeIf {
            it.path == base.path || it.path.startsWith(base.path + File.separator)
        }
    }

    private fun copyTree(source: File, target: File) {
        if (source.isDirectory) {
            target.mkdirs()
            source.listFiles().orEmpty().forEach { child ->
                copyTree(child, File(target, child.name))
            }
        } else {
            target.parentFile?.mkdirs()
            FileInputStream(source).use { input ->
                FileOutputStream(target).use { output -> input.copyTo(output) }
            }
        }
    }

    private fun replaceTarget(staged: File, target: File): Boolean {
        if (target.exists()) {
            val deleted = if (target.isDirectory) target.deleteRecursively() else target.delete()
            if (!deleted && target.exists()) return false
        }
        if (staged.isFile) {
            runCatching { moveAtomically(staged, target) }.getOrElse { return false }
            return target.isFile
        }
        if (staged.renameTo(target)) return true
        return runCatching {
            copyTree(staged, target)
            staged.deleteRecursively()
            true
        }.getOrDefault(false)
    }

    fun importDocument(
        resolver: ContentResolver,
        uri: Uri,
        parentPath: String,
        conflictPolicy: FileConflictPolicy = FileConflictPolicy.SKIP,
    ): OperationResult {
        val originalName = queryDisplayName(resolver, uri) ?: "imported_file"
        val name = sanitizeImportedName(originalName)
        if (name.isBlank()) return OperationResult(false, "Selected file has an invalid name")
        val target = resolve(if (parentPath.isBlank()) name else "$parentPath/$name")
            ?: return OperationResult(false, "Unsafe import destination")
        if (target.exists()) {
            if (conflictPolicy != FileConflictPolicy.REPLACE) {
                return OperationResult(false, "A file named $name already exists")
            }
            if (target.isDirectory) return OperationResult(false, "A folder named $name already exists")
        }
        return runCatching {
            target.parentFile?.mkdirs()
            val part = File(target.parentFile, ".${target.name}.${java.util.UUID.randomUUID()}.part")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(part).use { output ->
                    copyBounded(input, output, MAX_IMPORTED_FILE_BYTES)
                    output.fd.sync()
                }
            } ?: return OperationResult(false, "Unable to open selected file")
            moveAtomically(part, target)
            OperationResult(true, "Imported $name")
        }.getOrElse { OperationResult(false, it.message ?: "Import failed") }
    }

    fun findImportConflicts(resolver: ContentResolver, uris: List<Uri>, parentPath: String): List<String> {
        val dest = resolve(parentPath)?.takeIf { it.isDirectory } ?: return emptyList()
        val names = LinkedHashSet<String>()
        for (uri in uris) {
            val originalName = queryDisplayName(resolver, uri) ?: "imported_file"
            val name = sanitizeImportedName(originalName)
            if (name.isBlank()) continue
            val target = File(dest, name)
            if (target.exists()) names += name
        }
        return names.toList()
    }

    /** F56 / Anvil: upload several phone documents into the current folder, skipping or replacing conflicts. */
    fun importDocuments(
        resolver: ContentResolver,
        uris: List<Uri>,
        parentPath: String,
        conflictPolicy: FileConflictPolicy = FileConflictPolicy.SKIP,
    ): OperationResult {
        if (uris.isEmpty()) return OperationResult(false, "Select files to import")
        val dest = resolve(parentPath) ?: return OperationResult(false, "Unsafe import destination")
        if (!dest.isDirectory) return OperationResult(false, "Import destination is not a folder")
        var added = 0
        var skipped = 0
        var failed = 0
        for (uri in uris) {
            val result = importDocument(resolver, uri, parentPath, conflictPolicy)
            when {
                result.success -> added++
                result.message.startsWith("A file named ") ||
                    result.message == "Selected file has an invalid name" -> skipped++
                else -> failed++
            }
        }
        val folderLabel = if (parentPath.isBlank()) "/server" else "/server/$parentPath"
        if (added == 0) {
            val details = buildList {
                if (skipped > 0) add("$skipped skipped")
                if (failed > 0) add("$failed failed")
            }.joinToString(", ")
            return OperationResult(
                false,
                if (details.isEmpty()) "No files added to $folderLabel" else "No files added to $folderLabel: $details"
            )
        }
        val message = buildString {
            append("$added added to $folderLabel")
            if (skipped > 0) append(", $skipped skipped")
            if (failed > 0) append(", $failed failed")
        }
        return OperationResult(true, message)
    }

    private class DocumentFileUploadNode(
        private val resolver: ContentResolver,
        private val document: DocumentFile,
    ) : FolderUploadNode {
        override val name: String? get() = document.name
        override val isDirectory: Boolean get() = document.isDirectory
        override fun children(): List<FolderUploadNode> =
            document.listFiles().map { DocumentFileUploadNode(resolver, it) }
        override fun openInput() = resolver.openInputStream(document.uri)
    }

    /** F56 / Anvil `files_add_upload_folder`: upload a picked phone folder tree into this folder. */
    fun importFolder(treeUri: Uri, parentPath: String): OperationResult {
        val context = contextProvider?.invoke()
            ?: return OperationResult(false, "Folder upload requires an Android context")
        val destination = resolve(parentPath) ?: return OperationResult(false, "Unsafe import destination")
        if (!destination.isDirectory) return OperationResult(false, "Import destination is not a folder")
        val tree = DocumentFile.fromTreeUri(context, treeUri)
            ?: return OperationResult(false, "Unable to open selected folder")
        if (!tree.isDirectory) return OperationResult(false, "Selected item is not a folder")
        val folderLabel = if (parentPath.isBlank()) "/server" else "/server/$parentPath"
        val result = FolderUploader.upload(
            source = DocumentFileUploadNode(context.contentResolver, tree),
            destinationDir = destination,
            folderLabel = folderLabel,
        )
        return OperationResult(result.success, result.message)
    }

    fun listPlugins(): List<PluginEntry> {
        val dir = File(root, "plugins").apply { mkdirs() }
        return dir.listFiles()?.filter { it.isFile && (it.name.endsWith(".jar", true) || it.name.endsWith(".jar.disabled", true)) }
            ?.sortedBy { it.name.lowercase() }
            ?.map {
                val enabled = it.name.endsWith(".jar", true)
                val base = it.name.removeSuffix(".disabled").removeSuffix(".jar")
                PluginEntry(base, it.name, it.length(), enabled, it.lastModified())
            } ?: emptyList()
    }

    fun togglePlugin(fileName: String, enable: Boolean): OperationResult {
        val pluginDir = File(root, "plugins").apply { mkdirs() }
        val source = File(pluginDir, fileName)
        if (!source.exists() || source.parentFile?.canonicalFile != pluginDir.canonicalFile) {
            return OperationResult(false, "Plugin file not found")
        }
        val targetName = when {
            enable && source.name.endsWith(".disabled") -> source.name.removeSuffix(".disabled")
            !enable && !source.name.endsWith(".disabled") -> source.name + ".disabled"
            else -> source.name
        }
        if (targetName == source.name) return OperationResult(true, "No change required")
        val backup = BackupManagerV2(root).create(backupMetadata(), "before-plugin-toggle")
        if (!backup.success) return OperationResult(false, "Plugin change cancelled: ${backup.message}")
        val target = File(pluginDir, targetName)
        if (target.exists()) return OperationResult(false, "Plugin destination already exists")
        val ok = source.renameTo(target)
        return OperationResult(ok, if (ok) "Plugin ${if (enable) "enabled" else "disabled"}; restart required" else "Unable to update plugin")
    }

    fun importPlugin(resolver: ContentResolver, uri: Uri): OperationResult {
        val displayName = queryDisplayName(resolver, uri) ?: "plugin.jar"
        if (!displayName.endsWith(".jar", true)) return OperationResult(false, "Select a .jar plugin file")
        val profile = profileProvider?.invoke() ?: return OperationResult(false, "Select the exact server profile first")
        val transaction = File(root, ".minehost/local-plugin-import/${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val source = File(transaction, "plugin.jar")
        return try {
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(source).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        check(total <= 512L * 1024 * 1024) { "Plugin JAR exceeds the safety limit" }
                        output.write(buffer, 0, count)
                    }
                }
            } ?: return OperationResult(false, "Unable to open selected plugin")
            val installed = InstalledEngineVersionRepository.read(root)
            val installer = PluginInstaller(createBackup = { reason -> BackupManagerV2(root).create(backupMetadata(), reason) })
            when (val result = installer.installLocal(
                LocalPluginInstallRequest(
                    serverUuid = profile.id,
                    engineId = profile.engineId,
                    engineVersionId = profile.engineVersionId,
                    minecraftVersion = profile.bedrockVersion,
                    javaVersion = installed?.runtimeJavaVersion ?: 17,
                    serverDirectory = root,
                    sourceJar = source,
                ),
            )) {
                is PluginInstallResult.Success -> OperationResult(true, result.message)
                is PluginInstallResult.PendingVerification -> OperationResult(false, result.message + " Start the exact server and verify its real startup logs before MineHost marks this plugin installed.")
                is PluginInstallResult.Failure -> OperationResult(false, result.message)
            }
        } catch (error: Throwable) {
            OperationResult(false, error.message ?: "Plugin import failed")
        } finally {
            transaction.deleteRecursively()
        }
    }

    // ---- Datapacks -------------------------------------------------------------
    //
    // Datapacks live in the world's own folder, not the server root, so the level name from
    // server.properties is what locates them. The installer owns the staged-write and
    // path-safety rules; this service supplies the per-server root and level name.

    private fun datapackInstaller(): DatapackInstaller {
        val levelName = readProperties().levelName
        return DatapackInstaller(
            serverRootProvider = { root },
            levelNameProvider = { levelName },
        )
    }

    fun listDatapacks(): List<com.example.server.datapack.DatapackEntry> = datapackInstaller().listDatapacks()

    fun importDatapack(resolver: ContentResolver, uri: Uri): OperationResult = datapackInstaller().importDatapack(resolver, uri)

    fun setDatapackEnabled(fileName: String, enabled: Boolean): OperationResult =
        datapackInstaller().setEnabled(fileName, enabled)

    fun deleteDatapack(fileName: String): OperationResult = datapackInstaller().deleteDatapack(fileName)

    /** Regenerates and installs the first-join welcome pack into this server's world. */
    fun installWelcomeDatapack(): OperationResult = datapackInstaller().installWelcomePack()

    private fun isJavaProfile(): Boolean {
        val profile = profileProvider?.invoke()
        if (profile != null) {
            return profile.edition == ServerEdition.JAVA || TemplateRegistry.isJavaEditionEngine(profile.engineId)
        }
        val installed = InstalledEngineVersionRepository.read(root)
        if (installed != null) {
            return TemplateRegistry.isJavaEditionEngine(installed.engineId)
        }
        val profileFile = File(root, ".minehost/profile.json")
        if (profileFile.isFile) {
            runCatching {
                val json = JSONObject(profileFile.readText())
                val edition = json.optString("edition")
                val engineId = json.optString("engineId")
                if (edition.equals("JAVA", ignoreCase = true) || TemplateRegistry.isJavaEditionEngine(engineId)) return true
            }
        }
        return false
    }

    fun readProperties(): ServerSettingsState {
        val file = File(root, "server.properties")
        val p = Properties()
        if (file.exists()) runCatching { file.inputStream().use(p::load) }
        val isJava = isJavaProfile()
        val onlineModeVal = if (isJava || p.containsKey("online-mode")) {
            val raw = p.getProperty("online-mode", "true").trim()
            raw.equals("true", ignoreCase = true)
        } else {
            val raw = p.getProperty("xbox-auth", "on").trim()
            raw.equals("on", ignoreCase = true) || raw.equals("true", ignoreCase = true)
        }
        return ServerSettingsState(
            serverName = p.getProperty("motd", if (isJava) "A MineHost Java Server" else "Local Bedrock Server").ifBlank { if (isJava) "A MineHost Java Server" else "Local Bedrock Server" },
            gameMode = p.getProperty("gamemode", "survival"),
            difficulty = p.getProperty("difficulty", "normal"),
            maxPlayers = p.getProperty("max-players", "10").toIntOrNull()?.coerceIn(1, 100) ?: 10,
            whitelistEnabled = p.getProperty("white-list", "off").equals("on", true) || p.getProperty("white-list", "false").toBoolean() || p.getProperty("white-list", "off").equals("true", true),
            onlineMode = onlineModeVal,
            viewDistance = p.getProperty("view-distance", "8").toIntOrNull()?.coerceIn(2, 32) ?: 8,
            simulationDistance = p.getProperty("simulation-distance", "8").toIntOrNull()?.coerceIn(2, 32) ?: 8,
            hardcore = p.getProperty("hardcore", "false").toBoolean(),
            port = p.getProperty("server-port", if (isJava) "25565" else "19132").toIntOrNull()?.coerceIn(1024, 65535) ?: (if (isJava) 25565 else 19132),
            levelName = p.getProperty("level-name", "world").ifBlank { "world" }
        )
    }

    fun writeProperties(settings: ServerSettingsState): OperationResult {
        val file = File(root, "server.properties")
        val p = Properties()
        if (file.exists()) runCatching { file.inputStream().use(p::load) }
        val isJava = isJavaProfile()
        p["motd"] = settings.serverName
        p["gamemode"] = settings.gameMode
        p["difficulty"] = settings.difficulty
        p["max-players"] = settings.maxPlayers.toString()
        p["view-distance"] = settings.viewDistance.toString()
        p["simulation-distance"] = settings.simulationDistance.toString()
        p["server-port"] = settings.port.toString()
        p["server-ip"] = "0.0.0.0"
        p["level-name"] = settings.levelName
        if (isJava) {
            p["white-list"] = if (settings.whitelistEnabled) "true" else "false"
            p["online-mode"] = if (settings.onlineMode) "true" else "false"
            p["hardcore"] = if (settings.hardcore) "true" else "false"
            p.remove("xbox-auth")
        } else {
            p["white-list"] = if (settings.whitelistEnabled) "on" else "off"
            p["xbox-auth"] = if (settings.onlineMode) "on" else "off"
            p.remove("hardcore")
        }
        return runCatching {
            file.parentFile?.mkdirs()
            val part = File(file.parentFile, ".server.properties.${java.util.UUID.randomUUID()}.part")
            FileOutputStream(part).use { output ->
                p.store(output, "MineHost server settings")
                output.fd.sync()
            }
            moveAtomically(part, file)
            OperationResult(true, "Server settings saved")
        }.getOrElse { OperationResult(false, it.message ?: "Unable to save settings") }
    }

    fun listBackups(): List<BackupEntry> {
        val dir = File(root, "backups").apply { mkdirs() }
        return dir.listFiles()?.filter { it.isFile && it.extension.equals("zip", true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                val sidecar = BackupMetadataSupport.readSidecar(file)
                val displayName = sidecar?.driveName ?: file.name
                BackupEntry(file.name, file.length(), file.lastModified(), file.absolutePath, displayName, sidecar?.trigger)
            }
            ?: emptyList()
    }

    fun createBackup(): OperationResult = createBackup("manual")

    fun createBackup(reason: String, customName: String? = null): OperationResult =
        BackupManagerV2(root).create(backupMetadata(), reason, customName = customName)

    fun restoreBackup(fileName: String): OperationResult {
        val backup = File(File(root, "backups"), fileName)
        if (!backup.isFile) return OperationResult(false, "Backup not found")
        return BackupManagerV2(root).restore(backup, backupMetadata())
    }

    fun deleteBackup(fileName: String): OperationResult = BackupManagerV2(root).delete(fileName)

    fun renameBackup(fileName: String, newName: String): OperationResult =
        BackupManagerV2(root).rename(fileName, newName)

    private fun backupMetadata(): BackupManagerV2.Metadata {
        val profile = profileProvider?.invoke()
        val installed = InstalledEngineVersionRepository.read(root)
        val local = runCatching {
            val file = File(root, ".minehost/profile.json")
            if (file.isFile) JSONObject(file.readText()) else null
        }.getOrNull()
        return BackupManagerV2.Metadata(
            serverUuid = profile?.id ?: local?.optString("id")?.takeIf(String::isNotBlank) ?: root.name,
            engineId = profile?.engineId ?: local?.optString("engineId").orEmpty().ifBlank { installed?.engineId ?: "unknown" },
            engineVersionId = profile?.engineVersionId ?: local?.optString("engineVersionId").orEmpty().ifBlank { installed?.versionId ?: "unknown" },
            javaVersion = installed?.runtimeJavaVersion ?: 17,
            levelName = profile?.levelName ?: readProperties().levelName,
            backupUid = profile?.backupUid
                ?: local?.optString("backupUid")?.takeIf(String::isNotBlank),
            serverName = profile?.name
                ?: local?.optString("name")?.takeIf(String::isNotBlank)
                ?: readProperties().serverName,
        )
    }

    fun cleanAbandonedTransactions(): OperationResult {
        val context = contextProvider?.invoke()
            ?: return OperationResult(false, "Android context is unavailable")
        val recovery = WorldManagerV2(context, root) { OperationResult(true, "") }
            .cleanAbandonedTransactions()
        return if (recovery.success) {
            OperationResult(true, recovery.messages.joinToString().ifBlank { "World import recovery is clear" })
        } else {
            OperationResult(
                false,
                "World import recovery requires attention: ${recovery.blockedTransactions.joinToString()}",
            )
        }
    }

    fun listWorlds(activeLevelName: String): List<WorldEntry> {
        val context = contextProvider?.invoke() ?: return emptyList()
        val manager = WorldManagerV2(context, root) { OperationResult(true, "") }
        
        val dimensionFolders = setOf("nether", "the_end", "dim-1", "dim1")
        
        val candidates = buildList {
            File(root, "worlds").takeIf { it.isDirectory }?.listFiles()?.filter { 
                it.isDirectory && it.name.lowercase() !in dimensionFolders 
            }?.let(::addAll)
            
            root.listFiles()?.filter { 
                it.isDirectory && 
                it.name.lowercase() !in dimensionFolders &&
                (it.name.equals("world", true) || it.name.startsWith("world_") || it.name.equals(activeLevelName, true)) 
            }?.let(::addAll)
        }.distinctBy { it.canonicalPath }
        
        return candidates.filter { manager.isValidWorld(it) }
            .sortedBy { it.name.lowercase() }
            .map {
                WorldEntry(it.name, it.absolutePath, directorySize(it), it.lastModified(), it.name.equals(activeLevelName, true))
            }
    }

    fun prepareWorldImport(resolver: ContentResolver, uri: Uri, onProgress: (WorldManagerV2.ImportProgress) -> Unit = {}): Result<WorldManagerV2.WorldImportPreview> {
        val displayName = queryDisplayName(resolver, uri) ?: "world.mcworld"
        val context = contextProvider?.invoke() ?: return Result.failure(Exception("Context missing"))
        return WorldManagerV2(context, root) { reason -> BackupManagerV2(root).create(backupMetadata(), reason) }
            .prepareArchive(resolver, uri, displayName, profileProvider?.invoke()?.id ?: "unknown", onProgress)
    }

    fun prepareWorldFolderImport(treeUri: Uri, onProgress: (WorldManagerV2.ImportProgress) -> Unit = {}): Result<WorldManagerV2.WorldImportPreview> {
        val context = contextProvider?.invoke() ?: return Result.failure(Exception("Context missing"))
        return WorldManagerV2(context, root) { reason -> BackupManagerV2(root).create(backupMetadata(), reason) }
            .prepareFolder(treeUri, profileProvider?.invoke()?.id ?: "unknown", onProgress)
    }

    fun finalizeWorldImport(preview: WorldManagerV2.WorldImportPreview, mode: WorldManagerV2.ImportMode, finalName: String, selectedWorldName: String? = null, onProgress: (WorldManagerV2.ImportProgress) -> Unit = {}): OperationResult {
        val context = contextProvider?.invoke() ?: return OperationResult(false, "Context missing")
        return WorldManagerV2(context, root) { reason -> BackupManagerV2(root).create(backupMetadata(), reason) }
            .finalizeImport(preview, mode, finalName, selectedWorldName, onProgress)
    }

    fun importWorldZip(resolver: ContentResolver, uri: Uri): OperationResult {
        val displayName = queryDisplayName(resolver, uri) ?: "world.mcworld"
        val context = contextProvider?.invoke()
            ?: return OperationResult(false, "World Import v2 requires an Android context")
        return WorldManagerV2(
            context = context,
            serverRoot = root,
            createSafetyBackup = { reason -> BackupManagerV2(root).create(backupMetadata(), reason) },
        ).importArchive(
            resolver = resolver,
            uri = uri,
            displayName = displayName,
            mode = WorldManagerV2.ImportMode.IMPORT_AS_ANOTHER,
        )
    }

    fun importWorldFolder(treeUri: Uri, replaceActive: Boolean = false): OperationResult {
        val context = contextProvider?.invoke()
            ?: return OperationResult(false, "World Import v2 requires an Android context")
        return WorldManagerV2(context, root) { reason -> BackupManagerV2(root).create(backupMetadata(), reason) }
            .importFolder(
                treeUri = treeUri,
                mode = if (replaceActive) WorldManagerV2.ImportMode.REPLACE_ACTIVE else WorldManagerV2.ImportMode.IMPORT_AS_ANOTHER,
            )
    }

    fun exportWorld(resolver: ContentResolver, worldName: String, destination: Uri): OperationResult {
        val context = contextProvider?.invoke()
            ?: return OperationResult(false, "World Export v2 requires an Android context")
        return WorldManagerV2(context, root) { reason -> BackupManagerV2(root).create(backupMetadata(), reason) }
            .exportWorld(resolver, worldName, destination)
    }

    fun renameWorld(oldName: String, newName: String): OperationResult {
        val context = contextProvider?.invoke() ?: return OperationResult(false, "World Manager v2 requires an Android context")
        return WorldManagerV2(context, root) { reason -> BackupManagerV2(root).create(backupMetadata(), reason) }
            .renameWorld(oldName, newName)
    }

    fun duplicateWorld(worldName: String, requestedName: String? = null): OperationResult {
        val context = contextProvider?.invoke() ?: return OperationResult(false, "World Manager v2 requires an Android context")
        return WorldManagerV2(context, root) { reason -> BackupManagerV2(root).create(backupMetadata(), reason) }
            .duplicateWorld(worldName, requestedName)
    }

    fun deleteWorld(worldName: String): OperationResult {
        val context = contextProvider?.invoke() ?: return OperationResult(false, "World Manager v2 requires an Android context")
        return WorldManagerV2(context, root) { reason -> BackupManagerV2(root).create(backupMetadata(), reason) }
            .deleteWorld(worldName)
    }

    fun setActiveWorld(worldName: String): OperationResult {
        val context = contextProvider?.invoke() ?: return OperationResult(false, "World Manager v2 requires an Android context")
        val result = WorldManagerV2(context, root) { reason -> BackupManagerV2(root).create(backupMetadata(), reason) }
            .setActiveWorld(worldName)
        
        if (result.success) {
            val settings = readProperties()
            val profile = readLocalServerProfile(context)
            if (profile != null) {
                saveLocalServerProfile(
                    settings = settings,
                    templateId = profile.templateId,
                    engineVersionId = profile.engineVersionId,
                    bedrockVersion = profile.bedrockVersion,
                    iconPath = profile.iconPath
                )
            }
        }
        return result
    }

    fun directorySize(file: File = root): Long {
        val stack = java.util.ArrayDeque<File>()
        stack.push(file)
        var total = 0L
        val visited = mutableSetOf<String>()

        while (stack.isNotEmpty()) {
            val current = stack.pop()
            val path = try { current.canonicalPath } catch (e: Exception) { current.absolutePath }
            if (!visited.add(path)) continue

            if (current.isFile) {
                total += current.length()
            } else if (current.isDirectory) {
                // Don't follow symlinks for size calculation to avoid loops and double counting
                if (!java.nio.file.Files.isSymbolicLink(current.toPath())) {
                    current.listFiles()?.forEach { stack.push(it) }
                }
            }
        }
        return total
    }

    fun hasLocalServerProfile(): Boolean =
        File(root, ".minehost/profile.json").isFile || File(root, ".minehost/profile.properties").isFile

    fun saveLocalServerProfile(
        settings: ServerSettingsState,
        templateId: String,
        engineVersionId: String,
        bedrockVersion: String,
        iconPath: String?
    ): OperationResult {
        val dir = File(root, ".minehost").apply { mkdirs() }
        val file = File(dir, "profile.json")
        val existing = runCatching { if (file.isFile) JSONObject(file.readText()) else JSONObject() }.getOrDefault(JSONObject())
        val profile = profileProvider?.invoke()
        val obj = existing.apply {
            profile?.let {
                put("id", it.id)
                put("serverDirectory", it.serverDirectory)
                put("port", it.port)
                put("memoryMb", it.memoryMb)
                put("maxPlayers", it.maxPlayers)
                put("onlineMode", it.onlineMode)
                put("autoRestart", it.autoRestart)
                put("autoBackup", it.autoBackup)
            }
            put("name", settings.serverName)
            put("engineId", templateId)
            put("engineVersionId", engineVersionId)
            put("bedrockVersion", bedrockVersion)
            put("levelName", settings.levelName)
            put("iconPath", iconPath)
            if (!has("createdAt")) put("createdAt", System.currentTimeMillis())
            put("updatedAt", System.currentTimeMillis())
        }
        return when (val result = AtomicJsonFileStore(file).save(obj.toString(2))) {
            is StorageResult.Success -> OperationResult(true, "Profile saved")
            else -> OperationResult(false, "Unable to save profile metadata")
        }
    }

    fun readLocalServerProfile(context: android.content.Context): LocalServerProfile? {
        val file = File(root, ".minehost/profile.json")
        if (!file.exists()) {
            // Check legacy properties
            val legacyFile = File(root, ".minehost/profile.properties")
            if (legacyFile.exists()) return readLegacyProfile(context, legacyFile)
            return null
        }
        
        return runCatching {
            val json = JSONObject(file.readText())
            val templateId = json.getString("engineId")
            val engineVersionId = json.getString("engineVersionId")
            val bedrockVersion = json.getString("bedrockVersion")

            LocalServerProfile(
                created = true,
                serverName = json.getString("name"),
                templateId = templateId,
                engineVersionId = engineVersionId,
                bedrockVersion = bedrockVersion,
                levelName = json.getString("levelName"),
                iconPath = if (json.isNull("iconPath")) null else json.getString("iconPath"),
                createdAt = json.getLong("createdAt")
            )
        }.getOrNull()
    }

    private fun readLegacyProfile(context: android.content.Context, file: File): LocalServerProfile? {
        val p = Properties()
        runCatching { file.inputStream().use(p::load) }.getOrNull() ?: return null

        val templateId = p.getProperty("templateId", "")
        val engineVersionId = p.getProperty("engineVersionId", "")
        val bedrockVersion = p.getProperty("bedrockVersion", "")

        return LocalServerProfile(
            created = p.getProperty("created", "false").toBoolean(),
            serverName = p.getProperty("serverName", "Local Bedrock Server"),
            templateId = templateId,
            engineVersionId = engineVersionId,
            bedrockVersion = bedrockVersion,
            levelName = p.getProperty("levelName", "world"),
            iconPath = p.getProperty("iconPath").takeIf { it.isNotBlank() },
            createdAt = p.getProperty("createdAt", "0").toLongOrNull() ?: 0L
        )
    }

    fun saveServerIcon(resolver: ContentResolver, uri: Uri): OperationResult {
        val dir = File(root, ".minehost").apply { mkdirs() }
        val target = File(dir, "server-card-icon") // Internal name without extension for simplicity, or we can keep it
        return runCatching {
            val part = File(dir, ".server-card-icon.${java.util.UUID.randomUUID()}.part")
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(part).use { output ->
                    copyBounded(input, output, 20L * 1024 * 1024)
                    output.fd.sync()
                }
            } ?: return OperationResult(false, "Unable to open selected icon")
            moveAtomically(part, target)
            OperationResult(true, target.absolutePath)
        }.getOrElse { OperationResult(false, it.message ?: "Icon save failed") }
    }

    private fun sanitizeImportedName(value: String): String = value.trim()
        .replace(Regex("""[^A-Za-z0-9_. ()\[\]-]"""), "_")
        .trim('.', ' ')
        .take(160)

    private fun copyBounded(input: java.io.InputStream, output: java.io.OutputStream, maxBytes: Long) {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            check(total <= maxBytes) { "Selected file exceeds the safety limit" }
            output.write(buffer, 0, read)
        }
    }

    private fun atomicWrite(target: File, bytes: ByteArray) {
        val part = File(target.parentFile, ".${target.name}.${java.util.UUID.randomUUID()}.part")
        FileOutputStream(part).use { output ->
            output.write(bytes)
            output.fd.sync()
        }
        moveAtomically(part, target)
    }

    private fun moveAtomically(source: File, target: File) {
        try {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: Throwable) {
            Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        check(target.isFile) { "Atomic file installation failed" }
    }

    private fun addToZip(zip: ZipOutputStream, source: File, entryName: String) {
        if (source.isDirectory) {
            val children = source.listFiles()
            if (children.isNullOrEmpty()) {
                zip.putNextEntry(ZipEntry("$entryName/"))
                zip.closeEntry()
            } else children.forEach { addToZip(zip, it, "$entryName/${it.name}") }
        } else {
            zip.putNextEntry(ZipEntry(entryName))
            FileInputStream(source).use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        var cursor: Cursor? = null
        return try {
            cursor = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) cursor.getString(0) else uri.lastPathSegment?.substringAfterLast('/')
        } finally {
            cursor?.close()
        }
    }
    private companion object {
        const val MAX_IMPORTED_FILE_BYTES = 512L * 1024 * 1024
        const val MAX_EXTRACTED_BYTES = 2L * 1024 * 1024 * 1024
        const val MAX_EXTRACT_ENTRIES = 10_000
        const val DEFAULT_PREVIEW_TEXT_BYTES = 512 * 1024
        const val LOG_TAIL_PREVIEW_BYTES = 512 * 1024
        const val DEFAULT_PREVIEW_BINARY_BYTES = 512
        const val MAX_PREVIEW_IMAGE_BYTES = 25L * 1024 * 1024
        val TEXT_PREVIEW_EXTENSIONS = setOf(
            "txt", "yml", "yaml", "json", "json5", "properties", "conf", "cfg", "log", "ini",
            "md", "xml", "csv", "toml", "mcmeta", "lang", "mcfunction", "sh", "bat", "cmd",
            "java", "kt", "kts", "js", "ts", "html", "htm", "css", "sql", "gradle", "env",
            "gitignore",
        )
        val IMAGE_PREVIEW_EXTENSIONS = setOf("png", "jpg", "jpeg", "gif", "webp", "bmp")
    }

}