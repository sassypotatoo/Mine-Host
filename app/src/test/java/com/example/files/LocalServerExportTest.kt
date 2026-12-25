package com.example.files

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.LocalServerDataService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
class LocalServerExportTest {

    private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver

    private fun withTempDir(block: (File) -> Unit) {
        val dir = kotlin.io.path.createTempDirectory("minehost-export-service").toFile()
        try {
            block(dir)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun exportsSingleFileDirectlyToChosenDocument() = withTempDir { root ->
        val destination = File(root.parentFile, "${root.name}-config.txt")
        try {
            File(root, "config.txt").writeText("hello export")
            val service = LocalServerDataService(rootProvider = { root })

            val result = service.exportDocument(
                resolver = resolver,
                destinationUri = Uri.fromFile(destination),
                relativePaths = listOf("config.txt"),
            )

            assertTrue(result.message, result.success)
            assertEquals("hello export", destination.readText())
            assertTrue(result.message.startsWith("Exported "))
        } finally {
            destination.delete()
        }
    }

    @Test
    fun exportsFolderAsZipWithNestedEntries() = withTempDir { root ->
        val destination = File(root.parentFile, "${root.name}-world.zip")
        try {
            File(root, "world/region").mkdirs()
            File(root, "world/level.dat").writeText("level")
            File(root, "world/region/r.0.0.mca").writeText("region")
            val service = LocalServerDataService(rootProvider = { root })

            val result = service.exportDocument(
                resolver = resolver,
                destinationUri = Uri.fromFile(destination),
                relativePaths = listOf("world"),
            )

            assertTrue(result.message, result.success)
            ZipFile(destination).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toSet()
                assertTrue(names.contains("world/level.dat"))
                assertTrue(names.contains("world/region/r.0.0.mca"))
            }
        } finally {
            destination.delete()
        }
    }

    @Test
    fun rejectsTraversalRootAndMissingSources() = withTempDir { root ->
        val destination = File(root.parentFile, "${root.name}-invalid.zip")
        try {
            val service = LocalServerDataService(rootProvider = { root })
            assertFalse(
                service.exportDocument(resolver, Uri.fromFile(destination), listOf("../escape")).success
            )
            assertFalse(
                service.exportDocument(resolver, Uri.fromFile(destination), listOf("")).success
            )
            assertFalse(
                service.exportDocument(resolver, Uri.fromFile(destination), listOf("missing")).success
            )
            assertFalse(
                service.exportDocument(resolver, Uri.fromFile(destination), emptyList()).success
            )
        } finally {
            destination.delete()
        }
    }

    @Test
    fun reportsWriteFailure() = withTempDir { root ->
        File(root, "data.txt").writeText("x")
        val missing = File(root.parentFile, "${root.name}-missing/out.bin")
        val service = LocalServerDataService(rootProvider = { root })

        val result = service.exportDocument(
            resolver = resolver,
            destinationUri = Uri.fromFile(missing),
            relativePaths = listOf("data.txt"),
        )

        assertFalse(result.success)
        assertTrue(result.message.isNotBlank())
    }
}
