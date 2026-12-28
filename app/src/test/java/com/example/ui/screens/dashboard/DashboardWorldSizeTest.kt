package com.example.ui.screens.dashboard

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DashboardWorldSizeTest {

    @Test
    fun sumsAllRegularFilesRecursively() {
        val root = Files.createTempDirectory("minehost-world-size").toFile()
        try {
            val worlds = File(root, "worlds").apply { mkdirs() }
            File(worlds, "level.dat").writeBytes(ByteArray(100))
            val region = File(worlds, "region").apply { mkdirs() }
            File(region, "r.0.0.mca").writeBytes(ByteArray(250))
            File(File(worlds, "nested").apply { mkdirs() }, "data.bin").writeBytes(ByteArray(50))

            assertEquals(400L, DashboardWorldSize.directorySizeBytes(worlds))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun missingDirectoryReturnsZero() {
        val root = Files.createTempDirectory("minehost-world-missing").toFile()
        try {
            assertEquals(0L, DashboardWorldSize.directorySizeBytes(File(root, "worlds")))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun removedServerCacheDoesNotMatchDifferentLastOnline() {
        DashboardWorldSize.storeBytes("cache-test-server", 100L, 4096L)
        assertEquals(4096L, DashboardWorldSize.cachedBytes("cache-test-server", 100L))
        assertNull(DashboardWorldSize.cachedBytes("cache-test-server", 200L))
        assertNull(DashboardWorldSize.cachedBytes("cache-test-other", 100L))
    }
}
