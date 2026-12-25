package com.example.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileTrashStoreTest {

    private fun withSetup(block: (File, File, FileTrashStore, (Long) -> Unit) -> Unit) {
        val temp = kotlin.io.path.createTempDirectory("minehost-trash-store").toFile()
        val serverRoot = File(temp, "server").apply { mkdirs() }
        val trashRoot = File(temp, "trash")
        var clock = 1_700_000_000_000L
        val store = FileTrashStore(trashRoot = trashRoot, nowProvider = { clock })
        try {
            block(serverRoot, trashRoot, store) { delta -> clock += delta }
        } finally {
            temp.deleteRecursively()
        }
    }

    @Test
    fun movesFilesAndFoldersToTimestampedSlotsAndRestoresThem() = withSetup { serverRoot, trashRoot, store, _ ->
        val file = File(serverRoot, "notes.txt").apply { writeText("hello") }
        val folder = File(serverRoot, "world").apply { mkdirs() }
        File(folder, "level.dat").writeText("level")

        val result = store.moveToTrash(listOf(file, folder))

        assertEquals(2, result.deletedCount)
        assertTrue(result.token != null)
        assertFalse(file.exists())
        assertFalse(folder.exists())
        val batchDir = File(trashRoot, "1700000000000")
        assertTrue(File(batchDir, "0/notes.txt").isFile)
        assertTrue(File(batchDir, "1/world/level.dat").isFile)

        assertEquals(2, store.restore(result.token))

        assertEquals("hello", file.readText())
        assertEquals("level", File(folder, "level.dat").readText())
        assertFalse(batchDir.exists())
    }

    @Test
    fun restoresWithAnvilCollisionSuffixesAndKeepsNewEntries() = withSetup { serverRoot, _, store, _ ->
        val file = File(serverRoot, "a.txt").apply { writeText("old") }
        val folder = File(serverRoot, "folder").apply { mkdirs() }
        File(folder, "old.dat").writeText("old")

        val result = store.moveToTrash(listOf(file, folder))
        File(serverRoot, "a.txt").writeText("new")
        File(serverRoot, "folder").mkdirs()

        assertEquals(2, store.restore(result.token))

        assertEquals("new", File(serverRoot, "a.txt").readText())
        assertEquals("old", File(serverRoot, "a (1).txt").readText())
        assertTrue(File(serverRoot, "folder").isDirectory)
        assertEquals("old", File(serverRoot, "folder (1)/old.dat").readText())
    }

    @Test
    fun uniqueNameStripsExistingSuffixBeforeBumping() {
        val dir = kotlin.io.path.createTempDirectory("minehost-unique-name").toFile()
        try {
            File(dir, "a.txt").writeText("x")
            File(dir, "a (1).txt").writeText("x")
            File(dir, "folder").mkdirs()
            assertEquals("a (2).txt", FileTrashStore.uniqueName(dir, "a.txt", isDirectory = false))
            assertEquals("folder (1)", FileTrashStore.uniqueName(dir, "folder", isDirectory = true))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun onlyLatestBatchIsUndoable() = withSetup { serverRoot, trashRoot, store, _ ->
        val first = File(serverRoot, "first.txt").apply { writeText("one") }
        val second = File(serverRoot, "second.txt").apply { writeText("two") }

        val firstBatch = store.moveToTrash(listOf(first))
        val secondBatch = store.moveToTrash(listOf(second))

        assertTrue(firstBatch.token != null)
        assertTrue(secondBatch.token != null)
        assertEquals(0, store.restore(firstBatch.token))
        assertFalse(first.exists())
        assertFalse(second.exists())
        assertTrue(trashRoot.listFiles().orEmpty().all { it.name == "1700000000000" })

        assertEquals(1, store.restore(secondBatch.token))
        assertEquals("two", second.readText())
        assertFalse(first.exists())
    }

    @Test
    fun expiresAfterUndoWindowAndRemovesTrash() = withSetup { serverRoot, trashRoot, store, advance ->
        val file = File(serverRoot, "ephemeral.txt").apply { writeText("x") }
        val result = store.moveToTrash(listOf(file))
        val token = result.token!!
        val batchDir = trashRoot.listFiles()!!.single()

        advance(FileTrashStore.UNDO_WINDOW_MS - 1)
        assertFalse(store.expire(token))
        assertEquals(1, store.restore(token, 1_700_000_000_000L + FileTrashStore.UNDO_WINDOW_MS - 1))
        assertTrue(file.exists())

        val next = File(serverRoot, "again.txt").apply { writeText("y") }
        val nextResult = store.moveToTrash(listOf(next))
        val nextBatchDir = trashRoot.listFiles()!!.single()
        advance(FileTrashStore.UNDO_WINDOW_MS)
        assertTrue(store.expire(nextResult.token!!))
        assertEquals(0, store.restore(nextResult.token))
        assertFalse(next.exists())
        assertFalse(nextBatchDir.exists())
        assertFalse(batchDir.exists())
    }

    @Test
    fun discardRequiresMatchingToken() = withSetup { serverRoot, _, store, _ ->
        val file = File(serverRoot, "kept.txt").apply { writeText("x") }
        val result = store.moveToTrash(listOf(file))
        assertFalse(store.discard((result.token ?: 0L) + 1))
        assertTrue(store.discard(result.token))
        assertEquals(0, store.restore(result.token))
        assertFalse(file.exists())
    }
}
