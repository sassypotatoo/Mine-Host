package com.example.ui.screens.servers

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.R
import com.example.data.ServerEdition
import com.example.server.ServerStatus
import com.example.server.players.PlayerCommandBuilder
import com.example.server.players.PlayerDirectoryData
import com.example.server.players.PlayerEntry
import com.example.server.players.PlayerFilter
import com.example.server.players.PlayerGameMode
import com.example.server.players.PlayerManagerLogic
import com.example.server.players.PlayerManagerState
import com.example.server.players.PlayerWorldStats
import com.example.ui.components.AnvilConfirmDialog
import com.example.ui.components.AnvilTextInputDialog
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

private val PlayerDanger = Color(0xFFF87171)
private val PlayerAccent = Color(0xFF4ADE80)
private val PlayerSelectedPillBackground = Color(0x1A4ADE80)
private val PlayerOpColor = Color(0xFFFBBF24)
private val PlayerOpBackground = Color(0x33FBBF24)
private val PlayerBanBackground = Color(0x33F87171)
private val PlayerAvatarTint = Color(0xFF8A9A8A)
private val PlayerBlue = Color(0xFF60A5FA)
private val PlayerFood = Color(0xFFFB923C)
private val PlayerOfflineColor = Color(0xFFB3B3B3)
private val PlayerOfflineBackground = Color(0x33B3B3B3)
private val PlayerSurvival = Color(0xFF39D353)
private val PlayerCreative = Color(0xFF60A5FA)
private val PlayerAdventure = Color(0xFFFB923C)
private val PlayerSpectator = Color(0xFFB3B3B3)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerPlayersScreen(
    viewModel: MainViewModel,
    serverId: String,
    onClose: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val profiles by viewModel.profiles.collectAsState()
    val runtimeStates by viewModel.runtimeStates.collectAsState()
    val playersByServer by viewModel.playersByServer.collectAsState()
    val managers by viewModel.playerManagers.collectAsState()
    val accessLists by viewModel.playerAccessListsByServer.collectAsState()
    val profile = profiles.firstOrNull { it.id == serverId }
    val edition = profile?.edition ?: ServerEdition.BEDROCK
    val status = runtimeStates[serverId]?.status ?: ServerStatus.STOPPED
    val onlineNames = playersByServer[serverId].orEmpty().filter { it.online }.map { it.name }
    val manager = managers[serverId] ?: PlayerManagerState()
    val directory = manager.directory ?: PlayerDirectoryData()
    val accessState = accessLists[serverId]

    LaunchedEffect(serverId, status) {
        viewModel.refreshPlayerManager(serverId)
        viewModel.refreshPlayerAccessLists(serverId)
    }

    val visibleFilters = remember(edition) { PlayerManagerLogic.visibleFilters(edition) }
    var selectedFilter by remember { mutableStateOf(PlayerFilter.ONLINE) }
    LaunchedEffect(edition) {
        if (selectedFilter !in visibleFilters) selectedFilter = PlayerFilter.ONLINE
    }
    var query by remember { mutableStateOf("") }
    var selectedEntry by remember { mutableStateOf<PlayerEntry?>(null) }

    val onlineEntries = remember(onlineNames, directory, edition) {
        PlayerManagerLogic.buildOnlineEntries(onlineNames, directory, edition)
    }
    val filterEntries = remember(selectedFilter, onlineEntries, directory, edition) {
        PlayerManagerLogic.entriesForFilter(selectedFilter, onlineEntries, directory, edition)
    }
    val entries = remember(filterEntries, query) {
        PlayerManagerLogic.search(filterEntries, query)
    }
    val onlineCount = onlineEntries.size
    val serverName = profile?.name ?: ""
    val maxPlayers = profile?.maxPlayers ?: 0
    val subtitle = stringResource(R.string.players_subtitle, onlineCount, maxPlayers, serverName)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 10.dp)
            .padding(horizontal = 8.dp),
    ) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .padding(top = 16.dp, bottom = 18.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.players_title),
                    style = AnvilTextStyles.Hero.copy(fontSize = 24.sp, lineHeight = 29.sp, letterSpacing = 0.sp),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.button)
                    .clickable(onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_close),
                    contentDescription = stringResource(R.string.cd_close),
                    modifier = Modifier.size(18.dp),
                    tint = colors.secondaryText,
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            visibleFilters.forEach { filter ->
                val selected = filter == selectedFilter
                val count = PlayerManagerLogic.countFor(filter, onlineCount, directory)
                FilterPill(
                    filter = filter,
                    count = count,
                    selected = selected,
                    onClick = { selectedFilter = filter },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.card)
                .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_search),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.secondaryText,
            )
            Spacer(Modifier.width(12.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = AnvilTextStyles.Body.copy(fontSize = 15.sp, color = colors.contrast),
                cursorBrush = SolidColor(colors.accent),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.players_search_hint),
                                style = AnvilTextStyles.Body.copy(fontSize = 15.sp),
                                color = colors.secondaryText,
                            )
                        }
                        inner()
                    }
                },
            )
        }
        Spacer(Modifier.height(12.dp))

        Column(Modifier.weight(1f).fillMaxWidth()) {
            val error = manager.error ?: accessState?.error
            if (!error.isNullOrBlank()) {
                Text(
                    text = error,
                    style = AnvilTextStyles.BodySmall,
                    color = PlayerDanger,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
            if (entries.isEmpty()) {
                Text(
                    text = stringResource(
                        if (selectedFilter == PlayerFilter.ONLINE) R.string.players_empty
                        else R.string.players_empty_generic
                    ),
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                    color = colors.secondaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 32.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    itemsIndexed(entries, key = { index, entry -> index.toString() + ":" + entry.name }) { _, entry ->
                        PlayerRow(
                            entry = entry,
                            trailingIcon = R.drawable.anvil_ic_more_vert,
                            onClick = { selectedEntry = entry },
                        )
                    }
                }
            }
        }
    }

    selectedEntry?.let { entry ->
        PlayerActionSheet(
            viewModel = viewModel,
            serverId = serverId,
            edition = edition,
            entry = entry,
            onlineEntries = onlineEntries,
            onDismiss = { selectedEntry = null },
        )
    }
}

