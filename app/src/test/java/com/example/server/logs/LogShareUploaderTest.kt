package com.example.server.logs

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LogShareUploaderTest {

    private class FakeTransport(
        private val response: LogShareUploader.HttpResponse,
    ) : LogShareUploader.HttpTransport {
        var lastUrl: String? = null
        var lastBody: String? = null
        var lastTimeout: Int? = null
        var calls: Int = 0

        override fun postJson(url: String, body: String, timeoutMs: Int): LogShareUploader.HttpResponse {
            calls++
            lastUrl = url
            lastBody = body
            lastTimeout = timeoutMs
            return response
        }
    }

    @Test
    fun buildRequestBodyMatchesRecoveredSchema() {
        val body = LogShareUploader.buildRequestBody(listOf("[10:00:00] INFO ready", "WARN low"), "1.0")
        val json = JSONObject(body)
        assertEquals("[10:00:00] INFO ready\nWARN low", json.getString("content"))
        assertEquals("anvil-mc", json.getString("source"))
        val metadata = json.getJSONArray("metadata")
        assertEquals(2, metadata.length())
        val appName = metadata.getJSONObject(0)
        assertEquals("app_name", appName.getString("key"))
        assertEquals("ANVIL-MC.com", appName.getString("value"))
        assertEquals("Application", appName.getString("label"))
        assertTrue(appName.getBoolean("visible"))
        val version = metadata.getJSONObject(1)
        assertEquals("app_version", version.getString("key"))
        assertEquals("1.0", version.getString("value"))
    }

    @Test
    fun parseUrlReadsOnlyRealUrls() {
        assertEquals("https://mclo.gs/abc123", LogShareUploader.parseUrl("{\"success\":true,\"url\":\"https://mclo.gs/abc123\"}"))
        assertNull(LogShareUploader.parseUrl("{\"success\":true}"))
        assertNull(LogShareUploader.parseUrl("{\"url\":\"\"}"))
        assertNull(LogShareUploader.parseUrl("{\"url\":\"not-a-url\"}"))
        assertNull(LogShareUploader.parseUrl("broken"))
    }

    @Test
    fun uploadEmptyLogsFailsWithoutCallingTransport() = runTest {
        val transport = FakeTransport(LogShareUploader.HttpResponse(200, "{}"))
        val uploader = LogShareUploader(appVersion = "1.0", transport = transport, ioDispatcher = Dispatchers.Unconfined)
        val result = uploader.upload(emptyList())
        assertTrue(result.isFailure)
        assertEquals("No logs to share", result.exceptionOrNull()?.message)
        assertEquals(0, transport.calls)
    }

    @Test
    fun uploadSuccessPostsJsonAndReturnsUrl() = runTest {
        val transport = FakeTransport(LogShareUploader.HttpResponse(200, "{\"success\":true,\"url\":\"https://mclo.gs/xyz\"}"))
        val uploader = LogShareUploader(appVersion = "2.0", transport = transport, ioDispatcher = Dispatchers.Unconfined)
        val result = uploader.upload(listOf("line one", "line two"))
        assertTrue(result.isSuccess)
        assertEquals("https://mclo.gs/xyz", result.getOrNull())
        assertEquals(LogShareUploader.DEFAULT_ENDPOINT, transport.lastUrl)
        assertEquals(LogShareUploader.TIMEOUT_MS, transport.lastTimeout)
        val sent = JSONObject(transport.lastBody ?: "")
        assertEquals("line one\nline two", sent.getString("content"))
    }

    @Test
    fun uploadReportsServerErrorAndMissingUrl() = runTest {
        val errorTransport = FakeTransport(LogShareUploader.HttpResponse(500, "oops"))
        val errorUploader = LogShareUploader(appVersion = "1.0", transport = errorTransport, ioDispatcher = Dispatchers.Unconfined)
        val errorResult = errorUploader.upload(listOf("line"))
        assertTrue(errorResult.isFailure)
        assertEquals("Server returned 500", errorResult.exceptionOrNull()?.message)

        val missingTransport = FakeTransport(LogShareUploader.HttpResponse(200, "{\"success\":true}"))
        val missingUploader = LogShareUploader(appVersion = "1.0", transport = missingTransport, ioDispatcher = Dispatchers.Unconfined)
        val missingResult = missingUploader.upload(listOf("line"))
        assertTrue(missingResult.isFailure)
        assertEquals("Missing URL in response", missingResult.exceptionOrNull()?.message)
        assertFalse(missingResult.isSuccess)
    }
}
