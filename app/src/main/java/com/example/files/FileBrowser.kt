package com.example.files

import java.io.File
import java.util.Locale

enum class FileSortMode {
    NAME,
    DATE,
    SIZE,
}

/**
 * Pure file-browser filtering/sorting used by the File Manager.
 *
 * Mirrors the Anvil Files screen semantics:
 * - directories always sort before files;
 * - NAME is case-insensitive ascending;
 * - DATE is newest first;
 * - SIZE is largest first, using recursive directory sizes;
 * - ties fall back to case-insensitive name ascending;
 * - a blank query returns the current directory listing;
 * - a non-blank query filters names case-insensitively, and only walks
 *   descendants when subfolders is enabled.
 */
object FileBrowser {
    fun browse(
        baseDirectory: File,
        currentEntries: List<File>,
        query: String,
        sort: FileSortMode,
        subfolders: Boolean,
    ): List<File> {
        val filtered = when {
            query.isBlank() -> currentEntries
            subfolders -> searchRecursive(baseDirectory, query)
            else -> currentEntries.filter { it.name.contains(query, ignoreCase = true) }
        }
        return sort(filtered, sort)
    }

    fun sort(files: List<File>, mode: FileSortMode): List<File> {
        val sizeCache = mutableMapOf<String, Long>()
        val nameComparator = Comparator<File> { left, right ->
            left.name.lowercase(Locale.ROOT).compareTo(right.name.lowercase(Locale.ROOT))
        }
        val modeComparator = when (mode) {
            FileSortMode.NAME -> nameComparator
            FileSortMode.DATE -> Comparator<File> { left, right ->
                val byDate = right.lastModified().compareTo(left.lastModified())
                if (byDate != 0) byDate else nameComparator.compare(left, right)
            }
            FileSortMode.SIZE -> Comparator<File> { left, right ->
                val leftSize = effectiveSize(left, sizeCache)
                val rightSize = effectiveSize(right, sizeCache)
                val bySize = rightSize.compareTo(leftSize)
                if (bySize != 0) bySize else nameComparator.compare(left, right)
            }
        }
        val directoryFirst = Comparator<File> { left, right ->
            when {
                left.isDirectory == right.isDirectory -> 0
                left.isDirectory -> -1
                else -> 1
            }
        }
        return files.sortedWith(directoryFirst.then(modeComparator))
    }

    fun searchRecursive(baseDirectory: File, query: String): List<File> {
        if (query.isBlank()) return emptyList()
        val results = mutableListOf<File>()
        val visited = mutableSetOf<String>()
        fun walk(directory: File) {
            val canonical = runCatching { directory.canonicalPath }.getOrElse { directory.absolutePath }
            if (!visited.add(canonical)) return
            val children = directory.listFiles() ?: return
            for (child in children) {
                if (child.name.contains(query, ignoreCase = true)) results.add(child)
                if (child.isDirectory) walk(child)
            }
        }
        walk(baseDirectory)
        return results
    }

    /** Direct-child count for a directory, matching Anvil's folder row (`1 item` / `N items`). */
    fun itemCount(directory: File): Int =
        if (directory.isDirectory) directory.listFiles()?.size ?: 0 else 0

    fun itemCountLabel(count: Int): String = if (count == 1) "1 item" else "$count items"

    fun effectiveSize(file: File, cache: MutableMap<String, Long> = mutableMapOf()): Long {
        if (!file.isDirectory) return if (file.isFile) file.length() else 0L
        val key = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
        return cache.getOrPut(key) { directorySize(file, mutableSetOf()) }
    }

    private fun directorySize(directory: File, visited: MutableSet<String>): Long {
        val canonical = runCatching { directory.canonicalPath }.getOrElse { directory.absolutePath }
        if (!visited.add(canonical)) return 0L
        val children = directory.listFiles() ?: return 0L
        var total = 0L
        for (child in children) {
            total += when {
                child.isDirectory -> directorySize(child, visited)
                child.isFile -> child.length()
                else -> 0L
            }
        }
        return total
    }
}
