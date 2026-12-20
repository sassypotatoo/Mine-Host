package com.example.server.version

import android.content.Context
import android.util.Log
import com.example.data.ServerEdition
import com.example.javaedition.PaperResolver
import com.example.server.template.TemplateRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Represents a live engine catalog entry fetched from a remote API.
 * This data structure mirrors EngineVersion but is designed for real-time catalog display.
 */
data class LiveEngineCatalogEntry(
    val engineId: String,
    val engineName: String,
    val versionId: String,
    val versionName: String,
    val displayName: String,
    val downloadUrl: String,
    val jarFileName: String,
    val requiredJavaVersion: Int,
    val runtimeJavaVersion: Int,
    val compatibilityLabel: String,
    val recommended: Boolean,
    val compatibilityMode: CompatibilityMode,
    val supportedBedrockVersions: List<String> = emptyList(),
    val recommendedBedrockVersion: String? = null,
    val minimumSupportedBedrockVersion: String? = null,
    val maximumSupportedBedrockVersion: String? = null,
    val compatibilitySummary: String? = null,
    val historical: Boolean = false,
    val deprecated: Boolean = false,
    val available: Boolean = true,
    val unavailableReason: String? = null,
    val releaseDateEpochMillis: Long? = null,
    val deprecatedReason: String? = null,
    val sha256: String? = null,
    val fileSize: Long? = null,
    val sourceType: VersionSourceType = VersionSourceType.GITHUB_RELEASE,
    val launchMode: LaunchMode = LaunchMode.JAVA_JAR,
    val mainClass: String? = null,
    val manifestMainClass: String? = null,
    val protocolVersions: List<Int> = emptyList()
) {
    /**
     * Returns true if this engine version is currently recommended for new servers.
     */
    val isRecommended: Boolean get() = recommended && available && !historical && !deprecated

    /**
     * Returns the compatibility status as a user-friendly string.
     */
    fun getCompatibilityStatus(): String {
        return when {
            !available -> unavailableReason ?: "Unavailable"
            deprecated -> deprecatedReason ?: "Deprecated"
            historical -> "Historical version"
            else -> compatibilityLabel
        }
    }

    /**
     * Checks if this version is compatible with the given Minecraft version.
     * For MULTI_VERSION engines, returns true if the version is in the supported range.
     */
    fun isCompatibleWith(minecraftVersion: String?): Boolean {
        if (minecraftVersion == null || minecraftVersion == "AUTO") return true
        return when (compatibilityMode) {
            CompatibilityMode.SINGLE_VERSION ->
                supportedBedrockVersions.contains(minecraftVersion) ||
                    recommendedBedrockVersion == minecraftVersion
            CompatibilityMode.MULTI_VERSION -> {
                val min = minimumSupportedBedrockVersion ?: return true
                val max = maximumSupportedBedrockVersion ?: return true
                minecraftVersion >= min && minecraftVersion <= max
            }
            else -> false
        }
    }
}

/**
 * Status of the live engine catalog fetch operation.
 */
sealed class LiveCatalogStatus {
    object Idle : LiveCatalogStatus()
    object Loading : LiveCatalogStatus()
    data class Loaded(val entries: List<LiveEngineCatalogEntry>) : LiveCatalogStatus()
    data class Error(val message: String, val retryEnabled: Boolean = true) : LiveCatalogStatus()
    data class Empty(val reason: String) : LiveCatalogStatus()
}

/**
 * Result of a live catalog refresh operation.
 */
sealed class LiveCatalogRefreshResult {
    data class Success(val count: Int) : LiveCatalogRefreshResult()
    data class Partial(val loaded: Int, val failed: Int) : LiveCatalogRefreshResult()
    data class Failed(val error: String) : LiveCatalogRefreshResult()
}

/**
 * Repository for fetching live engine catalog data from remote APIs.
 * Provides real-time engine version information for Minestom, Purpur, Paper, and other variants.
 */
class LiveEngineCatalogRepository(private val context: Context) {

    companion object {
        private const val DEFAULT_TIMEOUT_MS = 15_000
        private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 // 2MB cap

        // Base URLs for different engine catalog APIs
        const val PAPermc_API_URL = "https://api.papermc.io/v2/projects/paper"
        const val PURPUR_API_URL = "https://api.purpurmc.org/v2/projects/purpur"
        const val VANILLA_API_URL = "https://api.mojang.com"
    }

