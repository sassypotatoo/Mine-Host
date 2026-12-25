package com.example.server.sleep

import com.example.data.ServerEdition
import com.example.data.ServerProfile
import com.example.javaedition.JavaStatusPingProbe
import com.example.server.engine.WorldSeedMode
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer

@RunWith(RobolectricTestRunner::class)
class SleepProtocolTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun profile(
        edition: ServerEdition,
        port: Int = 25565,
        serverDirectory: String = "",
        gameMode: String = "0",
        name: String = "Test Server",
        maxPlayers: Int = 20,
        sleepMotd: String? = null,
        sleepKickMessage: String? = null,
    ) = ServerProfile(
        id = "s1",
        name = name,
        engineId = "paper",
        engineVersionId = "v1",
        bedrockVersion = "AUTO",
        serverDirectory = serverDirectory,
        levelName = "world",
        worldSeed = 0L,
        worldSeedMode = WorldSeedMode.RANDOM,
        worldSeedKnown = true,
        gameMode = gameMode,
        port = port,
        maxPlayers = maxPlayers,
        edition = edition,
        sleepMotd = sleepMotd,
        sleepKickMessage = sleepKickMessage,
    )

    private fun varInt(value: Int): ByteArray =
        ByteArrayOutputStream().also { JavaStatusPingProbe.writeVarInt(it, value) }.toByteArray()

    private fun stringPayload(value: String): ByteArray {
        val bytes = value.toByteArray(Charsets.UTF_8)
        return varInt(bytes.size) + bytes
    }

    // ── Face ─────────────────────────────────────────────────────────────

    @Test
    fun faceDefaultsMatchAnvilForBothEditions() {
        listOf(ServerEdition.JAVA, ServerEdition.BEDROCK).forEach { edition ->
            val face = SleepFace.fromProfile(
                profile(edition, sleepMotd = "   ", sleepKickMessage = "\t", name = "My World", maxPlayers = 12)
            )
            assertEquals(SleepFace.DEFAULT_MOTD, face.motd)
            assertEquals(SleepFace.DEFAULT_KICK_MESSAGE, face.kickMessage)
            assertEquals(12, face.maxPlayers)
            assertEquals("Sleeping", face.javaVersionName)
            assertEquals(827, face.protocol)
            assertEquals("1.21.100", face.bedrockVersion)
            assertEquals("My World", face.serverName)
            assertEquals(0, face.gameType)
        }
    }

    @Test
    fun faceUsesCustomStringsAndGameTypeMapping() {
        val face = SleepFace.fromProfile(
            profile(
                ServerEdition.JAVA,
                gameMode = "Creative",
                sleepMotd = "Zzz; custom",
                sleepKickMessage = "Come back",
            )
        )
        assertEquals("Zzz; custom", face.motd)
        assertEquals("Come back", face.kickMessage)
        assertEquals(1, face.gameType)
        assertEquals(2, SleepFace.gameTypeFor("Adventure"))
        assertEquals(2, SleepFace.gameTypeFor(" adventure "))
        assertEquals(0, SleepFace.gameTypeFor("survival"))
        assertEquals(0, SleepFace.gameTypeFor(null))
    }

    @Test
    fun facePrefersCachedProbeValuesAndNetherNetFallbacks() {
        val base = profile(ServerEdition.BEDROCK)
        val cached = SleepFace.fromProfile(
            base,
            netherNet = false,
            cachedRakNetProtocol = 671,
            cachedRakNetVersion = "1.21.42",
            cachedNetherNetProtocol = 999,
            cachedNetherNetVersion = "9.9.9",
            javaVersionName = "Paper 1.21.4",
        )
        assertEquals(671, cached.protocol)
        assertEquals("1.21.42", cached.bedrockVersion)
        assertEquals("Paper 1.21.4", cached.javaVersionName)

        val netherNet = SleepFace.fromProfile(
            base,
            netherNet = true,
            cachedRakNetProtocol = 671,
            cachedRakNetVersion = "1.21.42",
            cachedNetherNetProtocol = 900,
            cachedNetherNetVersion = "1.26.1",
        )
        assertEquals(900, netherNet.protocol)
        assertEquals("1.26.1", netherNet.bedrockVersion)

        val netherNetFallback = SleepFace.fromProfile(base, netherNet = true)
        assertEquals(2187, netherNetFallback.protocol)
        assertEquals("1.26.50", netherNetFallback.bedrockVersion)
        assertEquals("Sleeping", netherNetFallback.javaVersionName)
    }

    // ── Ports ─────────────────────────────────────────────────────────────

    @Test
    fun javaPortsOnlyBindTcpWithoutGeyserJar() {
        val dir = tempFolder.newFolder("java-plain")
        val ports = SleepPorts.forProfile(profile(ServerEdition.JAVA, 25565, dir.absolutePath))
        assertEquals(SleepPorts(tcpPort = 25565, udpPort = null, httpPort = null), ports)

        // NetherNet requires a Bedrock-capable server; Java without Geyser stays TCP-only.
        val netherNet = SleepPorts.forProfile(
            profile(ServerEdition.JAVA, 25565, dir.absolutePath),
            netherNet = true,
        )
        assertEquals(SleepPorts(tcpPort = 25565, udpPort = null, httpPort = null), netherNet)
    }

    @Test
    fun javaPortsAddGeyserUdpOrNetherNetHttpWhenGeyserJarPresent() {
        val dir = tempFolder.newFolder("java-geyser")
        assertTrue(File(dir, "plugins").mkdirs())
        File(File(dir, "plugins"), "Geyser-Spigot.jar").writeText("jar")

        val base = profile(ServerEdition.JAVA, 25565, dir.absolutePath)
        assertEquals(
            SleepPorts(tcpPort = 25565, udpPort = 19132, httpPort = null),
            SleepPorts.forProfile(base),
        )
        assertEquals(
            SleepPorts(tcpPort = 25565, udpPort = null, httpPort = 19132),
            SleepPorts.forProfile(base, netherNet = true),
        )
    }

    @Test
    fun bedrockPortsUseUdpAndOnlyBindHttpForNetherNet() {
        val dir = tempFolder.newFolder("bedrock")
        val base = profile(ServerEdition.BEDROCK, 19132, dir.absolutePath)
        assertEquals(
            SleepPorts(tcpPort = null, udpPort = 19132, httpPort = null),
            SleepPorts.forProfile(base),
        )
        assertEquals(
            SleepPorts(tcpPort = null, udpPort = null, httpPort = 19132),
            SleepPorts.forProfile(base, netherNet = true),
        )
    }

    @Test
    fun geyserJarDetectionRequiresGeyserNamedJarDirectlyInPluginsOrMods() {
        val dir = tempFolder.newFolder("detect")
        assertFalse(SleepPorts.hasGeyserJar(dir.absolutePath))
        assertFalse(SleepPorts.hasGeyserJar(""))

        val pluginsDir = File(dir, "plugins")
        pluginsDir.mkdirs()
        File(pluginsDir, "geyser.txt").writeText("no")
        File(pluginsDir, "Geyser-Spigot.jar.bak").writeText("no")
        assertFalse(SleepPorts.hasGeyserJar(dir.absolutePath))

        File(pluginsDir, "GEYSER-standalone.jar").writeText("yes")
        assertTrue(SleepPorts.hasGeyserJar(dir.absolutePath))

        val modsDir = tempFolder.newFolder("detect-mods")
        val modsFolder = File(modsDir, "mods")
        val nestedMods = File(modsFolder, "nested")
        nestedMods.mkdirs()
        File(nestedMods, "geyser.jar").writeText("nested")
        assertFalse(SleepPorts.hasGeyserJar(modsDir.absolutePath))
        File(modsFolder, "Geyser-Fabric.jar").writeText("yes")
        assertTrue(SleepPorts.hasGeyserJar(modsDir.absolutePath))

        assertFalse(SleepPorts.hasGeyserJar(File(dir, "plugins").absolutePath))
    }

    // ── Java wire protocol ───────────────────────────────────────────────

    @Test
    fun javaStatusJsonMatchesAnvilShape() {
        val face = SleepFace(
            motd = "Zzz",
            kickMessage = "Wake",
            maxPlayers = 42,
            javaVersionName = "Paper 1.21.4",
            protocol = 827,
            bedrockVersion = "1.21.100",
            serverName = "World",
            gameType = 0,
        )
        val json = JSONObject(SleepProtocol.javaStatusJson(755, face))
        assertEquals("Paper 1.21.4", json.getJSONObject("version").getString("name"))
        assertEquals(755, json.getJSONObject("version").getInt("protocol"))
        assertEquals(42, json.getJSONObject("players").getInt("max"))
        assertEquals(0, json.getJSONObject("players").getInt("online"))
        assertEquals("Zzz", json.getJSONObject("description").getString("text"))
    }

    @Test
    fun javaFramedPacketsRoundTrip() {
        val statusBytes = SleepProtocol.frameVarIntString(0, """{"ok":true}""")
        val (statusId, statusPayload) = SleepProtocol.readFramedPacket(ByteArrayInputStream(statusBytes))
        assertEquals(0, statusId)
        assertEquals(
            """{"ok":true}""",
            SleepProtocol.readString(ByteArrayInputStream(statusPayload), SleepProtocol.MAX_HANDSHAKE_STRING_BYTES),
        )

        val ping = byteArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1)
        val pongBytes = SleepProtocol.javaPongPacket(ping)
        val (pongId, pongPayload) = SleepProtocol.readFramedPacket(ByteArrayInputStream(pongBytes))
        assertEquals(1, pongId)
        assertArrayEquals(ping, pongPayload)

        val disconnectBytes = SleepProtocol.javaDisconnectPacket("Waking up")
        val (disconnectId, disconnectPayload) = SleepProtocol.readFramedPacket(ByteArrayInputStream(disconnectBytes))
        assertEquals(0, disconnectId)
        val disconnectJson = JSONObject(
            SleepProtocol.readString(ByteArrayInputStream(disconnectPayload), SleepProtocol.MAX_HANDSHAKE_STRING_BYTES)
        )
        assertEquals("Waking up", disconnectJson.getString("text"))
    }

    @Test
    fun handshakeAndLoginParsing() {
        val payload = varInt(765) +
            stringPayload("mc.example\u0000FML3") +
            byteArrayOf(0x63, 0xDD.toByte()) +
            varInt(2)
        val handshake = SleepProtocol.parseHandshake(payload)
        assertEquals(765, handshake.protocol)
        assertEquals("mc.example", handshake.serverAddress)
        assertEquals(25565, handshake.port)
        assertEquals(2, handshake.nextState)

        assertEquals("Steve", SleepProtocol.parseLoginUsername(stringPayload("Steve")))
        assertNull(SleepProtocol.parseLoginUsername(stringPayload("   ")))
        assertNull(SleepProtocol.parseLoginUsername(stringPayload("a".repeat(65))))
    }

    @Test
    fun framedPacketRejectsInvalidLengths() {
        runCatching {
            SleepProtocol.readFramedPacket(ByteArrayInputStream(varInt(0)))
        }.onSuccess { throw AssertionError("zero-length frame must be rejected") }
        runCatching {
            SleepProtocol.readFramedPacket(ByteArrayInputStream(varInt(5) + byteArrayOf(0)))
        }.onSuccess { throw AssertionError("truncated frame must be rejected") }
    }

    // ── Bedrock RakNet ───────────────────────────────────────────────────

    @Test
    fun bedrockAdvertisementMatchesAnvilLayout() {
        val face = SleepFace(
            motd = "Hello;world",
            kickMessage = "Wake",
            maxPlayers = 10,
            javaVersionName = "Sleeping",
            protocol = 671,
            bedrockVersion = "1.21.100",
            serverName = "My;Server",
            gameType = 0,
        )
        val ad = SleepProtocol.bedrockAdvertisement(face, serverGuid = 1L, port = 19132)
        assertEquals("MCPE;Hello,world;671;1.21.100;0;10;1;My,Server;Survival;1;19132;19132;", ad)
        assertEquals(
            "MCPE;Hello,world;671;1.21.100;0;10;18446744073709551615;My,Server;Survival;1;25565;25565;",
            SleepProtocol.bedrockAdvertisement(face, serverGuid = -1L, port = 25565),
        )
    }

    @Test
    fun bedrockPongEchoesTimestampAndCarriesGuidAndAdvertisement() {
        val timestamp = 0x0102030405060708L
        val ping = ByteArray(33)
        ping[0] = 1
        val pingBuffer = ByteBuffer.wrap(ping)
        pingBuffer.putLong(1, timestamp)
        pingBuffer.position(9)
        pingBuffer.put(SleepProtocol.RAKNET_MAGIC)

        val serverGuid = 42L
        val ad = "MCPE;Zzz;827;1.21.100;0;20;42;World;Survival;1;19132;19132;"
        val pong = SleepProtocol.bedrockPong(ping, ping.size, serverGuid, ad)
        assertNotNull(pong)
        assertEquals(0x23 + ad.toByteArray(Charsets.UTF_8).size, pong!!.size)
        assertEquals(0x1c, pong[0].toInt() and 0xFF)
        val buffer = ByteBuffer.wrap(pong)
        assertEquals(timestamp, buffer.getLong(1))
        assertEquals(serverGuid, buffer.getLong(9))
        assertTrue(SleepProtocol.hasMagic(pong, 17))
        val adLength = buffer.getShort(33).toInt() and 0xFFFF
        val responseAd = String(pong, 35, adLength, Charsets.UTF_8)
        assertEquals(ad, responseAd)

        val id2Ping = ping.copyOf()
        id2Ping[0] = 2
        assertNotNull(SleepProtocol.bedrockPong(id2Ping, id2Ping.size, serverGuid, ad))

        val badId = ping.copyOf().also { it[0] = 3 }
        assertNull(SleepProtocol.bedrockPong(badId, badId.size, serverGuid, ad))
        assertNull(SleepProtocol.bedrockPong(ping, 32, serverGuid, ad))
        val badMagic = ping.copyOf().also { it[9] = 0x7F }
        assertNull(SleepProtocol.bedrockPong(badMagic, badMagic.size, serverGuid, ad))
    }

    @Test
    fun bedrockJoinWakeRequiresIdFiveMagicAtOffsetOneAndMinimumLength() {
        val join = ByteArray(18)
        join[0] = 5
        System.arraycopy(SleepProtocol.RAKNET_MAGIC, 0, join, 1, SleepProtocol.RAKNET_MAGIC.size)
        assertTrue(SleepProtocol.isBedrockJoinWake(join, join.size))

        assertFalse(SleepProtocol.isBedrockJoinWake(join, 17))
        val wrongId = join.copyOf().also { it[0] = 1 }
        assertFalse(SleepProtocol.isBedrockJoinWake(wrongId, wrongId.size))
        val wrongMagic = join.copyOf().also { it[1] = 0x7F }
        assertFalse(SleepProtocol.isBedrockJoinWake(wrongMagic, wrongMagic.size))
    }

    // ── NetherNet HTTP ───────────────────────────────────────────────────

    @Test
    fun netherNetJoinJsonAndNonce() {
        val face = SleepFace(
            motd = "Zzz",
            kickMessage = "Wake",
            maxPlayers = 12,
            javaVersionName = "Sleeping",
            protocol = 2187,
            bedrockVersion = "1.26.50",
            serverName = "Realm",
            gameType = 1,
        )
        val json = JSONObject(SleepProtocol.netherNetJoinJson(face, "0123456789abcdef"))
        assertEquals(7, json.getInt("dataVersion"))
        assertEquals("Zzz", json.getString("name"))
        assertEquals(2187, json.getInt("protocol"))
        assertEquals("1.26.50", json.getString("version"))
        assertEquals("Realm", json.getString("level"))
        assertEquals(0, json.getInt("players"))
        assertEquals(12, json.getInt("maxPlayers"))
        assertEquals(1, json.getInt("gameType"))
        assertFalse(json.getBoolean("editor"))
        assertFalse(json.getBoolean("hardcore"))
        assertTrue(json.getBoolean("onlineAuth"))
        assertFalse(json.getBoolean("selfSignedAuth"))
        assertEquals("0123456789abcdef", json.getString("nonce"))
        assertEquals(2, json.getInt("transportLayer"))
        assertEquals(4, json.getInt("connection"))

        repeat(20) {
            val nonce = SleepProtocol.nonce()
            assertTrue("nonce must be 16 lowercase hex chars: $nonce", Regex("[0-9a-f]{16}").matches(nonce))
        }
    }

    @Test
    fun httpRequestLineAndResponses() {
        val parsed = SleepProtocol.parseRequestLine("GET /v1/join?x=1 HTTP/1.1")
        assertNotNull(parsed)
        assertEquals("GET", parsed!!.method)
        assertEquals("/v1/join?x=1", parsed.path)
        assertEquals("HTTP/1.1", parsed.version)
        assertNull(SleepProtocol.parseRequestLine(""))
        assertNull(SleepProtocol.parseRequestLine("GET /v1/join"))
        assertNull(SleepProtocol.parseRequestLine("GET /v1/join NOTHTTP"))

        val notFound = String(SleepProtocol.httpStatusResponse(404, "Not Found"), Charsets.US_ASCII)
        assertEquals("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n", notFound)

        val response = String(SleepProtocol.httpJsonResponse("""{"ok":true}"""), Charsets.UTF_8)
        val head = response.substringBefore("\r\n\r\n")
        val body = response.substringAfter("\r\n\r\n")
        assertTrue(head.startsWith("HTTP/1.1 200 OK\r\n"))
        assertTrue(head.contains("Content-Type: application/json"))
        assertTrue(head.contains("Content-Length: 11"))
        assertTrue(head.contains("Connection: close"))
        assertEquals("""{"ok":true}""", body)
    }
}
