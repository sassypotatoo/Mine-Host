package com.example.ui.screens.plugins

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.data.PluginEntry
import com.example.server.ServerStatus
import com.example.ui.components.AnvilBannerCard
import com.example.ui.components.AnvilBottomSheet
import com.example.ui.components.AnvilChip
import com.example.ui.components.AnvilDeleteItemDialog
import com.example.ui.components.AnvilEmptyState
import com.example.ui.components.AnvilIconButton
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.AnvilSecondaryButton
import com.example.ui.components.AnvilSkeleton
import com.example.ui.components.AnvilSwitch
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Recovered Anvil mods/plugins UI (fragment_create_server.xml installedSection,
 * item_installed_addon.xml, sheet_addon_actions.xml, dotted_border_muted, bg_mods_search,
 * bg_settings_card) adapted onto MineHost's real plugin list, import, enable and remove flows.
 * MineHost plugins are local files without Modrinth metadata, so the sheet keeps the real
 * file name/size and states plainly that update checks are unavailable.
 */
@Composable
fun PluginManagerScreen(
    viewModel: MainViewModel,
    onNavigateToMarketplace: () -> Unit,
    serverId: String? = null,
    onBack: (() -> Unit)? = null,
) {
    val colors = AnvilThemeTokens.colors
    val plugins by viewModel.plugins.collectAsStateWithLifecycle()
    val loading by viewModel.pluginsLoading.collectAsStateWithLifecycle()
    val operationInProgress by viewModel.operationInProgress.collectAsStateWithLifecycle()
    val selectedServerId by viewModel.selectedServerId.collectAsStateWithLifecycle()
    val runtimeStates by viewModel.runtimeStates.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val ownerId = serverId ?: selectedServerId
    val profile = profiles.firstOrNull { it.id == ownerId }
    val status = ownerId?.let { runtimeStates[it]?.status } ?: ServerStatus.STOPPED
    val canModify = PluginPresentation.canModify(status)

    var selectedFilter by remember { mutableStateOf(PluginFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var actionTarget by remember { mutableStateOf<PluginEntry?>(null) }
    var removeTarget by remember { mutableStateOf<PluginEntry?>(null) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { viewModel.importPlugin(it, ownerId) }
    }
    LaunchedEffect(ownerId) {
        if (ownerId != null) {
            if (serverId != null) viewModel.selectServer(ownerId)
            viewModel.refreshPlugins(ownerId)
        }
    }

    val visible = PluginPresentation.filterPlugins(plugins, query, selectedFilter)

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        AnvilTopBar(
            title = PluginPresentation.TITLE,
            subtitle = profile?.name ?: "Server plugins",
            onBack = onBack,
            actions = {
                AnvilIconButton(
                    iconRes = R.drawable.anvil_ic_refresh,
                    contentDescription = "Refresh plugins",
                    onClick = { ownerId?.let { viewModel.refreshPlugins(it) } },
                    enabled = ownerId != null && !loading,
                    size = 40.dp,
                    corner = 12.dp,
                    iconSize = 18.dp,
                )
            },
        )
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.border))

        if (ownerId == null) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AnvilEmptyState(
                    iconRes = R.drawable.anvil_ic_lucide_server,
                    title = PluginPresentation.NO_SERVER_TITLE,
                    subtitle = PluginPresentation.NO_SERVER_SUBTITLE,
                    actionLabel = PluginPresentation.BROWSE_LABEL,
                    onAction = onNavigateToMarketplace,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!canModify) {
                    item(key = "running_banner") {
                        AnvilBannerCard(
                            iconRes = R.drawable.anvil_ic_warning,
                            title = PluginPresentation.RUNNING_TITLE,
                            subtitle = PluginPresentation.RUNNING_SUBTITLE,
                            iconContainerColor = colors.setupOrangeTint,
                            iconTint = colors.warn,
                        )
                    }
                }
                if (loading) {
                    item(key = "skeleton") { PluginSkeletonCard() }
                } else {
                    item(key = "installed") {
                        InstalledSectionCard(
                            plugins = plugins,
                            visible = visible,
                            filter = selectedFilter,
                            query = query,
                            canModify = canModify,
                            busy = operationInProgress,
                            onFilterChange = { selectedFilter = it },
                            onQueryChange = { query = it },
                            onPluginClick = { actionTarget = it },
                            onUploadClick = {
                                if (canModify && !operationInProgress) {
                                    launcher.launch(arrayOf("application/java-archive", "application/octet-stream", "*/*"))
                                }
                            },
                        )
                    }
                    item(key = "marketplace") {
                        AnvilSecondaryButton(
                            text = PluginPresentation.BROWSE_LABEL,
                            onClick = onNavigateToMarketplace,
                            leadingIconRes = R.drawable.anvil_ic_local_offer,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    actionTarget?.let { plugin ->
        AddonActionsSheet(
            plugin = plugin,
            busy = operationInProgress,
            canModify = canModify,
            onDismiss = { actionTarget = null },
            onToggle = { enable ->
                actionTarget = null
                viewModel.togglePlugin(plugin, enable, ownerId)
            },
            onRemove = {
                actionTarget = null
                removeTarget = plugin
            },
            onMarketplace = {
                actionTarget = null
                onNavigateToMarketplace()
            },
        )
    }

    removeTarget?.let { plugin ->
        AnvilDeleteItemDialog(
            title = PluginPresentation.removeTitle(plugin.name),
            description = PluginPresentation.removeDescription(),
            confirmLabel = "Remove",
            onConfirm = {
                removeTarget = null
                viewModel.removePlugin(plugin, removeConfiguration = false, serverId = ownerId)
            },
            onDismiss = { removeTarget = null },
        )
    }
}

@Composable
private fun InstalledSectionCard(
    plugins: List<PluginEntry>,
    visible: List<PluginEntry>,
    filter: PluginFilter,
    query: String,
    canModify: Boolean,
    busy: Boolean,
    onFilterChange: (PluginFilter) -> Unit,
    onQueryChange: (String) -> Unit,
    onPluginClick: (PluginEntry) -> Unit,
    onUploadClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = PluginPresentation.INSTALLED_LABEL,
                style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                color = colors.secondaryText,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${plugins.size}",
                style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                color = colors.secondaryText,
            )
        }
        AddonSearchField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 4.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PluginFilter.entries.forEach { entry ->
                AnvilChip(
                    text = PluginPresentation.countLabel(entry, plugins),
                    selected = entry == filter,
                    onClick = { onFilterChange(entry) },
                )
            }
        }
        when {
            plugins.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(colors.cardTinted),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_stack),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = colors.secondaryText,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = PluginPresentation.EMPTY_TITLE,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = PluginPresentation.EMPTY_SUBTITLE,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                        color = colors.secondaryText,
                    )
                }
            }
            visible.isEmpty() -> {
                Text(
                    text = PluginPresentation.NO_MATCHES,
                    style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
            else -> {
                visible.forEachIndexed { index, plugin ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp)
                                .height(1.dp)
                                .background(colors.border.copy(alpha = 0.6f)),
                        )
                    }
                    InstalledAddonRow(plugin = plugin, onClick = { onPluginClick(plugin) })
                }
            }
        }
        UploadPluginButton(
            enabled = canModify && !busy,
            onClick = onUploadClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp),
        )
    }
}

