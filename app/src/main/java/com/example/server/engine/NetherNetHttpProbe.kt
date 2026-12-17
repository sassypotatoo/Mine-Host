package com.example.server.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Result of a NetherNet `GET /v1/join` probe.
 *
 * [responded] means the server returned HTTP 200 with a NetherNet status JSON object that
 * declares `dataVersion`. A non-200 reply, an unreachable port, or a body that is not a
 * NetherNet status JSON is reported as [responded] = false with [error] explaining why;
 * the caller treats that as "this server is not answering NetherNet" rather than as a crash.
 */
data class NetherNetJoinResult(
    val responded: Boolean,
    val httpStatus: Int? = null,
    val dataVersion: Int? = null,
    val transportLayer: Int? = null,
    val connection: Int? = null,
    val status: String? = null,
    val error: String? = null,
)

/** A split HTTP response: the status line's code and the response body. */
data class NetherNetHttpResponse(val statusCode: Int, val body: String)

/**
 * NetherNet HTTP status probe, added for parity with Anvil MC's third Bedrock status probe.
 *
 * Anvil's probe class (`O1/j`) issues three kinds of readiness probe: a Bedrock UDP
 * unconnected ping, a Java SLP handshake, and a NetherNet HTTP probe `c()` that sends
 * `GET /v1/join HTTP/1.1\r\nHost: ...` over plain TCP and is IPv6 bracket-aware. Its
 * inbound NetherNet relay answers that path with a status JSON carrying `dataVersion`
 * (7), `transportLayer` (2) and `connection` (4), answers 504 for `POST /v1/join/` and
 * 404 for every other path.
 *
 * MineHost already had the first two probes ([BedrockRakNetProbe] and
 * [com.example.javaedition.JavaStatusPingProbe]); this is the missing third. It speaks
 * raw HTTP/1.1 over a TCP socket rather than using HttpURLConnection so the exact request
 * line and Host header match the reference behaviour, and so the caller controls the
 * timeouts explicitly.
 */
object NetherNetHttpProbe {

    const val DEFAULT_TIMEOUT_MS = 1500
    const val MAX_RESPONSE_BYTES = 65536
    const val JOIN_PATH = "/v1/join"

    /**
     * Host header value including the port. IPv6 literals must be bracketed
     * (`[::1]:19132`); an already-bracketed literal is left alone so callers cannot
     * double-bracket. Host names and IPv4 addresses pass through unchanged.
     */
    fun formatHostHeader(host: String, port: Int): String {
        val trimmed = host.trim()
        val hostPart = if (trimmed.contains(':') && !trimmed.startsWith('[')) "[$trimmed]" else trimmed
        return "$hostPart:$port"
    }

    /** The exact request Anvil's NetherNet probe sends, terminated with `Connection: close`. */
    fun buildRequestBytes(host: String, port: Int): ByteArray {
        val request =
            "GET $JOIN_PATH HTTP/1.1\r\n" +
                "Host: ${formatHostHeader(host, port)}\r\n" +
                "Connection: close\r\n\r\n"
        return request.toByteArray(Charsets.US_ASCII)
    }

    /**
     * Probes the NetherNet join endpoint on [host]:[port]. Never throws: any socket or
     * parsing problem is reported as [NetherNetJoinResult.responded] = false so a server
     * that has no NetherNet listener does not affect readiness elsewhere.
     */
    suspend fun probe(host: String, port: Int, timeoutMs: Int = DEFAULT_TIMEOUT_MS): NetherNetJoinResult =
        withContext(Dispatchers.IO) {
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), timeoutMs)
                    socket.soTimeout = timeoutMs
                    socket.getOutputStream().apply {
                        write(buildRequestBytes(host, port))
                        flush()
                    }
                    val raw = readResponseText(socket.getInputStream())
                    val response = parseHttpResponse(raw)
                        ?: return@use NetherNetJoinResult(false, error = "Malformed NetherNet HTTP response")
                    if (response.statusCode != 200) {
                        return@use NetherNetJoinResult(
                            responded = false,
                            httpStatus = response.statusCode,
                            error = "NetherNet endpoint returned HTTP ${response.statusCode}",
                        )
                    }
                    runCatching { parseJoinJson(response.body) }
                        .getOrElse { error ->
                            NetherNetJoinResult(
                                responded = false,
                                httpStatus = 200,
                                error = error.message ?: "NetherNet status JSON was unreadable",
                            )
                        }
                }
            } catch (e: Exception) {
                NetherNetJoinResult(false, error = e.message)
            }
        }

    /** Splits a raw HTTP response into its status code and body; null when it is not HTTP. */
    fun parseHttpResponse(raw: String): NetherNetHttpResponse? {
        if (raw.isBlank()) return null
        val separator = when {
            raw.contains("\r\n\r\n") -> "\r\n\r\n"
            raw.contains("\n\n") -> "\n\n"
            else -> return null
        }
        val head = raw.substringBefore(separator)
        val body = raw.substringAfter(separator, "").trim()
        val statusLine = head.lineSequence().firstOrNull()?.trim().orEmpty()
        if (!statusLine.startsWith("HTTP/")) return null
        val statusCode = statusLine.split(' ').getOrNull(1)?.trim()?.toIntOrNull() ?: return null
        return NetherNetHttpResponse(statusCode, body)
    }

    /**
     * Parses the NetherNet status JSON. `dataVersion` is required: it is the field that
     * distinguishes a NetherNet listener from any other HTTP service answering 200.
     * `transportLayer`, `connection` and `status` are optional.
     */
    fun parseJoinJson(body: String): NetherNetJoinResult {
        require(body.isNotBlank()) { "NetherNet response body is blank" }
        val root = JSONObject(body)
        val dataVersion = if (root.has("dataVersion")) {
            root.optInt("dataVersion", -1).takeIf { it >= 0 }
        } else {
            null
        }
        if (dataVersion == null) {
            throw IllegalArgumentException("NetherNet response is missing dataVersion")
        }
        val transportLayer = if (root.has("transportLayer")) {
            root.optInt("transportLayer", -1).takeIf { it >= 0 }
        } else {
            null
        }
        val connection = if (root.has("connection")) {
            root.optInt("connection", -1).takeIf { it >= 0 }
        } else {
            null
        }
        return NetherNetJoinResult(
            responded = true,
            dataVersion = dataVersion,
            transportLayer = transportLayer,
            connection = connection,
            status = root.optString("status").trim().takeIf(String::isNotBlank),
        )
    }

    /**
     * Reads the whole response. The request advertises `Connection: close`, so the body ends
     * at EOF; the byte cap stops a hostile or confused endpoint from streaming forever.
     */
    private fun readResponseText(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_RESPONSE_BYTES) {
                throw IOException("NetherNet response exceeds $MAX_RESPONSE_BYTES bytes")
            }
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }
}
