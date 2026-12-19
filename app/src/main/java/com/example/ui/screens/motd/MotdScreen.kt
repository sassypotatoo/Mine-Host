package com.example.ui.screens.motd

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Colors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
        "a" -> Colors.green
        "b" -> Colors.blue
        "c" -> Colors.red
        "d" -> Colors.pink
        "e" -> Colors.yellow
        "f" -> Colors.white
        "g" -> Colors.gray
        "h" -> Colors.darkGray
        "i" -> Colors.cyan
        "j" -> Colors.lightGray
        "k" -> Colors.gray
        "l" -> Colors.black
        "m" -> Colors.transparent
        "n" -> Colors.transparent
        "o" -> Colors.black
        "p" -> Colors.red
        "q" -> Colors.red
        "r" -> Colors.transparent
        "s" -> Colors.green
        "t" -> Colors.transparent
        "u" -> Colors.blue
        "v" -> Colors.red
        "x" -> Colors.aqua
        "y" -> Colors.yellow
        "z" -> Colors.black
        else -> Colors.gray
    }

    // State for color selection
    var selectedColorCode by remember { mutableStateOf(defaultColorCode) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Top
    ) {
        // MOTD Text with color
        Text(
            text = "$color${line1}\n$line2",
            style = MaterialTheme.typography.titleMedium
        )

        // Color picker dropdown
        ToggleButton(
            checked = false,
            onCheckedChange = { isChecked ->
                // For simplicity, we'll use a text-based color picker
                // In a real implementation, this would open a color selection dialog
                if (isChecked) {
                    // Show a simple color code input
                    // For now, we'll just set a default and allow user to type
                    // In practice, this would be a proper color picker UI
                    selectedColorCode = if (selectedColorCode == "a") "e" else "a"
                    onColorChange(selectedColorCode)
                }
            },
            modifier = Modifier
                .padding(vertical = 4.dp)
        ) {
            Text(
                text = "Set MOTD Color",
                style = MaterialTheme.typography.bodySmall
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