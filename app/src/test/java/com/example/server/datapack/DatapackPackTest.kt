package com.example.server.datapack

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assert.fail
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatapackPackTest {

    @Test fun welcomePackMetaIsValidAndSerializable() {
        val meta = Datapacks.welcomePackMeta()
        assertEquals(DatapackPackMeta.FORMAT_1_20_5, meta.packFormat)
        assertEquals(DatapackPackMeta.FORMAT_1_20_5, meta.minFormat)
        assertEquals(DatapackPackMeta.MAX_SUPPORTED_FORMAT, meta.maxFormat)
        assertEquals("MineHost First-Join Dialog", meta.description)
        val json = meta.toJson()
        val pack = JSONObject(json).getJSONObject("pack")
        assertEquals(80, pack.getInt("pack_format"))
        assertEquals(80, pack.getInt("min_format"))
        assertEquals(9999, pack.getInt("max_format"))
        assertEquals("MineHost First-Join Dialog", pack.getString("description"))
    }

    @Test fun packMetaRejectsOutOfRangeFormats() {
        expectIllegal { DatapackPackMeta(0, 1, 9999, "x") }
        expectIllegal { DatapackPackMeta(10000, 1, 9999, "x") }
    }

    @Test fun packMetaRejectsUnorderedWindow() {
        expectIllegal { DatapackPackMeta(80, 90, 9999, "x") } // min > pack
        expectIllegal { DatapackPackMeta(80, 1, 70, "x") }   // pack > max
    }

    @Test fun managedFileNameRecognisesZipsAndDisabled() {
        assertTrue(Datapacks.isManagedFileName("pack.zip"))
        assertTrue(Datapacks.isManagedFileName("pack.disabled"))
        assertFalse(Datapacks.isManagedFileName("pack.txt"))
        assertFalse(Datapacks.isManagedFileName("pack.mcmeta"))
    }

    @Test fun entryDisplayNameStripsSuffixes() {
        assertEquals("Welcome", DatapackEntry("MineHostWelcome.zip", 0, true, 0).displayName)
        assertEquals("Welcome", DatapackEntry("MineHostWelcome.zip.disabled", 0, false, 0).displayName)
        assertEquals("weird.name", DatapackEntry("weird.name.zip", 0, true, 0).displayName)
    }

    private fun expectIllegal(block: () -> Unit) {
        try {
            block()
            fail("Expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }
}
