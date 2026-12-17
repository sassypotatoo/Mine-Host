package com.example.server.engine

import com.example.server.version.LaunchMode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Launch support for Forge/NeoForge (Tier 2.2a).
 *
 * These tests cover launch metadata and the args-file resolution that lets a Forge or
 * NeoForge install start through its own `_args.txt`. They deliberately do not assert
 * anything about catalog download URLs or checksums: no Forge/NeoForge catalog entry has
 * been published yet, and inventing one would mean inventing a checksum.
 */
class ForgeNeoForgeLaunchSupportTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun forgeAndNeoForgeSpecsAreRegistered() {
        val forge = EngineCatalog.getSpec("java_forge")
        assertNotNull(forge)
        assertEquals("forge-server.jar", forge!!.jarName)
        assertEquals(25565, forge.defaultPort)
        assertEquals("Forge", forge.family)
        assertTrue(forge.successPatterns.contains("Done ("))
        assertTrue(forge.applicationArguments.contains("nogui"))

        val neoForge = EngineCatalog.getSpec("java_neoforge")
        assertNotNull(neoForge)
        assertEquals("neoforge-server.jar", neoForge!!.jarName)
        assertEquals(25565, neoForge.defaultPort)
        assertEquals("NeoForge", neoForge.family)
        assertTrue(neoForge.successPatterns.contains("Done ("))

        assertTrue(EngineCatalog.ALL_ENGINES.any { it.id == "java_forge" })
        assertTrue(EngineCatalog.ALL_ENGINES.any { it.id == "java_neoforge" })
    }

    @Test
    fun everyEngineIdIsUnique() {
        val ids = EngineCatalog.ALL_ENGINES.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun launchModeExposesArgsFile() {
        assertEquals(3, LaunchMode.entries.size)
        assertEquals(LaunchMode.ARGS_FILE, LaunchMode.valueOf("ARGS_FILE"))
    }

    @Test
    fun usableArgsFileExcludesWindowsAndNonArgsFiles() {
        assertTrue(EngineArgsFileResolver.isUsableArgsFile("unix_args.txt"))
        assertTrue(EngineArgsFileResolver.isUsableArgsFile("neoforge-21.1.133_unix_args.txt"))
        assertFalse(EngineArgsFileResolver.isUsableArgsFile("win_args.txt"))
        assertFalse(EngineArgsFileResolver.isUsableArgsFile("args.txt"))
        assertFalse(EngineArgsFileResolver.isUsableArgsFile("readme.txt"))
    }

    @Test
    fun resolverReturnsNullWithoutLibrariesDirectory() {
        val root = temporaryFolder.newFolder("no-libraries")
        assertNull(EngineArgsFileResolver.resolve(root))
    }

    @Test
    fun resolverReturnsNullWhenInstallHasNoArgsFile() {
        val root = temporaryFolder.newFolder("libs-without-args")
        File(root, "libraries/net/minecraft").mkdirs()
        assertNull(EngineArgsFileResolver.resolve(root))
    }

    @Test
    fun resolverFindsNestedUnixArgsFile() {
        val root = temporaryFolder.newFolder("neoforge")
        val nested = File(root, "libraries/net/neoforge/neoforge/21.1.133").apply { mkdirs() }
        val args = File(nested, "unix_args.txt").apply { writeText("-cp libraries main") }
        val resolved = EngineArgsFileResolver.resolve(root)
        assertNotNull(resolved)
        assertEquals(args.canonicalFile, resolved!!.canonicalFile)
    }

    @Test
    fun resolverIgnoresWindowsOnlyArgsFile() {
        val root = temporaryFolder.newFolder("windows-only")
        val nested = File(root, "libraries/net/minecraftforge/forge").apply { mkdirs() }
        File(nested, "win_args.txt").apply { writeText("-cp libraries main") }
        assertNull(EngineArgsFileResolver.resolve(root))
    }

    @Test
    fun resolverPrefersUnixArgsFileOverOtherArgsFiles() {
        val root = temporaryFolder.newFolder("mixed-args")
        val nested = File(root, "libraries/net/minecraftforge/forge/1.20.1-47.2.0").apply { mkdirs() }
        File(nested, "universal_args.txt").apply { writeText("-cp libraries main") }
        File(nested, "unix_args.txt").apply { writeText("-cp libraries main") }
        assertEquals("unix_args.txt", EngineArgsFileResolver.resolve(root)!!.name)
    }

    @Test
    fun resolverPicksNewestWhenSeveralPreferredFilesExist() {
        val root = temporaryFolder.newFolder("two-installs")
        val stale = File(root, "libraries/net/minecraftforge/forge/1.20.1-47.1.0").apply { mkdirs() }
        val fresh = File(root, "libraries/net/minecraftforge/forge/1.20.1-47.2.0").apply { mkdirs() }
        val staleArgs = File(stale, "unix_args.txt").apply { writeText("stale") }
        val freshArgs = File(fresh, "unix_args.txt").apply { writeText("fresh") }
        staleArgs.setLastModified(System.currentTimeMillis() - 3_600_000L)
        freshArgs.setLastModified(System.currentTimeMillis())
        assertEquals(freshArgs.canonicalFile, EngineArgsFileResolver.resolve(root)!!.canonicalFile)
    }
}