    private val client = OkHttpClient.Builder()
        .callTimeout(DEFAULT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
        .connectTimeout(10_000, TimeUnit.MILLISECONDS)
        .readTimeout(DEFAULT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
        .build()

    private val mutex = Mutex()

    private val _status = MutableStateFlow<LiveCatalogStatus>(LiveCatalogStatus.Idle)
    val status: StateFlow<LiveCatalogStatus> = _status.asStateFlow()

    private val _entries = MutableStateFlow<List<LiveEngineCatalogEntry>>(emptyList())
    val entries: StateFlow<List<LiveEngineCatalogEntry>> = _entries.asStateFlow()

    private val _filteredEntries = MutableStateFlow<List<LiveEngineCatalogEntry>>(emptyList())
    val filteredEntries: StateFlow<List<LiveEngineCatalogEntry>> = _filteredEntries.asStateFlow()

    // Search query state
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Selected engine filter
    private val _selectedEngineId = MutableStateFlow<String?>(null)
    val selectedEngineId: StateFlow<String?> = _selectedEngineId.asStateFlow()

    // Selected edition filter
    private val _selectedEdition = MutableStateFlow<ServerEdition?>(null)
    val selectedEdition: StateFlow<ServerEdition?> = _selectedEdition.asStateFlow()

    private var currentEntries: List<LiveEngineCatalogEntry> = emptyList()

    init {
        // Load initial catalog from bundled sources
        refreshCatalog()
    }

    /**
     * Refreshes the engine catalog from all remote sources.
     * This is the main entry point for updating the catalog.
     */
    suspend fun refreshCatalog(): LiveCatalogRefreshResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            _status.value = LiveCatalogStatus.Loading

            return@withContext try {
                val allEntries = mutableListOf<LiveEngineCatalogEntry>()
                var hasFailures = false

                // Fetch PaperMC versions
                val paperEntries = fetchPaperVersions()
                paperEntries.onEach { entry ->
                    allEntries.add(entry)
                }.collect()

                // Fetch Purpur versions
                val purpurEntries = fetchPurpurVersions()
                purpurEntries.onEach { entry ->
                    allEntries.add(entry)
                }.collect()

                LiveCatalogRefreshResult(allEntries, hasFailures)
            } catch (e: Exception) {
                Log.e("LiveEngineCatalog", "Failed to refresh catalog", e)
                LiveCatalogRefreshResult(emptyList(), true)
            }
        }
    }

                // Fetch Purpur versions
                fetchPurpurVersions().onEach { entry ->
                    allEntries.add(entry)
                }.onFailure {
                    Log.w("LiveEngineCatalog", "Failed to fetch Purpur versions: ${it.message}")
                    hasFailures = true
                }

                // Fetch bundled vanilla versions
                val bundledVanilla = loadBundledVanillaVersions()
                allEntries.addAll(bundledVanilla)

                currentEntries = allEntries.distinctBy { it.versionId }
                _entries.value = currentEntries
                _filteredEntries.value = currentEntries

