package com.example.transfer

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Socket
import java.security.MessageDigest

/** Device-to-device transfer wire protocol owned by MineHost. */
object TransferProtocol {
    const val SERVICE_TYPE = "_minehost-xfer._tcp."
    const val MAGIC = "MINEHOST_PHONE_TRANSFER"
    const val VERSION = 1
    const val MAX_LINE_BYTES = 16 * 1024
    const val MAX_ARCHIVE_BYTES = 8L * 1024 * 1024 * 1024
    const val DEFAULT_HANDSHAKE_TIMEOUT_MS = 30_000
    const val DEFAULT_TRANSFER_TIMEOUT_MS = 120_000
    const val BUFFER_SIZE = 64 * 1024

    private val SHA256_REGEX = Regex("^[0-9a-f]{64}$")

    fun writeLine(output: OutputStream, json: JSONObject) {
        output.write(json.toString().toByteArray(Charsets.UTF_8))
        output.write('\n'.code)
        output.flush()
    }

    /**
     * Reads one newline-terminated UTF-8 line without buffering past the line.
     * Buffering past it would swallow the binary archive that follows.
     */
    fun readLine(input: InputStream, maxBytes: Int = MAX_LINE_BYTES): String {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value < 0) throw IOException("Connection closed before a complete message was received")
            if (value == '\n'.code) break
            if (buffer.size() >= maxBytes) throw IOException("Protocol message is too large")
            buffer.write(value)
        }
        return buffer.toString(Charsets.UTF_8.name()).trimEnd('\r')
    }

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                if (read > 0) digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun isValidSha256(value: String): Boolean = SHA256_REGEX.matches(value)
}

data class TransferHello(
    val transferId: String,
    val deviceName: String,
    val serverName: String,
    val archiveBytes: Long,
    val archiveSha256: String,
)

sealed interface TransferServerResult {
    data object Completed : TransferServerResult
    data class Denied(val reason: String) : TransferServerResult
    data class Failed(val message: String) : TransferServerResult
}

sealed interface TransferReceiveResult {
    data class Success(val hello: TransferHello, val archiveFile: File) : TransferReceiveResult
    data class Denied(val reason: String) : TransferReceiveResult
    data class Failed(val message: String) : TransferReceiveResult
}

object TransferServerSession {
    /**
     * Serves one authenticated transfer on [socket]. The pairing code must match
     * before any archive bytes leave the device.
     */
    fun serve(
        socket: Socket,
        expectedCode: String,
        hello: TransferHello,
        archiveFile: File,
        onAuthenticated: (deviceName: String) -> Unit = {},
        onProgress: (sentBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): TransferServerResult {
        if (!archiveFile.isFile || archiveFile.length() != hello.archiveBytes) {
            return TransferServerResult.Failed("Transfer archive is missing or its size changed")
        }
        return try {
            socket.soTimeout = TransferProtocol.DEFAULT_HANDSHAKE_TIMEOUT_MS
            val input = socket.getInputStream()
            val output = socket.getOutputStream()

            val helloJson = JSONObject().apply {
                put("type", "hello")
                put("magic", TransferProtocol.MAGIC)
                put("version", TransferProtocol.VERSION)
                put("transferId", hello.transferId)
                put("deviceName", hello.deviceName)
                put("serverName", hello.serverName)
                put("archiveBytes", hello.archiveBytes)
                put("archiveSha256", hello.archiveSha256)
            }
            TransferProtocol.writeLine(output, helloJson)

            val auth = runCatching { JSONObject(TransferProtocol.readLine(input)) }
                .getOrElse { return TransferServerResult.Failed("Malformed pairing message: ${it.message}") }
            if (auth.optString("type") != "auth") {
                return TransferServerResult.Failed("Expected a pairing message")
            }
            val providedCode = auth.optString("code")
            if (!constantTimeEquals(providedCode, expectedCode)) {
                TransferProtocol.writeLine(
                    output,
                    JSONObject().apply {
                        put("type", "ready")
                        put("accepted", false)
                        put("reason", "Pairing code did not match")
                    },
                )
                return TransferServerResult.Denied("Pairing code did not match")
            }

            val receiverName = auth.optString("deviceName").takeIf { it.isNotBlank() }
                ?: "Another phone"
            TransferProtocol.writeLine(
                output,
                JSONObject().apply {
                    put("type", "ready")
                    put("accepted", true)
                },
            )
            onAuthenticated(receiverName)

            socket.soTimeout = TransferProtocol.DEFAULT_TRANSFER_TIMEOUT_MS
            var sent = 0L
            archiveFile.inputStream().use { stream ->
                val buffer = ByteArray(TransferProtocol.BUFFER_SIZE)
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    sent += read
                    onProgress(sent, hello.archiveBytes)
                }
            }
            output.flush()
            if (sent != hello.archiveBytes) {
                TransferServerResult.Failed("Archive ended unexpectedly after $sent bytes")
            } else {
                TransferServerResult.Completed
            }
        } catch (error: IOException) {
            TransferServerResult.Failed(error.message ?: "Connection failed")
        }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (index in a.indices) {
            diff = diff or (a[index].code xor b[index].code)
        }
        return diff == 0
    }
}

