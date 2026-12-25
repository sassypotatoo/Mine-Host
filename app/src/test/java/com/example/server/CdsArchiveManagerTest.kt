package com.example.server

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CdsArchiveManagerTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var runtimeHome: File
    private lateinit var context: Context

    @Before
    fun setUp() {
        runtimeHome = temporaryFolder.newFolder("runtime")
        context = ApplicationProvider.getApplicationContext()
    }

    // ── Archive location ──────────────────────────────────────────────────

    @Test
    fun archiveFilePointsToLibServerClassesJsa() {
        val archive = CdsArchiveManager.archiveFile(runtimeHome)
        assertEquals(
            File(runtimeHome, "lib/server/classes.jsa").absolutePath,
            archive.absolutePath,
        )
    }

    @Test
    fun isArchiveAvailableReturnsFalseWhenMissing() {
        assertFalse(CdsArchiveManager.isArchiveAvailable(runtimeHome))
    }

    @Test
    fun isArchiveAvailableReturnsFalseWhenEmpty() {
        val archive = createArchive(0)
        assertTrue(archive.exists())
        assertFalse(CdsArchiveManager.isArchiveAvailable(runtimeHome))
    }

    @Test
    fun isArchiveAvailableReturnsTrueWhenNonEmpty() {
        createArchive(128)
        assertTrue(CdsArchiveManager.isArchiveAvailable(runtimeHome))
    }

    // ── Launch args ───────────────────────────────────────────────────────

    @Test
    fun buildLaunchArgsReturnsEmptyWhenArchiveMissing() {
        assertEquals(emptyList<String>(), CdsArchiveManager.buildLaunchArgs(runtimeHome))
    }

    @Test
    fun buildLaunchArgsReturnsSharedArchiveFileAndAutoWhenPresent() {
        createArchive(128)
        val args = CdsArchiveManager.buildLaunchArgs(runtimeHome)
        assertEquals(2, args.size)
        assertTrue(args[0].startsWith("-XX:SharedArchiveFile="))
        assertTrue(args[0].contains("classes.jsa"))
        assertEquals("-Xshare:auto", args[1])
    }

    // ── Dump args ─────────────────────────────────────────────────────────

    @Test
    fun buildDumpArgsAlwaysIncludesXmx512mAndXshareDump() {
        val args = CdsArchiveManager.buildDumpArgs(javaMajor = 17, sdkInt = 33)
        assertTrue(args.contains("-Xmx512m"))
        assertTrue(args.contains("-Xshare:dump"))
    }

    @Test
    fun buildDumpArgsDoesNotIncludeCompactHeadersForJava17() {
        val args = CdsArchiveManager.buildDumpArgs(javaMajor = 17, sdkInt = 33)
        assertFalse(args.any { it.contains("UseCompactObjectHeaders") })
    }

    @Test
    fun buildDumpArgsDoesNotIncludeCompactHeadersForJava21() {
        val args = CdsArchiveManager.buildDumpArgs(javaMajor = 21, sdkInt = 33)
        assertFalse(args.any { it.contains("UseCompactObjectHeaders") })
    }

    @Test
    fun buildDumpArgsIncludesCompactHeadersForJava25OnApi30Plus() {
        val args = CdsArchiveManager.buildDumpArgs(javaMajor = 25, sdkInt = 30)
        assertTrue(args.contains("-XX:+UnlockExperimentalVMOptions"))
        assertTrue(args.contains("-XX:+UseCompactObjectHeaders"))
    }

    @Test
    fun buildDumpArgsExcludesCompactHeadersForJava25BelowApi30() {
        val args = CdsArchiveManager.buildDumpArgs(javaMajor = 25, sdkInt = 29)
        assertFalse(args.any { it.contains("UseCompactObjectHeaders") })
    }

    @Test
    fun buildDumpArgsCompactHeadersComeBeforeXshareDump() {
        val args = CdsArchiveManager.buildDumpArgs(javaMajor = 25, sdkInt = 33)
        val dumpIndex = args.indexOf("-Xshare:dump")
        val compactIndex = args.indexOfFirst { it.contains("UseCompactObjectHeaders") }
        assertTrue("Compact headers should precede -Xshare:dump", compactIndex < dumpIndex)
    }

    // ── Attempt counter ───────────────────────────────────────────────────

    @Test
    fun readAttemptsReturnsZeroWhenFileMissing() {
        val file = File(temporaryFolder.root, "attempts.txt")
        assertEquals(0, CdsArchiveManager.readAttempts(file))
    }

    @Test
    fun writeAndReadAttemptsRoundTrips() {
        val file = File(temporaryFolder.root, "attempts.txt")
        CdsArchiveManager.writeAttempts(file, 2)
        assertEquals(2, CdsArchiveManager.readAttempts(file))
    }

    @Test
    fun clearAttemptsDeletesFile() {
        val file = File(temporaryFolder.root, "attempts.txt")
        CdsArchiveManager.writeAttempts(file, 3)
        CdsArchiveManager.clearAttempts(file)
        assertFalse(file.exists())
        assertEquals(0, CdsArchiveManager.readAttempts(file))
    }

    @Test
    fun clearAttemptsIsNoOpWhenFileMissing() {
        val file = File(temporaryFolder.root, "attempts.txt")
        CdsArchiveManager.clearAttempts(file) // must not throw
        assertFalse(file.exists())
    }

    // ── shouldAttemptDump ─────────────────────────────────────────────────

    @Test
    fun shouldAttemptDumpReturnsTrueWhenArchiveMissingAndNoAttempts() {
        val attempts = File(temporaryFolder.root, "attempts.txt")
        assertTrue(CdsArchiveManager.shouldAttemptDump(runtimeHome, attempts))
    }

    @Test
    fun shouldAttemptDumpReturnsFalseWhenArchivePresent() {
        createArchive(128)
        val attempts = File(temporaryFolder.root, "attempts.txt")
        assertFalse(CdsArchiveManager.shouldAttemptDump(runtimeHome, attempts))
    }

    @Test
    fun shouldAttemptDumpReturnsFalseWhenMaxAttemptsReached() {
        val attempts = File(temporaryFolder.root, "attempts.txt")
        CdsArchiveManager.writeAttempts(attempts, 2)
        assertFalse(CdsArchiveManager.shouldAttemptDump(runtimeHome, attempts))
    }

    @Test
    fun shouldAttemptDumpReturnsTrueWhenBelowMaxAttempts() {
        val attempts = File(temporaryFolder.root, "attempts.txt")
        CdsArchiveManager.writeAttempts(attempts, 1)
        assertTrue(CdsArchiveManager.shouldAttemptDump(runtimeHome, attempts))
    }

    @Test
    fun hasEnoughFreeSpaceRequiresAtLeast300Mb() {
        assertFalse(CdsArchiveManager.hasEnoughFreeSpace(0L))
        assertFalse(CdsArchiveManager.hasEnoughFreeSpace(CdsArchiveManager.MIN_FREE_SPACE_BYTES - 1))
        assertTrue(CdsArchiveManager.hasEnoughFreeSpace(CdsArchiveManager.MIN_FREE_SPACE_BYTES))
        assertTrue(CdsArchiveManager.hasEnoughFreeSpace(CdsArchiveManager.MIN_FREE_SPACE_BYTES + 1))
    }

    @Test
    fun shouldAttemptDumpRespectsCustomMaxAttempts() {
        val attempts = File(temporaryFolder.root, "attempts.txt")
        CdsArchiveManager.writeAttempts(attempts, 1)
        assertFalse(CdsArchiveManager.shouldAttemptDump(runtimeHome, attempts, maxAttempts = 1))
        assertTrue(CdsArchiveManager.shouldAttemptDump(runtimeHome, attempts, maxAttempts = 2))
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private fun createArchive(sizeBytes: Int): File {
        val archive = CdsArchiveManager.archiveFile(runtimeHome)
        archive.parentFile?.mkdirs()
        archive.writeBytes(ByteArray(sizeBytes) { 0x42 })
        return archive
    }
}
