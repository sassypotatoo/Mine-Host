package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AnvilSpaceGrotesk
import com.example.ui.theme.AnvilThemeTokens

/**
 * Recovered Anvil hub hero card (fragment_create_server.xml hubHeroCard):
 * 14dp card, 56dp artwork tile with 8dp radius, 17sp bold name, 13sp MOTD,
 * 16dp arrow, divider, and three equal stats: Version / Memory / Max players.
 */
@Composable
fun AnvilHubHeroCard(
    serverName: String,
    motd: String,
    version: String,
    memoryLabel: String,
    maxPlayersLabel: String,
    customIconPath: String?,
    activeWorldPath: String?,
    iconStyle: String?,
    iconSeed: Int?,
    serverId: String?,
    onIdentityClick: () -> Unit,
    onVersionClick: () -> Unit,
    onMemoryClick: () -> Unit,
    onPlayersClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val iconShape = RoundedCornerShape(8.dp)
    AnvilCard(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onIdentityClick)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(iconShape)
                    .background(colors.background)
                    .border(1.dp, colors.border, iconShape),
                contentAlignment = Alignment.Center,
            ) {
                ServerWorldArtwork(
                    customIconPath = customIconPath,
                    activeWorldPath = activeWorldPath,
                    modifier = Modifier.fillMaxSize(),
                    corner = 8.dp,
                    iconStyle = iconStyle,
                    serverName = serverName,
                    iconSeed = iconSeed,
                    serverId = serverId,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                Text(
                    text = serverName,
                    fontFamily = AnvilSpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    lineHeight = 22.sp,
                    color = colors.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = motd,
                    fontFamily = AnvilSpaceGrotesk,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Icon(
                painter = painterResource(R.drawable.anvil_ic_arrow_forward),
                contentDescription = stringResource(R.string.create_server_wizard_tab_general),
                tint = colors.secondaryText,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(16.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.border),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.Start,
        ) {
            AnvilHubStat(
                label = stringResource(R.string.create_server_hub_stat_version),
                value = version,
                onClick = onVersionClick,
                modifier = Modifier.weight(1f),
            )
            AnvilHubStatDivider()
            AnvilHubStat(
                label = stringResource(R.string.create_server_hub_stat_memory),
                value = memoryLabel,
                onClick = onMemoryClick,
                modifier = Modifier.weight(1f),
            )
            AnvilHubStatDivider()
            AnvilHubStat(
                label = stringResource(R.string.create_server_hub_stat_players),
                value = maxPlayersLabel,
                onClick = onPlayersClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AnvilHubStatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight()
            .background(AnvilThemeTokens.colors.border),
    )
}

@Composable
private fun AnvilHubStat(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
    ) {
        Text(
            text = label.uppercase(),
            fontFamily = AnvilSpaceGrotesk,
            fontWeight = FontWeight.Normal,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            letterSpacing = 0.1.em,
            color = colors.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            fontFamily = AnvilSpaceGrotesk,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            color = colors.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}
