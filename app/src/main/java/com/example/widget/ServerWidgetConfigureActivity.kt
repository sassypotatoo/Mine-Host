package com.example.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MineHostApplication
import com.example.R
import com.example.data.ServerProfile
import com.example.server.ServerStatus
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilPrimaryButton
import com.example.ui.components.ServerWorldArtwork
import com.example.ui.theme.AnvilTheme
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Picker shown by the launcher when a MineHost widget is placed on the home screen.
 *
 * Matches Anvil MC's `activity_widget_configure.xml`: a hero "Which server?" title, an
 * "Automatic" row plus one row per real MineHost profile (procedural server icon, name and live
 * status), and a full-width primary "Add widget" button. Choosing a server stores the profile id
 * for this widget; choosing Automatic removes it so the widget resolves the running / selected /
 * recently started / first profile at render time. The activity always returns [RESULT_OK] with
 * the widget id (an Android requirement — returning anything else cancels placement); an
 * unconfigured widget defaults to Automatic.
 */
class ServerWidgetConfigureActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setResult(RESULT_CANCELED)
        val app = application as MineHostApplication
        val darkMode = getSharedPreferences(UI_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DARK_MODE, false)
        enableEdgeToEdge()

        setContent {
            AnvilTheme(darkTheme = darkMode) {
                val profiles by app.profileRepository.profiles.collectAsState()
                // Empty string is the saveable sentinel for Automatic; ids are never blank.
                var selectedKey by rememberSaveable {
                    mutableStateOf(ServerWidgetContract.serverIdFor(this, appWidgetId).orEmpty())
                }

                LaunchedEffect(Unit) {
                    app.profileRepository.loadProfiles()
                }

                // A selection that no longer resolves behaves as Automatic until the user picks
                // another row, so the widget never points at a deleted profile.
                val effectiveSelectedId = selectedKey.takeIf { key ->
                    key.isNotBlank() && profiles.any { it.id == key }
                }

                ServerWidgetConfigureScreen(
                    profiles = profiles,
                    selectedId = effectiveSelectedId,
                    statusFor = { app.serverManager.getStatus(it) },
                    onSelect = { selectedKey = it.orEmpty() },
                    onConfirm = {
                        ServerWidgetContract.setServerIdFor(this, appWidgetId, effectiveSelectedId)
                        setResult(
                            RESULT_OK,
                            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        )
                        ServerWidgetProvider.refreshAll(this)
                        finish()
                    },
                )
            }
        }
    }

    private companion object {
        const val UI_PREFS_NAME = "minehost_ui_prefs"
        const val KEY_DARK_MODE = "dark_mode"
    }
}

@Composable
private fun ServerWidgetConfigureScreen(
    profiles: List<ServerProfile>,
    selectedId: String?,
    statusFor: (String) -> ServerStatus,
    onSelect: (String?) -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .systemBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 16.dp),
            ) {
                Text(
                    text = context.getString(R.string.widget_choose_title),
                    style = AnvilTextStyles.Hero,
                    color = colors.primaryText,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = context.getString(R.string.widget_choose_subtitle),
                    style = AnvilTextStyles.HeroSubtitle,
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(24.dp))

                AnvilCard(
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    ConfigureChoiceRow(
                        title = context.getString(R.string.widget_choose_auto),
                        description = context.getString(R.string.widget_choose_auto_desc),
                        selected = selectedId == null,
                        onClick = { onSelect(null) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.anvil_ic_server),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                                tint = colors.secondaryText,
                            )
                        },
                    )
                    profiles.forEach { profile ->
                        ConfigureChoiceRow(
                            title = profile.name,
                            description = context.getString(
                                statusFor(profile.id).widgetStyle().labelRes
                            ),
                            selected = profile.id == selectedId,
                            onClick = { onSelect(profile.id) },
                            icon = {
                                ServerWorldArtwork(
                                    customIconPath = profile.iconPath,
                                    activeWorldPath = null,
                                    modifier = Modifier.size(24.dp),
                                    corner = 5.dp,
                                    iconStyle = profile.iconStyle,
                                    serverName = profile.name,
                                    iconSeed = profile.iconSeed,
                                    serverId = profile.id,
                                )
                            },
                        )
                    }
                }
            }

            AnvilPrimaryButton(
                text = context.getString(R.string.widget_choose_done),
                onClick = onConfirm,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 20.dp),
            )
        }
    }
}

@Composable
private fun ConfigureChoiceRow(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.accent,
                unselectedColor = colors.secondaryText,
            ),
        )
        Spacer(Modifier.size(10.dp))
        icon()
        Spacer(Modifier.size(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp),
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = description,
                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp),
                color = colors.secondaryText,
            )
        }
    }
}
