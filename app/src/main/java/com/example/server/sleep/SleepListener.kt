package com.example.server.sleep

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Holds a server's ports while it sleeps and answers status/join probes, waking the
 * server (once) when a real client attempts to join. Ported from Anvil's `O1.p`
 * (listener), `O1.o` (connection handlers) and `I1.f` / `O1.c` (wire protocol).
 *
 * All sockets bind `0.0.0.0` with `SO_REUSEADDR`; a failure to bind any configured
 * port tears the whole listener down and returns `false` from [start], matching Anvil.
 */
class SleepListener(
    private val tcpPort: Int?,
    private val udpPort: Int?,
    private val httpPort: Int?,
    private val face: SleepFace,
    private val log: (String) -> Unit,
    private val onWake: (String) -> Unit,
) {
    private val wakeRequested = AtomicBoolean(false)
    private val serverGuid: Long = System.nanoTime() xor SleepProtocol.DEFAULT_SERVER_GUID_SALT

    @Volatile
    private var running = false
    private var tcpSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var httpSocket: ServerSocket? = null
    private var executor: ExecutorService? = null
    private val threads = mutableListOf<Thread>()

    /** Bind and start listener threads. Idempotent; returns false when any bind fails. */
    @Synchronized
    fun start(): Boolean {
        if (running) return true
        val opened = mutableListOf<ServerSocket>()
        var openedUdp: DatagramSocket? = null
        try {
            tcpPort?.let { port ->
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), port), 16)
                tcpSocket = socket
                opened += socket
            }
            udpPort?.let { port ->
                val socket = DatagramSocket(null)
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), port))
                udpSocket = socket
                openedUdp = socket
            }
            httpPort?.let { port ->
                val socket = ServerSocket()
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(InetAddress.getByName("0.0.0.0"), port), 16)
                httpSocket = socket
                opened += socket
            }
        } catch (error: Exception) {
            opened.forEach { runCatching { it.close() } }
            runCatching { openedUdp?.close() }
            tcpSocket = null
            udpSocket = null
            httpSocket = null
            log("Could not bind sleep listener (tcp=$tcpPort udp=$udpPort http=$httpPort)")
            return false
        }

        running = true
        executor = Executors.newFixedThreadPool(8)
        log("Sleep listener up (tcp=$tcpPort udp=$udpPort http=$httpPort)")

        tcpSocket?.let { socket ->
            startThread("SleepTcp") { tcpAcceptLoop(socket, http = false) }
        }
        httpSocket?.let { socket ->
            startThread("SleepHttp") { tcpAcceptLoop(socket, http = true) }
        }
        udpSocket?.let { socket ->
            startThread("SleepUdp") { udpLoop(socket) }
        }
        return true
    }

    private fun startThread(name: String, block: () -> Unit) {
        val thread = Thread({
            runCatching { block() }
        }, name)
        thread.isDaemon = true
        threads += thread
        thread.start()
    }

    /** Tear down sockets and threads; idempotent. Logs `Sleep listener down` once. */
    @Synchronized
    fun stop() {
        if (!running && tcpSocket == null && udpSocket == null && httpSocket == null && threads.isEmpty()) return
        val wasRunning = running
        running = false
        runCatching { tcpSocket?.close() }
        runCatching { udpSocket?.close() }
        runCatching { httpSocket?.close() }
        tcpSocket = null
        udpSocket = null
        httpSocket = null
        executor?.shutdownNow()
        executor = null
        val toJoin = threads.toList()
        threads.clear()
        toJoin.forEach { thread -> runCatching { thread.join(THREAD_JOIN_TIMEOUT_MS) } }
        if (wasRunning) log("Sleep listener down")
    }

    fun isRunning(): Boolean = running

    /** First wake request wins; subsequent joins while waking are ignored. */
    fun requestWake(reason: String) {
        if (!wakeRequested.compareAndSet(false, true)) return
        log("Wake requested: $reason")
        val thread = Thread({
            try {
                onWake(reason)
            } catch (error: Throwable) {
                log("onWake failed: ${error.message ?: error.javaClass.simpleName}")
            }
        }, "SleepWake")
        thread.isDaemon = true
        thread.start()
    }

    private fun tcpAcceptLoop(server: ServerSocket, http: Boolean) {
        while (running) {
            val client = try {
                server.accept()
            } catch (_: SocketException) {
                break
            } catch (_: Exception) {
                if (!running) break
                continue
            }
            try {
                executor?.execute {
                    if (http) handleHttpClient(client) else handleJavaClient(client)
                }
            } catch (_: Exception) {
                runCatching { client.close() }
            }
        }
    }

    private fun handleJavaClient(socket: Socket) {
        try {
            socket.use { client ->
                client.soTimeout = CLIENT_TIMEOUT_MS
                client.tcpNoDelay = true
                val input = BufferedInputStream(client.getInputStream())
                val output = client.getOutputStream()
                input.mark(1)
                val first = input.read()
                if (first < 0 || first == 0xFE) return
                input.reset()

                val (handshakeId, handshakePayload) = SleepProtocol.readFramedPacket(input)
                if (handshakeId != 0) return
                val handshake = SleepProtocol.parseHandshake(handshakePayload)
                when (handshake.nextState) {
                    1 -> handleJavaStatus(input, output, handshake)
                    2, 3 -> handleJavaLogin(input, output, client)
                    else -> Unit
                }
            }
        } catch (_: SocketTimeoutException) {
            // Idle probe that never completed a request; expected.
        } catch (error: Exception) {
            if (running) log("Java client dropped: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun handleJavaStatus(
        input: InputStream,
        output: java.io.OutputStream,
        handshake: SleepProtocol.JavaHandshake,
    ) {
        val (requestId, _) = SleepProtocol.readFramedPacket(input)
        if (requestId != 0) return
        val statusJson = SleepProtocol.javaStatusJson(handshake.protocol, face)
        output.write(SleepProtocol.frameVarIntString(0, statusJson))
        output.flush()
        val (pingId, pingPayload) = try {
            SleepProtocol.readFramedPacket(input)
        } catch (_: EOFException) {
            // Clients that only fetch the status JSON close before the ping packet.
            return
        }
        if (pingId != 1) return
        output.write(SleepProtocol.javaPongPacket(pingPayload))
        output.flush()
    }

    private fun handleJavaLogin(
        input: InputStream,
        output: java.io.OutputStream,
        socket: Socket,
    ) {
        val (packetId, payload) = SleepProtocol.readFramedPacket(input)
        val username = if (packetId == 0) SleepProtocol.parseLoginUsername(payload) else null
        output.write(SleepProtocol.javaDisconnectPacket(face.kickMessage))
        output.flush()
        val ip = socket.inetAddress?.hostAddress
        requestWake("java join by ${username ?: "unknown"} from $ip")
    }

    private fun handleHttpClient(socket: Socket) {
        try {
            socket.use { client ->
                client.soTimeout = CLIENT_TIMEOUT_MS
                client.tcpNoDelay = true
                val input = BufferedInputStream(client.getInputStream())
                val output = client.getOutputStream()
                input.mark(1)
                val first = input.read()
                if (first < 0 || first == 0x16) return
                input.reset()

                val requestText = readHttpRequestHead(input)
                val requestLine = SleepProtocol.parseRequestLine(requestText.substringBefore("\r\n").substringBefore("\n"))
                    ?: return
                val path = requestLine.path
                when {
                    requestLine.method == "GET" && path.substringBefore('?') == "/v1/join" -> {
                        val body = SleepProtocol.netherNetJoinJson(face, SleepProtocol.nonce())
                        output.write(SleepProtocol.httpJsonResponse(body))
                        output.flush()
                    }
                    requestLine.method == "POST" && path.startsWith("/v1/join/") -> {
                        output.write(SleepProtocol.httpStatusResponse(504, "Gateway Timeout"))
                        output.flush()
                        val ip = client.inetAddress?.hostAddress
                        requestWake("bedrock (NetherNet) join from $ip")
                    }
                    else -> {
                        output.write(SleepProtocol.httpStatusResponse(404, "Not Found"))
                        output.flush()
                    }
                }
            }
        } catch (_: SocketTimeoutException) {
        } catch (error: Exception) {
            if (running) log("HTTP client dropped: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun readHttpRequestHead(input: InputStream): String {
        val buffer = ByteArrayOutputStream()
        while (buffer.size() < MAX_HTTP_HEAD_BYTES) {
            val read = input.read()
            if (read < 0) break
            buffer.write(read)
            val bytes = buffer.toByteArray()
            val size = bytes.size
            if (size >= 4 &&
                bytes[size - 4] == '\r'.code.toByte() && bytes[size - 3] == '\n'.code.toByte() &&
                bytes[size - 2] == '\r'.code.toByte() && bytes[size - 1] == '\n'.code.toByte()
            ) break
            if (size >= 2 &&
                bytes[size - 2] == '\n'.code.toByte() && bytes[size - 1] == '\n'.code.toByte()
            ) break
        }
        return buffer.toString(Charsets.ISO_8859_1.name())
    }

    private fun udpLoop(socket: DatagramSocket) {
        val receiveBuffer = ByteArray(2048)
        val packet = DatagramPacket(receiveBuffer, receiveBuffer.size)
        while (running) {
            try {
                packet.setData(receiveBuffer, 0, receiveBuffer.size)
                socket.receive(packet)
            } catch (_: SocketTimeoutException) {
                continue
            } catch (_: SocketException) {
                break
            } catch (_: Exception) {
                if (!running) break
                continue
            }
            val length = packet.length
            val data = packet.data
            val advertisement = SleepProtocol.bedrockAdvertisement(
                face = face,
                serverGuid = serverGuid,
                port = udpPort ?: SleepPorts.DEFAULT_GEYSER_PORT,
            )
            val pong = SleepProtocol.bedrockPong(data, length, serverGuid, advertisement)
            if (pong != null) {
                runCatching {
                    socket.send(DatagramPacket(pong, pong.size, packet.address, packet.port))
                }
                continue
            }
            if (SleepProtocol.isBedrockJoinWake(data, length)) {
                val ip = packet.address?.hostAddress
                requestWake("bedrock join from $ip")
            }
        }
    }

    companion object {
        private const val CLIENT_TIMEOUT_MS = 5_000
        private const val MAX_HTTP_HEAD_BYTES = 8_192
        private const val THREAD_JOIN_TIMEOUT_MS = 2_000L
    }
}
