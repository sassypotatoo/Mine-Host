package com.example.server.sleep

import com.example.data.ServerEdition
import com.example.data.ServerProfile
import com.example.javaedition.JavaStatusPingProbe
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.File
import java.io.InputStream
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Locale

/**
 * Immutable description of the sleeping server face recovered from Anvil's `O1.n`.
 *
 * Field order and defaults mirror `O1.k`:
 *  - [motd] / [kickMessage] fall back to Anvil's strings when blank/null
 *  - [javaVersionName] is the cached Java SLP version name, or `Sleeping` when unavailable
 *  - [protocol] / [bedrockVersion] prefer cached probe values; fallbacks are
 *    `827`/`1.21.100` non-NetherNet and `2187`/`1.26.50` NetherNet (both editions)
 */
data class SleepFace(
    val motd: String,
    val kickMessage: String,
    val maxPlayers: Int,
    val javaVersionName: String,
    val protocol: Int,
    val bedrockVersion: String,
    val serverName: String,
    val gameType: Int,
) {
    companion object {
        const val DEFAULT_MOTD = "\u00A7bzZz \u00A7fSleeping \u00A78- \u00A77join to wake up"
        const val DEFAULT_KICK_MESSAGE = "Waking up the server, join again in about a minute"
        const val DEFAULT_JAVA_VERSION_NAME = "Sleeping"

        /** Anvil non-NetherNet fallback (`O1.k`: `"827"` / `"1.21.100"`). */
        const val DEFAULT_PROTOCOL = 827
        const val DEFAULT_GAME_VERSION = "1.21.100"

        /** Anvil NetherNet fallback (`O1.k`: `"2187"` / `"1.26.50"`). */
        const val NETHERNET_PROTOCOL = 2187
        const val NETHERNET_GAME_VERSION = "1.26.50"

        fun effectiveMotd(custom: String?): String =
            custom?.takeIf { it.isNotBlank() } ?: DEFAULT_MOTD

        fun effectiveKickMessage(custom: String?): String =
            custom?.takeIf { it.isNotBlank() } ?: DEFAULT_KICK_MESSAGE

        /** Mirrors `O1.k`: `gamemode` lowercase mapping to 1 creative, 2 adventure, else 0. */
        fun gameTypeFor(gameMode: String?): Int = when (gameMode?.trim()?.lowercase(Locale.ROOT)) {
            "creative" -> 1
            "adventure" -> 2
            else -> 0
        }

        fun fromProfile(
            profile: ServerProfile,
            netherNet: Boolean = false,
            cachedRakNetProtocol: Int? = null,
            cachedRakNetVersion: String? = null,
            cachedNetherNetProtocol: Int? = null,
            cachedNetherNetVersion: String? = null,
            javaVersionName: String? = null,
        ): SleepFace {
            val protocol = if (netherNet) {
                cachedNetherNetProtocol ?: NETHERNET_PROTOCOL
            } else {
                cachedRakNetProtocol ?: DEFAULT_PROTOCOL
            }
            val version = if (netherNet) {
                cachedNetherNetVersion ?: NETHERNET_GAME_VERSION
            } else {
                cachedRakNetVersion ?: DEFAULT_GAME_VERSION
            }
            return SleepFace(
                motd = effectiveMotd(profile.sleepMotd),
                kickMessage = effectiveKickMessage(profile.sleepKickMessage),
                maxPlayers = profile.maxPlayers,
                javaVersionName = javaVersionName ?: DEFAULT_JAVA_VERSION_NAME,
                protocol = protocol,
                bedrockVersion = version,
                serverName = profile.name,
                gameType = gameTypeFor(profile.gameMode),
            )
        }
    }
}

/**
 * Ports the sleep listener binds for a profile, recovered from `O1.k`:
 *  - Bedrock edition: no TCP; UDP server port unless NetherNet, then HTTP server port
 *  - Java edition: TCP server port; a Geyser `.jar` adds UDP 19132 unless NetherNet,
 *    then HTTP 19132; without Geyser only TCP
 *  - NetherNet only applies to Bedrock-capable servers (Bedrock edition or Java + Geyser)
 *
 * MineHost has no NetherNet server mode, so production callers pass `netherNet = false`
 * and no HTTP listener is bound.
 */
