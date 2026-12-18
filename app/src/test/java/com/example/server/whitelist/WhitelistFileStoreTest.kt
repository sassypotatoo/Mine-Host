package com.example.server.whitelist

import com.example.data.WhitelistEntry
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WhitelistFileStoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()
    private lateinit var serverDir: File
    private lateinit var whitelistJson: File

    @Before
    fun setup() {
        serverDir = tempFolder.newFolder("server")
        whitelistJson = File(serverDir, "whitelist.json")
    }

    @Test
    fun addEntryCreatesFileWithVanillaShape() {
        assertTrue(WhitelistFileStore.addEntry("Notch", "uuid-1", whitelistJson))
        val array = JSONArray(whitelistJson.readText())
        assertEquals(1, array.length())
        assertEquals("Notch", array.getJSONObject(0).getString("name"))
        assertEquals("uuid-1", array.getJSONObject(0).getString("uuid"))
        assertFalse("tmp file must not remain after rename", File(serverDir, "whitelist.json.tmp").exists())
    }

    @Test
    fun addEntryDedupsByNameIgnoringCase() {
        assertTrue(WhitelistFileStore.addEntry("Notch", "uuid-1", whitelistJson))
        assertTrue(WhitelistFileStore.addEntry("NOTCH", "uuid-2", whitelistJson))
        assertEquals(1, JSONArray(whitelistJson.readText()).length())
    }

    @Test
    fun addEntryDedupsByUuidIgnoringCase() {
        assertTrue(WhitelistFileStore.addEntry("Notch", "AAAA-BBBB", whitelistJson))
        assertTrue(WhitelistFileStore.addEntry("Other", "aaaa-bbbb", whitelistJson))
        assertEquals(1, JSONArray(whitelistJson.readText()).length())
    }

    @Test
    fun addEntryAppendsDistinctPlayers() {
        assertTrue(WhitelistFileStore.addEntry("Notch", "uuid-1", whitelistJson))
        assertTrue(WhitelistFileStore.addEntry("Steve", "uuid-2", whitelistJson))
        assertEquals(2, JSONArray(whitelistJson.readText()).length())
    }

    @Test
    fun malformedExistingFileFailsWithoutClobbering() {
        whitelistJson.writeText("{not valid json")
        assertFalse(WhitelistFileStore.addEntry("Notch", "uuid-1", whitelistJson))
        assertEquals("{not valid json", whitelistJson.readText())
    }

    @Test
    fun blankExistingFileIsTreatedAsEmptyArray() {
        whitelistJson.writeText("   ")
        assertTrue(WhitelistFileStore.addEntry("Notch", "uuid-1", whitelistJson))
        assertEquals(1, JSONArray(whitelistJson.readText()).length())
    }

    @Test
    fun saveAllEmptyListWritesEmptyJsonArray() {
        assertTrue(WhitelistFileStore.saveAll(emptyList(), whitelistJson))
        assertEquals("[]", whitelistJson.readText())
    }

    @Test
    fun readEntriesToleratesMissingFile() {
        assertEquals(emptyList<WhitelistEntry>(), WhitelistFileStore.readEntries(whitelistJson))
    }

    @Test
    fun readOnlineModeMatrix() {
        assertNull("missing server.properties", WhitelistFileStore.readOnlineMode(serverDir))
        val props = File(serverDir, "server.properties")
        props.writeText("max-players=20\n")
        assertNull("key absent", WhitelistFileStore.readOnlineMode(serverDir))
        props.writeText("online-mode=true\n")
        assertEquals(true, WhitelistFileStore.readOnlineMode(serverDir))
        props.writeText("  online-mode=false  \n")
        assertEquals(false, WhitelistFileStore.readOnlineMode(serverDir))
        props.writeText("online-mode=True\n")
        assertEquals("value is lowercased", true, WhitelistFileStore.readOnlineMode(serverDir))
        props.writeText("ONLINE-MODE=true\n")
        assertNull("key match is case-sensitive", WhitelistFileStore.readOnlineMode(serverDir))
        props.writeText("online-mode = true\n")
        assertNull("space before '=' does not match", WhitelistFileStore.readOnlineMode(serverDir))
        props.writeText("online-mode=1\n")
        assertEquals("only literal 'true' is true", false, WhitelistFileStore.readOnlineMode(serverDir))
    }
}
