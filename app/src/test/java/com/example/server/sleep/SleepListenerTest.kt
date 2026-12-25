package com.example.server.sleep

import com.example.javaedition.JavaStatusPingProbe
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
class SleepListenerTest {

    private val testFace = SleepFace(
        motd = "Sleeping test",
        kickMessage = "Wake up",
        maxPlayers = 42,
        javaVersionName = "Paper 1.21.4",
        protocol = 671,
        bedrockVersion = "1.21.100",
        serverName = "Sleepy",
        gameType = 1,
    )

    private fun freeTcpPort(): Int = ServerSocket(0).use { it.localPort }

    private fun freeUdpPort(): Int = DatagramSocket(0).use { it.localPort }

    private fun varInt(value: Int): ByteArray =
        ByteArrayOutputStream().also { JavaStatusPingProbe.writeVarInt(it, value) }.toByteArray()

    private fun javaHandshake(protocol: Int = 755, nextState: Int): ByteArray {
        val payload = ByteArrayOutputStream()
        JavaStatusPingProbe.writeVarInt(payload, protocol)
        val host = "127.0.0.1".toByteArray(Charsets.UTF_8)
        JavaStatusPingProbe.writeVarInt(payload, host.size)
        payload.write(host)
        payload.write(0)
        payload.write(0)
        JavaStatusPingProbe.writeVarInt(payload, nextState)
        return SleepProtocol.frameVarIntPacket(0, payload.toByteArray())
    }

    private fun readPacket(input: BufferedInputStream): Pair<Int, ByteArray> =
        SleepProtocol.readFramedPacket(input)

    @Test
    fun javaListenerAnswersStatusAndWakesOnceOnLogin() {
        val port = freeTcpPort()
        val logs = Collections.synchronizedList(mutableListOf<String>())
        val wakeReasons = Collections.synchronizedList(mutableListOf<String>())
        val wakeLatch = CountDownLatch(1)
        val listener = SleepListener(
            tcpPort = port,
            udpPort = null,
            httpPort = null,
            face = testFace,
            log = { logs += it },
            onWake = {
                wakeReasons += it
                wakeLatch.countDown()
            },
        )
        try {
            assertTrue(listener.start())
            assertTrue(listener.isRunning())
            assertTrue(logs.contains("Sleep listener up (tcp=$port udp=null http=null)"))

            Socket("127.0.0.1", port).use { socket ->
                socket.soTimeout = 3000
                val output = socket.getOutputStream()
                val input = BufferedInputStream(socket.getInputStream())
                output.write(javaHandshake(nextState = 1))
                output.write(SleepProtocol.frameVarIntString(0, ""))
                output.flush()

                val (statusId, statusPayload) = readPacket(input)
                assertEquals(0, statusId)
                val statusJson = JSONObject(
                    SleepProtocol.readString(
                        ByteArrayInputStream(statusPayload),
                        SleepProtocol.MAX_HANDSHAKE_STRING_BYTES,
                    )
                )
                assertEquals("Paper 1.21.4", statusJson.getJSONObject("version").getString("name"))
                assertEquals(755, statusJson.getJSONObject("version").getInt("protocol"))
                assertEquals(42, statusJson.getJSONObject("players").getInt("max"))
                assertEquals(0, statusJson.getJSONObject("players").getInt("online"))
                assertEquals("Sleeping test", statusJson.getJSONObject("description").getString("text"))

                val ping = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
                output.write(SleepProtocol.frameVarIntPacket(1, ping))
                output.flush()
                val (pongId, pongPayload) = readPacket(input)
                assertEquals(1, pongId)
                assertArrayEquals(ping, pongPayload)
            }

            // A status-only probe that closes before ping must not wake or log a drop.
            Socket("127.0.0.1", port).use { socket ->
                socket.soTimeout = 3000
                socket.getOutputStream().apply {
                    write(javaHandshake(nextState = 1))
                    write(SleepProtocol.frameVarIntString(0, ""))
                    flush()
                }
                val (statusId, _) = readPacket(BufferedInputStream(socket.getInputStream()))
                assertEquals(0, statusId)
            }
            Thread.sleep(150)
            assertTrue("status probes must not wake", wakeReasons.isEmpty())

            Socket("127.0.0.1", port).use { socket ->
                socket.soTimeout = 3000
                val output = socket.getOutputStream()
                val input = BufferedInputStream(socket.getInputStream())
                output.write(javaHandshake(nextState = 2))
                output.write(SleepProtocol.frameVarIntString(0, "Steve"))
                output.flush()
                val (disconnectId, disconnectPayload) = readPacket(input)
                assertEquals(0, disconnectId)
                val disconnectJson = JSONObject(
                    SleepProtocol.readString(
                        ByteArrayInputStream(disconnectPayload),
                        SleepProtocol.MAX_HANDSHAKE_STRING_BYTES,
                    )
                )
                assertEquals("Wake up", disconnectJson.getString("text"))
            }
            assertTrue("wake callback should fire", wakeLatch.await(3, TimeUnit.SECONDS))
            val reason = wakeReasons.single()
            assertTrue(reason, reason.startsWith("java join by Steve from "))

            // Wake is CAS-once: a second login during wake-up must not call onWake again.
            Socket("127.0.0.1", port).use { socket ->
                socket.soTimeout = 3000
                socket.getOutputStream().apply {
                    write(javaHandshake(nextState = 3))
                    write(SleepProtocol.frameVarIntString(0, "Alex"))
                    flush()
                }
                readPacket(BufferedInputStream(socket.getInputStream()))
            }
            Thread.sleep(200)
            assertEquals(1, wakeReasons.size)
        } finally {
            listener.stop()
        }
        assertFalse(listener.isRunning())
        assertTrue(logs.contains("Sleep listener down"))
        assertEquals(1, logs.count { it == "Sleep listener down" })
        assertTrue(logs.none { it.startsWith("Java client dropped") })
    }

