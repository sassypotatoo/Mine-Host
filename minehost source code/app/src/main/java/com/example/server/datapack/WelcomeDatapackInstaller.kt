package com.example.server.datapack

import android.content.Context
import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/**
 * Ported from Anvil MC's FilesFragment.z() method - handles welcome datapack installation
 * during server creation for MC 1.21.6+
 *
 * Key changes from Anvil:
 * - Uses MineHostWelcome.zip asset (MineHost-specific datapack without dialog system)
 * - Simpler implementation that mimics the datapack flow
 */
class WelcomeDatapackInstaller(private val context: Context) {
    companion object {
        private const val TAG = "WelcomeDatapack"

        /**
         * Checks if server version is >= 1.21.6 (same logic as Anvil's p4.a() version check)
         */
        fun isVersionSupported(version: String?): Boolean {
            if (version == null) return false
            return try {
                val parts = version.split(".")
                if (parts.size < 2) return false
                val major = parts[0].toIntOrNull() ?: return false
                val minor = parts[1].toIntOrNull() ?: return false
                if (major > 1) return true
                if (major == 1 && minor >= 21) {
                    if (major == 1 && minor == 21) {
                        val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
                        return patch >= 6
                    }
                    return true
                }
                return false
            } catch (e: Exception) {
                false
            }
        }

        /**
         * Gets server world path for a server with given serverId
         * Similar to Anvil's F1.V() level-name extraction
         */
        fun getServerWorldPath(filesDir: File, serverId: Int, levelName: String?): File {
            val level = levelName?.takeIf { it.isNotBlank() } ?: "world"
            return File(filesDir, "server_$serverId/$level/datapacks")
        }

        /**
         * Path to the welcome datapack marker file (checks if already installed)
         */
        fun getWelcomeMarkerPath(filesDir: File, serverId: Int): File {
            return File(filesDir, "server_$serverId/anvil_welcome_datapack.txt")
        }
    }

    /**
     * Install welcome datapack for a newly created server
     * Ported from Anvil MC's F1.z() method
     *
     * In Anvil, this:
     * 1. Checks version >= 1.21.6
     * 2. Creates world/datapacks directory from level-name in server.properties
     * 3. Copies AnvilWelcome.zip to world/datapacks/AnvilWelcome.zip
     * 4. Creates marker file anvil_welcome_datapack.txt
     *
     * @param serverId The server ID
     * @param serverVersion The Minecraft version of the server (e.g., "1.21.6")
     * @param levelName The world level name (from server.properties level-name)
     * @return true if welcome datapack was installed successfully
     */
    fun installWelcomeDatapack(serverId: Int, serverVersion: String?, levelName: String? = null): Boolean {
        // Version check - only for MC 1.21.6+
        if (!isVersionSupported(serverVersion)) {
            Log.d(TAG, "Version $serverVersion not supported for welcome datapack")
            return false
        }

        return try {
            val filesDir = context.filesDir
            val serverDir = File(filesDir, "server_$serverId")
            val worldDatapacksDir = getServerWorldPath(filesDir, serverId, levelName)

            // Create world datapacks directory
            if (!worldDatapacksDir.exists()) {
                worldDatapacksDir.mkdirs()
            }

            // Path for WelcomeDatapack.zip (MineHost-specific version)
            val welcomeZipFile = File(worldDatapacksDir.parentFile, "datapacks/WelcomeDatapack.zip")

            // Extract welcome datapack from assets
            // Anvil's approach: reads datapack/AnvilWelcome.zip from assets and writes to server
            context.assets.open("datapack/WelcomeDatapack.zip").use { input ->
                FileOutputStream(welcomeZipFile).use { output ->
                    input.copyTo(output)
                }
            }

            // Also install the datapack into world_datapacks for immediate use
            // This matches Anvil's behavior of having the datapack ready
            val worldDatapacksFile = File(worldDatapacksDir, "WelcomeDatapack.zip")
            context.assets.open("datapack/WelcomeDatapack.zip").use { input ->
                FileOutputStream(worldDatapacksFile).use { output ->
                    input.copyTo(output)
                }
            }

            // Create marker file to track installation (like Anvil's anvil_welcome_datapack.txt)
            val markerFile = getWelcomeMarkerPath(filesDir, serverId)
            markerFile.writeText("installed")

            Log.d(TAG, "Installed welcome datapack for server $serverId (MC $serverVersion)")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to install welcome datapack for server $serverId", e)
            false
        }
    }

    /**
     * Check if welcome datapack is already installed for this server
     */
    fun isWelcomeDatapackInstalled(serverId: Int): Boolean {
        val markerFile = getWelcomeMarkerPath(context.filesDir, serverId)
        return markerFile.exists()
    }

    /**
     * Installs a datapack from a zip file into the world_datapacks directory
     * Ported from Anvil's FilesFragment workflow
     */
    fun installDatapack(zipFile: File, serverId: Int, levelName: String? = null): Boolean {
        if (!zipFile.exists()) {
            Log.w(TAG, "Datapack file not found: ${zipFile.absolutePath}")
            return false
        }

        return try {
            val filesDir = context.filesDir
            val worldDatapacksDir = File(filesDir, "server_$serverId/world/datapacks")

            // Ensure directory exists
            worldDatapacksDir.mkdirs()

            // Extract zip to world_datapacks
            val inputStream = java.io.FileInputStream(zipFile)
            val zipStream = ZipInputStream(inputStream)
            var entry: ZipEntry

            while (zipStream.nextEntry().also { entry = it } != null) {
                if (entry.isDirectory) continue

                val entryFile = File(worldDatapacksDir, entry.name)
                entryFile.parentFile.mkdirs()
                val outputStream = FileOutputStream(entryFile)
                val buffer = ByteArray(8192)
                var bytesRead: Int

                while (entry.read(buffer, 0, buffer.size).also { bytesRead = it } != -1) {
                    outputStream.write(buffer, 0, bytesRead)
                }

                outputStream.close()
                zipStream.closeEntry()
            }

            zipStream.close()
            inputStream.close()

            Log.d(TAG, "Installed datapack from ${zipFile.name} to server $serverId")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to install datapack", e)
            false
        }
    }
}