                when {
                    allEntries.isEmpty() -> {
                        _status.value = LiveCatalogStatus.Empty("No engine versions available")
                        LiveCatalogRefreshResult.Failed("No engine versions available from any source")
                    }
                    hasFailures -> {
                        _status.value = LiveCatalogStatus.Error(
                            "Some engine versions could not be fetched",
                            retryEnabled = true
                        )
                        LiveCatalogRefreshResult.Partial(allEntries.size, 0)
                    }
                    else -> {
                        _status.value = LiveCatalogStatus.Loaded(allEntries)
                        LiveCatalogRefreshResult.Success(allEntries.size)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("LiveEngineCatalog", "Catalog refresh failed", e)
                _status.value = LiveCatalogStatus.Error(e.message ?: "Unknown error", retryEnabled = true)
                LiveCatalogRefreshResult.Failed(e.message ?: "Unknown error")
            }
        }
    }

    /**
     * Fetches available PaperMC versions from the PaperMC API.
     */
    private suspend fun fetchPaperVersions(): Result<List<LiveEngineCatalogEntry>> = withContext(Dispatchers.IO) {
        return@withContext runCatching {
            val versions = fetchPaperAvailableVersions()
            val entries = mutableListOf<LiveEngineCatalogEntry>()

            for (version in versions) {
                val builds = fetchPaperBuilds(version)
                for ((build, info) in builds) {
                    if (info.channel.equals("STABLE", ignoreCase = true)) {
                        entries.add(LiveEngineCatalogEntry(
                            engineId = "java_paper",
                            engineName = "PaperMC",
                            versionId = "java_paper:$version",
                            versionName = "Paper $version",
                            displayName = "PaperMC $version (Build $build)",
                            downloadUrl = info.downloadUrl,
                            jarFileName = info.downloadName,
                            requiredJavaVersion = info.requiredJavaMajor,
                            runtimeJavaVersion = info.requiredJavaMajor,
                            compatibilityLabel = "Minecraft Java Edition $version",
                            recommended = entries.isEmpty() || entryIsNewerThanRecommended(entries.first { it.recommended }, info.buildNumber),
                            compatibilityMode = CompatibilityMode.SINGLE_VERSION,
                            supportedBedrockVersions = listOf(version),
                            recommendedBedrockVersion = version,
                            available = true,
                            sha256 = info.sha256,
                            fileSize = info.fileSize,
                            sourceType = VersionSourceType.PAPER_API,
                            releaseDateEpochMillis = info.publishedAt?.toLongOrNull() ?: System.currentTimeMillis(),
                            protocolVersions = determineProtocolVersions(version)
                        ))
                    }
                }
            }

            entries
        }
    }

    /**
     * Fetches available Purpur versions from the Purpur API.
     */
    private suspend fun fetchPurpurVersions(): Result<List<LiveEngineCatalogEntry>> = withContext(Dispatchers.IO) {
        return@withContext runCatching {
            val versions = fetchPurpurAvailableVersions()
            val entries = mutableListOf<LiveEngineCatalogEntry>()

            for (version in versions) {
                val builds = fetchPurpurBuilds(version)
                for ((build, info) in builds) {
                    if (info.channel.equals("STABLE", ignoreCase = true)) {
                        entries.add(LiveEngineCatalogEntry(
                            engineId = "java_paper", // Purpur is a Paper fork, shown as Paper variant
                            engineName = "Purpur",
                            versionId = "java_paper:purpur-$version-$build",
                            versionName = "Purpur $version",
                            displayName = "Purpur $version (Build $build)",
                            downloadUrl = info.downloadUrl,
                            jarFileName = info.downloadName,
                            requiredJavaVersion = info.requiredJavaMajor,
                            runtimeJavaVersion = info.requiredJavaMajor,
                            compatibilityLabel = "Minecraft Java Edition $version (Purpur)",
                            recommended = false,
                            compatibilityMode = CompatibilityMode.SINGLE_VERSION,
                            supportedBedrockVersions = listOf(version),
                            recommendedBedrockVersion = version,
                            available = true,
                            sha256 = info.sha256,
                            fileSize = info.fileSize,
                            sourceType = VersionSourceType.GITHUB_RELEASE,
                            releaseDateEpochMillis = info.publishedAt?.toLongOrNull() ?: System.currentTimeMillis(),
                            protocolVersions = determineProtocolVersions(version)
                        ))
                    }
                }
            }

            entries
        }
    }

    /**
     * Sets the search query for filtering entries.
     */
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        applyFilters()
    }

    /**
     * Sets the engine filter.
     */
    fun setEngineFilter(engineId: String?) {
        _selectedEngineId.value = engineId
        applyFilters()
    }

    /**
     * Sets the edition filter.
     */
    fun setEditionFilter(edition: ServerEdition?) {
        _selectedEdition.value = edition
        applyFilters()
    }

    /**
     * Clears all filters.
     */
    fun clearFilters() {
        _searchQuery.value = ""
        _selectedEngineId.value = null
        _selectedEdition.value = null
        _filteredEntries.value = currentEntries
    }

    /**
     * Applies current filters to the entries.
     */
    private fun applyFilters() {
        val query = _searchQuery.value.trim()
        val engineId = _selectedEngineId.value
        val edition = _selectedEdition.value

        _filteredEntries.value = currentEntries.filter { entry ->
            val matchesQuery = query.isEmpty() ||
                    entry.engineName.contains(query, ignoreCase = true) ||
                    entry.displayName.contains(query, ignoreCase = true) ||
                    entry.versionName.contains(query, ignoreCase = true)

            val matchesEngine = engineId == null || entry.engineId == engineId

            val matchesEdition = when (edition) {
                ServerEdition.JAVA -> TemplateRegistry.isJavaEditionEngine(entry.engineId)
                ServerEdition.BEDROCK -> !TemplateRegistry.isJavaEditionEngine(entry.engineId)
                null -> true
            }

            matchesQuery && matchesEngine && matchesEdition
        }
    }

    /**
     * Fetches available Minecraft versions from PaperMC API.
     */
    private suspend fun fetchPaperAvailableVersions(): List<String> {
        val url = "$PAPermc_API_URL/versions"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MineHost-LiveCatalog/1.0")
            .header("Accept", "application/json")
            .get()
            .build()

        return withContext(Dispatchers.IO) {
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                throw IOException("PaperMC versions request failed: HTTP ${response.code}")
            }

            val body = response.body?.string() ?: throw IOException("Empty response from PaperMC")
            val root = JSONObject(body)
            val versionsArray = root.optJSONArray("versions") ?: return@withContext emptyList()

            val result = mutableListOf<String>()
            for (i in 0 until versionsArray.length()) {
                val version = versionsArray.optString(i).trim()
                if (version.isNotEmpty() && isValidMinecraftVersion(version)) {
                    result.add(version)
                }
            }
            result.sortedWith { a, b -> compareVersions(b, a) }
        }
    }

    /**
     * Fetches builds for a specific PaperMC version.
     */
    private suspend fun fetchPaperBuilds(version: String): Map<Int, PaperBuildInfo> {
        val url = "$PAPermc_API_URL/versions/$version/builds"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MineHost-LiveCatalog/1.0")
            .header("Accept", "application/json")
            .get()
            .build()

        return withContext(Dispatchers.IO) {
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                throw IOException("PaperMC builds request failed: HTTP ${response.code}")
            }

            val body = response.body?.string() ?: throw IOException("Empty response from PaperMC builds")
            val root = JSONObject(body)
            val buildsArray = root.optJSONArray("builds") ?: return@withContext emptyMap()

            val result = mutableMapOf<Int, PaperBuildInfo>()
            for (i in 0 until buildsArray.length()) {
                val buildObj = buildsArray.optJSONObject(i) ?: continue
                val channel = buildObj.optString("channel", "")
                if (channel.equals("STABLE", ignoreCase = true)) {
                    val buildId = buildObj.optInt("id", -1)
                    if (buildId > 0) {
                        val downloads = buildObj.optJSONObject("downloads") ?: continue
                        val serverDefault = downloads.optJSONObject("server:default") ?: continue

                        val info = PaperBuildInfo(
                            minecraftVersion = version,
                            buildNumber = buildId,
                            channel = channel,
                            downloadUrl = serverDefault.optString("url", ""),
                            downloadName = serverDefault.optString("name", "paper.jar"),
                            sha256 = serverDefault.optJSONObject("checksums")?.optString("sha256", "") ?: "",
                            requiredJavaMajor = PaperResolver.determineRequiredJavaMajor(version),
                            fileSize = serverDefault.optLong("size", -1L),
                            publishedAt = buildObj.optString("publishedAt")
                        )
                        result[buildId] = info
                    }
                }
            }
            result
        }
    }

    /**
     * Fetches available versions from Purpur API.
     */
    private suspend fun fetchPurpurAvailableVersions(): List<String> {
        val url = "$PURPUR_API_URL/versions"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MineHost-LiveCatalog/1.0")
            .header("Accept", "application/json")
            .get()
            .build()

        return withContext(Dispatchers.IO) {
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                throw IOException("Purpur versions request failed: HTTP ${response.code}")
            }

            val body = response.body?.string() ?: throw IOException("Empty response from Purpur")
            val root = JSONObject(body)
            val versionsArray = root.optJSONArray("versions") ?: return@withContext emptyList()

            val result = mutableListOf<String>()
            for (i in 0 until versionsArray.length()) {
                val version = versionsArray.optString(i).trim()
                if (version.isNotEmpty() && isValidMinecraftVersion(version)) {
                    result.add(version)
                }
            }
            result.sortedWith { a, b -> compareVersions(b, a) }
        }
    }

    /**
     * Fetches builds for a specific Purpur version.
     */
    private suspend fun fetchPurpurBuilds(version: String): Map<Int, PurpurBuildInfo> {
        val url = "$PURPUR_API_URL/versions/$version/builds"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "MineHost-LiveCatalog/1.0")
            .header("Accept", "application/json")
            .get()
            .build()

        return withContext(Dispatchers.IO) {
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                throw IOException("Purpur builds request failed: HTTP ${response.code}")
            }

            val body = response.body?.string() ?: throw IOException("Empty response from Purpur builds")
            val root = JSONObject(body)
            val buildsArray = root.optJSONArray("builds") ?: return@withContext emptyMap()

            val result = mutableMapOf<Int, PurpurBuildInfo>()
            for (i in 0 until buildsArray.length()) {
                val buildObj = buildsArray.optJSONObject(i) ?: continue
                val buildName = buildObj.optString("name", "")
                val channel = buildObj.optString("channel", "")
                if (channel.equals("STABLE", ignoreCase = true)) {
                    val buildId = buildObj.optInt("id", -1)
                    if (buildId > 0) {
                        val downloads = buildObj.optJSONObject("downloads") ?: continue
                        val serverDefault = downloads.optJSONObject("server:default") ?: continue

                        val info = PurpurBuildInfo(
                            minecraftVersion = version,
                            buildNumber = buildId,
                            channel = channel,
                            downloadUrl = serverDefault.optString("url", ""),
                            downloadName = serverDefault.optString("name", "purpur.jar"),
                            sha256 = serverDefault.optJSONObject("checksums")?.optString("sha256", "") ?: "",
                            requiredJavaMajor = PaperResolver.determineRequiredJavaMajor(version),
                            fileSize = serverDefault.optLong("size", -1L)
                        )
                        result[buildId] = info
                    }
                }
            }
            result
        }
    }

    /**
     * Loads bundled vanilla versions from the app's resources.
     */
    private suspend fun loadBundledVanillaVersions(): List<LiveEngineCatalogEntry> = withContext(Dispatchers.IO) {
        try {
            val input = context.assets.open("engine_versions.json")
            val json = input.bufferedReader().use { it.readText() }
            val root = JSONObject(json)
            val versionsArray = root.optJSONArray("versions") ?: return@withContext emptyList()

            val result = mutableListOf<LiveEngineCatalogEntry>()
            for (i in 0 until versionsArray.length()) {
                val obj = versionsArray.optJSONObject(i) ?: continue
                val engineId = obj.optString("engineId", "")

                // Only include non-Paper engines from bundled catalog
                if (engineId != "java_paper") {
                    result.add(LiveEngineCatalogEntry(
                        engineId = engineId,
                        engineName = TemplateRegistry.getTemplate(engineId)?.name ?: engineId,
                        versionId = obj.optString("id", ""),
                        versionName = obj.optString("versionName", ""),
                        displayName = obj.optString("displayName", ""),
                        downloadUrl = obj.optString("downloadUrl", ""),
                        jarFileName = obj.optString("jarFileName", ""),
                        requiredJavaVersion = obj.optInt("requiredJavaVersion", 17),
                        runtimeJavaVersion = obj.optInt("runtimeJavaVersion", 17),
                        compatibilityLabel = obj.optString("compatibilityLabel", ""),
                        recommended = obj.optBoolean("recommended", false),
                        compatibilityMode = try {
                            CompatibilityMode.valueOf(obj.optString("compatibilityMode", "SINGLE_VERSION"))
                        } catch (e: Exception) {
                            CompatibilityMode.SINGLE_VERSION
                        },
                        supportedBedrockVersions = parseStringArray(obj.optJSONArray("supportedBedrockVersions")),
                        recommendedBedrockVersion = obj.optString("recommendedBedrockVersion", "").takeIf { it.isNotEmpty() },
                        minimumSupportedBedrockVersion = obj.optString("minimumSupportedBedrockVersion", "").takeIf { it.isNotEmpty() },
                        maximumSupportedBedrockVersion = obj.optString("maximumSupportedBedrockVersion", "").takeIf { it.isNotEmpty() },
                        compatibilitySummary = obj.optString("compatibilitySummary", ""),
                        historical = obj.optBoolean("historical", false),
                        deprecated = obj.optBoolean("deprecated", false),
                        available = obj.optBoolean("available", true),
                        unavailableReason = obj.optString("unavailableReason", "").takeIf { it.isNotEmpty() },
                        deprecatedReason = obj.optString("deprecationReason", "").takeIf({ it.isNotEmpty() }),
                        sha256 = obj.optString("sha256", "").takeIf { it.isNotEmpty() },
                        fileSize = obj.optLong("fileSize", -1L).takeIf { it > 0 },
                        sourceType = try {
                            VersionSourceType.valueOf(obj.optString("sourceType", "GITHUB_RELEASE"))
                        } catch (e: Exception) {
                            VersionSourceType.GITHUB_RELEASE
                        },
                        launchMode = try {
                            LaunchMode.valueOf(obj.optString("launchMode", "JAVA_JAR"))
                        } catch (e: Exception) {
                            LaunchMode.JAVA_JAR
                        },
                        mainClass = obj.optString("mainClass", "").takeIf({ it.isNotEmpty() }),
                        manifestMainClass = obj.optString("manifestMainClass", "").takeIf { it.isNotEmpty() },
                        protocolVersions = parseIntArray(obj.optJSONArray("protocolVersions")),
                        releaseDateEpochMillis = if (obj.has("releaseDateEpochMillis") && !obj.isNull("releaseDateEpochMillis")) {
                            obj.optLong("releaseDateEpochMillis", 0L)
                        } else null
                    ))
                }
            }
            result
        } catch (e: Exception) {
            Log.w("LiveEngineCatalog", "Failed to load bundled versions: ${e.message}")
            emptyList()
        }
    }

    /**
     * Gets engines grouped by family for display in the catalog screen.
     */
    fun getEngineFamilies(): Map<String, List<LiveEngineCatalogEntry>> {
        return _filteredEntries.value.groupBy { it.engineName }
    }

    /**
     * Gets available engines for Java edition.
     */
    fun getJavaEngines(): List<LiveEngineCatalogEntry> {
        return _filteredEntries.value.filter {
            TemplateRegistry.isJavaEditionEngine(it.engineId) && it.available
        }
    }

    /**
     * Gets available engines for Bedrock edition.
     */
    fun getBedrockEngines(): List<LiveEngineCatalogEntry> {
        return _filteredEntries.value.filter {
            !TemplateRegistry.isJavaEditionEngine(it.engineId) && it.available
        }
    }

    private fun isValidMinecraftVersion(version: String): Boolean {
        // Match semantic versioning patterns like 1.20.1, 1.21.3, 26.2, etc.
        val pattern = Regex("""^\d+\.\d+(\.\d+)?$""")
        return pattern.matches(version)
    }

    private fun compareVersions(a: String, b: String): Int {
        fun parts(value: String): List<Int> {
            val match = Regex("""^(\d+)(?:\.(\d+))?(?:\.(\d+))?$""").matchEntire(value.trim())
                ?: return emptyList()
            return match.groupValues.drop(1).map { it.toIntOrNull() ?: 0 }
        }

        val aParts = parts(a)
        val bParts = parts(b)

        if (aParts.isEmpty() && bParts.isEmpty()) return a.compareTo(b)
        if (aParts.isEmpty()) return -1
        if (bParts.isEmpty()) return 1

        val size = maxOf(aParts.size, bParts.size)
        for (i in 0 until size) {
            val av = aParts.getOrElse(i) { 0 }
            val bv = bParts.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    private fun entryIsNewerThanRecommended(recommended: LiveEngineCatalogEntry, buildNumber: Int): Boolean {
        val recommendedBuild = recommended.versionName.toIntOrNull() ?: return false
        return recommendedBuild < buildNumber
    }

    private fun parseStringArray(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until array.length()) {
            val value = array.optString(i).trim()
            if (value.isNotEmpty()) result.add(value)
        }
        return result
    }

    private fun parseIntArray(array: JSONArray?): List<Int> {
        if (array == null) return emptyList()
        val result = mutableListOf<Int>()
        for (i in 0 until array.length()) {
            val value = array.optInt(i, -1)
            if (value > 0) result.add(value)
        }
        return result
    }

    private fun determineProtocolVersions(minecraftVersion: String): List<Int> {
        // Known protocol versions for various Minecraft versions
        return when (minecraftVersion) {
            "1.21.4" -> listOf(767)
            "1.21.3" -> listOf(766)
            "1.21.2" -> listOf(765)
            "1.21.1" -> listOf(764)
            "1.21" -> listOf(763)
            "1.20.6" -> listOf(762)
            "1.20.5" -> listOf(761)
            "1.20.4" -> listOf(760)
            "1.20.3" -> listOf(759)
            "1.20.2" -> listOf(758)
            "1.20.1" -> listOf(757)
            "1.20" -> listOf(756)
            else -> emptyList()
        }
    }
}

/**
 * Build info from PaperMC API
 */
data class PaperBuildInfo(
    val minecraftVersion: String,
    val buildNumber: Int,
    val channel: String,
    val downloadUrl: String,
    val downloadName: String,
    val sha256: String,
    val requiredJavaMajor: Int,
    val fileSize: Long,
    val publishedAt: String? = null
)

/**
 * Build info from Purpur API
 */
data class PurpurBuildInfo(
    val minecraftVersion: String,
    val buildNumber: Int,
    val channel: String,
    val downloadUrl: String,
    val downloadName: String,
    val sha256: String,
    val requiredJavaMajor: Int,
    val fileSize: Long
)
