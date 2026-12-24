package com.example.ui.servercreation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ServerEdition
import com.example.server.template.TemplateRegistry
import com.example.server.version.LiveCatalogStatus
import com.example.server.version.LiveEngineCatalogEntry
import com.example.ui.servercreation.CreateServerDraft
import com.example.ui.servercreation.CreateServerWizardViewModel
import com.example.ui.servercreation.WizardTheme
import com.example.ui.components.GlassCard
import kotlinx.coroutines.launch

/**
 * Live Engine Catalog Screen for displaying real-time engine versions.
 * This screen provides a searchable, filterable catalog of all available server engines
 * including PaperMC, Purpur, Nukkit variants, and other Minecraft server software.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EngineCatalogScreen(
    viewModel: CreateServerWizardViewModel,
    draft: CreateServerDraft,
    onEngineSelected: (engineId: String) -> Unit,
    onVersionSelected: (versionId: String) -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val catalogStatus by viewModel.catalogStatus.collectAsState()
    val catalogEntries by viewModel.catalogEntries.collectAsState()
    val searchQuery by viewModel.catalogSearchQuery.collectAsState()
    val selectedEngineId by viewModel.catalogSelectedEngineId.collectAsState()
    val selectedEdition by viewModel.catalogSelectedEdition.collectAsState()

    var showEngineFilter by remember { mutableStateOf(false) }
    var showEditionFilter by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Column {
            Text(
                "Live Engine Catalog",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = WizardTheme.PrimaryText
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Browse and discover server engines with real-time version information.",
                style = MaterialTheme.typography.bodySmall,
                color = WizardTheme.SecondaryText
            )
        }

        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { viewModel.updateCatalogSearchQuery(it) },
            label = { Text("Search engines or versions...") },
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = "Search")
            },
            trailingIcon = if (searchQuery.isNotBlank()) {
                {
                    IconButton(onClick = { viewModel.updateCatalogSearchQuery("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear search")
                    }
                }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        // Filter Chips Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
        ) {
            // Engine Filter Chip
            FilterChip(
                selected = showEngineFilter,
                onClick = { showEngineFilter = !showEngineFilter },
                label = {
                    Text(
                        selectedEngineId?.let {
                            TemplateRegistry.getTemplate(it)?.name ?: it
                        } ?: "All Engines"
                    )
                },
                trailingIcon = {
                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Filter engines")
                }
            )

            // Edition Filter Chip
            FilterChip(
                selected = showEditionFilter,
                onClick = { showEditionFilter = !showEditionFilter },
                label = {
                    Text(when (selectedEdition) {
                        ServerEdition.JAVA -> "Java Edition"
                        ServerEdition.BEDROCK -> "Bedrock Edition"
                        else -> "All Editions"
                    })
                }
            )

            // Refresh Button
            IconButton(
                onClick = {
                    scope.launch {
                        viewModel.refreshCatalog()
                    }
                },
                enabled = catalogStatus !is LiveCatalogStatus.Loading
            ) {
                val icon = when (catalogStatus) {
                    is LiveCatalogStatus.Loading -> Icons.Default.HourglassEmpty
                    else -> Icons.Default.Refresh
                }
                Icon(icon, contentDescription = "Refresh catalog")
            }
        }

        // Status Display
        when (catalogStatus) {
            is LiveCatalogStatus.Idle, is LiveCatalogStatus.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (catalogStatus is LiveCatalogStatus.Loading) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Fetching live engine versions...",
                                color = WizardTheme.SecondaryText,
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            Text(
                                "Search and filter engines below",
                                color = WizardTheme.SecondaryText,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            is LiveCatalogStatus.Error -> {
                val error = catalogStatus as LiveCatalogStatus.Error
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Catalog Error",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.error
                        )
                        Text(
                            error.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = WizardTheme.PrimaryText
                        )
                        if (error.retryEnabled) {
                            TextButton(onClick = {
                                scope.launch {
                                    viewModel.refreshCatalog()
                                }
                            }) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }

            is LiveCatalogStatus.Empty -> {
                val empty = catalogStatus as LiveCatalogStatus.Empty
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(
                        Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "No Engine Versions Available",
                            style = MaterialTheme.typography.titleMedium,
                            color = WizardTheme.PrimaryText
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            empty.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = WizardTheme.SecondaryText,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }

            is LiveCatalogStatus.Loaded -> {
                val loaded = catalogStatus as LiveCatalogStatus.Loaded
                val entries = catalogEntries

                if (entries.isEmpty()) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(
                            Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "No Matching Results",
                                style = MaterialTheme.typography.titleMedium,
                                color = WizardTheme.PrimaryText
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Try clearing filters or adjusting your search query.",
                                style = MaterialTheme.typography.bodySmall,
                                color = WizardTheme.SecondaryText
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(entries.distinctBy { it.versionId }, key = { it.versionId }) { entry ->
                            EngineCatalogEntryCard(
                                entry = entry,
                                onClick = {
                                    onEngineSelected(entry.engineId)
                                    onVersionSelected(entry.versionId)
                                }
                            )
                        }
                    }
                }
            }
        }

        // Engine Filter Dialog
        if (showEngineFilter) {
            EngineFilterDialog(
                selectedEngine = selectedEngineId,
                engineNames = TemplateRegistry.ALL_TEMPLATES.associate { it.id to it.name },
                onEngineSelected = {
                    viewModel.setCatalogEngineFilter(it)
                    showEngineFilter = false
                },
                onDismiss = { showEngineFilter = false }
            )
        }

        // Edition Filter Dialog
        if (showEditionFilter) {
            EditionFilterDialog(
                selectedEdition = selectedEdition,
                onEditionSelected = {
                    viewModel.setCatalogEditionFilter(it)
                    showEditionFilter = false
                },
                onDismiss = { showEditionFilter = false }
            )
        }
    }
}

/**
 * Displays a single engine catalog entry card.
 */
