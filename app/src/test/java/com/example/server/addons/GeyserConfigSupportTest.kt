package com.example.server.addons

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GeyserConfigSupportTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun authTypeReplacementAndInsertionPreserveOtherYaml() {
        assertEquals(
            "auth-type: floodgate\nremote:\n  auth-type: online\n",
            GeyserConfigSupport.ensureFloodgateAuthType("auth-type: online\nremote:\n  auth-type: online\n"),
        )
        assertEquals(
            "---\nauth-type: floodgate\nbedrock:\n  port: 19132\n",
            GeyserConfigSupport.ensureFloodgateAuthType("---\nbedrock:\n  port: 19132\n"),
        )
        assertEquals(
            "# Geyser config\nauth-type: floodgate\n",
            GeyserConfigSupport.ensureFloodgateAuthType("# Geyser config\n"),
        )
    }

    @Test
    fun secureProfileDisabledUpdatesOrAppendsPreservingOtherProperties() {
        val dir = temp.newFolder("props")
        val file = File(dir, "server.properties")

        file.writeText("online-mode=true\nenforce-secure-profile=true\nmotd=Hello\n")
        assertTrue(GeyserConfigSupport.ensureSecureProfileDisabled(file))
        assertEquals("online-mode=true\nenforce-secure-profile=false\nmotd=Hello\n", file.readText())
        assertFalse(GeyserConfigSupport.ensureSecureProfileDisabled(file))

        file.writeText("online-mode=true\nmotd=Hello")
        assertTrue(GeyserConfigSupport.ensureSecureProfileDisabled(file))
        assertEquals("online-mode=true\nmotd=Hello\nenforce-secure-profile=false", file.readText())

        file.writeText("enforce-secure-profile=true\r\nmotd=Hello\r\n")
        assertTrue(GeyserConfigSupport.ensureSecureProfileDisabled(file))
        assertEquals("enforce-secure-profile=false\r\nmotd=Hello\r\n", file.readText())
    }

    @Test
    fun configureCreatesMissingServerPropertiesWhenGeyserConfigExists() {
        val root = temp.newFolder("geyser-props-missing")
        val config = File(root, "plugins/Geyser-Spigot/config.yml")
        config.parentFile?.mkdirs()
        config.writeText("bedrock:\n  port: 19132\n")

        val result = GeyserConfigSupport.configureFloodgateAuth(root)
        assertTrue(result.configFound)
        assertTrue(result.configChanged)
        assertTrue(result.serverPropertiesChanged)
        assertEquals("enforce-secure-profile=false\n", File(root, "server.properties").readText())
    }

    @Test
    fun configureFindsFirstExistingGeyserConfigAndUpdatesServerProperties() {
        val root = temp.newFolder("geyser-root")
        assertFalse(GeyserConfigSupport.configureFloodgateAuth(root).configFound)

        val fabricConfig = File(root, "config/Geyser-Fabric/config.yml")
        fabricConfig.parentFile?.mkdirs()
        fabricConfig.writeText("bedrock:\n  port: 19132\n")
        File(root, "server.properties").writeText("online-mode=true\n")

        val result = GeyserConfigSupport.configureFloodgateAuth(root)
        assertTrue(result.configFound)
        assertTrue(result.configChanged)
        assertTrue(result.serverPropertiesChanged)
        assertNull(result.warning)
        assertEquals("auth-type: floodgate\nbedrock:\n  port: 19132\n", fabricConfig.readText())
        assertEquals(
            "online-mode=true\nenforce-secure-profile=false\n",
            File(root, "server.properties").readText(),
        )

        // Priority order prefers plugins/Geyser-Spigot/config.yml when both exist.
        val spigotConfig = File(root, "plugins/Geyser-Spigot/config.yml")
        spigotConfig.parentFile?.mkdirs()
        spigotConfig.writeText("auth-type: online\n")
        assertEquals(spigotConfig, GeyserConfigSupport.findConfig(root))
        val second = GeyserConfigSupport.configureFloodgateAuth(root)
        assertTrue(second.configFound)
        assertTrue(second.configChanged)
        assertFalse(second.serverPropertiesChanged)
        assertEquals("auth-type: floodgate\n", spigotConfig.readText())
        assertEquals("auth-type: floodgate\nbedrock:\n  port: 19132\n", fabricConfig.readText())
    }

    @Test
    fun damagedYamlLineDetectionMatchesAnvilGrammar() {
        assertFalse(GeyserConfigSupport.isDamagedYamlLine(""))
        assertFalse(GeyserConfigSupport.isDamagedYamlLine("  - indented-list-item"))
        assertFalse(GeyserConfigSupport.isDamagedYamlLine("\tindented"))
        assertFalse(GeyserConfigSupport.isDamagedYamlLine("# comment"))
        assertFalse(GeyserConfigSupport.isDamagedYamlLine("---"))
        assertFalse(GeyserConfigSupport.isDamagedYamlLine("..."))
        assertFalse(GeyserConfigSupport.isDamagedYamlLine("auth-type: floodgate"))
        assertFalse(GeyserConfigSupport.isDamagedYamlLine("bedrock:"))
        assertFalse(GeyserConfigSupport.isDamagedYamlLine("\"quoted key\": value"))
        assertTrue(GeyserConfigSupport.isDamagedYamlLine("not a yaml line"))
        assertTrue(GeyserConfigSupport.isDamagedYamlLine("- top-level-list-item"))
    }

    @Test
    fun repairsDamagedConfigAfterConfigVersionOnlyWhenPrefixIsIntact() {
        val root = temp.newFolder("geyser-repair")
        val config = File(root, "plugins/Geyser-Spigot/config.yml")
        config.parentFile?.mkdirs()
        config.writeText(
            "bedrock:\n  port: 19132\nconfig-version: 2\ndamaged appended line\nmore damage\n",
        )

        assertTrue(GeyserConfigSupport.repairDamagedConfig(root))
        assertEquals("bedrock:\n  port: 19132\nconfig-version: 2\n", config.readText())
        // Second repair is a no-op once the trailing section is gone.
        assertFalse(GeyserConfigSupport.repairDamagedConfig(root))
    }

    @Test
    fun doesNotRepairCleanTailOrDamagedPrefix() {
        val root = temp.newFolder("geyser-no-repair")
        val config = File(root, "plugins/Geyser-Spigot/config.yml")
        config.parentFile?.mkdirs()

        // Clean config: nothing to repair.
        val clean = "bedrock:\n  port: 19132\nconfig-version: 2\nremote:\n  auth-type: online\n"
        config.writeText(clean)
        assertFalse(GeyserConfigSupport.repairDamagedConfig(root))
        assertEquals(clean, config.readText())

        // Missing config-version marker: Anvil cannot determine a safe split.
        val noMarker = "bedrock:\n  port: 19132\ndamaged line\n"
        config.writeText(noMarker)
        assertFalse(GeyserConfigSupport.repairDamagedConfig(root))
        assertEquals(noMarker, config.readText())

        // Damaged prefix before config-version: refuse to truncate.
        val damagedPrefix = "damaged line\nconfig-version: 2\nanother damaged line\n"
        config.writeText(damagedPrefix)
        assertFalse(GeyserConfigSupport.repairDamagedConfig(root))
        assertEquals(damagedPrefix, config.readText())
    }

    @Test
    fun configureFlagsDamagedEdits() {
        val root = temp.newFolder("geyser-damaged-flag")
        val config = File(root, "plugins/Geyser-Spigot/config.yml")
        config.parentFile?.mkdirs()
        config.writeText("bedrock:\n  port: 19132\ndamaged appended line\n")

        val result = GeyserConfigSupport.configureFloodgateAuth(root)
        assertTrue(result.configFound)
        assertTrue(result.configChanged)
        assertTrue(result.configLooksDamaged)
        assertNull(result.warning)
    }

    @Test
    fun configureReportsCleanConfig() {
        val root = temp.newFolder("geyser-clean-flag")
        val config = File(root, "plugins/Geyser-Spigot/config.yml")
        config.parentFile?.mkdirs()
        config.writeText("bedrock:\n  port: 19132\n")

        val result = GeyserConfigSupport.configureFloodgateAuth(root)
        assertTrue(result.configFound)
        assertFalse(result.configLooksDamaged)
    }
}
