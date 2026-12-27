package com.example.ui.screens.servers

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.server.NetworkUtils
import com.example.ui.components.AnvilMapWebView
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * In-app live world map, recreated from Anvil's fragment_map_viewer.xml and MapViewerFragment.
 *
 * The map page is served by the squaremap plugin inside the running server, using the device's
 * local IPv4 address. An existing per-server address override (map_url_<serverId>) is still
 * honored for servers configured with the older editor.
 */
@Composable
fun ServerMapViewerScreen(
    viewModel: MainViewModel,
    serverId: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val colors = AnvilThemeTokens.colors
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val profile = remember(serverId, profiles) { profiles.find { it.id == serverId } }
    val title = MapViewerPresentation.title(profile?.name)

    val prefs = remember { context.getSharedPreferences("minehost_ui_prefs", Context.MODE_PRIVATE) }
    val savedUrl = remember(serverId) { prefs.getString("map_url_$serverId", null) }
    val hideCoordinates = remember(serverId) { prefs.getBoolean("map_hide_coordinates_$serverId", false) }

    var localIp by remember { mutableStateOf(NetworkUtils.getLocalIpAddress(context)) }
    val url = remember(localIp, savedUrl, hideCoordinates) {
        MapViewerPresentation.resolveUrl(localIp, savedUrl, hideCoordinates)
    }
    var errorText by remember(url) {
        mutableStateOf(if (url == null) MapViewerPresentation.NO_NETWORK else null)
    }
    var loading by remember(url) { mutableStateOf(url != null) }
    var reloadNonce by remember { mutableIntStateOf(0) }

    fun load() {
        val host = NetworkUtils.getLocalIpAddress(context)
        localIp = host
        val resolved = MapViewerPresentation.resolveUrl(host, savedUrl, hideCoordinates)
        loading = resolved != null
        errorText = if (resolved == null) MapViewerPresentation.NO_NETWORK else null
        reloadNonce++
    }

    Column(Modifier.fillMaxSize().background(colors.background)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_arrow_back),
                    contentDescription = "Back",
                    tint = colors.primaryText,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text(
                text = title,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                style = AnvilTextStyles.Body.copy(
                    fontWeight = FontWeight.Normal,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                ),
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable { load() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_refresh),
                    contentDescription = MapViewerPresentation.RELOAD,
                    tint = colors.primaryText,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        Box(Modifier.fillMaxSize()) {
            val activeError = errorText
            if (url != null && activeError == null) {
                AnvilMapWebView(
                    url = url,
                    zoomControls = true,
                    reloadKey = reloadNonce,
                    onPageFinished = { loading = false },
                    onMainFrameError = {
                        loading = false
                        errorText = MapViewerPresentation.LOAD_ERROR
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (activeError != null) {
                MapErrorState(
                    message = activeError,
                    onRetry = { load() },
                )
            } else if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = colors.accent,
                )
            }
        }
    }
}

@Composable
private fun MapErrorState(
    message: String,
    onRetry: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.anvil_ic_map),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = message,
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(22.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.highlight,
                contentColor = colors.background,
            ),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
        ) {
            Text(
                text = MapViewerPresentation.RETRY,
                style = AnvilTextStyles.Button.copy(fontSize = 14.sp, lineHeight = 18.sp),
            )
        }
    }
}
