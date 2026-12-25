package com.example.server

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Manages Class Data Sharing (CDS) archives for bundled Java runtimes.
 *
 * A CDS archive (`lib/server/classes.jsa`) lets the JVM memory-map a pre-processed
 * image of core classes instead of parsing them from JARs at every startup, cutting
 * cold-start time measurably — the same technique Anvil MC uses.
 *
 * MineHost downloads Termux OpenJDK builds at runtime; those builds may or may not
 * ship a `classes.jsa`. When absent, this manager runs `java -Xshare:dump` once per
 * runtime to generate it. A bounded attempt counter prevents infinite retry loops on
 * devices where the dump consistently fails.
 *
 * All operations are non-fatal: a missing or failed archive never prevents a server
 * from starting.
 */
object CdsArchiveManager {

    private const val TAG = "CdsArchiveManager"
    private const val DUMP_TIMEOUT_SECONDS = 60L
    private const val MAX_DUMP_ATTEMPTS = 2
    /** Anvil requires at least 300 MB free before starting the CDS dump service. */
    const val MIN_FREE_SPACE_BYTES = 300L * 1024L * 1024L

    /** Relative path inside the runtime home where the JDK expects its CDS archive. */
    private const val ARCHIVE_RELATIVE_PATH = "lib/server/classes.jsa"

    // ── Archive location ──────────────────────────────────────────────────

    fun archiveFile(runtimeHome: File): File =
        File(runtimeHome, ARCHIVE_RELATIVE_PATH)

    fun isArchiveAvailable(runtimeHome: File): Boolean {
        val file = archiveFile(runtimeHome)
        return file.isFile && file.length() > 0L
    }

    // ── JVM arguments for server launch ───────────────────────────────────

    /**
     * Returns the JVM arguments to append when launching a server, if a CDS archive
     * is available. Returns an empty list otherwise.
     *
     * `-Xshare:auto` tells the JVM to use the archive when possible but to fall back
     * to normal class loading if the archive is stale or incompatible — never fatal.
     */
    fun buildLaunchArgs(runtimeHome: File): List<String> {
        if (!isArchiveAvailable(runtimeHome)) return emptyList()
        return listOf(
            "-XX:SharedArchiveFile=${archiveFile(runtimeHome).absolutePath}",
            "-Xshare:auto"
        )
    }

    // ── JVM arguments for the dump invocation ─────────────────────────────

    /**
     * Builds the argument list for `java -Xshare:dump`, matching Anvil MC's pattern:
     * - `-Xmx512m` to cap dump-process memory.
     * - JDK 25 + API ≥ 30: enable compact object headers (requires experimental unlock).
     * - `-Xshare:dump` to write the archive to the JDK's default location
     *   (`lib/server/classes.jsa` inside the runtime home).
     */
    fun buildDumpArgs(javaMajor: Int, sdkInt: Int = Build.VERSION.SDK_INT): List<String> {
        val args = mutableListOf("-Xmx512m")
        if (javaMajor >= 25 && sdkInt >= 30) {
            args += "-XX:+UnlockExperimentalVMOptions"
            args += "-XX:+UseCompactObjectHeaders"
        }
        args += "-Xshare:dump"
        return args
    }

    // ── Attempt counter ───────────────────────────────────────────────────

    fun attemptsFile(context: Context, javaMajor: Int): File =
        File(context.filesDir, "cds_dump_attempts_java$javaMajor.txt")

    fun readAttempts(file: File): Int {
        if (!file.isFile) return 0
        return runCatching { file.readText().trim().toIntOrNull() ?: 0 }.getOrDefault(0)
    }

    fun writeAttempts(file: File, count: Int) {
        runCatching { file.writeText(count.toString()) }
            .onFailure { Log.w(TAG, "Failed to write CDS attempt counter", it) }
    }

    fun clearAttempts(file: File) {
        if (file.exists()) {
            runCatching { file.delete() }
                .onFailure { Log.w(TAG, "Failed to delete CDS attempt counter", it) }
        }
    }