    @Test
    fun bedrockListenerAnswersPingAndWakesOnJoin() {
        val port = freeUdpPort()
        val logs = Collections.synchronizedList(mutableListOf<String>())
        val wakeReason = AtomicReference<String?>()
        val wakeLatch = CountDownLatch(1)
        val wakeCount = AtomicInteger()
        val listener = SleepListener(
            tcpPort = null,
            udpPort = port,
            httpPort = null,
            face = testFace,
            log = { logs += it },
            onWake = {
                wakeReason.set(it)
                wakeCount.incrementAndGet()
                wakeLatch.countDown()
            },
        )
        try {
            assertTrue(listener.start())
            assertTrue(logs.contains("Sleep listener up (tcp=null udp=$port http=null)"))

            DatagramSocket().use { client ->
                client.soTimeout = 3000
                val timestamp = 0x1122334455667788L
                val ping = ByteArray(33)
                ping[0] = 1
                ByteBuffer.wrap(ping).apply {
                    putLong(1, timestamp)
                    position(9)
                    put(SleepProtocol.RAKNET_MAGIC)
                }
                client.send(DatagramPacket(ping, ping.size, InetAddress.getByName("127.0.0.1"), port))

                val responseBuffer = ByteArray(1024)
                val response = DatagramPacket(responseBuffer, responseBuffer.size)
                client.receive(response)
                val pong = responseBuffer.copyOf(response.length)
                assertEquals(0x1c, pong[0].toInt() and 0xFF)
                val buffer = ByteBuffer.wrap(pong)
                assertEquals(timestamp, buffer.getLong(1))
                val serverGuid = buffer.getLong(9)
                assertTrue(SleepProtocol.hasMagic(pong, 17))
                val adLength = buffer.getShort(33).toInt() and 0xFFFF
                val ad = String(pong, 35, adLength, Charsets.UTF_8)
                assertEquals(
                    "MCPE;Sleeping test;671;1.21.100;0;42;${java.lang.Long.toUnsignedString(serverGuid)};" +
                        "Sleepy;Survival;1;$port;$port;",
                    ad,
                )
                assertTrue("ping must not wake", wakeReason.get() == null)

                val join = ByteArray(18).also {
                    it[0] = 5
                    System.arraycopy(SleepProtocol.RAKNET_MAGIC, 0, it, 1, SleepProtocol.RAKNET_MAGIC.size)
                }
                client.send(DatagramPacket(join, join.size, InetAddress.getByName("127.0.0.1"), port))
            }
            assertTrue("join should wake", wakeLatch.await(3, TimeUnit.SECONDS))
            assertTrue(wakeReason.get()!!.startsWith("bedrock join from "))
            assertEquals(1, wakeCount.get())
        } finally {
            listener.stop()
        }
    }

