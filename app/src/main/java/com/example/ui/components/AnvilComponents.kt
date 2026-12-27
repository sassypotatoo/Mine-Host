package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

private val CardShape = RoundedCornerShape(16.dp)

@Composable
fun AnvilCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = CardShape,
    containerColor: Color = AnvilThemeTokens.colors.card,
    borderColor: Color = AnvilThemeTokens.colors.border,
    borderWidth: Dp = 1.dp,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val base = modifier
        .fillMaxWidth()
        .clip(shape)
        .background(containerColor)
        .border(borderWidth, borderColor, shape)
    val clickable = if (onClick != null) base.clickable(onClick = onClick) else base
    Column(modifier = clickable.padding(contentPadding), content = content)
}

@Composable
fun AnvilSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AnvilThemeTokens.colors.secondaryText,
) {
    Text(text = text, modifier = modifier, style = AnvilTextStyles.SectionLabel, color = color)
}

@Composable
fun AnvilPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIconRes: Int? = null,
    trailingIconRes: Int? = null,
) {
    val colors = AnvilThemeTokens.colors
    Button(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        enabled = enabled,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.accent,
            contentColor = colors.background,
            disabledContainerColor = colors.accent.copy(alpha = 0.35f),
            disabledContentColor = colors.background.copy(alpha = 0.6f),
        ),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        if (leadingIconRes != null) {
            Icon(
                painter = painterResource(leadingIconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.background,
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(text = text, style = AnvilTextStyles.Button, textAlign = TextAlign.Center)
        if (trailingIconRes != null) {
            Spacer(Modifier.width(10.dp))
            Icon(
                painter = painterResource(trailingIconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.background,
            )
        }
    }
}

@Composable
fun AnvilSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIconRes: Int? = null,
) {
    val colors = AnvilThemeTokens.colors
    Button(
        onClick = onClick,
        modifier = modifier.height(56.dp),
        enabled = enabled,
        shape = RoundedCornerShape(28.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.card,
            contentColor = colors.primaryText,
            disabledContainerColor = colors.card.copy(alpha = 0.5f),
            disabledContentColor = colors.secondaryText,
        ),
        border = BorderStroke(1.dp, colors.border),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        if (leadingIconRes != null) {
            Icon(
                painter = painterResource(leadingIconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = colors.primaryText,
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(text = text, style = AnvilTextStyles.Button, textAlign = TextAlign.Center)
    }
}

@Composable
fun AnvilGoogleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    @DrawableRes iconRes: Int? = null,
) {
    AnvilSecondaryButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        leadingIconRes = iconRes,
    )
}

@Composable
fun AnvilIconButton(
    @DrawableRes iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 43.dp,
    corner: Dp = 15.dp,
    containerColor: Color = AnvilThemeTokens.colors.card,
    borderColor: Color = AnvilThemeTokens.colors.border,
    tint: Color = AnvilThemeTokens.colors.primaryText,
    iconSize: Dp = 20.dp,
) {
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (enabled) containerColor else containerColor.copy(alpha = 0.5f))
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
        )
    }
}

@Composable
fun AnvilIconContainer(
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    containerColor: Color = AnvilThemeTokens.colors.highlight,
    tint: Color = AnvilThemeTokens.colors.contrast,
    size: Dp = 38.dp,
    corner: Dp = 10.dp,
    iconSize: Dp = 19.dp,
    contentDescription: String? = null,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(containerColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
            tint = tint,
        )
    }
}

@Composable
fun AnvilChip(
    text: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color = AnvilThemeTokens.colors.button,
    borderColor: Color = AnvilThemeTokens.colors.border,
    textColor: Color = AnvilThemeTokens.colors.primaryText,
    selected: Boolean = false,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(50)
    val base = modifier
        .clip(shape)
        .background(if (selected) colors.highlightTint else containerColor)
        .border(1.dp, if (selected) colors.accent else borderColor, shape)
    val clickable = if (onClick != null) base.clickable(onClick = onClick) else base
    Box(modifier = clickable.padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(
            text = text,
            style = AnvilTextStyles.SectionLabel.copy(fontSize = 11.sp, letterSpacing = 0.2.sp),
            color = if (selected) colors.accent else textColor,
            maxLines = 1,
        )
    }
}

@Composable
fun AnvilCardRow(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = AnvilThemeTokens.colors.highlight,
    iconTint: Color = AnvilThemeTokens.colors.contrast,
    showChevron: Boolean = true,
    enabled: Boolean = true,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnvilIconContainer(
            iconRes = iconRes,
            containerColor = if (enabled) containerColor else colors.cardTinted,
            tint = if (enabled) iconTint else colors.secondaryText,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.CardTitle,
                color = if (enabled) colors.primaryText else colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showChevron) {
            Spacer(Modifier.width(10.dp))
            Icon(
                painter = painterResource(com.example.R.drawable.anvil_ic_chevron_right),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.secondaryText,
            )
        }
    }
}

@Composable
fun AnvilCardRowDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(start = 68.dp),
        thickness = 1.dp,
        color = AnvilThemeTokens.colors.border,
    )
}

@Composable
fun AnvilTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .padding(start = 25.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            AnvilIconButton(
                iconRes = com.example.R.drawable.anvil_ic_arrow_back,
                contentDescription = "Back",
                onClick = onBack,
                iconSize = 18.dp,
            )
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.ToolbarTitle,
                color = colors.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
    }
}

