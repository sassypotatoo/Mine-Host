package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AnvilSpaceGrotesk
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/**
 * Recreated recovered helper layouts used across Anvil screens:
 * - item_startup_hint.xml
 * - item_promo_count_box.xml
 * - view_confirm_checkbox.xml
 *
 * The recovered layouts are reusable building blocks. MineHost exposes them as
 * reusable Compose components; no fake data is baked in and callers supply real copy
 * and real actions.
 */

/**
 * Recreated item_startup_hint.xml: tinted 12dp card with warning icon, title, body
 * and an optional outlined fix action.
 */
@Composable
fun AnvilStartupHint(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    fixLabel: String? = null,
    onFix: (() -> Unit)? = null,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .background(colors.cardTinted, RoundedCornerShape(12.dp))
            .padding(14.dp),
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_warning),
                contentDescription = null,
                tint = colors.warn,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = AnvilTextStyles.Body.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = body,
                    style = AnvilTextStyles.BodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    ),
                    color = colors.secondaryText,
                )
                if (!fixLabel.isNullOrBlank() && onFix != null) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .border(1.5.dp, colors.border, RoundedCornerShape(50.dp))
                            .clickable(onClick = onFix)
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = fixLabel,
                            style = AnvilTextStyles.Body.copy(
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = colors.contrast,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Recreated item_promo_count_box.xml: elevated bordered 12dp box with 22sp tabular
 * count value and 10sp uppercase unit label. Hosted in a Row so weights are applied
 * by the caller.
 */
@Composable
fun PromoCountBox(
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier
            .background(colors.cardElevated, RoundedCornerShape(12.dp))
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(top = 8.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = AnvilTextStyles.Hero.copy(
                fontFamily = AnvilSpaceGrotesk,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                lineHeight = 26.sp,
                letterSpacing = 0.sp,
                fontFeatureSettings = "tnum",
            ),
            color = colors.primaryText,
            maxLines = 1,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = unit.uppercase(),
            style = AnvilTextStyles.BodySmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
            ),
            color = colors.secondaryText,
            maxLines = 1,
        )
    }
}

/**
 * Recreated view_confirm_checkbox.xml: full-width bordered 14dp row with a 24dp
 * checkbox, 15sp label and optional 13sp hint. Tapping anywhere on the row toggles.
 */
@Composable
fun AnvilConfirmCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .background(colors.card, RoundedCornerShape(14.dp))
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.size(24.dp),
            colors = CheckboxDefaults.colors(
                checkedColor = colors.accent,
                uncheckedColor = colors.border,
                checkmarkColor = colors.background,
            ),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = colors.contrast,
            )
            if (!hint.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = hint,
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                )
            }
        }
    }
}
