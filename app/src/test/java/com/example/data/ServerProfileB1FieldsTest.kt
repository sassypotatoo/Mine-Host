package com.example.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.server.engine.WorldSeedMode
import com.example.server.updates.AtomicJsonFileStore
import java.io.File
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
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
 * Round-trip persistence tests for the first additive ServerProfile batch (B1):
 * viewDistance, simulationDistance, hardcore, whitelistEnabled, whitelistEntries,
 * scheduledTasks, javaStartFlags, javaProgramArgs, customJarPath, gameRules.
 *
 * These fields are ported from Anvil MC's ServerData; persistence uses MineHost's
 * org.json stack (no Gson), and the whitelist/scheduled-task JSON strings round-trip
 * through the already-CI-verified WhitelistEntry and ScheduledTask models.
 */
@RunWith(RobolectricTestRunner::class)
class ServerProfileB1FieldsTest {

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

    private fun fullDraft(name: String = "B1 Server") =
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
    fun b1FieldsPersistThroughRepositoryRoundTrip() = runTest {
        val repository = newRepository()
        repository.loadProfiles()

        val profile = repository.createProfile(fullDraft("RoundTrip")).getOrThrow().copy(
            viewDistance = 12,
            simulationDistance = 8,
            hardcore = true,
            whitelistEnabled = true,
            whitelistEntries = WhitelistEntry.toJson(
                listOf(
                    WhitelistEntry("Notch", WhitelistEntry.offlineUuidForName("Notch")),
                    WhitelistEntry("Steve", "5627dd98-e6be-3c21-b8a8-e92344183641"),
                ),
            ),
            scheduledTasks = ScheduledTask.toJson(
                listOf(
                    ScheduledTask(id = "task-1", action = ScheduledAction.BACKUP.name, everyMinutes = 60),
                    ScheduledTask(id = "task-2", action = ScheduledAction.ANNOUNCE.name, payload = "hello", dailyAtMinutes = 720),
                ),
            ),
            javaStartFlags = "-Xmx2G -XX:+UseG1GC",
            javaProgramArgs = "--nogui",
            customJarPath = "/servers/custom/server.jar",
            gameRules = "{\"doDaylightCycle\":false}",
            jreVersion = "21",
        )
        repository.updateProfile(profile.id, ServerProfileChanges(
            viewDistance = profile.viewDistance,
            simulationDistance = profile.simulationDistance,
            hardcore = profile.hardcore,
            whitelistEnabled = profile.whitelistEnabled,
            whitelistEntries = profile.whitelistEntries,
            scheduledTasks = profile.scheduledTasks,
            javaStartFlags = profile.javaStartFlags,
            javaProgramArgs = profile.javaProgramArgs,
            customJarPath = profile.customJarPath,
            gameRules = profile.gameRules,
            jreVersion = profile.jreVersion,
        )).getOrThrow()

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }

        assertEquals(12, restored.viewDistance)
        assertEquals(8, restored.simulationDistance)
        assertTrue(restored.hardcore)
        assertTrue(restored.whitelistEnabled)
        assertEquals(profile.whitelistEntries, restored.whitelistEntries)
        assertEquals(profile.scheduledTasks, restored.scheduledTasks)
        assertEquals("-Xmx2G -XX:+UseG1GC", restored.javaStartFlags)
        assertEquals("--nogui", restored.javaProgramArgs)
        assertEquals("/servers/custom/server.jar", restored.customJarPath)
        assertEquals("{\"doDaylightCycle\":false}", restored.gameRules)
        assertEquals("21", restored.jreVersion)
    }

    @Test
    fun b1FieldsDefaultWhenAbsent() = runTest {
        val repository = newRepository()
        repository.loadProfiles()
        val profile = repository.createProfile(fullDraft("Defaults")).getOrThrow()

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }

        assertNull(restored.viewDistance)
        assertNull(restored.simulationDistance)
        assertFalse(restored.hardcore)
        assertFalse(restored.whitelistEnabled)
        assertNull(restored.whitelistEntries)
        assertNull(restored.scheduledTasks)
        assertNull(restored.javaStartFlags)
        assertNull(restored.javaProgramArgs)
        assertNull(restored.customJarPath)
        assertNull(restored.gameRules)
        assertNull(restored.jreVersion)
    }

    @Test
    fun whitelistEntriesRoundTripsThroughPortedModel() = runTest {
        val repository = newRepository()
        repository.loadProfiles()
        val profile = repository.createProfile(fullDraft("Whitelist")).getOrThrow()

        val entries = listOf(
            WhitelistEntry("Notch", WhitelistEntry.offlineUuidForName("Notch")),
            WhitelistEntry("BedrockPlayer", ""),
        )
        repository.updateProfile(profile.id, ServerProfileChanges(
            whitelistEnabled = true,
            whitelistEntries = WhitelistEntry.toJson(entries),
        )).getOrThrow()

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }

        val parsed = WhitelistEntry.fromJson(restored.whitelistEntries)
        assertEquals(2, parsed.size)
        assertEquals("Notch", parsed[0].name)
        assertEquals(WhitelistEntry.offlineUuidForName("Notch"), parsed[0].uuid)
        assertEquals(WhitelistKind.BEDROCK, parsed[1].kind)
    }

    @Test
    fun scheduledTasksRoundTripsThroughPortedModel() = runTest {
        val repository = newRepository()
        repository.loadProfiles()
        val profile = repository.createProfile(fullDraft("Scheduled")).getOrThrow()

        val tasks = listOf(
            ScheduledTask(id = "t1", action = ScheduledAction.RESTART.name, everyMinutes = 120, onlyWithPlayers = true),
            ScheduledTask(id = "t2", action = ScheduledAction.SET_TIME.name, payload = "day", dailyAtMinutes = 0),
        )
        repository.updateProfile(profile.id, ServerProfileChanges(
            scheduledTasks = ScheduledTask.toJson(tasks),
        )).getOrThrow()

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }

        val parsed = ScheduledTask.fromJson(restored.scheduledTasks)
        assertEquals(2, parsed.size)
        assertEquals(ScheduledAction.RESTART, parsed[0].actionEnum)
        assertEquals(120, parsed[0].everyMinutes)
        assertTrue(parsed[0].onlyWithPlayers)
        assertEquals(ScheduledAction.SET_TIME, parsed[1].actionEnum)
        assertEquals("day", parsed[1].payload)
    }

    @Test
    fun emptyListsSerializeToNull() = runTest {
        val profile = ServerProfile(
            id = "empty-list-server",
            name = "Empty",
            engineId = "powernukkitx",
            engineVersionId = "test-version",
            bedrockVersion = "AUTO",
            serverDirectory = "/tmp/empty",
            levelName = "world",
            worldSeed = 0L,
            worldSeedMode = WorldSeedMode.RANDOM,
            worldSeedKnown = true,
        )
        val json = profile.toJson()
        val obj = JSONObject(json)
        assertNull("Empty whitelist list serializes to JSON null", obj.opt("whitelistEntries"))
        assertNull("Empty scheduled-tasks list serializes to JSON null", obj.opt("scheduledTasks"))

        // Re-parsing JSON null keeps empty list.
        assertEquals(emptyList<WhitelistEntry>(), WhitelistEntry.fromJson(obj.optString("whitelistEntries")))
        assertEquals(emptyList<ScheduledTask>(), ScheduledTask.fromJson(obj.optString("scheduledTasks")))
    }

    @Test
    fun malformedTaskPayloadDropsUnknownActions() = runTest {
        val json = JSONArray().apply {
            put(
                JSONObject()
                    .put("id", "t-bad")
                    .put("action", "NOT_A_REAL_ACTION")
                    .put("payload", "x"),
            )
            put(
                JSONObject()
                    .put("id", "t-good")
                    .put("action", ScheduledAction.SAVE.name)
                    .put("enabled", true),
            )
        }.toString()

        val tasks = ScheduledTask.fromJson(json)
        assertEquals(1, tasks.size)
        assertEquals(ScheduledAction.SAVE, tasks[0].actionEnum)
    }

    @Test
    fun atomicJsonFileStoreReadsWrittenProfileFile() = runTest {
        val profile = ServerProfile(
            id = "atomic-store-server",
            name = "Atomic",
            engineId = "powernukkitx",
            engineVersionId = "test-version",
            bedrockVersion = "AUTO",
            serverDirectory = "/tmp/atomic",
            levelName = "world",
            worldSeed = 0L,
            worldSeedMode = WorldSeedMode.RANDOM,
            worldSeedKnown = true,
            whitelistEnabled = true,
            javaStartFlags = "-Xmx1G",
        )
        val file = File(serversDir, "atomic-profile.json")
        AtomicJsonFileStore(file).save(profile.toJson())

        val obj = JSONObject(file.readText())
        assertTrue(obj.getBoolean("whitelistEnabled"))
        assertEquals("-Xmx1G", obj.getString("javaStartFlags"))
    }
}
