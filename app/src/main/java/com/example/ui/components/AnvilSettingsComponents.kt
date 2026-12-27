package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Recovered Anvil settings components matching fragment_create_server.xml:
 * 14dp rounded card with 1dp border, 13sp section header with accent icon,
 * 15sp/12sp row typography, 26dp secondary icons, 8dp spinner buttons,
 * 12dp input fields and the 12dp offline-risk callout.
 */

@Composable
fun AnvilSettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.border, shape),
        content = content,
    )
}

@Composable
fun AnvilSettingsSectionHeader(
    @DrawableRes iconRes: Int,
    title: String,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = AnvilTextStyles.CardTitle.copy(
                fontSize = 13.sp,
                lineHeight = 18.sp,
                letterSpacing = 0.06.em,
            ),
            color = colors.contrast,
        )
    }
}

@Composable
fun AnvilSettingsDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startIndent)
            .height(1.dp)
            .background(AnvilThemeTokens.colors.border),
    )
}

@Composable
fun AnvilSettingsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    enabled: Boolean = true,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .alpha(if (enabled) 1f else 0.6f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(14.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = title,
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = colors.contrast,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
            )
        }
        AnvilSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
fun AnvilSettingsSliderRow(
    title: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    steps: Int = 0,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 10.dp)
            .alpha(if (enabled) 1f else 0.6f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = colors.contrast,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = valueText,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
                color = if (enabled) colors.accent else colors.secondaryText,
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = colors.contrast,
                activeTrackColor = colors.accent,
                inactiveTrackColor = colors.border,
                disabledThumbColor = colors.secondaryText.copy(alpha = 0.5f),
                disabledActiveTrackColor = colors.accent.copy(alpha = 0.4f),
                disabledInactiveTrackColor = colors.border.copy(alpha = 0.5f),
            ),
        )
    }
}

@Composable
fun AnvilSettingsTextFieldRow(
    @DrawableRes iconRes: Int,
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    fieldWidth: Dp = 96.dp,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    maxLength: Int = Int.MAX_VALUE,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .alpha(if (enabled) 1f else 0.6f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
            color = colors.contrast,
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = value,
            onValueChange = { next ->
                onValueChange(if (next.length > maxLength) next.take(maxLength) else next)
            },
            enabled = enabled,
            singleLine = true,
            textStyle = AnvilTextStyles.Body.copy(
                fontSize = 15.sp,
                color = colors.contrast,
                textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .width(fieldWidth)
                .clip(shape)
                .background(colors.button)
                .border(1.dp, colors.border, shape),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = AnvilTextStyles.Body.copy(
                                fontSize = 15.sp,
                                textAlign = TextAlign.Center,
                            ),
                            color = colors.secondaryText.copy(alpha = 0.7f),
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
fun AnvilSettingsChoiceRow(
    title: String,
    value: String,
    choices: List<String>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(start = 16.dp, end = 8.dp)
            .alpha(if (enabled) 1f else 0.6f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
            color = colors.contrast,
        )
        Spacer(Modifier.width(8.dp))
        Box {
            Box(
                modifier = Modifier
                    .widthIn(min = 130.dp)
                    .clip(shape)
                    .background(colors.button)
                    .border(1.dp, colors.border, shape)
                    .clickable(enabled = enabled) { expanded = true },
            ) {
                Text(
                    text = value,
                    modifier = Modifier.padding(start = 12.dp, end = 32.dp, top = 8.dp, bottom = 8.dp),
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 18.sp),
                    color = colors.primaryText,
                )
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_arrow_down),
                    contentDescription = null,
                    tint = colors.secondaryText,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp)
                        .size(18.dp),
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                shape = RoundedCornerShape(12.dp),
                containerColor = colors.card,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                border = BorderStroke(1.dp, colors.border),
            ) {
                choices.forEach { choice ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = choice,
                                style = AnvilTextStyles.Body,
                                color = colors.primaryText,
                            )
                        },
                        onClick = {
                            expanded = false
                            onSelect(choice)
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun AnvilSettingsActionRow(
    @DrawableRes iconRes: Int,
    title: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = colors.contrast,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = description,
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            painter = painterResource(R.drawable.anvil_ic_arrow_forward),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
fun AnvilSettingsInfoRow(
    text: String,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int = R.drawable.anvil_ic_info,
    tint: Color? = null,
    startPadding: Dp = 16.dp,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = startPadding, end = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint ?: colors.accent,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(14.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = AnvilTextStyles.BodySmall,
            color = colors.secondaryText,
        )
    }
}

@Composable
fun AnvilOfflineRiskCallout(
    warning: Boolean,
    text: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = AnvilThemeTokens.colors
    val accent = if (warning) colors.warn else colors.accent
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(accent.copy(alpha = 0.07f))
            .border(1.dp, accent.copy(alpha = 0.16f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            painter = painterResource(
                if (warning) R.drawable.anvil_ic_warning else R.drawable.anvil_ic_check_circle,
            ),
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .padding(top = 1.dp)
                .size(16.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = text,
                style = AnvilTextStyles.BodySmall.copy(lineHeight = 18.sp),
                color = colors.primaryText,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.18f))
                        .clickable(onClick = onAction)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = actionLabel,
                        style = AnvilTextStyles.CardTitle.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = if (!colors.isDark && warning) {
                            lerp(accent, Color.Black, 0.38f)
                        } else {
                            accent
                        },
                    )
                }
            }
        }
    }
}
