package com.example.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.AnvilBottomSheet
import com.example.ui.components.AnvilCard
import com.example.ui.components.AnvilIconContainer
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

/** Recreated Anvil theme selector (dialog_theme_selector.xml). Only Light/Dark are selectable. */
@Composable
fun AnvilThemeSelectorSheet(
    darkMode: Boolean,
    onSelect: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    AnvilBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnvilIconContainer(
                    iconRes = R.drawable.anvil_ic_contrast,
                    size = 44.dp,
                    corner = 22.dp,
                    iconSize = 24.dp,
                    containerColor = colors.setupAccent,
                    tint = colors.card,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Theme",
                        style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Choose your app appearance",
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            SectionCaption("FREE", colors.secondaryText)
            ProfilePresentation.themeChoices
                .filter { !it.premium }
                .forEach { choice ->
                    ThemeChoiceCard(
                        choice = choice,
                        selected = ProfilePresentation.isThemeSelected(choice, darkMode),
                        onClick = { choice.darkMode?.let(onSelect) },
                    )
                }
            Spacer(Modifier.height(8.dp))
            SectionCaption("✦ Premium", colors.gold)
            ProfilePresentation.themeChoices
                .filter { it.premium }
                .forEach { choice ->
                    ThemeChoiceCard(
                        choice = choice,
                        selected = false,
                        onClick = {},
                    )
                }
            Spacer(Modifier.height(8.dp))
            Text(
                text = ProfilePresentation.THEME_UNAVAILABLE_NOTE,
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun SectionCaption(text: String, color: Color) {
    Text(
        text = text,
        style = AnvilTextStyles.SectionLabel.copy(fontSize = 11.sp, letterSpacing = 1.1.sp),
        color = color,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun ThemeChoiceCard(
    choice: ThemeChoice,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    AnvilCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        onClick = if (choice.available) onClick else null,
        shape = RoundedCornerShape(14.dp),
        containerColor = colors.cardTinted,
        borderColor = if (selected) colors.accent else colors.border,
        borderWidth = 2.dp,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                Text(text = choice.emoji, fontSize = 20.sp)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = choice.name,
                        style = AnvilTextStyles.CardTitle,
                        color = if (choice.available) colors.primaryText else colors.secondaryText,
                    )
                    choice.swatches.forEachIndexed { index, swatch ->
                        Spacer(Modifier.width(if (index == 0) 8.dp else 3.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(Color(swatch)),
                        )
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = choice.description,
                    style = AnvilTextStyles.BodySmall,
                    color = colors.secondaryText,
                )
            }
            if (choice.available) {
                if (selected) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_check_circle),
                        contentDescription = "Selected",
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            } else {
                Spacer(Modifier.width(8.dp))
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_crown),
                    contentDescription = "Unavailable",
                    tint = colors.highlight,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Recreated Anvil language selector (dialog_language_selector.xml), honest about shipped locales. */
@Composable
fun AnvilLanguageSelectorSheet(
    currentLanguage: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    AnvilBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AnvilIconContainer(
                    iconRes = R.drawable.anvil_ic_globe,
                    size = 44.dp,
                    corner = 22.dp,
                    iconSize = 24.dp,
                    containerColor = colors.setupBlue,
                    tint = colors.card,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Language",
                        style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 20.sp, lineHeight = 26.sp),
                        color = colors.primaryText,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Choose your preferred language",
                        style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            val selectedId = ProfilePresentation.normalizeLanguage(currentLanguage)
            ProfilePresentation.languageChoices.forEach { choice ->
                val selected = choice.id == selectedId
                AnvilCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    onClick = {
                        onSelect(choice.id)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    containerColor = colors.cardTinted,
                    borderColor = if (selected) colors.accent else colors.border,
                    borderWidth = 2.dp,
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            Text(text = choice.flag, fontSize = 20.sp)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = choice.nativeName,
                                style = AnvilTextStyles.CardTitle,
                                color = colors.primaryText,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = choice.name,
                                style = AnvilTextStyles.BodySmall,
                                color = colors.secondaryText,
                            )
                        }
                        if (selected) {
                            Icon(
                                painter = painterResource(R.drawable.anvil_ic_check_circle),
                                contentDescription = "Selected",
                                tint = colors.accent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = ProfilePresentation.LANGUAGE_NOTE,
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
            )
        }
    }
}
