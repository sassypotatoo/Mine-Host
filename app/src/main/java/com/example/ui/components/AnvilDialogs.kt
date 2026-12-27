package com.example.ui.components

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.launch

/**
 * Recovered Anvil dialogs (dialog_confirm, dialog_text_input, dialog_delete_item,
 * dialog_delete_server, dialog_share_logs). Each renders the 40x4 handle, 72dp tinted icon
 * circle, 24sp Space Grotesk bold title, 15sp secondary body, pill action button and a
 * centered 48dp text cancel action.
 */

@Composable
private fun AnvilDialogSurface(
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.card)
                    .border(1.dp, colors.border, RoundedCornerShape(24.dp))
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
                content()
            }
        }
    }
}

@Composable
private fun AnvilDialogIcon(
    @DrawableRes iconRes: Int,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(colors.cardTinted),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(36.dp),
            tint = tint,
        )
    }
}

@Composable
private fun AnvilDialogTitle(text: String, modifier: Modifier = Modifier) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = text,
        modifier = modifier.padding(top = 20.dp),
        style = AnvilTextStyles.Hero.copy(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = 0.sp),
        color = colors.contrast,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun AnvilDialogMessage(text: String, modifier: Modifier = Modifier) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = text,
        modifier = modifier.padding(top = 12.dp, start = 8.dp, end = 8.dp),
        style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 22.sp),
        color = colors.secondaryText,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun AnvilDialogActionButton(
    label: String,
    onClick: () -> Unit,
    container: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes leadingIconRes: Int? = null,
) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(shape)
            .background(if (enabled) container else container.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leadingIconRes != null) {
                Icon(
                    painter = painterResource(leadingIconRes),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = contentColor.copy(alpha = if (enabled) 1f else 0.5f),
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = AnvilTextStyles.Button.copy(fontSize = 16.sp),
                color = contentColor.copy(alpha = if (enabled) 1f else 0.5f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AnvilDialogCancelButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = modifier.padding(top = 4.dp, bottom = 8.dp).height(48.dp).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 16.dp),
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
            color = colors.secondaryText,
        )
    }
}

@Composable
fun AnvilConfirmDialog(
    title: String,
    message: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    @DrawableRes iconRes: Int = R.drawable.anvil_ic_skull,
    danger: Boolean = true,
) {
    val colors = AnvilThemeTokens.colors
    val accent = if (danger) colors.danger else colors.accent
    val contentColor = if (danger) Color.White else colors.background
    AnvilDialogSurface(onDismissRequest = onDismiss) {
        AnvilDialogIcon(iconRes = iconRes, tint = accent)
        AnvilDialogTitle(title)
        if (!message.isNullOrBlank()) AnvilDialogMessage(message)
        Spacer(Modifier.height(24.dp))
        AnvilDialogActionButton(
            label = confirmLabel,
            onClick = onConfirm,
            container = accent,
            contentColor = contentColor,
        )
        AnvilDialogCancelButton(label = "Cancel", onClick = onDismiss)
    }
}

