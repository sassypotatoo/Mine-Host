package com.example.server

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ServerProfile
import com.example.server.engine.WorldSeedMode
import com.example.server.logs.ServerLogManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ServerManagerResolutionTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun profile(id: String, dir: File): ServerProfile =
        ServerProfile(
            id = id,
            name = "Server $id",
            engineId = "java_paper",
            engineVersionId = "java_paper_stable",
            bedrockVersion = "1.21",
            serverDirectory = dir.absolutePath,
            levelName = "world",
            worldSeed = 0L,
            worldSeedMode = WorldSeedMode.RANDOM,
            worldSeedKnown = true,
        )

    @Test
    fun exactProfileAndDirectoryResolveFromRepository() {
        val dir = tempFolder.newFolder("server-a")
        val manager = ServerManager(context)
        try {
            manager.setProfileRepositoryProvider { listOf(profile("srv-a", dir)) }

            assertEquals("srv-a", manager.findServerProfile("srv-a")?.id)
            assertEquals(dir.absoluteFile, manager.resolveServerDirectory("srv-a")?.absoluteFile)
            assertEquals(dir.absoluteFile, manager.getServerDir("srv-a").absoluteFile)
        } finally {
            manager.close()
        }
    }

    @Test
    fun unknownServerReturnsNoExactDirectory() {
        val manager = ServerManager(context)
        try {
            manager.setProfileRepositoryProvider { emptyList() }

            assertNull(manager.findServerProfile("missing"))
            assertNull(manager.resolveServerDirectory("missing"))
            assertEquals(
                File(context.filesDir, "servers/missing").absoluteFile,
                manager.getServerDir("missing").absoluteFile,
            )
        } finally {
            manager.close()
        }
    }

    @Test
    fun selectedProfileResolvesDirectoryProvider() {
        val dir = tempFolder.newFolder("selected")
        val selected = profile("srv-selected", dir)
        val manager = ServerManager(context)
        try {
            manager.setProfileRepositoryProvider { listOf(selected) }
            manager.setSelectedProfileProvider { selected }

            assertEquals(dir.absoluteFile, manager.getServerDir().absoluteFile)
        } finally {
            manager.close()
        }
    }

    @Test
    fun consoleLogsPersistToAnvilFileAndRestore() {
        val dir = tempFolder.newFolder("logs")
        val target = profile("srv-logs", dir)
        val manager = ServerManager(context)
        try {
            manager.setProfileRepositoryProvider { listOf(target) }
            for (index in 1..50) {
                manager.emitConsoleLine("srv-logs", "line-$index")
            }
            val logFile = File(dir, ServerLogManager.PERSISTED_FILE_NAME)
            assertTrue("console_logs.tmp should be written", logFile.isFile)
            val logs = manager.getRecentLogs("srv-logs", 100)
            assertEquals(50, logs.size)
            assertEquals("line-1", logs.first())
            assertEquals("line-50", logs.last())
        } finally {
            manager.close()
        }

        val restored = ServerManager(context)
        try {
            restored.setProfileRepositoryProvider { listOf(target) }
            val logs = restored.getRecentLogs("srv-logs", 100)
            assertEquals(50, logs.size)
            assertEquals("line-50", logs.last())
        } finally {
            restored.close()
        }

        val cleared = ServerManager(context)
        try {
            cleared.setProfileRepositoryProvider { listOf(target) }
            cleared.clearLogs("srv-logs")
            assertFalse(File(dir, ServerLogManager.PERSISTED_FILE_NAME).exists())
            assertTrue(cleared.getRecentLogs("srv-logs", 100).isEmpty())
        } finally {
            cleared.close()
        }
    }
}
