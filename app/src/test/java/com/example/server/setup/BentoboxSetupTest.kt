package com.example.server.setup

import com.example.server.ServerStatus
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BentoboxSetupTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun gamemodeMapsMatchAnvilValues() {
        assertEquals("BSkyBlock", BentoboxSetupSupport.addonFolderFor("bskyblock"))
        assertEquals("AOneBlock", BentoboxSetupSupport.addonFolderFor("AOneBlock"))
        assertEquals("AcidIsland", BentoboxSetupSupport.addonFolderFor("acidisland"))
        assertEquals("CaveBlock", BentoboxSetupSupport.addonFolderFor("caveblock"))
        assertEquals("create-island-on-first-login", BentoboxSetupSupport.configKeyFor("bskyblock"))
        assertEquals("create-island-on-first-login", BentoboxSetupSupport.configKeyFor("aoneblock"))
        assertEquals("create-island-on-first-login", BentoboxSetupSupport.configKeyFor("acidisland"))
        assertEquals("create-cave-on-first-login", BentoboxSetupSupport.configKeyFor("caveblock"))
        assertEquals(null, BentoboxSetupSupport.addonFolderFor("unknown"))
    }

    @Test
    fun shouldRunSetupGatingRequiresKnownGamemodeAndAddonJarAndNoMarker() {
        val dir = temp.newFolder("gate")
        assertFalse(BentoboxSetupSupport.shouldRunSetup(dir, "bskyblock"))

        val plugins = File(dir, "plugins").apply { mkdirs() }
        File(plugins, "BSkyBlock-1.20.0.jar").writeText("jar")
        assertTrue(BentoboxSetupSupport.shouldRunSetup(dir, "bskyblock"))
        assertFalse(BentoboxSetupSupport.shouldRunSetup(dir, "unknown"))
        assertFalse(BentoboxSetupSupport.shouldRunSetup(dir, "caveblock"))

        BentoboxSetupSupport.writeMarker(dir)
        assertFalse(BentoboxSetupSupport.shouldRunSetup(dir, "bskyblock"))
        assertEquals("done", BentoboxSetupSupport.markerFile(dir).readText())
    }

    @Test
    fun shouldRunSetupCoversAlreadyInstalledAddonAfterPartialSetup() {
        val dir = temp.newFolder("partial")
        val addons = File(dir, "plugins/BentoBox/addons").apply { mkdirs() }
        File(addons, "BSkyBlock.jar").writeText("jar")
        assertTrue(BentoboxSetupSupport.shouldRunSetup(dir, "bskyblock"))
    }

    @Test
    fun moveAddonJarOverwritesTargetAndDeletesOriginal() {
        val dir = temp.newFolder("move")
        val plugins = File(dir, "plugins").apply { mkdirs() }
        val original = File(plugins, "bskyblock-addon.jar").apply { writeText("new") }
        val addons = File(dir, "plugins/BentoBox/addons").apply { mkdirs() }
        val target = File(addons, "bskyblock-addon.jar").apply { writeText("old") }

        assertTrue(BentoboxSetupSupport.moveAddonJar(dir, "bskyblock"))
        assertFalse(original.exists())
        assertTrue(target.exists())
        assertEquals("new", target.readText())
    }

    @Test
    fun moveAddonJarMissingPluginsOrJarReturnsTrueWithWarning() {
        val noPlugins = temp.newFolder("no-plugins")
        val warnings = mutableListOf<String>()
        assertTrue(BentoboxSetupSupport.moveAddonJar(noPlugins, "bskyblock") { warnings += it })
        assertTrue(warnings.any { it.contains("plugins/ directory not found") })

        val dir = temp.newFolder("no-jar")
        File(dir, "plugins").mkdirs()
        warnings.clear()
        assertTrue(BentoboxSetupSupport.moveAddonJar(dir, "bskyblock") { warnings += it })
        assertTrue(warnings.any { it.contains("Addon JAR not found") })
    }

    @Test
    fun enableConfigFlagEditsFirstEnableInsideMatchingSectionOnly() {
        val dir = temp.newFolder("config")
        val addonDir = File(dir, "plugins/BentoBox/addons/BSkyBlock").apply { mkdirs() }
        val config = File(addonDir, "config.yml")
        config.writeText(
            "other:\n" +
                "  enable: false\n" +
                "create-island-on-first-login:\n" +
                "  enable: false\n" +
                "  deletion: true\n" +
                "later:\n" +
                "  enable: false\n"
        )
        assertTrue(BentoboxSetupSupport.enableConfigFlag(dir, "bskyblock"))
        val lines = config.readLines()
        assertEquals("  enable: false", lines[1])
        assertEquals("  enable: true", lines[3])
        assertEquals("  enable: false", lines[6])
        assertTrue(config.readText().endsWith("\n"))
    }

    @Test
    fun enableConfigFlagHandlesNoSpaceVariantAndSectionEnd() {
        val dir = temp.newFolder("config-nospace")
        val addonDir = File(dir, "plugins/BentoBox/addons/CaveBlock").apply { mkdirs() }
        val config = File(addonDir, "config.yml")
        config.writeText("create-cave-on-first-login:\n  enable:false\n")
        assertTrue(BentoboxSetupSupport.enableConfigFlag(dir, "caveblock"))
        assertTrue(config.readText().contains("  enable: true"))

        val boundaryDir = temp.newFolder("config-boundary")
        val boundaryAddon = File(boundaryDir, "plugins/BentoBox/addons/CaveBlock").apply { mkdirs() }
        val boundaryConfig = File(boundaryAddon, "config.yml")
        boundaryConfig.writeText(
            "create-cave-on-first-login:\n  other: true\nnext-section:\n  enable: false\n"
        )
        assertTrue(BentoboxSetupSupport.enableConfigFlag(boundaryDir, "caveblock"))
        assertEquals(
            "create-cave-on-first-login:\n  other: true\nnext-section:\n  enable: false\n",
            boundaryConfig.readText()
        )
    }

    @Test
    fun enableConfigFlagMissingConfigReturnsFalse() {
        val dir = temp.newFolder("missing-config")
        val warnings = mutableListOf<String>()
        assertFalse(BentoboxSetupSupport.enableConfigFlag(dir, "bskyblock") { warnings += it })
        assertTrue(warnings.any { it.contains("Config not found") })
    }

    @Test
    fun orchestratorRunsTwoPhasesMovesJarEditsConfigAndWritesMarker() = runTest {
        val dir = temp.newFolder("bento-run")
        val plugins = File(dir, "plugins").apply { mkdirs() }
        File(plugins, "BSkyBlock.jar").writeText("jar")
        val addonDir = File(dir, "plugins/BentoBox/addons/BSkyBlock").apply { mkdirs() }
        val config = File(addonDir, "config.yml")
        config.writeText("create-island-on-first-login:\n  enable: false\n")

        val controller = FakeSetupController()
        var now = 0L
        val statuses = mutableListOf<String>()
        val orchestrator = BentoboxSetupOrchestrator(
            controller = controller,
            delayFn = { now += it },
            nowMs = { now },
        )
        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            gamemodeType = "bskyblock",
            memoryMb = 1024,
            onStatus = { statuses += it },
        )

        assertEquals(BentoboxSetupResult.Success, result)
        assertEquals(2, controller.started.size)
        assertEquals(2, controller.stopped.size)
        assertFalse(File(plugins, "BSkyBlock.jar").exists())
        assertTrue(File(dir, "plugins/BentoBox/addons/BSkyBlock.jar").isFile)
        assertTrue(config.readText().contains("  enable: true"))
        assertTrue(BentoboxSetupSupport.isSetupComplete(dir))
        assertEquals(
            listOf(
                "Starting server to initialize BentoBox…",
                "Preparing gamemode server setup…",
                "Starting server to initialize gamemode addon…",
                "Applying configuration…",
                "Gamemode server ready!",
            ),
            statuses,
        )
    }

    @Test
    fun orchestratorReportsPhaseStartupFailure() = runTest {
        val dir = temp.newFolder("bento-fail")
        val controller = FakeSetupController()
        controller.onStart = { it.status = ServerStatus.CRASHED }
        var now = 0L
        val orchestrator = BentoboxSetupOrchestrator(
            controller = controller,
            delayFn = { now += it },
            nowMs = { now },
        )
        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            gamemodeType = "bskyblock",
            memoryMb = 1024,
        )
        assertEquals(
            BentoboxSetupResult.Failed(
                "Server failed to start during setup (phase 1). Check the Logs tab for details."
            ),
            result,
        )
        assertFalse(BentoboxSetupSupport.isSetupComplete(dir))
    }

    @Test
    fun orchestratorReportsReadyTimeout() = runTest {
        val dir = temp.newFolder("bento-timeout")
        val controller = FakeSetupController()
        controller.onStart = { it.status = ServerStatus.STARTING }
        var now = 0L
        val orchestrator = BentoboxSetupOrchestrator(
            controller = controller,
            timing = SetupTiming(readyTimeoutMs = 1_000L, stopTimeoutMs = 1_000L, pollIntervalMs = 500L),
            delayFn = { now += it },
            nowMs = { now },
        )
        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            gamemodeType = "bskyblock",
            memoryMb = 1024,
        )
        assertEquals(
            BentoboxSetupResult.Failed("Setup timed out. Check server logs and try again."),
            result,
        )
        assertTrue(controller.stopped.isNotEmpty())
    }
}
