package com.example.files

import com.example.server.FileInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FilePresentationTest {
    private fun file(
        name: String,
        directory: Boolean = false,
        relativePath: String = name,
        childCount: Int = 0,
        size: Long = 0L,
    ) = FileInfo(
        name = name,
        size = size,
        isDirectory = directory,
        lastModified = 0L,
        relativePath = relativePath,
        childCount = childCount,
    )

    @Test
    fun typeLabelsMatchRecoveredCategories() {
        assertEquals("Archive", FilePresentation.fileTypeLabel("world.mcworld"))
        assertEquals("Archive", FilePresentation.fileTypeLabel("backup.zip"))
        assertEquals("Archive", FilePresentation.fileTypeLabel("old.tar.gz"))
        assertEquals("Log", FilePresentation.fileTypeLabel("latest.log.gz"))
        assertEquals("Image", FilePresentation.fileTypeLabel("icon.png"))
        assertEquals("Image", FilePresentation.fileTypeLabel("photo.JPEG"))
        assertEquals("Config", FilePresentation.fileTypeLabel("server.properties"))
        assertEquals("Config", FilePresentation.fileTypeLabel("paper.yml"))
        assertEquals("Text", FilePresentation.fileTypeLabel("motd.txt"))
        assertEquals("Text", FilePresentation.fileTypeLabel("functions.mcfunction"))
        assertEquals("Log", FilePresentation.fileTypeLabel("latest.log"))
        assertEquals("Executable", FilePresentation.fileTypeLabel("server.jar"))
        assertEquals("Library", FilePresentation.fileTypeLabel("libfoo.so"))
        assertEquals("JSON", FilePresentation.fileTypeLabel("ops.json"))
        assertEquals("JSON", FilePresentation.fileTypeLabel("pack.mcmeta"))
        assertEquals("File", FilePresentation.fileTypeLabel("data.dat"))
        assertEquals("File", FilePresentation.fileTypeLabel("README"))
    }

    @Test
    fun visualKindMatchesRecoveredIconMapping() {
        assertEquals(FileVisualKind.FOLDER, FilePresentation.visualKind(file("plugins", directory = true)))
        assertEquals(FileVisualKind.ARCHIVE, FilePresentation.visualKind(file("world.zip")))
        assertEquals(FileVisualKind.ARCHIVE, FilePresentation.visualKind(file("world.mcworld")))
        assertEquals(FileVisualKind.IMAGE, FilePresentation.visualKind(file("icon.png")))
        assertEquals(FileVisualKind.CONFIG, FilePresentation.visualKind(file("server.properties")))
        assertEquals(FileVisualKind.CONFIG, FilePresentation.visualKind(file("ops.json")))
        assertEquals(FileVisualKind.LIBRARY, FilePresentation.visualKind(file("server.jar", relativePath = "plugins/server.jar")))
        assertEquals(FileVisualKind.LIBRARY, FilePresentation.visualKind(file("libfoo.so")))
        assertEquals(FileVisualKind.LIBRARY, FilePresentation.visualKind(file("session.lock")))
        assertEquals(FileVisualKind.DEFAULT, FilePresentation.visualKind(file("latest.log.gz")))
        assertEquals(FileVisualKind.DEFAULT, FilePresentation.visualKind(file("notes.txt")))
        assertEquals(
            FileVisualKind.SELECTED,
            FilePresentation.visualKind(file("icon.png"), selected = true),
        )
    }

    @Test
    fun serverJarHeuristicOnlyAppliesToRootLevelJars() {
        assertTrue(FilePresentation.isServerJar(file("server.jar", relativePath = "server.jar")))
        assertFalse(FilePresentation.isServerJar(file("server.jar", relativePath = "plugins/server.jar")))
        assertFalse(FilePresentation.isServerJar(file("server.jar", directory = true)))
        assertFalse(FilePresentation.isServerJar(file("server.txt")))
        assertEquals(
            FileVisualKind.SERVER_JAR,
            FilePresentation.visualKind(file("paper.jar", relativePath = "paper.jar")),
        )
    }

    @Test
    fun previewCapabilitiesAndArchives() {
        assertTrue(FilePresentation.isEditableTextFile("server.properties"))
        assertTrue(FilePresentation.isEditableTextFile("paper.yml"))
        assertTrue(FilePresentation.isEditableTextFile("motd.txt"))
        assertTrue(FilePresentation.isEditableTextFile("pack.mcmeta"))
        assertFalse(FilePresentation.isEditableTextFile("latest.log"))
        assertTrue(FilePresentation.isReadOnlyTextFile("latest.log"))
        assertFalse(FilePresentation.isEditableTextFile("latest.log.gz"))
        assertTrue(FilePresentation.isReadOnlyTextFile("latest.log.gz"))
        assertFalse(FilePresentation.isEditableTextFile("world.dat"))
        assertTrue(FilePresentation.isExtractableArchive("world.zip"))
        assertTrue(FilePresentation.isExtractableArchive("world.mcworld"))
        assertFalse(FilePresentation.isExtractableArchive("latest.log.gz"))
        assertFalse(FilePresentation.isExtractableArchive("world.rar"))
        assertTrue(FilePresentation.isLogGzip("logs/latest.log.gz"))
        assertFalse(FilePresentation.isLogGzip("archive.gz"))
        assertTrue(FilePresentation.isImageName("icon.webp"))
        assertFalse(FilePresentation.isImageName("archive.zip"))
        assertTrue(FilePresentation.isPreviewableFile("server.properties"))
        assertTrue(FilePresentation.isPreviewableFile("latest.log.gz"))
        assertTrue(FilePresentation.isPreviewableFile("icon.png"))
        assertFalse(FilePresentation.isPreviewableFile("world.mcworld"))
    }

    @Test
    fun countsPrefixAndSubtitleUseRecoveredSeparator() {
        assertEquals("1 item", FilePresentation.itemCountLabel(1))
        assertEquals("0 items", FilePresentation.itemCountLabel(0))
        assertEquals("12 items", FilePresentation.itemCountLabel(12))
        assertEquals("1 file", FilePresentation.fileCountLabel(1))
        assertEquals("0 files", FilePresentation.fileCountLabel(0))
        assertEquals("12 files", FilePresentation.fileCountLabel(12))
        assertEquals(FileMeasure(4096L, 3), FileMeasure(4096L, 3))

        assertEquals("sub/deep/", FilePresentation.searchLocationPrefix("sub/deep/file.txt", ""))
        assertEquals("sub/", FilePresentation.searchLocationPrefix("sub/file.txt", ""))
        assertEquals("", FilePresentation.searchLocationPrefix("root.txt", ""))
        assertEquals("", FilePresentation.searchLocationPrefix("base/root.txt", "base"))
        assertEquals("nested/", FilePresentation.searchLocationPrefix("base/nested/root.txt", "base"))
        assertEquals("", FilePresentation.searchLocationPrefix("base/root.txt", "base"))

        val folder = file("plugins", directory = true, relativePath = "plugins", childCount = 3)
        assertEquals(
            "3 items • 2 hours ago",
            FilePresentation.subtitle(folder, "0 B", "2 hours ago", queryActive = false, currentPath = ""),
        )
        val sizedFolder = file("world", directory = true, relativePath = "world", childCount = 2, size = 8192)
        assertEquals(
            "2 items • 8.0 KB",
            FilePresentation.subtitle(sizedFolder, "8.0 KB", "2 hours ago", queryActive = false, currentPath = ""),
        )
        val nested = file("world.zip", relativePath = "backups/world.zip", size = 4096)
        assertEquals(
            "backups/ • 4.0 KB • Archive",
            FilePresentation.subtitle(nested, "4.0 KB", "yesterday", queryActive = true, currentPath = ""),
        )
        assertEquals(
            "4.0 KB • Archive",
            FilePresentation.subtitle(
                file("world.zip", relativePath = "base/world.zip", size = 4096),
                "4.0 KB",
                "yesterday",
                queryActive = true,
                currentPath = "base",
            ),
        )
    }
}