@Composable
private fun EngineCatalogEntryCard(
    entry: LiveEngineCatalogEntry,
    onClick: () -> Unit
) {
    val isJava = TemplateRegistry.isJavaEditionEngine(entry.engineId)

    // Determine compatibility status color
    val statusColor = when {
        !entry.available -> Color(0xFF97A2B5) // Disabled text color
        entry.deprecated -> WizardTheme.Warning
        entry.recommended -> WizardTheme.Success
        entry.historical -> Color(0xFFFF9D19) // Orange
        else -> WizardTheme.PrimaryBlue
    }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(WizardTheme.OptionCardRadius),
        color = Color.White,
        border = BorderStroke(1.dp, WizardTheme.Border)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Header Row
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = WizardTheme.PrimaryText
                        ),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        "${entry.engineName} • Build ${entry.versionName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WizardTheme.SecondaryText
                    )
                }

                // Status Tag
                if (entry.recommended && entry.available) {
                    Surface(
                        color = WizardTheme.Success.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            "Recommended",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = WizardTheme.Success,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                } else if (entry.historical) {
                    Surface(
                        color = Color(0xFFFF9D19).copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            "Historical",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color(0xFFFF9D19),
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                // Availability Icon
                if (!entry.available) {
                    Icon(
                        Icons.Default.Block,
                        contentDescription = "Unavailable",
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                } else if (entry.deprecated) {
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = "Deprecated",
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Available",
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Compatibility Info
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isJava) "Java Edition ${entry.recommendedBedrockVersion ?: entry.versionName}"
                        else "Bedrock ${entry.recommendedBedrockVersion ?: entry.versionName}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = WizardTheme.PrimaryText
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = statusColor.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = when {
                            !entry.available -> entry.unavailableReason ?: "Unavailable"
                            entry.deprecated -> entry.deprecatedReason ?: "Deprecated"
                            else -> entry.compatibilityLabel
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor
                    )
                }
            }

            // Details Row
            Text(
                entry.compatibilitySummary ?: entry.downloadUrl,
                style = MaterialTheme.typography.bodySmall,
                color = WizardTheme.SecondaryText,
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )

            // Java Version Info (for Java engines)
            if (isJava && entry.sha256 != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Code,
                        contentDescription = "Java",
                        tint = WizardTheme.SecondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Java ${entry.requiredJavaVersion}+ (verified)",
                        style = MaterialTheme.typography.labelSmall,
                        color = WizardTheme.SecondaryText
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = "Verified",
                        tint = WizardTheme.Success,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // File Size (if available)
            entry.fileSize?.let { size ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.InsertDriveFile,
                        contentDescription = "File size",
                        tint = WizardTheme.SecondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        formatFileSize(size),
                        style = MaterialTheme.typography.labelSmall,
                        color = WizardTheme.SecondaryText
                    )
                }
            }
        }
    }
}

/**
 * Dialog for filtering engines.
 */
@Composable
private fun EngineFilterDialog(
    selectedEngine: String?,
    engineNames: Map<String, String>,
    onEngineSelected: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Select Engine", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        },
        text = {
            Column(Modifier.height(300.dp)) {
                Text("All Engines", Modifier.clickable { onEngineSelected(null) }, style = MaterialTheme.typography.bodyMedium)
                Divider()
                LazyColumn {
                    items(engineNames.keys.toList()) { engineId ->
                        val name = engineNames[engineId] ?: engineId
                        Text(
                            name,
                            Modifier
                                .fillMaxWidth()
                                .clickable { onEngineSelected(engineId) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Dialog for filtering editions.
 */
@Composable
private fun EditionFilterDialog(
    selectedEdition: ServerEdition?,
    onEditionSelected: (ServerEdition?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Select Edition", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        },
        text = {
            Column {
                Text(
                    "All Editions",
                    Modifier.clickable { onEditionSelected(null) },
                    style = MaterialTheme.typography.bodyMedium
                )
                Divider()
                Text(
                    "Java Edition",
                    Modifier.clickable { onEditionSelected(ServerEdition.JAVA) },
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    "Bedrock Edition",
                    Modifier.clickable { onEditionSelected(ServerEdition.BEDROCK) },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Formats file size in human-readable format.
 */
@Composable
private fun formatFileSize(bytes: Long): String {
    return when {
        bytes >= 1_000_000 -> "${bytes / 1_000_000} MB"
        bytes >= 1_000 -> "${bytes / 1_000} KB"
        else -> "$bytes B"
    }
}
