package com.example.server.datapack

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import androidx.test.core.app.ApplicationProvider

@RunWith(RobolectricTestRunner::class)
class DatapackInstallerTest {

    private val resolver: android.content.ContentResolver =
        ApplicationProvider.getApplicationContext<Context>().contentResolver

    private fun makeZip(root: File, name: String, vararg entries: Pair<String, ByteArray>): File {
        val zip = File(root, name)
        FileOutputStream(zip).use { out ->
            ZipOutputStream(out).use { z ->
                for ((entryName, bytes) in entries) {
                    z.putNextEntry(ZipEntry(entryName))
                    z.write(bytes)
                    z.closeEntry()
                }
            }
        }
        return zip
    }

    private fun tempDir(name: String): File {
        val dir = File(java.io.File.createTempFile("minehost-installer", name).absolutePath)
        dir.delete()
        dir.mkdirs()
        return dir
    }

    @Test fun installWelcomePackWritesAllEntries() {
        val root = tempDir("welcome")
        val installer = DatapackInstaller(serverRootProvider = { root }, levelNameProvider = { "world" })
        val result = installer.installWelcomePack()
        assertTrue(result.message, result.success)
        val pack = File(root, "world/datapacks/${Datapacks.WELCOME_PACK_FILE_NAME}")
        assertTrue(pack.exists())
        assertTrue(zipContains(pack, "pack.mcmeta"))
        assertTrue(zipContains(pack, "data/minehost/function/welcome.mcfunction"))
    }

    @Test fun installWelcomePackIsIdempotent() {
        val root = tempDir("welcome2")
        val installer = DatapackInstaller(serverRootProvider = { root }, levelNameProvider = { "world" })
        assertTrue(installer.installWelcomePack().success)
        val first = File(root, "world/datapacks/${Datapacks.WELCOME_PACK_FILE_NAME}").length()
        assertTrue(installer.installWelcomePack(replaceExisting = true).success)
        val second = File(root, "world/datapacks/${Datapacks.WELCOME_PACK_FILE_NAME}").length()
        assertEquals(first, second)
    }

    @Test fun listDatapacksAfterInstall() {
        val root = tempDir("list")
        val installer = DatapackInstaller(serverRootProvider = { root }, levelNameProvider = { "world" })
        assertTrue(installer.installWelcomePack().success)
        val names = installer.listDatapacks().map { it.fileName }.toSet()
        assertTrue(names.contains(Datapacks.WELCOME_PACK_FILE_NAME))
    }

    @Test fun setEnabledRenamesToDisabledSuffix() {
        val root = tempDir("toggle")
        val installer = DatapackInstaller(serverRootProvider = { root }, levelNameProvider = { "world" })
        val imported = makeZip(root, "tog.zip", "pack.mcmeta" to "{}".toByteArray())
        assertTrue(installer.importDatapack(resolver, Uri.fromFile(imported)).success)
        assertTrue(installer.setEnabled("tog.zip", false).success)
        val names = installer.listDatapacks().map { it.fileName }.toSet()
        assertTrue(names.contains("tog.zip.disabled"))
        assertFalse(names.contains("tog.zip"))
        assertTrue(installer.setEnabled("tog.zip.disabled", true).success)
        assertTrue(installer.listDatapacks().any { it.fileName == "tog.zip" && it.enabled })
    }

    @Test fun deleteDatapackRemovesFile() {
        val root = tempDir("delete")
        val installer = DatapackInstaller(serverRootProvider = { root }, levelNameProvider = { "world" })
        val imported = makeZip(root, "del.zip", "pack.mcmeta" to "{}".toByteArray())
        assertTrue(installer.importDatapack(resolver, Uri.fromFile(imported)).success)
        assertTrue(installer.deleteDatapack("del.zip").success)
        assertFalse(installer.listDatapacks().any { it.fileName == "del.zip" })
    }

    @Test fun importRequiresPackMcmeta() {
        val root = tempDir("badzip")
        val installer = DatapackInstaller(serverRootProvider = { root }, levelNameProvider = { "world" })
        val bad = makeZip(root, "notdatapack.zip", "readme.txt" to "hi".toByteArray())
        val result = installer.importDatapack(resolver, Uri.fromFile(bad))
        assertFalse(result.success)
    }

    @Test fun importRejectsNonZip() {
        val root = tempDir("notzip")
        val installer = DatapackInstaller(serverRootProvider = { root }, levelNameProvider = { "world" })
        val txt = File(root, "notes.txt")
        txt.writeText("hello")
        val result = installer.importDatapack(resolver, Uri.fromFile(txt))
        assertFalse(result.success)
    }

    @Test fun importRejectsDuplicate() {
        val root = tempDir("dup")
        val installer = DatapackInstaller(serverRootProvider = { root }, levelNameProvider = { "world" })
        val zip = makeZip(root, "dup.zip", "pack.mcmeta" to "{}".toByteArray())
        assertTrue(installer.importDatapack(resolver, Uri.fromFile(zip)).success)
        assertFalse(installer.importDatapack(resolver, Uri.fromFile(zip)).success)
    }

    @Test fun pathTraversalFileNameIsRejected() {
        val root = tempDir("traversal")
        val installer = DatapackInstaller(serverRootProvider = { root }, levelNameProvider = { "world" })
        val result = installer.setEnabled("../../../escape.zip", false)
        assertFalse(result.success)
    }

    private fun zipContains(zip: File, entry: String): Boolean {
        java.util.zip.ZipFile(zip).use { z ->
            return z.getEntry(entry) != null
        }
    }
}
