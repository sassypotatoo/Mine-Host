package com.example.files

import com.example.data.LocalServerDataService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPOutputStream

class FilePreviewTest {

    private fun withRoot(block: (File) -> Unit) {
        val root = kotlin.io.path.createTempDirectory("minehost-preview-root").toFile()
        try {
            block(root)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun previewsTextContentAndTruncatesBeyondLimit() = withRoot { root ->
        val file = File(root, "server.properties").apply { writeText("motd=hello\n") }
        val service = LocalServerDataService(rootProvider = { root })

        val outcome = service.readPreview("server.properties")
        assertTrue(outcome is FilePreviewOutcome.Success)
        val preview = (outcome as FilePreviewOutcome.Success).preview as FilePreview.Text
        assertEquals("motd=hello\n", preview.content)
        assertFalse(preview.truncated)
        assertEquals(file.length(), preview.size)

        val truncatedOutcome = service.readPreview("server.properties", maxTextBytes = 4)
        val truncatedPreview = (truncatedOutcome as FilePreviewOutcome.Success).preview as FilePreview.Text
        assertEquals("motd", truncatedPreview.content)
        assertTrue(truncatedPreview.truncated)
    }

    @Test
    fun classifiesImagesAndBinaryFiles() = withRoot { root ->
        val image = File(root, "icon.png").apply {
            writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
        }
        File(root, "world.dat").apply {
            writeBytes(byteArrayOf(0x00, 0x41, 0x7F, 0x42))
        }
        val service = LocalServerDataService(rootProvider = { root })

        val imageOutcome = service.readPreview("icon.png") as FilePreviewOutcome.Success
        val imagePreview = imageOutcome.preview as FilePreview.Image
        assertEquals(image.canonicalFile, imagePreview.file.canonicalFile)

        val binaryOutcome = service.readPreview("world.dat") as FilePreviewOutcome.Success
        val binaryPreview = binaryOutcome.preview as FilePreview.Binary
        assertTrue(binaryPreview.hexDump.startsWith("00000000  00 41 7f 42"))
        assertTrue(binaryPreview.hexDump.endsWith(".A.B"))
        assertFalse(binaryPreview.truncated)

        val partialOutcome = service.readPreview("world.dat", maxBinaryBytes = 2) as FilePreviewOutcome.Success
        val partialPreview = partialOutcome.preview as FilePreview.Binary
        assertTrue(partialPreview.hexDump.startsWith("00000000  00 41"))
        assertTrue(partialPreview.hexDump.endsWith(".A"))
        assertTrue(partialPreview.truncated)
    }

    @Test
    fun previewsGzipLogTailAndDropsPartialFirstLine() = withRoot { root ->
        val log = File(root, "latest.log.gz")
        GZIPOutputStream(log.outputStream()).use { output ->
            output.write("first line\nsecond line\n".toByteArray(Charsets.UTF_8))
        }
        val service = LocalServerDataService(rootProvider = { root })

        val outcome = service.readPreview("latest.log.gz") as FilePreviewOutcome.Success
        val preview = outcome.preview as FilePreview.Text
        assertEquals("first line\nsecond line\n", preview.content)
        assertFalse(preview.truncated)
        assertEquals(log.length(), preview.size)

        val truncatedOutcome = service.readPreview("latest.log.gz", maxLogGzipBytes = 16) as FilePreviewOutcome.Success
        val truncatedPreview = truncatedOutcome.preview as FilePreview.Text
        assertTrue(truncatedPreview.truncated)
        assertEquals("second line\n", truncatedPreview.content)
    }

    @Test
    fun rejectsDamagedGzipLogsAsFailure() = withRoot { root ->
        File(root, "broken.log.gz").writeBytes(byteArrayOf(0x1F, 0x8B.toByte(), 0x00, 0x01))
        val service = LocalServerDataService(rootProvider = { root })
        val outcome = service.readPreview("broken.log.gz")
        assertTrue(outcome is FilePreviewOutcome.Failure)
    }

    @Test
    fun rejectsTraversalDirectoriesAndMissingFiles() = withRoot { root ->
        val outside = File(root.parentFile, "minehost-preview-outside.txt").apply { writeText("secret") }
        try {
            File(root, "folder").mkdirs()
            val service = LocalServerDataService(rootProvider = { root })

            val traversal = service.readPreview("../minehost-preview-outside.txt")
            assertTrue(traversal is FilePreviewOutcome.Failure)
            assertEquals("Unsafe file path", (traversal as FilePreviewOutcome.Failure).message)
            assertTrue(service.readPreview("folder") is FilePreviewOutcome.Failure)
            assertTrue(service.readPreview("missing.txt") is FilePreviewOutcome.Failure)
        } finally {
            outside.delete()
        }
    }
}
