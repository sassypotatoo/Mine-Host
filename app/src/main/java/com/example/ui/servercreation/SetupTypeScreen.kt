package com.example.ui.servercreation

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.AnvilBackdrop
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilIconContainer
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Anvil fragment_setup_type.xml recreation: guides the player to guided setup, a template,
 * the full creation form, backup restore, phone transfer or the benchmark screen.
 */
@Composable
fun SetupTypeScreen(
    onBack: () -> Unit,
    onGuidedSetup: () -> Unit,
    onGamemodeSetup: () -> Unit,
    onFullSetup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onPhoneTransfer: () -> Unit,
    onBenchmark: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current

    AnvilBackdrop(showGrid = false, showGlow = false) {
        Column(Modifier.fillMaxSize()) {
            AnvilTopBar(
                title = "Create Server",
                onBack = onBack,
            )
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp)
            ) {
                Text(
                    text = "How do you want to get started?",
                    style = AnvilTextStyles.ScreenTitle,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Choose your setup type, you can change everything later.",
                    style = AnvilTextStyles.Body,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(24.dp))

                // Guided setup hero card (accent border)
                AnvilCard(
                    onClick = onGuidedSetup,
                    borderColor = colors.accent,
                    contentPadding = PaddingValues(20.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnvilIconContainer(
                            iconRes = R.drawable.anvil_ic_bolt,
                            containerColor = colors.highlight,
                            tint = colors.contrast,
                            size = 44.dp,
                            iconSize = 22.dp,
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Guided setup",
                                style = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp, lineHeight = 22.sp),
                                color = colors.primaryText,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(colors.button)
                                        .border(1.dp, colors.border, RoundedCornerShape(50))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "Recommended",
                                        style = AnvilTextStyles.BodySmall.copy(
                                            fontSize = 11.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = colors.accent,
                                        maxLines = 1,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "~2 minutes",
                                    style = AnvilTextStyles.BodySmall,
                                    color = colors.secondaryText,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_arrow_forward),
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Step-by-step wizard. We'll walk you through naming your server, picking software, and setting RAM.",
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                    )
                }

                Spacer(Modifier.height(28.dp))
                Text(
                    text = "Start from a template",
                    style = AnvilTextStyles.SectionLabel,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(10.dp))

                AnvilCard(contentPadding = PaddingValues(0.dp)) {
                    SetupTypeRow(
                        iconRes = R.drawable.anvil_ic_download,
                        containerColor = colors.statusYellowTint,
                        iconTint = colors.statusYellow,
                        title = "Modpack setup",
                        subtitle = "A modpack from Modrinth",
                        onClick = {
                            Toast.makeText(
                                context,
                                "Modpack setup is not available in this build",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                    )
                    SetupTypeDivider()
                    SetupTypeRow(
                        iconRes = R.drawable.anvil_ic_gamemode,
                        containerColor = colors.setupPurpleTint,
                        iconTint = colors.setupPurple,
                        title = "Gamemode setup",
                        subtitle = "Paper + a ready-made gamemode",
                        onClick = onGamemodeSetup,
                    )
                }

                Spacer(Modifier.height(28.dp))
                Text(
                    text = "More options",
                    style = AnvilTextStyles.SectionLabel,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(10.dp))

                AnvilCard(contentPadding = PaddingValues(0.dp)) {
                    SetupTypeRow(
                        iconRes = R.drawable.anvil_ic_settings,
                        containerColor = colors.setupBlueTint,
                        iconTint = colors.setupBlue,
                        title = "Full setup",
                        subtitle = "All options at once",
                        onClick = onFullSetup,
                    )
                    SetupTypeDivider()
                    SetupTypeRow(
                        iconRes = R.drawable.anvil_ic_history,
                        containerColor = colors.setupOrangeTint,
                        iconTint = colors.setupOrange,
                        title = "Restore from backup",
                        subtitle = "From your Google Drive",
                        onClick = onRestoreBackup,
                    )
                    SetupTypeDivider()
                    SetupTypeRow(
                        iconRes = R.drawable.anvil_ic_smartphone,
                        containerColor = colors.setupRedTint,
                        iconTint = colors.setupRed,
                        title = "From another phone",
                        subtitle = "Move a server over from your old phone",
                        onClick = onPhoneTransfer,
                    )
                    SetupTypeDivider()
                    SetupTypeRow(
                        iconRes = R.drawable.anvil_ic_timer,
                        containerColor = colors.cardTinted,
                        iconTint = colors.secondaryText,
                        title = "Benchmark",
                        subtitle = "Score your phone's hosting power",
                        onClick = onBenchmark,
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupTypeRow(
    iconRes: Int,
    containerColor: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnvilIconContainer(
            iconRes = iconRes,
            containerColor = containerColor,
            tint = iconTint,
            size = 38.dp,
            iconSize = 19.dp,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle,
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            painter = painterResource(R.drawable.anvil_ic_arrow_forward),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun SetupTypeDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 68.dp),
        thickness = 1.dp,
        color = AnvilThemeTokens.colors.border,
    )
}
