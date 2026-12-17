package com.example.server.version

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Pure rules for the published engine-catalog index (Tier 2.2b).
 *
 * The security-relevant assertions are the ones about location and artifact policy:
 * an index from an untrusted host, or an entry MineHost cannot verify at install
 * time, must never reach the catalog.
 *
 * Robolectric is required: these tests construct [JSONObject], and Android's
 * bundled `org.json` throws "not mocked" under a plain JVM unit test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class RemoteCatalogIndexTest {

    private fun entry(
        id: String = "bedrock_power_nukkit_x:2.0.0",
        engineId: String = "bedrock_power_nukkit_x",
        downloadUrl: String = "https://github.com/PowerNukkitX/PowerNukkitX/releases/download/2.0.0/powernukkitx-2.0.0.jar",
        sha256: String? = "a".repeat(64),
        sourceType: String = "GITHUB_RELEASE",
    ): JSONObject = JSONObject().apply {
        put("id", id)
        put("engineId", engineId)
        put("displayName", "PowerNukkitX 2.0.0")
        put("versionName", "2.0.0")
        put("downloadUrl", downloadUrl)
        put("jarFileName", "powernukkitx-2.0.0.jar")
        put("requiredJavaVersion", 21)
        put("runtimeJavaVersion", 21)
        put("compatibilityMode", "MULTI_VERSION")
        put("compatibilitySummary", "Published index build")
        put("sourceType", sourceType)
        if (sha256 != null) put("sha256", sha256)
    }

    private fun body(vararg entries: JSONObject): String =
        JSONObject().apply {
            put(
                "versions",
                org.json.JSONArray().apply { entries.forEach { put(it) } },
            )
        }.toString()

    // ---- Index URL location safety ----

    @Test
    fun blankIndexUrlReportsConfigurationGap() {
        // Not an error about a bad URL: there simply is no index to fetch.
        assertTrue(RemoteCatalogIndex.validateIndexUrl(null)!!.contains("No engine catalog index URL"))
        assertTrue(RemoteCatalogIndex.validateIndexUrl("")!!.contains("No engine catalog index URL"))
        assertTrue(RemoteCatalogIndex.validateIndexUrl("   ")!!.contains("No engine catalog index URL"))
    }

    @Test
    fun httpsIndexUrlOnTrustedPublisherHostIsAccepted() {
        assertNull(
            RemoteCatalogIndex.validateIndexUrl(
                "https://github.com/sassypotatoo/Mine-Host/raw/main/engine-catalog.json",
            ),
        )
        assertNull(
            RemoteCatalogIndex.validateIndexUrl(
                "https://objects.githubusercontent.com/sassypotatoo/Mine-Host/main/engine-catalog.json",
            ),
        )
        assertNull(
            RemoteCatalogIndex.validateIndexUrl(
                "https://ci.opencollab.dev/catalog.json",
            ),
        )
    }

    @Test
    fun rawGithubusercontentIsNotATrustedPublisherHost() {
        // ReleaseVerifier trusts github.com and objects.githubusercontent.com, but not
        // the raw.githubusercontent.com CDN host. An index published there is refused.
        val error = RemoteCatalogIndex.validateIndexUrl(
            "https://raw.githubusercontent.com/sassypotatoo/Mine-Host/main/engine-catalog.json",
        )
        assertTrue(error!!.contains("not a trusted publisher domain"))
    }

    @Test
    fun plainHttpIndexUrlIsRejected() {
        val error = RemoteCatalogIndex.validateIndexUrl(
            "http://raw.githubusercontent.com/sassypotatoo/Mine-Host/main/engine-catalog.json",
        )
        assertTrue(error!!.contains("HTTPS"))
    }

    @Test
    fun indexUrlOnUntrustedHostIsRejected() {
        val error = RemoteCatalogIndex.validateIndexUrl(
            "https://catalog.example-evil.dev/index.json",
        )
        assertTrue(error!!.contains("not a trusted publisher domain"))
    }

    @Test
    fun indexUrlWithCredentialsIsRejected() {
        val error = RemoteCatalogIndex.validateIndexUrl(
            "https://user:token@raw.githubusercontent.com/sassypotatoo/Mine-Host/main/index.json",
        )
        assertTrue(error!!.contains("credentials"))
    }

    @Test
    fun malformedIndexUrlIsRejected() {
        val error = RemoteCatalogIndex.validateIndexUrl("not a url at all")
        assertTrue(error!!.contains("not a valid URL"))
    }

    // ---- Cache freshness ----

    @Test
    fun cacheFreshnessWindow() {
        val now = 1_000_000_000_000L
        assertFalse(RemoteCatalogIndex.isCacheFresh(0L, now))
        assertFalse(RemoteCatalogIndex.isCacheFresh(-1L, now))
        assertTrue(RemoteCatalogIndex.isCacheFresh(now, now))
        assertTrue(RemoteCatalogIndex.isCacheFresh(now - 1L, now))
        assertTrue(RemoteCatalogIndex.isCacheFresh(now - RemoteCatalogIndex.CACHE_TTL_MILLIS + 1, now))
        assertFalse(RemoteCatalogIndex.isCacheFresh(now - RemoteCatalogIndex.CACHE_TTL_MILLIS, now))
        // A clock that jumped backwards must not keep a stale index alive forever.
        assertFalse(RemoteCatalogIndex.isCacheFresh(now + 10_000L, now))
    }

    // ---- Structural parsing ----

    @Test
    fun wellFormedIndexIsParsedInOrder() {
        val parsed = RemoteCatalogIndex.parseIndexBody(
            body(entry(id = "a"), entry(id = "b")),
        )
        assertEquals(listOf("a", "b"), parsed.entries.map { it.getString("id") })
        assertTrue(parsed.rejected.isEmpty())
    }

    @Test
    fun emptyOrMalformedBodiesAreRejected() {
        assertTrue(RemoteCatalogIndex.parseIndexBody(null).entries.isEmpty())
        assertTrue(RemoteCatalogIndex.parseIndexBody("").entries.isEmpty())
        assertTrue(RemoteCatalogIndex.parseIndexBody("   ").entries.isEmpty())
        assertTrue(RemoteCatalogIndex.parseIndexBody("not json").entries.isEmpty())
        assertTrue(
            RemoteCatalogIndex.parseIndexBody("{\"nothing\":true}").entries.isEmpty(),
        )
        val parsed = RemoteCatalogIndex.parseIndexBody("{}")
        assertTrue(parsed.entries.isEmpty())
        assertTrue(parsed.rejected.any { it.reason.contains("versions") })
    }

    @Test
    fun oversizedBodyIsRejected() {
        val oversized = "x".repeat(RemoteCatalogIndex.MAX_INDEX_BODY_BYTES + 1)
        val parsed = RemoteCatalogIndex.parseIndexBody(oversized)
        assertTrue(parsed.entries.isEmpty())
        assertTrue(parsed.rejected.any { it.reason.contains("exceeds") })
    }

    @Test
    fun entriesWithoutIdOrNonObjectEntriesAreRejectedIndividually() {
        val valid = JSONObject().apply { put("id", "keep-me") }
        val array = org.json.JSONArray().apply {
            put(JSONObject()) // no id
            put("a bare string")
            put(valid)
        }
        val parsed = RemoteCatalogIndex.parseIndexBody(
            JSONObject().apply { put("versions", array) }.toString(),
        )
        assertEquals(listOf("keep-me"), parsed.entries.map { it.optString("id") })
        assertEquals(2, parsed.rejected.size)
    }

    @Test
    fun duplicateIdsWithinIndexAreRejected() {
        val parsed = RemoteCatalogIndex.parseIndexBody(
            body(entry(id = "same"), entry(id = "same")),
        )
        assertEquals(listOf("same"), parsed.entries.map { it.getString("id") })
        assertEquals(1, parsed.rejected.size)
        assertTrue(parsed.rejected.first().reason.contains("Duplicate"))
    }

    @Test
    fun indexEntryCountIsCapped() {
        val many = (1..RemoteCatalogIndex.MAX_INDEX_ENTRIES + 10).map { entry(id = "id-$it") }
        val parsed = RemoteCatalogIndex.parseIndexBody(body(*many.toTypedArray()))
        assertEquals(RemoteCatalogIndex.MAX_INDEX_ENTRIES, parsed.entries.size)
        assertTrue(parsed.rejected.any { it.reason.contains("truncated") })
    }

    // ---- Artifact verification policy ----

    @Test
    fun entryWithValidSha256HasVerifiablePolicy() {
        assertTrue(RemoteCatalogIndex.hasVerifiableArtifactPolicy(entry()))
        assertTrue(
            RemoteCatalogIndex.hasVerifiableArtifactPolicy(entry(sha256 = "A".repeat(64))),
        )
    }

    @Test
    fun entryWithoutChecksumOrOfficialPolicyIsNotVerifiable() {
        assertFalse(RemoteCatalogIndex.hasVerifiableArtifactPolicy(entry(sha256 = null)))
        assertFalse(RemoteCatalogIndex.hasVerifiableArtifactPolicy(entry(sha256 = "")))
        assertFalse(RemoteCatalogIndex.hasVerifiableArtifactPolicy(entry(sha256 = "abc")))
        assertFalse(RemoteCatalogIndex.hasVerifiableArtifactPolicy(entry(sha256 = "z".repeat(64))))
    }

    @Test
    fun officialResolvedPoliciesRemainVerifiableWithoutChecksum() {
        assertTrue(
            RemoteCatalogIndex.hasVerifiableArtifactPolicy(
                entry(
                    engineId = "nukkit-mot",
                    sourceType = "JENKINS_BUILD",
                    downloadUrl = "https://motci.cn/job/Nukkit-MOT/job/master/1420/artifact/target/Nukkit-MOT-SNAPSHOT.jar",
                    sha256 = null,
                ),
            ),
        )
        assertTrue(
            RemoteCatalogIndex.hasVerifiableArtifactPolicy(
                entry(
                    engineId = "java_paper",
                    sourceType = "PAPER_API",
                    downloadUrl = "PLACEHOLDER",
                    sha256 = null,
                ),
            ),
        )
        assertTrue(
            RemoteCatalogIndex.hasVerifiableArtifactPolicy(
                entry(
                    engineId = "java_paper",
                    sourceType = "GITHUB_RELEASE",
                    downloadUrl = "https://papermc.io/api/v2/projects/paper/versions/1.20.4/builds/1/downloads/paper-1.20.4-499.jar",
                    sha256 = null,
                ),
            ),
        )
    }

    @Test
    fun officialPolicyDoesNotTransferToOtherEnginesOrHosts() {
        // Same Jenkins shape, wrong engine id.
        assertFalse(
            RemoteCatalogIndex.hasVerifiableArtifactPolicy(
                entry(
                    engineId = "bedrock_nukkit",
                    sourceType = "JENKINS_BUILD",
                    downloadUrl = "https://motci.cn/job/Nukkit-MOT/job/master/1420/artifact/target/Nukkit-MOT-SNAPSHOT.jar",
                    sha256 = null,
                ),
            ),
        )
        // Official engine id, but the artifact points somewhere else entirely.
        assertFalse(
            RemoteCatalogIndex.hasVerifiableArtifactPolicy(
                entry(
                    engineId = "nukkit-mot",
                    sourceType = "JENKINS_BUILD",
                    downloadUrl = "https://github.com/someone/else/releases/download/1/nukkit.jar",
                    sha256 = null,
                ),
            ),
        )
        // Paper engine id, but the artifact comes from an unrelated host.
        assertFalse(
            RemoteCatalogIndex.hasVerifiableArtifactPolicy(
                entry(
                    engineId = "java_paper",
                    sourceType = "GITHUB_RELEASE",
                    downloadUrl = "https://github.com/someone/paper/releases/download/1/paper.jar",
                    sha256 = null,
                ),
            ),
        )
    }
}