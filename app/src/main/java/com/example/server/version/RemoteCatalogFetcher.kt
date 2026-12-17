package com.example.server.version

import com.example.server.updates.ReleaseVerifier
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * HTTPS fetch for a published engine-catalog index.
 *
 * Redirects are followed manually and the host is re-checked at every hop, the same
 * policy [ReleaseVerifier.verify] applies to engine artifacts: a redirect must never
 * move the request off a trusted publisher domain. The response body is read with a
 * hard cap so a hostile server cannot stream unbounded data into the device.
 *
 * This function never throws; a failure comes back as [Result.failure] so a network
 * problem degrades to "keep using the cached index" instead of failing an update check.
 */
object RemoteCatalogFetcher {

    const val DEFAULT_TIMEOUT_MS = 10_000
    private const val MAX_REDIRECTS = 3
    private const val USER_AGENT = "MineHost-Engine-Catalog/1.0"

    private val defaultClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .callTimeout(DEFAULT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .connectTimeout(DEFAULT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(DEFAULT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .build()
    }

    suspend fun fetch(
        url: String,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching { fetchBlocking(url, timeoutMs) }
    }

    private fun fetchBlocking(url: String, timeoutMs: Int): String {
        val client = clientFor(timeoutMs)
        var currentUrl = url
        var redirects = 0

        while (redirects <= MAX_REDIRECTS) {
            val parsed = java.net.URL(currentUrl)
            if (parsed.protocol != "https") {
                throw IOException("Catalog index request left HTTPS at $currentUrl")
            }
            if (!ReleaseVerifier.isAnyTrustedHost(parsed.host)) {
                throw IOException(
                    "Catalog index host ${parsed.host} is not a trusted publisher domain",
                )
            }

            val request = Request.Builder()
                .url(currentUrl)
                .header("Accept", "application/json")
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code in 300..399) {
                    val location = response.header("Location")
                        ?: throw IOException("Catalog index redirect is missing a Location header")
                    val next = java.net.URL(parsed, location).toString()
                    if (next == currentUrl) {
                        throw IOException("Catalog index redirect loop at $currentUrl")
                    }
                    currentUrl = next
                    redirects++
                    return@use
                }

                if (!response.isSuccessful) {
                    throw IOException("Catalog index request failed with HTTP ${response.code}")
                }

                val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                if (contentType.contains("text/html")) {
                    throw IOException("Catalog index returned an HTML page instead of JSON")
                }

                val body = response.body
                    ?: throw IOException("Catalog index response has no body")
                return readCapped(body.byteStream())
            }
        }

        throw IOException("Too many catalog index redirects")
    }

    private fun clientFor(timeoutMs: Int): OkHttpClient {
        val clamped = timeoutMs.coerceIn(1_000, 60_000)
        if (clamped == DEFAULT_TIMEOUT_MS) return defaultClient
        val unit = TimeUnit.MILLISECONDS
        return defaultClient.newBuilder()
            .callTimeout(clamped.toLong(), unit)
            .connectTimeout(clamped.toLong(), unit)
            .readTimeout(clamped.toLong(), unit)
            .build()
    }

    private fun readCapped(stream: java.io.InputStream): String {
        val buffer = ByteArrayOutputStream(64 * 1024)
        val chunk = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(chunk)
            if (read < 0) break
            total += read
            if (total > RemoteCatalogIndex.MAX_INDEX_BODY_BYTES) {
                throw IOException("Catalog index exceeds ${RemoteCatalogIndex.MAX_INDEX_BODY_BYTES} bytes")
            }
            buffer.write(chunk, 0, read)
        }
        return buffer.toString(Charsets.UTF_8.name())
    }
}