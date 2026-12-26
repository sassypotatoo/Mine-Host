package com.example.files

/** F56 / Anvil in-app file clipboard: copied or cut server paths for a later paste in another folder. */
enum class FileClipboardMode { COPY, CUT }

data class FileClipboard(
    val serverId: String,
    val mode: FileClipboardMode,
    val relativePaths: List<String>,
)
