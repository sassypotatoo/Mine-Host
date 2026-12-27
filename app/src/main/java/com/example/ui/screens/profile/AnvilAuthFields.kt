package com.example.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/** Recovered field label above auth inputs (12sp bold, letterSpacing 0.05em). */
@Composable
fun AnvilAuthLabel(text: String, modifier: Modifier = Modifier) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = text,
        modifier = modifier,
        style = AnvilTextStyles.SectionLabel.copy(fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp),
        color = colors.primaryText,
    )
}

/**
 * Recovered auth input (bg_input_field_focus): 12dp radius, card surface, 1dp border
 * turning accent on focus, leading icon and 16sp text/hint.
 */
@Composable
fun AnvilAuthField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    leadingIconRes: Int,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = AnvilThemeTokens.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        singleLine = true,
        textStyle = TextStyle(
            fontFamily = AnvilTextStyles.Body.fontFamily,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            color = colors.primaryText,
        ),
        placeholder = {
            Text(
                text = placeholder,
                style = TextStyle(
                    fontFamily = AnvilTextStyles.Body.fontFamily,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                ),
                color = colors.secondaryText,
            )
        },
        leadingIcon = {
            Icon(
                painter = painterResource(leadingIconRes),
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(22.dp),
            )
        },
        trailingIcon = trailingIcon,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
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
        ),
    )
}

/** Recovered 48dp password visibility toggle using ic_visibility. */
@Composable
fun AnvilPasswordToggle(
    visible: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.anvil_ic_visibility),
            contentDescription = stringResource(R.string.cd_toggle_password),
            tint = colors.secondaryText,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** Recovered TOS checkbox row with accent button tint and 14sp secondary label. */
@Composable
fun AnvilAuthCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.accent,
                uncheckedColor = colors.border,
                checkmarkColor = colors.background,
            ),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = colors.secondaryText,
        )
    }
}

/** Recovered OR divider with 12sp secondary label and 1dp border lines. */
@Composable
fun AnvilAuthOrDivider(modifier: Modifier = Modifier) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(colors.border),
        )
        Text(
            text = stringResource(R.string.onboarding_p3_or).uppercase(),
            style = AnvilTextStyles.BodySmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                letterSpacing = 0.96.sp,
            ),
            color = colors.secondaryText,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(colors.border),
        )
    }
}

/** MineHost wordmark standing in for Anvil's logo_text drawable. */
@Composable
fun AnvilAuthWordmark(modifier: Modifier = Modifier) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = "MineHost",
        modifier = modifier,
        style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 18.sp, lineHeight = 20.sp, letterSpacing = 0.6.sp),
        color = colors.primaryText,
    )
}
