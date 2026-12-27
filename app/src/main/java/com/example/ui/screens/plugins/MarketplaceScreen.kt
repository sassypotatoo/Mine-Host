package com.example.ui.screens.plugins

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.data.ServerProfile
import com.example.marketplace.MarketplaceCategory
import com.example.marketplace.MarketplaceInstaller
import com.example.marketplace.MarketplaceItem
import com.example.plugins.CompatibilityState
import com.example.ui.components.AnvilBannerCard
import com.example.ui.components.AnvilBottomSheet
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilChip
import com.example.ui.components.AnvilEmptyState
import com.example.ui.components.AnvilIconButton
import com.example.ui.components.AnvilIconContainer
import com.example.ui.components.AnvilSkeleton
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * MineHost's real signed marketplace catalog presented with the recovered Anvil browse styling
 * (view_browse_filters / item_modrinth_mod): search field, category chips, verified item cards,
 * per-engine compatibility and real install actions. No Modrinth API or invented metadata is shown.
 */
@Composable
fun MarketplaceScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    val catalog by viewModel.marketplaceCatalog.collectAsStateWithLifecycle()
    val error by viewModel.marketplaceError.collectAsStateWithLifecycle()
    val loading by viewModel.marketplaceLoading.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val operationInProgress by viewModel.operationInProgress.collectAsStateWithLifecycle()
    val selectedProfileId by viewModel.selectedServerId.collectAsStateWithLifecycle()

    var chosenServerId by remember { mutableStateOf<String?>(null) }
    var pickerOpen by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<MarketplaceCategory?>(null) }
    var query by remember { mutableStateOf("") }
    var expandedItemIds by remember { mutableStateOf(setOf<String>()) }

    LaunchedEffect(profiles, selectedProfileId) {
        val valid = profiles.any { it.id == chosenServerId }
        if (!valid) {
            chosenServerId = selectedProfileId?.takeIf { id -> profiles.any { it.id == id } }
                ?: profiles.firstOrNull()?.id
        }
    }

    val selectedProfile = profiles.firstOrNull { it.id == chosenServerId }
    val allItems = catalog?.items.orEmpty()
    val enabledItems = allItems.filter { it.enabled }
    val categories = MarketplaceCategory.values().filter { category -> enabledItems.any { it.category == category } }
    val visibleItems = MarketplacePresentation.filterItems(allItems, selectedCategory, query)

    Column(modifier = Modifier.fillMaxSize().background(colors.background)) {
        AnvilTopBar(
            title = MarketplacePresentation.TITLE,
            subtitle = selectedProfile?.name ?: MarketplacePresentation.SUBTITLE,
            onBack = onBack,
            actions = {
                if (loading) {
                    Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = colors.accent,
                        )
                    }
                } else {
                    AnvilIconButton(
                        iconRes = R.drawable.anvil_ic_refresh,
                        contentDescription = MarketplacePresentation.RELOAD_LABEL,
                        onClick = { viewModel.refreshMarketplaceCatalog() },
                        enabled = !operationInProgress,
                        size = 40.dp,
                        corner = 12.dp,
                        iconSize = 18.dp,
                    )
                }
            },
        )
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.border))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "server_selector") {
                ServerSelectorCard(
                    profile = selectedProfile,
                    onClick = { pickerOpen = true },
                )
            }

            item(key = "catalog_status") {
                AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AnvilIconContainer(
                            iconRes = R.drawable.anvil_ic_shield,
                            size = 30.dp,
                            corner = 10.dp,
                            iconSize = 16.dp,
                            containerColor = colors.highlightTint,
                            tint = colors.accent,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = catalog?.let {
                                    MarketplacePresentation.revisionLabel(it.revision, it.items.size)
                                } ?: MarketplacePresentation.NO_CATALOG,
                                style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp),
                                color = colors.primaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val generatedAt = catalog?.generatedAt
                            if (!generatedAt.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Generated $generatedAt",
                                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                                    color = colors.secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (error != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = error.orEmpty(),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                            color = colors.danger,
                        )
                    }
                }
            }

            if (operationInProgress) {
                item(key = "install_progress") {
                    AnvilBannerCard(
                        iconRes = R.drawable.anvil_ic_download,
                        title = "Installing verified item",
                        subtitle = "MineHost is verifying the checksum and installing into the selected server. Keep the app open.",
                    )
                }
            }

            if (catalog != null) {
                item(key = "search") {
                    MarketplaceSearchField(
                        value = query,
                        onValueChange = { query = it },
                    )
                }
                if (categories.isNotEmpty()) {
                    item(key = "categories") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AnvilChip(
                                text = "All",
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                            )
                            categories.forEach { category ->
                                AnvilChip(
                                    text = MarketplacePresentation.categoryLabel(category),
                                    selected = selectedCategory == category,
                                    onClick = { selectedCategory = category },
                                )
                            }
                        }
                    }
                }
                item(key = "count") {
                    Text(
                        text = MarketplacePresentation.resultCountLabel(visibleItems.size),
                        style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 1.sp),
                        color = colors.secondaryText,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
            }

            when {
                loading && catalog == null -> {
                    items(count = 3) { MarketplaceSkeletonCard() }
                }
                catalog == null -> {
                    item(key = "no_catalog") {
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
                            AnvilEmptyState(
                                iconRes = R.drawable.anvil_ic_local_offer,
                                title = MarketplacePresentation.NO_CATALOG,
                                subtitle = error ?: MarketplacePresentation.NO_ITEMS_SUBTITLE,
                                actionLabel = MarketplacePresentation.RELOAD_LABEL,
                                onAction = { viewModel.refreshMarketplaceCatalog() },
                            )
                        }
                    }
                }
                visibleItems.isEmpty() -> {
                    item(key = "empty") {
                        Box(modifier = Modifier.fillMaxWidth().padding(top = 24.dp), contentAlignment = Alignment.Center) {
                            if (enabledItems.isEmpty()) {
                                AnvilEmptyState(
                                    iconRes = R.drawable.anvil_ic_local_offer,
                                    title = MarketplacePresentation.NO_ITEMS_TITLE,
                                    subtitle = MarketplacePresentation.NO_ITEMS_SUBTITLE,
                                )
                            } else {
                                AnvilEmptyState(
                                    iconRes = R.drawable.anvil_ic_search,
                                    title = "No matches",
                                    subtitle = "No verified items match this search or category filter.",
                                    actionLabel = "Clear filters",
                                    onAction = {
                                        query = ""
                                        selectedCategory = null
                                    },
                                )
                            }
                        }
                    }
                }
                else -> {
                    items(visibleItems, key = { it.itemId }) { item ->
                        MarketplaceItemCard(
                            item = item,
                            selectedProfile = selectedProfile,
                            busy = operationInProgress,
                            expanded = item.itemId in expandedItemIds,
                            onToggleExpanded = {
                                expandedItemIds = if (item.itemId in expandedItemIds) {
                                    expandedItemIds - item.itemId
                                } else {
                                    expandedItemIds + item.itemId
                                }
                            },
                            onInstall = {
                                viewModel.installMarketplaceItem(
                                    item = item,
                                    worldChoice = MarketplaceInstaller.WorldChoice.IMPORT_AS_ANOTHER,
                                    serverId = chosenServerId,
                                )
                            },
                        )
                    }
                }
            }
        }
    }

    if (pickerOpen) {
        AnvilBottomSheet(
            onDismissRequest = { pickerOpen = false },
            title = MarketplacePresentation.SELECT_SERVER_LABEL,
            subtitle = "Installs go only to the exact server selected here.",
        ) {
            if (profiles.isEmpty()) {
                Text(
                    text = "No server profiles exist yet. Create a server before installing marketplace items.",
                    style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                    color = colors.secondaryText,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    profiles.forEach { profile ->
                        ServerPickerRow(
                            profile = profile,
                            selected = profile.id == chosenServerId,
                            onClick = {
                                chosenServerId = profile.id
                                pickerOpen = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerSelectorCard(
    profile: ServerProfile?,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    AnvilCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnvilIconContainer(
                iconRes = R.drawable.anvil_ic_lucide_server,
                size = 38.dp,
                corner = 10.dp,
                iconSize = 19.dp,
                containerColor = colors.highlightTint,
                tint = colors.accent,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = MarketplacePresentation.SELECT_SERVER_LABEL,
                    style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 0.8.sp),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = profile?.let {
                        MarketplacePresentation.serverLabel(it.name, it.engineId, it.id)
                    } ?: MarketplacePresentation.NO_SERVER,
                    style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                    color = colors.contrast,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                painter = painterResource(R.drawable.anvil_ic_arrow_down),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun ServerPickerRow(
    profile: ServerProfile,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.highlightTint else colors.card)
            .border(1.dp, if (selected) colors.accent else colors.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = profile.name,
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                color = colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = MarketplacePresentation.serverIdentity(profile.engineId, profile.id),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_check),
                contentDescription = "Selected",
                modifier = Modifier.size(18.dp),
                tint = colors.accent,
            )
        }
    }
}

@Composable
private fun MarketplaceSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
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
                    text = MarketplacePresentation.SEARCH_HINT,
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
private fun MarketplaceItemCard(
    item: MarketplaceItem,
    selectedProfile: ServerProfile?,
    busy: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onInstall: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val engineId = selectedProfile?.engineId
    val selectedState = MarketplacePresentation.compatibilityState(item, engineId)
    val engines = (MarketplacePresentation.supportedEngines.map { it.first } + item.compatibility.keys).distinct()

    AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(colors.cardTinted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(categoryIcon(item.category)),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = colors.secondaryText,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name,
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp),
                    color = colors.contrast,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = MarketplacePresentation.itemMeta(item),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.description.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = item.description,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                        color = colors.primaryText,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = MarketplacePresentation.licenseLine(item),
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                    color = colors.secondaryText,
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (selectedProfile != null) {
                val engineName = engineDisplayName(selectedProfile.engineId)
                AnvilChip(
                    text = "$engineName: ${MarketplacePresentation.compatibilityLabel(selectedState)}",
                    selected = selectedState == CompatibilityState.VERIFIED ||
                        selectedState == CompatibilityState.COMPATIBLE,
                    modifier = Modifier.weight(1f, fill = false),
                )
            } else {
                Text(
                    text = "Select a server to check compatibility",
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                    color = colors.secondaryText,
                )
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (expanded) {
                        MarketplacePresentation.COMPATIBILITY_HIDE
                    } else {
                        MarketplacePresentation.COMPATIBILITY_DETAILS
                    },
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    painter = painterResource(
                        if (expanded) R.drawable.anvil_ic_arrow_up else R.drawable.anvil_ic_arrow_down,
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = colors.secondaryText,
                )
            }
        }

        if (expanded) {
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.cardTinted)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                engines.forEach { itemEngineId ->
                    val line = MarketplacePresentation.engineCompatibilityLine(
                        item = item,
                        engineId = itemEngineId,
                        displayName = engineDisplayName(itemEngineId),
                    )
                    Text(
                        text = line,
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp),
                        color = if (itemEngineId == engineId) colors.contrast else colors.secondaryText,
                    )
                    val reason = item.compatibility[itemEngineId]?.reason
                    if (!reason.isNullOrBlank()) {
                        Text(
                            text = reason,
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 10.sp),
                            color = colors.secondaryText,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        CompactInstallButton(
            text = MarketplacePresentation.actionLabel(item, engineId),
            enabled = MarketplacePresentation.actionEnabled(item, engineId, busy),
            onClick = onInstall,
        )
    }
}

@Composable
private fun CompactInstallButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(if (enabled) colors.accent else colors.cardTinted)
            .border(1.dp, if (enabled) colors.accent else colors.border, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = AnvilTextStyles.Button.copy(fontSize = 14.sp),
            color = if (enabled) colors.background else colors.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
    }
}

@Composable
private fun MarketplaceSkeletonCard() {
    AnvilCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            AnvilSkeleton(modifier = Modifier.size(44.dp), shape = RoundedCornerShape(12.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                AnvilSkeleton(modifier = Modifier.fillMaxWidth(0.7f).height(14.dp))
                Spacer(Modifier.height(8.dp))
                AnvilSkeleton(modifier = Modifier.fillMaxWidth(0.5f).height(10.dp))
                Spacer(Modifier.height(8.dp))
                AnvilSkeleton(modifier = Modifier.fillMaxWidth().height(10.dp))
                Spacer(Modifier.height(8.dp))
                AnvilSkeleton(modifier = Modifier.fillMaxWidth(0.8f).height(10.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        AnvilSkeleton(modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(50))
    }
}

private fun engineDisplayName(engineId: String): String =
    MarketplacePresentation.supportedEngines.firstOrNull { it.first == engineId }?.second ?: engineId

private fun categoryIcon(category: MarketplaceCategory): Int = when (category) {
    MarketplaceCategory.PLUGIN -> R.drawable.anvil_ic_lucide_puzzle
    MarketplaceCategory.BEHAVIOR_PACK -> R.drawable.anvil_ic_stack
    MarketplaceCategory.RESOURCE_PACK -> R.drawable.anvil_ic_block
    MarketplaceCategory.WORLD_TEMPLATE -> R.drawable.anvil_ic_map
    MarketplaceCategory.SEED -> R.drawable.anvil_ic_seed
    MarketplaceCategory.SERVER_TEMPLATE -> R.drawable.anvil_ic_lucide_server
    MarketplaceCategory.JAVA_MOD -> R.drawable.anvil_ic_cog
}
