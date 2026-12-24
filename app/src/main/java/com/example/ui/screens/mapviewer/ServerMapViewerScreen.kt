package com.example.ui.screens.mapviewer

import androidx.compose.runtime.Composable

@Composable
fun ServerMapViewerScreen(
    serverId: String,
    onReload: () -> Unit,
    onHideCoordinates: (Boolean) -> Unit,
    onError: (String) -> Unit
) {
    // Delegate to the actual screen implementation
    MapViewerScreen(
        serverId = serverId,
        onReload = onReload,
        onHideCoordinates = onHideCoordinates,
        onError = onError
    )
}
