package com.example.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainViewModel
import com.example.R
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilSwitch
import com.example.ui.components.AnvilTopBar
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * App settings in recovered Anvil card styling. Only controls wired to real persisted
 * behaviour (theme, language and the two real preference toggles) are shown. The recovered
 * startup-screen, data-saver and haptic rows have no consumed behaviour in this build and are
 * omitted rather than rendered as fake toggles.
 */
@Composable
fun AppSettingsScreen(
    viewModel: MainViewModel,
    @Suppress("UNUSED_PARAMETER") onNavigate: (String) -> Unit,
    onBack: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val settings by viewModel.appSettings.collectAsState()
    var showThemeSheet by remember { mutableStateOf(false) }
    var showLanguageSheet by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        AnvilTopBar(
            title = "App settings",
            subtitle = "Customize how MineHost looks and behaves.",
            onBack = onBack,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
        ) {
            SettingsSectionLabel("APPEARANCE")
            AnvilCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsActionRow(
                    iconRes = R.drawable.anvil_ic_contrast,
                    title = "Theme",
                    subtitle = ProfilePresentation.currentThemeName(settings.darkMode),
                    onClick = { showThemeSheet = true },
                )
                SettingsDivider()
                SettingsActionRow(
                    iconRes = R.drawable.anvil_ic_globe,
                    title = "Language",
                    subtitle = ProfilePresentation.currentLanguageName(settings.language),
                    onClick = { showLanguageSheet = true },
                )
            }

            SettingsSectionLabel("EXPERIENCE")
            AnvilCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
            ) {
                SettingsToggleRow(
                    iconRes = R.drawable.anvil_ic_refresh,
                    title = "Automatic engine updates",
                    subtitle = "Check for newly published engine builds automatically",
                    checked = settings.automaticEngineUpdateChecks,
                    onCheckedChange = {
                        viewModel.updateAppSettings(
                            settings.copy(automaticEngineUpdateChecks = it),
                        )
                    },
                )
                SettingsDivider()
                SettingsToggleRow(
                    iconRes = R.drawable.anvil_ic_shield,
                    title = "Confirm destructive actions",
                    subtitle = "Ask before deleting or restoring server data",
                    checked = settings.confirmDestructiveActions,
                    onCheckedChange = {
                        viewModel.updateAppSettings(
                            settings.copy(confirmDestructiveActions = it),
                        )
                    },
                )
            }

            SettingsSectionLabel("ABOUT")
            AnvilCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
            ) {
                Text(
                    text = "Local build",
                    style = AnvilTextStyles.CardTitle,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "MineHost runs Minecraft servers directly on this device. Preferences are stored locally.",
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
        }
    }

    if (showThemeSheet) {
        AnvilThemeSelectorSheet(
            darkMode = settings.darkMode,
            onSelect = { dark ->
                viewModel.updateAppSettings(settings.copy(darkMode = dark))
            },
            onDismiss = { showThemeSheet = false },
        )
    }
    if (showLanguageSheet) {
        AnvilLanguageSelectorSheet(
            currentLanguage = settings.language,
            onSelect = { language ->
                viewModel.updateAppSettings(settings.copy(language = language))
            },
            onDismiss = { showLanguageSheet = false },
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = AnvilTextStyles.SectionLabel.copy(fontSize = 10.sp, letterSpacing = 1.0.sp),
        color = AnvilThemeTokens.colors.secondaryText,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(AnvilThemeTokens.colors.border),
    )
}

@Composable
private fun SettingsActionRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = colors.primaryText,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            painter = painterResource(R.drawable.anvil_ic_arrow_forward),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsToggleRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = colors.primaryText,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
            )
        }
        Spacer(Modifier.width(10.dp))
        AnvilSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
