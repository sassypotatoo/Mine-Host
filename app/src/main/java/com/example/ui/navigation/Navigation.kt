package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.ui.screens.mapviewer.ServerMapViewerScreen

@Composable
fun Navigation(
    serverId: String,
    onReload: () -> Unit,
    onHideCoordinates: (Boolean) -> Unit,
    onError: (String) -> Unit
) {
    ServerMapViewerScreen(
        serverId = serverId,
        onReload = onReload,
        onHideCoordinates = onHideCoordinates,
        onError = onError
    )
}