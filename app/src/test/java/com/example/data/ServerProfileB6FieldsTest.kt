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
 * Round-trip persistence tests for the B6 additive ServerProfile batch (backend-adapted fields):
 * backupUid, joinNotifications, joinRequests, autoBackupOnStop, autoBackupKeep, libraryKey.
 *
 * These fields are ported from Anvil MC's ServerData and adapted for MineHost's backend;
 * persistence uses MineHost's org.json stack (no Gson), and every field round-trips
 * through the JSON profile store.
 */
@RunWith(RobolectricTestRunner::class)
class ServerProfileB6FieldsTest {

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

    private fun fullDraft(name: String = "B6 Server") =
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
    fun b6FieldsPersistThroughRepositoryRoundTrip() = runTest {
        val repository = newRepository()
        repository.loadProfiles()

        val profile = repository.createProfile(fullDraft("RoundTrip")).getOrThrow().copy(
            backupUid = "drive-backup-uid-123",
            joinNotifications = true,
            joinRequests = true,
            autoBackupOnStop = true,
            autoBackupKeep = 10,
            libraryKey = "jre-21-bundled",
        )
        repository.updateProfile(profile.id, ServerProfileChanges(
            backupUid = profile.backupUid,
            joinNotifications = profile.joinNotifications,
            joinRequests = profile.joinRequests,
            autoBackupOnStop = profile.autoBackupOnStop,
            autoBackupKeep = profile.autoBackupKeep,
            libraryKey = profile.libraryKey,
        )).getOrThrow()

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }

        assertEquals("drive-backup-uid-123", restored.backupUid)
        assertEquals(true, restored.joinNotifications)
        assertEquals(true, restored.joinRequests)
        assertEquals(true, restored.autoBackupOnStop)
        assertEquals(10, restored.autoBackupKeep)
        assertEquals("jre-21-bundled", restored.libraryKey)
    }

    @Test
    fun b6FieldsDefaultWhenAbsent() = runTest {
        val repository = newRepository()
        repository.loadProfiles()
        val profile = repository.createProfile(fullDraft("Defaults")).getOrThrow()

        val reloaded = newRepository()
        reloaded.loadProfiles()
        val restored = reloaded.profiles.value.first { it.id == profile.id }

        // B6 booleans default to false where specified, null otherwise; String?/Int? default to null.
        assertNull(restored.backupUid)
        assertNull(restored.joinNotifications)
        assertNull(restored.joinRequests)
        assertEquals(false, restored.autoBackupOnStop)
        assertNull(restored.autoBackupKeep)
        assertNull(restored.libraryKey)
    }

    @Test
    fun b6FieldsRoundTripThroughJson() = runTest {
        val profile = ServerProfile(
            id = "b6-json-server",
            name = "B6 JSON",
            engineId = "powernukkitx",
            engineVersionId = "test-version",
            bedrockVersion = "AUTO",
            serverDirectory = "/tmp/b6",
            levelName = "world",
            worldSeed = 0L,
            worldSeedMode = WorldSeedMode.RANDOM,
            worldSeedKnown = true,
            backupUid = "drive-backup-uid-456",
            joinNotifications = false,
            joinRequests = true,
            autoBackupOnStop = true,
            autoBackupKeep = 5,
            libraryKey = "jre-17-bundled",
        )
        val json = profile.toJson()
        val obj = JSONObject(json)

        assertEquals("drive-backup-uid-456", obj.getString("backupUid"))
        assertFalse(obj.getBoolean("joinNotifications"))
        assertTrue(obj.getBoolean("joinRequests"))
        assertTrue(obj.getBoolean("autoBackupOnStop"))
        assertEquals(5, obj.getInt("autoBackupKeep"))
        assertEquals("jre-17-bundled", obj.getString("libraryKey"))
    }

    @Test
    fun b6FieldsAtomicJsonFileStoreReadsWrittenProfileFile() = runTest {
        val profile = ServerProfile(
            id = "b6-atomic-server",
            name = "Atomic",
            engineId = "powernukkitx",
            engineVersionId = "test-version",
            bedrockVersion = "AUTO",
            serverDirectory = "/tmp/b6-atomic",
            levelName = "world",
            worldSeed = 0L,
            worldSeedMode = WorldSeedMode.RANDOM,
            worldSeedKnown = true,
            autoBackupOnStop = true,
            libraryKey = "jre-21-bundled",
        )
        val file = File(serversDir, "b6-atomic-profile.json")
        AtomicJsonFileStore(file).save(profile.toJson())

        val obj = JSONObject(file.readText())
        assertTrue(obj.getBoolean("autoBackupOnStop"))
        assertEquals("jre-21-bundled", obj.getString("libraryKey"))
    }
}
