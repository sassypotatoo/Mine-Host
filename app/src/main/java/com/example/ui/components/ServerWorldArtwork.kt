package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ServerIconGlyph
import com.example.data.ServerIconPresets
import com.example.data.ServerIconSeed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Distinct, deterministic gradients so each server keeps a stable generated icon. */
private val iconPalettes = listOf(
    listOf(Color(0xFF3B82F6), Color(0xFF8B5CF6)),
    listOf(Color(0xFF10B981), Color(0xFF06B6D4)),
    listOf(Color(0xFFF59E0B), Color(0xFFEF4444)),
    listOf(Color(0xFF8B5CF6), Color(0xFFEC4899)),
    listOf(Color(0xFF0EA5E9), Color(0xFF22D3EE)),
)

private fun initialsGradient(seed: Int): List<Color> =
    iconPalettes[ServerIconSeed.paletteIndex(seed, iconPalettes.size)]

/** Up to two initials used by the "Initials" icon style. */
fun serverInitials(serverName: String?): String {
    val words = serverName?.trim()?.split(Regex("\\s+"))?.filter { it.isNotBlank() }.orEmpty()
    return when (words.size) {
        0 -> "MC"
        1 -> words[0].take(2).uppercase()
        else -> (words[0].take(1) + words[1].take(1)).uppercase()
    }
}

@Composable
fun ServerInitialsIcon(
    serverName: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    seed: Int? = null,
) {
    val resolvedSeed = seed ?: serverName.orEmpty().hashCode()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(initialsGradient(resolvedSeed))),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = serverInitials(serverName),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = (18 + corner.value * 0.35f).sp,
        )
    }
}

/** Gradient + glyph preset used by the "preset" icon style (Anvil SetupIconStack). */
@Composable
fun ServerPresetIcon(
    presetIndex: Int?,
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
) {
    val preset = ServerIconPresets.forIndex(presetIndex)
    val gradient = iconPalettes[ServerIconSeed.paletteIndex(preset.paletteIndex, iconPalettes.size)]
    val glyph = when (preset.glyph) {
        ServerIconGlyph.STAR -> Icons.Filled.Star
        ServerIconGlyph.FLASH -> Icons.Filled.FlashOn
        ServerIconGlyph.GLOBE -> Icons.Filled.Public
        ServerIconGlyph.SHIELD -> Icons.Filled.Security
        ServerIconGlyph.FLAME -> Icons.Filled.Whatshot
        ServerIconGlyph.HOME -> Icons.Filled.Home
        ServerIconGlyph.BUILD -> Icons.Filled.Build
        ServerIconGlyph.HEART -> Icons.Filled.Favorite
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(gradient)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = glyph,
            contentDescription = preset.label,
            tint = Color.White,
            modifier = Modifier.fillMaxSize(0.52f)
        )
    }
}

/** Stylised landscape used by the "Landscape" icon style (no network asset required). */
@Composable
fun ServerLandscapeIcon(
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(Brush.verticalGradient(listOf(Color(0xFF60A5FA), Color(0xFFFBBF24))))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize(0.42f)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color(0xFF16A34A), Color(0xFF14532D))))
        )
        Box(
            modifier = Modifier
                .fillMaxSize(0.22f)
                .align(Alignment.TopEnd)
                .background(Brush.radialGradient(listOf(Color(0xFFFFFBEB), Color(0x00000000))))
        )
    }
}

@Composable
fun ServerWorldArtwork(
    customIconPath: String?,
    activeWorldPath: String?, // This should be the full path to the world directory
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    iconStyle: String? = null,
    serverName: String? = null,
    iconSeed: Int? = null,
    serverId: String? = null,
) {
    var finalIconFile by remember(customIconPath, activeWorldPath) { mutableStateOf<File?>(null) }
    // Anvil Y1/e4.h: iconSeed when set, else a stable seed derived from the server id.
    val resolvedSeed = ServerIconSeed.resolve(iconSeed, serverId ?: serverName)

    LaunchedEffect(customIconPath, activeWorldPath) {
        withContext(Dispatchers.IO) {
            // 1. Priority: Custom icon
            if (!customIconPath.isNullOrBlank()) {
                val custom = File(customIconPath)
                if (custom.exists()) {
                    finalIconFile = custom
                    return@withContext
                }
            }

            // 2. Priority: Active world icon
            if (!activeWorldPath.isNullOrBlank()) {
                val worldDir = File(activeWorldPath)
                if (worldDir.exists()) {
                    val candidateNames = listOf(
                        "world_icon.png", "world_icon.jpg", "world_icon.jpeg", "world_icon.webp",
                        "icon.png", "icon.jpg", "icon.jpeg", "icon.webp"
                    )
                    val found = candidateNames.firstNotNullOfOrNull { name ->
                        File(worldDir, name).takeIf { it.exists() }
                    }
                    if (found != null) {
                        finalIconFile = found
                        return@withContext
                    }
                }
            }

            finalIconFile = null
        }
    }

    if (finalIconFile != null) {
        AsyncImage(
            model = finalIconFile,
            contentDescription = "Server artwork",
            modifier = modifier.clip(RoundedCornerShape(corner)),
            contentScale = ContentScale.Crop
        )
    } else when (iconStyle) {
        ServerIconPresets.STYLE_INITIALS -> ServerInitialsIcon(serverName, modifier, corner, seed = resolvedSeed)
        ServerIconPresets.STYLE_LANDSCAPE -> ServerLandscapeIcon(modifier, corner)
        ServerIconPresets.STYLE_PRESET -> ServerPresetIcon(
            presetIndex = iconSeed ?: resolvedSeed,
            modifier = modifier,
            corner = corner,
        )
        else -> Box(
            modifier = modifier
                .clip(RoundedCornerShape(corner))
                .background(Color.LightGray.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.Image,
                contentDescription = "Server artwork fallback",
                tint = Color.Gray.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxSize(0.4f)
            )
        }
    }
}
