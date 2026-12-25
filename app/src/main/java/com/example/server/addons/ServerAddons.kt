package com.example.server.addons

import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/**
 * Anvil parity for the optional Live world map (F27) and Player skins (F28) addons.
 *
 * Recovered from Anvil:
 *  - `Y1/J5.a/b` (map resolution and map viewer URL)
 *  - `Y1/H5.b/c/e` and `Y1/G5` (SkinsRestorer / Skin Restorer resolution and jar scan)
 *  - `u6/f.h` (Modrinth version resolution)
 *  - `com/armmc/app/ui/servers/CreateServerFragment.a1` (install skip when the file already exists)
 *  - the create/setup fragments' delete-on-disable flow (remove jars from `plugins` and `mods`)
 *
 * Network calls are isolated behind [ModrinthTransport] and [AddonDownloader] so the
 * behavior can be unit-tested without a real network.
 */

enum class AddonPlatform(
    val engineId: String,
    val modrinthLoaders: List<String>,
    val targetFolder: String,
    /** Anvil `Y1/e1.c`: Geyser/Floodgate resolve with `spigot` on plugin servers and `fabric` on Fabric. */
    val geyserLoaders: List<String>,
) {
    /** Anvil `y1/E.PAPER`: loaders `paper`, `spigot`, `bukkit`; plugins folder. */
    PAPER("java_paper", listOf("paper", "spigot", "bukkit"), "plugins", listOf("spigot")),

    /** Anvil `y1/E.FABRIC`: loader `fabric`; mods folder. */
    FABRIC("java_fabric", listOf("fabric"), "mods", listOf("fabric")),
}

data class SkinsRestorerAddon(
    val projectId: String,
    val displayName: String,
    val command: String,
    val platform: AddonPlatform,
)

object ServerAddonSupport {
    const val MAP_UNSUPPORTED_MESSAGE = "Not available for this loader or version"
    const val GEYSER_UNSUPPORTED_MESSAGE = "Bedrock crossplay is not available for this server type"

    private val mapPlatforms = setOf(AddonPlatform.PAPER, AddonPlatform.FABRIC)

    fun platformForEngine(engineId: String?): AddonPlatform? =
        AddonPlatform.entries.firstOrNull { it.engineId == engineId }

    /** Anvil `Y1/J5.a` set includes Paper and Fabric among the loaders available in MineHost. */
    fun mapPlatform(engineId: String?): AddonPlatform? =
        platformForEngine(engineId)?.takeIf { it in mapPlatforms }

    /**
     * Anvil `Y1/e1.c`: Geyser supports plugin-family servers and Fabric. MineHost's
     * available Java engines map to Paper (plugins) and Fabric (mods); Vanilla has no
     * supported loader and is rejected.
     */
    fun geyserPlatform(engineId: String?): AddonPlatform? = platformForEngine(engineId)

    /** Anvil `Y1/H5.e` + `Y1/G5`: Bukkit-family servers use SkinsRestorer, Fabric uses Skin Restorer. */
    fun skinsAddon(engineId: String?): SkinsRestorerAddon? = when (platformForEngine(engineId)) {
        AddonPlatform.PAPER -> SkinsRestorerAddon("skinsrestorer", "SkinsRestorer", "/skin", AddonPlatform.PAPER)
        AddonPlatform.FABRIC -> SkinsRestorerAddon("skinrestorer", "Skin Restorer", "/skin set mojang", AddonPlatform.FABRIC)
        null -> null
    }
}

/** Anvil `Y1/J5.b`: builds the squaremap URL shown by the in-app viewer. */
object MapViewerAddress {
    const val PORT = 8080
    private const val BASE_QUERY = "?show_sidebar=false&show_link_button=false&show_controls=false"

    fun build(localIpv4: String?, hideCoordinates: Boolean): String? {
        if (localIpv4.isNullOrBlank() || localIpv4 == "0.0.0.0") return null
        val base = "http://$localIpv4:$PORT$BASE_QUERY"
        return if (hideCoordinates) "$base&show_coordinates=false" else base
    }
}

