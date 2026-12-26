package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

private const val MAX_CROP_DECODE_DIMENSION = 2048
private const val MAX_CROP_OUTPUT_SIZE = 512

/**
 * Holds the pan/zoom transform of a [CropImageView] and the measured square viewport.
 * Gesture math is delegated to the pure [CropGeometry] so it can be unit tested.
 */
@Stable
class CropImageState {
    var zoom by mutableStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var viewportSize by mutableStateOf(IntSize.Zero)
        private set
    private var imageWidth: Int = 0
    private var imageHeight: Int = 0

    fun bindImage(width: Int, height: Int) {
        if (imageWidth == width && imageHeight == height) return
        imageWidth = width
        imageHeight = height
        zoom = 1f
        offset = Offset.Zero
    }

    fun onViewportChanged(size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        viewportSize = size
        clampOffset()
    }

    fun onGesture(zoomChange: Float, pan: Offset, centroid: Offset) {
        val viewport = viewportSize
        if (viewport.width <= 0 || viewport.height <= 0 || imageWidth <= 0 || imageHeight <= 0) return
        val result = CropGeometry.transform(
            currentZoom = zoom,
            zoomChange = zoomChange,
            panX = pan.x,
            panY = pan.y,
            centroidX = centroid.x,
            centroidY = centroid.y,
            offsetX = offset.x,
            offsetY = offset.y,
            viewportWidth = viewport.width.toFloat(),
            viewportHeight = viewport.height.toFloat(),
            imageWidth = imageWidth,
            imageHeight = imageHeight,
        )
        zoom = result.zoom
        offset = Offset(result.offsetX, result.offsetY)
    }

    fun cropRect(): CropRect? {
        val viewport = viewportSize
        if (viewport.width <= 0 || viewport.height <= 0 || imageWidth <= 0 || imageHeight <= 0) return null
        return CropGeometry.cropRect(
            viewportWidth = viewport.width.toFloat(),
            viewportHeight = viewport.height.toFloat(),
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            zoom = zoom,
            offsetX = offset.x,
            offsetY = offset.y,
        )
    }

    private fun clampOffset() {
        val viewport = viewportSize
        if (viewport.width <= 0 || viewport.height <= 0 || imageWidth <= 0 || imageHeight <= 0) return
        val (x, y) = CropGeometry.clampOffset(
            offsetX = offset.x,
            offsetY = offset.y,
            viewportWidth = viewport.width.toFloat(),
            viewportHeight = viewport.height.toFloat(),
            imageWidth = imageWidth,
            imageHeight = imageHeight,
            zoom = zoom,
        )
        offset = Offset(x, y)
    }
}

@Composable
fun rememberCropImageState(): CropImageState = remember { CropImageState() }

/**
 * Compose port of Anvil MC `CropImageView`: pan/pinch gesture handling over a square crop
 * viewport, drawing the bitmap with the same matrix math as the original ImageView subclass.
 */
