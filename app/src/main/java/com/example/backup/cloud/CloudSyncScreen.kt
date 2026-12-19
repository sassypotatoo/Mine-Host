package com.example.backup.cloud

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.components.UnavailableFeatureCard
import com.example.ui.theme.MineHostBlue

/**
 * Composable screen for cloud sync operations.
 * Displays cloud backup status and provides actions for sync operations.
 */
@Composable
fun CloudSyncScreen(
    manager: CloudSyncManager,
    modifier: Modifier = Modifier,
    onBackupClicked: () -> Unit = {},
    onRestoreClicked: () -> Unit = {}
) {
    val syncState by manager.syncState
    val isConfigured = manager.backupProvider.isConfigured

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Status Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalArrangement = Arrangement.Center) {
                Icon(
                    imageVector = Icons.Filled.Cloud,
                    contentDescription = null,
                    tint = if (isConfigured) MineHostBlue else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Cloud Sync",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            SyncStateChip(syncState = syncState)
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Configuration Status
        if (!isConfigured) {
            UnavailableFeatureCard(
                title = "Cloud Backup Not Configured",
                message = manager.backupProvider.unavailableReason ?: "Please configure Google Drive backup in settings."
            )
        } else {
            // Sync Status
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = "Connected to Google Drive",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Ready to backup and restore your servers",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        manager.stop()
                        onBackupClicked()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = syncState != CloudSyncState.SYNCING
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudUpload,
                        contentDescription = "Backup",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Backup")
                }

                OutlinedButton(
                    onClick = {
                        manager.stop()
                        onRestoreClicked()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = syncState != CloudSyncState.SYNCING
                ) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = "Restore",
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Restore")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Progress Indicator
            if (syncState == CloudSyncState.SYNCING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Syncing...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
    }
}

/**
 * Chip displaying the current sync state.
 */
@Composable
private fun SyncStateChip(syncState: CloudSyncState) {
    val (label, colors) = when (syncState) {
        CloudSyncState.DISCONNECTED -> "Disconnected" to ChipDefaults.chipColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        CloudSyncState.CONNECTING -> "Connecting" to ChipDefaults.chipColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        CloudSyncState.CONNECTED -> "Connected" to ChipDefaults.chipColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
        CloudSyncState.SYNCING -> "Syncing" to ChipDefaults.chipColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        CloudSyncState.ERROR -> "Error" to ChipDefaults.chipColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        CloudSyncState.STOPPING -> "Stopping" to ChipDefaults.chipColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    }

    AssistChip(
        onClick = {},
        label = { Text(label) },
        colors = colors,
        enabled = false
    )
}