/** Files touched by the map and skins addons (Anvil scans both `plugins` and `mods`). */
object AddonFileSupport {
    private val scannedFolders = listOf("plugins", "mods")
    private val skinsIds = listOf("skinsrestorer", "skinrestorer")
    private val geyserStackIds = listOf("geyser", "floodgate", "viaversion")

    fun jars(serverRoot: File): List<File> =
        scannedFolders
            .map { File(serverRoot, it) }
            .filter { it.isDirectory }
            .flatMap { dir -> dir.listFiles().orEmpty().filter { it.isFile && it.name.lowercase().endsWith(".jar") } }

    fun mapJars(serverRoot: File): List<File> =
        jars(serverRoot).filter { it.name.lowercase().contains("squaremap") }

    fun skinsRestorerJars(serverRoot: File): List<File> =
        jars(serverRoot).filter { file ->
            val lower = file.name.lowercase()
            skinsIds.any { lower.contains(it) }
        }

    fun geyserStackJars(serverRoot: File): List<File> =
        jars(serverRoot).filter { file ->
            val lower = file.name.lowercase()
            geyserStackIds.any { lower.contains(it) }
        }

    fun removeMapJars(serverRoot: File): Int = delete(mapJars(serverRoot))

    fun removeSkinsRestorerJars(serverRoot: File): Int = delete(skinsRestorerJars(serverRoot))

    fun removeGeyserStackJars(serverRoot: File): Int = delete(geyserStackJars(serverRoot))

    fun isMapInstalled(serverRoot: File): Boolean = mapJars(serverRoot).isNotEmpty()

    fun isSkinsRestorerInstalled(serverRoot: File): Boolean = skinsRestorerJars(serverRoot).isNotEmpty()

    fun isGeyserInstalled(serverRoot: File): Boolean =
        geyserStackJars(serverRoot).any { it.name.contains("geyser", ignoreCase = true) }

    private fun delete(files: List<File>): Int =
        files.count { file -> runCatching { file.delete() }.getOrDefault(false) }
}

data class ModrinthFile(
    val fileName: String,
    val url: String,
    val sha512: String?,
)

interface ModrinthTransport {
    /** Returns the response body for a GET request, or null on any failure/non-2xx status. */
    fun get(url: String): String?
}

class OkHttpModrinthTransport(
    private val client: OkHttpClient = defaultModrinthClient(),
) : ModrinthTransport {
    override fun get(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", MODRINTH_USER_AGENT)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            response.body?.string()
        }
    }.getOrNull()
}

