package com.example.server.logs

import com.example.BuildConfig
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * MineHost port of Anvil's mclo.gs uploader (LV1/H + LV1/G): POSTs the console text to
 * https://api.mclo.gs/1/log with 15s connect/read timeouts, parses `url` from the JSON
 * response, and surfaces real failure messages instead of faking success.
 */
class LogShareUploader(
    private val endpoint: String = DEFAULT_ENDPOINT,
    private val appVersion: String = runCatching { BuildConfig.VERSION_NAME }.getOrDefault("unknown"),
    private val transport: HttpTransport = UrlConnectionTransport(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    interface HttpTransport {
        fun postJson(url: String, body: String, timeoutMs: Int): HttpResponse
    }

    data class HttpResponse(val code: Int, val body: String)

    suspend fun upload(lines: List<String>): Result<String> = withContext(ioDispatcher) {
        runCatching {
            if (lines.isEmpty()) error("No logs to share")
            val body = buildRequestBody(lines, appVersion)
            val response = transport.postJson(endpoint, body, TIMEOUT_MS)
            if (response.code !in 200..299) error("Server returned ${response.code}")
            parseUrl(response.body) ?: error("Missing URL in response")
        }
    }

    class UrlConnectionTransport : HttpTransport {
        override fun postJson(url: String, body: String, timeoutMs: Int): HttpResponse {
            val connection = (URL(url).openConnection() as HttpURLConnection)
            try {
                connection.requestMethod = "POST"
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true
                connection.connectTimeout = timeoutMs
                connection.readTimeout = timeoutMs
                connection.outputStream.use { stream ->
                    stream.write(body.toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                return HttpResponse(code, text)
            } catch (error: IOException) {
                throw error
            } finally {
                connection.disconnect()
            }
        }
    }

    companion object {
        const val DEFAULT_ENDPOINT = "https://api.mclo.gs/1/log"
        const val TIMEOUT_MS = 15_000

        /** Recovered metadata shape: key/value/label/visible entries. */
        fun buildRequestBody(lines: List<String>, appVersion: String): String {
            val metadata = JSONArray()
            metadata.put(
                JSONObject()
                    .put("key", "app_name")
                    .put("value", "ANVIL-MC.com")
                    .put("label", "Application")
                    .put("visible", true),
            )
            metadata.put(
                JSONObject()
                    .put("key", "app_version")
                    .put("value", appVersion)
                    .put("label", "Version")
                    .put("visible", true),
            )
            return JSONObject()
                .put("content", lines.joinToString("\n"))
                .put("source", "anvil-mc")
                .put("metadata", metadata)
                .toString()
        }

        fun parseUrl(responseBody: String): String? {
            return runCatching {
                val json = JSONObject(responseBody)
                if (!json.has("url")) return null
                val url = json.optString("url", "").trim()
                if (url.isEmpty() || !url.startsWith("https://mclo.gs/")) null else url
            }.getOrNull()
        }
    }
}
