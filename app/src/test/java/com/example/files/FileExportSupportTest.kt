package com.example.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipFile

class FileExportSupportTest {

    private fun withTempDir(block: (File) -> Unit) {
        val dir = kotlin.io.path.createTempDirectory("minehost-export").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun directExportWritesSingleFileBytes() = withTempDir { dir ->
        val file = File(dir, "server.properties").apply { writeText("motd=Hello\n") }
        val output = ByteArrayOutputStream()

        FileExportSupport.write(listOf(file), output, zip = false)

        assertEquals("motd=Hello\n", output.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun folderExportIncludesFolderRootAndSkipsAnvilMarkerFiles() = withTempDir { dir ->
        val folder = File(dir, "world").apply { mkdirs() }
        File(folder, "level.dat").writeText("level")
        File(folder, "region").mkdirs()
        File(folder, "region/r.0.0.mca").writeText("region")
        File(folder, "pending_plugins.json").writeText("{}")
        File(folder, "nethernet_failed.txt").writeText("marker")
        val archive = File(dir, "world.zip")

        archive.outputStream().use { output ->
            FileExportSupport.write(listOf(folder), output, zip = true)
        }

        ZipFile(archive).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue(names.contains("world/"))
            assertTrue(names.contains("world/level.dat"))
            assertTrue(names.contains("world/region/"))
            assertTrue(names.contains("world/region/r.0.0.mca"))
            assertFalse(names.contains("world/pending_plugins.json"))
            assertFalse(names.contains("world/nethernet_failed.txt"))
            assertEquals("level", zip.getInputStream(zip.getEntry("world/level.dat")).readBytes().decodeToString())
        }
    }

    @Test
    fun multiSelectionExportZipsEachSourceAtRoot() = withTempDir { dir ->
        val first = File(dir, "a.txt").apply { writeText("one") }
        val folder = File(dir, "plugins").apply { mkdirs() }
        File(folder, "config.yml").writeText("enabled: true")
        val archive = File(dir, "selection.zip")

        archive.outputStream().use { output ->
            FileExportSupport.write(listOf(first, folder), output, zip = true)
        }

        ZipFile(archive).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue(names.contains("a.txt"))
            assertTrue(names.contains("plugins/"))
            assertTrue(names.contains("plugins/config.yml"))
        }
    }

    @Test
    fun rootNamePrefixesSingleSourceExport() = withTempDir { dir ->
        val folder = File(dir, "world").apply { mkdirs() }
        File(folder, "level.dat").writeText("level")
        val archive = File(dir, "prefixed.zip")

        archive.outputStream().use { output ->
            FileExportSupport.write(listOf(folder), output, zip = true, rootName = "MyServer")
        }

        ZipFile(archive).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue(names.contains("MyServer/"))
            assertTrue(names.contains("MyServer/level.dat"))
        }
    }
}
