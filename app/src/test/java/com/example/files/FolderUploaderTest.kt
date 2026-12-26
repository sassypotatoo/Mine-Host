package com.example.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

class FolderUploaderTest {

    private class FakeNode(
        override val name: String?,
        override val isDirectory: Boolean,
        private val bytes: ByteArray = ByteArray(0),
        private val kids: List<FakeNode> = emptyList(),
    ) : FolderUploadNode {
        override fun children(): List<FolderUploadNode> = kids
        override fun openInput(): InputStream? = if (isDirectory) null else ByteArrayInputStream(bytes)
    }

    private fun file(name: String, text: String) = FakeNode(name, false, text.toByteArray())
    private fun dir(name: String, children: List<FakeNode>) = FakeNode(name, true, kids = children)

    private fun withDest(block: (File) -> Unit) {
        val dest = kotlin.io.path.createTempDirectory("minehost-folder-upload").toFile()
        try {
            block(dest)
        } finally {
            dest.deleteRecursively()
        }
    }

    @Test
    fun uploadCopiesNestedFolderTree() = withDest { dest ->
        val source = dir("MyPack", listOf(
            file("config.yml", "cfg"),
            dir("scripts", listOf(file("start.txt", "go"), dir("empty", emptyList()))),
        ))

        val result = FolderUploader.upload(source, dest, "/server")

        assertTrue(result.message, result.success)
        assertEquals("2 added to /server", result.message)
        assertEquals(2, result.added)
        assertEquals("cfg", File(dest, "MyPack/config.yml").readText())
        assertEquals("go", File(dest, "MyPack/scripts/start.txt").readText())
        assertTrue(File(dest, "MyPack/scripts/empty").isDirectory)
    }

    @Test
    fun mergesIntoExistingFolderSkippingConflictsWithoutOverwrite() = withDest { dest ->
        File(dest, "MyPack").mkdirs()
        File(dest, "MyPack/config.yml").writeText("keep")
        val source = dir("MyPack", listOf(
            file("config.yml", "replace"),
            file("extra.txt", "new"),
        ))

        val result = FolderUploader.upload(source, dest, "/server")

        assertTrue(result.message, result.success)
        assertEquals("1 added to /server, 1 skipped", result.message)
        assertEquals(1, result.skipped)
        assertEquals("keep", File(dest, "MyPack/config.yml").readText())
        assertEquals("new", File(dest, "MyPack/extra.txt").readText())
    }

    @Test
    fun existingFileWithFolderNameFails() = withDest { dest ->
        File(dest, "MyPack").writeText("a file")
        val source = dir("MyPack", listOf(file("x.txt", "x")))

        val result = FolderUploader.upload(source, dest, "/server")

        assertFalse(result.success)
        assertEquals("A file named MyPack already exists", result.message)
        assertEquals("a file", File(dest, "MyPack").readText())
        assertFalse(File(dest, "MyPack/x.txt").exists())
    }

    @Test
    fun rejectsDuplicateSanitizedNamesAndInvalidRoot() = withDest { dest ->
        val duplicate = dir("Pack", listOf(file("a?b.txt", "1"), file("a*b.txt", "2")))
        val dupResult = FolderUploader.upload(duplicate, dest, "/server")
        assertFalse(dupResult.success)
        assertTrue(dupResult.message.contains("same safe filename"))
        assertFalse(File(dest, "Pack").exists())

        val invalid = dir("...", listOf(file("a.txt", "1")))
        val invalidResult = FolderUploader.upload(invalid, dest, "/server")
        assertFalse(invalidResult.success)
        assertTrue(invalidResult.message.contains("invalid name"))

        val notFolder = file("single.txt", "x")
        assertFalse(FolderUploader.upload(notFolder, dest, "/server").success)
    }

    @Test
    fun emptyFolderCreatesDirectoryAndExistingEmptyFolderReportsNoNewFiles() = withDest { dest ->
        val source = dir("Empty", emptyList())
        val first = FolderUploader.upload(source, dest, "/server")
        assertTrue(first.message, first.success)
        assertEquals("Created folder Empty in /server", first.message)
        assertTrue(File(dest, "Empty").isDirectory)

        val second = FolderUploader.upload(source, dest, "/server")
        assertTrue(second.message, second.success)
        assertEquals("No new files added to /server", second.message)
    }
}