/** Anvil `u6/f.h`: resolve the first Modrinth version's primary `.jar` file. */
class ModrinthAddonResolver(
    private val transport: ModrinthTransport,
) {
    fun resolveFile(projectId: String, mcVersion: String?, loaders: List<String>): ModrinthFile? {
        if (projectId.isBlank() || loaders.isEmpty()) return null
        if (mcVersion != null && mcVersion.isBlank()) return null
        val body = transport.get(versionListUrl(projectId, mcVersion, loaders)) ?: return null
        return parseFirstVersionFile(body)
    }

    /** Anvil `u6/f.l`: latest loader-filtered Geyser version's supported game versions. */
    fun supportedGameVersions(projectId: String, loaders: List<String>): List<String>? {
        if (projectId.isBlank() || loaders.isEmpty()) return null
        val body = transport.get(latestVersionUrl(projectId, loaders)) ?: return null
        return parseFirstVersionGameVersions(body)
    }

    internal fun versionListUrl(projectId: String, mcVersion: String?, loaders: List<String>): String {
        val loadersJson = loaders.joinToString(separator = ",", prefix = "[", postfix = "]") { "\"$it\"" }
        val encodedLoaders = URLEncoder.encode(loadersJson, "UTF-8")
        val gameVersions = if (mcVersion == null) {
            ""
        } else {
            val encodedGameVersions = URLEncoder.encode("[\"$mcVersion\"]", "UTF-8")
            "game_versions=$encodedGameVersions&"
        }
        return "https://api.modrinth.com/v2/project/$projectId/version" +
            "?${gameVersions}loaders=$encodedLoaders"
    }

    internal fun latestVersionUrl(projectId: String, loaders: List<String>): String {
        val loadersJson = loaders.joinToString(separator = ",", prefix = "[", postfix = "]") { "\"$it\"" }
        val encodedLoaders = URLEncoder.encode(loadersJson, "UTF-8")
        return "https://api.modrinth.com/v2/project/$projectId/version" +
            "?loaders=$encodedLoaders&limit=1"
    }

    internal fun parseFirstVersionGameVersions(body: String): List<String>? {
        return try {
            val versions = JSONArray(body)
            if (versions.length() == 0) return null
            val array = versions.getJSONObject(0).optJSONArray("game_versions") ?: return null
            val result = ArrayList<String>()
            for (index in 0 until array.length()) {
                val value = array.optString(index)
                if (value.isNotBlank()) result.add(value)
            }
            result
        } catch (_: Exception) {
            null
        }
    }

    internal fun parseFirstVersionFile(body: String): ModrinthFile? = runCatching {
        val versions = JSONArray(body)
        if (versions.length() == 0) return@runCatching null
        val files = versions.getJSONObject(0).optJSONArray("files") ?: return@runCatching null
        var primary: JSONObject? = null
        var fallback: JSONObject? = null
        for (index in 0 until files.length()) {
            val file = files.optJSONObject(index) ?: continue
            val name = file.optString("filename")
            if (!name.endsWith(".jar", ignoreCase = true)) continue
            if (fallback == null) fallback = file
            if (primary == null && file.optBoolean("primary", false)) primary = file
        }
        val chosen = primary ?: fallback ?: return@runCatching null
        val fileName = chosen.optString("filename").takeIf(String::isNotBlank) ?: return@runCatching null
        val url = chosen.optString("url").takeIf(String::isNotBlank) ?: return@runCatching null
        val sha512 = chosen.optJSONObject("hashes")?.optString("sha512")?.takeIf(String::isNotBlank)
        ModrinthFile(fileName = fileName, url = url, sha512 = sha512)
    }.getOrNull()
}

data class AddonDownload(
    val projectId: String,
    val name: String,
    val fileName: String,
    val url: String,
    val sha512: String?,
    val targetFolder: String,
)

sealed interface AddonResolution {
    data class Resolved(val downloads: List<AddonDownload>) : AddonResolution
    data class Unsupported(val message: String) : AddonResolution
    data class Failed(val message: String) : AddonResolution
}

object ServerAddonResolver {
    /** Anvil `Y1/J5.a`: squaremap, plus Fabric API only on Fabric when it resolves. */
    fun mapDownloads(
        engineId: String?,
        mcVersion: String,
        resolver: ModrinthAddonResolver,
    ): AddonResolution {
        val platform = ServerAddonSupport.mapPlatform(engineId)
            ?: return AddonResolution.Unsupported(ServerAddonSupport.MAP_UNSUPPORTED_MESSAGE)
        val squaremap = resolver.resolveFile("squaremap", mcVersion, platform.modrinthLoaders)
            ?: return AddonResolution.Failed("Could not resolve squaremap from Modrinth")
        val downloads = mutableListOf(
            AddonDownload(
                projectId = "squaremap",
                name = "squaremap",
                fileName = squaremap.fileName,
                url = squaremap.url,
                sha512 = squaremap.sha512,
                targetFolder = platform.targetFolder,
            ),
        )
        if (platform == AddonPlatform.FABRIC) {
            resolver.resolveFile("fabric-api", mcVersion, listOf("fabric"))?.let { fabricApi ->
                downloads += AddonDownload(
                    projectId = "fabric-api",
                    name = "Fabric API",
                    fileName = fabricApi.fileName,
                    url = fabricApi.url,
                    sha512 = fabricApi.sha512,
                    targetFolder = "mods",
                )
            }
        }
        return AddonResolution.Resolved(downloads)
    }