    @Test
    fun netherNetHttpListenerServesJoinInfoAndWakesOnPost() {
        val port = freeTcpPort()
        val logs = Collections.synchronizedList(mutableListOf<String>())
        val wakeReasons = Collections.synchronizedList(mutableListOf<String>())
        val wakeLatch = CountDownLatch(1)
        val listener = SleepListener(
            tcpPort = null,
            udpPort = null,
            httpPort = port,
            face = testFace,
            log = { logs += it },
            onWake = {
                wakeReasons += it
                wakeLatch.countDown()
            },
        )
        try {
            assertTrue(listener.start())
            assertTrue(logs.contains("Sleep listener up (tcp=null udp=null http=$port)"))

            fun request(raw: String): String =
                Socket("127.0.0.1", port).use { socket ->
                    socket.soTimeout = 3000
                    socket.getOutputStream().write(raw.toByteArray(Charsets.US_ASCII))
                    socket.getOutputStream().flush()
                    socket.getInputStream().readBytes().toString(Charsets.UTF_8)
                }

            val getResponse = request("GET /v1/join?x=1 HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
            val getHead = getResponse.substringBefore("\r\n\r\n")
            val getBody = getResponse.substringAfter("\r\n\r\n")
            assertTrue(getHead.startsWith("HTTP/1.1 200 OK\r\n"))
            val join = JSONObject(getBody)
            assertEquals(7, join.getInt("dataVersion"))
            assertEquals("Sleeping test", join.getString("name"))
            assertEquals(671, join.getInt("protocol"))
            assertEquals("1.21.100", join.getString("version"))
            assertEquals("Sleepy", join.getString("level"))
            assertEquals(0, join.getInt("players"))
            assertEquals(42, join.getInt("maxPlayers"))
            assertEquals(1, join.getInt("gameType"))
            assertFalse(join.getBoolean("editor"))
            assertFalse(join.getBoolean("hardcore"))
            assertTrue(join.getBoolean("onlineAuth"))
            assertFalse(join.getBoolean("selfSignedAuth"))
            assertTrue(Regex("[0-9a-f]{16}").matches(join.getString("nonce")))
            assertEquals(2, join.getInt("transportLayer"))
            assertEquals(4, join.getInt("connection"))
            assertTrue("GET must not wake", wakeReasons.isEmpty())

            val notFound = request("GET /other HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
            assertTrue(notFound.startsWith("HTTP/1.1 404 Not Found\r\n"))

            val post = request("POST /v1/join/abc HTTP/1.1\r\nHost: 127.0.0.1\r\n\r\n")
            assertTrue(post.startsWith("HTTP/1.1 504 Gateway Timeout\r\n"))
            assertTrue(wakeLatch.await(3, TimeUnit.SECONDS))
            assertTrue(wakeReasons.single().startsWith("bedrock (NetherNet) join from "))
        } finally {
            listener.stop()
        }
    }

    @Test
    fun bindFailureTearsDownOtherSocketsAndReportsFailure() {
        val tcpPort = freeTcpPort()
        val blocker = ServerSocket(0)
        val occupiedHttpPort = blocker.localPort
        val logs = Collections.synchronizedList(mutableListOf<String>())
        val listener = SleepListener(
            tcpPort = tcpPort,
            udpPort = null,
            httpPort = occupiedHttpPort,
            face = testFace,
            log = { logs += it },
            onWake = {},
        )
        try {
            assertFalse(listener.start())
            assertFalse(listener.isRunning())
            assertTrue(
                logs.any {
                    it == "Could not bind sleep listener (tcp=$tcpPort udp=null http=$occupiedHttpPort)"
                }
            )
            // The TCP socket opened before the failing HTTP bind must have been closed.
            ServerSocket(tcpPort).use { assertTrue(it.isBound) }
            listener.stop()
            assertTrue(logs.none { it == "Sleep listener down" })
        } finally {
            blocker.close()
        }
    }

    @Test
    fun startAndStopAreIdempotent() {
        val port = freeTcpPort()
        val logs = Collections.synchronizedList(mutableListOf<String>())
        val listener = SleepListener(
            tcpPort = port,
            udpPort = null,
            httpPort = null,
            face = testFace,
            log = { logs += it },
            onWake = {},
        )
        assertTrue(listener.start())
        assertTrue(listener.start())
        assertEquals(1, logs.count { it.startsWith("Sleep listener up") })
        listener.stop()
        listener.stop()
        assertEquals(1, logs.count { it == "Sleep listener down" })
        // Port is released after stop.
        ServerSocket(port).use { assertTrue(it.isBound) }
    }

    @Test
    fun wakeCallbackFailureIsContainedAndLoggedOnce() {
        val port = freeTcpPort()
        val logs = Collections.synchronizedList(mutableListOf<String>())
        val releaseLatch = CountDownLatch(1)
        val listener = SleepListener(
            tcpPort = port,
            udpPort = null,
            httpPort = null,
            face = testFace,
            log = { logs += it },
            onWake = {
                releaseLatch.countDown()
                throw IllegalStateException("boom")
            },
        )
        try {
            assertTrue(listener.start())
            Socket("127.0.0.1", port).use { socket ->
                socket.soTimeout = 3000
                socket.getOutputStream().apply {
                    write(javaHandshake(nextState = 2))
                    write(SleepProtocol.frameVarIntString(0, "Steve"))
                    flush()
                }
                readPacket(BufferedInputStream(socket.getInputStream()))
            }
            assertTrue(releaseLatch.await(3, TimeUnit.SECONDS))
            Thread.sleep(200)
            assertTrue(logs.any { it == "Wake requested: java join by Steve from 127.0.0.1" || it.startsWith("Wake requested: ") })
            assertTrue(logs.any { it.startsWith("onWake failed") })
            assertEquals(1, logs.count { it.startsWith("onWake failed") })
        } finally {
            listener.stop()
        }
    }
}
