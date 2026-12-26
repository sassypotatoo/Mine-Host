package com.example.files

/** F56 / Anvil in-app file clipboard: copied or cut server paths for a later paste in another folder. */
enum class FileClipboardMode { COPY, CUT }

data class FileClipboard(
    val serverId: String,
    val mode: FileClipboardMode,
    val relativePaths: List<String>,
)

/** Conflict choice for pasting/importing over an existing name (Anvil Replace/Skip subset). */
enum class FileConflictPolicy { SKIP, REPLACE }

data class PendingPasteConflict(
    val serverId: String,
    val destinationParent: String,
    val conflictNames: List<String>,
)

data class PendingImportConflict(
    val serverId: String,
    val conflictNames: List<String>,
)
