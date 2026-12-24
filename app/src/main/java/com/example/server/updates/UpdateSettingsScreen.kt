package com.example.server.updates

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.example.R
import com.example.data.AppSettingsState
import com.example.data.NotificationSettingsState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateSettingsScreen(
    viewModel: UpdateSettingsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scrollState = rememberScrollState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.update_settings_title)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Automatic Update Checks Setting
            SettingCard(
                title = stringResource(R.string.automatic_update_checks_title),
                description = stringResource(R.string.automatic_update_checks_description)
            ) {
                SwitchSettingRow(
                    title = stringResource(R.string.enable_automatic_checks),
                    description = stringResource(R.string.enable_automatic_checks_description),
                    checked = uiState.appSettings.automaticEngineUpdateChecks,
                    onCheckedChange = { viewModel.setAutomaticEngineUpdateChecks(it) }
                )
            }

            // Release Sources Section
            SettingCard(
                title = stringResource(R.string.release_sources_title),
                description = stringResource(R.string.release_sources_description)
            ) {
                ReleaseSourceList(
                    sources = uiState.availableSources,
                    onSourceToggle = { source -> viewModel.toggleReleaseSource(source) }
                )
            }

            // Last Check Status Section
            if (uiState.lastCheckedAt != null) {
                SettingCard(
                    title = stringResource(R.string.last_check_status),
                    description = stringResource(R.string.last_check_status_description)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Last successful check: ${formatTimestamp(uiState.lastCheckedAt)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (uiState.detectedReleases.isNotEmpty()) {
                            Text(
                                text = "Detected releases: ${uiState.detectedReleases.size}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (uiState.pendingUpdates.isNotEmpty()) {
                            Text(
                                text = "Pending updates: ${uiState.pendingUpdates.size}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Check Now Button
            Button(
                onClick = { viewModel.checkForUpdatesManually() },
                modifier = Modifier.fillMaxWidth(),
                enabled = !uiState.isChecking
            ) {
                if (uiState.isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.checking_for_updates))
                } else {
                    Text(stringResource(R.string.check_now_button))
                }
            }

            // Error Display
            val checkError = uiState.checkError
            if (checkError != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.update_check_failed),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = checkError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Success Display
            val checkSuccessMessage = uiState.checkSuccessMessage
            if (checkSuccessMessage != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.check_successful),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = checkSuccessMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun SettingCard(
    title: String,
    description: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 4.dp),
                color = MaterialTheme.colorScheme.outline
            )

            content()
        }
    }
}

@Composable
private fun SwitchSettingRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun ReleaseSourceList(
    sources: List<ReleaseSource>,
    onSourceToggle: (ReleaseSource) -> Unit
) {
    if (sources.isEmpty()) {
        Text(
            text = stringResource(R.string.no_sources_available),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        sources.forEach { source ->
            ReleaseSourceItem(
                source = source,
                onToggle = { onSourceToggle(source) }
            )
        }
    }
}

@Composable
private fun ReleaseSourceItem(
    source: ReleaseSource,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = source.name,
                style = MaterialTheme.typography.bodyLarge
            )

            Text(
                text = source.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "Status: ${formatReleaseStatus(source)}",
                style = MaterialTheme.typography.bodySmall,
                color = when (source.status) {
                    ReleaseSourceStatus.ENABLED -> MaterialTheme.colorScheme.primary
                    ReleaseSourceStatus.DISABLED -> MaterialTheme.colorScheme.onSurfaceVariant
                    ReleaseSourceStatus.ERROR -> MaterialTheme.colorScheme.error
                }
            )
        }

        Switch(
            checked = source.isEnabled,
            onCheckedChange = { onToggle() }
        )
    }
}

@Composable
private fun formatReleaseStatus(source: ReleaseSource): String {
    return when (source.status) {
        ReleaseSourceStatus.ENABLED -> stringResource(R.string.status_enabled)
        ReleaseSourceStatus.DISABLED -> stringResource(R.string.status_disabled)
        ReleaseSourceStatus.ERROR -> stringResource(R.string.status_error)
    }
}

