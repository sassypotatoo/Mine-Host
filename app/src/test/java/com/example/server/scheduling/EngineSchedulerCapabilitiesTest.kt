package com.example.server.scheduling

import com.example.data.ServerProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EngineSchedulerCapabilitiesTest {

    @Test
    fun `java engines support save-all and modern tellraw`() {
        for (engineId in listOf("java_paper", "java_vanilla", "java_fabric", "java_forge", "java_neoforge")) {
            assertTrue(engineId, EngineSchedulerCapabilities.supportsSaveAll(engineId))
            assertFalse(engineId, EngineSchedulerCapabilities.isLegacyTellraw(engineId))
        }
    }

    @Test
    fun `bedrock engines use legacy tellraw and do not advertise java save-all`() {
        for (engineId in listOf(
            "bedrock_power_nukkit_x",
            "bedrock_power_nukkit_x_experimental",
            "bedrock_power_nukkit",
            "bedrock_nukkit",
            "bedrock_cloudburst_nukkit",
            "nukkit-mot",
        )) {
            assertFalse(engineId, EngineSchedulerCapabilities.supportsSaveAll(engineId))
            assertTrue(engineId, EngineSchedulerCapabilities.isLegacyTellraw(engineId))
        }
    }

    @Test
    fun `unknown or missing engine has no save-all capability`() {
        assertFalse(EngineSchedulerCapabilities.supportsSaveAll(null))
        assertFalse(EngineSchedulerCapabilities.supportsSaveAll(""))
        assertFalse(EngineSchedulerCapabilities.supportsSaveAll("unknown_engine"))
    }

    @Test
    fun `backup capability requires an existing real server directory`() {
        val missing = File(System.getProperty("java.io.tmpdir"), "minehost-missing-${System.nanoTime()}")
        assertFalse(EngineSchedulerCapabilities.supportsBackup(null))
        assertFalse(EngineSchedulerCapabilities.supportsBackup(profile(missing.absolutePath)))
        val existing = File(System.getProperty("java.io.tmpdir"), "minehost-existing-${System.nanoTime()}")
        try {
            assertTrue(existing.mkdirs())
            assertTrue(EngineSchedulerCapabilities.supportsBackup(profile(existing.absolutePath)))
        } finally {
            existing.deleteRecursively()
        }
    }

    private fun profile(dir: String): ServerProfile =
        ServerProfile(
            id = "p1",
            name = "Test",
            engineId = "java_paper",
            engineVersionId = "v1",
            bedrockVersion = "1.21",
            serverDirectory = dir,
            levelName = "world",
            worldSeed = 0L,
            worldSeedMode = com.example.server.engine.WorldSeedMode.RANDOM,
            worldSeedKnown = true,
        )
}
