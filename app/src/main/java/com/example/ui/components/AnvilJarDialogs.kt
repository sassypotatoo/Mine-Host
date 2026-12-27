package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.screens.versions.JarDialogPresentation
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Recovered bottom-sheet dialogs:
 * - dialog_custom_jar_info.xml
 * - dialog_change_jar_warning.xml
 * - dialog_server_jar_update.xml
 *
 * They use Theme.ArmMC.BottomSheet in the recovered app (24dp top corners, ?colorCard
 * background, 40x4 handle). The optional add-ons status card is only rendered when a
 * caller supplies real compatibility data; MineHost does not fabricate Modrinth checks.
 */

data class JarUpdateAddonLine(
    val text: String,
    val warning: Boolean = false,
)

sealed interface JarUpdateAddonsState {
    data object Checking : JarUpdateAddonsState
    data class Ready(val lines: List<JarUpdateAddonLine>) : JarUpdateAddonsState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JarBottomSheet(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.card,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 24.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.warningSheetHandle),
            )
            content()
        }
    }
}

@Composable
private fun JarIconBadge(
    @DrawableRes iconRes: Int,
    background: Color,
    iconTint: Color,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(background),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = iconTint,
            )
        }
    }
}

@Composable
private fun JarNoticeCard(
    @DrawableRes iconRes: Int,
    tint: Color,
    title: String,
    body: String,
    titleSize: Int = 14,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardTinted)
            .padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = tint,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle.copy(
                    fontSize = titleSize.sp,
                    lineHeight = (titleSize + 4).sp,
                    letterSpacing = 0.sp,
                ),
                color = tint,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = body,
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun JarPillButton(
    label: String,
    background: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(background)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AnvilTextStyles.Button,
            color = contentColor,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun JarCancelButton(
    label: String,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = Modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
            color = colors.secondaryText,
        )
    }
}

@Composable
private fun JarSheetTitle(
    text: String,
    fontSize: Int,
) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp),
        style = AnvilTextStyles.Hero.copy(
            fontSize = fontSize.sp,
            lineHeight = (fontSize + 6).sp,
            letterSpacing = 0.sp,
        ),
        color = colors.contrast,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun JarSheetSubtitle(
    text: String,
    fontSize: Int,
    topPadding: Dp,
    horizontalPadding: Dp = 8.dp,
) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = text,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding, start = horizontalPadding, end = horizontalPadding),
        style = AnvilTextStyles.Body.copy(
            fontSize = fontSize.sp,
            lineHeight = (fontSize + 5).sp,
        ),
        color = colors.secondaryText,
        textAlign = TextAlign.Center,
    )
}

@Composable
fun AnvilCustomJarInfoSheet(
    onGotIt: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    JarBottomSheet(onDismissRequest = onDismissRequest) {
        JarIconBadge(
            iconRes = R.drawable.anvil_ic_stack,
            background = colors.setupOrange,
            iconTint = colors.card,
        )
        JarSheetTitle(JarDialogPresentation.CUSTOM_JAR_TITLE, fontSize = 26)
        JarSheetSubtitle(
            JarDialogPresentation.CUSTOM_JAR_SUBTITLE,
            fontSize = 15,
            topPadding = 12.dp,
            horizontalPadding = 16.dp,
        )
        Spacer(Modifier.height(24.dp))
        JarDialogPresentation.customJarNotices.forEachIndexed { index, notice ->
            if (index > 0) Spacer(Modifier.height(12.dp))
            val tint = if (notice.warning) colors.warn else colors.accent
            JarNoticeCard(
                iconRes = if (notice.warning) R.drawable.anvil_ic_warning else R.drawable.anvil_ic_info,
                tint = tint,
                title = notice.title,
                body = notice.body,
                titleSize = 14,
            )
        }
        Spacer(Modifier.height(24.dp))
        JarPillButton(
            label = JarDialogPresentation.CUSTOM_JAR_CONFIRM,
            background = colors.warn,
            contentColor = colors.card,
            onClick = onGotIt,
            modifier = Modifier.padding(bottom = 8.dp),
        )
    }
}

