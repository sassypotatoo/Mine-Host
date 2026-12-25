package com.example.files

import java.io.File

/** Bounded, real preview payload for a single file inside a server directory. */
sealed interface FilePreview {
    val relativePath: String
    val name: String
    val size: Long
    val lastModified: Long

    data class Text(
        override val relativePath: String,
        override val name: String,
        override val size: Long,
        override val lastModified: Long,
        val content: String,
        val truncated: Boolean,
    ) : FilePreview

    data class Image(
        override val relativePath: String,
        override val name: String,
        override val size: Long,
        override val lastModified: Long,
        val file: File,
    ) : FilePreview

    data class Binary(
        override val relativePath: String,
        override val name: String,
        override val size: Long,
        override val lastModified: Long,
        val hexDump: String,
        val truncated: Boolean,
    ) : FilePreview
}

sealed interface FilePreviewOutcome {
    data class Success(val preview: FilePreview) : FilePreviewOutcome
    data class Failure(val message: String) : FilePreviewOutcome
}

/** Screen-facing preview state for one server file. */
data class FilePreviewState(
    val serverId: String,
    val relativePath: String,
    val loading: Boolean = true,
    val preview: FilePreview? = null,
    val error: String? = null,
)
