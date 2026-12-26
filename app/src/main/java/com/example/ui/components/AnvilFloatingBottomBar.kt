package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.navigation.MineHostDestination
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/** Exact Anvil floating pill bottom navigation from activity_main.xml + bg_floating_nav_pill. */
@Composable
fun AnvilFloatingBottomBar(
    currentRoute: String?,
    onNavigate: (MineHostDestination) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val selectedTint = Color(0xFF39FF14)
    val unselectedTint = colors.iconGray

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, colors.background)
                )
            )
            .navigationBarsPadding()
            .padding(top = 28.dp, bottom = 12.dp, start = 12.dp, end = 12.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = colors.card,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                AnvilNavItem(
                    iconRes = R.drawable.anvil_ic_nav_servers,
                    contentDescription = "Servers",
                    selected = currentRoute == MineHostDestination.Dashboard.route,
                    selectedTint = selectedTint,
                    unselectedTint = unselectedTint,
                    onClick = { onNavigate(MineHostDestination.Dashboard) },
                    modifier = Modifier.weight(1f),
                )
                AnvilNavItem(
                    iconRes = R.drawable.anvil_ic_nav_console,
                    contentDescription = "Logs",
                    selected = currentRoute == MineHostDestination.Console.route,
                    selectedTint = selectedTint,
                    unselectedTint = unselectedTint,
                    onClick = { onNavigate(MineHostDestination.Console) },
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .clickable(onClick = onCreate),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_add),
                            contentDescription = "Create server",
                            tint = colors.contrast,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                AnvilNavItem(
                    iconRes = R.drawable.anvil_ic_folder,
                    contentDescription = "Files",
                    selected = currentRoute == MineHostDestination.Files.route,
                    selectedTint = selectedTint,
                    unselectedTint = unselectedTint,
                    onClick = { onNavigate(MineHostDestination.Files) },
                    modifier = Modifier.weight(1f),
                )
                AnvilNavItem(
                    iconRes = R.drawable.anvil_ic_nav_profile,
                    contentDescription = "Profile",
                    selected = currentRoute == MineHostDestination.Profile.route,
                    selectedTint = selectedTint,
                    unselectedTint = unselectedTint,
                    onClick = { onNavigate(MineHostDestination.Profile) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AnvilNavItem(
    iconRes: Int,
    contentDescription: String,
    selected: Boolean,
    selectedTint: Color,
    unselectedTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = if (selected) selectedTint else unselectedTint,
            modifier = Modifier.size(22.dp),
        )
    }
}
