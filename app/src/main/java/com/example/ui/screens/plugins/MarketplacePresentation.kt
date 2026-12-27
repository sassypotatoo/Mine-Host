package com.example.ui.screens.plugins

import com.example.marketplace.MarketplaceCategory
import com.example.marketplace.MarketplaceItem
import com.example.plugins.CompatibilityState
import java.util.Locale

/** Pure presentation helpers for MineHost's real signed marketplace catalog using Anvil browse styling. */
object MarketplacePresentation {
    const val TITLE = "Marketplace"
    const val SUBTITLE = "Verified catalog"
    const val SELECT_SERVER_LABEL = "Install into server"
    const val NO_SERVER = "Select exact server"
    const val NO_CATALOG = "No verified catalog loaded"
    const val NO_ITEMS_TITLE = "No verified items available"
    const val NO_ITEMS_SUBTITLE = "MineHost will not invent plugins, templates, checksums, licences, or download links. Install a signed catalog before using the marketplace."
    const val SEARCH_HINT = "Search verified items"
    const val RELOAD_LABEL = "Reload catalog"
    const val COMPATIBILITY_DETAILS = "Compatibility details"
    const val COMPATIBILITY_HIDE = "Hide compatibility"

    val supportedEngines = listOf(
        "java_paper" to "Paper",
        "java_vanilla" to "Vanilla",
        "java_fabric" to "Fabric",
        "bedrock_power_nukkit" to "PowerNukkit",
        "bedrock_power_nukkit_x" to "PowerNukkitX",
        "bedrock_nukkit" to "PM1E",
        "nukkit-mot" to "Nukkit-MOT",
    )

    fun categoryLabel(category: MarketplaceCategory): String = when (category) {
        MarketplaceCategory.PLUGIN -> "Plugins"
        MarketplaceCategory.BEHAVIOR_PACK -> "Behavior packs"
        MarketplaceCategory.RESOURCE_PACK -> "Resource packs"
        MarketplaceCategory.WORLD_TEMPLATE -> "World templates"
        MarketplaceCategory.SEED -> "Seeds"
        MarketplaceCategory.SERVER_TEMPLATE -> "Server templates"
        MarketplaceCategory.JAVA_MOD -> "Java mods"
    }

    fun filterItems(items: List<MarketplaceItem>, category: MarketplaceCategory?, query: String): List<MarketplaceItem> {
        val needle = query.trim()
        return items
            .filter { it.enabled }
            .filter { category == null || it.category == category }
            .filter { item ->
                needle.isEmpty() ||
                    item.name.contains(needle, ignoreCase = true) ||
                    item.author.contains(needle, ignoreCase = true) ||
                    item.description.contains(needle, ignoreCase = true) ||
                    item.itemId.contains(needle, ignoreCase = true)
            }
    }

    fun itemMeta(item: MarketplaceItem): String = buildList {
        add(categoryLabel(item.category))
        item.version.trim().takeIf { it.isNotEmpty() }?.let { add("v$it") }
        item.author.trim().takeIf { it.isNotEmpty() }?.let { add("by $it") }
    }.joinToString(" • ")

    fun licenseLine(item: MarketplaceItem): String = buildList {
        add("License: ${item.license}")
        item.fileSize?.takeIf { it > 0L }?.let { add(formatSize(it)) }
        if (item.minecraftVersions.isNotEmpty()) {
            add("MC ${item.minecraftVersions.joinToString(", ")}")
        }
    }.joinToString(" • ")

    fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        bytes >= 1024L -> "${bytes / 1024L} KB"
        else -> "$bytes B"
    }

    fun compatibilityState(item: MarketplaceItem, engineId: String?): CompatibilityState? =
        if (engineId == null) null else item.compatibility[engineId]?.state ?: CompatibilityState.UNKNOWN

    fun compatibilityLabel(state: CompatibilityState?): String = when (state) {
        null -> "Select a server"
        CompatibilityState.VERIFIED -> "Verified"
        CompatibilityState.COMPATIBLE -> "Compatible"
        CompatibilityState.EXPERIMENTAL -> "Experimental"
        CompatibilityState.UNSUPPORTED -> "Unsupported"
        CompatibilityState.UNKNOWN -> "Unknown"
    }

    fun engineCompatibilityLine(item: MarketplaceItem, engineId: String, displayName: String): String {
        val entry = item.compatibility[engineId]
        val state = entry?.state ?: CompatibilityState.UNKNOWN
        return "$displayName: ${compatibilityLabel(state)}"
    }

    fun actionLabel(item: MarketplaceItem, selectedEngineId: String?): String {
        val state = compatibilityState(item, selectedEngineId)
        return when {
            selectedEngineId == null -> "Select a server"
            state == CompatibilityState.UNSUPPORTED -> "Unsupported for selected server"
            state == CompatibilityState.UNKNOWN -> "Compatibility unknown"
            !item.enabled -> "Unavailable"
            item.category == MarketplaceCategory.SEED -> "Apply seed"
            else -> "Install and verify"
        }
    }

    fun actionEnabled(item: MarketplaceItem, selectedEngineId: String?, busy: Boolean = false): Boolean {
        val state = compatibilityState(item, selectedEngineId)
        return !busy &&
            selectedEngineId != null &&
            item.enabled &&
            state != CompatibilityState.UNSUPPORTED &&
            state != CompatibilityState.UNKNOWN
    }

    fun serverIdentity(engineId: String, id: String): String =
        "$engineId • ${id.take(8)}"

    fun serverLabel(name: String, engineId: String, id: String): String =
        "$name • ${serverIdentity(engineId, id)}"

    fun revisionLabel(revision: String, itemCount: Int): String =
        "Catalog revision $revision • $itemCount real item(s)"

    fun resultCountLabel(count: Int): String = when (count) {
        1 -> "1 result"
        else -> "$count results"
    }
}
