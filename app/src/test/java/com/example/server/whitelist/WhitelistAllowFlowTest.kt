package com.example.server.whitelist

import com.example.data.WhitelistEntry
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WhitelistAllowFlowTest {

    @get:Rule
    val tempFolder = TemporaryFolder()
    private lateinit var serverDir: File
    private lateinit var whitelistJson: File

    @Before
    fun setup() {
        serverDir = tempFolder.newFolder("server")
        whitelistJson = File(serverDir, "whitelist.json")
    }

    private fun setOnlineMode(value: String) {
        File(serverDir, "server.properties").writeText("online-mode=$value\n")
    }

    @Test
    fun uuidPathWritesLowercasedUuidAndReloads() {
        val outcome = WhitelistAllowFlow.allowPlayer(
            "FloodgateUser",
            "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeffff".uppercase(),
            serverDir,
        )
        assertTrue(outcome.allowed)
        assertEquals(listOf("whitelist reload"), outcome.consoleCommands)
        assertNotNull(outcome.successLog)
        val array = JSONArray(whitelistJson.readText())
        assertEquals("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeffff", array.getJSONObject(0).getString("uuid"))
        assertEquals("FloodgateUser", array.getJSONObject(0).getString("name"))
    }

    @Test
    fun uuidPathRejectsMalformedUuid() {
        val outcome = WhitelistAllowFlow.allowPlayer("User", "not-a-uuid", serverDir)
        assertFalse(outcome.allowed)
        assertTrue(outcome.consoleCommands.isEmpty())
        assertNull(outcome.successLog)
        assertFalse(whitelistJson.exists())
    }

    @Test
    fun uuidPathRejectsNameWithWhitespace() {
        val outcome = WhitelistAllowFlow.allowPlayer(
            "bad name",
            "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeffff",
            serverDir,
        )
        assertFalse(outcome.allowed)
        assertFalse(whitelistJson.exists())
    }

    @Test
    fun uuidPathAllowsFloodgateStyleDottedName() {
        val outcome = WhitelistAllowFlow.allowPlayer(
            ".BedrockUser",
            "00000000-0000-0000-0000-000000000001",
            serverDir,
        )
        assertTrue(outcome.allowed)
        assertEquals(1, JSONArray(whitelistJson.readText()).length())
    }

    @Test
    fun offlineModeDerivesOfflineUuidAndReloads() {
        setOnlineMode("false")
        val outcome = WhitelistAllowFlow.allowPlayer("Notch", null, serverDir)
        assertTrue(outcome.allowed)
        assertEquals(listOf("whitelist reload"), outcome.consoleCommands)
        val array = JSONArray(whitelistJson.readText())
        assertEquals(
            "offline UUID is the vanilla name-derived one",
            WhitelistEntry.offlineUuidForName("Notch"),
            array.getJSONObject(0).getString("uuid"),
        )
        // Independent known vector from the model batch.
        assertEquals("b50ad385-829d-3141-a216-7e7d7539ba7f", array.getJSONObject(0).getString("uuid"))
    }

    @Test
    fun onlineModeUsesConsoleAddWithoutTouchingFile() {
        setOnlineMode("true")
        val outcome = WhitelistAllowFlow.allowPlayer("Notch", null, serverDir)
        assertTrue(outcome.allowed)
        assertEquals(listOf("whitelist add Notch"), outcome.consoleCommands)
        assertFalse(whitelistJson.exists())
    }

    @Test
    fun missingOnlineModeKeyAlsoUsesConsoleAdd() {
        // Anvil compares against Boolean.FALSE explicitly; null does not qualify.
        val outcome = WhitelistAllowFlow.allowPlayer("Notch", null, serverDir)
        assertTrue(outcome.allowed)
        assertEquals(listOf("whitelist add Notch"), outcome.consoleCommands)
        assertFalse(whitelistJson.exists())
    }

    @Test
    fun javaNameValidationRejectsIllegalCharacters() {
        setOnlineMode("false")
        assertFalse(WhitelistAllowFlow.allowPlayer("bad.name", null, serverDir).allowed)
        assertFalse(WhitelistAllowFlow.allowPlayer("has space", null, serverDir).allowed)
        assertFalse(WhitelistAllowFlow.allowPlayer("way_too_long_player_name", null, serverDir).allowed)
        assertFalse(whitelistJson.exists())
    }

    @Test
    fun successLogPreservesAnvilMessageBody() {
        setOnlineMode("true")
        val outcome = WhitelistAllowFlow.allowPlayer("Notch", null, serverDir)
        assertEquals("[MineHost] Added Notch to the whitelist, they can join now", outcome.successLog)
    }
}
