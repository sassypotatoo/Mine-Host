package com.example.ui.servercreation.steps

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.server.datapack.Datapacks
import com.example.ui.servercreation.CreateServerDraft
import com.example.ui.servercreation.WizardTheme
import com.example.ui.servercreation.components.WizardInfoBanner

/**
 * The Datapacks step: decides whether the generated first-join welcome pack is written into the
 * new world, and tells the user where to add their own packs after creation.
 *
 * In-app datapack *browsing* needs a live server directory to read and write, so it lives on the
 * server's own Datapacks screen rather than in the create flow, where no directory exists yet.
 */
@Composable
fun DatapackStep(
    draft: CreateServerDraft,
    onDraftUpdate: (CreateServerDraft) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                "Datapacks",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = WizardTheme.PrimaryText,
            )
            Text(
                "Choose what your players meet the moment they first join.",
                style = MaterialTheme.typography.bodySmall,
                color = WizardTheme.SecondaryText,
            )
        }

        WelcomePackCard(
            enabled = draft.installWelcomePack,
            onToggle = { onDraftUpdate(draft.copy(installWelcomePack = it)) },
        )

        WizardInfoBanner(
            text = "The welcome pack is a small datapack that greets players and hands them a few " +
                "starter items on their first join. You can edit, replace or remove any datapack from " +
                "the server's Datapacks screen once it exists.",
        )

        WizardInfoBanner(
            text = "Your own .zip datapacks can be added after creation. Every change loads the next " +
                "time the server starts.",
        )
    }
}

@Composable
private fun WelcomePackCard(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!enabled) },
        shape = RoundedCornerShape(WizardTheme.OptionCardRadius),
        color = Color.Transparent,
    ) {
        Box(
            modifier = Modifier
                .background(
                    brush = if (enabled) {
                        Brush.linearGradient(
                            listOf(WizardTheme.SelectedCardGradientLeft, WizardTheme.SelectedCardGradientRight)
                        )
                    } else {
                        Brush.linearGradient(listOf(Color.White, Color.White))
                    }
                )
                .border(
                    width = if (enabled) 2.dp else 1.dp,
                    color = if (enabled) Color.Transparent else WizardTheme.Border,
                    shape = RoundedCornerShape(WizardTheme.OptionCardRadius),
                )
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (enabled) WizardTheme.PrimaryBlue.copy(alpha = 0.12f)
                            else WizardTheme.DisabledBackground
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "📦",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "First-join welcome datapack",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (enabled) WizardTheme.PrimaryBlue else WizardTheme.PrimaryText,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "${Datapacks.WELCOME_PACK_FILE_NAME} · ${Datapacks.WELCOME_PACK_DESCRIPTION}",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = WizardTheme.SecondaryText,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Greets new players, gives starter items, and marks the world as yours.",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = WizardTheme.SecondaryText,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = WizardTheme.PrimaryBlue,
                        checkedThumbColor = Color.White,
                    ),
                )
            }
        }
    }
}