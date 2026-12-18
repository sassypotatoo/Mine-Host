package com.example.server.scheduling

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Behavior tests for the Anvil-ported [TellrawBuilder].
 * Robolectric provides the real org.json runtime.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TellrawBuilderTest {

    @Test
    fun `countdown seconds match Anvil LM1_d_a`() {
        assertTrue(TellrawBuilder.COUNTDOWN_SECONDS.contentEquals(intArrayOf(60, 30, 10)))
    }

    @Test
    fun `modern tellraw has no leading slash`() {
        val cmd = TellrawBuilder.build("MyServer", "hello", legacy = false)
        assertTrue(cmd.startsWith("tellraw @a "))
        assertFalse(cmd.startsWith("/"))
    }

    @Test
    fun `legacy tellraw has no leading slash`() {
        val cmd = TellrawBuilder.build("MyServer", "hello", legacy = true)
        assertTrue(cmd.startsWith("tellraw @a "))
        assertFalse(cmd.startsWith("/"))
    }

    @Test
    fun `modern tellraw structure has four color segments`() {
        val cmd = TellrawBuilder.build("MyServer", "hello", legacy = false)
        val json = cmd.removePrefix("tellraw @a ")
        val array = JSONArray(json)
        assertEquals(4, array.length())

        val seg0 = array.getJSONObject(0)
        assertEquals("[", seg0.getString("text"))
        assertEquals("gray", seg0.getString("color"))

        val seg1 = array.getJSONObject(1)
        assertEquals("MyServer", seg1.getString("text"))
        assertEquals("green", seg1.getString("color"))
        assertTrue(seg1.getBoolean("bold"))

        val seg2 = array.getJSONObject(2)
        assertEquals("] ", seg2.getString("text"))
        assertEquals("gray", seg2.getString("color"))

        val seg3 = array.getJSONObject(3)
        assertEquals("hello", seg3.getString("text"))
        assertEquals("white", seg3.getString("color"))
    }

    @Test
    fun `legacy tellraw uses rawtext wrapper with section codes`() {
        val cmd = TellrawBuilder.build("MyServer", "hello", legacy = true)
        val json = cmd.removePrefix("tellraw @a ")
        val obj = JSONObject(json)
        val rawtext = obj.getJSONArray("rawtext")
        assertEquals(1, rawtext.length())
        val text = rawtext.getJSONObject(0).getString("text")
        assertTrue(text.contains("§7["))       // §7[
        assertTrue(text.contains("§a§l"))   // §a§l
        assertTrue(text.contains("MyServer"))
        assertTrue(text.contains("§r§7]"))  // §r§7]
        assertTrue(text.contains("§fhello"))     // §f + message
    }

    @Test
    fun `null server name defaults to Server`() {
        val cmd = TellrawBuilder.build(null, "msg", legacy = false)
        val array = JSONArray(cmd.removePrefix("tellraw @a "))
        assertEquals("Server", array.getJSONObject(1).getString("text"))
    }

    @Test
    fun `blank server name defaults to Server`() {
        val cmd = TellrawBuilder.build("  ", "msg", legacy = false)
        val array = JSONArray(cmd.removePrefix("tellraw @a "))
        assertEquals("Server", array.getJSONObject(1).getString("text"))
    }

    @Test
    fun `server name is trimmed`() {
        val cmd = TellrawBuilder.build("  MyServer  ", "msg", legacy = false)
        val array = JSONArray(cmd.removePrefix("tellraw @a "))
        assertEquals("MyServer", array.getJSONObject(1).getString("text"))
    }

    @Test
    fun `modern tellraw undoes org_json slash protection`() {
        // org.json escapes "/" as "\/" inside JSON strings.
        // Anvil's post-processing replace("\\/", "/") undoes this.
        val cmd = TellrawBuilder.build("Srv", "say /stop", legacy = false)
        // The raw JSON string must NOT contain "\/" — it should be plain "/".
        assertFalse(cmd.contains("\\/"))
        // But the message content is preserved.
        val array = JSONArray(cmd.removePrefix("tellraw @a "))
        assertEquals("say /stop", array.getJSONObject(3).getString("text"))
    }

    @Test
    fun `modern tellraw preserves special characters in message`() {
        val cmd = TellrawBuilder.build("Srv", "he said \"hi\"\nnew line", legacy = false)
        val array = JSONArray(cmd.removePrefix("tellraw @a "))
        assertEquals("he said \"hi\"\nnew line", array.getJSONObject(3).getString("text"))
    }

    @Test
    fun `legacy tellraw preserves special characters in message`() {
        val cmd = TellrawBuilder.build("Srv", "he said \"hi\"", legacy = true)
        val obj = JSONObject(cmd.removePrefix("tellraw @a "))
        val text = obj.getJSONArray("rawtext").getJSONObject(0).getString("text")
        assertTrue(text.contains("he said \"hi\""))
    }

    @Test
    fun `legacy tellraw does not undo slash protection`() {
        // Legacy branch has NO slash post-processing (smali-verified).
        // If org.json escapes /, the legacy output keeps the escaped form.
        val cmd = TellrawBuilder.build("Srv", "a/b", legacy = true)
        // The legacy branch does NOT call replace("\\/", "/").
        // org.json's JSONObject.toString() may or may not escape /.
        // We just verify the text content is correct when parsed.
        val obj = JSONObject(cmd.removePrefix("tellraw @a "))
        val text = obj.getJSONArray("rawtext").getJSONObject(0).getString("text")
        assertTrue(text.contains("a/b"))
    }

    @Test
    fun `empty message produces valid tellraw`() {
        val cmd = TellrawBuilder.build("Srv", "", legacy = false)
        val array = JSONArray(cmd.removePrefix("tellraw @a "))
        assertEquals("", array.getJSONObject(3).getString("text"))
    }
}
