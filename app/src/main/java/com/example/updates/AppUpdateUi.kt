package com.example.updates

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.backend.BackendRegistry
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.launch

/**
 * Recreated Anvil app update flow (screen_app_update_required.xml,
 * sheet_app_update.xml, view_app_update_progress.xml).
 *
 * Every state comes from the real AppUpdateProvider bound in BackendRegistry.
 * With the pending provider bound no update is ever reported and no download runs.
 */
@Composable
fun AppUpdateProgressView(
    progress: Int?,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Text(
            text = label,
            style = AnvilTextStyles.Body.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.primaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        if (progress == null) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = colors.accent,
                trackColor = colors.border,
            )
        } else {
            LinearProgressIndicator(
                progress = { AppUpdatePresentation.progressFraction(progress) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp),
                color = colors.accent,
                trackColor = colors.border,
            )
        }
    }
}

@Composable
private fun UpdateDownloadAction(
    update: AppUpdateInfo,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val scope = rememberCoroutineScope()
    val fallbackError = stringResource(R.string.app_update_failed)
    var downloading by remember(update) { mutableStateOf(false) }
    var progress by remember(update) { mutableStateOf<Int?>(null) }
    var error by remember(update) { mutableStateOf<String?>(null) }
    var openingInstaller by remember(update) { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (!error.isNullOrBlank()) {
            Text(
                text = error.orEmpty(),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp),
                color = colors.danger,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
            )
        }
        if (downloading || openingInstaller) {
            AppUpdateProgressView(
                progress = if (openingInstaller) 100 else progress,
                label = if (openingInstaller) {
                    stringResource(R.string.app_update_opening_installer)
                } else {
                    val pct = progress
                    if (pct == null) {
                        stringResource(R.string.app_update_downloading_indeterminate)
                    } else {
                        stringResource(R.string.app_update_downloading, pct)
                    }
                },
            )
        } else {
            Button(
                onClick = {
                    error = null
                    downloading = true
                    progress = null
                    scope.launch {
                        BackendRegistry.appUpdates.downloadAndInstall(update) { pct ->
                            progress = AppUpdatePresentation.clampProgress(pct)
                        }.fold(
                            onSuccess = {
                                downloading = false
                                openingInstaller = true
                            },
                            onFailure = { failure ->
                                downloading = false
                                progress = null
                                error = failure.message?.takeIf { it.isNotBlank() }
                                    ?: fallbackError
                            },
                        )
                    }
                },
                enabled = !downloading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (update.required) colors.highlight else colors.accent,
                    contentColor = if (update.required) Color.Black else colors.background,
                ),
            ) {
                Text(
                    text = stringResource(
                        if (!error.isNullOrBlank()) R.string.app_update_try_again
                        else R.string.app_update_now,
                    ),
                    style = AnvilTextStyles.Button.copy(
                        fontSize = 15.sp,
                        letterSpacing = 0.9.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun UpdateVersionTag(update: AppUpdateInfo, currentVersionName: String) {
    val colors = AnvilThemeTokens.colors
    val text = AppUpdatePresentation.versionChange(currentVersionName, update.latestVersionName) ?: return
    Box(
        modifier = Modifier
            .background(colors.cardTinted, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = AnvilTextStyles.Body.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.accent,
        )
    }
}

@Composable
private fun ServerRunningWarning() {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.cardElevated, RoundedCornerShape(12.dp))
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.anvil_ic_info),
            contentDescription = stringResource(R.string.cd_warning),
            tint = colors.warn,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.app_update_required_server_running),
            style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = colors.secondaryText,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Recreated screen_app_update_required.xml as a non-dismissible full-screen dialog.
 * Only shown when the bound update provider reports a required update.
 */
@Composable
fun AppUpdateRequiredScreen(
    update: AppUpdateInfo,
    currentVersionName: String,
    serverRunning: Boolean,
) {
    val colors = AnvilThemeTokens.colors
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
        ) {
            Spacer(Modifier.height(48.dp))
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(colors.cardTinted, RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_download),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
            Text(
                text = stringResource(R.string.app_update_required_hero),
                style = AnvilTextStyles.Hero.copy(fontSize = 32.sp, lineHeight = 38.sp),
                color = colors.contrast,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.app_update_required_message),
                style = AnvilTextStyles.HeroSubtitle,
                color = colors.secondaryText,
            )
            Spacer(Modifier.height(20.dp))
            UpdateVersionTag(update, currentVersionName)
            if (serverRunning) {
                Spacer(Modifier.height(24.dp))
                ServerRunningWarning()
            }
            Spacer(Modifier.height(32.dp))
            UpdateDownloadAction(update = update)
        }
    }
}

/**
 * Recreated sheet_app_update.xml as a ModalBottomSheet.
 * Only shown when the bound update provider reports an optional update.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUpdateSheet(
    update: AppUpdateInfo,
    currentVersionName: String,
    serverRunning: Boolean,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.card,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 4.dp)
                    .background(colors.warningSheetHandle, RoundedCornerShape(2.dp)),
            )
            Spacer(Modifier.height(24.dp))
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .background(colors.cardTinted, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_download),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.app_update_title),
                style = AnvilTextStyles.Hero.copy(
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    letterSpacing = 0.sp,
                ),
                color = colors.contrast,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.app_update_message),
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 21.sp),
                color = colors.secondaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(Modifier.height(16.dp))
            UpdateVersionTag(update, currentVersionName)
            if (serverRunning) {
                Spacer(Modifier.height(20.dp))
                ServerRunningWarning()
            }
            Spacer(Modifier.height(24.dp))
            UpdateDownloadAction(update = update)
            Spacer(Modifier.height(4.dp))
            androidx.compose.material3.TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.app_update_later),
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                    color = colors.secondaryText,
                )
            }
        }
    }
}
