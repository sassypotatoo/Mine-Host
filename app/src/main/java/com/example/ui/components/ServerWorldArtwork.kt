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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import coil.compose.AsyncImage
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Distinct, deterministic gradients so each server keeps a stable generated icon. */
private fun initialsGradient(seed: String): List<Color> {
    val palettes = listOf(
        listOf(Color(0xFF3B82F6), Color(0xFF8B5CF6)),
        listOf(Color(0xFF10B981), Color(0xFF06B6D4)),
        listOf(Color(0xFFF59E0B), Color(0xFFEF4444)),
        listOf(Color(0xFF8B5CF6), Color(0xFFEC4899)),
        listOf(Color(0xFF0EA5E9), Color(0xFF22D3EE)),
    )
    val index = (seed.hashCode().let { if (it == Int.MIN_VALUE) 0 else it } + palettes.size)
    return palettes[((index % palettes.size) + palettes.size) % palettes.size]
}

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
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(initialsGradient(serverName.orEmpty()))),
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
) {
    var finalIconFile by remember(customIconPath, activeWorldPath) { mutableStateOf<File?>(null) }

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
        "initials" -> ServerInitialsIcon(serverName, modifier, corner)
        "landscape" -> ServerLandscapeIcon(modifier, corner)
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