data class SleepPorts(
    val tcpPort: Int?,
    val udpPort: Int?,
    val httpPort: Int?,
) {
    companion object {
        const val DEFAULT_GEYSER_PORT = 19132

        /**
         * Geyser detection from Anvil's `F1.w`: any `.jar` directly under `plugins/` or
         * `mods/` whose name contains `geyser` (case-insensitive). MineHost lacks an
         * engine `supportsGeyser` flag, so actual jar presence is the observable signal.
         */
        fun hasGeyserJar(serverDirectory: String): Boolean {
            if (serverDirectory.isBlank()) return false
            val root = File(serverDirectory)
            return GEYSER_DIRECTORIES.any { folderName ->
                val dir = File(root, folderName)
                dir.isDirectory && dir.listFiles().orEmpty().any { file ->
                    file.isFile &&
                        file.name.endsWith(".jar", ignoreCase = true) &&
                        file.name.contains("geyser", ignoreCase = true)
                }
            }
        }

        private val GEYSER_DIRECTORIES = listOf("plugins", "mods")

        fun forProfile(
            profile: ServerProfile,
            netherNet: Boolean = false,
            geyserJarPresent: Boolean = hasGeyserJar(profile.serverDirectory),
        ): SleepPorts {
            val bedrockEdition = profile.edition == ServerEdition.BEDROCK
            val geyser = !bedrockEdition && geyserJarPresent
            val useNetherNet = netherNet && (bedrockEdition || geyser)
            val tcpPort = if (bedrockEdition) null else profile.port
            val udpPort = if (useNetherNet) {
                null
            } else {
                when {
                    bedrockEdition -> profile.port
                    geyser -> DEFAULT_GEYSER_PORT
                    else -> null
                }
            }
            val httpPort = if (useNetherNet) {
                if (bedrockEdition) profile.port else DEFAULT_GEYSER_PORT
            } else {
                null
            }
            return SleepPorts(tcpPort = tcpPort, udpPort = udpPort, httpPort = httpPort)
        }
    }
}

/**
 * Wire-format builders/parsers for the three sleeping protocols. Pure functions so the
 * exact bytes are unit-testable without sockets; Anvil reference is `O1.c`.
 */
object SleepProtocol {
    /** RakNet offline message magic (`00 FF FF 00 FE FE FE FE FD FD FD FD 12 34 56 78`). */
    val RAKNET_MAGIC: ByteArray = byteArrayOf(
        0x00, 0xFF.toByte(), 0xFF.toByte(), 0x00,
        0xFE.toByte(), 0xFE.toByte(), 0xFE.toByte(), 0xFE.toByte(),
        0xFD.toByte(), 0xFD.toByte(), 0xFD.toByte(), 0xFD.toByte(),
        0x12, 0x34, 0x56, 0x78,
    )

    const val MAX_FRAME_BYTES = 0x10000
    const val MAX_HANDSHAKE_STRING_BYTES = 0x3FC
    const val MAX_USERNAME_BYTES = 0x40
    const val DEFAULT_SERVER_GUID_SALT = 0x5a4c4545504d43L

    private val secureRandom = SecureRandom()

    // ── Java SLP ─────────────────────────────────────────────────────────

    fun javaStatusJson(handshakeProtocol: Int, face: SleepFace): String {
        val version = JSONObject()
            .put("name", face.javaVersionName)
            .put("protocol", handshakeProtocol)
        val players = JSONObject()
            .put("max", face.maxPlayers)
            .put("online", 0)
        val description = JSONObject()
            .put("text", face.motd)
        return JSONObject()
            .put("version", version)
            .put("players", players)
            .put("description", description)
            .toString()
    }

    fun javaDisconnectJson(kickMessage: String): String =
        JSONObject().put("text", kickMessage).toString()

    fun frameVarIntPacket(packetId: Int, payload: ByteArray): ByteArray {
        val body = ByteArrayOutputStream()
        JavaStatusPingProbe.writeVarInt(body, packetId)
        body.write(payload)
        val bodyBytes = body.toByteArray()
        val framed = ByteArrayOutputStream()
        JavaStatusPingProbe.writeVarInt(framed, bodyBytes.size)
        framed.write(bodyBytes)
        return framed.toByteArray()
    }