@Composable
private fun formatTimestamp(timestamp: Long?): String {
    if (timestamp == null) return stringResource(R.string.never)

    val now = System.currentTimeMillis()
    val diff = now - timestamp

    return when {
        diff < 60_000 -> stringResource(R.string.just_now)
        diff < 3_600_000 -> {
            val minutes = diff / 60_000
            "$minutes minute${if (minutes != 1L) "s" else ""} ago"
        }
        diff < 86_400_000 -> {
            val hours = diff / 3_600_000
            "$hours hour${if (hours != 1L) "s" else ""} ago"
        }
        else -> {
            val days = diff / 86_400_000
            "$days day${if (days != 1L) "s" else ""} ago"
        }
    }
}

// ViewModel and data classes for the settings screen
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class UpdateSettingsViewModel(
    private val updateManager: SelfHostedUpdateManager? = null
) : androidx.lifecycle.ViewModel() {

    private val _uiState = MutableStateFlow(UpdateSettingsUiState())
    val uiState: StateFlow<UpdateSettingsUiState> = _uiState.asStateFlow()

    fun setAutomaticEngineUpdateChecks(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            appSettings = _uiState.value.appSettings.copy(
                automaticEngineUpdateChecks = enabled
            )
        )
    }

    fun toggleReleaseSource(source: ReleaseSource) {
        val updatedSources = _uiState.value.availableSources.map {
            if (it.id == source.id) {
                it.copy(isEnabled = !it.isEnabled)
            } else {
                it
            }
        }
        _uiState.value = _uiState.value.copy(
            availableSources = updatedSources
        )
    }

    fun checkForUpdatesManually() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isChecking = true,
                checkError = null,
                checkSuccessMessage = null
            )

            try {
                val result = updateManager?.checkManually()
                if (result != null) {
                    when (result) {
                        is ReleaseCheckResult.Success -> {
                            _uiState.value = _uiState.value.copy(
                                isChecking = false,
                                checkSuccessMessage = "Found ${result.newReleaseCount} new release(s)"
                            )
                        }
                        is ReleaseCheckResult.PartialSuccess -> {
                            _uiState.value = _uiState.value.copy(
                                isChecking = false,
                                checkSuccessMessage = "Found ${result.newReleaseCount} new release(s), but some sources failed",
                                checkError = "Sources failed: ${result.failures.joinToString { it.message }}"
                            )
                        }
                        is ReleaseCheckResult.Failure -> {
                            _uiState.value = _uiState.value.copy(
                                isChecking = false,
                                checkError = "Update check failed: ${result.failures.joinToString { it.message }}"
                            )
                        }
                        is ReleaseCheckResult.AlreadyRunning -> {
                            _uiState.value = _uiState.value.copy(
                                isChecking = false,
                                checkError = "Update check is already running"
                            )
                        }
                        is ReleaseCheckResult.SkippedCooldown -> {
                            _uiState.value = _uiState.value.copy(
                                isChecking = false,
                                checkError = "Update check skipped due to cooldown"
                            )
                        }
                    }
                } else {
                    _uiState.value = _uiState.value.copy(
                        isChecking = false,
                        checkError = "No update manager configured"
                    )
                }
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isChecking = false,
                    checkError = e.message ?: "Unknown error"
                )
            }
        }
    }
}

data class UpdateSettingsUiState(
    val appSettings: AppSettingsState = AppSettingsState(),
    val availableSources: List<ReleaseSource> = emptyList(),
    val detectedReleases: List<DetectedEngineRelease> = emptyList(),
    val pendingUpdates: List<DetectedEngineRelease> = emptyList(),
    val isChecking: Boolean = false,
    val checkError: String? = null,
    val checkSuccessMessage: String? = null,
    val lastCheckedAt: Long? = null
)

data class ReleaseSource(
    val id: String,
    val name: String,
    val description: String,
    val isEnabled: Boolean,
    val status: ReleaseSourceStatus = ReleaseSourceStatus.ENABLED
)

enum class ReleaseSourceStatus {
    ENABLED,
    DISABLED,
    ERROR
}