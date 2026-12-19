package com.example.server.datapack

import android.content.Context
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * Datapack installer for browsing and installing .zip datapacks
 * Ported from Anvil MC's FilesFragment datapack installation workflow
 */
class DatapackInstaller(private val context: Context) {

    private val worldDatapacksDir: File
        get() = File(context.filesDir.parentFile, "world_datapacks")

    init {
        worldDatapacksDir.mkdirs()
    }

    /**
     * Install a datapack zip file into the world_datapacks directory
     * Matches Anvil's FilesFragment workflow for datapack installation
     */
    fun installDatapack(zipFile: File): Boolean {
        if (!zipFile.exists()) {
            return false
        }

        return try {
            val inputStream = FileInputStream(zipFile)
            val zipStream = ZipInputStream(inputStream)
            var entry: ZipEntry?

            while (zipStream.nextEntry().also { entry = it } != null) {
                if (entry!!.isDirectory) continue

                val entryFile = File(worldDatapacksDir, entry!!.name)
                entryFile.parentFile.mkdirs()
                val outputStream = FileOutputStream(entryFile)
                val buffer = ByteArray(8192)
                var bytesRead: Int

                while (entry!!.read(buffer, 0, buffer.size).also { bytesRead = it } != -1) {
                    if (bytesRead == -1) break
                    outputStream.write(buffer, 0, bytesRead)
                }

                outputStream.close()
                zipStream.closeEntry()
            }

            zipStream.close()
            inputStream.close()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    /**
     * Get files from world_datapacks directory (similar to Anvil's file listing)
     */
    fun getInstalledDatapacks(): List<File> {
        val datapacks = mutableListOf<File>()
        if (worldDatapacksDir.exists()) {
            worldDatapacksDir.listFiles()?.forEach { file ->
                if (file.isFile && (file.extension.equals("zip", ignoreCase = true) ||
                    file.extension.equals("mcworld", ignoreCase = true))) {
                    datapacks.add(file)
                }
            }
        }
        return datapacks
    }
}