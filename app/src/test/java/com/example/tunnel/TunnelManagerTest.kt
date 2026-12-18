package com.example.tunnel

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.File
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import org.junit.After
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
    private val openStreams = mutableListOf<PipedOutputStream>()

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
        override fun saveToken(serverId: String, token: String) { tokens[serverId] = token }
        override fun readToken(serverId: String): String? = tokens[serverId]
    }

    @Before
    fun setup() {
        // Provide a fake, executable FRPC binary so startTunnel passes pre-flight validation.
        val tunnelRoot = File(context.filesDir, "frp").apply { mkdirs() }
        File(tunnelRoot, "frpc-arm64").apply {
            createNewFile()
            setExecutable(true)
        }
        TunnelManager.startupTimeoutMsOverride = 5_000L
        manager = TunnelManager(context) { }
        manager.credentialStore = FakeCredentialStore(context)
        manager.processBuilderStarter = { it.start() }
    }

    @After
    fun tearDown() {
        openStreams.forEach { runCatching { it.close() } }
        openStreams.clear()
        runCatching { manager.close() }
        TunnelManager.startupTimeoutMsOverride = null
    }

    /** Fake process whose stream hits EOF immediately — safe for failure scenarios only. */
    private fun fakeProcess(vararg lines: String): Process {
        val process = mockk<Process>(relaxed = true)
        val payload = lines.joinToString("\n")
        every { process.inputStream } returns
            ByteArrayInputStream(payload.toByteArray(StandardCharsets.UTF_8))
        every { process.isAlive } returns true
        return process
    }

    /**
     * Fake process backed by a pipe that stays open until tearDown.
     * Prevents the EOF → finally → fail() race that would flip RUNNING to ERROR.
     */
    private fun fakeProcessWithPipe(): Pair<Process, PipedOutputStream> {
        val input = PipedInputStream()
        val output = PipedOutputStream(input)
        openStreams.add(output)
        val process = mockk<Process>(relaxed = true)
        every { process.inputStream } returns input
        every { process.isAlive } returns true
        return process to output
    }

    private fun PipedOutputStream.writeLine(line: String) {
        write("$line\n".toByteArray(StandardCharsets.UTF_8))
        flush()
    }

    private fun waitForStatus(target: TunnelStatus, timeoutMillis: Long = 5000) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMillis) {
            if (manager.status.value == target) return
            Thread.sleep(20)
        }
        throw AssertionError(
            "Timed out waiting for $target, current status is ${manager.status.value}"
        )
    }

    // ── STOPPED → STARTING → RUNNING ──────────────────────────────────────

    @Test
    fun stoppedToStartingToRunningOnSuccessfulLogin() = runBlocking {
        val (process, output) = fakeProcessWithPipe()
        manager.processBuilderStarter = { process }
        output.writeLine("login to server success")

        assertTrue(manager.startTunnel(config))
        assertEquals(TunnelStatus.RUNNING, manager.status.value)
    }

    // ── STARTING → ERROR ──────────────────────────────────────────────────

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
        // Empty stream so the log coroutine hits EOF instead of spinning on a mock.
        every { process.inputStream } returns ByteArrayInputStream(ByteArray(0))
        manager.processBuilderStarter = { process }

        assertFalse(manager.startTunnel(config))
        assertEquals(TunnelStatus.ERROR, manager.status.value)
    }

    // ── Graceful stop: STOPPING observed before STOPPED ───────────────────

    @Test
    fun stoppingObservedBeforeStoppedDuringGracefulStop() = runBlocking {
        val stopLatch = CountDownLatch(1)
        val (process, output) = fakeProcessWithPipe()
        // Hold stopTunnel inside process.waitFor(timeout, unit) so STOPPING stays visible.
        every { process.waitFor(any<Long>(), any()) } answers {
            stopLatch.await(5, TimeUnit.SECONDS)
            true
        }
        manager.processBuilderStarter = { process }
        output.writeLine("login to server success")
        assertTrue(manager.startTunnel(config))
        assertEquals(TunnelStatus.RUNNING, manager.status.value)

        // stopTunnel() is synchronous; run it on a background thread so the test
        // thread can observe STOPPING before the latch releases it to STOPPED.
        val stopThread = thread { manager.stopTunnel() }
        waitForStatus(TunnelStatus.STOPPING)
        stopLatch.countDown()
        stopThread.join(5000)

        assertEquals(TunnelStatus.STOPPED, manager.status.value)
    }

    @Test
    fun gracefulStopDoesNotLeaveError() = runBlocking {
        val (process, output) = fakeProcessWithPipe()
        manager.processBuilderStarter = { process }
        output.writeLine("login to server success")
        assertTrue(manager.startTunnel(config))

        manager.stopTunnel()

        assertEquals(TunnelStatus.STOPPED, manager.status.value)
        assertNotEquals(TunnelStatus.ERROR, manager.status.value)
    }

    // ── RUNNING → RECONNECTING → ERROR (exit path) ────────────────────────

    @Test
    fun runningToReconnectingThenErrorOnFailure() = runBlocking {
        val (process, output) = fakeProcessWithPipe()
        manager.processBuilderStarter = { process }

        // runBlocking is a single-threaded event loop and waitForStatus busy-waits with
        // Thread.sleep, so a plain async here would never be scheduled. Start the tunnel
        // on the IO dispatcher so it runs concurrently with the status polling below.
        val start = async(Dispatchers.IO) { manager.startTunnel(config) }
        output.writeLine("login to server success")
        waitForStatus(TunnelStatus.RUNNING)
        assertTrue(start.await())

        output.writeLine("reconnecting to peer")
        waitForStatus(TunnelStatus.RECONNECTING)
        assertEquals(TunnelStatus.RECONNECTING, manager.status.value)

        // A subsequent failure is an exit path out of RECONNECTING.
        output.writeLine("login to server failed")
        waitForStatus(TunnelStatus.ERROR)
        assertEquals(TunnelStatus.ERROR, manager.status.value)
    }
}
