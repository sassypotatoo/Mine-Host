package com.example.server.config

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ServerConfigOptimizerTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun propertiesUpdatesExistingKeysAndKeepsOtherLines() {
        val dir = temp.newFolder("props")
        File(dir, "server.properties").writeText(
            listOf(
                "#comment",
                "motd=Hello World",
                "sync-chunk-writes=true",
                "max-chained-neighbor-updates=1000000",
                "view-distance=10",
            ).joinToString("\n"),
        )

        ServerConfigOptimizer.apply(dir, "Vanilla", true)

        assertEquals(
            listOf(
                "#comment",
                "motd=Hello World",
                "sync-chunk-writes=false",
                "max-chained-neighbor-updates=10000",
                "view-distance=10",
            ).joinToString("\n"),
            File(dir, "server.properties").readText(),
        )
        assertFalse(File(dir, "spigot.yml").exists())
        assertFalse(File(dir, "config/paper-world-defaults.yml").exists())
    }

    @Test
    fun propertiesCreatedWhenMissingAndEnabled() {
        val dir = temp.newFolder("create-props")

        ServerConfigOptimizer.apply(dir, "Vanilla", true)

        assertEquals(
            "sync-chunk-writes=false\nmax-chained-neighbor-updates=10000",
            File(dir, "server.properties").readText(),
        )
    }

    @Test
    fun propertiesRevertedWhenDisabledAndNotCreatedWhenMissing() {
        val dir = temp.newFolder("revert-props")
        File(dir, "server.properties").writeText(
            listOf(
                "sync-chunk-writes=false",
                "max-chained-neighbor-updates=10000",
                "view-distance=10",
            ).joinToString("\n"),
        )

        ServerConfigOptimizer.apply(dir, "Paper", false)

        assertEquals(
            listOf(
                "sync-chunk-writes=true",
                "max-chained-neighbor-updates=1000000",
                "view-distance=10",
            ).joinToString("\n"),
            File(dir, "server.properties").readText(),
        )
        assertFalse(File(dir, "spigot.yml").exists())
        assertFalse(File(dir, "config/paper-world-defaults.yml").exists())

        val empty = temp.newFolder("empty-disabled")
        ServerConfigOptimizer.apply(empty, "Paper", false)
        assertFalse(File(empty, "server.properties").exists())
        assertFalse(File(empty, "spigot.yml").exists())
        assertFalse(File(empty, "config/paper-world-defaults.yml").exists())
    }

    @Test
    fun paperEnablingCreatesRenderedYamlFiles() {
        val dir = temp.newFolder("paper-create")

        ServerConfigOptimizer.apply(dir, "Paper", true)

        assertEquals(
            listOf(
                "world-settings:",
                "  default:",
                "    entity-activation-range:",
                "      animals: 16",
                "      flying-monsters: 48",
                "      misc: 8",
                "      monsters: 24",
                "      raiders: 48",
                "      tick-inactive-villagers: false",
                "      villagers: 16",
                "      water: 8",
                "    merge-radius:",
                "      exp: 4.0",
                "      item: 3.5",
                "    mob-spawn-range: 4",
                "    ticks-per:",
                "      hopper-check: 8",
                "",
            ).joinToString("\n"),
            File(dir, "spigot.yml").readText(),
        )
        assertEquals(
            listOf(
                "chunks:",
                "  max-auto-save-chunks-per-tick: 8",
                "  prevent-moving-into-unloaded-chunks: true",
                "collisions:",
                "  max-entity-collisions: 2",
                "environment:",
                "  optimize-explosions: true",
                "misc:",
                "  redstone-implementation: ALTERNATE_CURRENT",
                "  update-pathfinding-on-block-update: false",
                "tick-rates:",
                "  grass-spread: 4",
                "  mob-spawner: 2",
                "",
            ).joinToString("\n"),
            File(dir, "config/paper-world-defaults.yml").readText(),
        )
    }

    @Test
    fun paperUpdatesExistingYamlPreservingCommentsUnrelatedKeysAndBlankValues() {
        val dir = temp.newFolder("paper-update")
        val spigot = File(dir, "spigot.yml")
        spigot.writeText(
            listOf(
                "# top comment",
                "world-settings:",
                "  default:",
                "    entity-activation-range:",
                "      animals: 100",
                "      monsters: 100 # keep note",
                "    mob-spawn-range: 10",
                "    list:",
                "      - foo: bar",
                "    blank-key:",
                "",
            ).joinToString("\n"),
        )

        ServerConfigOptimizer.apply(dir, "Paper", true)

        assertEquals(
            listOf(
                "# top comment",
                "world-settings:",
                "  default:",
                "    entity-activation-range:",
                "      animals: 16 ",
                "      monsters: 24 # keep note",
                "    mob-spawn-range: 4 ",
                "    list:",
                "      - foo: bar",
                "    blank-key:",
                "",
            ).joinToString("\n"),
            spigot.readText(),
        )
    }

    @Test
    fun paperDisablingRevertsRevertableTunablesButNotNonRevertable() {
        val dir = temp.newFolder("paper-disable")
        File(dir, "config").mkdirs()
        val paper = File(dir, "config/paper-world-defaults.yml")
        paper.writeText(
            listOf(
                "misc:",
                "  redstone-implementation: VANILLA",
                "  update-pathfinding-on-block-update: false",
                "tick-rates:",
                "  grass-spread: 4",
            ).joinToString("\n"),
        )

        ServerConfigOptimizer.apply(dir, "Paper", false)

        assertEquals(
            listOf(
                "misc:",
                "  redstone-implementation: VANILLA",
                "  update-pathfinding-on-block-update: true ",
                "tick-rates:",
                "  grass-spread: 1 ",
            ).joinToString("\n"),
            paper.readText(),
        )
    }

    @Test
    fun paperEnablingUpdatesNonRevertableRedstone() {
        val dir = temp.newFolder("paper-redstone")
        File(dir, "config").mkdirs()
        val paper = File(dir, "config/paper-world-defaults.yml")
        paper.writeText("misc:\n  redstone-implementation: VANILLA")

        ServerConfigOptimizer.apply(dir, "Paper", true)

        assertEquals(
            "misc:\n  redstone-implementation: ALTERNATE_CURRENT ",
            paper.readText(),
        )
    }

    @Test
    fun yamlUpdaterHandlesQuotedKeysAndIndentPathStack() {
        val dir = temp.newFolder("quoted")
        File(dir, "config").mkdirs()
        val paper = File(dir, "config/paper-world-defaults.yml")
        paper.writeText(
            listOf(
                "\"chunks\":",
                "  'max-auto-save-chunks-per-tick': 100",
                "  other: value",
                "collisions:",
                "  max-entity-collisions: 8",
                "nested:",
                "  chunks:",
                "    max-auto-save-chunks-per-tick: 999",
            ).joinToString("\n"),
        )

        ServerConfigOptimizer.apply(dir, "Paper", true)

        assertEquals(
            listOf(
                "\"chunks\":",
                "  max-auto-save-chunks-per-tick: 8 ",
                "  other: value",
                "collisions:",
                "  max-entity-collisions: 2 ",
                "nested:",
                "  chunks:",
                "    max-auto-save-chunks-per-tick: 999",
            ).joinToString("\n"),
            paper.readText(),
        )
    }

    @Test
    fun nonPaperNeverTouchesYamlFiles() {
        val dir = temp.newFolder("non-paper")
        val spigot = File(dir, "spigot.yml")
        spigot.writeText("world-settings:\n  default:\n    mob-spawn-range: 99")

        ServerConfigOptimizer.apply(dir, "Fabric", true)

        assertEquals("world-settings:\n  default:\n    mob-spawn-range: 99", spigot.readText())
        assertFalse(File(dir, "config/paper-world-defaults.yml").exists())
        assertTrue(File(dir, "server.properties").exists())
    }

    @Test
    fun findCommentIndexIgnoresHashesInsideQuotes() {
        assertEquals(-1, ServerConfigOptimizer.findCommentIndex(" \"a # b\" "))
        assertEquals(4, ServerConfigOptimizer.findCommentIndex(" 'x'#y"))
        assertEquals(1, ServerConfigOptimizer.findCommentIndex(" # c"))
    }
}
