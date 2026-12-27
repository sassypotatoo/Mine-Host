package com.example.ui.screens.plugins

import com.example.data.PluginEntry
import com.example.server.ServerStatus
import java.util.Locale

enum class PluginFilter(val label: String) {
    ALL("All"),
    ENABLED("Enabled"),
    DISABLED("Off"),
}

/** Pure presentation helpers for the recovered Anvil installed-addons UI (item_installed_addon / sheet_addon_actions). */
object PluginPresentation {
    const val TITLE = "Plugins"
    const val INSTALLED_LABEL = "INSTALLED"
    const val SEARCH_HINT = "Search installed"
    const val UPLOAD_LABEL = "Upload your own plugin"
    const val NO_MATCHES = "No matches"
    const val ENABLED_SWITCH = "Enabled"
    const val ENABLED_HINT = "Off keeps the file and its settings"
    const val UPDATE_NOTE = "Not from Modrinth, so updates cannot be checked."
    const val EMPTY_TITLE = "No plugins installed"
    const val EMPTY_SUBTITLE = "Upload a compatible plugin .jar or browse the verified marketplace catalog."
    const val NO_SERVER_TITLE = "No server selected"
    const val NO_SERVER_SUBTITLE = "Open a server from the dashboard to manage its plugins."
    const val RUNNING_TITLE = "Server is running"
    const val RUNNING_SUBTITLE = "Stop the server before uploading, enabling or removing plugins."
    const val BROWSE_LABEL = "Browse marketplace"
    const val OFF_BADGE = "Off"

    fun filterPlugins(plugins: List<PluginEntry>, query: String, filter: PluginFilter): List<PluginEntry> {
        val needle = query.trim()
        return plugins.filter { plugin ->
            val matchesQuery = needle.isEmpty() ||
                plugin.name.contains(needle, ignoreCase = true) ||
                plugin.fileName.contains(needle, ignoreCase = true)
            val matchesFilter = when (filter) {
                PluginFilter.ALL -> true
                PluginFilter.ENABLED -> plugin.enabled
                PluginFilter.DISABLED -> !plugin.enabled
            }
            matchesQuery && matchesFilter
        }
    }

    fun countLabel(filter: PluginFilter, plugins: List<PluginEntry>): String {
        val count = when (filter) {
            PluginFilter.ALL -> plugins.size
            PluginFilter.ENABLED -> plugins.count { it.enabled }
            PluginFilter.DISABLED -> plugins.count { !it.enabled }
        }
        return "${filter.label} $count"
    }

    fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }

    fun subtitle(plugin: PluginEntry): String = "${plugin.fileName} • ${formatSize(plugin.sizeBytes)}"

    fun removeTitle(pluginName: String): String = "Remove $pluginName?"

    fun removeDescription(): String = "The file is deleted from the plugins folder. Its configuration folder is kept."

    fun canModify(status: ServerStatus?): Boolean =
        status != ServerStatus.ONLINE &&
            status != ServerStatus.STARTING &&
            status != ServerStatus.PREPARING &&
            status != ServerStatus.DOWNLOADING
}
