package com.example.ui.screens.servers

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.server.NetworkUtils
import com.example.server.ServerStatus
import com.example.server.addons.MapViewerAddress
import com.example.ui.components.GlassCard
import com.example.ui.components.MineHostBrandHeader
import com.example.ui.theme.GreenSoft
import com.example.ui.theme.MineHostBackgroundBottom
import com.example.ui.theme.MineHostBackgroundTop
import com.example.ui.theme.MineHostCyan
import com.example.ui.theme.MineHostTextSecondary
import com.example.ui.theme.MineHostYellow

/** Where the map lives, per server. Defaults to the conventional local map port 8080. */
private const val DEFAULT_MAP_PORT = 8080

/**
 * In-app viewer for a server's live web map (Dynmap, BlueMap, squaremap, Plan, …).
 *
 * This deliberately does not ship a map server: a web map comes from a plugin or mod the owner
 * installs, so the screen opens whatever address serves it and stays honest about the two ways
 * that legitimately fails — the runtime is not online yet, and nothing is listening on that
 * port. The address is remembered per server, since the port is a user choice.
 */
@Composable
fun ServerMapViewerScreen(
    viewModel: MainViewModel,
    serverId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val runtimeStates by viewModel.runtimeStates.collectAsStateWithLifecycle()
    val profile = remember(serverId, profiles) { profiles.find { it.id == serverId } }
    val status = runtimeStates[serverId]?.status ?: ServerStatus.STOPPED
    val isOnline = status == ServerStatus.ONLINE

    val ipAddress by viewModel.ipAddress.collectAsStateWithLifecycle()
    val host = remember(profile, ipAddress) {
        profile?.let { NetworkUtils.getLocalIpAddress(context).ifBlank { ipAddress } }.orEmpty()
    }
    val prefs = remember { context.getSharedPreferences("minehost_ui_prefs", android.content.Context.MODE_PRIVATE) }
    val savedUrl = remember(serverId) { prefs.getString("map_url_$serverId", null) }
    val hideCoordinates = remember(serverId) { prefs.getBoolean("map_hide_coordinates_$serverId", false) }
    val defaultUrl = remember(serverId, host, profile?.mapEnabled, profile?.port, hideCoordinates) {
        if (profile?.mapEnabled == true) {
            MapViewerAddress.build(host, hideCoordinates)
                ?: defaultMapUrl(host, profile?.port ?: DEFAULT_MAP_PORT)
        } else {
            defaultMapUrl(host, profile?.port ?: DEFAULT_MAP_PORT)
        }
    }

    var urlInput by remember(serverId, savedUrl, defaultUrl) {
        mutableStateOf(savedUrl ?: defaultUrl)
    }
    var loadedUrl by remember(serverId, urlInput) { mutableStateOf(urlInput) }
    var isLoading by remember(urlInput) { mutableStateOf(false) }
    var errorText by remember(urlInput) { mutableStateOf<String?>(null) }
    var reloadToken by remember(urlInput) { mutableStateOf(0) }

    Column(
        Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(MineHostBackgroundTop, MineHostBackgroundBottom)))
    ) {
        MineHostBrandHeader(showBack = true, onBack = onBack, compact = true)
        Spacer(Modifier.height(8.dp))

        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = "Map Viewer",
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = profile?.name ?: "Server",
                fontSize = 13.sp,
                color = MineHostTextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                modifier = Modifier.weight(1f),
                label = { Text("Map address") },
                placeholder = { Text("http://<host>:8080") },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onGo = {
                        val normalized = normalizeUrl(urlInput)
                        prefs.edit().putString("map_url_$serverId", normalized).apply()
                        loadedUrl = normalized
                        errorText = null
                        isLoading = true
                    }
                ),
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = {
                    val normalized = normalizeUrl(urlInput)
                    prefs.edit().putString("map_url_$serverId", normalized).apply()
                    loadedUrl = normalized
                    errorText = null
                    isLoading = true
                    reloadToken++
                },
                modifier = Modifier.height(56.dp)
            ) { Icon(Icons.Outlined.Public, contentDescription = "Open map") }
        }

        Spacer(Modifier.height(12.dp))

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                !isOnline -> OfflineMapNotice(onOpenUrlExternally = { urlInput = normalizeUrl(urlInput); loadedUrl = urlInput; reloadToken++ })
                else -> {
                    Box(Modifier.fillMaxSize()) {
                        MapWebView(
                            url = loadedUrl,
                            reloadToken = reloadToken,
                            onLoadingChanged = { isLoading = it },
                            onError = { errorText = it }
                        )
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.TopCenter).padding(16.dp),
                                color = MineHostCyan
                            )
                        }
                        errorText?.let { message ->
                            MapErrorNotice(message = message) {
                                errorText = null
                                isLoading = true
                                reloadToken++
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Forces a scheme and drops trailing whitespace so the WebView never loads a bare hostname. */
private fun normalizeUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return trimmed
    return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "http://$trimmed"
}

private fun defaultMapUrl(host: String, port: Int): String =
    "http://${host.ifBlank { "localhost" }}:$port"

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MapWebView(
    url: String,
    reloadToken: Int,
    onLoadingChanged: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    // A WebView is a stateful View: one instance for the screen's lifetime, kept in Compose state
    // so recomposition never builds a second one and the page survives rotation.
    val context = LocalContext.current
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }

    androidx.compose.runtime.LaunchedEffect(url, reloadToken) {
        if (url.isBlank()) return@LaunchedEffect
        onLoadingChanged(true)
        runCatching { webView.loadUrl(url) }
            .onFailure { onLoadingChanged(false) }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier.fillMaxSize()
    ) { view ->
        view.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                onLoadingChanged(true)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                onLoadingChanged(false)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                // Sub-resource failures (a tile or a stylesheet) must not replace a live map.
                if (request?.isForMainFrame == true) {
                    onLoadingChanged(false)
                    val description = error?.description?.toString().orEmpty()
                    onError(
                        if (description.isBlank()) {
                            "Nothing is reachable at ${request.url}"
                        } else {
                            "$description — nothing is reachable at ${request.url}"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineMapNotice(onOpenUrlExternally: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(GreenSoft.copy(alpha = 0.2f), RoundedCornerShape(36.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Map, null, tint = MineHostYellow, modifier = Modifier.size(34.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Start the server to view its map",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "A web map is served by a plugin or mod once the server is online. You can still open the address now — it will report whether anything is listening.",
                color = MineHostTextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onOpenUrlExternally) {
                Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Try anyway")
            }
        }
    }
}

@Composable
private fun MapErrorNotice(message: String, onRetry: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC0F172A))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Map unavailable",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "$message\n\nInstall a web map plugin (Dynmap, BlueMap, squaremap, Plan) or check the port above.",
                    color = MineHostTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onRetry) {
                    Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Retry")
                }
            }
        }
    }
}