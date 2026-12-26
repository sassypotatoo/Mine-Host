package com.example.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerIconPresetsTest {

    @Test
    fun forIndexWrapsAndDefaultsToFirstPreset() {
        assertEquals(0, ServerIconPresets.forIndex(null).index)
        assertEquals(ServerIconPresets.forIndex(0), ServerIconPresets.forIndex(ServerIconPresets.all.size))
        assertEquals(ServerIconPresets.forIndex(1), ServerIconPresets.forIndex(-(ServerIconPresets.all.size - 1)))
    }

    @Test
    fun everyPresetIndexIsSelectableAndUnique() {
        val indices = ServerIconPresets.all.map { it.index }
        assertEquals(ServerIconPresets.all.size, indices.distinct().size)
        ServerIconPresets.all.forEach { preset ->
            assertEquals(preset, ServerIconPresets.forIndex(preset.index))
        }
    }

    @Test
    fun onlyYourImageStyleIsAnImageStyle() {
        assertTrue(ServerIconPresets.isImageStyle(ServerIconPresets.STYLE_YOUR_IMAGE))
        assertFalse(ServerIconPresets.isImageStyle(ServerIconPresets.STYLE_INITIALS))
        assertFalse(ServerIconPresets.isImageStyle(ServerIconPresets.STYLE_LANDSCAPE))
        assertFalse(ServerIconPresets.isImageStyle(ServerIconPresets.STYLE_PRESET))
        assertFalse(ServerIconPresets.isImageStyle(null))
    }
}
