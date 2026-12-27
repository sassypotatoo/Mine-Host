package com.example.ui.screens.dashboard

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.server.NetworkUtils
import com.example.ui.components.AnvilBottomSheet
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilMapWebView
import com.example.ui.screens.servers.MapViewerPresentation
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Live map sheet shown during real Chunky pre-generation, recreated from Anvil's
 * view_pregen_map.xml / Y1/t4. The status line is the real pre-generation status; the map URL
 * always hides coordinates. An honest error/retry state is shown if the page cannot load.
 */
@Composable
fun PregenMapSheet(
    statusText: String,
    onDismissRequest: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    var localIp by remember { mutableStateOf(NetworkUtils.getLocalIpAddress(context)) }
    val url = remember(localIp) { MapViewerPresentation.pregenUrl(localIp) }
    var loading by remember(url) { mutableStateOf(url != null) }
    var errorText by remember(url) {
        mutableStateOf(if (url == null) MapViewerPresentation.NO_NETWORK else null)
    }
    var reloadNonce by remember { mutableIntStateOf(0) }

    fun retry() {
        val host = NetworkUtils.getLocalIpAddress(context)
        localIp = host
        val resolved = MapViewerPresentation.pregenUrl(host)
        loading = resolved != null
        errorText = if (resolved == null) MapViewerPresentation.NO_NETWORK else null
        reloadNonce++
    }

    AnvilBottomSheet(onDismissRequest = onDismissRequest) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = MapViewerPresentation.TITLE,
                modifier = Modifier.weight(1f),
                style = AnvilTextStyles.CardTitle.copy(fontSize = 18.sp, lineHeight = 24.sp),
                color = colors.contrast,
            )
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    color = colors.secondaryText,
                    strokeWidth = 2.dp,
                )
            }
        }
        Box(Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
            if (statusText.isNotBlank()) {
                Text(
                    text = statusText,
                    style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                )
            }
        }
        AnvilCard(
            shape = RoundedCornerShape(14.dp),
            containerColor = colors.cardElevated,
            borderColor = colors.border,
            contentPadding = PaddingValues(0.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
            ) {
                val activeError = errorText
                if (url != null && activeError == null) {
                    AnvilMapWebView(
                        url = url,
                        zoomControls = false,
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
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(colors.cardElevated)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_map),
                            contentDescription = null,
                            tint = colors.secondaryText,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = activeError,
                            style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                            color = colors.secondaryText,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { retry() },
                            shape = RoundedCornerShape(22.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.highlight,
                                contentColor = colors.background,
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = MapViewerPresentation.RETRY,
                                style = AnvilTextStyles.Button.copy(fontSize = 14.sp, lineHeight = 18.sp),
                            )
                        }
                    }
                }
            }
        }
    }
}