@Composable
fun AnvilTextInputDialog(
    title: String,
    hint: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    @DrawableRes iconRes: Int = R.drawable.anvil_ic_message,
    initialValue: String = "",
    selectBaseName: Boolean = false,
    confirmEnabled: (String) -> Boolean = { it.isNotBlank() },
) {
    val colors = AnvilThemeTokens.colors
    var value by remember(initialValue, selectBaseName) {
        val lastDot = initialValue.lastIndexOf('.')
        val selectionEnd = when {
            initialValue.startsWith(".") && !selectBaseName -> 0
            selectBaseName && lastDot > 0 -> lastDot
            else -> initialValue.length
        }
        mutableStateOf(
            TextFieldValue(
                text = initialValue,
                selection = TextRange(0, selectionEnd),
            )
        )
    }
    val canSubmit = confirmEnabled(value.text)
    val submit = { if (confirmEnabled(value.text)) onConfirm(value.text.trim()) }
    AnvilDialogSurface(onDismissRequest = onDismiss) {
        AnvilDialogIcon(iconRes = iconRes, tint = colors.accent)
        AnvilDialogTitle(title)
        Spacer(Modifier.height(20.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.card)
                .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
        ) {
            BasicTextField(
                value = value,
                onValueChange = { value = it },
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                textStyle = AnvilTextStyles.Body.copy(fontSize = 15.sp, color = colors.contrast),
                singleLine = true,
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                decorationBox = { innerTextField ->
                    Box {
                        if (value.text.isEmpty()) {
                            Text(
                                text = hint,
                                style = AnvilTextStyles.Body.copy(fontSize = 15.sp),
                                color = colors.secondaryText,
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }
        Spacer(Modifier.height(24.dp))
        AnvilDialogActionButton(
            label = confirmLabel,
            onClick = submit,
            container = colors.accent,
            contentColor = colors.background,
            enabled = canSubmit,
        )
        AnvilDialogCancelButton(label = "Cancel", onClick = onDismiss)
    }
}

@Composable
fun AnvilDeleteItemDialog(
    title: String,
    description: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    AnvilDialogSurface(onDismissRequest = onDismiss) {
        AnvilDialogIcon(iconRes = R.drawable.anvil_ic_trash, tint = colors.danger)
        AnvilDialogTitle(title)
        AnvilDialogMessage(description)
        Spacer(Modifier.height(24.dp))
        AnvilDialogActionButton(
            label = confirmLabel,
            onClick = onConfirm,
            container = colors.danger,
            contentColor = Color.White,
            leadingIconRes = R.drawable.anvil_ic_trash,
        )
        AnvilDialogCancelButton(label = "Cancel", onClick = onDismiss)
    }
}

/**
 * dialog_delete_server: hold-to-fill pill (bg_delete_arm_fill) over a danger fill. The fill
 * animates across the 44dp pill while pressed (1.2s); releasing cancels and resets.
 */
@Composable
fun AnvilHoldDeleteDialog(
    title: String,
    description: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var completed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    AnvilDialogSurface(onDismissRequest = onDismiss) {
        AnvilDialogIcon(iconRes = R.drawable.anvil_ic_trash, tint = colors.danger)
        AnvilDialogTitle(title)
        AnvilDialogMessage(description)
        Spacer(Modifier.height(20.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardTinted)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_info),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = colors.secondaryText,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "All server files and configuration will be permanently deleted.",
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.secondaryText,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(26.dp))
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(shape)
                .background(colors.cardTinted)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            if (!completed) {
                                val job = scope.launch {
                                    progress.animateTo(1f, tween(durationMillis = HOLD_TO_DELETE_MS, easing = LinearEasing))
                                    if (!completed) {
                                        completed = true
                                        onConfirm()
                                    }
                                }
                                val released = tryAwaitRelease()
                                if (!released || progress.value < 1f) {
                                    job.cancel()
                                    scope.launch { progress.animateTo(0f, tween(durationMillis = 180)) }
                                }
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            val fraction = progress.value.coerceIn(0f, 1f)
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(44.dp)
                        .align(Alignment.CenterStart)
                        .background(colors.danger),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_trash),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = Color.White,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = confirmLabel,
                    style = AnvilTextStyles.Button.copy(fontSize = 16.sp),
                    color = Color.White,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Press and hold to delete",
            style = AnvilTextStyles.BodySmall,
            color = colors.secondaryText,
            modifier = Modifier.padding(top = 6.dp),
        )
        AnvilDialogCancelButton(label = "Cancel", onClick = onDismiss)
    }
}

private const val HOLD_TO_DELETE_MS = 1200

@Composable
fun AnvilShareLogsDialog(
    url: String,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.card)
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_share),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.primaryText,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Logs uploaded",
                        modifier = Modifier.weight(1f),
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, letterSpacing = 0.7.sp),
                        color = colors.primaryText,
                    )
                    Box(
                        modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_close),
                            contentDescription = "Close",
                            modifier = Modifier.size(18.dp),
                            tint = colors.secondaryText,
                        )
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(top = 16.dp, bottom = 14.dp),
                    thickness = 1.dp,
                    color = colors.border.copy(alpha = 0.6f),
                )
                Text(
                    text = "Share this link:",
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, letterSpacing = 0.55.sp),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.button)
                        .border(1.dp, colors.border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = url,
                        modifier = Modifier.weight(1f),
                        style = AnvilTextStyles.Body.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                        color = colors.primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_link),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.secondaryText,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.border)
                        .clickable {
                            clipboardManager.setText(AnnotatedString(url))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_document),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.primaryText,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Copy link",
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp),
                        color = colors.primaryText,
                    )
                }
            }
        }
    }
}
