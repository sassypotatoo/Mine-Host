package com.example.ui.screens.mapviewer

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
fun ServerMapViewerScreen(
    serverId: String,
    onReload: () -> Unit,
    onHideCoordinates: (Boolean) -> Unit,
    onError: (String) -> Unit
) {
    val context = LocalContext.current
    val webView = remember {
        AndroidView(
            factory = { ctx ->
                val webView = WebView(ctx)
                webView.settings.javaScriptEnabled = true
                webView.settings.domStorageEnabled = true
                webView.webViewClient = object : android.webkit.WebViewClient() {
                    override fun onReceivedError(
                        view: android.webkit.WebView?,
                        request: android.webkit.WebResourceRequest?,
                        error: android.webkit.WebResourceError?
                    ) {
                        if (error != null) {
                            onError(error.description ?: failingUrl ?: "Unknown error")
                        } else {
                            onError(failingUrl ?: "Unknown error")
                        }
                    }
                }
                android.webkit.WebSettings().apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                }
                webView
            },
            modifier = Modifier.fillMaxSize(),
            onParentDetached = {
                it.clearHistory()
                it.loadUrl("about:blank")
            }
        )
    }

    // Delegate to the actual screen implementation
    MapViewerScreen(
        serverId = serverId,
        onReload = onReload,
        onHideCoordinates = onHideCoordinates,
        onError = onError
    )
}