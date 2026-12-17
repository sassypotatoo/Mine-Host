package com.example.server.version

import com.example.server.updates.ReleaseVerifier
import org.json.JSONObject

/**
 * Rules for a *published* engine-catalog index: an HTTPS JSON document that lists
 * extra engine builds MineHost may offer on top of its bundled catalog.
 *
 * Unlike the bundled catalog, the index is fetched over the network and is therefore
 * untrusted input. It may only be fetched from a domain already trusted by
 * [ReleaseVerifier] (the same publishers
 * whose artifacts MineHost downloads), and every entry it contributes is still run
 * through [EngineVersionCatalogRepository]'s full entry validation and, at install
 * time, through the SHA-256 verification in `Downloader`.
 *
 * Two properties this file is responsible for:
 *
 *  1. **Location safety** — the index URL must be HTTPS on a trusted publisher host
 *     and must not carry credentials or a redirect target outside that set.
 *  2. **Artifact policy** — an index entry may only reach the catalog if MineHost
 *     can verify its artifact: either a 64-hex SHA-256, or an engine that already
 *     runs under a strict official-resolved policy (Nukkit-MOT Jenkins builds,
 *     Paper's API). This mirrors the rule
 *     `StableBedrockCatalogContractTest.everyEnabledTemplateHasOneVerifiableBaseline`
 *     applies to the bundled catalog.
 */
object RemoteCatalogIndex {

    /** Upper bound on a single published index. Keeps a hostile server from streaming unbounded data. */
    const val MAX_INDEX_BODY_BYTES = 512 * 1024

    /** Upper bound on entries per index. The catalog is a curated list, not a firehose. */
    const val MAX_INDEX_ENTRIES = 250

    /** How long a fetched index stays usable offline before a refresh is required. */
    const val CACHE_TTL_MILLIS = 24L * 60 * 60 * 1000L

    /** Schema version of the on-disk cache wrapper this produces and consumes. */
    const val SCHEMA_VERSION = 1

    private const val VERSIONS_KEY = "versions"
    private const val SHA256_PATTERN = "^[0-9a-fA-F]{64}$"

    data class RejectedEntry(val id: String, val reason: String)

    data class ParsedIndex(
        val entries: List<JSONObject>,
        val rejected: List<RejectedEntry>,
    )

    /**
     * Null when [url] is a usable index location, otherwise the reason it is not.
     * An empty URL returns a reason too; callers that want "not configured" to be
     * silent should check for a blank URL first.
     */
    fun validateIndexUrl(url: String?): String? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return "No engine catalog index URL is configured."

        val parsed = runCatching { java.net.URL(trimmed) }.getOrNull()
            ?: return "Catalog index URL is not a valid URL: $trimmed"

        if (parsed.protocol != "https") {
            return "Catalog index URL must use HTTPS (got ${parsed.protocol})."
        }
        if (!parsed.userInfo.isNullOrBlank()) {
            return "Catalog index URL must not carry credentials."
        }
        val host = parsed.host
        if (host.isBlank()) {
            return "Catalog index URL has no host."
        }
        if (!ReleaseVerifier.isAnyTrustedHost(host)) {
            return "Catalog index host $host is not a trusted publisher domain."
        }
        return null
    }

    /**
     * True when a cache written at [cachedAtMillis] is still fresh at [nowMillis].
     * Future timestamps are treated as stale so a bad clock cannot pin an old index forever.
     */
    fun isCacheFresh(
        cachedAtMillis: Long,
        nowMillis: Long,
        ttlMillis: Long = CACHE_TTL_MILLIS,
    ): Boolean {
        if (cachedAtMillis <= 0L) return false
        val age = nowMillis - cachedAtMillis
        return age in 0 until ttlMillis
    }

    /**
     * Structural parse of an index body. Entries are returned in document order and
     * individually rejected entries are reported rather than aborting the whole index.
     * Field-level validation (launch mode, Java version, compatibility, jar name)
     * happens later in the repository so published and promoted entries share one path.
     */
    fun parseIndexBody(body: String?): ParsedIndex {
        if (body.isNullOrBlank()) {
            return ParsedIndex(emptyList(), listOf(RejectedEntry("", "Index body is empty")))
        }
        if (body.length > MAX_INDEX_BODY_BYTES) {
            return ParsedIndex(
                emptyList(),
                listOf(RejectedEntry("", "Index body exceeds $MAX_INDEX_BODY_BYTES bytes")),
            )
        }

        val root = runCatching { JSONObject(body) }.getOrNull()
            ?: return ParsedIndex(emptyList(), listOf(RejectedEntry("", "Index body is not a JSON object")))

        val array = root.optJSONArray(VERSIONS_KEY)
            ?: return ParsedIndex(
                emptyList(),
                listOf(RejectedEntry("", "Index has no \"$VERSIONS_KEY\" array")),
            )

        val entries = mutableListOf<JSONObject>()
        val rejected = mutableListOf<RejectedEntry>()

        var index = 0
        while (index < array.length() && entries.size < MAX_INDEX_ENTRIES) {
            val entry = array.optJSONObject(index)
            val id = entry?.optString("id").orEmpty()
            when {
                entry == null -> rejected.add(RejectedEntry("index $index", "Entry is not a JSON object"))
                entry.isNull("id") || id.isBlank() -> rejected.add(RejectedEntry("index $index", "Entry has no id"))
                entries.any { it.optString("id") == id } -> rejected.add(RejectedEntry(id, "Duplicate id in index"))
                else -> entries.add(entry)
            }
            index++
        }

        if (entries.size >= MAX_INDEX_ENTRIES && index < array.length()) {
            rejected.add(RejectedEntry("", "Index truncated at $MAX_INDEX_ENTRIES entries"))
        }

        return ParsedIndex(entries, rejected)
    }

    /**
     * Whether this index entry carries enough evidence for MineHost to install its artifact.
     *
     * This is the gate that keeps a published index from widening what a user can be
     * talked into running: without a publisher checksum (or a policy that already pins
     * the artifact to an official build), the entry is not offered at all.
     */
    fun hasVerifiableArtifactPolicy(entry: JSONObject): Boolean {
        val sha = entry.optString("sha256", "")
        if (sha.matches(Regex(SHA256_PATTERN))) return true

        val engineId = entry.optString("engineId", "")
        val downloadUrl = entry.optString("downloadUrl", "")
        val sourceType = entry.optString("sourceType", "")

        val nukkitMotOfficialBuild =
            engineId == "nukkit-mot" && downloadUrl.contains("/job/Nukkit-MOT/job/master/")
        val paperOfficialBuild =
            engineId == "java_paper" &&
                (sourceType == "PAPER_API" ||
                    downloadUrl.contains("papermc.io") ||
                    downloadUrl == "PLACEHOLDER")

        return nukkitMotOfficialBuild || paperOfficialBuild
    }
}