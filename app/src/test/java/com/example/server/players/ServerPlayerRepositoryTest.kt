package com.example.server.players

import com.example.data.ServerEdition
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ServerPlayerRepositoryTest {
    private fun nbtBytes(
        pos: Triple<Double, Double, Double>?,
        gameType: Int?,
        gzip: Boolean,
    ): ByteArray {
        val raw = ByteArrayOutputStream()
        DataOutputStream(raw).use { out ->
            out.writeByte(10)
            out.writeUTF("")
            if (pos != null) {
                out.writeByte(9)
                out.writeUTF("Pos")
                out.writeByte(6)
                out.writeInt(3)
                out.writeDouble(pos.first)
                out.writeDouble(pos.second)
                out.writeDouble(pos.third)
            }
            if (gameType != null) {
                out.writeByte(3)
                out.writeUTF("playerGameType")
                out.writeInt(gameType)
            }
            out.writeByte(0)
        }
        if (!gzip) return raw.toByteArray()
        val compressed = ByteArrayOutputStream()
        GZIPOutputStream(compressed).use { it.write(raw.toByteArray()) }
        return compressed.toByteArray()
    }

    @Test
    fun readsJavaDirectoryUsercacheAccessListsAndPlayerdata() {
        val root = Files.createTempDirectory("minehost-java-players").toFile()
        try {
            root.resolve("server.properties").writeText("level-name=myworld\n")
            root.resolve("usercache.json").writeText(
                """[{"name":"Steve","uuid":"11111111-1111-1111-1111-111111111111"},
                   {"name":"Steve","uuid":"11111111-1111-1111-1111-111111111111"},
                   {"name":"OldName","uuid":"AAAAAAAA-AAAA-AAAA-AAAA-AAAAAAAAAAAA"}]""",
            )
            root.resolve("whitelist.json").writeText(
                """[{"uuid":"22222222-2222-2222-2222-222222222222","name":"Alex"}]""",
            )
            root.resolve("ops.json").writeText(
                """[{"uuid":"33333333-3333-3333-3333-333333333333","name":"OpPlayer","level":4,"bypassesPlayerLimit":false}]""",
            )
            root.resolve("banned-players.json").writeText(
                """[{"uuid":"44444444-4444-4444-4444-444444444444","name":"Griefer","reason":"Griefing","source":"Server","expires":"forever"}]""",
            )
            val playerdata = File(root, "myworld/playerdata").apply { mkdirs() }
            File(playerdata, "11111111-1111-1111-1111-111111111111.dat").writeBytes(
                nbtBytes(Triple(1.5, 64.0, -2.0), 1, gzip = false),
            )
            File(playerdata, "22222222-2222-2222-2222-222222222222.dat").writeBytes(
                nbtBytes(Triple(3.0, 70.0, 4.0), 0, gzip = true),
            )
            File(playerdata, "99999999-9999-9999-9999-999999999999.dat").writeBytes(
                nbtBytes(null, 2, gzip = false),
            )
            File(playerdata, "short.dat").writeBytes(nbtBytes(null, 0, gzip = false))

            val data = ServerPlayerRepository.readDirectory(root, ServerEdition.JAVA)

            assertEquals(listOf("Alex"), data.whitelist.map { it.name })
            assertEquals(listOf("OpPlayer"), data.ops.map { it.name })
            assertEquals(listOf("Griefer"), data.banned.map { it.name })
            assertEquals("Steve", data.usercache["11111111-1111-1111-1111-111111111111"])
            assertEquals("11111111-1111-1111-1111-111111111111", data.uuidForName("steve"))
            assertEquals("22222222-2222-2222-2222-222222222222", data.uuidForName("alex"))

            val names = data.allEntries.map { it.name }
            assertEquals(listOf("Alex", "Griefer", "OldName", "OpPlayer", "Steve"), names)
            assertEquals(
                listOf("22222222-2222-2222-2222-222222222222", "44444444-4444-4444-4444-444444444444", "AAAAAAAA-AAAA-AAAA-AAAA-AAAAAAAAAAAA", "33333333-3333-3333-3333-333333333333", "11111111-1111-1111-1111-111111111111"),
                data.allEntries.map { it.uuid },
            )
            assertEquals(
                SavedPlayerData(PlayerPosition(1.5, 64.0, -2.0), PlayerGameMode.CREATIVE),
                data.playerData["11111111-1111-1111-1111-111111111111"],
            )
            assertEquals(
                SavedPlayerData(PlayerPosition(3.0, 70.0, 4.0), PlayerGameMode.SURVIVAL),
                data.playerData["22222222-2222-2222-2222-222222222222"],
            )
            assertEquals(
                SavedPlayerData(null, PlayerGameMode.ADVENTURE),
                data.playerData["99999999-9999-9999-9999-999999999999"],
            )
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun readsBedrockTextListsAndBannedJson() {
        val root = Files.createTempDirectory("minehost-bedrock-players").toFile()
        try {
            root.resolve("white-list.txt").writeText("  Steve  \n# comment\nSteve\n\nAlex\n")
            root.resolve("ops.txt").writeText("Steve\nSteve\nAlex\n")
            root.resolve("banned-players.json").writeText(
                """[{"name":"Griefer","uuid":"u-1"},{"name":"NoUuid"},{"uuid":"u-2"}]""",
            )

            val data = ServerPlayerRepository.readDirectory(root, ServerEdition.BEDROCK)

            assertEquals(listOf("Steve", "Alex"), data.whitelist.map { it.name })
            assertEquals(listOf("Steve", "Steve", "Alex"), data.ops.map { it.name })
            assertEquals(listOf("Griefer", "NoUuid", null), data.banned.map { it.name })
            assertTrue(data.allEntries.isEmpty())
            assertTrue(data.nameToUuid.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun tolerantArrayParserAcceptsParenthesizedRootAndRejectsOtherRoots() {
        val root = Files.createTempDirectory("minehost-array-parser").toFile()
        try {
            root.resolve("ops.json").writeText("""({"name":"Steve","uuid":"u1"},{"name":"","uuid":""})""")
            root.resolve("whitelist.json").writeText("""[{"name":"Alex","uuid":"u2"}]""")
            root.resolve("banned-players.json").writeText("""{"name":"Ignored"}""")

            val data = ServerPlayerRepository.readDirectory(root, ServerEdition.JAVA)

            assertEquals(listOf("Steve"), data.ops.map { it.name })
            assertEquals(listOf("Alex"), data.whitelist.map { it.name })
            assertTrue(data.banned.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun readsJavaWorldStatsWithPlayTimeFallbackAndMinedSum() {
        val root = Files.createTempDirectory("minehost-world-stats").toFile()
        try {
            root.resolve("server.properties").writeText("# comment\nlevel-name=world2\n")
            root.resolve("usercache.json").writeText(
                """[{"name":"Steve","uuid":"11111111-1111-1111-1111-111111111111"}]""",
            )
            val stats = File(root, "world2/stats").apply { mkdirs() }
            File(stats, "11111111-1111-1111-1111-111111111111.json").writeText(
                """{"stats":{"minecraft:custom":{
                    "minecraft:play_time":1200,
                    "minecraft:play_one_minute":99,
                    "minecraft:walk_one_cm":12345,
                    "minecraft:aviate_one_cm":500,
                    "minecraft:mob_kills":7,
                    "minecraft:deaths":3
                  },"minecraft:mined":{"minecraft:stone":10,"minecraft:dirt":5}}}""",
            )
            val fallback = File(stats, "22222222-2222-2222-2222-222222222222.json")
            fallback.writeText(
                """{"stats":{"minecraft:custom":{"minecraft:play_time":0,"minecraft:play_one_minute":600}}}""",
            )

            val fromName = ServerPlayerRepository.readWorldStats(root, ServerEdition.JAVA, "Steve", null)
            assertNotNull(fromName)
            assertEquals(1200L, fromName!!.playTimeTicks)
            assertEquals(12345L, fromName.walkCm)
            assertEquals(500L, fromName.aviateCm)
            assertEquals(15L, fromName.blocksMined)
            assertEquals(7L, fromName.mobKills)
            assertEquals(3L, fromName.deaths)
            assertTrue(fromName.hasAny)

            val fromFallback = ServerPlayerRepository.readWorldStats(
                root,
                ServerEdition.JAVA,
                "Unknown",
                "22222222-2222-2222-2222-222222222222",
            )
            assertEquals(600L, fromFallback!!.playTimeTicks)

            assertNull(ServerPlayerRepository.readWorldStats(root, ServerEdition.BEDROCK, "Steve", null))
            assertNull(ServerPlayerRepository.readWorldStats(root, ServerEdition.JAVA, "Missing", null))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun statsWithoutRootStatsObjectOrWorldSaveReturnNull() {
        val root = Files.createTempDirectory("minehost-invalid-stats").toFile()
        try {
            root.resolve("usercache.json").writeText(
                """[{"name":"Steve","uuid":"11111111-1111-1111-1111-111111111111"}]""",
            )
            val stats = File(root, "world/players/stats").apply { mkdirs() }
            File(stats, "11111111-1111-1111-1111-111111111111.json").writeText("""{"other":{}}""")

            assertNull(ServerPlayerRepository.readWorldStats(root, ServerEdition.JAVA, "Steve", null))
        } finally {
            root.deleteRecursively()
        }
    }
}
