package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ServerIconPreset
import com.example.data.ServerIconPresets
import java.io.File

/** Colours supplied by the hosting screen so the picker fits both the light wizard and dark edit form. */
data class IconPickerPalette(
    val surface: Color,
    val title: Color,
    val secondaryText: Color,
    val accent: Color,
    val border: Color,
    val selectedContainer: Color,
)

/** Result of picking an icon style/preset/photo. */
data class ServerIconSelection(
    val style: String,
    val seed: Int?,
    val customIconUri: Uri?,
)

@Composable
private fun SetupIconTile(
    selected: Boolean,
    palette: IconPickerPalette,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) palette.accent else palette.border,
                    shape = shape,
                )
                .background(palette.surface)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
            content = content,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) palette.accent else palette.secondaryText,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Compose port of Anvil MC `SetupIconStack`: a selectable grid of generated icon styles and
 * presets with a coloured selection ring. Image selection is supplied by the caller so the same
 * stack is reused for the wizard and the legacy edit screen.
 */
@Composable
fun SetupIconStack(
    serverName: String,
    selectedStyle: String?,
    selectedSeed: Int?,
    palette: IconPickerPalette,
    onSelectInitials: () -> Unit,
    onSelectLandscape: () -> Unit,
    onSelectPreset: (ServerIconPreset) -> Unit,
    modifier: Modifier = Modifier,
    onSelectImage: (() -> Unit)? = null,
    imageSelected: Boolean = false,
    imageTileContent: (@Composable () -> Unit)? = null,
) {
    val resolvedStyle = selectedStyle ?: ServerIconPresets.STYLE_INITIALS
    val selectedPreset = ServerIconPresets.forIndex(selectedSeed)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            SetupIconTile(
                selected = resolvedStyle == ServerIconPresets.STYLE_INITIALS,
                palette = palette,
                label = "Initials",
                onClick = onSelectInitials,
                modifier = Modifier.weight(1f),
            ) {
                ServerInitialsIcon(
                    serverName = serverName,
                    modifier = Modifier.fillMaxSize(),
                    corner = 15.dp,
                )
            }
            SetupIconTile(
                selected = resolvedStyle == ServerIconPresets.STYLE_LANDSCAPE,
                palette = palette,
                label = "Landscape",
                onClick = onSelectLandscape,
                modifier = Modifier.weight(1f),
            ) {
                ServerLandscapeIcon(
                    modifier = Modifier.fillMaxSize(),
                    corner = 15.dp,
                )
            }
            if (onSelectImage != null) {
                SetupIconTile(
                    selected = imageSelected || resolvedStyle == ServerIconPresets.STYLE_YOUR_IMAGE,
                    palette = palette,
                    label = "Your image",
                    onClick = onSelectImage,
                    modifier = Modifier.weight(1f),
                ) {
                    if (imageTileContent != null) {
                        imageTileContent()
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(palette.selectedContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoLibrary,
                                contentDescription = "Choose image",
                                tint = palette.accent,
                                modifier = Modifier.fillMaxSize(0.45f),
                            )
                        }
                    }
                }
            }
        }
        ServerIconPresets.all.chunked(4).forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowPresets.forEach { preset ->
                    SetupIconTile(
                        selected = resolvedStyle == ServerIconPresets.STYLE_PRESET &&
                            selectedPreset.index == preset.index,
                        palette = palette,
                        label = preset.label,
                        onClick = { onSelectPreset(preset) },
                        modifier = Modifier.weight(1f),
                    ) {
                        ServerPresetIcon(
                            presetIndex = preset.index,
                            modifier = Modifier.fillMaxSize(),
                            corner = 15.dp,
                        )
                    }
                }
                repeat(4 - rowPresets.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Server icon picker used by the create wizard and edit screen: live preview inside a
 * [HaloFrameLayout], the [SetupIconStack] grid, the system photo picker and the Anvil-style
 * [IconCropDialog] crop step for custom images.
 */
@Composable
fun ServerIconPicker(
    serverName: String,
    iconStyle: String?,
    iconSeed: Int?,
    palette: IconPickerPalette,
    onIconChange: (ServerIconSelection) -> Unit,
    modifier: Modifier = Modifier,
    existingIconPath: String? = null,
    customIconUri: Uri? = null,
) {
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) pendingCropUri = uri },
    )
    val resolvedStyle = iconStyle ?: ServerIconPresets.STYLE_INITIALS
    val existingIconFile = remember(existingIconPath) {
        existingIconPath
            ?.takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?.takeIf { it.exists() }
    }
    val previewModel: Any? = when {
        resolvedStyle == ServerIconPresets.STYLE_YOUR_IMAGE && customIconUri != null -> customIconUri
        resolvedStyle == ServerIconPresets.STYLE_YOUR_IMAGE && existingIconFile != null -> existingIconFile
        else -> null
    }

    pendingCropUri?.let { cropUri ->
        IconCropDialog(
            imageUri = cropUri,
            onConfirm = { cropped ->
                pendingCropUri = null
                onIconChange(
                    ServerIconSelection(
                        style = ServerIconPresets.STYLE_YOUR_IMAGE,
                        seed = null,
                        customIconUri = cropped,
                    )
                )
            },
            onDismiss = { pendingCropUri = null },
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        HaloFrameLayout(
            cornerRadius = 24.dp,
            haloColor = palette.accent,
            haloPadding = 10.dp,
        ) {
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (previewModel != null) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = "Server icon preview",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    ServerWorldArtwork(
                        customIconPath = null,
                        activeWorldPath = null,
                        modifier = Modifier.fillMaxSize(),
                        corner = 24.dp,
                        iconStyle = resolvedStyle,
                        serverName = serverName,
                        iconSeed = iconSeed,
                    )
                }
            }
        }
        Text(
            text = "Server icon · tap to choose a photo",
            style = MaterialTheme.typography.bodySmall,
            color = palette.secondaryText,
        )
        SetupIconStack(
            serverName = serverName,
            selectedStyle = resolvedStyle,
            selectedSeed = iconSeed,
            palette = palette,
            onSelectInitials = {
                onIconChange(ServerIconSelection(ServerIconPresets.STYLE_INITIALS, null, null))
            },
            onSelectLandscape = {
                onIconChange(ServerIconSelection(ServerIconPresets.STYLE_LANDSCAPE, null, null))
            },
            onSelectPreset = { preset ->
                onIconChange(ServerIconSelection(ServerIconPresets.STYLE_PRESET, preset.index, null))
            },
            modifier = Modifier.fillMaxWidth(),
            onSelectImage = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            imageSelected = resolvedStyle == ServerIconPresets.STYLE_YOUR_IMAGE,
            imageTileContent = {
                if (previewModel != null) {
                    AsyncImage(
                        model = previewModel,
                        contentDescription = "Your image icon",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette.selectedContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = "Choose image",
                            tint = palette.accent,
                            modifier = Modifier.fillMaxSize(0.45f),
                        )
                    }
                }
            },
        )
    }
}