    fun frameVarIntString(packetId: Int, value: String): ByteArray {
        val valueBytes = value.toByteArray(Charsets.UTF_8)
        val payload = ByteArrayOutputStream()
        JavaStatusPingProbe.writeVarInt(payload, valueBytes.size)
        payload.write(valueBytes)
        return frameVarIntPacket(packetId, payload.toByteArray())
    }

    fun javaStatusPacket(statusJson: String, face: SleepFace): ByteArray =
        frameVarIntString(0, statusJson.ifBlank { javaStatusJson(face.protocol, face) })

    fun javaDisconnectPacket(kickMessage: String): ByteArray =
        frameVarIntString(0, javaDisconnectJson(kickMessage))

    fun javaPongPacket(pingPayload: ByteArray): ByteArray =
        frameVarIntPacket(1, pingPayload)

    data class JavaHandshake(
        val protocol: Int,
        val serverAddress: String,
        val port: Int,
        val nextState: Int,
    )

    @Throws(IOException::class)
    private fun readExact(input: InputStream, length: Int): ByteArray {
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(bytes, offset, length - offset)
            if (read < 0) throw EOFException("Stream ended after $offset of $length bytes")
            offset += read
        }
        return bytes
    }

    @Throws(IOException::class)
    private fun readVarIntOrThrow(input: InputStream): Int {
        var numRead = 0
        var result = 0
        while (true) {
            val read = input.read()
            if (read < 0) throw EOFException("Stream ended inside a VarInt")
            result = result or ((read and 0x7F) shl (7 * numRead))
            numRead++
            if (numRead > 5) throw IOException("VarInt too long")
            if ((read and 0x80) == 0) return result
        }
    }

    @Throws(IOException::class)
    fun readString(input: InputStream, maxBytes: Int): String {
        val length = readVarIntOrThrow(input)
        if (length < 0 || length > maxBytes) {
            throw IOException("String length $length out of range (max $maxBytes)")
        }
        return String(readExact(input, length), Charsets.UTF_8)
    }

    /** Reads a length-prefixed Minecraft frame and splits it into `(packetId, payload)`. */
    @Throws(IOException::class)
    fun readFramedPacket(input: InputStream): Pair<Int, ByteArray> {
        val length = readVarIntOrThrow(input)
        if (length <= 0 || length > MAX_FRAME_BYTES) {
            throw IOException("Packet length $length out of range")
        }
        val frame = ByteArrayInputStream(readExact(input, length))
        val packetId = readVarIntOrThrow(frame)
        val payload = frame.readBytes()
        return packetId to payload
    }

    @Throws(IOException::class)
    fun parseHandshake(payload: ByteArray): JavaHandshake {
        val input = ByteArrayInputStream(payload)
        val protocol = readVarIntOrThrow(input)
        val serverAddress = readString(input, MAX_HANDSHAKE_STRING_BYTES).substringBefore('\u0000')
        val portHi = input.read()
        val portLo = input.read()
        if (portHi < 0 || portLo < 0) throw EOFException("Handshake ended before the port")
        val nextState = readVarIntOrThrow(input)
        if (nextState !in 1..3) throw IOException("Unknown next state $nextState")
        return JavaHandshake(
            protocol = protocol,
            serverAddress = serverAddress,
            port = (portHi shl 8) or portLo,
            nextState = nextState,
        )
    }

    @Throws(IOException::class)
    fun parseLoginUsername(payload: ByteArray): String? {
        return runCatching {
            val input = ByteArrayInputStream(payload)
            readString(input, MAX_USERNAME_BYTES).trim().takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    // ── Bedrock RakNet ───────────────────────────────────────────────────

    fun hasMagic(data: ByteArray, offset: Int, length: Int = data.size): Boolean {
        if (length < offset + RAKNET_MAGIC.size) return false
        for (index in RAKNET_MAGIC.indices) {
            if (data[offset + index] != RAKNET_MAGIC[index]) return false
        }
        return true
    }

    /** Recovered from `I1.f`: sanitize `;` to `,` for advertisement fields. */
    fun sanitizeAdvertisementField(value: String): String = value.replace(';', ',')

    /**
     * Advertisement string built on every ping in Anvil (`I1.f`):
     * `MCPE;<motd>;<protocol>;<version>;0;<maxPlayers>;<guid>;<serverName>;Survival;1;<port>;<port>;`
     */
    fun bedrockAdvertisement(
        face: SleepFace,
        serverGuid: Long,
        port: Int,
    ): String {
        val motd = sanitizeAdvertisementField(face.motd)
        val name = sanitizeAdvertisementField(face.serverName)
        return buildString {
            append("MCPE;")
            append(motd).append(';')
            append(face.protocol).append(';')
            append(face.bedrockVersion).append(';')
            append("0;")
            append(face.maxPlayers).append(';')
            append(java.lang.Long.toUnsignedString(serverGuid)).append(';')
            append(name).append(';')
            append("Survival;1;")
            append(port).append(';')
            append(port).append(';')
        }
    }

    /**
     * Builds the RakNet unconnected pong. Returns null unless the packet is a valid ping
     * (`len >= 33`, id 1 or 2, RakNet magic at offset 9). Byte-for-byte layout from `O1.c.p`.
     */
    fun bedrockPong(packet: ByteArray, length: Int, serverGuid: Long, advertisement: String): ByteArray? {
        if (length < 33) return null
        val id = packet[0].toInt() and 0xFF
        if (id != 1 && id != 2) return null
        if (!hasMagic(packet, 9, length)) return null
        val buffer = ByteBuffer.wrap(packet, 0, length)
        val clientTimestamp = buffer.getLong(1)
        // Offset 25 holds client GUID; Anvil reads it but echoes only the timestamp.
        val advertisementBytes = advertisement.toByteArray(Charsets.UTF_8)
        val response = ByteBuffer.allocate(0x23 + advertisementBytes.size)
        response.put(0x1c)
        response.putLong(clientTimestamp)
        response.putLong(serverGuid)
        response.put(RAKNET_MAGIC)
        response.putShort(advertisementBytes.size.toShort())
        response.put(advertisementBytes)
        return response.array()
    }

    /** True for a RakNet game packet (id 5) that carries the offline magic at offset 1. */
    fun isBedrockJoinWake(packet: ByteArray, length: Int): Boolean {
        if (length < 18) return false
        val id = packet[0].toInt() and 0xFF
        if (id != 5) return false
        return hasMagic(packet, 1, length)
    }

    // ── NetherNet HTTP ───────────────────────────────────────────────────

    fun nonce(): String = String.format(Locale.ROOT, "%016x", secureRandom.nextLong())

    fun netherNetJoinJson(face: SleepFace, nonce: String): String {
        return JSONObject()
            .put("dataVersion", 7)
            .put("name", face.motd)
            .put("protocol", face.protocol)
            .put("version", face.bedrockVersion)
            .put("level", face.serverName)
            .put("players", 0)
            .put("maxPlayers", face.maxPlayers)
            .put("gameType", face.gameType)
            .put("editor", false)
            .put("hardcore", false)
            .put("onlineAuth", true)
            .put("selfSignedAuth", false)
            .put("nonce", nonce)
            .put("transportLayer", 2)
            .put("connection", 4)
            .toString()
    }

    fun httpJsonResponse(body: String): ByteArray {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${bodyBytes.size}\r\nConnection: close\r\n\r\n"
            .toByteArray(Charsets.UTF_8)
        return header + bodyBytes
    }

    fun httpStatusResponse(code: Int, reason: String): ByteArray =
        "HTTP/1.1 $code $reason\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            .toByteArray(Charsets.UTF_8)

    data class HttpRequestLine(val method: String, val path: String, val version: String)

    fun parseRequestLine(raw: String): HttpRequestLine? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split(' ').filter { it.isNotEmpty() }
        if (parts.size < 3) return null
        if (!parts[2].startsWith("HTTP/")) return null
        return HttpRequestLine(parts[0], parts[1], parts[2])
    }

    fun hostAndPort(port: Int): InetSocketAddress = InetSocketAddress("0.0.0.0", port)
}
