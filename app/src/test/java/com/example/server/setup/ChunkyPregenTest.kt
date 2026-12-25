package com.example.server.setup

import com.example.data.StartServerResult
import com.example.server.ServerStatus
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChunkyPregenTest {

    @get:Rule
    val temp = TemporaryFolder()

    private fun writeNbtInt(dos: DataOutputStream, name: String, value: Int) {
        dos.writeByte(3)
        dos.writeUTF(name)
        dos.writeInt(value)
    }

    private fun writeLevelDat(file: File, spawnX: Int?, spawnY: Int?, spawnZ: Int?) {
        val raw = ByteArrayOutputStream()
        DataOutputStream(raw).use { dos ->
            dos.writeByte(10) // root compound
            dos.writeUTF("")
            dos.writeByte(10) // Data compound
            dos.writeUTF("Data")
            spawnX?.let { writeNbtInt(dos, "SpawnX", it) }
            spawnY?.let { writeNbtInt(dos, "SpawnY", it) }
            spawnZ?.let { writeNbtInt(dos, "SpawnZ", it) }
            dos.writeByte(0) // end Data
            dos.writeByte(0) // end root
        }
        file.parentFile?.mkdirs()
        GZIPOutputStream(file.outputStream()).use { gzip ->
            gzip.write(raw.toByteArray())
        }
    }

    @Test
    fun totalChunksMatchesAnvilFormula() {
        assertEquals(4_225, ChunkyPregenSupport.totalChunks(500))
        assertEquals(9, ChunkyPregenSupport.totalChunks(16))
        assertEquals(9, ChunkyPregenSupport.totalChunks(1))
        assertEquals(25, ChunkyPregenSupport.totalChunks(32))
    }

    @Test
    fun markerAndGate() {
        val dir = temp.newFolder("gate")
        assertTrue(ChunkyPregenSupport.shouldRunPregen(dir, true))
        assertFalse(ChunkyPregenSupport.shouldRunPregen(dir, false))

        assertTrue(ChunkyPregenSupport.writeMarker(dir))
        assertTrue(ChunkyPregenSupport.isPregenComplete(dir))
        assertEquals("done", ChunkyPregenSupport.markerFile(dir).readText())
        assertFalse(ChunkyPregenSupport.shouldRunPregen(dir, true))
    }

    @Test
    fun levelNameFromServerPropertiesTrimsAndFallsBack() {
        val dir = temp.newFolder("props")
        assertEquals("world", ChunkyPregenSupport.levelName(dir))
        File(dir, "server.properties").writeText("level-name= myworld \n")
        assertEquals("myworld", ChunkyPregenSupport.levelName(dir))
        File(dir, "server.properties").writeText("level-name=\n")
        assertEquals("world", ChunkyPregenSupport.levelName(dir))
    }

    @Test
    fun readSpawnParsesGzipBigEndianLevelDat() {
        val dir = temp.newFolder("spawn")
        File(dir, "server.properties").writeText("level-name=myworld\n")
        writeLevelDat(File(dir, "myworld/level.dat"), spawnX = 128, spawnY = 64, spawnZ = -64)
        assertEquals(128 to -64, ChunkyPregenSupport.readSpawn(dir))
    }

    @Test
    fun readSpawnFallsBackToZeroWhenMissingPartialOrMalformed() {
        val missing = temp.newFolder("spawn-missing")
        assertEquals(0 to 0, ChunkyPregenSupport.readSpawn(missing))

        val partial = temp.newFolder("spawn-partial")
        writeLevelDat(File(partial, "world/level.dat"), spawnX = 128, spawnY = 64, spawnZ = null)
        assertEquals(0 to 0, ChunkyPregenSupport.readSpawn(partial))

        val malformed = temp.newFolder("spawn-malformed")
        File(malformed, "world").mkdirs()
        File(malformed, "world/level.dat").writeText("not gzip nbt")
        assertEquals(0 to 0, ChunkyPregenSupport.readSpawn(malformed))
    }

    @Test
    fun progressLineParserMatchesAnvilRegexAndFields() {
        val running = ChunkyPregenSupport.parseProgressLine(
            "Task running for world. Processed: 1,024 chunks (50,5%) ETA: 0:05:10 Total time: 0:05:00 Rate: 12,5 cps"
        )
        assertNotNull(running)
        running!!
        assertEquals("world", running.taskName)
        assertFalse(running.finished)
        assertEquals(1_024, running.processedChunks)
        assertEquals(50.5f, running.percent, 0.001f)
        assertEquals(310_000L, running.etaMillis ?: -1L)
        assertEquals(300_000L, running.totalTimeMillis ?: -1L)
        assertEquals(12.5f, running.rateCps!!, 0.001f)

        val finished = ChunkyPregenSupport.parseProgressLine(
            "Task finished for world. Processed: 2,048 chunks (100,0%) Total time: 0:10:00 Rate: 12,5 cps"
        )
        assertNotNull(finished)
        assertEquals(true, finished!!.finished)
        assertEquals(2_048, finished.processedChunks)
        assertEquals(100f, finished.percent, 0.001f)
        assertTrue(finished.etaMillis == null)
        assertTrue(finished.remainingText().isEmpty())
        assertEquals("5:10", running.remainingText())
    }

    @Test
    fun progressLineParserIgnoresUnrelatedOrMalformedLines() {
        assertNull(ChunkyPregenSupport.parseProgressLine("Task running for world. No progress here"))
        assertNull(ChunkyPregenSupport.parseProgressLine("Processed: garbage"))
        assertNull(ChunkyPregenSupport.parseProgressLine("Task running for world. Processed: abc chunks (10%)"))
        assertNull(ChunkyPregenSupport.parseProgressLine("Task running for world. Processed: 10 chunks (abc%)"))
    }

    private fun prepareSpawn(dir: File) {
        File(dir, "server.properties").writeText("level-name=myworld\n")
        writeLevelDat(File(dir, "myworld/level.dat"), spawnX = 128, spawnY = 64, spawnZ = -64)
    }

    @Test
    fun orchestratorSuccessRunsCommandSequenceAndWritesMarker() = runTest {
        val dir = temp.newFolder("chunky-success")
        prepareSpawn(dir)
        val controller = FakeSetupController()
        controller.onCommand = { command ->
            if (command == "chunky start") {
                controller.emitLog(
                    "Task running for myworld. Processed: 1,024 chunks (50,5%) ETA: 0:05:10 Total time: 0:05:00 Rate: 12,5 cps"
                )
                controller.emitLog(
                    "Task finished for myworld. Processed: 2,048 chunks (100,0%) Total time: 0:10:00 Rate: 12,5 cps"
                )
            }
            true
        }
        var now = 0L
        val statuses = mutableListOf<String>()
        val progress = mutableListOf<Pair<Int, String>>()
        val orchestrator = ChunkyPregenOrchestrator(
            controller = controller,
            delayFn = { now += it },
            nowMs = { now },
        )
        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            radius = null,
            memoryMb = 1024,
            onStatus = { statuses += it },
            onProgress = { percent, remaining -> progress += percent to remaining },
        )

        assertEquals(ChunkyPregenResult.Success, result)
        assertEquals(
            listOf(
                "save-all",
                "chunky shape circle",
                "chunky center 128 -64",
                "chunky radius 500",
                "chunky start",
            ),
            controller.commands,
        )
        assertTrue(ChunkyPregenSupport.isPregenComplete(dir))
        assertEquals("done", ChunkyPregenSupport.markerFile(dir).readText())
        assertTrue(statuses.contains("Starting the server…"))
        assertTrue(statuses.contains("Getting ready to pre-generate…"))
        assertTrue(progress.any { it.first == 100 })
        assertTrue(controller.stopped.isNotEmpty())
    }

    @Test
    fun orchestratorSkipsAfterNoOutputWatchdogAndWritesMarker() = runTest {
        val dir = temp.newFolder("chunky-skip")
        prepareSpawn(dir)
        val controller = FakeSetupController()
        var now = 0L
        val statuses = mutableListOf<String>()
        val orchestrator = ChunkyPregenOrchestrator(
            controller = controller,
            delayFn = { now += it },
            nowMs = { now },
        )
        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            radius = 500,
            memoryMb = 1024,
            onStatus = { statuses += it },
        )

        assertEquals(ChunkyPregenResult.Skipped, result)
        assertTrue(controller.emitted.contains("Chunky produced no output within 90000ms"))
        assertTrue(statuses.contains("No Chunky output — skipping pre-generation"))
        assertTrue(controller.commands.contains("chunky start"))
        assertTrue(ChunkyPregenSupport.isPregenComplete(dir))
        assertTrue(controller.stopped.isNotEmpty())
    }

    @Test
    fun orchestratorCancelSendsChunkyCancelAndDoesNotWriteMarker() = runTest {
        val dir = temp.newFolder("chunky-cancel")
        prepareSpawn(dir)
        val controller = FakeSetupController()
        var now = 0L
        lateinit var orchestrator: ChunkyPregenOrchestrator
        orchestrator = ChunkyPregenOrchestrator(
            controller = controller,
            delayFn = { now += it },
            nowMs = { now },
        )
        controller.onCommand = { command ->
            if (command == "chunky start") {
                controller.emitLog(
                    "Task running for myworld. Processed: 512 chunks (12,1%) ETA: 0:10:00 Total time: 0:00:30 Rate: 12,5 cps"
                )
                orchestrator.requestCancel()
            }
            true
        }

        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            radius = 500,
            memoryMb = 1024,
        )

        assertEquals(ChunkyPregenResult.Cancelled, result)
        assertTrue(controller.commands.contains("chunky cancel"))
        assertFalse(ChunkyPregenSupport.isPregenComplete(dir))
        assertTrue(controller.stopped.isNotEmpty())
    }

    @Test
    fun orchestratorHardCapStopsAndCompletesThroughNormalPath() = runTest {
        val dir = temp.newFolder("chunky-cap")
        prepareSpawn(dir)
        val controller = FakeSetupController()
        controller.onCommand = { command ->
            if (command == "chunky start") {
                controller.emitLog(
                    "Task running for myworld. Processed: 512 chunks (12,1%) ETA: 0:10:00 Total time: 0:00:30 Rate: 12,5 cps"
                )
            }
            true
        }
        var now = 0L
        val logs = mutableListOf<String>()
        val orchestrator = ChunkyPregenOrchestrator(
            controller = controller,
            delayFn = { now += it },
            nowMs = { now },
            hardCapMs = 120_000L,
        )
        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            radius = 500,
            memoryMb = 1024,
            log = { logs += it },
        )

        assertEquals(ChunkyPregenResult.Success, result)
        assertTrue(logs.any { it.contains("Pre-generation hit the 2min cap — stopping") })
        assertTrue(ChunkyPregenSupport.isPregenComplete(dir))
    }

    @Test
    fun orchestratorReportsStartupFailure() = runTest {
        val dir = temp.newFolder("chunky-start-fail")
        prepareSpawn(dir)
        val controller = FakeSetupController()
        controller.onStart = { it.status = ServerStatus.CRASHED }
        var now = 0L
        val orchestrator = ChunkyPregenOrchestrator(
            controller = controller,
            delayFn = { now += it },
            nowMs = { now },
        )
        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            radius = 500,
            memoryMb = 1024,
        )
        assertEquals(
            ChunkyPregenResult.Failed("The server didn't start during pre-generation. Check the Logs tab."),
            result,
        )
        assertFalse(ChunkyPregenSupport.isPregenComplete(dir))
    }

    @Test
    fun orchestratorReportsReadyTimeout() = runTest {
        val dir = temp.newFolder("chunky-timeout")
        prepareSpawn(dir)
        val controller = FakeSetupController()
        controller.onStart = { it.status = ServerStatus.STARTING }
        var now = 0L
        val orchestrator = ChunkyPregenOrchestrator(
            controller = controller,
            timing = SetupTiming(readyTimeoutMs = 1_000L, stopTimeoutMs = 1_000L, pollIntervalMs = 500L),
            delayFn = { now += it },
            nowMs = { now },
        )
        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            radius = 500,
            memoryMb = 1024,
        )
        assertEquals(
            ChunkyPregenResult.Failed("Setup timed out. Check server logs and try again."),
            result,
        )
        assertTrue(controller.stopped.isNotEmpty())
        assertFalse(ChunkyPregenSupport.isPregenComplete(dir))
    }

    @Test
    fun orchestratorReportsRejectedStartWithGenericMessage() = runTest {
        val dir = temp.newFolder("chunky-rejected")
        prepareSpawn(dir)
        val controller = FakeSetupController()
        controller.startResult = StartServerResult.ValidationFailed("port unavailable")
        var now = 0L
        val orchestrator = ChunkyPregenOrchestrator(
            controller = controller,
            delayFn = { now += it },
            nowMs = { now },
        )
        val result = orchestrator.run(
            serverId = "server",
            serverDirectory = dir,
            radius = 500,
            memoryMb = 1024,
        )
        assertEquals(ChunkyPregenResult.Failed("The world could not be pre-generated."), result)
        assertFalse(ChunkyPregenSupport.isPregenComplete(dir))
    }
}
