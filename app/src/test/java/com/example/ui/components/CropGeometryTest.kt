package com.example.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CropGeometryTest {

    @Test
    fun baseScaleCoversSquareViewport() {
        // A wide image fit into a square viewport must fill the height, cropping the sides.
        val scale = CropGeometry.baseScale(100f, 100f, 400, 200)
        assertEquals(0.5f, scale, 0.0001f)
        assertEquals(200f, 400 * scale, 0.01f)
        assertEquals(100f, 200 * scale, 0.01f)
    }

    @Test
    fun clampOffsetAllowsNoBlankEdges() {
        // 400x200 image in a 100x100 viewport at zoom 1: max horizontal pan is 50.
        val (x, y) = CropGeometry.clampOffset(
            offsetX = 500f,
            offsetY = -500f,
            viewportWidth = 100f,
            viewportHeight = 100f,
            imageWidth = 400,
            imageHeight = 200,
            zoom = 1f,
        )
        assertEquals(50f, x, 0.001f)
        assertEquals(0f, y, 0.001f)
    }

    @Test
    fun transformClampsZoomRange() {
        val zoomOut = CropGeometry.transform(
            currentZoom = 1f,
            zoomChange = 0.2f,
            panX = 0f,
            panY = 0f,
            centroidX = 50f,
            centroidY = 50f,
            offsetX = 0f,
            offsetY = 0f,
            viewportWidth = 100f,
            viewportHeight = 100f,
            imageWidth = 200,
            imageHeight = 200,
        )
        assertEquals(CropGeometry.MIN_ZOOM, zoomOut.zoom, 0.0001f)

        val zoomIn = CropGeometry.transform(
            currentZoom = 3f,
            zoomChange = 10f,
            panX = 0f,
            panY = 0f,
            centroidX = 50f,
            centroidY = 50f,
            offsetX = 0f,
            offsetY = 0f,
            viewportWidth = 100f,
            viewportHeight = 100f,
            imageWidth = 200,
            imageHeight = 200,
        )
        assertEquals(CropGeometry.MAX_ZOOM, zoomIn.zoom, 0.0001f)
    }

    @Test
    fun cropRectAtBaseZoomIsCenteredAndInBounds() {
        val rect = CropGeometry.cropRect(
            viewportWidth = 100f,
            viewportHeight = 100f,
            imageWidth = 400,
            imageHeight = 200,
            zoom = 1f,
            offsetX = 0f,
            offsetY = 0f,
        )
        // Square viewport shows 200x200 of the 400x200 source, centered horizontally.
        assertEquals(100, rect.left)
        assertEquals(0, rect.top)
        assertEquals(200, rect.width)
        assertEquals(200, rect.height)
    }

    @Test
    fun cropRectStaysInsideSourceWhenPannedToEdge() {
        val rect = CropGeometry.cropRect(
            viewportWidth = 100f,
            viewportHeight = 100f,
            imageWidth = 300,
            imageHeight = 300,
            zoom = 2f,
            offsetX = 500f,
            offsetY = -500f,
        )
        assertTrue(rect.left >= 0)
        assertTrue(rect.top >= 0)
        assertTrue(rect.left + rect.width <= 300)
        assertTrue(rect.top + rect.height <= 300)
        assertEquals(150, rect.width)
        assertEquals(150, rect.height)
    }
}