@Composable
private fun InstalledAddonRow(
    plugin: PluginEntry,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_stack),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = colors.secondaryText,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = plugin.name,
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = PluginPresentation.subtitle(plugin),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!plugin.enabled) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.highlightTint)
                    .border(1.dp, colors.accent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = PluginPresentation.OFF_BADGE,
                    style = AnvilTextStyles.Body.copy(fontSize = 10.sp, lineHeight = 13.sp),
                    color = colors.accent,
                )
            }
            Spacer(Modifier.width(6.dp))
        }
        Icon(
            painter = painterResource(R.drawable.anvil_ic_arrow_forward),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.secondaryText.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun AddonSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(colors.button)
            .border(1.dp, colors.border, RoundedCornerShape(8.dp))
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.anvil_ic_search),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = colors.secondaryText,
        )
        Spacer(Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = PluginPresentation.SEARCH_HINT,
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                    color = colors.secondaryText,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = AnvilTextStyles.Body.copy(fontSize = 14.sp, color = colors.contrast),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_close),
                    contentDescription = "Clear search",
                    modifier = Modifier.size(16.dp),
                    tint = colors.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun UploadPluginButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .background(if (enabled) colors.card else colors.cardTinted)
            .drawBehind {
                val stroke = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()), 0f),
                )
                drawRoundRect(
                    color = colors.border,
                    style = stroke,
                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                )
            }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_add),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.secondaryText,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = PluginPresentation.UPLOAD_LABEL,
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                color = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun PluginSkeletonCard() {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.card)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        AnvilSkeleton(modifier = Modifier.width(90.dp).height(12.dp))
        Spacer(Modifier.height(14.dp))
        repeat(3) { index ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnvilSkeleton(modifier = Modifier.size(40.dp), shape = RoundedCornerShape(8.dp))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    AnvilSkeleton(modifier = Modifier.width(150.dp).height(12.dp))
                    Spacer(Modifier.height(8.dp))
                    AnvilSkeleton(modifier = Modifier.width(100.dp).height(9.dp))
                }
            }
            if (index < 2) Spacer(Modifier.height(18.dp))
        }
        Spacer(Modifier.height(16.dp))
        AnvilSkeleton(modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(8.dp))
    }
}

