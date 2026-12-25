package com.example.ui.servercreation.steps

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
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
import com.example.ui.servercreation.CreateServerDraft
import com.example.ui.servercreation.components.WizardInfoBanner
import com.example.ui.servercreation.WizardTheme

@Composable
fun GamemodeSelectionStep(
    draft: CreateServerDraft,
    onDraftUpdate: (CreateServerDraft) -> Unit
) {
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
                    imageVector = Icons.Outlined.Gamepad,
                    contentDescription = "Gamemode",
                    modifier = Modifier.size(32.dp),
                    tint = WizardTheme.PrimaryBlue
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Gamemode",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = WizardTheme.PrimaryText
            )
            Text(
                "Choose the world type for your server.",
                style = MaterialTheme.typography.bodySmall,
                color = WizardTheme.SecondaryText
            )
        }

        // BentoBox grid: 4 gamemode cards (2x2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            val gamemodes = GamemodeType.entries.toList()
            items(gamemodes.size) { index ->
                val gamemode = gamemodes[index]
                GamemodeCard(
                    gamemode = gamemode,
                    selected = draft.gamemodeType == gamemode.id,
                    onClick = { onDraftUpdate(draft.copy(gamemodeType = gamemode.id)) }
                )
            }
        }

        WizardInfoBanner(
            text = "OneBlock starts you on a single block. SkyBlock and CaveBlock are sky/island variants. AcidIsland is a challenging skyblock with custom generators."
        )
    }
}

@Composable
private fun GamemodeCard(
    gamemode: GamemodeType,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(RoundedCornerShape(WizardTheme.OptionCardRadius)),
        color = Color.White,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) WizardTheme.PrimaryBlue else WizardTheme.Border
        ),
        tonalElevation = if (selected) 4.dp else 0.dp,
        shadowElevation = if (selected) 4.dp else 0.dp
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        brush = Brush.linearGradient(
                            colors = listOf(gamemode.gradientLeft, gamemode.gradientRight)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = gamemode.icon,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = Color.White
                )
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(WizardTheme.PrimaryBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = Color.White
                    )
                }
            }

            Text(
                text = gamemode.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = if (selected) WizardTheme.PrimaryBlue else WizardTheme.PrimaryText
                ),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Text(
                text = gamemode.description,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                ),
                color = WizardTheme.SecondaryText,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 3
            )
        }
    }
}

/**
 * Gamemode types matching Anvil's BentoBox gamemode selection:
 * AcidIsland, OneBlock, SkyBlock, CaveBlock
 */
enum class GamemodeType(
    val id: String,
    val label: String,
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val gradientLeft: Color,
    val gradientRight: Color
) {
    ACID_ISLAND(
        id = "acidisland",
        label = "Acid Island",
        description = "A challenging skyblock with custom generators and limited resources.",
        icon = Icons.Outlined.Warning,
        gradientLeft = Color(0xFF00C853),
        gradientRight = Color(0xFF64FFDA)
    ),
    ONE_BLOCK(
        id = "aoneblock",
        label = "OneBlock",
        description = "Start on a single block and expand your world one block at a time.",
        icon = Icons.Outlined.School,
        gradientLeft = Color(0xFFFF6F00),
        gradientRight = Color(0xFFFF9100)
    ),
    SKY_BLOCK(
        id = "bskyblock",
        label = "SkyBlock",
        description = "Survive on a floating island in the sky with limited starting resources.",
        icon = Icons.Outlined.Public,
        gradientLeft = Color(0xFF2979FF),
        gradientRight = Color(0xFF56CCF2)
    ),
    CAVE_BLOCK(
        id = "caveblock",
        label = "CaveBlock",
        description = "Survive underground in a cave-based skyblock variant.",
        icon = Icons.Outlined.Terrain,
        gradientLeft = Color(0xFF795548),
        gradientRight = Color(0xFF9E9E9E)
    )
}
