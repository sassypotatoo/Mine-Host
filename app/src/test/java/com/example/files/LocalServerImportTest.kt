package com.example.files

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.LocalServerDataService
import com.example.files.FileConflictPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class LocalServerImportTest {

    private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver

    private fun withDirs(block: (File, File) -> Unit) {
        val root = kotlin.io.path.createTempDirectory("minehost-import-root").toFile()
        val source = kotlin.io.path.createTempDirectory("minehost-import-source").toFile()
        try {
            block(root, source)
        } finally {
            root.deleteRecursively()
            source.deleteRecursively()
        }
    }

    @Test
    fun importsMultipleFilesIntoSelectedFolder() = withDirs { root, source ->
        File(root, "plugins").mkdirs()
        val a = File(source, "a.txt").apply { writeText("alpha") }
        val b = File(source, "b.txt").apply { writeText("beta") }
        val service = LocalServerDataService(rootProvider = { root })

        val result = service.importDocuments(
            resolver,
            listOf(Uri.fromFile(a), Uri.fromFile(b)),
            "plugins",
        )

        assertTrue(result.message, result.success)
        assertEquals("2 added to /server/plugins", result.message)
        assertEquals("alpha", File(root, "plugins/a.txt").readText())
        assertEquals("beta", File(root, "plugins/b.txt").readText())
    }

    @Test
    fun skipsNameConflictsAndDuplicatesWithoutOverwriting() = withDirs { root, source ->
        File(root, "existing.txt").writeText("keep me")
        val conflict = File(source, "existing.txt").apply { writeText("replace me") }
        val fresh = File(source, "fresh.txt").apply { writeText("new") }
        val service = LocalServerDataService(rootProvider = { root })

        val result = service.importDocuments(
            resolver,
            listOf(Uri.fromFile(conflict), Uri.fromFile(fresh), Uri.fromFile(fresh)),
            "",
        )

        assertTrue(result.message, result.success)
        assertEquals("1 added to /server, 2 skipped", result.message)
        assertEquals("keep me", File(root, "existing.txt").readText())
        assertEquals("new", File(root, "fresh.txt").readText())
    }

    @Test
    fun allConflictsFailWithoutWriting() = withDirs { root, source ->
        File(root, "same.txt").writeText("original")
        val same = File(source, "same.txt").apply { writeText("incoming") }
        val service = LocalServerDataService(rootProvider = { root })

        val result = service.importDocuments(resolver, listOf(Uri.fromFile(same)), "")

        assertFalse(result.success)
        assertTrue(result.message.contains("No files added"))
        assertTrue(result.message.contains("1 skipped"))
        assertEquals("original", File(root, "same.txt").readText())
    }

    @Test
    fun conflictPreflightAndReplaceImportPolicy() = withDirs { root, source ->
        File(root, "existing.txt").writeText("old")
        val existing = File(source, "existing.txt").apply { writeText("new") }
        val fresh = File(source, "fresh.txt").apply { writeText("fresh") }
        val service = LocalServerDataService(rootProvider = { root })

        assertEquals(
            listOf("existing.txt"),
            service.findImportConflicts(resolver, listOf(Uri.fromFile(existing), Uri.fromFile(fresh)), "")
        )

        val replaced = service.importDocuments(
            resolver,
            listOf(Uri.fromFile(existing), Uri.fromFile(fresh)),
            "",
            FileConflictPolicy.REPLACE,
        )
        assertTrue(replaced.message, replaced.success)
        assertEquals("2 added to /server", replaced.message)
        assertEquals("new", File(root, "existing.txt").readText())
        assertEquals("fresh", File(root, "fresh.txt").readText())

        val skipped = service.importDocuments(
            resolver,
            listOf(Uri.fromFile(existing)),
            "",
            FileConflictPolicy.SKIP,
        )
        assertFalse(skipped.success)
        assertTrue(skipped.message.contains("1 skipped"))
        assertEquals("new", File(root, "existing.txt").readText())
    }

    @Test
    fun rejectsEmptyUnsafeAndNonFolderDestinations() = withDirs { root, source ->
        File(root, "note.txt").writeText("x")
        val incoming = File(source, "in.txt").apply { writeText("data") }
        val service = LocalServerDataService(rootProvider = { root })

        assertFalse(service.importDocuments(resolver, emptyList(), "").success)
        assertFalse(service.importDocuments(resolver, listOf(Uri.fromFile(incoming)), "../escape").success)
        assertFalse(service.importDocuments(resolver, listOf(Uri.fromFile(incoming)), "note.txt").success)
        assertFalse(File(root, "in.txt").exists())
    }
}
