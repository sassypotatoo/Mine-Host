package com.example.files

import com.example.data.LocalServerDataService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LocalServerFileOperationsTest {

    private fun withRoot(block: (File, LocalServerDataService) -> Unit) {
        val root = kotlin.io.path.createTempDirectory("minehost-file-ops").toFile()
        try {
            block(root, LocalServerDataService(rootProvider = { root }))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun copiesFileAndFolderAndRefusesOverwriteWithoutFlag() = withRoot { root, service ->
        File(root, "world").mkdirs()
        File(root, "world/level.dat").writeText("abc")
        File(root, "dest/world").mkdirs()
        File(root, "dest/world/stale.txt").writeText("old")

        val failed = service.copy("world", "dest")
        assertFalse(failed.success)
        assertTrue(failed.message.contains("already exists"))

        val overwrite = service.copy("world", "dest", overwrite = true)
        assertTrue(overwrite.message, overwrite.success)
        assertEquals("abc", File(root, "dest/world/level.dat").readText())

        val nested = service.copy("world", "world/level.dat")
        assertFalse(nested.success)
    }

    @Test
    fun rejectsTraversalAndCopyIntoItself() = withRoot { root, service ->
        File(root, "world").mkdirs()
        File(root, "world/level.dat").writeText("abc")
        assertFalse(service.copy("../escape", "world").success)
        assertFalse(service.copy("world", "../escape").success)
        assertFalse(service.copy("world", "world").success)
        assertFalse(service.compress("").success)
        assertFalse(service.clearFolder("").success)
    }

    @Test
    fun movesFileAndRefusesConflict() = withRoot { root, service ->
        File(root, "a.txt").writeText("one")
        File(root, "dest").mkdirs()
        val first = service.move("a.txt", "dest")
        assertTrue(first.message, first.success)
        assertFalse(File(root, "a.txt").exists())
        assertEquals("one", File(root, "dest/a.txt").readText())

        File(root, "a.txt").writeText("two")
        val conflict = service.move("a.txt", "dest")
        assertFalse(conflict.success)
        assertEquals("two", File(root, "a.txt").readText())

        val overwrite = service.move("a.txt", "dest", overwrite = true)
        assertTrue(overwrite.message, overwrite.success)
        assertEquals("two", File(root, "dest/a.txt").readText())
    }

    @Test
    fun compressesAndExtractsZipAndRefusesZipSlip() = withRoot { root, service ->
        File(root, "data").mkdirs()
        File(root, "data/a.txt").writeText("hello")
        File(root, "data/sub").mkdirs()
        File(root, "data/sub/b.txt").writeText("world")

        val compressed = service.compress("data")
        assertTrue(compressed.message, compressed.success)
        val archive = File(root, "data.zip")
        assertTrue(archive.isFile)
        assertFalse(service.compress("data").success)

        File(root, "out").mkdirs()
        val extracted = service.extract("data.zip", "out")
        assertTrue(extracted.message, extracted.success)
        assertEquals("hello", File(root, "out/data/a.txt").readText())
        assertEquals("world", File(root, "out/data/sub/b.txt").readText())

        val again = service.extract("data.zip", "out")
        assertFalse(again.success)
        assertTrue(again.message.contains("already exists"))

        val evil = File(root, "evil.zip")
        ZipOutputStream(evil.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry("../escaped.txt"))
            zip.write("bad".toByteArray())
            zip.closeEntry()
        }
        val rejected = service.extract("evil.zip", "out")
        assertFalse(rejected.success)
        assertTrue(rejected.message.contains("unsafe path"))
        assertFalse(File(root.parentFile, "escaped.txt").exists())

        assertFalse(service.extract("data.txt", "out").success)
        File(root, "data.txt").writeText("not a zip")
        assertFalse(service.extract("data.txt", "out").success)
    }

    @Test
    fun clearsFolderContentsButKeepsFolderAndRootProtection() = withRoot { root, service ->
        File(root, "logs/sub").mkdirs()
        File(root, "logs/sub/a.log").writeText("x")
        File(root, "logs/b.log").writeText("y")

        val cleared = service.clearFolder("logs")
        assertTrue(cleared.message, cleared.success)
        assertTrue(File(root, "logs").isDirectory)
        assertEquals(0, File(root, "logs").listFiles().orEmpty().size)
        assertFalse(service.clearFolder(".").success)
        assertFalse(service.clearFolder("missing").success)
    }

    @Test
    fun serviceDeleteAndClearUndoUseLatestBatchWithCollisionRestore() = withRoot { root, _ ->
        val trash = kotlin.io.path.createTempDirectory("minehost-service-trash").toFile()
        try {
            val store = FileTrashStore(trashRoot = trash)
            val service = LocalServerDataService(rootProvider = { root }, trashStoreOverride = store)
            val original = File(root, "a.txt").apply { writeText("old") }

            val deleted = service.deleteWithUndo("a.txt")
            assertTrue(deleted.message, deleted.success)
            assertTrue(deleted.undoToken != null)
            assertFalse(original.exists())

            val unsafe = service.deleteWithUndo("../escape")
            assertFalse(unsafe.success)
            assertTrue(deleted.undoToken != null)

            File(root, "a.txt").writeText("new")
            val undo = service.undoDelete(deleted.undoToken)
            assertTrue(undo.message, undo.success)
            assertEquals("1 restored", undo.message)
            assertEquals("new", File(root, "a.txt").readText())
            assertEquals("old", File(root, "a (1).txt").readText())

            File(root, "logs/sub").mkdirs()
            File(root, "logs/sub/a.log").writeText("x")
            File(root, "logs/b.log").writeText("y")
            val cleared = service.clearFolderWithUndo("logs")
            assertTrue(cleared.message, cleared.success)
            assertTrue(cleared.undoToken != null)
            assertTrue(File(root, "logs").isDirectory)
            assertEquals(0, File(root, "logs").listFiles().orEmpty().size)

            val restored = service.undoDelete(cleared.undoToken)
            assertTrue(restored.message, restored.success)
            assertEquals("x", File(root, "logs/sub/a.log").readText())
            assertEquals("y", File(root, "logs/b.log").readText())
        } finally {
            trash.deleteRecursively()
        }
    }

    @Test
    fun batchDeleteUsesOneUndoBatchAndSkipsSelectedChildren() = withRoot { root, _ ->
        val trash = kotlin.io.path.createTempDirectory("minehost-batch-trash").toFile()
        try {
            val store = FileTrashStore(trashRoot = trash)
            val service = LocalServerDataService(rootProvider = { root }, trashStoreOverride = store)
            File(root, "one.txt").writeText("1")
            File(root, "two.txt").writeText("2")
            File(root, "folder/child.txt").apply { parentFile?.mkdirs(); writeText("c") }

            val deleted = service.deletePathsWithUndo(
                listOf("one.txt", "two.txt", "folder", "folder/child.txt"),
            )
            assertTrue(deleted.message, deleted.success)
            assertEquals("Deleted 3 items", deleted.message)
            assertTrue(deleted.undoToken != null)
            assertFalse(File(root, "one.txt").exists())
            assertFalse(File(root, "two.txt").exists())
            assertFalse(File(root, "folder").exists())

            val restored = service.undoDelete(deleted.undoToken)
            assertTrue(restored.message, restored.success)
            assertEquals("1", File(root, "one.txt").readText())
            assertEquals("2", File(root, "two.txt").readText())
            assertEquals("c", File(root, "folder/child.txt").readText())
        } finally {
            trash.deleteRecursively()
        }
    }

    @Test
    fun batchDeleteValidatesEmptyAndUnsafePaths() = withRoot { root, service ->
        File(root, "keep.txt").writeText("k")
        assertFalse(service.deletePathsWithUndo(emptyList()).success)
        assertFalse(service.deletePathsWithUndo(listOf("keep.txt", "../escape")).success)
        assertTrue(File(root, "keep.txt").exists())
        assertFalse(service.deletePathsWithUndo(listOf(".")).success)
    }

    @Test
    fun permanentFallbackStillDeletesWhenUndoStoreIsUnavailable() = withRoot { root, service ->
        File(root, "plain.txt").writeText("x")
        val deleted = service.delete("plain.txt")
        assertTrue(deleted.message, deleted.success)
        assertFalse(File(root, "plain.txt").exists())
        assertFalse(service.undoDelete(null).success)
    }
}
