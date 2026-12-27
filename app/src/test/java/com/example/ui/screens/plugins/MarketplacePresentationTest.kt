package com.example.ui.screens.plugins

import com.example.marketplace.MarketplaceCategory
import com.example.marketplace.MarketplaceItem
import com.example.plugins.CompatibilityState
import com.example.plugins.EngineCompatibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarketplacePresentationTest {
    private fun item(
        id: String = "sample-plugin",
        category: MarketplaceCategory = MarketplaceCategory.PLUGIN,
        name: String = "Sample Plugin",
        author: String = "Author",
        license: String = "MIT",
        version: String = "1.2.0",
        description: String = "A sample item",
        enabled: Boolean = true,
        compatibility: Map<String, EngineCompatibility> = mapOf(
            "java_paper" to EngineCompatibility("java_paper", CompatibilityState.VERIFIED),
            "bedrock_nukkit" to EngineCompatibility("bedrock_nukkit", CompatibilityState.UNSUPPORTED, reason = "Not supported"),
        ),
        fileSize: Long? = 2L * 1024L * 1024L,
        minecraftVersions: List<String> = listOf("1.21.4"),
    ) = MarketplaceItem(
        itemId = id,
        category = category,
        name = name,
        author = author,
        license = license,
        description = description,
        version = version,
        downloadUrl = null,
        sha256 = null,
        fileSize = fileSize,
        seedValue = null,
        worldType = null,
        compatibility = compatibility,
        minecraftVersions = minecraftVersions,
        dependencies = emptyList(),
        conflicts = emptyList(),
        previewImages = emptyList(),
        installationInstructions = "",
        manifestPath = null,
        enabled = enabled,
    )

    @Test
    fun categoryLabelsCoverEveryCatalogCategory() {
        assertEquals("Plugins", MarketplacePresentation.categoryLabel(MarketplaceCategory.PLUGIN))
        assertEquals("Behavior packs", MarketplacePresentation.categoryLabel(MarketplaceCategory.BEHAVIOR_PACK))
        assertEquals("Resource packs", MarketplacePresentation.categoryLabel(MarketplaceCategory.RESOURCE_PACK))
        assertEquals("World templates", MarketplacePresentation.categoryLabel(MarketplaceCategory.WORLD_TEMPLATE))
        assertEquals("Seeds", MarketplacePresentation.categoryLabel(MarketplaceCategory.SEED))
        assertEquals("Server templates", MarketplacePresentation.categoryLabel(MarketplaceCategory.SERVER_TEMPLATE))
        assertEquals("Java mods", MarketplacePresentation.categoryLabel(MarketplaceCategory.JAVA_MOD))
    }

    @Test
    fun filterItemsExcludesDisabledAndMatchesCategoryAndQuery() {
        val items = listOf(
            item(id = "paper-tools", name = "Paper Tools", author = "Alice"),
            item(id = "seed-valley", name = "Valley Seed", category = MarketplaceCategory.SEED, description = "A scenic valley"),
            item(id = "disabled-one", enabled = false),
        )
        assertEquals(listOf("paper-tools", "seed-valley"), MarketplacePresentation.filterItems(items, null, "").map { it.itemId })
        assertEquals(listOf("seed-valley"), MarketplacePresentation.filterItems(items, MarketplaceCategory.SEED, "").map { it.itemId })
        assertEquals(listOf("paper-tools"), MarketplacePresentation.filterItems(items, null, "alice").map { it.itemId })
        assertEquals(listOf("seed-valley"), MarketplacePresentation.filterItems(items, null, "SCENIC").map { it.itemId })
        assertEquals(listOf("seed-valley"), MarketplacePresentation.filterItems(items, null, "seed-valley").map { it.itemId })
        assertTrue(MarketplacePresentation.filterItems(items, null, "missing").isEmpty())
    }

    @Test
    fun metadataAndLicenseLinesUseCatalogFields() {
        assertEquals("Plugins • v1.2.0 • by Author", MarketplacePresentation.itemMeta(item()))
        assertEquals(
            "License: MIT • 2.0 MB • MC 1.21.4",
            MarketplacePresentation.licenseLine(item()),
        )
        assertEquals(
            "License: MIT",
            MarketplacePresentation.licenseLine(
                item(fileSize = null, minecraftVersions = emptyList(), version = "", author = "  "),
            ),
        )
        assertEquals("512 B", MarketplacePresentation.formatSize(512L))
        assertEquals("2 KB", MarketplacePresentation.formatSize(2048L))
        assertEquals("2.0 MB", MarketplacePresentation.formatSize(2L * 1024L * 1024L))
    }

    @Test
    fun compatibilityLookupAndLabelsAreHonest() {
        assertNull(MarketplacePresentation.compatibilityState(item(), null))
        assertEquals(
            CompatibilityState.VERIFIED,
            MarketplacePresentation.compatibilityState(item(), "java_paper"),
        )
        assertEquals(
            CompatibilityState.UNKNOWN,
            MarketplacePresentation.compatibilityState(item(), "java_fabric"),
        )
        assertEquals("Select a server", MarketplacePresentation.compatibilityLabel(null))
        assertEquals("Verified", MarketplacePresentation.compatibilityLabel(CompatibilityState.VERIFIED))
        assertEquals("Compatible", MarketplacePresentation.compatibilityLabel(CompatibilityState.COMPATIBLE))
        assertEquals("Experimental", MarketplacePresentation.compatibilityLabel(CompatibilityState.EXPERIMENTAL))
        assertEquals("Unsupported", MarketplacePresentation.compatibilityLabel(CompatibilityState.UNSUPPORTED))
        assertEquals("Unknown", MarketplacePresentation.compatibilityLabel(CompatibilityState.UNKNOWN))
        assertEquals(
            "Paper: Verified",
            MarketplacePresentation.engineCompatibilityLine(item(), "java_paper", "Paper"),
        )
        assertEquals(
            "PM1E: Unsupported",
            MarketplacePresentation.engineCompatibilityLine(item(), "bedrock_nukkit", "PM1E"),
        )
        assertEquals(
            "Fabric: Unknown",
            MarketplacePresentation.engineCompatibilityLine(item(), "java_fabric", "Fabric"),
        )
    }

    @Test
    fun actionLabelsAndEnabledStateFollowSelectedEngine() {
        val plugin = item()
        assertEquals("Select a server", MarketplacePresentation.actionLabel(plugin, null))
        assertEquals("Unsupported for selected server", MarketplacePresentation.actionLabel(plugin, "bedrock_nukkit"))
        assertEquals("Compatibility unknown", MarketplacePresentation.actionLabel(plugin, "java_fabric"))
        assertEquals("Install and verify", MarketplacePresentation.actionLabel(plugin, "java_paper"))
        assertEquals(
            "Apply seed",
            MarketplacePresentation.actionLabel(
                item(category = MarketplaceCategory.SEED, compatibility = mapOf("java_paper" to EngineCompatibility("java_paper", CompatibilityState.VERIFIED))),
                "java_paper",
            ),
        )
        assertEquals(
            "Unavailable",
            MarketplacePresentation.actionLabel(item(enabled = false), "java_paper"),
        )
        assertTrue(MarketplacePresentation.actionEnabled(plugin, "java_paper"))
        assertFalse(MarketplacePresentation.actionEnabled(plugin, "java_paper", busy = true))
        assertFalse(MarketplacePresentation.actionEnabled(plugin, null))
        assertFalse(MarketplacePresentation.actionEnabled(plugin, "bedrock_nukkit"))
        assertFalse(MarketplacePresentation.actionEnabled(plugin, "java_fabric"))
        assertFalse(MarketplacePresentation.actionEnabled(item(enabled = false), "java_paper"))
    }

    @Test
    fun serverRevisionAndResultLabels() {
        assertEquals("java_paper • abcdefgh", MarketplacePresentation.serverIdentity("java_paper", "abcdefgh12345678"))
        assertEquals(
            "My Server • java_paper • abcdefgh",
            MarketplacePresentation.serverLabel("My Server", "java_paper", "abcdefgh12345678"),
        )
        assertEquals(
            "Catalog revision r2026 • 2 real item(s)",
            MarketplacePresentation.revisionLabel("r2026", 2),
        )
        assertEquals("1 result", MarketplacePresentation.resultCountLabel(1))
        assertEquals("3 results", MarketplacePresentation.resultCountLabel(3))
    }
}