@Composable
fun CropImageView(
    bitmap: ImageBitmap,
    state: CropImageState,
    modifier: Modifier = Modifier,
    frameColor: Color = Color.White,
) {
    LaunchedEffect(bitmap) {
        state.bindImage(bitmap.width, bitmap.height)
    }
    Canvas(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { state.onViewportChanged(it) }
            .pointerInput(bitmap) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    state.onGesture(zoom, pan, centroid)
                }
            }
    ) {
        val viewport = state.viewportSize
        if (viewport.width <= 0 || viewport.height <= 0) return@Canvas
        val baseScale = CropGeometry.baseScale(
            viewportWidth = viewport.width.toFloat(),
            viewportHeight = viewport.height.toFloat(),
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
        )
        val scale = baseScale * state.zoom
        val dstWidth = bitmap.width * scale
        val dstHeight = bitmap.height * scale
        val left = viewport.width / 2f + state.offset.x - dstWidth / 2f
        val top = viewport.height / 2f + state.offset.y - dstHeight / 2f
        drawImage(
            image = bitmap,
            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
            dstSize = IntSize(dstWidth.roundToInt().coerceAtLeast(1), dstHeight.roundToInt().coerceAtLeast(1)),
            filterQuality = FilterQuality.High,
        )
        drawRect(
            color = frameColor.copy(alpha = 0.9f),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

/**
 * Modal crop flow used by the icon picker: decodes the picked photo (downsampled + EXIF
 * oriented), crops the chosen square and writes a 512x512 JPEG into the app cache.
 */
@Composable
fun IconCropDialog(
    imageUri: Uri,
    onConfirm: (Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = rememberCropImageState()
    var sourceBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(imageUri) { mutableStateOf(false) }
    var cropping by remember { mutableStateOf(false) }
    var cropError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(imageUri) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching { decodeBitmapForCrop(context, imageUri) }.getOrNull()
        }
        sourceBitmap = loaded
        loadFailed = loaded == null
    }

    Dialog(onDismissRequest = { if (!cropping) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Crop server icon",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Drag to pan and pinch to zoom. The square becomes the server icon.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val loaded = sourceBitmap
                when {
                    loadFailed -> Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "This image could not be opened. Try another photo.",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    loaded == null -> Box(
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                    }
                    else -> CropImageView(
                        bitmap = loaded.asImageBitmap(),
                        state = state,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                    )
                }
                cropError?.let { message ->
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss, enabled = !cropping) { Text("Cancel") }
                    Button(
                        onClick = {
                            val bitmap = sourceBitmap
                            val rect = state.cropRect()
                            if (bitmap == null || rect == null) {
                                cropError = "Wait for the image preview to finish loading."
                            } else {
                                cropping = true
                                cropError = null
                                scope.launch {
                                    val croppedUri = withContext(Dispatchers.Default) {
                                        runCatching { cropBitmapToCache(context, bitmap, rect) }.getOrNull()
                                    }
                                    cropping = false
                                    if (croppedUri != null) {
                                        onConfirm(croppedUri)
                                    } else {
                                        cropError = "Unable to save the cropped icon."
                                    }
                                }
                            }
                        },
                        enabled = loaded != null && !cropping,
                    ) {
                        if (cropping) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text("Use icon")
                        }
                    }
                }
            }
        }
    }
}

internal fun decodeBitmapForCrop(
    context: Context,
    uri: Uri,
    maxDimension: Int = MAX_CROP_DECODE_DIMENSION,
): Bitmap? {
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / (sampleSize * 2) >= maxDimension || bounds.outHeight / (sampleSize * 2) >= maxDimension) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    val orientation = runCatching {
        ExifInterface(ByteArrayInputStream(bytes))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
    }
    if (orientation == ExifInterface.ORIENTATION_NORMAL) return decoded
    return runCatching {
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        rotated
    }.getOrDefault(decoded)
}

internal fun cropBitmapToCache(
    context: Context,
    source: Bitmap,
    rect: CropRect,
    maxOutputSize: Int = MAX_CROP_OUTPUT_SIZE,
): Uri? {
    if (source.width <= 0 || source.height <= 0) return null
    val safeLeft = rect.left.coerceIn(0, source.width - 1)
    val safeTop = rect.top.coerceIn(0, source.height - 1)
    val safeWidth = rect.width.coerceIn(1, source.width - safeLeft)
    val safeHeight = rect.height.coerceIn(1, source.height - safeTop)
    val cropped = Bitmap.createBitmap(source, safeLeft, safeTop, safeWidth, safeHeight)
    val output = if (cropped.width == maxOutputSize && cropped.height == maxOutputSize) {
        cropped
    } else {
        Bitmap.createScaledBitmap(cropped, maxOutputSize, maxOutputSize, true)
    }
    val dir = File(context.cacheDir, "server-icons").apply { mkdirs() }
    val file = File(dir, "cropped-${System.currentTimeMillis()}.jpg")
    try {
        val compressed = FileOutputStream(file).use { out ->
            val ok = output.compress(Bitmap.CompressFormat.JPEG, 92, out)
            if (ok) out.fd.sync()
            ok
        }
        if (!compressed) {
            file.delete()
            return null
        }
    } catch (_: Throwable) {
        file.delete()
        return null
    } finally {
        if (output !== cropped) output.recycle()
        if (cropped !== source) cropped.recycle()
    }
    if (!file.isFile || file.length() <= 0L) return null
    return Uri.fromFile(file)
}
