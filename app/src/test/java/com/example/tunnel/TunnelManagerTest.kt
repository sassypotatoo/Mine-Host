package com.example.tunnel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.File
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TunnelManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var manager: TunnelManager

    private val config = FrpTunnelConfig(
        serverId = "srv-1",
        frpsHost = "example.com",
        frpsPort = 7000,
        remoteUdpPort = 19132,
        localUdpPort = 19133,
        authToken = "test-token",
    )

    /** Credential store that avoids the Android Keystore, which Robolectric does not provide. */
    private class FakeCredentialStore(context: Context) : TunnelCredentialStore(context) {
        private val tokens = mutableMapOf<String, String>()
        override fun saveToken(serverId: String, token: String) {
            tokens[serverId] = token
        }
        override fun readToken(serverId: String): String? = tokens[serverId]
    }

    @Before
    fun setup() {
        // Provide a fake, executable FRPC binary so startTunnel passes its pre-flight validation.
        val tunnelRoot = File(context.filesDir, "frp").apply { mkdirs() }
        File(tunnelRoot, "frpc-arm64").apply {
            createNewFile()
            setExecutable(true)
        }

        manager = TunnelManager(context) { }
        // Never hit the real Android Keystore in unit tests.
        manager.credentialStore = FakeCredentialStore(context)
        // Default: spawn a real process; tests override with a fake.
        manager.processBuilderStarter = { it.start() }
    }

    private fun fakeProcess(vararg lines: String): Process {
        val process = mockk<Process>(relaxed = true)
        val payload = lines.joinToString("\n") { it }
        every { process.inputStream } returns ByteArrayInputStream(payload.toByteArray(StandardCharsets.UTF_8))
        every { process.isAlive } returns true
        return process
    }

    private fun waitForStatus(target: TunnelStatus, timeoutMillis: Long = 5000) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMillis) {
            if (manager.status.value == target) return
            Thread.sleep(20)
        }
        throw AssertionError("Timed out waiting for $target, current status is ${manager.status.value}")
    }

    @Test
    fun stoppedToStartingToRunningOnSuccessfulLogin() = runBlocking {
        manager.processBuilderStarter = { fakeProcess("login to server success") }

        assertTrue(manager.startTunnel(config))
        assertEquals(TunnelStatus.RUNNING, manager.status.value)
    }

    @Test
    fun startingToErrorOnLoginFailed() = runBlocking {
        manager.processBuilderStarter = { fakeProcess("login to server failed: bad token") }

        assertFalse(manager.startTunnel(config))
        assertEquals(TunnelStatus.ERROR, manager.status.value)
    }

    @Test
    fun startingToErrorOnStartError() = runBlocking {
        manager.processBuilderStarter = { fakeProcess("start error: bind failed") }

        assertFalse(manager.startTunnel(config))
        assertEquals(TunnelStatus.ERROR, manager.status.value)
    }

    @Test
    fun startingToErrorOnProcessExitBeforeReady() = runBlocking {
        val process = mockk<Process>(relaxed = true)
        every { process.isAlive } returns false
        manager.processBuilderStarter = { process }

        assertFalse(manager.startTunnel(config))
        assertEquals(TunnelStatus.ERROR, manager.status.value)
    }

    @Test
    fun stoppingObservedBeforeStoppedDuringGracefulStop() = runBlocking {
        manager.processBuilderStarter = { fakeProcess("login to server success") }
        assertTrue(manager.startTunnel(config))
        assertEquals(TunnelStatus.RUNNING, manager.status.value)

        val statuses = mutableListOf<TunnelStatus>()
        val collector = async {
            manager.status.onEach { statuses.add(it) }.first { it == TunnelStatus.STOPPED }
        }
        manager.stopTunnel()
        collector.await()

        assertTrue(statuses.contains(TunnelStatus.STOPPING))
        assertEquals(TunnelStatus.STOPPED, statuses.lastOrNull())
        assertFalse(statuses.contains(TunnelStatus.ERROR))
    }

    @Test
    fun gracefulStopDoesNotLeaveError() = runBlocking {
        manager.processBuilderStarter = { fakeProcess("login to server success") }
        assertTrue(manager.startTunnel(config))
        manager.stopTunnel()

        assertEquals(TunnelStatus.STOPPED, manager.status.value)
        assertNotEquals(TunnelStatus.ERROR, manager.status.value)
    }

    @Test
    fun runningToReconnectingThenErrorOnFailure() = runBlocking {
        val input = PipedInputStream()
        val output = PipedOutputStream(input)
        val process = mockk<Process>(relaxed = true)
        every { process.inputStream } returns input
        every { process.isAlive } returns true
        manager.processBuilderStarter = { process }

        val start = async { manager.startTunnel(config) }
        // First confirm login so startTunnel leaves CONNECTING and returns RUNNING.
        output.write("login to server success\n".toByteArray(StandardCharsets.UTF_8))
        output.flush()
        waitForStatus(TunnelStatus.RUNNING)
        assertTrue(start.await())

        // A reconnect line moves RUNNING -> RECONNECTING.
        output.write("reconnecting to peer\n".toByteArray(StandardCharsets.UTF_8))
        output.flush()
        waitForStatus(TunnelStatus.RECONNECTING)
        assertEquals(TunnelStatus.RECONNECTING, manager.status.value)

        // A subsequent failed login moves RECONNECTING -> ERROR (an exit path).
        output.write("login to server failed\n".toByteArray(StandardCharsets.UTF_8))
        output.flush()
        waitForStatus(TunnelStatus.ERROR)
        assertEquals(TunnelStatus.ERROR, manager.status.value)

        output.close()
    }
}
