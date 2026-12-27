package com.example.files

import com.example.server.FileInfo
import java.util.Locale

/** Visual icon/category mapping recovered from Anvil's FilesAdapter (U1/i). */
/** Result of the recursive details measurement (U1/O.l semantics). */
data class FileMeasure(
    val totalSize: Long,
    val fileCount: Int,
)

enum class FileVisualKind {
    SELECTED,
    SERVER_JAR,
    FOLDER,
    ARCHIVE,
    IMAGE,
    CONFIG,
    LIBRARY,
    DEFAULT,
}

/** Pure file presentation rules recovered from Anvil-MC's files adapter and helper methods. */
object FilePresentation {
    private val imageRowExts = setOf("png", "jpg", "jpeg", "webp")
    private val archiveExts = setOf("mcworld", "zip")
    private val configTypeExts = setOf("json5", "yaml", "yml", "toml", "conf", "cfg", "ini", "properties")
    private val configIconExts = configTypeExts + setOf("json", "mcmeta")
    private val libraryExts = setOf("jar", "so", "pid", "lck", "dat", "lock")
    private val textTypeExts = setOf("txt", "lang", "csv", "md", "mcfunction")

    /** Anvil's editable text set (U1/FilePreviewFragment y0); log is in the set but read-only. */
    private val editableTextExts = setOf(
        "json", "txt", "log", "properties", "toml", "yml", "yaml", "cfg", "conf", "ini",
        "json5", "mcmeta", "mcfunction", "lang", "md", "csv",
    )
    private val readOnlyTextExts = setOf("log")

    private val extractableArchiveExts = setOf("zip", "mcworld")

    fun extension(name: String): String =
        name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun isLogGzip(name: String): Boolean =
        name.lowercase(Locale.ROOT).endsWith(".log.gz")

    fun isImageName(name: String): Boolean = extension(name) in imageRowExts

    /** True when the Anvil preview screen allows entering edit mode for this file name. */
    fun isEditableTextFile(name: String): Boolean {
        if (isLogGzip(name)) return false
        val ext = extension(name)
        return ext in editableTextExts && ext !in readOnlyTextExts
    }

    fun isReadOnlyTextFile(name: String): Boolean =
        isLogGzip(name) || extension(name) in readOnlyTextExts

    fun isExtractableArchive(name: String): Boolean =
        extension(name) in extractableArchiveExts

    /** True when the preview screen can render this file (text, gzipped log, or row image). */
    fun isPreviewableFile(name: String): Boolean =
        isLogGzip(name) || extension(name) in editableTextExts || extension(name) in imageRowExts || extension(name) in setOf("gif", "bmp")

    /**
     * Server jars are jars stored at the server root; jars inside plugins/ or libraries are
     * library entries. MineHost does not expose Anvil's internal jar list, so root-level jars
     * are treated as the server's jar and get the recovered confirmation before opening.
     */
    fun isServerJar(file: FileInfo): Boolean =
        !file.isDirectory && extension(file.name) == "jar" && !file.relativePath.contains('/')

    /** Subtitle type label recovered from FilesAdapter.n(). */
    fun fileTypeLabel(name: String): String {
        val ext = extension(name)
        return when {
            ext in archiveExts -> "Archive"
            ext in imageRowExts -> "Image"
            ext in configTypeExts -> "Config"
            ext in textTypeExts -> "Text"
            ext == "log" -> "Log"
            ext == "gz" -> if (isLogGzip(name)) "Log" else "Archive"
            ext == "jar" -> "Executable"
            ext == "so" -> "Library"
            ext == "json" || ext == "mcmeta" -> "JSON"
            else -> "File"
        }
    }

    /** Icon/category mapping recovered from FilesAdapter.m(). */
    fun visualKind(file: FileInfo, selected: Boolean = false): FileVisualKind {
        if (selected) return FileVisualKind.SELECTED
        if (isServerJar(file)) return FileVisualKind.SERVER_JAR
        if (file.isDirectory) return FileVisualKind.FOLDER
        return when (extension(file.name)) {
            in archiveExts -> FileVisualKind.ARCHIVE
            in imageRowExts -> FileVisualKind.IMAGE
            in configIconExts -> FileVisualKind.CONFIG
            in libraryExts -> FileVisualKind.LIBRARY
            else -> FileVisualKind.DEFAULT
        }
    }

    /** Folder/file count label recovered from files_item_count_one / files_item_count_plural. */
    fun itemCountLabel(count: Int): String =
        if (count == 1) "1 item" else "$count items"

    /** Recursive file count label recovered from files_count_one / files_count_plural. */
    fun fileCountLabel(count: Int): String =
        if (count == 1) "1 file" else "$count files"

    /** Prefix for recursive search rows: the containing folder relative to the current folder. */
    fun searchLocationPrefix(relativePath: String, currentPath: String): String {
        val dir = relativePath.substringBeforeLast('/', "")
        if (dir.isBlank()) return ""
        val relative = when {
            currentPath.isBlank() -> dir
            dir == currentPath -> ""
            dir.startsWith("$currentPath/") -> dir.removePrefix("$currentPath/")
            else -> dir
        }
        return if (relative.isBlank()) "" else "$relative/"
    }

    /** Formats a row subtitle using the same labels and middle-dot separator as Anvil. */
    fun subtitle(
        file: FileInfo,
        formattedSize: String,
        relativeTime: String,
        queryActive: Boolean,
        currentPath: String,
    ): String {
        val base = if (file.isDirectory) {
            val detail = if (file.size > 0L) formattedSize else relativeTime
            "${itemCountLabel(file.childCount)} • $detail"
        } else {
            "$formattedSize • ${fileTypeLabel(file.name)}"
        }
        if (!queryActive) return base
        val prefix = searchLocationPrefix(file.relativePath, currentPath)
        return if (prefix.isBlank()) base else "$prefix • $base"
    }
}
