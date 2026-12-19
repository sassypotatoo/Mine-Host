package com.example.ui.servercreation.steps

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.border.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatColorText
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.servercreation.CreateServerDraft
import com.example.ui.servercreation.components.WizardInfoBanner
import com.example.ui.servercreation.WizardTheme

@Composable
fun MotdStep(
    draft: CreateServerDraft,
    onDraftUpdate: (CreateServerDraft) -> Unit
) {
    val motdColor by remember {
        mutableStateOf(draft.motdColor)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(WizardTheme.SoftBlue),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.FormatColorText,
                    contentDescription = "MOTD",
                    modifier = Modifier.size(32.dp),
                    tint = WizardTheme.PrimaryBlue
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Server MOTD",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = WizardTheme.PrimaryText
            )
            Text(
                "The message players see in the multiplayer server list.",
                style = MaterialTheme.typography.bodySmall,
                color = WizardTheme.SecondaryText
            )
        }

        // MOTD Line 1
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Line 1",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = WizardTheme.PrimaryText
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "(required)",
                    style = MaterialTheme.typography.bodySmall,
                    color = WizardTheme.SecondaryText
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.motdLine1,
                onValueChange = {
                    onDraftUpdate(draft.copy(motdLine1 = it.take(45)))
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Welcome to my server!", color = WizardTheme.SecondaryText.copy(alpha = 0.5f)) },
                shape = RoundedCornerShape(WizardTheme.InputRadius),
                trailingIcon = {
                    Box(
                        modifier = Modifier.fillMaxHeight().padding(end = 12.dp, bottom = 12.dp),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Text(
                            "${draft.motdLine1.length}/45",
                            style = MaterialTheme.typography.bodySmall,
                            color = WizardTheme.SecondaryText.copy(alpha = 0.5f)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = WizardTheme.PrimaryBlue,
                    unfocusedBorderColor = WizardTheme.Border,
                    focusedContainerColor = WizardTheme.SoftBlue.copy(alpha = 0.3f),
                    unfocusedContainerColor = Color.Transparent
                ),
                singleLine = true
            )
        }

        // MOTD Line 2
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Line 2",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = WizardTheme.PrimaryText
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "(optional)",
                    style = MaterialTheme.typography.bodySmall,
                    color = WizardTheme.SecondaryText
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.motdLine2,
                onValueChange = {
                    onDraftUpdate(draft.copy(motdLine2 = it.take(45)))
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("A second line of welcome text...", color = WizardTheme.SecondaryText.copy(alpha = 0.5f)) },
                shape = RoundedCornerShape(WizardTheme.InputRadius),
                trailingIcon = {
                    Box(
                        modifier = Modifier.fillMaxHeight().padding(end = 12.dp, bottom = 12.dp),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Text(
                            "${draft.motdLine2.length}/45",
                            style = MaterialTheme.typography.bodySmall,
                            color = WizardTheme.SecondaryText.copy(alpha = 0.5f)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = WizardTheme.PrimaryBlue,
                    unfocusedBorderColor = WizardTheme.Border,
                    focusedContainerColor = WizardTheme.SoftBlue.copy(alpha = 0.3f),
                    unfocusedContainerColor = Color.Transparent
                ),
                singleLine = true
            )
        }

        // MOTD Color picker
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Color",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = WizardTheme.PrimaryText
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "§-style color code",
                    style = MaterialTheme.typography.bodySmall,
                    color = WizardTheme.SecondaryText
                )
            }
            Spacer(Modifier.height(8.dp))
            MOTDColorPicker(
                selectedColor = draft.motdColor,
                onColorSelected = { color ->
                    onDraftUpdate(draft.copy(motdColor = color))
                }
            )
        }

        // Live preview
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(WizardTheme.MainCardRadius)),
            color = Color(0xFFF5F7FA)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Preview",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = WizardTheme.SecondaryText.copy(alpha = 0.6f)
                    )
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = motdColorToColor(draft.motdColor), fontWeight = FontWeight.Bold)) {
                            if (draft.motdLine1.isNotBlank()) {
                                append("§${draft.motdColor.removePrefix("§")} ")
                                append(draft.motdLine1)
                            } else {
                                append("Welcome to my server!")
                            }
                        }
                        if (draft.motdLine2.isNotBlank()) {
                            append("\n")
                            append(draft.motdLine2)
                        }
                    },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = WizardTheme.PrimaryText
                    )
                )
            }
        }

        WizardInfoBanner(
            text = "The MOTD can be changed anytime from server settings after creation."
        )
    }
}

private fun luminance(color: Color): Float =
    0.299f * color.red + 0.587f * color.green + 0.114f * color.blue

private fun motdColorToColor(color: String): Color {
    return when (color.lowercase()) {
        "§0" -> Color(0xFF000000) // Black
        "§1" -> Color(0xFF0000AA) // Dark Blue
        "§2" -> Color(0xFF00AA00) // Dark Green
        "§3" -> Color(0xFF00AAAA) // Dark Cyan
        "§4" -> Color(0xFFAA0000) // Dark Red
        "§5" -> Color(0xFFAA00AA) // Purple
        "§6" -> Color(0xFFFFAA00) // Gold
        "§7" -> Color(0xFFAAAAAA) // Gray
        "§8" -> Color(0xFF555555) // Dark Gray
        "§9" -> Color(0xFF5555FF) // Blue
        "§a" -> Color(0xFF55FF55) // Green
        "§b" -> Color(0xFF55FFFF) // Cyan
        "§c" -> Color(0xFFFF5555) // Red
        "§d" -> Color(0xFFFF55FF) // Light Purple
        "§e" -> Color(0xFFFFFF55) // Yellow
        "§f" -> Color(0xFFFFFFFF) // White
        else -> Color(0xFFFFFFFF)
    }
}

@Composable
private fun MOTDColorPicker(
    selectedColor: String,
    onColorSelected: (String) -> Unit
) {
    val colors = listOf(
        "§f" to "White",
        "§e" to "Yellow",
        "§a" to "Green",
        "§b" to "Cyan",
        "§9" to "Blue",
        "§d" to "Light Purple",
        "§c" to "Red",
        "§6" to "Gold",
        "§5" to "Purple",
        "§2" to "Dark Green",
        "§1" to "Dark Blue",
        "§4" to "Dark Red",
        "§0" to "Black",
    )

    LazyHorizontalGrid(
        rows = GridCells.Fixed(1),
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(colors) { (code, label) ->
            val isSelected = selectedColor == code
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(
                        if (isSelected) 2.dp else 1.dp,
                        if (isSelected) WizardTheme.PrimaryBlue else WizardTheme.Border,
                        RoundedCornerShape(12.dp)
                    )
                    .background(motdColorToColor(code))
                    .clickable { onColorSelected(code) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (luminance(motdColorToColor(code)) > 0.5f) Color.Black else Color.White
                    ),
                    maxLines = 1
                )
            }
        }
    }
}