@Composable
private fun AddonActionsSheet(
    plugin: PluginEntry,
    busy: Boolean,
    canModify: Boolean,
    onDismiss: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRemove: () -> Unit,
    onMarketplace: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    AnvilBottomSheet(onDismissRequest = onDismiss) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(colors.cardTinted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_stack),
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = colors.secondaryText,
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = plugin.name,
                    style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
                    color = colors.contrast,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = PluginPresentation.subtitle(plugin),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = PluginPresentation.UPDATE_NOTE,
            style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 17.sp),
            color = colors.secondaryText,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardTinted)
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = PluginPresentation.ENABLED_SWITCH,
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = PluginPresentation.ENABLED_HINT,
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                    color = colors.secondaryText,
                )
            }
            AnvilSwitch(
                checked = plugin.enabled,
                onCheckedChange = onToggle,
                enabled = canModify && !busy,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetOutlinedButton(
                label = "Marketplace",
                iconRes = R.drawable.anvil_ic_local_offer,
                tint = colors.secondaryText,
                borderColor = colors.border,
                enabled = true,
                onClick = onMarketplace,
                modifier = Modifier.weight(1f),
            )
            SheetOutlinedButton(
                label = "Remove",
                iconRes = R.drawable.anvil_ic_trash,
                tint = colors.danger,
                borderColor = colors.danger,
                enabled = canModify && !busy,
                onClick = onRemove,
                modifier = Modifier.weight(1f),
            )
        }
        if (!canModify) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = PluginPresentation.RUNNING_SUBTITLE,
                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                color = colors.warn,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun SheetOutlinedButton(
    label: String,
    iconRes: Int,
    tint: Color,
    borderColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    val content = if (enabled) tint else tint.copy(alpha = 0.4f)
    Row(
        modifier = modifier
            .height(50.dp)
            .clip(shape)
            .background(Color.Transparent)
            .border(1.dp, if (enabled) borderColor else borderColor.copy(alpha = 0.4f), shape)
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = content,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
            color = content,
            maxLines = 1,
        )
    }
}
