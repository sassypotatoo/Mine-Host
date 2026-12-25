package com.example.ui.screens.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.files.FilePreview
import com.example.ui.components.EmptyState
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.components.MineHostScreen
import com.example.ui.components.RowLabelValue
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostTextSecondary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Real, bounded in-app file preview (F57): text (truncated at the service limit), images decoded
 * locally, and a hex dump for binary files. It never fabricates content for unreadable files.
 */
@Composable
fun FilePreviewScreen(
    viewModel: MainViewModel,
    serverId: String,
    relativePath: String,
    onBack: () -> Unit,
) {
    val state by viewModel.filePreview.collectAsStateWithLifecycle()

    LaunchedEffect(serverId, relativePath) {
        viewModel.openFilePreview(relativePath, serverId)
    }
    DisposableEffect(serverId, relativePath) {
        onDispose { viewModel.closeFilePreview(serverId) }
    }

    val current = state?.takeIf { it.serverId == serverId && it.relativePath == relativePath }
    val preview = current?.preview
    val displayName = preview?.name ?: relativePath.substringAfterLast('/')

    MineHostScreen(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp)
    ) {
        MineHostBrandHeader(showBack = true, onBack = onBack, compact = true)
        Spacer(Modifier.height(8.dp))
        Column {
            Text(
                text = "File Preview",
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = displayName,
                fontSize = 13.sp,
                color = MineHostTextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }

        if (preview != null) {
            GlassCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RowLabelValue("Path", "/server/${preview.relativePath}")
                    RowLabelValue("Size", formatPreviewSize(preview.size))
                    RowLabelValue(
                        "Modified",
                        SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                            .format(Date(preview.lastModified))
                    )
                    RowLabelValue(
                        "Type",
                        when (preview) {
                            is FilePreview.Text -> if (preview.truncated) "Text (truncated)" else "Text"
                            is FilePreview.Image -> "Image"
                            is FilePreview.Binary -> if (preview.truncated) "Binary (partial)" else "Binary"
                        }
                    )
                }
            }
        }

        when {
            current == null -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MineHostBlue)
                }
            }
            current.loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MineHostBlue)
                }
            }
            current.error != null -> {
                EmptyState(
                    title = "Preview unavailable",
                    message = current.error.orEmpty().ifBlank { "Unable to preview this file." },
                    icon = Icons.Outlined.Description,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            preview is FilePreview.Text -> {
                if (preview.truncated) {
                    Text(
                        text = "Showing the first part of this file. The rest is not loaded.",
                        color = MineHostTextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                GlassCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Text(
                        text = preview.content.ifEmpty { "(empty file)" },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            preview is FilePreview.Image -> {
                GlassCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    DecodedImagePreview(preview)
                }
            }
            preview is FilePreview.Binary -> {
                Text(
                    text = if (preview.truncated) {
                        "Showing the first bytes of this binary file in hexadecimal."
                    } else {
                        "Binary file shown in hexadecimal."
                    },
                    color = MineHostTextSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
                GlassCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Text(
                        text = preview.hexDump,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DecodedImagePreview(preview: FilePreview.Image) {
    val bitmap = remember(preview.file.absolutePath, preview.lastModified) {
        runCatching { decodeSampledBitmap(preview.file, 2048) }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Preview of ${preview.name}",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 420.dp)
                .padding(8.dp)
        )
    } else {
        Text(
            text = "This image could not be decoded on this device.",
            modifier = Modifier.padding(14.dp),
            color = MineHostTextSecondary
        )
    }
}

private fun decodeSampledBitmap(file: File, maxDimension: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sampleSize = 1
    while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
        sampleSize *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    return BitmapFactory.decodeFile(file.absolutePath, options)
}

private fun formatPreviewSize(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824f)
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576f)
    bytes >= 1024L -> "%.1f KB".format(bytes / 1024f)
    else -> "$bytes B"
}
