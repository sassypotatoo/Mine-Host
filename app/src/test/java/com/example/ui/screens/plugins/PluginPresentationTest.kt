package com.example.ui.screens.plugins

import com.example.data.PluginEntry
import com.example.server.ServerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginPresentationTest {
    private fun plugin(
        name: String,
        fileName: String = name + ".jar",
        size: Long = 2048L,
        enabled: Boolean = true,
    ) = PluginEntry(
        fileName = fileName,
        name = name,
        sizeBytes = size,
        enabled = enabled,
        lastModified = 0L,
    )

    @Test
    fun filterPluginsMatchesQueryNameAndFileNameCaseInsensitively() {
        val plugins = listOf(
            plugin("WorldEdit", "WorldEdit.jar", enabled = true),
            plugin("Essentials", "Essentials.jar.disabled", enabled = false),
        )
        assertEquals(2, PluginPresentation.filterPlugins(plugins, "", PluginFilter.ALL).size)
        assertEquals(listOf("WorldEdit"), PluginPresentation.filterPlugins(plugins, "world", PluginFilter.ALL).map { it.name })
        assertEquals(listOf("Essentials"), PluginPresentation.filterPlugins(plugins, "ESS", PluginFilter.ALL).map { it.name })
        assertEquals(listOf("Essentials"), PluginPresentation.filterPlugins(plugins, ".disabled", PluginFilter.ALL).map { it.name })
        assertEquals(listOf("WorldEdit"), PluginPresentation.filterPlugins(plugins, "", PluginFilter.ENABLED).map { it.name })
        assertEquals(listOf("Essentials"), PluginPresentation.filterPlugins(plugins, "", PluginFilter.DISABLED).map { it.name })
        assertTrue(PluginPresentation.filterPlugins(plugins, "missing", PluginFilter.ALL).isEmpty())
    }

    @Test
    fun countLabelsMatchActiveFilterCounts() {
        val plugins = listOf(plugin("A", enabled = true), plugin("B", enabled = false))
        assertEquals("All 2", PluginPresentation.countLabel(PluginFilter.ALL, plugins))
        assertEquals("Enabled 1", PluginPresentation.countLabel(PluginFilter.ENABLED, plugins))
        assertEquals("Off 1", PluginPresentation.countLabel(PluginFilter.DISABLED, plugins))
    }

    @Test
    fun formatSizeUsesRecoveredUnits() {
        assertEquals("512 B", PluginPresentation.formatSize(512L))
        assertEquals("2 KB", PluginPresentation.formatSize(2048L))
        assertEquals("1.0 MB", PluginPresentation.formatSize(1024L * 1024L))
        assertEquals("1.5 MB", PluginPresentation.formatSize(1536L * 1024L))
    }

    @Test
    fun subtitleJoinsFileNameAndSizeWithRecoveredSeparator() {
        assertEquals(
            "WorldEdit.jar • 2 KB",
            PluginPresentation.subtitle(plugin("WorldEdit", "WorldEdit.jar", 2048L)),
        )
    }

    @Test
    fun removeCopyKeepsConfigurationFolder() {
        assertEquals("Remove WorldEdit?", PluginPresentation.removeTitle("WorldEdit"))
        assertTrue(PluginPresentation.removeDescription().contains("configuration folder is kept"))
    }

    @Test
    fun canModifyOnlyBlocksActiveLifecycleStates() {
        assertTrue(PluginPresentation.canModify(null))
        assertTrue(PluginPresentation.canModify(ServerStatus.STOPPED))
        assertTrue(PluginPresentation.canModify(ServerStatus.CRASHED))
        assertTrue(PluginPresentation.canModify(ServerStatus.FAILED))
        assertFalse(PluginPresentation.canModify(ServerStatus.ONLINE))
        assertFalse(PluginPresentation.canModify(ServerStatus.STARTING))
        assertFalse(PluginPresentation.canModify(ServerStatus.PREPARING))
        assertFalse(PluginPresentation.canModify(ServerStatus.DOWNLOADING))
    }
}