@Composable
private fun FilterPill(
    filter: PlayerFilter,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(50)
    val contentColor = if (selected) PlayerAccent else colors.secondaryText
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) PlayerSelectedPillBackground else colors.button)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) PlayerAccent else colors.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(filter.iconRes),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = contentColor,
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = stringResource(filter.labelRes),
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 18.sp),
            color = contentColor,
        )
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 22.dp)
                .clip(RoundedCornerShape(50))
                .background(if (selected) PlayerAccent else Color(0x33FFFFFF))
                .padding(horizontal = 7.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = count.toString(),
                style = AnvilTextStyles.Body.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp),
                color = if (selected) colors.background else colors.secondaryText,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PlayerRow(
    entry: PlayerEntry,
    @DrawableRes trailingIcon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.card)
                .then(if (entry.online) Modifier else Modifier.alpha(0.4f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_person),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                tint = PlayerAvatarTint,
            )
        }
        Column(
            modifier = Modifier.weight(1f).padding(start = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.name,
                    style = AnvilTextStyles.Body.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp),
                    color = colors.contrast.copy(alpha = if (entry.online) 1f else 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (entry.isOp) {
                    SmallBadge(
                        text = stringResource(R.string.player_op_badge),
                        color = PlayerOpColor,
                        background = PlayerOpBackground,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                if (entry.isBanned) {
                    SmallBadge(
                        text = stringResource(R.string.player_ban_badge),
                        color = PlayerDanger,
                        background = PlayerBanBackground,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            entry.gameMode?.let { mode ->
                Spacer(Modifier.height(4.dp))
                GamemodeBadge(mode = mode)
            }
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(trailingIcon),
                contentDescription = stringResource(R.string.cd_player_options),
                modifier = Modifier.fillMaxSize(),
                tint = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun SmallBadge(
    text: String,
    color: Color,
    background: Color,
    modifier: Modifier = Modifier,
    verticalPadding: Int = 1,
    horizontalPadding: Int = 6,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .padding(horizontal = horizontalPadding.dp, vertical = verticalPadding.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = AnvilTextStyles.Body.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 12.sp),
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun GamemodeBadge(mode: PlayerGameMode) {
    SmallBadge(
        text = stringResource(mode.labelRes),
        color = gamemodeColor(mode),
        background = gamemodeBackground(mode),
        verticalPadding = 2,
        horizontalPadding = 7,
    )
}

private fun gamemodeColor(mode: PlayerGameMode): Color = when (mode) {
    PlayerGameMode.SURVIVAL -> PlayerSurvival
    PlayerGameMode.CREATIVE -> PlayerCreative
    PlayerGameMode.ADVENTURE -> PlayerAdventure
    PlayerGameMode.SPECTATOR -> PlayerSpectator
}

private fun gamemodeBackground(mode: PlayerGameMode): Color = when (mode) {
    PlayerGameMode.SURVIVAL -> Color(0x3339D353)
    PlayerGameMode.CREATIVE -> Color(0x3360A5FA)
    PlayerGameMode.ADVENTURE -> Color(0x33FB923C)
    PlayerGameMode.SPECTATOR -> Color(0x33B3B3B3)
}

private sealed class PendingPermission {
    abstract val newValue: Boolean
    abstract val command: String?
    abstract val danger: Boolean
    abstract val titleRes: Int
    abstract val messageRes: Int
    abstract val iconRes: Int

    data class Op(val current: Boolean, override val command: String?) : PendingPermission() {
        override val newValue = !current
        override val danger = false
        override val titleRes = if (current) R.string.player_op_revoke_title else R.string.player_op_grant_title
        override val messageRes = if (current) R.string.player_op_revoke_msg else R.string.player_op_grant_msg
        override val iconRes = R.drawable.anvil_ic_shield
    }

    data class Whitelist(val current: Boolean, override val command: String?) : PendingPermission() {
        override val newValue = !current
        override val danger = false
        override val titleRes =
            if (current) R.string.player_whitelist_remove_title else R.string.player_whitelist_add_title
        override val messageRes =
            if (current) R.string.player_whitelist_remove_msg else R.string.player_whitelist_add_msg
        override val iconRes = R.drawable.anvil_ic_check_box
    }

    data class Ban(val current: Boolean, override val command: String?) : PendingPermission() {
        override val newValue = !current
        override val danger = newValue
        override val titleRes = if (current) R.string.player_pardon_confirm_title else R.string.player_ban_confirm_title
        override val messageRes = if (current) R.string.player_pardon_confirm_msg else R.string.player_ban_confirm_msg
        override val iconRes = R.drawable.anvil_ic_block
    }
}

private enum class ActionConfirm { KICK, KILL }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerActionSheet(
    viewModel: MainViewModel,
    serverId: String,
    edition: ServerEdition,
    entry: PlayerEntry,
    onlineEntries: List<PlayerEntry>,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isOp by remember(entry) { mutableStateOf(entry.isOp) }
    var isWhitelisted by remember(entry) { mutableStateOf(entry.isWhitelisted) }
    var isBanned by remember(entry) { mutableStateOf(entry.isBanned) }
    var selectedGameMode by remember(entry) {
        mutableStateOf(entry.gameMode ?: PlayerGameMode.SURVIVAL)
    }
    var gameModeMenuOpen by remember { mutableStateOf(false) }
    var pendingPermission by remember { mutableStateOf<PendingPermission?>(null) }
    var pendingConfirm by remember { mutableStateOf<ActionConfirm?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }
    var whisperOpen by remember { mutableStateOf(false) }
    var stats by remember(entry) { mutableStateOf<PlayerWorldStats?>(null) }

    LaunchedEffect(entry, serverId) {
        stats = viewModel.loadPlayerWorldStats(serverId, entry.name, entry.uuid)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.background,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 16.dp, bottom = 24.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 18.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.card),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_person),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        tint = PlayerAvatarTint,
                    )
                }
                Column(Modifier.weight(1f).padding(start = 14.dp)) {
                    Text(
                        text = entry.name,
                        style = AnvilTextStyles.Hero.copy(fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = 0.sp),
                        color = colors.contrast,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        entry.gameMode?.let { GamemodeBadge(it) }
                        if (!entry.online) {
                            SmallBadge(
                                text = stringResource(R.string.player_offline_badge),
                                color = PlayerOfflineColor,
                                background = PlayerOfflineBackground,
                                verticalPadding = 2,
                                horizontalPadding = 7,
                            )
                        }
                        entry.position?.let { position ->
                            Row(
                                modifier = Modifier.padding(start = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.anvil_ic_location_pin),
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                    tint = colors.secondaryText,
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = PlayerManagerLogic.formatPosition(position),
                                    style = AnvilTextStyles.BodySmall.copy(
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                    ),
                                    color = colors.secondaryText,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            val worldStats = stats
            if (worldStats != null && worldStats.hasAny) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.player_stats_title),
                        style = AnvilTextStyles.Body.copy(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 16.sp,
                            letterSpacing = 0.96.sp,
                        ),
                        color = colors.secondaryText,
                    )
                    if (entry.online) {
                        Text(
                            text = stringResource(R.string.player_stats_hint),
                            style = AnvilTextStyles.Body.copy(fontSize = 10.sp, lineHeight = 13.sp),
                            color = colors.secondaryText,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f).padding(start = 8.dp),
                        )
                    }
                }
                StatsCard(stats = worldStats)
            }

            Text(
                text = stringResource(R.string.player_permissions_title),
                style = AnvilTextStyles.Body.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 16.sp,
                    letterSpacing = 0.96.sp,
                ),
                color = colors.secondaryText,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.card)
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
            ) {
                PermissionRow(
                    iconRes = R.drawable.anvil_ic_shield,
                    iconTint = colors.accent,
                    title = stringResource(R.string.player_operator),
                    description = stringResource(R.string.player_operator_desc),
                    checked = isOp,
                    onCheckedChange = {
                        pendingPermission = PendingPermission.Op(
                            current = isOp,
                            command = if (isOp) PlayerCommandBuilder.deop(entry.name, edition)
                            else PlayerCommandBuilder.op(entry.name, edition),
                        )
                    },
                )
                CardDivider()
                PermissionRow(
                    iconRes = R.drawable.anvil_ic_check_box,
                    iconTint = PlayerBlue,
                    title = stringResource(R.string.player_whitelist),
                    description = stringResource(R.string.player_whitelist_desc),
                    checked = isWhitelisted,
                    onCheckedChange = {
                        pendingPermission = PendingPermission.Whitelist(
                            current = isWhitelisted,
                            command = if (isWhitelisted) PlayerCommandBuilder.whitelistRemove(entry.name, edition)
                            else PlayerCommandBuilder.whitelistAdd(entry.name, edition),
                        )
                    },
                )
                CardDivider()
                PermissionRow(
                    iconRes = R.drawable.anvil_ic_block,
                    iconTint = PlayerDanger,
                    title = stringResource(R.string.player_banned),
                    description = stringResource(R.string.player_banned_desc),
                    checked = isBanned,
                    onCheckedChange = {
                        pendingPermission = PendingPermission.Ban(
                            current = isBanned,
                            command = if (isBanned) PlayerCommandBuilder.pardon(entry.name, edition)
                            else PlayerCommandBuilder.ban(entry.name, edition),
                        )
                    },
                )
                if (entry.online) {
                    CardDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_gamepad),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                            tint = colors.contrast,
                        )
                        Text(
                            text = stringResource(R.string.player_gamemode),
                            style = AnvilTextStyles.Body.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 20.sp,
                            ),
                            color = colors.contrast,
                            modifier = Modifier.weight(1f).padding(start = 14.dp),
                        )
                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.button)
                                    .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                                    .clickable { gameModeMenuOpen = true }
                                    .defaultMinSize(minWidth = 130.dp)
                                    .padding(start = 12.dp, end = 32.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(selectedGameMode.labelRes),
                                    style = AnvilTextStyles.Body.copy(fontSize = 16.sp, lineHeight = 20.sp),
                                    color = colors.contrast,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.anvil_ic_arrow_down),
                                contentDescription = null,
                                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp).size(18.dp),
                                tint = colors.primaryText,
                            )
                            DropdownMenu(
                                expanded = gameModeMenuOpen,
                                onDismissRequest = { gameModeMenuOpen = false },
                                shape = RoundedCornerShape(12.dp),
                                containerColor = colors.card,
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp,
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                            ) {
                                PlayerGameMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(mode.labelRes),
                                                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                                color = colors.primaryText,
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                        onClick = {
                                            gameModeMenuOpen = false
                                            if (mode != selectedGameMode) {
                                                val changed = viewModel.executePlayerCommand(
                                                    serverId,
                                                    PlayerCommandBuilder.gamemode(entry.name, mode, edition),
                                                )
                                                if (changed) selectedGameMode = mode
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            if (entry.online) {
                Text(
                    text = stringResource(R.string.player_quick_actions_title),
                    style = AnvilTextStyles.Body.copy(
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp,
                        letterSpacing = 0.96.sp,
                    ),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QuickActionTile(
                        iconRes = R.drawable.anvil_ic_heart,
                        iconTint = colors.accent,
                        label = stringResource(R.string.player_action_heal),
                        labelColor = colors.contrast,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            viewModel.executePlayerCommand(
                                serverId,
                                PlayerCommandBuilder.heal(entry.name, edition),
                            )
                        },
                    )
                    QuickActionTile(
                        iconRes = R.drawable.anvil_ic_food,
                        iconTint = PlayerFood,
                        label = stringResource(R.string.player_action_feed),
                        labelColor = colors.contrast,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            viewModel.executePlayerCommand(
                                serverId,
                                PlayerCommandBuilder.feed(entry.name, edition),
                            )
                        },
                    )
                    QuickActionTile(
                        iconRes = R.drawable.anvil_ic_skull,
                        iconTint = PlayerDanger,
                        label = stringResource(R.string.player_action_kill),
                        labelColor = PlayerDanger,
                        modifier = Modifier.weight(1f),
                        onClick = { pendingConfirm = ActionConfirm.KILL },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    QuickActionTile(
                        iconRes = R.drawable.anvil_ic_swap,
                        iconTint = PlayerBlue,
                        label = stringResource(R.string.player_action_teleport),
                        labelColor = colors.contrast,
                        modifier = Modifier.weight(1f),
                        onClick = { pickerOpen = true },
                    )
                    QuickActionTile(
                        iconRes = R.drawable.anvil_ic_message,
                        iconTint = colors.accent,
                        label = stringResource(R.string.player_action_whisper),
                        labelColor = colors.contrast,
                        modifier = Modifier.weight(1f),
                        onClick = { whisperOpen = true },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = if (entry.online) 10.dp else 0.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.player_action_close),
                        style = AnvilTextStyles.Body.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                        color = colors.secondaryText,
                    )
                }
                if (entry.online) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(50))
                            .border(1.dp, PlayerDanger, RoundedCornerShape(50))
                            .clickable { pendingConfirm = ActionConfirm.KICK },
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.anvil_ic_logout),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = PlayerDanger,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.player_action_kick),
                                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                color = PlayerDanger,
                            )
                        }
                    }
                }
            }
        }
    }

    pendingPermission?.let { pending ->
        val title = stringResource(pending.titleRes, entry.name)
        AnvilConfirmDialog(
            title = title,
            message = stringResource(pending.messageRes),
            confirmLabel = stringResource(R.string.player_action_confirm),
            iconRes = pending.iconRes,
            danger = pending.danger,
            onConfirm = {
                val sent = viewModel.executePlayerCommand(serverId, pending.command)
                if (sent) {
                    when (pending) {
                        is PendingPermission.Op -> isOp = pending.newValue
                        is PendingPermission.Whitelist -> isWhitelisted = pending.newValue
                        is PendingPermission.Ban -> isBanned = pending.newValue
                    }
                }
                pendingPermission = null
            },
            onDismiss = { pendingPermission = null },
        )
    }

    pendingConfirm?.let { confirm ->
        when (confirm) {
            ActionConfirm.KICK -> AnvilConfirmDialog(
                title = stringResource(R.string.player_kick_confirm_title, entry.name),
                message = stringResource(R.string.player_kick_confirm_msg),
                confirmLabel = stringResource(R.string.player_action_kick),
                iconRes = R.drawable.anvil_ic_logout,
                danger = true,
                onConfirm = {
                    val sent = viewModel.executePlayerCommand(
                        serverId,
                        PlayerCommandBuilder.kick(entry.name, edition),
                    )
                    pendingConfirm = null
                    if (sent) {
                        onDismiss()
                    }
                },
                onDismiss = { pendingConfirm = null },
            )
            ActionConfirm.KILL -> AnvilConfirmDialog(
                title = stringResource(R.string.player_kill_confirm_title, entry.name),
                message = null,
                confirmLabel = stringResource(R.string.player_action_kill),
                iconRes = R.drawable.anvil_ic_skull,
                danger = true,
                onConfirm = {
                    viewModel.executePlayerCommand(
                        serverId,
                        PlayerCommandBuilder.kill(entry.name, edition),
                    )
                    pendingConfirm = null
                },
                onDismiss = { pendingConfirm = null },
            )
        }
    }

    if (pickerOpen) {
        val candidates = remember(onlineEntries, entry.name) {
            onlineEntries.filter { !it.name.equals(entry.name, ignoreCase = true) }
        }
        PlayerPickerSheet(
            sourceName = entry.name,
            candidates = candidates,
            onDismiss = { pickerOpen = false },
            onPick = { target ->
                viewModel.executePlayerCommand(
                    serverId,
                    PlayerCommandBuilder.teleport(entry.name, target, edition),
                )
                pickerOpen = false
            },
        )
    }

    if (whisperOpen) {
        AnvilTextInputDialog(
            title = stringResource(R.string.player_whisper_title, entry.name),
            hint = stringResource(R.string.player_whisper_hint),
            confirmLabel = stringResource(R.string.player_whisper_send),
            iconRes = R.drawable.anvil_ic_message,
            onConfirm = { message ->
                if (message.isNotBlank()) {
                    viewModel.executePlayerCommand(
                        serverId,
                        PlayerCommandBuilder.whisper(entry.name, message, edition),
                    )
                }
                whisperOpen = false
            },
            onDismiss = { whisperOpen = false },
        )
    }
}

