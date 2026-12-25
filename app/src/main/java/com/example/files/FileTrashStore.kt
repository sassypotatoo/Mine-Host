package com.example.files

import com.example.data.OperationResult
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * F56 / Anvil A-037: cache-backed, latest-only delete undo.
 *
 * Deleted entries are renamed into `<trashRoot>/<timestamp>/<index>/<name>`, matching Anvil's
 * `cacheDir/files_trash` layout. Only the most recent batch is restorable and the undo window is
 * 8 seconds; a new delete or expiry discards the previous batch.
 */
class FileTrashStore(
    private val trashRoot: File,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    data class TrashItem(val original: File, val trashed: File)

    data class Batch(val items: List<TrashItem>, val token: Long, val createdAtMs: Long)

    data class TrashBatchResult(val deletedCount: Int, val token: Long?)

    private var pending: Batch? = null
    private var nextToken: Long = 1L

    @Synchronized
    fun moveToTrash(files: List<File>): TrashBatchResult {
        clearPendingLocked()
        val timestamp = nowProvider()
        val batchDir = File(trashRoot, timestamp.toString())
        val moved = ArrayList<TrashItem>()
        var deleted = 0
        files.forEachIndexed { index, file ->
            if (!file.exists()) return@forEachIndexed
            val itemDir = File(batchDir, index.toString())
            itemDir.mkdirs()
            val target = File(itemDir, file.name)
            if (file.renameTo(target)) {
                moved += TrashItem(file, target)
                deleted++
            } else if (file.deleteRecursively()) {
                // Matches Anvil's permanent fallback when a rename into trash fails.
                deleted++
            }
        }
        if (moved.isEmpty()) {
            batchDir.deleteRecursively()
            pending = null
            return TrashBatchResult(deleted, null)
        }
        val token = nextToken++
        pending = Batch(moved, token, timestamp)
        return TrashBatchResult(deleted, token)
    }

    @Synchronized
    fun restore(token: Long?, nowMs: Long = nowProvider()): Int {
        val current = pending ?: return 0
        if (token != null && current.token != token) return 0
        if (nowMs - current.createdAtMs >= UNDO_WINDOW_MS) {
            clearPendingLocked()
            return 0
        }
        pending = null
        var restored = 0
        for (item in current.items) {
            val parent = item.original.parentFile ?: continue
            parent.mkdirs()
            val destination = if (item.original.exists()) {
                File(parent, uniqueName(parent, item.original.name, item.trashed.isDirectory))
            } else {
                item.original
            }
            if (item.trashed.renameTo(destination)) restored++
        }
        deleteBatchDirectories(current)
        return restored
    }

    @Synchronized
    fun expire(token: Long, nowMs: Long = nowProvider()): Boolean {
        val current = pending ?: return false
        if (current.token != token) return false
        if (nowMs - current.createdAtMs < UNDO_WINDOW_MS) return false
        clearPendingLocked()
        return true
    }

    @Synchronized
    fun discard(token: Long? = null): Boolean {
        val current = pending ?: return false
        if (token != null && current.token != token) return false
        clearPendingLocked()
        return true
    }

    @Synchronized
    fun clearPending() {
        clearPendingLocked()
    }

    @Synchronized
    fun clearStaleDirectories() {
        pending = null
        trashRoot.listFiles().orEmpty().forEach { it.deleteRecursively() }
    }

    private fun clearPendingLocked() {
        val current = pending ?: return
        pending = null
        deleteBatchDirectories(current)
    }

    private fun deleteBatchDirectories(batch: Batch) {
        batch.items
            .mapNotNull { it.trashed.parentFile?.parentFile }
            .toSet()
            .forEach { it.deleteRecursively() }
    }

    companion object {
        const val UNDO_WINDOW_MS = 8_000L

        private val sharedInstances = ConcurrentHashMap<String, FileTrashStore>()

        /** Shares one in-memory undo batch per trash root, like Anvil's singleton `U1/d0`. */
        fun shared(trashRoot: File): FileTrashStore {
            val key = runCatching { trashRoot.canonicalPath }.getOrElse { trashRoot.absolutePath }
            return sharedInstances.computeIfAbsent(key) {
                FileTrashStore(trashRoot).also { it.clearStaleDirectories() }
            }
        }

        /** Anvil `U1/O.n`: append ` (n)` before a file extension without overwriting. */
        fun uniqueName(dir: File, name: String, isDirectory: Boolean): String {
            if (!File(dir, name).exists()) return name
            val extensionIndex = if (isDirectory) -1 else name.lastIndexOf('.')
            val base: String
            val extension: String
            if (extensionIndex > 0 && extensionIndex < name.length - 1) {
                base = name.substring(0, extensionIndex)
                extension = name.substring(extensionIndex)
            } else {
                base = name
                extension = ""
            }
            val strippedBase = Regex("^(.*) \\((\\d+)\\)$")
                .matchEntire(base)
                ?.groupValues
                ?.get(1)
                ?: base
            var counter = 1
            while (true) {
                val candidate = "$strippedBase ($counter)$extension"
                if (!File(dir, candidate).exists()) return candidate
                counter++
            }
        }
    }
}

data class FileDeleteOutcome(
    val success: Boolean,
    val message: String,
    val undoToken: Long? = null,
    val undoWindowMs: Long = 0L,
    val replacedPreviousUndo: Boolean = false,
) {
    fun toOperationResult(): OperationResult = OperationResult(success, message)
}

data class PendingFileUndo(
    val serverId: String,
    val token: Long,
    val message: String,
    val expiresAtMs: Long,
)
