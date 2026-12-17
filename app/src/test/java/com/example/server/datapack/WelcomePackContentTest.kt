package com.example.server.datapack

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.charset.Charset

@RunWith(RobolectricTestRunner::class)
class WelcomePackContentTest {

    @Test fun welcomePackContainsAllExpectedEntries() {
        val content = WelcomePackContent()
        val entries = content.entries().associateBy { it.name }
        assertEquals(4, entries.size)
        assertTrue(entries.containsKey("pack.mcmeta"))
        assertTrue(entries.containsKey("data/minehost/function/welcome.mcfunction"))
        assertTrue(entries.containsKey("data/minehost/tags/function/welcome.json"))
        assertTrue(entries.containsKey("README.txt"))
    }

    @Test fun packMcMetaDeclaresPackFormat80() {
        val content = WelcomePackContent()
        val meta = String(content.entries().first { it.name == "pack.mcmeta" }.bytes, Charset.defaultCharset())
        val pack = JSONObject(meta).getJSONObject("pack")
        assertEquals(80, pack.getInt("pack_format"))
        assertEquals(80, pack.getInt("min_format"))
        assertEquals(9999, pack.getInt("max_format"))
    }

    @Test fun welcomeFunctionContainsGreetingAndBread() {
        val content = WelcomePackContent()
        val fn = String(content.entries().first { it.name == "data/minehost/function/welcome.mcfunction" }.bytes, Charset.defaultCharset())
        assertTrue(fn.contains("Welcome to your own server!"))
        assertTrue(fn.contains("give @a minecraft:bread 8"))
    }
}
