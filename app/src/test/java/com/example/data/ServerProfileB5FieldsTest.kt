package com.example.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.server.engine.WorldSeedMode
import com.example.server.updates.AtomicJsonFileStore
import java.io.File
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Round-trip persistence tests for the B5 additive ServerProfile batch (service-backed fields):
 * geyserEnabled, mapEnabled, skinsRestorerEnabled, optimizedConfig, performanceMode, pregenEnabled,
 * pregenRadius, idleSleepMinutes, sleepMotd, sleepKickMessage, armMrpJarPath, gamemodeType, iconSeed.
 *
 * These fields are ported from Anvil MC's ServerData; persistence uses MineHost's
 * org.json stack (no Gson), and every field round-trips through the JSON profile store.
 */
@RunWith(RobolectricTestRunner::class)
class ServerProfileB5FieldsTest {

    @get:Rule
    val mainDispatcherRule = com.example.testutil.MainDispatcherRule()
    private lateinit var context: Context
    private lateinit var serversDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        serversDir = File(context.filesDir, "servers")
        serversDir.deleteRecursively()
        serversDir.mkdirs()
    }

    private fun newRepository() = ServerProfileRepository(context)

    private fun fullDraft(name: String = "B5 Server") =
        ServerCreationDraft(
            name = name,
            engineId = "powernukkitx",
            engineVersionId = "test-version",
            bedrockVersion = "AUTO",
            worldSeed = 0L,
            worldSeedMode = WorldSeedMode.RANDOM,
            worldSeedKnown = true,
            port = 30000,
        )

    @Test
    fun b5FieldsPersistThroughRepositoryRoundTrip() = runTest {
        val repository = newRepository()
        repository.loadProfiles()

        val profile = repository.createProfile(fullDraft("RoundTrip")).getOrThrow().copy(
            geyserEnabled = true,
            mapEnabled = true,
            skinsRestorerEnabled = true,
            optimizedConfig = true,
            performanceMode = true,
            pregenEnabled = true,
            pregenRadius = 5000,
            idleSleepMinutes = 30,
            sleepMotd = "Server is sleeping",
            sleepKickMessage = "Come back later",
            armMrpJarPath = "/servers/modpacks/arm-mrp.jar",
            gamemodeType = "bentobox-survival",
            iconSeed = 42,
        )
        repository.updateProfile(profile.id, ServerProfileChanges(
            geyserEnabled = profile.geyserEnabled,
            mapEnabled = profile.mapEnabled,
            skinsRestorerEnabled = profile.skinsRestorerEnabled,
            optimizedConfig = profile.optimizedConfig,
            performanceMode = profile.performanceMode,
            pregenEnabled = profile.pregenEnabled,
            pregenRadius = profile.pregenRadius,
            idleSleepMinutes = profile.idleSleepMinutes,
            sleepMotd = profile.sleepMotd,
            sleepKickMessage = profile.sleepKickMessage,
            armMrpJarPath = profile.armMrpJarPath,
            gamemodeType = profile.gamemodeType,
            iconSeed = profile.iconSeed,
        )).getOrThrow()

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }

        assertEquals(true, restored.geyserEnabled)
        assertEquals(true, restored.mapEnabled)
        assertEquals(true, restored.skinsRestorerEnabled)
        assertEquals(true, restored.optimizedConfig)
        assertEquals(true, restored.performanceMode)
        assertEquals(true, restored.pregenEnabled)
        assertEquals(5000, restored.pregenRadius)
        assertEquals(30, restored.idleSleepMinutes)
        assertEquals("Server is sleeping", restored.sleepMotd)
        assertEquals("Come back later", restored.sleepKickMessage)
        assertEquals("/servers/modpacks/arm-mrp.jar", restored.armMrpJarPath)
        assertEquals("bentobox-survival", restored.gamemodeType)
        assertEquals(42, restored.iconSeed)
    }

    @Test
    fun creationDraftGeyserEnabledPersistsIntoProfile() = runTest {
        val repository = newRepository()
        repository.loadProfiles()
        val profile = repository.createProfile(
            fullDraft("Geyser").copy(engineId = "java_paper", geyserEnabled = true)
        ).getOrThrow()

        assertEquals(true, profile.geyserEnabled)

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }
        assertEquals(true, restored.geyserEnabled)
        assertEquals(ServerEdition.JAVA, restored.edition)
    }

    @Test
    fun creationDraftGamemodeTypePersistsIntoProfile() = runTest {
        val repository = newRepository()
        repository.loadProfiles()
        val profile = repository.createProfile(
            fullDraft("Gamemode").copy(gamemodeType = "bskyblock")
        ).getOrThrow()

        assertEquals("bskyblock", profile.gamemodeType)

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }
        assertEquals("bskyblock", restored.gamemodeType)
    }

    @Test
    fun b5FieldsDefaultWhenAbsent() = runTest {
        val repository = newRepository()
        repository.loadProfiles()
        val profile = repository.createProfile(fullDraft("Defaults")).getOrThrow()

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }

        // B5 booleans default to false; Int? fields default to null unless set.
        assertEquals(false, restored.geyserEnabled)
        assertEquals(false, restored.mapEnabled)
        assertEquals(false, restored.skinsRestorerEnabled)
        assertEquals(false, restored.optimizedConfig)
        assertEquals(false, restored.performanceMode)
        assertEquals(false, restored.pregenEnabled)
        assertNull(restored.pregenRadius)
        assertEquals(0, restored.idleSleepMinutes)
        assertNull(restored.sleepMotd)
        assertNull(restored.sleepKickMessage)
        assertNull(restored.armMrpJarPath)
        assertNull(restored.gamemodeType)
        assertNull(restored.iconSeed)
    }

    @Test
    fun b5FieldsRoundTripThroughJson() = runTest {
        val profile = ServerProfile(
            id = "b5-json-server",
            name = "B5 JSON",
            engineId = "powernukkitx",
            engineVersionId = "test-version",
            bedrockVersion = "AUTO",
            serverDirectory = "/tmp/b5",
            levelName = "world",
            worldSeed = 0L,
            worldSeedMode = WorldSeedMode.RANDOM,
            worldSeedKnown = true,
            geyserEnabled = true,
            pregenRadius = 3000,
            idleSleepMinutes = 60,
            sleepMotd = "zzz",
            armMrpJarPath = "/servers/modpacks/arm-mrp.jar",
            gamemodeType = "bentobox",
            iconSeed = 7,
        )
        val json = profile.toJson()
        val obj = JSONObject(json)

        assertTrue(obj.getBoolean("geyserEnabled"))
        assertEquals(3000, obj.getInt("pregenRadius"))
        assertEquals(60, obj.getInt("idleSleepMinutes"))
        assertEquals("zzz", obj.getString("sleepMotd"))
        assertEquals("/servers/modpacks/arm-mrp.jar", obj.getString("armMrpJarPath"))
        assertEquals("bentobox", obj.getString("gamemodeType"))
        assertEquals(7, obj.getInt("iconSeed"))
    }

    @Test
    fun b5FieldsAtomicJsonFileStoreReadsWrittenProfileFile() = runTest {
        val profile = ServerProfile(
            id = "b5-atomic-server",
            name = "Atomic",
            engineId = "powernukkitx",
            engineVersionId = "test-version",
            bedrockVersion = "AUTO",
            serverDirectory = "/tmp/b5-atomic",
            levelName = "world",
            worldSeed = 0L,
            worldSeedMode = WorldSeedMode.RANDOM,
            worldSeedKnown = true,
            optimizedConfig = true,
            pregenEnabled = true,
        )
        val file = File(serversDir, "b5-atomic-profile.json")
        AtomicJsonFileStore(file).save(profile.toJson())

        val obj = JSONObject(file.readText())
        assertTrue(obj.getBoolean("optimizedConfig"))
        assertTrue(obj.getBoolean("pregenEnabled"))
    }
}
