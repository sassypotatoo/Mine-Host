package com.example.ui.screens.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapViewerPresentationTest {
    @Test
    fun stringsMatchRecoveredResources() {
        assertEquals("Live world map", MapViewerPresentation.TITLE)
        assertEquals("Couldn't load the map. Make sure the server is running.", MapViewerPresentation.LOAD_ERROR)
        assertEquals("No Wi-Fi connection found.", MapViewerPresentation.NO_NETWORK)
        assertEquals("Retry", MapViewerPresentation.RETRY)
        assertEquals("Reload", MapViewerPresentation.RELOAD)
    }

    @Test
    fun titleFallsBackWhenServerNameMissingOrBlank() {
        assertEquals("Live world map", MapViewerPresentation.title(null))
        assertEquals("Live world map", MapViewerPresentation.title(""))
        assertEquals("Live world map", MapViewerPresentation.title("   "))
        assertEquals("Survival World", MapViewerPresentation.title("Survival World"))
    }

    @Test
    fun sanitizeHostDropsUnusableSentinels() {
        assertNull(MapViewerPresentation.sanitizeHost(null))
        assertNull(MapViewerPresentation.sanitizeHost(""))
        assertNull(MapViewerPresentation.sanitizeHost("   "))
        assertNull(MapViewerPresentation.sanitizeHost("0.0.0.0"))
        assertNull(MapViewerPresentation.sanitizeHost("Unknown"))
        assertNull(MapViewerPresentation.sanitizeHost("Not connected"))
        assertEquals("192.168.1.5", MapViewerPresentation.sanitizeHost(" 192.168.1.5 "))
    }

    @Test
    fun resolveUrlBuildsDefaultSquaremapAddress() {
        assertEquals(
            "http://192.168.1.5:8080?show_sidebar=false&show_link_button=false&show_controls=false",
            MapViewerPresentation.resolveUrl("192.168.1.5", null, hideCoordinates = false),
        )
        assertEquals(
            "http://192.168.1.5:8080?show_sidebar=false&show_link_button=false&show_controls=false&show_coordinates=false",
            MapViewerPresentation.resolveUrl("192.168.1.5", null, hideCoordinates = true),
        )
    }

    @Test
    fun resolveUrlHonorsSavedOverrideAndNormalizesScheme() {
        assertEquals(
            "http://example.com:9090/map",
            MapViewerPresentation.resolveUrl("192.168.1.5", " example.com:9090/map ", hideCoordinates = true),
        )
        assertEquals(
            "https://maps.example.com",
            MapViewerPresentation.resolveUrl(null, "https://maps.example.com", hideCoordinates = false),
        )
    }

    @Test
    fun resolveUrlFallsBackWhenOverrideBlankOrHostUnusable() {
        assertNull(MapViewerPresentation.resolveUrl("0.0.0.0", "   ", hideCoordinates = false))
        assertNull(MapViewerPresentation.resolveUrl("Not connected", "", hideCoordinates = true))
        assertEquals(
            "http://10.0.0.7:8080?show_sidebar=false&show_link_button=false&show_controls=false",
            MapViewerPresentation.resolveUrl("10.0.0.7", "  ", hideCoordinates = false),
        )
    }

    @Test
    fun pregenUrlAlwaysHidesCoordinates() {
        assertEquals(
            "http://192.168.1.5:8080?show_sidebar=false&show_link_button=false&show_controls=false&show_coordinates=false",
            MapViewerPresentation.pregenUrl("192.168.1.5"),
        )
        assertNull(MapViewerPresentation.pregenUrl("Unknown"))
        assertNull(MapViewerPresentation.pregenUrl(null))
    }
}
