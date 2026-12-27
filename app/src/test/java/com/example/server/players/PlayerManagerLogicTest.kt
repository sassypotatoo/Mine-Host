package com.example.server.players

import com.example.data.ServerEdition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerManagerLogicTest {
    @Test
    fun filterOrderMatchesEdition() {
        assertEquals(
            listOf(PlayerFilter.ONLINE, PlayerFilter.ALL, PlayerFilter.WHITELIST, PlayerFilter.ADMINS, PlayerFilter.BANNED),
            PlayerManagerLogic.visibleFilters(ServerEdition.JAVA),
        )
        assertEquals(
            listOf(PlayerFilter.ONLINE, PlayerFilter.WHITELIST, PlayerFilter.ADMINS),
            PlayerManagerLogic.visibleFilters(ServerEdition.BEDROCK),
        )
    }

    @Test
    fun displayNameFallsBackToUuidSuffixThenUnknown() {
        assertEquals("Steve", PlayerManagerLogic.displayName("Steve", "1234"))
        assertEquals("Player-1234abcd", PlayerManagerLogic.displayName(null, "0000-1234abcd"))
        assertEquals("Unknown", PlayerManagerLogic.displayName(null, null))
    }

    @Test
    fun nonOnlineEntriesComputeFlagsFromRawLowercaseNameOnly() {
        val refs = listOf(
            PlayerRef("Steve", "u1"),
            PlayerRef(null, "abcdef1234567890"),
            PlayerRef("ALEX", null),
        )
        val entries = PlayerManagerLogic.buildEntries(
            refs = refs,
            onlineNamesLower = setOf("steve"),
            opsNamesLower = setOf("alex"),
            whitelistNamesLower = setOf("steve"),
            bannedNamesLower = setOf("alex"),
        )
        assertEquals("Steve", entries[0].name)
        assertTrue(entries[0].online)
        assertTrue(entries[0].isWhitelisted)
        assertFalse(entries[0].isOp)
        assertNull(entries[0].gameMode)
        assertNull(entries[0].position)

        assertEquals("Player-34567890", entries[1].name)
        assertEquals("abcdef1234567890", entries[1].uuid)
        assertFalse(entries[1].online)
        assertFalse(entries[1].isOp)
        assertFalse(entries[1].isWhitelisted)
        assertFalse(entries[1].isBanned)

        assertEquals("ALEX", entries[2].name)
        assertTrue(entries[2].isOp)
        assertTrue(entries[2].isBanned)
        assertFalse(entries[2].online)
    }

    @Test
    fun onlineEntriesPreserveOrderAndApplySavedData() {
        val directory = PlayerDirectoryData(
            whitelist = listOf(PlayerRef("Steve", "uuid-1")),
            ops = listOf(PlayerRef("Alex", "uuid-2")),
            banned = emptyList(),
            nameToUuid = mapOf("steve" to "uuid-1", "alex" to "uuid-2"),
            playerData = mapOf(
                "uuid-1" to SavedPlayerData(
                    position = PlayerPosition(1.0, 64.0, -2.5),
                    gameMode = PlayerGameMode.CREATIVE,
                ),
            ),
        )
        val entries = PlayerManagerLogic.buildOnlineEntries(listOf("Alex", "Steve"), directory, ServerEdition.JAVA)
        assertEquals(listOf("Alex", "Steve"), entries.map { it.name })
        assertFalse(entries[0].isOp.not())
        assertTrue(entries[0].isOp)
        assertNull(entries[0].gameMode)
        assertNull(entries[0].position)
        assertTrue(entries[1].isWhitelisted)
        assertEquals(PlayerGameMode.CREATIVE, entries[1].gameMode)
        assertEquals(PlayerPosition(1.0, 64.0, -2.5), entries[1].position)
    }

    @Test
    fun searchMatchesRawUntrimmedQueryAgainstDisplayName() {
        val entries = listOf(
            PlayerEntry("Steve", "u1", true, null, false, false, false, null),
            PlayerEntry("Alex", "u2", true, null, false, false, false, null),
        )
        assertEquals(listOf("Steve"), PlayerManagerLogic.search(entries, "ST").map { it.name })
        assertTrue(PlayerManagerLogic.search(entries, " Steve").isEmpty())
        assertEquals(entries, PlayerManagerLogic.search(entries, ""))
    }

    @Test
    fun countsUseLiveOnlineCountAndDirectorySizes() {
        val directory = PlayerDirectoryData(
            whitelist = listOf(PlayerRef("a", null), PlayerRef("b", null)),
            ops = listOf(PlayerRef("a", null)),
            banned = listOf(PlayerRef("c", null)),
            allEntries = listOf(PlayerRef("a", null), PlayerRef("b", null), PlayerRef("c", null), PlayerRef("d", null)),
        )
        assertEquals(2, PlayerManagerLogic.countFor(PlayerFilter.ONLINE, 2, directory))
        assertEquals(4, PlayerManagerLogic.countFor(PlayerFilter.ALL, 2, directory))
        assertEquals(2, PlayerManagerLogic.countFor(PlayerFilter.WHITELIST, 2, directory))
        assertEquals(1, PlayerManagerLogic.countFor(PlayerFilter.ADMINS, 2, directory))
        assertEquals(1, PlayerManagerLogic.countFor(PlayerFilter.BANNED, 2, directory))
    }

    @Test
    fun statsHelpersFormatDistancesAndPlaytime() {
        assertFalse(PlayerManagerLogic.isKilometerDistance(99_999L))
        assertTrue(PlayerManagerLogic.isKilometerDistance(100_000L))
        assertEquals(999.99, PlayerManagerLogic.distanceMeters(99_999L), 0.0001)
        assertEquals(1_200L, PlayerManagerLogic.playTimeParts(1_440_000L).first)
        assertEquals(0L, PlayerManagerLogic.playTimeParts(1_440_000L).second)
        assertEquals(0L, PlayerManagerLogic.playTimeParts(2_390L).first)
        assertEquals(1L, PlayerManagerLogic.playTimeParts(2_390L).second)
    }

    @Test
    fun commandBuildersMatchRecoveredJavaAndBedrockStrings() {
        assertEquals("tp Steve Alex", PlayerCommandBuilder.teleport("Steve", "Alex", ServerEdition.JAVA))
        assertEquals("tp \"Steve Smith\" \"Alex_2\"", PlayerCommandBuilder.teleport("Steve Smith", "Alex_2", ServerEdition.BEDROCK))
        assertEquals("whitelist remove Steve", PlayerCommandBuilder.whitelistRemove("Steve", ServerEdition.JAVA))
        assertEquals("whitelist add \"A B\"", PlayerCommandBuilder.whitelistAdd("A B", ServerEdition.BEDROCK))
        assertEquals("tell \"A B\" hi there", PlayerCommandBuilder.whisper("A B", "hi\nthere", ServerEdition.BEDROCK))
        assertEquals(
            "tellraw Steve [{\"text\":\"[\",\"color\":\"dark_gray\"},{\"text\":\"ADMIN\",\"color\":\"green\",\"bold\":true},{\"text\":\"] \",\"color\":\"dark_gray\"},{\"text\":\"hi \\\"there\\\"\",\"color\":\"white\"}]",
            PlayerCommandBuilder.whisper("Steve", "hi \"there\"", ServerEdition.JAVA),
        )
        assertEquals("kick Steve", PlayerCommandBuilder.kick("Steve", ServerEdition.JAVA))
        assertEquals("effect give Steve minecraft:saturation 1 255", PlayerCommandBuilder.feed("Steve", ServerEdition.JAVA))
        assertEquals("effect \"A B\" saturation 1 255", PlayerCommandBuilder.feed("A B", ServerEdition.BEDROCK))
        assertEquals("effect give Steve minecraft:instant_health 1 10", PlayerCommandBuilder.heal("Steve", ServerEdition.JAVA))
        assertEquals("effect \"A B\" instant_health 1 10", PlayerCommandBuilder.heal("A B", ServerEdition.BEDROCK))
        assertEquals("ban Steve", PlayerCommandBuilder.ban("Steve", ServerEdition.JAVA))
        assertEquals("ban \"A B\" \"Banned by an operator\"", PlayerCommandBuilder.ban("A B", ServerEdition.BEDROCK))
        assertEquals("pardon \"A B\"", PlayerCommandBuilder.pardon("A B", ServerEdition.BEDROCK))
        assertEquals("op Steve", PlayerCommandBuilder.op("Steve", ServerEdition.JAVA))
        assertEquals("deop Steve", PlayerCommandBuilder.deop("Steve", ServerEdition.JAVA))
        assertEquals("gamemode creative \"A B\"", PlayerCommandBuilder.gamemode("A B", PlayerGameMode.CREATIVE, ServerEdition.BEDROCK))
        assertEquals(
            "gamemode spectator Steve",
            PlayerCommandBuilder.gamemode("Steve", PlayerGameMode.SPECTATOR, ServerEdition.JAVA),
        )
        assertEquals("tp \"AB\" \"CD\"", PlayerCommandBuilder.teleport("\"A\"\"B\"", "CD", ServerEdition.BEDROCK))
        assertNull(PlayerCommandBuilder.kick("   ", ServerEdition.JAVA))
        assertNull(PlayerCommandBuilder.kick("a".repeat(65), ServerEdition.JAVA))
        assertEquals("Steve", PlayerCommandBuilder.sanitizePlayerName("Ste\r\nve"))
    }
}