    fun shouldAttemptDump(
        runtimeHome: File,
        attemptsFile: File,
        maxAttempts: Int = MAX_DUMP_ATTEMPTS,
    ): Boolean {
        if (isArchiveAvailable(runtimeHome)) return false
        return readAttempts(attemptsFile) < maxAttempts
    }

    fun hasEnoughFreeSpace(usableBytes: Long): Boolean = usableBytes >= MIN_FREE_SPACE_BYTES

    // ── Dump execution ────────────────────────────────────────────────────

    /**
     * Runs `java -Xshare:dump` for the given runtime if the archive is missing and
     * the attempt budget has not been exhausted. This is a suspend function intended
     * to be called from a background coroutine; it never throws.
     *
     * @return `true` if the archive exists after the call (either it was already
     *   present or the dump succeeded), `false` otherwise.
     */
    suspend fun ensureArchive(
        context: Context,
        runtimeHome: File,
        javaMajor: Int,
        launcherFile: File,
        onLog: (String) -> Unit = { Log.i(TAG, it) },
    ): Boolean = withContext(Dispatchers.IO) {
        if (isArchiveAvailable(runtimeHome)) return@withContext true

        val attempts = attemptsFile(context, javaMajor)
        if (!shouldAttemptDump(runtimeHome, attempts)) {
            onLog("[CDS] Archive unavailable for Java $javaMajor; attempt budget exhausted. Server will start without CDS.")
            return@withContext false
        }
        if (!hasEnoughFreeSpace(runtimeHome.usableSpace)) {
            onLog("[CDS] Not enough free storage (300 MB required) to generate the startup cache for Java $javaMajor. Server will start without CDS.")
            return@withContext false
        }

        val attemptNumber = readAttempts(attempts) + 1
        writeAttempts(attempts, attemptNumber)
        onLog("[CDS] Generating startup cache for Java $javaMajor (attempt $attemptNumber/$MAX_DUMP_ATTEMPTS)...")

        val dumpArgs = buildDumpArgs(javaMajor)
        val success = runDump(
            context = context,
            launcherFile = launcherFile,
            runtimeHome = runtimeHome,
            javaMajor = javaMajor,
            dumpArgs = dumpArgs,
        )

        if (success && isArchiveAvailable(runtimeHome)) {
            clearAttempts(attempts)
            onLog("[CDS] Java $javaMajor startup cache created. Future server starts will be faster.")
            return@withContext true
        }

        onLog("[CDS] Dump for Java $javaMajor did not produce an archive (attempt $attemptNumber/$MAX_DUMP_ATTEMPTS). Server will start without CDS.")
        false
    }

    private suspend fun runDump(
        context: Context,
        launcherFile: File,
        runtimeHome: File,
        javaMajor: Int,
        dumpArgs: List<String>,
    ): Boolean {
        return try {
            currentCoroutineContext().ensureActive()

            val builder = JavaRuntimeManager.createLauncherProcessBuilder(
                context = context,
                launcherFile = launcherFile,
                runtimeHome = runtimeHome,
                javaMajor = javaMajor,
                javaArguments = dumpArgs,
                workingDir = runtimeHome,
            )

            val process = builder.start()
            val completed = process.waitForCompat(DUMP_TIMEOUT_SECONDS, TimeUnit.SECONDS)

            if (!completed) {
                process.destroyForciblyCompat()
                process.waitForCompat(2, TimeUnit.SECONDS)
                Log.w(TAG, "CDS dump timed out for Java $javaMajor")
                return false
            }

            val exitCode = process.exitValue()
            if (exitCode != 0) {
                val output = runCatching {
                    process.inputStream.bufferedReader().readText().takeLast(512)
                }.getOrDefault("")
                Log.w(TAG, "CDS dump exited $exitCode for Java $javaMajor. Output tail: $output")
                return false
            }

            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: IOException) {
            Log.w(TAG, "CDS dump I/O error for Java $javaMajor: ${e.message}")
            false
        } catch (e: Exception) {
            Log.w(TAG, "CDS dump unexpected error for Java $javaMajor: ${e.message}")
            false
        }
    }
}
