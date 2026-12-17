package com.example.server.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * NetherNet probe unit tests. The pure request/parse helpers are covered directly; the
 * live socket probe is not exercised here because no NetherNet server can be started in
 * a unit test JHVM — it is covered by CI compile + the shared wire-up path.
 */
@RunWith(RobolectricTestRunner::class)
class NetherNetHttpProbeTest {

    @Test
    fun hostHeaderWrapsIpv6InBrackets() {
        assertEquals("[::1]:19132", NetherNetHttpProbe.formatHostHeader("::1", 19132))
        assertEquals("[::1]:19132", NetherNetHttpProbe.formatHostHeader("[::1]", 19132))
        assertEquals("127.0.0.1:19132", NetherNetHttpProbe.formatHostHeader("127.0.0.1", 19132))
        assertEquals("bedrock.example:19132", NetherNetHttpProbe.formatHostHeader("bedrock.example", 19132))
    }

    @Test
    fun requestIsHttpGetJoinWithClose() {
        val request = String(NetherNetHttpProbe.buildRequestBytes("127.0.0.1", 19132), Charsets.US_ASCII)
        assertEquals(
            "GET /v1/join HTTP/1.1\r\nHost: 127.0.0.1:19132\r\nConnection: close\r\n\r\n",
            request,
        )
    }

    @Test
    fun requestUsesBracketedHostForIpv6() {
        val request = String(NetherNetHttpProbe.buildRequestBytes("::1", 19132), Charsets.US_ASCII)
        assertTrue(request, request.contains("Host: [::1]:19132\r\n"))
    }

    @Test
    fun parseHttpResponseSplitsStatusLineHeadersAndBody() {
        val raw = "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: 7\r\n\r\n{\"a\":1}"
        val response = NetherNetHttpProbe.parseHttpResponse(raw)
        assertNotNull(response)
        assertEquals(200, response!!.statusCode)
        assertEquals("{\"a\":1}", response.body)
    }

    @Test
    fun parseHttpResponseToleratesBareNewlines() {
        val response = NetherNetHttpProbe.parseHttpResponse("HTTP/1.1 200 OK\nContent-Length: 4\n\n{\"a\"")
        assertNotNull(response)
        assertEquals(200, response!!.statusCode)
        assertEquals("{\"a\"", response.body)
    }

    @Test
    fun parseHttpResponseRejectsNonHttp() {
        assertNull(NetherNetHttpProbe.parseHttpResponse("BEDROCK NUKKIT 1.2.3\r\n\r\n{}"))
    }

    @Test
    fun parseHttpResponseRejectsBlank() {
        assertNull(NetherNetHttpProbe.parseHttpResponse("   "))
    }

    @Test
    fun parseJoinJsonExtractsNetherNetFields() {
        val body = """{"status":"available","dataVersion":7,"transportLayer":2,"connection":4}"""
        val result = NetherNetHttpProbe.parseJoinJson(body)
        assertTrue(result.responded)
        assertEquals(7, result.dataVersion)
        assertEquals(2, result.transportLayer)
        assertEquals(4, result.connection)
        assertEquals("available", result.status)
    }

    @Test
    fun parseJoinJsonToleratesMissingOptionalFields() {
        val result = NetherNetHttpProbe.parseJoinJson("""{"dataVersion":7}""")
        assertTrue(result.responded)
        assertEquals(7, result.dataVersion)
        assertNull(result.transportLayer)
        assertNull(result.connection)
        assertNull(result.status)
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseJoinJsonRejectsMissingDataVersion() {
        NetherNetHttpProbe.parseJoinJson("""{"transportLayer":2,"connection":4}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseJoinJsonRejectsBlankBody() {
        NetherNetHttpProbe.parseJoinJson("   ")
    }

    @Test
    fun parseJoinJsonRejectsNegativeDataVersion() {
        try {
            NetherNetHttpProbe.parseJoinJson("""{"dataVersion":-1}""")
        } catch (expected: IllegalArgumentException) {
            return
        }
        throw AssertionError("expected IllegalArgumentException for a negative dataVersion")
    }
}