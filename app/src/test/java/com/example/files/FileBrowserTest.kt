package com.example.files

import com.example.data.LocalServerDataService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileBrowserTest {

    private fun withRoot(block: (File) -> Unit) {
        val root = kotlin.io.path.createTempDirectory("minehost-file-browser").toFile()
        try {
            block(root)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun sortsDirectoriesFirstThenNamesCaseInsensitively() = withRoot { root ->
        File(root, "b.txt").writeText("1")
        File(root, "A.txt").writeText("1")
        File(root, "zdir").mkdirs()
        File(root, "Adir").mkdirs()

        val names = FileBrowser.sort(root.listFiles().orEmpty().toList(), FileSortMode.NAME).map { it.name }

        assertEquals(listOf("Adir", "zdir", "A.txt", "b.txt"), names)
    }

    @Test
    fun sortsNewestFirstWithinDirectoriesThenFiles() = withRoot { root ->
        val oldDir = File(root, "oldDir").apply { mkdirs() }
        val newDir = File(root, "newDir").apply { mkdirs() }
        oldDir.setLastModified(1_600_000_000_000L)
        newDir.setLastModified(1_800_000_000_000L)
        val oldFile = File(root, "old.txt").apply { writeText("a") }
        val newFile = File(root, "new.txt").apply { writeText("a") }
        oldFile.setLastModified(1_650_000_000_000L)
        newFile.setLastModified(1_850_000_000_000L)

        val names = FileBrowser.sort(root.listFiles().orEmpty().toList(), FileSortMode.DATE).map { it.name }

        assertEquals(listOf("newDir", "oldDir", "new.txt", "old.txt"), names)
    }

    @Test
    fun sortsLargestFirstUsingRecursiveDirectorySize() = withRoot { root ->
        val smallDir = File(root, "smallDir").apply { mkdirs() }
        File(smallDir, "a.txt").writeText("1")
        val bigDir = File(root, "bigDir").apply { mkdirs() }
        File(bigDir, "nested").mkdirs()
        File(bigDir, "nested/b.txt").writeText("12345")
        File(root, "small.txt").writeText("12")
        File(root, "large.txt").writeText("1234567890")

        val names = FileBrowser.sort(root.listFiles().orEmpty().toList(), FileSortMode.SIZE).map { it.name }

        assertEquals(listOf("bigDir", "smallDir", "large.txt", "small.txt"), names)
    }

    @Test
    fun currentFolderSearchOnlyMatchesVisibleEntriesUnlessSubfoldersEnabled() = withRoot { root ->
        File(root, "targetFolder").mkdirs()
        File(root, "current.txt").writeText("x")
        File(root, "notes").mkdirs()
        File(root, "notes/deepTarget.txt").writeText("target")
        File(root, "other.bin").writeText("x")

        val currentEntries = root.listFiles().orEmpty().toList()

        val direct = FileBrowser.browse(root, currentEntries, "TARGET", FileSortMode.NAME, subfolders = false)
        assertEquals(listOf("targetFolder"), direct.map { it.name })

        val recursive = FileBrowser.browse(root, currentEntries, "target", FileSortMode.NAME, subfolders = true)
        assertEquals(
            listOf("targetFolder", "deepTarget.txt"),
            recursive.map { it.name },
        )
        assertTrue(recursive.first().isDirectory)
    }

    @Test
    fun blankQueryNeverRecursivelySearches() = withRoot { root ->
        File(root, "notes").mkdirs()
        File(root, "notes/nested.txt").writeText("x")
        File(root, "top.txt").writeText("x")

        val result = FileBrowser.browse(
            root,
            root.listFiles().orEmpty().toList(),
            query = "   ",
            sort = FileSortMode.NAME,
            subfolders = true,
        )

        assertEquals(setOf("notes", "top.txt"), result.map { it.name }.toSet())
        assertEquals(listOf("notes", "top.txt"), result.map { it.name })
    }

    @Test
    fun directoryItemCountMatchesAnvilFolderRowLabels() = withRoot { root ->
        val empty = File(root, "empty").apply { mkdirs() }
        val one = File(root, "one").apply { mkdirs() }
        File(one, "a.txt").writeText("x")
        val many = File(root, "many").apply { mkdirs() }
        File(many, "a.txt").writeText("x")
        File(many, "b.txt").writeText("x")
        val file = File(root, "top.txt").apply { writeText("x") }

        assertEquals(0, FileBrowser.itemCount(empty))
        assertEquals(1, FileBrowser.itemCount(one))
        assertEquals(2, FileBrowser.itemCount(many))
        assertEquals(0, FileBrowser.itemCount(file))
        assertEquals("0 items", FileBrowser.itemCountLabel(0))
        assertEquals("1 item", FileBrowser.itemCountLabel(1))
        assertEquals("2 items", FileBrowser.itemCountLabel(2))
    }

    @Test
    fun serviceBrowseUsesRealFilesystemAndReturnsRelativePaths() = withRoot { root ->
        File(root, "dir").mkdirs()
        File(root, "dir/inner.txt").writeText("x")
        File(root, "file.txt").writeText("x")
        val service = LocalServerDataService(rootProvider = { root })

        val results = service.browse(
            relativePath = "",
            query = "inner",
            sort = FileSortMode.NAME,
            subfolders = true,
        )

        assertEquals(1, results.size)
        assertEquals("inner.txt", results.single().name)
        assertEquals("dir/inner.txt", service.relativePathOf(results.single()))
        assertNull(service.relativePathOf(File(root.parentFile, "outside.txt")))
    }
}
