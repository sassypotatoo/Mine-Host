package com.example.server.version

import android.content.Context
import com.example.server.updates.AtomicJsonFileStore
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Catalog-level behaviour of the published engine-catalog index (Tier 2.2b).
 *
 * The merges run through the real repository validation path, so these tests also
 * pin down the safety properties: an index entry cannot enter the catalog without a
 * verifiable artifact policy, and it cannot replace a bundled or promoted build.
 *
 * No network is used: the index reaches the repository through the same on-disk cache
 * the fetch path writes, which is how a fresh index is applied on the next launch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RemoteCatalogIndexRepositoryTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()

    private val indexCacheFile: File
        get() = File(context.filesDir, "version-catalog/remote-index-cache/engine-index.json")

    @Test
    fun defaultBuildHasNoIndexUrlConfigured() = runTest {
        val repository = EngineVersionCatalogRepository(context)
        assertFalse(repository.isRemoteCatalogIndexConfigured())
    }

    @Test
    fun refreshWithoutConfiguredIndexUrlReportsNotConfigured() = runTest {
        val repository = EngineVersionCatalogRepository(context)
        val result = repository.refreshRemoteCatalogIndex(
            fetch = { _, _ -> Result.failure(IllegalStateException("must not be called")) },
        )
        assertTrue(result is CatalogRefreshResult.NotConfigured)
    }

    @Test
    fun indexEntryWithChecksumIsMergedIntoCatalog() = runTest {
        publishIndex(
            entry(
                id = "powernukkitx:index-verified",
                engineId = "bedrock_power_nukkit_x",
                downloadUrl =
                    "https://github.com/PowerNukkitX/PowerNukkitX/releases/download/2.1.0/powernukkitx.jar",
                sha256 = "b".repeat(64),
            ),
        )

        val repository = EngineVersionCatalogRepository(context)
        val added = repository.findVersion("powernukkitx:index-verified")

        assertNotNull(added)
        assertEquals("bedrock_power_nukkit_x", added!!.engineId)
        assertEquals("powernukkitx.jar", added.jarFileName)
        assertTrue(added.dynamic)
        assertTrue(added.hasTrustedPublisherChecksum())
    }

    @Test
    fun indexEntryWithoutVerifiableArtifactPolicyIsNotMerged() = runTest {
        publishIndex(
            entry(
                id = "powernukkitx:index-unverified",
                engineId = "bedrock_power_nukkit_x",
                downloadUrl =
                    "https://github.com/PowerNukkitX/PowerNukkitX/releases/download/2.1.0/powernukkitx.jar",
                sha256 = null,
            ),
        )

        val repository = EngineVersionCatalogRepository(context)
        assertNull(repository.findVersion("powernukkitx:index-unverified"))
        assertTrue(repository.loadCachedRemoteCatalogIndex() is CatalogRefreshResult.Failed)
    }

    @Test
    fun indexEntryOnUntrustedHostIsNotMerged() = runTest {
        publishIndex(
            entry(
                id = "powernukkitx:index-untrusted",
                engineId = "bedrock_power_nukkit_x",
                downloadUrl =
                    "https://mirror.example-evil.dev/powernukkitx.jar",
                sha256 = "c".repeat(64),
            ),
        )

        val repository = EngineVersionCatalogRepository(context)
        assertNull(repository.findVersion("powernukkitx:index-untrusted"))
    }

    @Test
    fun indexEntryCannotReplaceBundledBuild() = runTest {
        // Same id as the bundled build, different artifact: the bundled build must win.
        publishIndex(
            entry(
                id = "powernukkitx:2.0.0",
                engineId = "bedrock_power_nukkit_x",
                downloadUrl =
                    "https://github.com/PowerNukkitX/PowerNukkitX/releases/download/2.0.0/tampered.jar",
                sha256 = "d".repeat(64),
            ),
        )

        val repository = EngineVersionCatalogRepository(context)
        val resolved = repository.findVersion("powernukkitx:2.0.0")

        assertNotNull(resolved)
        assertEquals(
            "https://github.com/PowerNukkitX/PowerNukkitX/releases/download/2.0.0/powernukkitx.jar",
            resolved!!.downloadUrl,
        )
        assertFalse(resolved.dynamic)
    }

    @Test
    fun staleCachedIndexIsNotApplied() = runTest {
        val now = System.currentTimeMillis()
        publishIndex(
            entry(
                id = "powernukkitx:index-stale",
                engineId = "bedrock_power_nukkit_x",
                downloadUrl =
                    "https://github.com/PowerNukkitX/PowerNukkitX/releases/download/9.9.9/powernukkitx.jar",
                sha256 = "e".repeat(64),
            ),
            fetchedAtMillis = now - RemoteCatalogIndex.CACHE_TTL_MILLIS - 60_000L,
        )

        val repository = EngineVersionCatalogRepository(context)
        // The stale cache is refused both at startup and when asked explicitly.
        assertNull(repository.findVersion("powernukkitx:index-stale"))
        assertTrue(repository.loadCachedRemoteCatalogIndex() is CatalogRefreshResult.Failed)
    }

    @Test
    fun refreshedIndexSurvivesARepositoryRestart() = runTest {
        publishIndex(
            entry(
                id = "powernukkitx:index-restart",
                engineId = "bedrock_power_nukkit_x",
                downloadUrl =
                    "https://github.com/PowerNukkitX/PowerNukkitX/releases/download/2.2.0/powernukkitx.jar",
                sha256 = "f".repeat(64),
            ),
        )

        val first = EngineVersionCatalogRepository(context)
        assertNotNull(first.findVersion("powernukkitx:index-restart"))

        // A second repository over the same files stands in for the next app launch.
        val second = EngineVersionCatalogRepository(context)
        assertNotNull(second.findVersion("powernukkitx:index-restart"))
    }

    // ---- helpers ----

    private fun entry(
        id: String,
        engineId: String,
        downloadUrl: String,
        sha256: String?,
    ): org.json.JSONObject = org.json.JSONObject().apply {
        put("id", id)
        put("engineId", engineId)
        put("displayName", id)
        put("versionName", id)
        put("downloadUrl", downloadUrl)
        put("jarFileName", "powernukkitx.jar")
        put("requiredJavaVersion", 21)
        put("runtimeJavaVersion", 21)
        put("compatibilityMode", "MULTI_VERSION")
        put("compatibilitySummary", "Published index build")
        put("supportedBedrockVersions", org.json.JSONArray(listOf("1.20.50")))
        put("sourceType", "GITHUB_RELEASE")
        put("available", true)
        if (sha256 != null) put("sha256", sha256)
    }

    /** Writes an index body straight into the cache store the repository reads. */
    private fun publishIndex(
        vararg entries: org.json.JSONObject,
        fetchedAtMillis: Long = System.currentTimeMillis(),
        indexUrl: String = "",
    ) {
        val body = org.json.JSONObject()
            .apply {
                put(
                    "versions",
                    org.json.JSONArray().apply { entries.forEach { put(it) } },
                )
            }
            .toString()
        RemoteCatalogIndexCache(AtomicJsonFileStore(indexCacheFile))
            .write(indexUrl = indexUrl, fetchedAtMillis = fetchedAtMillis, body = body)
    }
}