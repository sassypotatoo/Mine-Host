package com.example.ui.screens.mapviewer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressBar
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebSettings
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Remember

@Composable
fun MapViewerScreen(
    serverId: String,
    onReload: () -> Unit,
    onHideCoordinates: (Boolean) -> Unit,
    onError: (String) -> Unit
) {
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf("") }

    val webView = AndroidView(
        factory = { context ->
            val webView = WebView(context)
            webView.settings.javaScriptEnabled = true
            webView.settings.domStorageEnabled = true
            webView.settings.useWideViewPort = true
            webView.settings.loadWithOverviewMode = true
            webView.settings.builtInZoomControls = true
            webView.webViewClient = object : WebViewClient() {
                override fun onReceivedError(
                    view: WebView?,
                    request: android.webkit.WebResourceRequest?,
                    errorCode: Int,
                    description: String?,
                    failingUrl: String?
                ) {
                    errorMessage = failingUrl ?: "Unknown error"
                    isLoading = false
                }
            }
            WebSettings().apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                builtInZoomControls = true
            }
            webView
        },
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        onParentDetached = {
            it.clearHistory()
            it.loadUrl("about:blank")
        }
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        contentAlignment = androidx.compose.ui.Alignment.Center
    ) {
        if (isLoading) {
            // Show loading indicator
            ProgressBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                showIndeterminate = true
            )
        } else if (errorMessage.isNotEmpty()) {
            // Show error UI with retry button
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
            ) {
                Text(
                    text = "Error: ${errorMessage}",
                    style = MaterialTheme.typography.bodyLarge
                )
                Button(onClick = onReload) {
                    Text("Retry")
                }
            }
        } else {
            // Show WebView content
            webView
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween
        ) {
            Text(
                text = "Server: ${serverId}",
                style = MaterialTheme.typography.titleMedium
            )
            Button(onClick = onReload) {
                Text("Reload")
            }
            ToggleButton(
                checked = false,
                onCheckedChange = { hide ->
                    onHideCoordinates(hide)
                },
                modifier = Modifier
                    .padding(start = 8.dp)
            ) {
                Text("Hide Coordinates")
            }
        }
    }
}