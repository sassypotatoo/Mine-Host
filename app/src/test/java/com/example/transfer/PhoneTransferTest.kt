package com.example.transfer

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ServerProfileRepository
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhoneTransferTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        val serversDir = File(context.filesDir, "servers")
        serversDir.deleteRecursively()
        serversDir.mkdirs()
    }

    private fun tempDir(name: String): File =
        kotlin.io.path.createTempDirectory("minehost-transfer-$name").toFile()

    private fun profileMetadata(name: String, port: Int = 30000): JSONObject = JSONObject().apply {
        put("id", "11111111-1111-4111-8111-111111111111")
        put("name", name)
        put("engineId", "powernukkitx")
        put("engineVersionId", "test-version")
        put("bedrockVersion", "AUTO")
        put("serverDirectory", "/old/device/servers/11111111-1111-4111-8111-111111111111")
        put("levelName", "world")
        put("worldSeedKnown", false)
        put("port", port)
        put("memoryMb", 1024)
        put("maxPlayers", 20)
        put("edition", "BEDROCK")
        put("networkType", "BEDROCK_RAKNET_UDP")
        put("createdAt", 1000L)
        put("updatedAt", 1000L)
    }

    private fun createServerDirectory(root: File, name: String = "Transferable"): File {
        val serverDir = File(root, "server-dir").apply { mkdirs() }
        File(serverDir, ".minehost").mkdirs()
        File(serverDir, ".minehost/profile.json").writeText(profileMetadata(name).toString(2))
        File(serverDir, "server.properties").writeText("server-name=Transferable\n")
        val worldDir = File(serverDir, "worlds/world").apply { mkdirs() }
        File(worldDir, "level.dat").writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        File(serverDir, "plugins").mkdirs()
        return serverDir
    }

    private fun buildArchive(serverDir: File, archiveFile: File): TransferArchive.ArchiveInfo =
        TransferArchive.buildArchive(serverDir, archiveFile)

    @Test
    fun archiveRoundTripRestoresFilesAndProfile() {
        val root = tempDir("archive")
        try {
            val serverDir = createServerDirectory(root, "My World")
            val archiveFile = File(root, "server.zip")
            val info = buildArchive(serverDir, archiveFile)

            assertEquals("My World", info.serverName)
            assertEquals(2, info.fileCount)
            assertEquals(archiveFile.length(), info.archiveBytes)
            assertTrue(TransferProtocol.isValidSha256(info.archiveSha256))
            assertNotNull(info.profileJson)

            val destination = File(root, "restored")
            val extracted = TransferArchive.extractArchive(archiveFile, destination)
            assertEquals("My World", extracted.serverName)
            assertEquals(2, extracted.fileCount)
            assertEquals(
                "server-name=Transferable\n",
                File(destination, "server.properties").readText(),
            )
            assertTrue(
                File(destination, "worlds/world/level.dat").readBytes()
                    .contentEquals(byteArrayOf(1, 2, 3, 4, 5)),
            )
            assertEquals("My World", extracted.profileJson.getString("name"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun loopbackTransferCompletesWithCorrectPairingCode() {
        val root = tempDir("loopback")
        try {
            val serverDir = createServerDirectory(root)
            val archiveFile = File(root, "server.zip")
            val info = buildArchive(serverDir, archiveFile)
            val hello = TransferHello(
                transferId = "transfer-1",
                deviceName = "Sender Phone",
                serverName = info.serverName,
                archiveBytes = info.archiveBytes,
                archiveSha256 = info.archiveSha256,
            )
            val serverSocket = ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
            val serverOutcome = AtomicReference<TransferServerResult?>(null)
            val serverThread = thread(name = "transfer-server-test") {
                try {
                    serverSocket.accept().use { socket ->
                        serverOutcome.set(
                            TransferServerSession.serve(
                                socket = socket,
                                expectedCode = "123456",
                                hello = hello,
                                archiveFile = archiveFile,
                            ),
                        )
                    }
                } catch (error: Throwable) {
                    serverOutcome.set(TransferServerResult.Failed(error.message ?: "test server failed"))
                }
            }
            val receivedArchive = File(root, "received.zip")
            val clientResult = Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", serverSocket.localPort), 5_000)
                TransferClientSession.receive(
                    socket = socket,
                    pairingCode = "123456",
                    deviceName = "Receiver Phone",
                    destinationArchive = receivedArchive,
                )
            }
            serverThread.join(5_000)
            serverSocket.close()

            assertTrue("Client failed: $clientResult", clientResult is TransferReceiveResult.Success)
            assertEquals(TransferServerResult.Completed, serverOutcome.get())
            val success = clientResult as TransferReceiveResult.Success
            assertEquals("Sender Phone", success.hello.deviceName)
            assertEquals("Transferable", success.hello.serverName)
            assertTrue(receivedArchive.isFile)
            assertEquals(info.archiveSha256, TransferProtocol.sha256(receivedArchive))
            assertEquals(archiveFile.length(), receivedArchive.length())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun wrongPairingCodeIsDeniedBeforeArchiveIsSent() {
        val root = tempDir("denied")
        try {
            val serverDir = createServerDirectory(root)
            val archiveFile = File(root, "server.zip")
            val info = buildArchive(serverDir, archiveFile)
            val hello = TransferHello(
                transferId = "transfer-2",
                deviceName = "Sender Phone",
                serverName = info.serverName,
                archiveBytes = info.archiveBytes,
                archiveSha256 = info.archiveSha256,
            )
            val serverSocket = ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
            val serverOutcome = AtomicReference<TransferServerResult?>(null)
            val serverThread = thread(name = "transfer-server-denied-test") {
                try {
                    serverSocket.accept().use { socket ->
                        serverOutcome.set(
                            TransferServerSession.serve(
                                socket = socket,
                                expectedCode = "654321",
                                hello = hello,
                                archiveFile = archiveFile,
                            ),
                        )
                    }
                } catch (error: Throwable) {
                    serverOutcome.set(TransferServerResult.Failed(error.message ?: "test server failed"))
                }
            }
            val receivedArchive = File(root, "received.zip")
            val clientResult = Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", serverSocket.localPort), 5_000)
                TransferClientSession.receive(
                    socket = socket,
                    pairingCode = "123456",
                    deviceName = "Receiver Phone",
                    destinationArchive = receivedArchive,
                )
            }
            serverThread.join(5_000)
            serverSocket.close()

            assertTrue(clientResult is TransferReceiveResult.Denied)
            assertTrue(serverOutcome.get() is TransferServerResult.Denied)
            assertFalse(receivedArchive.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun clientRejectsTamperedArchiveChecksum() {
        val root = tempDir("tampered")
        try {
            val serverSocket = ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))
            val serverThread = thread(name = "transfer-tampered-server") {
                try {
                    serverSocket.accept().use { socket ->
                        val output = socket.getOutputStream()
                        TransferProtocol.writeLine(
                            output,
                            JSONObject().apply {
                                put("type", "hello")
                                put("magic", TransferProtocol.MAGIC)
                                put("version", TransferProtocol.VERSION)
                                put("transferId", "tampered")
                                put("deviceName", "Sender")
                                put("serverName", "Broken")
                                put("archiveBytes", 4L)
                                put("archiveSha256", "0".repeat(64))
                            },
                        )
                        val auth = JSONObject(TransferProtocol.readLine(socket.getInputStream()))
                        check(auth.optString("type") == "auth")
                        TransferProtocol.writeLine(
                            output,
                            JSONObject().apply {
                                put("type", "ready")
                                put("accepted", true)
                            },
                        )
                        output.write(byteArrayOf(1, 2, 3, 4))
                        output.flush()
                    }
                } catch (_: Throwable) {
                }
            }
            val receivedArchive = File(root, "received.zip")
            val clientResult = Socket().use { socket ->
                socket.connect(InetSocketAddress("127.0.0.1", serverSocket.localPort), 5_000)
                TransferClientSession.receive(
                    socket = socket,
                    pairingCode = "123456",
                    deviceName = "Receiver",
                    destinationArchive = receivedArchive,
                )
            }
            serverThread.join(5_000)
            serverSocket.close()

            assertTrue(clientResult is TransferReceiveResult.Failed)
            val message = (clientResult as TransferReceiveResult.Failed).message
            assertTrue(message.contains("Checksum", ignoreCase = true))
            assertFalse(receivedArchive.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun extractionRejectsPathTraversalEntries() {
        val root = tempDir("unsafe")
        try {
            val malicious = File(root, "malicious.zip")
            ZipOutputStream(malicious.outputStream()).use { zip ->
                val manifest = JSONObject().apply {
                    put("format", TransferArchive.FORMAT)
                    put("version", TransferArchive.VERSION)
                    put("serverName", "Evil")
                    put("fileCount", 1)
                    put("totalBytes", 1)
                    put("profile", profileMetadata("Evil"))
                }
                zip.putNextEntry(ZipEntry(TransferArchive.MANIFEST_ENTRY))
                zip.write(manifest.toString().toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("server/../outside.txt"))
                zip.write(byteArrayOf(1))
                zip.closeEntry()
            }
            val result = runCatching {
                TransferArchive.extractArchive(malicious, File(root, "restore"))
            }
            assertTrue(result.isFailure)
            assertFalse(File(root, "outside.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun importTransferredProfileCreatesNewIdentityPortAndFiles() = runTest {
        val repository = ServerProfileRepository(context)
        repository.loadProfiles()
        val root = tempDir("import")
        try {
            val staged = File(root, "staged").apply { mkdirs() }
            File(staged, "server.properties").writeText("motd=imported\n")
            File(staged, "worlds/world").mkdirs()
            File(staged, "worlds/world/level.dat").writeBytes(byteArrayOf(9, 8, 7))

            val first = repository.importTransferredProfile(profileMetadata("Imported", 30000), staged).getOrThrow()
            assertNotEquals("11111111-1111-4111-8111-111111111111", first.id)
            assertEquals("Imported", first.name)
            assertEquals(30000, first.port)
            assertEquals("motd=imported\n", File(first.serverDirectory, "server.properties").readText())
            assertTrue(File(first.serverDirectory, "worlds/world/level.dat").isFile)
            assertTrue(File(first.serverDirectory, ".minehost/profile.json").isFile)
            assertFalse(File(first.serverDirectory, "outside.txt").exists())

            val second = repository.importTransferredProfile(profileMetadata("Imported", 30000), staged).getOrThrow()
            assertNotEquals(first.id, second.id)
            assertNotEquals(30000, second.port)

            val reloaded = ServerProfileRepository(context)
            reloaded.loadProfiles()
            val ids = reloaded.profiles.value.map { it.id }.toSet()
            assertTrue(first.id in ids)
            assertTrue(second.id in ids)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun importTransferredProfileRejectsMissingStagedFiles() = runTest {
        val repository = ServerProfileRepository(context)
        repository.loadProfiles()
        val root = tempDir("missing")
        try {
            val result = repository.importTransferredProfile(
                profileMetadata("Missing"),
                File(root, "does-not-exist"),
            )
            assertTrue(result.isFailure)
        } finally {
            root.deleteRecursively()
        }
    }
}