@Composable
private fun PermissionRow(
    @DrawableRes iconRes: Int,
    iconTint: Color,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = iconTint,
        )
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                text = title,
                style = AnvilTextStyles.Body.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp),
                color = colors.contrast,
            )
            Text(
                text = description,
                style = AnvilTextStyles.Body.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.secondaryText,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = colors.accent,
                checkedBorderColor = colors.accent,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = colors.border,
                uncheckedBorderColor = colors.border,
            ),
        )
    }
}

@Composable
private fun CardDivider() {
    val colors = AnvilThemeTokens.colors
    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
}

@Composable
private fun StatsCard(stats: PlayerWorldStats) {
    val colors = AnvilThemeTokens.colors
    val playtime = PlayerManagerLogic.playTimeParts(stats.playTimeTicks)
    val playtimeText = if (playtime.first > 0L) {
        stringResource(R.string.player_stat_time_hm, playtime.first, playtime.second)
    } else {
        stringResource(R.string.player_stat_time_m, playtime.second)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(bottom = 0.dp),
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            StatCell(
                iconRes = R.drawable.anvil_ic_timer,
                value = playtimeText,
                label = stringResource(R.string.player_stat_playtime),
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            StatCell(
                iconRes = R.drawable.anvil_ic_stat_walk,
                value = formatDistance(stats.walkCm),
                label = stringResource(R.string.player_stat_walked),
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            StatCell(
                iconRes = R.drawable.anvil_ic_stat_fly,
                value = formatDistance(stats.aviateCm),
                label = stringResource(R.string.player_stat_flown),
                modifier = Modifier.weight(1f),
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.border))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            StatCell(
                iconRes = R.drawable.anvil_ic_stat_mined,
                value = PlayerManagerLogic.formatCount(stats.blocksMined),
                label = stringResource(R.string.player_stat_mined),
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            StatCell(
                iconRes = R.drawable.anvil_ic_stat_sword,
                value = PlayerManagerLogic.formatCount(stats.mobKills),
                label = stringResource(R.string.player_stat_mobs),
                modifier = Modifier.weight(1f),
            )
            StatDivider()
            StatCell(
                iconRes = R.drawable.anvil_ic_skull,
                value = PlayerManagerLogic.formatCount(stats.deaths),
                label = stringResource(R.string.player_stat_deaths),
                modifier = Modifier.weight(1f),
            )
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun StatDivider() {
    val colors = AnvilThemeTokens.colors
    Box(Modifier.width(1.dp).fillMaxHeight().background(colors.border))
}

@Composable
private fun StatCell(
    @DrawableRes iconRes: Int,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier.padding(vertical = 18.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = colors.secondaryText,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = AnvilTextStyles.Body.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 22.sp),
            color = colors.contrast,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = AnvilTextStyles.Body.copy(fontSize = 11.sp, lineHeight = 14.sp),
            color = colors.secondaryText,
            maxLines = 1,
        )
    }
}

@Composable
private fun formatDistance(cm: Long): String {
    return if (PlayerManagerLogic.isKilometerDistance(cm)) {
        stringResource(R.string.player_stat_dist_km, PlayerManagerLogic.distanceMeters(cm) / 1000.0)
    } else {
        stringResource(R.string.player_stat_dist_m, PlayerManagerLogic.distanceMeters(cm).toLong())
    }
}

@Composable
private fun QuickActionTile(
    @DrawableRes iconRes: Int,
    iconTint: Color,
    label: String,
    labelColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = iconTint,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = AnvilTextStyles.Body.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, lineHeight = 17.sp),
            color = labelColor,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayerPickerSheet(
    sourceName: String,
    candidates: List<PlayerEntry>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.background,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 16.dp, bottom = 24.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .padding(bottom = 18.dp)
                        .size(width = 40.dp, height = 4.dp)
                        .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
                )
            }
            Text(
                text = stringResource(R.string.player_teleport_title, sourceName),
                style = AnvilTextStyles.Hero.copy(fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = 0.sp),
                color = colors.contrast,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (candidates.isEmpty()) {
                    Text(
                        text = stringResource(R.string.player_teleport_empty),
                        style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                        color = colors.secondaryText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(vertical = 32.dp),
                    )
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        itemsIndexed(candidates, key = { index, player -> index.toString() + ":" + player.name }) { _, player ->
                            PlayerRow(
                                entry = player,
                                trailingIcon = R.drawable.anvil_ic_arrow_forward,
                                onClick = { onPick(player.name) },
                            )
                        }
                    }
                }
            }
        }
    }
}