    /** Anvil `Y1/H5.b`: resolve SkinsRestorer / Skin Restorer for the matching loader. */
    fun skinsDownloads(
        engineId: String?,
        mcVersion: String,
        resolver: ModrinthAddonResolver,
    ): AddonResolution {
        val addon = ServerAddonSupport.skinsAddon(engineId)
            ?: return AddonResolution.Unsupported(ServerAddonSupport.MAP_UNSUPPORTED_MESSAGE)
        val file = resolver.resolveFile(addon.projectId, mcVersion, addon.platform.modrinthLoaders)
            ?: return AddonResolution.Failed("Could not resolve ${addon.displayName} from Modrinth")
        return AddonResolution.Resolved(
            listOf(
                AddonDownload(
                    projectId = addon.projectId,
                    name = addon.displayName,
                    fileName = file.fileName,
                    url = file.url,
                    sha512 = file.sha512,
                    targetFolder = addon.platform.targetFolder,
                ),
            ),
        )
    }

    private const val FLOODGATE_SPIGOT_URL =
        "https://download.geysermc.org/v2/projects/floodgate/versions/latest/builds/latest/downloads/spigot"

    /**
     * Anvil `Y1/e1.a/b/g`: Geyser + required Floodgate, plus ViaVersion on plugin servers
     * and Fabric API on Fabric when each optional dependency resolves. A Geyser/Floodgate
     * failure returns no download list rather than a partial crossplay stack.
     */
    fun geyserDownloads(
        engineId: String?,
        mcVersion: String?,
        resolver: ModrinthAddonResolver,
    ): AddonResolution {
        val platform = ServerAddonSupport.geyserPlatform(engineId)
            ?: return AddonResolution.Unsupported(ServerAddonSupport.GEYSER_UNSUPPORTED_MESSAGE)
        val version = mcVersion?.takeIf { it.isNotBlank() }
            ?: return AddonResolution.Failed("Minecraft version is required to install Geyser")
        val geyser = resolver.resolveFile("geyser", version, platform.geyserLoaders)
        if (geyser == null) {
            val supported = resolver.supportedGameVersions("geyser", platform.geyserLoaders)
            if (!supported.isNullOrEmpty() && version !in supported) {
                return AddonResolution.Unsupported(
                    "Geyser does not support Minecraft $version yet (supported: ${supported.sorted().joinToString(", ")})",
                )
            }
            return AddonResolution.Failed("Could not resolve Geyser from Modrinth for Minecraft $version")
        }
        val downloads = mutableListOf(
            AddonDownload(
                projectId = "geyser",
                name = "Geyser",
                fileName = geyser.fileName,
                url = geyser.url,
                sha512 = geyser.sha512,
                targetFolder = platform.targetFolder,
            ),
        )
        val floodgate = if (platform.targetFolder == "plugins") {
            AddonDownload(
                projectId = "floodgate",
                name = "Floodgate",
                fileName = "floodgate-spigot.jar",
                url = FLOODGATE_SPIGOT_URL,
                sha512 = null,
                targetFolder = "plugins",
            )
        } else {
            val file = resolver.resolveFile("floodgate", version, platform.geyserLoaders)
                ?: resolver.resolveFile("floodgate", null, platform.geyserLoaders)
                ?: return AddonResolution.Failed("Could not resolve Floodgate from Modrinth for Minecraft $version")
            AddonDownload(
                projectId = "floodgate",
                name = "Floodgate",
                fileName = file.fileName,
                url = file.url,
                sha512 = file.sha512,
                targetFolder = platform.targetFolder,
            )
        }
        downloads += floodgate
        if (platform.targetFolder == "plugins") {
            resolver.resolveFile("viaversion", version, listOf("paper", "folia"))?.let { viaVersion ->
                downloads += AddonDownload(
                    projectId = "viaversion",
                    name = "ViaVersion",
                    fileName = viaVersion.fileName,
                    url = viaVersion.url,
                    sha512 = viaVersion.sha512,
                    targetFolder = "plugins",
                )
            }
        }
        if (platform == AddonPlatform.FABRIC) {
            resolver.resolveFile("fabric-api", version, listOf("fabric"))?.let { fabricApi ->
                downloads += AddonDownload(
                    projectId = "fabric-api",
                    name = "Fabric API",
                    fileName = fabricApi.fileName,
                    url = fabricApi.url,
                    sha512 = fabricApi.sha512,
                    targetFolder = "mods",
                )
            }
        }
        return AddonResolution.Resolved(downloads)
    }
}

