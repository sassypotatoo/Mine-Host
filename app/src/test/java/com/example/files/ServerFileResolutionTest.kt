package com.example.files

import com.example.data.LocalServerDataService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ServerFileResolutionTest {

    @Test
    fun resolvesExistingFileInsideRootAndRejectsTraversal() {
        val root = kotlin.io.path.createTempDirectory("minehost-file-root").toFile()
        try {
            val nested = File(root, "config/server.properties").apply {
                parentFile.mkdirs()
                writeText("motd=hello\n")
            }
            val service = LocalServerDataService(rootProvider = { root })

            assertEquals(nested.canonicalFile, service.resolveExistingFile("config/server.properties")?.canonicalFile)
            assertNull(service.resolveExistingFile("../outside.txt"))
            assertNull(service.resolveExistingFile("config/missing.txt"))
            assertNull(service.resolveExistingFile("config"))
        } finally {
            root.deleteRecursively()
        }
    }
}