@Composable
fun AnvilBannerCard(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    ctaLabel: String? = null,
    onCtaClick: (() -> Unit)? = null,
    iconContainerColor: Color = AnvilThemeTokens.colors.highlightTint,
    iconTint: Color = AnvilThemeTokens.colors.accent,
) {
    val colors = AnvilThemeTokens.colors
    AnvilCard(
        modifier = modifier,
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnvilIconContainer(
                iconRes = iconRes,
                size = 30.dp,
                corner = 10.dp,
                iconSize = 16.dp,
                containerColor = iconContainerColor,
                tint = iconTint,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp), color = colors.primaryText)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp), color = colors.secondaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (ctaLabel != null && onCtaClick != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(colors.accent)
                        .clickable(onClick = onCtaClick)
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(ctaLabel, style = AnvilTextStyles.CardTitle.copy(fontSize = 13.sp), color = colors.background, maxLines = 1)
                }
            }
        }
    }
}

@Composable
fun AnvilStatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp,
) {
    Box(modifier = modifier.size(size).background(color, CircleShape))
}

@Composable
fun AnvilEmptyState(
    @DrawableRes iconRes: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnvilIconContainer(
            iconRes = iconRes,
            size = 44.dp,
            corner = 10.dp,
            iconSize = 22.dp,
            containerColor = colors.highlight,
            tint = colors.contrast,
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = AnvilTextStyles.Hero, color = colors.primaryText, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(subtitle, style = AnvilTextStyles.HeroSubtitle, color = colors.secondaryText, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(24.dp))
            AnvilPrimaryButton(text = actionLabel, onClick = onAction, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun AnvilSkeleton(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(10.dp),
) {
    val colors = AnvilThemeTokens.colors
    val transition = rememberInfiniteTransition(label = "anvil_skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "anvil_skeleton_alpha",
    )
    val brush = Brush.linearGradient(
        colors = listOf(
            colors.skeletonBase,
            colors.skeletonShimmer.copy(alpha = 0.55f + (alpha * 0.45f)),
            colors.skeletonBase,
        )
    )
    Box(modifier = modifier.clip(shape).background(brush))
}

@Composable
fun AnvilTextInput(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    val colors = AnvilThemeTokens.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = singleLine,
        isError = isError,
        label = if (label != null) { { Text(label, style = AnvilTextStyles.BodySmall) } } else null,
        placeholder = if (placeholder != null) { { Text(placeholder, style = AnvilTextStyles.Body, color = colors.secondaryText.copy(alpha = 0.65f)) } } else null,
        textStyle = AnvilTextStyles.Body.copy(color = colors.primaryText),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.border,
            disabledBorderColor = colors.border.copy(alpha = 0.5f),
            errorBorderColor = colors.danger,
            focusedContainerColor = colors.card,
            unfocusedContainerColor = colors.card,
            disabledContainerColor = colors.card.copy(alpha = 0.5f),
            focusedTextColor = colors.primaryText,
            unfocusedTextColor = colors.primaryText,
            disabledTextColor = colors.secondaryText,
            cursorColor = colors.accent,
            focusedLabelColor = colors.secondaryText,
            unfocusedLabelColor = colors.secondaryText,
            errorLabelColor = colors.danger,
            errorTextColor = colors.danger,
        ),
    )
}

@Composable
fun AnvilSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = AnvilThemeTokens.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.background,
            checkedTrackColor = colors.accent,
            checkedBorderColor = colors.accent,
            uncheckedThumbColor = colors.secondaryText,
            uncheckedTrackColor = colors.cardElevated,
            uncheckedBorderColor = colors.border,
            disabledCheckedTrackColor = colors.accent.copy(alpha = 0.35f),
            disabledUncheckedTrackColor = colors.cardTinted,
        ),
    )
}

@Composable
fun AnvilDialog(
    title: String,
    onDismissRequest: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    message: String? = null,
    dismissLabel: String? = null,
    onDismiss: (() -> Unit)? = null,
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
    content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val colors = AnvilThemeTokens.colors
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(colors.card)
                    .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                    .padding(22.dp),
            ) {
                Text(title, style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 22.sp, lineHeight = 28.sp), color = colors.primaryText)
                if (!message.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(message, style = AnvilTextStyles.Body, color = colors.secondaryText)
                }
                if (content != null) {
                    Spacer(Modifier.height(14.dp))
                    content.invoke(this)
                }
                Spacer(Modifier.height(22.dp))
                AnvilPrimaryButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (dismissLabel != null) {
                    Spacer(Modifier.height(8.dp))
                    AnvilSecondaryButton(
                        text = dismissLabel,
                        onClick = onDismiss ?: onDismissRequest,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnvilBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.background,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .background(colors.warningSheetHandle, CircleShape),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            if (title != null) {
                Spacer(Modifier.height(10.dp))
                Text(title, style = AnvilTextStyles.ToolbarTitle, color = colors.primaryText)
            }
            if (subtitle != null) {
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = AnvilTextStyles.BodySmall, color = colors.secondaryText)
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
fun AnvilBackdrop(
    modifier: Modifier = Modifier,
    showGrid: Boolean = true,
    showGlow: Boolean = true,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val colors = AnvilThemeTokens.colors
    Box(modifier = modifier.fillMaxSize().background(colors.background)) {
        Canvas(Modifier.fillMaxSize()) {
            if (showGlow) {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.glowStart, colors.glowEnd),
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.88f, size.height * 0.08f),
                        radius = 440.dp.toPx(),
                    )
                )
            }
            if (showGrid) {
                val step = 48.dp.toPx()
                var x = 0f
                while (x <= size.width) {
                    drawLine(colors.border.copy(alpha = 0.18f), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), strokeWidth = 1f)
                    x += step
                }
                var y = 0f
                while (y <= size.height) {
                    drawLine(colors.border.copy(alpha = 0.18f), androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), strokeWidth = 1f)
                    y += step
                }
            }
        }
        content()
    }
}
