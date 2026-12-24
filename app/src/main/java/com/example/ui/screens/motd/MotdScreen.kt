package com.example.ui.screens.motd

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MineHostGreen
import com.example.ui.theme.MineHostBlue
import com.example.ui.theme.MineHostRed
import com.example.ui.theme.MineHostYellow
import com.example.ui.theme.MineHostCyan
import com.example.ui.theme.MineHostPurple

@Composable
fun MotdScreen(
    motdLine1: String,
    motdLine2: String,
    onColorChange: (String) -> Unit
) {
    // Parse MOTD to extract color code and lines
    val (colorCode, line1, line2) = parseMotd("${motdLine1}\n${motdLine2}")

    // Default color if not specified
    val defaultColorCode = if (colorCode.isEmpty()) "a" else colorCode
    val color = when (defaultColorCode) {
        "a" -> MineHostGreen
        "b" -> MineHostBlue
        "c" -> MineHostRed
        "d" -> MineHostGreen // pink - use green as approximation
        "e" -> MineHostYellow
        "f" -> Color.White
        "g" -> Color.Gray
        "h" -> Color.DarkGray
        "i" -> MineHostCyan
        "j" -> Color.LightGray
        "k" -> Color.Gray
        "l" -> Color.Black
        "m" -> Color.Transparent
        "n" -> Color.Transparent
        "o" -> Color.Black
        "p" -> MineHostRed
        "q" -> MineHostRed
        "r" -> Color.Transparent
        "s" -> MineHostGreen
        "t" -> Color.Transparent
        "u" -> MineHostBlue
        "v" -> MineHostRed
        "x" -> MineHostCyan
        "y" -> MineHostYellow
        "z" -> Color.Black
        else -> Color.Gray
    }

    // State for color selection
    var selectedColorCode by remember { mutableStateOf(defaultColorCode) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
    ) {
        // MOTD Text with color
        Text(
            text = "$line1\n$line2",
            style = MaterialTheme.typography.titleMedium,
            color = color
        )

        // Color picker button (replaces ToggleButton)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    selectedColorCode = if (selectedColorCode == "a") "e" else "a"
                    onColorChange(selectedColorCode)
                }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Set MOTD Color",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // Example color code display
        Text(
            text = "Color Code: $selectedColorCode",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun parseMotd(motd: String): Triple<String, String, String> {
    // Find the first § character and extract the color code
    val regex = Regex("§([a-f0-9])(.*)")
    val match = regex.find(motd)
    if (match == null) {
        return Triple("", motd, "")
    }
    val colorCode = match.groupValues[1]
    val rest = match.groupValues[2]
    val lines = rest.split("\n", limit = 2)
    val line1 = lines[0]
    val line2 = if (lines.size > 1) lines[1] else ""
    return Triple(colorCode, line1, line2)
}