fun interface AddonDownloader {
    /** Downloads [url] into [target] (overwriting) and returns true only when the file was written. */
    fun download(url: String, target: File): Boolean
}

class OkHttpAddonDownloader(
    private val client: OkHttpClient = defaultModrinthClient(),
) : AddonDownloader {
    override fun download(url: String, target: File): Boolean = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", MODRINTH_USER_AGENT)
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching false
            val body = response.body ?: return@runCatching false
            target.outputStream().use { output ->
                body.byteStream().use { input -> input.copyTo(output) }
            }
            true
        }
    }.getOrDefault(false)
}

data class AddonApplyResult(
    val success: Boolean,
    val message: String,
    val installed: List<String> = emptyList(),
)

class ServerAddonManager(
    private val resolver: ModrinthAddonResolver,
    private val downloader: AddonDownloader,
) {
    fun applyMap(serverRoot: File, engineId: String?, mcVersion: String, enabled: Boolean): AddonApplyResult {
        if (!enabled) {
            val removed = AddonFileSupport.removeMapJars(serverRoot)
            return AddonApplyResult(
                success = true,
                message = if (removed > 0) "Live world map removed" else "No live world map files to remove",
            )
        }
        return when (val resolution = ServerAddonResolver.mapDownloads(engineId, mcVersion, resolver)) {
            is AddonResolution.Unsupported -> AddonApplyResult(false, resolution.message)
            is AddonResolution.Failed -> AddonApplyResult(false, resolution.message)
            is AddonResolution.Resolved -> installAll(serverRoot, resolution.downloads, "Live world map")
        }
    }

    fun applySkins(serverRoot: File, engineId: String?, mcVersion: String, enabled: Boolean): AddonApplyResult {
        if (!enabled) {
            val removed = AddonFileSupport.removeSkinsRestorerJars(serverRoot)
            return AddonApplyResult(
                success = true,
                message = if (removed > 0) "Player skins addon removed" else "No player skins addon files to remove",
            )
        }
        return when (val resolution = ServerAddonResolver.skinsDownloads(engineId, mcVersion, resolver)) {
            is AddonResolution.Unsupported -> AddonApplyResult(false, resolution.message)
            is AddonResolution.Failed -> AddonApplyResult(false, resolution.message)
            is AddonResolution.Resolved -> installAll(serverRoot, resolution.downloads, "Player skins addon")
        }
    }

    /**
     * Anvil `Y1/e1.a/e`: installs Geyser/Floodgate (+ optional ViaVersion/Fabric API) and
     * removes every Geyser-family jar from `plugins` and `mods` when disabled. If a Geyser
     * config already exists, its Floodgate auth settings are applied immediately.
     */
    fun applyGeyser(serverRoot: File, engineId: String?, mcVersion: String?, enabled: Boolean): AddonApplyResult {
        if (!enabled) {
            val removed = AddonFileSupport.removeGeyserStackJars(serverRoot)
            return AddonApplyResult(
                success = true,
                message = if (removed > 0) "Geyser crossplay addon removed" else "No Geyser addon files to remove",
            )
        }
        return when (val resolution = ServerAddonResolver.geyserDownloads(engineId, mcVersion, resolver)) {
            is AddonResolution.Unsupported -> AddonApplyResult(false, resolution.message)
            is AddonResolution.Failed -> AddonApplyResult(false, resolution.message)
            is AddonResolution.Resolved -> {
                val install = installAll(serverRoot, resolution.downloads, "Geyser crossplay addon")
                if (!install.success) {
                    // Geyser and Floodgate are a required pair: do not leave newly downloaded
                    // files behind when a later required/optional download fails.
                    val folderByName = resolution.downloads.associate { it.fileName to it.targetFolder }
                    val rolledBack = install.installed.count { name ->
                        val folder = folderByName[name]
                        if (folder == null) {
                            false
                        } else {
                            val file = File(File(serverRoot, folder), name)
                            file.isFile && runCatching { file.delete() }.getOrDefault(false)
                        }
                    }
                    if (rolledBack > 0) {
                        install.copy(message = install.message + "; removed $rolledBack partial Geyser addon file(s)")
                    } else {
                        install
                    }
                } else {
                    val config = runCatching { GeyserConfigSupport.configureFloodgateAuth(serverRoot) }.getOrNull()
                    val suffix = when {
                        config == null -> ""
                        config.warning != null -> "; ${config.warning}"
                        config.configChanged -> "; Floodgate auth enabled in Geyser config"
                        config.configFound && config.serverPropertiesChanged ->
                            "; enforce-secure-profile=false written to server.properties"
                        else -> ""
                    }
                    install.copy(message = install.message + suffix)
                }
            }
        }
    }

    internal fun installAll(serverRoot: File, downloads: List<AddonDownload>, label: String): AddonApplyResult {
        val installed = mutableListOf<String>()
        val skipped = mutableListOf<String>()
        for (addon in downloads) {
            if (!isSafeJarName(addon.fileName)) {
                return AddonApplyResult(
                    success = false,
                    message = "$label: invalid addon file name ${addon.fileName}",
                    installed = installed,
                )
            }
            val dir = File(serverRoot, addon.targetFolder).apply { mkdirs() }
            val target = File(dir, addon.fileName)
            // Anvil `CreateServerFragment.a1` skips files that already exist with content.
            if (target.isFile && target.length() > 0) {
                skipped += addon.fileName
                continue
            }
            val part = File(dir, "${addon.fileName}.part")
            if (part.exists()) part.delete()
            val downloaded = runCatching { downloader.download(addon.url, part) }.getOrDefault(false)
            if (!downloaded || !part.isFile || part.length() <= 0) {
                part.delete()
                return AddonApplyResult(
                    success = false,
                    message = "$label: failed to download ${addon.name}",
                    installed = installed,
                )
            }
            val expected = addon.sha512
            if (expected != null && !sha512(part).equals(expected, ignoreCase = true)) {
                part.delete()
                return AddonApplyResult(
                    success = false,
                    message = "$label: checksum verification failed for ${addon.name}",
                    installed = installed,
                )
            }
            if (target.exists()) target.delete()
            val moved = part.renameTo(target) || runCatching {
                part.copyTo(target, overwrite = true)
                part.delete()
            }.getOrDefault(false)
            if (!moved || !target.isFile || target.length() <= 0) {
                part.delete()
                return AddonApplyResult(
                    success = false,
                    message = "$label: unable to place ${addon.fileName}",
                    installed = installed,
                )
            }
            installed += addon.fileName
        }
        val message = when {
            installed.isNotEmpty() && skipped.isNotEmpty() ->
                "$label installed: ${installed.joinToString(", ")} (${skipped.joinToString(", ")} already present)"
            installed.isNotEmpty() -> "$label installed: ${installed.joinToString(", ")}"
            else -> "$label is already installed"
        }
        return AddonApplyResult(success = true, message = message, installed = installed)
    }

    private fun isSafeJarName(name: String): Boolean =
        name.endsWith(".jar", ignoreCase = true) &&
            !name.contains('/') &&
            !name.contains('\\') &&
            name != "." &&
            name != ".."

    private fun sha512(file: File): String {
        val digest = MessageDigest.getInstance("SHA-512")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

private const val MODRINTH_USER_AGENT = "MineHost/1.0"

private fun defaultModrinthClient(): OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()
