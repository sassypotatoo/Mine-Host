package com.example.server.version

import com.example.data.StorageResult
import com.example.server.updates.AtomicJsonFileStore
import org.json.JSONObject

/**
 * Crash-resistant store for the last successfully fetched engine-catalog index.
 *
 * The cache exists so a published index still contributes on a device that is
 * offline, and so the index is fetched at most once per [RemoteCatalogIndex.CACHE_TTL_MILLIS].
 * It is a cache of *published* data only: locally promoted catalog entries live in a
 * different store and are never written here, so refreshing an index can never
 * overwrite or remove a build a user (or the verification workflow) promoted.
 */
class RemoteCatalogIndexCache(private val store: AtomicJsonFileStore) {

    data class Snapshot(
        val fetchedAtMillis: Long,
        val indexUrl: String,
        val body: String,
    )

    /** The cached body, or null when there is no usable cache. Never throws. */
    fun read(): Snapshot? {
        val raw = when (val result = store.loadRaw()) {
            is StorageResult.Success -> result.value
            is StorageResult.Recovered -> result.value
            is StorageResult.Missing,
            is StorageResult.Corrupt,
            is StorageResult.Failure,
            -> return null
        }
        return runCatching { decode(raw) }.getOrNull()
    }

    /** Persists [body] with its fetch time. Save failures are non-fatal to the caller. */
    fun write(indexUrl: String, fetchedAtMillis: Long, body: String) {
        val wrapper = JSONObject().apply {
            put("schemaVersion", RemoteCatalogIndex.SCHEMA_VERSION)
            put("indexUrl", indexUrl)
            put("fetchedAtMillis", fetchedAtMillis)
            put("body", body)
        }
        runCatching { store.save(wrapper.toString()) }
    }

    private fun decode(raw: String): Snapshot? {
        val root = JSONObject(raw)
        if (root.optInt("schemaVersion", -1) != RemoteCatalogIndex.SCHEMA_VERSION) return null
        val body = root.optString("body")
        if (body.isBlank()) return null
        return Snapshot(
            fetchedAtMillis = root.optLong("fetchedAtMillis", 0L),
            indexUrl = root.optString("indexUrl", ""),
            body = body,
        )
    }
}