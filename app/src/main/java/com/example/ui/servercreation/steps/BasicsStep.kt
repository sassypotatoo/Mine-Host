package com.example.ui.servercreation.steps

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.ServerIconPresets
import com.example.ui.components.IconPickerPalette
import com.example.ui.components.ServerIconPicker
import com.example.ui.servercreation.CreateServerDraft
import com.example.ui.servercreation.WizardTheme
import com.example.ui.servercreation.components.WizardInfoBanner

@Composable
fun BasicsStep(
    draft: CreateServerDraft,
    onDraftUpdate: (CreateServerDraft) -> Unit
) {
    val palette = remember {
        IconPickerPalette(
            surface = WizardTheme.Surface,
            title = WizardTheme.PrimaryText,
            secondaryText = WizardTheme.SecondaryText,
            accent = WizardTheme.PrimaryBlue,
            border = WizardTheme.Border,
            selectedContainer = WizardTheme.SoftBlue,
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Server Artwork: live preview + Anvil SetupIconStack picker with crop flow.
        ServerIconPicker(
            serverName = draft.serverName.ifBlank { "Server" },
            iconStyle = draft.iconStyle,
            iconSeed = draft.iconSeed,
            palette = palette,
            customIconUri = draft.artworkUri,
            onIconChange = { selection ->
                onDraftUpdate(
                    draft.copy(
                        iconStyle = selection.style,
                        iconSeed = selection.seed,
                        artworkUri = if (selection.style == ServerIconPresets.STYLE_YOUR_IMAGE) {
                            selection.customIconUri
                        } else {
                            null
                        },
                    )
                )
            },
        )

        // Server Name
        Column {
            Text(
                "Server Name",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = WizardTheme.PrimaryText
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = draft.serverName,
                onValueChange = {
                    if (it.length <= 32) onDraftUpdate(draft.copy(serverName = it))
                },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. My Survival Server", color = WizardTheme.SecondaryText.copy(alpha = 0.5f)) },
                shape = RoundedCornerShape(WizardTheme.InputRadius),
                leadingIcon = {
                    Icon(Icons.Outlined.Dns, contentDescription = null, tint = WizardTheme.PrimaryBlue)
                },
                trailingIcon = {
                    Text(
                        "${draft.serverName.length}/32",
                        style = MaterialTheme.typography.bodySmall,
                        color = WizardTheme.SecondaryText.copy(alpha = 0.5f)
                    )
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

        // Description
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Description",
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
                value = draft.description,
                onValueChange = {
                    if (it.length <= 120) onDraftUpdate(draft.copy(description = it))
                },
                modifier = Modifier.fillMaxWidth().height(120.dp),
                placeholder = { Text("Tell players what makes your server unique...", color = WizardTheme.SecondaryText.copy(alpha = 0.5f)) },
                shape = RoundedCornerShape(WizardTheme.InputRadius),
                trailingIcon = {
                    Box(modifier = Modifier.fillMaxHeight().padding(end = 12.dp, bottom = 12.dp), contentAlignment = Alignment.BottomEnd) {
                        Text(
                            "${draft.description.length}/120",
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
                )
            )
        }

        WizardInfoBanner(
            text = "You can change these details anytime from your server settings."
        )
    }
}