object TransferClientSession {
    /**
     * Connects to a sending phone, authenticates with [pairingCode] and writes the
     * received archive to [destinationArchive] after verifying its SHA-256.
     */
    fun receive(
        socket: Socket,
        pairingCode: String,
        deviceName: String,
        destinationArchive: File,
        onHello: (TransferHello) -> Unit = {},
        onProgress: (receivedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): TransferReceiveResult {
        return try {
            socket.soTimeout = TransferProtocol.DEFAULT_HANDSHAKE_TIMEOUT_MS
            val input = socket.getInputStream()
            val output = socket.getOutputStream()

            val helloJson = JSONObject(TransferProtocol.readLine(input))
            if (helloJson.optString("type") != "hello" || helloJson.optString("magic") != TransferProtocol.MAGIC) {
                return TransferReceiveResult.Failed("Not a MineHost transfer endpoint")
            }
            val version = helloJson.optInt("version", -1)
            if (version != TransferProtocol.VERSION) {
                return TransferReceiveResult.Failed("Unsupported transfer protocol version $version")
            }
            val archiveBytes = helloJson.optLong("archiveBytes", -1L)
            if (archiveBytes <= 0L || archiveBytes > TransferProtocol.MAX_ARCHIVE_BYTES) {
                return TransferReceiveResult.Failed("Transfer size is invalid")
            }
            val archiveSha256 = helloJson.optString("archiveSha256")
            if (!TransferProtocol.isValidSha256(archiveSha256)) {
                return TransferReceiveResult.Failed("Transfer checksum is invalid")
            }
            val hello = TransferHello(
                transferId = helloJson.optString("transferId"),
                deviceName = helloJson.optString("deviceName").ifBlank { "Another phone" },
                serverName = helloJson.optString("serverName").ifBlank { "MineHost Server" },
                archiveBytes = archiveBytes,
                archiveSha256 = archiveSha256,
            )
            onHello(hello)

            TransferProtocol.writeLine(
                output,
                JSONObject().apply {
                    put("type", "auth")
                    put("code", pairingCode)
                    put("deviceName", deviceName)
                },
            )
            val ready = JSONObject(TransferProtocol.readLine(input))
            if (ready.optString("type") != "ready") {
                return TransferReceiveResult.Failed("Unexpected response from sending phone")
            }
            if (!ready.optBoolean("accepted", false)) {
                return TransferReceiveResult.Denied(ready.optString("reason").ifBlank { "Transfer was declined" })
            }

            destinationArchive.parentFile?.mkdirs()
            socket.soTimeout = TransferProtocol.DEFAULT_TRANSFER_TIMEOUT_MS
            val digest = MessageDigest.getInstance("SHA-256")
            var received = 0L
            input.use { source ->
                FileOutputStream(destinationArchive).use { target ->
                    val buffer = ByteArray(TransferProtocol.BUFFER_SIZE)
                    while (received < archiveBytes) {
                        val remaining = archiveBytes - received
                        val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                        val read = source.read(buffer, 0, toRead)
                        if (read < 0) {
                            throw IOException("Connection closed after $received of $archiveBytes bytes")
                        }
                        if (read == 0) continue
                        target.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        received += read
                        onProgress(received, archiveBytes)
                    }
                }
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (actualSha != archiveSha256) {
                destinationArchive.delete()
                return TransferReceiveResult.Failed("Checksum mismatch; the transfer was not imported")
            }
            TransferReceiveResult.Success(hello, destinationArchive)
        } catch (error: IOException) {
            runCatching { destinationArchive.delete() }
            TransferReceiveResult.Failed(error.message ?: "Connection failed")
        }
    }
}
