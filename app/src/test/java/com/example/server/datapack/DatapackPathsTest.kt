package com.example.server.datapack

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DatapackPathsTest {

    private fun tempRoot(name: String): File {
        val dir = File(java.io.File.createTempFile("minehost", name).absolutePath)
        dir.delete()
        dir.mkdirs()
        return dir
    }

    @Test fun resolveWorldDirectoryPrefersRootWorldFolder() {
        val root = tempRoot("root-world")
        File(root, "world").mkdirs()
        File(File(root, "worlds"), "world").mkdirs()
        assertEquals(File(root, "world").absoluteFile, DatapackPaths.resolveWorldDirectory(root, "world")!!.absoluteFile)
    }

    @Test fun resolveWorldDirectoryFallsBackToWorldsFolder() {
        val root = tempRoot("worlds-only")
        File(File(root, "worlds"), "level2").mkdirs()
        val result = DatapackPaths.resolveWorldDirectory(root, "level2")
        assertNotNull(result)
        assertEquals(File(File(root, "worlds"), "level2").absoluteFile, result!!.absoluteFile)
    }

    @Test fun resolveWorldDirectoryNullWhenNeitherExists() {
        val root = tempRoot("none")
        assertNull(DatapackPaths.resolveWorldDirectory(root, "nope"))
    }

    @Test fun resolveDatapacksDirectoryPointsIntoWorld() {
        val root = tempRoot("datapacks-dir")
        File(root, "world").mkdirs()
        val result = DatapackPaths.resolveDatapacksDirectory(root, "world")
        assertEquals(File(File(root, "world"), "datapacks").absoluteFile, result.absoluteFile)
    }

    @Test fun normaliseLevelNameStripsTraversalIndirectly() {
        // A traversal-ish level name must never escape the root.
        val root = tempRoot("traversal")
        val result = DatapackPaths.resolveDatapacksDirectory(root, "../escape")
        assertTrue(DatapackPaths.isInsideServerRoot(root, result))
    }

    @Test fun isInsideServerRootAcceptsChildrenAndRejectsSiblings() {
        val root = tempRoot("inside")
        val child = File(root, "datapacks/pack.zip")
        assertTrue(DatapackPaths.isInsideServerRoot(root, child))
        val sibling = File(root.parentFile, "sibling")
        assertFalse(DatapackPaths.isInsideServerRoot(root, sibling))
    }
}
