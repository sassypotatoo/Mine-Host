package com.example.ui.components

/** Result of mapping the square crop viewport back into source-image pixels. */
data class CropRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
)

data class CropTransform(
    val zoom: Float,
    val offsetX: Float,
    val offsetY: Float,
)

/**
 * Pure crop math ported from Anvil MC `CropImageView`: the square viewport is always fully
 * covered by the image (centre-crop), zoom >= 1, panning is clamped so no blank edge can be
 * cropped, and the visible square maps back to an in-bounds source rectangle.
 */
object CropGeometry {
    const val MIN_ZOOM = 1f
    const val MAX_ZOOM = 4f

    fun baseScale(viewportWidth: Float, viewportHeight: Float, imageWidth: Int, imageHeight: Int): Float {
        if (viewportWidth <= 0f || viewportHeight <= 0f || imageWidth <= 0 || imageHeight <= 0) return 1f
        return maxOf(viewportWidth / imageWidth, viewportHeight / imageHeight)
    }

    fun clampOffset(
        offsetX: Float,
        offsetY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
        zoom: Float,
    ): Pair<Float, Float> {
        val safeZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val scale = baseScale(viewportWidth, viewportHeight, imageWidth, imageHeight) * safeZoom
        val displayedWidth = imageWidth * scale
        val displayedHeight = imageHeight * scale
        val maxX = maxOf(0f, (displayedWidth - viewportWidth) / 2f)
        val maxY = maxOf(0f, (displayedHeight - viewportHeight) / 2f)
        return offsetX.coerceIn(-maxX, maxX) to offsetY.coerceIn(-maxY, maxY)
    }

    fun transform(
        currentZoom: Float,
        zoomChange: Float,
        panX: Float,
        panY: Float,
        centroidX: Float,
        centroidY: Float,
        offsetX: Float,
        offsetY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
    ): CropTransform {
        if (viewportWidth <= 0f || viewportHeight <= 0f || imageWidth <= 0 || imageHeight <= 0) {
            return CropTransform(currentZoom.coerceIn(MIN_ZOOM, MAX_ZOOM), offsetX, offsetY)
        }
        val safeCurrent = currentZoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val newZoom = (safeCurrent * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val ratio = newZoom / safeCurrent
        val centerX = viewportWidth / 2f
        val centerY = viewportHeight / 2f
        val unclampedX = centroidX + panX - centerX -
            (centroidX - centerX - offsetX) * ratio
        val unclampedY = centroidY + panY - centerY -
            (centroidY - centerY - offsetY) * ratio
        val (clampedX, clampedY) = clampOffset(
            offsetX = unclampedX,
            offsetY = unclampedY,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            zoom = newZoom,
        )
        return CropTransform(newZoom, clampedX, clampedY)
    }

    fun cropRect(
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Int,
        imageHeight: Int,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
    ): CropRect {
        if (viewportWidth <= 0f || viewportHeight <= 0f || imageWidth <= 0 || imageHeight <= 0) {
            return CropRect(0, 0, 1, 1)
        }
        val safeZoom = zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        val scale = baseScale(viewportWidth, viewportHeight, imageWidth, imageHeight) * safeZoom
        val centerX = viewportWidth / 2f
        val centerY = viewportHeight / 2f
        val sourceWidth = viewportWidth / scale
        val sourceHeight = viewportHeight / scale
        val rawLeft = imageWidth / 2f + (0f - centerX - offsetX) / scale
        val rawTop = imageHeight / 2f + (0f - centerY - offsetY) / scale
        val maxLeft = (imageWidth - sourceWidth).coerceAtLeast(0f)
        val maxTop = (imageHeight - sourceHeight).coerceAtLeast(0f)
        val clampedLeft = rawLeft.coerceIn(0f, maxLeft)
        val clampedTop = rawTop.coerceIn(0f, maxTop)

        val left = kotlin.math.floor(clampedLeft).toInt().coerceIn(0, (imageWidth - 1).coerceAtLeast(0))
        val top = kotlin.math.floor(clampedTop).toInt().coerceIn(0, (imageHeight - 1).coerceAtLeast(0))
        val right = kotlin.math.ceil(clampedLeft + sourceWidth).toInt().coerceIn(left + 1, imageWidth)
        val bottom = kotlin.math.ceil(clampedTop + sourceHeight).toInt().coerceIn(top + 1, imageHeight)
        return CropRect(
            left = left,
            top = top,
            width = right - left,
            height = bottom - top,
        )
    }
}