@Composable
fun AnvilChangeJarWarningSheet(
    onSelectJar: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    JarBottomSheet(onDismissRequest = onDismissRequest) {
        JarIconBadge(
            iconRes = R.drawable.anvil_ic_warning,
            background = colors.setupOrange,
            iconTint = colors.card,
        )
        JarSheetTitle(JarDialogPresentation.CHANGE_JAR_TITLE, fontSize = 22)
        JarSheetSubtitle(
            JarDialogPresentation.CHANGE_JAR_SUBTITLE,
            fontSize = 14,
            topPadding = 10.dp,
        )
        Spacer(Modifier.height(20.dp))
        JarDialogPresentation.changeJarNotices.forEachIndexed { index, notice ->
            if (index > 0) Spacer(Modifier.height(10.dp))
            val tint = if (notice.warning) colors.warn else colors.accent
            JarNoticeCard(
                iconRes = if (notice.warning) R.drawable.anvil_ic_warning else R.drawable.anvil_ic_info,
                tint = tint,
                title = notice.title,
                body = notice.body,
                titleSize = 13,
            )
        }
        Spacer(Modifier.height(24.dp))
        JarPillButton(
            label = JarDialogPresentation.CHANGE_JAR_CONFIRM,
            background = colors.setupOrange,
            contentColor = colors.card,
            onClick = onSelectJar,
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                JarCancelButton(
                    label = JarDialogPresentation.CHANGE_JAR_CANCEL,
                    onClick = onDismissRequest,
                )
            }
        }
    }
}

@Composable
fun AnvilServerJarUpdateSheet(
    versionName: String,
    riskBody: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
    addonsState: JarUpdateAddonsState? = null,
) {
    val colors = AnvilThemeTokens.colors
    JarBottomSheet(onDismissRequest = onDismissRequest) {
        JarIconBadge(
            iconRes = R.drawable.anvil_ic_info,
            background = colors.setupAccent,
            iconTint = colors.card,
        )
        JarSheetTitle(
            JarDialogPresentation.updateTitle(versionName),
            fontSize = 22,
        )
        JarSheetSubtitle(
            JarDialogPresentation.UPDATE_SUBTITLE,
            fontSize = 14,
            topPadding = 10.dp,
        )
        Spacer(Modifier.height(20.dp))
        JarNoticeCard(
            iconRes = R.drawable.anvil_ic_warning,
            tint = colors.warn,
            title = JarDialogPresentation.UPDATE_RISK_LABEL,
            body = riskBody,
            titleSize = 13,
        )
        if (addonsState != null) {
            Spacer(Modifier.height(10.dp))
            JarAddonsCard(addonsState)
        }
        Spacer(Modifier.height(10.dp))
        JarNoticeCard(
            iconRes = R.drawable.anvil_ic_info,
            tint = colors.accent,
            title = JarDialogPresentation.UPDATE_BACKUP_LABEL,
            body = JarDialogPresentation.UPDATE_BACKUP_ADVICE,
            titleSize = 13,
        )
        Spacer(Modifier.height(24.dp))
        JarPillButton(
            label = JarDialogPresentation.UPDATE_CONFIRM,
            background = colors.setupAccent,
            contentColor = colors.card,
            onClick = onConfirm,
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                JarCancelButton(
                    label = JarDialogPresentation.UPDATE_CANCEL,
                    onClick = onDismissRequest,
                )
            }
        }
    }
}

@Composable
private fun JarAddonsCard(state: JarUpdateAddonsState) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardTinted)
            .padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(modifier = Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (state is JarUpdateAddonsState.Checking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = colors.accent,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_stack),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    tint = colors.accent,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = JarDialogPresentation.UPDATE_ADDONS_LABEL,
                style = AnvilTextStyles.CardTitle.copy(
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    letterSpacing = 0.sp,
                ),
                color = colors.accent,
            )
            when (state) {
                is JarUpdateAddonsState.Checking -> Unit
                is JarUpdateAddonsState.Ready -> {
                    state.lines.forEach { line ->
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = line.text,
                            style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = if (line.warning) colors.warn else colors.secondaryText,
                        )
                    }
                }
            }
        }
    }
}
