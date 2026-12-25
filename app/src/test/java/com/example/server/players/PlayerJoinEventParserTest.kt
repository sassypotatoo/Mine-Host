package com.example.server.players

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerJoinEventParserTest {

    @Test
    fun parsesJavaJoinWithServerPrefix() {
        assertEquals("Steve", EnginePlayerListParser.parseJoinedName("[12:00:00] [Server thread/INFO]: Steve joined the game"))
    }

    @Test
    fun parsesColoredAndAnsiJoin() {
        assertEquals(
            "Alex",
            EnginePlayerListParser.parseJoinedName("\u001B[32m[12:00:00]\u001B[0m §aAlex joined the game"),
        )
    }

    @Test
    fun parsesBedrockJoinForms() {
        assertEquals("BedrockPlayer", EnginePlayerListParser.parseJoinedName("Player BedrockPlayer connected"))
        assertEquals("NukkitPlayer", EnginePlayerListParser.parseJoinedName("Player connected: NukkitPlayer"))
    }

    @Test
    fun parsesFloodgateLoggedInJoin() {
        assertEquals(
            "Steve",
            EnginePlayerListParser.parseJoinedName(
                "Floodgate player who is logged in as Steve 123e4567-e89b-12d3-a456-426614174000 joined",
            ),
        )
    }

    @Test
    fun parsesFloodgateLoginNameAndUuid() {
        assertEquals(
            "Steve" to "123e4567-e89b-12d3-a456-426614174000",
            EnginePlayerListParser.parseFloodgateLogin(
                "[12:00:00] [Server thread/INFO]: Floodgate player who is logged in as Steve 123e4567-e89b-12d3-a456-426614174000 joined",
            ),
        )
    }

    @Test
    fun floodgateLoginParserRequiresDashedUuidAndJoinLine() {
        assertNull(
            EnginePlayerListParser.parseFloodgateLogin(
                "Floodgate player who is logged in as Steve not-a-uuid joined",
            ),
        )
        assertNull(
            EnginePlayerListParser.parseFloodgateLogin(
                "Floodgate player who is logged in as Steve 123e4567-e89b-12d3-a456-426614174000",
            ),
        )
    }

    @Test
    fun detectsBedrockWhitelistDisconnectLine() {
        assertTrue(
            EnginePlayerListParser.isBedrockWhitelistDisconnect(
                "Steve_2 has disconnected from the Java server because of You are not whitelisted",
            ),
        )
        assertFalse(
            EnginePlayerListParser.isBedrockWhitelistDisconnect(
                "[12:00:00] [Server thread/INFO]: Disconnecting Alex: You are not white-listed on this server!",
            ),
        )
        assertFalse(EnginePlayerListParser.isBedrockWhitelistDisconnect("Alex lost connection: Timed out"))
    }

    @Test
    fun joinParserDoesNotTreatListHeaderAsJoin() {
        assertNull(EnginePlayerListParser.parseJoinedName("There are 1/20 players online: Steve"))
        assertNull(EnginePlayerListParser.parseJoinedName("Online players (1): Steve"))
    }

    @Test
    fun parsesJavaWhitelistDisconnectingLine() {
        assertEquals(
            "Alex",
            EnginePlayerListParser.parseWhitelistRejection(
                "[12:00:00] [Server thread/INFO]: Disconnecting Alex: You are not white-listed on this server!",
            ),
        )
    }

    @Test
    fun parsesLostConnectionWhitelistLine() {
        assertEquals(
            "Alex",
            EnginePlayerListParser.parseWhitelistRejection(
                "Alex lost connection: You are not white-listed on this server!",
            ),
        )
    }

    @Test
    fun parsesDisconnectedBecauseOfWhitelistLine() {
        assertEquals(
            "Steve_2",
            EnginePlayerListParser.parseWhitelistRejection(
                "Steve_2 has disconnected from the Java server because of You are not whitelisted",
            ),
        )
    }

    @Test
    fun ignoresNonWhitelistDisconnect() {
        assertNull(EnginePlayerListParser.parseWhitelistRejection("Alex lost connection: Timed out"))
        assertNull(
            EnginePlayerListParser.parseWhitelistRejection(
                "[12:00:00] [Server thread/INFO]: Disconnecting Alex: Kicked by an operator",
            ),
        )
    }

    @Test
    fun rejectsInvalidAndOverlongNames() {
        assertNull(EnginePlayerListParser.parseWhitelistRejection("Disconnecting : not white-listed"))
        assertNull(EnginePlayerListParser.parseWhitelistRejection("Disconnecting ThisNameIsWayTooLong: not white-listed"))
        assertNull(EnginePlayerListParser.parseWhitelistRejection("Disconnecting bad/name: not white-listed"))
    }

    @Test
    fun existingParseStillReturnsWhitelistRejectedName() {
        val parsed = EnginePlayerListParser.parse(
            "java_paper",
            "[12:00:00] [Server thread/INFO]: Disconnecting Alex: You are not white-listed on this server!",
        )
        assertEquals("Alex", parsed.whitelistRejectedName)
    }
}
