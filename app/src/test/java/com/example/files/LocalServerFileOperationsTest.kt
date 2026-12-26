package com.example.files

import com.example.data.LocalServerDataService
import com.example.files.FileConflictPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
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
    fun pastePathsCopiesSkipsConflictsAndMoves() = withRoot { root, service ->
        File(root, "one.txt").writeText("1")
        File(root, "pack").mkdirs()
        File(root, "pack/a.txt").writeText("a")
        File(root, "dest").mkdirs()

        val copied = service.pastePaths(listOf("one.txt", "pack"), "dest", move = false)
        assertTrue(copied.message, copied.success)
        assertEquals("2 copied", copied.message)
        assertEquals("1", File(root, "dest/one.txt").readText())
        assertEquals("a", File(root, "dest/pack/a.txt").readText())
        assertTrue(File(root, "one.txt").exists())

        val again = service.pastePaths(listOf("one.txt", "pack"), "dest", move = false)
        assertFalse(again.success)
        assertEquals("No files copied: 2 skipped", again.message)
        assertEquals("1", File(root, "dest/one.txt").readText())

        val moved = service.pastePaths(listOf("one.txt"), "dest", move = true)
        assertFalse(moved.success)
        val moveToEmpty = File(root, "moved").apply { mkdirs() }
        val actualMove = service.pastePaths(listOf("one.txt"), "moved", move = true)
        assertTrue(actualMove.message, actualMove.success)
        assertEquals("1 moved", actualMove.message)
        assertFalse(File(root, "one.txt").exists())
        assertEquals("1", File(root, "moved/one.txt").readText())
        assertTrue(moveToEmpty.isDirectory)
    }

    @Test
    fun pastePathsDedupesSelectedChildrenAndValidatesInput() = withRoot { root, service ->
        File(root, "pack").mkdirs()
        File(root, "pack/a.txt").writeText("a")
        File(root, "keep.txt").writeText("k")
        File(root, "dest").mkdirs()

        val deduped = service.pastePaths(listOf("pack", "pack/a.txt"), "dest", move = false)
        assertTrue(deduped.message, deduped.success)
        assertEquals("1 copied", deduped.message)
        assertTrue(File(root, "dest/pack/a.txt").exists())
        assertFalse(File(root, "dest/a.txt").exists())

        assertFalse(service.pastePaths(emptyList(), "dest", move = false).success)
        assertFalse(service.pastePaths(listOf("keep.txt"), "../escape", move = false).success)
        assertFalse(service.pastePaths(listOf("keep.txt"), "keep.txt", move = false).success)
        assertFalse(service.pastePaths(listOf("missing.txt"), "dest", move = false).success)
        assertFalse(service.pastePaths(listOf("."), "dest", move = false).success)
        assertTrue(File(root, "keep.txt").exists())
    }

    @Test
    fun compressPathsZipsSelectionAndValidatesNames() = withRoot { root, service ->
        File(root, "one.txt").writeText("1")
        File(root, "pack").mkdirs()
        File(root, "pack/a.txt").writeText("a")

        val zipped = service.compressPaths(listOf("one.txt", "pack", "pack/a.txt"), "", null)
        assertTrue(zipped.message, zipped.success)
        assertEquals("Created archive.zip", zipped.message)
        ZipFile(File(root, "archive.zip")).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toSet()
            assertTrue(names.contains("one.txt"))
            assertTrue(names.contains("pack/a.txt"))
            assertEquals("a", zip.getInputStream(zip.getEntry("pack/a.txt")).bufferedReader().readText())
        }

        val single = service.compressPaths(listOf("one.txt"), "", null)
        assertTrue(single.message, single.success)
        assertEquals("Created one.txt.zip", single.message)

        val again = service.compressPaths(listOf("one.txt"), "", null)
        assertFalse(again.success)
        assertTrue(again.message.contains("already exists"))

        File(root, "sub1").mkdirs()
        File(root, "sub2").mkdirs()
        File(root, "sub1/same.txt").writeText("1")
        File(root, "sub2/same.txt").writeText("2")
        val duplicate = service.compressPaths(listOf("sub1/same.txt", "sub2/same.txt"), "", null)
        assertFalse(duplicate.success)
        assertTrue(duplicate.message.contains("same name"))

        assertFalse(service.compressPaths(emptyList(), "", null).success)
        assertFalse(service.compressPaths(listOf("one.txt"), "../escape", null).success)
        assertFalse(service.compressPaths(listOf("."), "", null).success)
    }

    @Test
    fun pasteConflictPreflightAndReplacePolicy() = withRoot { root, service ->
        File(root, "one.txt").writeText("new")
        File(root, "pack/a.txt").apply { parentFile?.mkdirs(); writeText("new-a") }
        File(root, "dest").mkdirs()
        File(root, "dest/one.txt").writeText("old")
        File(root, "dest/pack/old.txt").apply { parentFile?.mkdirs(); writeText("old-pack") }

        val conflicts = service.findPasteConflicts(listOf("one.txt", "pack", "pack/a.txt"), "dest")
        assertEquals(listOf("one.txt", "pack"), conflicts)
        assertTrue(service.findPasteConflicts(listOf("one.txt"), "missing").isEmpty())
        assertTrue(service.findPasteConflicts(listOf("missing.txt"), "dest").isEmpty())

        val replaced = service.pastePaths(
            listOf("one.txt", "pack"),
            "dest",
            move = false,
            conflictPolicy = FileConflictPolicy.REPLACE,
        )
        assertTrue(replaced.message, replaced.success)
        assertEquals("2 copied", replaced.message)
        assertEquals("new", File(root, "dest/one.txt").readText())
        assertEquals("new-a", File(root, "dest/pack/a.txt").readText())
        assertFalse(File(root, "dest/pack/old.txt").exists())

        File(root, "one.txt").writeText("moved-new")
        val moved = service.pastePaths(
            listOf("one.txt"),
            "dest",
            move = true,
            conflictPolicy = FileConflictPolicy.REPLACE,
        )
        assertTrue(moved.message, moved.success)
        assertEquals("1 moved", moved.message)
        assertEquals("moved-new", File(root, "dest/one.txt").readText())
        assertFalse(File(root, "one.txt").exists())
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
