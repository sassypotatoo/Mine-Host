package com.example.ui.screens.changelog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.changelog.ChangelogEntry
import com.example.changelog.ChangelogPresentation
import com.example.changelog.ChangelogSection
import com.example.changelog.ChangelogTag
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import java.util.Locale

/**
 * Recovered sheet_changelog.xml UI.
 *
 * Recreates the handle, version tag pill, 24sp title, tag-grouped change rows with recovered
 * icons/tints, Got it pill and "Got an idea? Send feedback" link. Shows only real data supplied
 * through [com.example.changelog.ChangelogProvider]; the default provider is unavailable so the
 * sheet never fabricates a changelog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangelogSheet(
    entry: ChangelogEntry,
    onDismissRequest: () -> Unit,
    onFeedback: () -> Unit,
    languageTag: String? = Locale.getDefault().toLanguageTag(),
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val resolved = remember(entry, languageTag) {
        ChangelogPresentation.resolve(entry, languageTag)
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.background,
        contentColor = colors.primaryText,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 20.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.warningSheetHandle),
            )
            Text(
                text = ChangelogPresentation.versionTag(resolved.versionName),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.cardTinted)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                style = AnvilTextStyles.Body.copy(
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.accent,
            )
            Text(
                text = resolved.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                style = AnvilTextStyles.CardTitle.copy(
                    fontSize = 24.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.contrast,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            ) {
                resolved.sections.forEachIndexed { index, section ->
                    ChangelogSectionBlock(
                        section = section,
                        first = index == 0,
                    )
                }
            }
            Button(
                onClick = onDismissRequest,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp)
                    .height(56.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.background,
                ),
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(
                    text = ChangelogPresentation.GOT_IT,
                    style = AnvilTextStyles.Button.copy(
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.background,
                )
            }
            TextButton(
                onClick = onFeedback,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 4.dp)
                    .height(48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_feedback),
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(16.dp),
                    tint = colors.secondaryText,
                )
                Text(
                    text = ChangelogPresentation.FEEDBACK_LINK,
                    style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun ChangelogSectionBlock(
    section: ChangelogSection,
    first: Boolean,
) {
    val colors = AnvilThemeTokens.colors
    Text(
        text = section.label.uppercase(Locale.ROOT),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (first) 4.dp else 14.dp, bottom = 2.dp),
        style = AnvilTextStyles.SectionLabel.copy(
            fontSize = 11.sp,
            lineHeight = 15.sp,
            letterSpacing = 1.1.sp,
        ),
        color = colors.secondaryText,
    )
    section.rows.forEach { row ->
        val hasDetail = !row.detail.isNullOrBlank()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp),
        ) {
            Box(
                modifier = Modifier.size(width = 16.dp, height = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                val iconRes = when (section.tag) {
                    ChangelogTag.NEW -> R.drawable.anvil_ic_changelog_new
                    ChangelogTag.IMPROVED -> R.drawable.anvil_ic_changelog_improved
                    ChangelogTag.FIXED -> R.drawable.anvil_ic_check
                }
                val iconSize = if (section.tag == ChangelogTag.NEW) 12.dp else 16.dp
                val iconTint = if (section.tag == ChangelogTag.NEW) {
                    colors.highlight
                } else {
                    colors.secondaryText
                }
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(iconSize),
                    tint = iconTint,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = row.text,
                    modifier = Modifier.fillMaxWidth(),
                    style = AnvilTextStyles.Body.copy(
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        fontWeight = if (hasDetail) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = colors.contrast,
                )
                if (hasDetail) {
                    Text(
                        text = row.detail.orEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                    )
                }
            }
        }
    }
}
