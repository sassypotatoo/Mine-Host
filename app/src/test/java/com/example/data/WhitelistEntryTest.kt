package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Behavior tests for the Anvil-ported [WhitelistEntry]. Expected UUID constants
 * were computed independently (MD5 name-UUID derivation), not by calling the
 * implementation under test. Robolectric provides the real org.json runtime.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WhitelistEntryTest {

    @Test
    fun `offline uuid matches independently computed vectors`() {
        assertEquals("b50ad385-829d-3141-a216-7e7d7539ba7f", WhitelistEntry.offlineUuidForName("Notch"))
        assertEquals("5627dd98-e6be-3c21-b8a8-e92344183641", WhitelistEntry.offlineUuidForName("Steve"))
        // Name derivation is case-sensitive, like vanilla offline mode.
        assertEquals("53909932-f794-33c0-9329-948045a4c1ce", WhitelistEntry.offlineUuidForName("steve"))
        assertNotEquals(
            WhitelistEntry.offlineUuidForName("Steve"),
            WhitelistEntry.offlineUuidForName("steve"),
        )
    }

    @Test
    fun `kind is BEDROCK for blank or floodgate uuids`() {
        assertEquals(WhitelistKind.BEDROCK, WhitelistEntry("Alex", "").kind)
        assertEquals(WhitelistKind.BEDROCK, WhitelistEntry("Alex", "   ").kind)
        assertEquals(
            WhitelistKind.BEDROCK,
            WhitelistEntry("Alex", "00000000-0000-0000-1234-567890abcdef").kind,
        )
    }

    @Test
    fun `kind is OFFLINE for name-derived offline uuid ignoring case`() {
        val offline = WhitelistEntry.offlineUuidForName("Notch")
        assertEquals(WhitelistKind.OFFLINE, WhitelistEntry("Notch", offline).kind)
        assertEquals(WhitelistKind.OFFLINE, WhitelistEntry("Notch", offline.uppercase()).kind)
        // Same uuid but a different name no longer matches the derivation -> Mojang.
        assertEquals(WhitelistKind.MOJANG, WhitelistEntry("Notch2", offline).kind)
    }

    @Test
    fun `kind is MOJANG for a regular online uuid`() {
        assertEquals(
            WhitelistKind.MOJANG,
            WhitelistEntry("Notch", "069a79f4-44e9-4726-a5be-fca90e38aaf5").kind,
        )
    }

    @Test
    fun `matches compares uuids when both are present`() {
        val a = WhitelistEntry("NameOne", "069a79f4-44e9-4726-a5be-fca90e38aaf5")
        val sameUuidDifferentName = WhitelistEntry("NameTwo", "069A79F4-44E9-4726-A5BE-FCA90E38AAF5")
        assertTrue(a.matches(sameUuidDifferentName))
        assertFalse(a.matches(WhitelistEntry("NameOne", "b50ad385-829d-3141-a216-7e7d7539ba7f")))
    }

    @Test
    fun `matches falls back to names when either uuid is blank`() {
        val bedrock = WhitelistEntry(".BedrockPlayer", "")
        assertTrue(bedrock.matches(WhitelistEntry(".bedrockplayer", "")))
        assertFalse(bedrock.matches(WhitelistEntry(".OtherPlayer", "")))
        // One blank uuid forces the name comparison even if the other side has a uuid.
        assertTrue(bedrock.matches(WhitelistEntry(".BEDROCKPLAYER", "069a79f4-44e9-4726-a5be-fca90e38aaf5")))
        assertFalse(bedrock.matches(WhitelistEntry(".DifferentName", "069a79f4-44e9-4726-a5be-fca90e38aaf5")))
    }

    @Test
    fun `normalizeUuid dashes 32-char undashed input only`() {
        assertEquals(
            "069a79f4-44e9-4726-a5be-fca90e38aaf5",
            WhitelistEntry.normalizeUuid("069a79f444e94726a5befca90e38aaf5"),
        )
        assertEquals(
            "069a79f4-44e9-4726-a5be-fca90e38aaf5",
            WhitelistEntry.normalizeUuid("069a79f4-44e9-4726-a5be-fca90e38aaf5"),
        )
        assertEquals("abc", WhitelistEntry.normalizeUuid("abc"))
        assertEquals("", WhitelistEntry.normalizeUuid(""))
    }

    @Test
    fun `fromJson tolerates null blank and malformed input`() {
        assertEquals(emptyList<WhitelistEntry>(), WhitelistEntry.fromJson(null))
        assertEquals(emptyList<WhitelistEntry>(), WhitelistEntry.fromJson(""))
        assertEquals(emptyList<WhitelistEntry>(), WhitelistEntry.fromJson("   "))
        assertEquals(emptyList<WhitelistEntry>(), WhitelistEntry.fromJson("not json"))
        assertEquals(emptyList<WhitelistEntry>(), WhitelistEntry.fromJson("{}"))
    }

    @Test
    fun `fromJson defaults missing fields to empty strings`() {
        val entries = WhitelistEntry.fromJson("""[{"name":"Notch"},{"uuid":"abc"},{}]""")
        assertEquals(3, entries.size)
        assertEquals(WhitelistEntry("Notch", ""), entries[0])
        assertEquals(WhitelistEntry("", "abc"), entries[1])
        assertEquals(WhitelistEntry("", ""), entries[2])
    }

    @Test
    fun `toJson returns null for empty list`() {
        assertNull(WhitelistEntry.toJson(emptyList()))
    }

    @Test
    fun `json round trip preserves entries`() {
        val entries = listOf(
            WhitelistEntry("Notch", "069a79f4-44e9-4726-a5be-fca90e38aaf5"),
            WhitelistEntry(".Bedrock", ""),
            WhitelistEntry("Steve", WhitelistEntry.offlineUuidForName("Steve")),
        )
        assertEquals(entries, WhitelistEntry.fromJson(WhitelistEntry.toJson(entries)))
    }
}
