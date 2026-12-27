package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Recovered Anvil choice rows:
 * - item_software_choice.xml
 * - item_version_choice.xml
 * - sheet_version_picker.xml (T1/b.g)
 *
 * The guard tag styles come from bg_tag_neutral.xml, bg_tag_orange.xml and
 * bg_tag_accent.xml. The radio mark matches the recovered 32dp Material
 * RadioButton drawable (18dp ring, 10dp inner dot) tinted with colorAccent.
 */

enum class AnvilChoiceTagStyle {
    Neutral,
    Warning,
    Accent,
}

@Composable
fun AnvilRadioMark(
    selected: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = AnvilThemeTokens.colors.accent,
) {
    Canvas(modifier.size(32.dp)) {
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = tint,
            radius = 9.dp.toPx(),
            center = center,
            style = Stroke(width = 2.dp.toPx()),
        )
        if (selected) {
            drawCircle(
                color = tint,
                radius = 5.dp.toPx(),
                center = center,
            )
        }
    }
}

@Composable
fun AnvilChoiceTag(
    text: String,
    style: AnvilChoiceTagStyle,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val background = when (style) {
        AnvilChoiceTagStyle.Neutral -> colors.button
        AnvilChoiceTagStyle.Warning -> Color(0x12FB923C)
        AnvilChoiceTagStyle.Accent -> colors.accent.copy(alpha = 0.12f)
    }
    val border = when (style) {
        AnvilChoiceTagStyle.Neutral -> colors.border
        AnvilChoiceTagStyle.Warning -> Color(0x30FB923C)
        AnvilChoiceTagStyle.Accent -> colors.accent.copy(alpha = 0.35f)
    }
    val textColor = when (style) {
        AnvilChoiceTagStyle.Neutral -> colors.secondaryText
        AnvilChoiceTagStyle.Warning -> colors.warn
        AnvilChoiceTagStyle.Accent -> colors.accent
    }
    val shape = RoundedCornerShape(6.dp)
    Text(
        text = text,
        modifier = modifier
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        style = AnvilTextStyles.BodySmall.copy(
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Normal,
        ),
        color = textColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun SoftwareChoiceIcon(
    @DrawableRes iconRes: Int,
    @DrawableRes badgeIconRes: Int?,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Box(modifier = modifier.size(24.dp)) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
        )
        if (badgeIconRes != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(colors.accent)
                    .border(1.5.dp, colors.card, CircleShape)
                    .padding(2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(badgeIconRes),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    tint = Color.Black,
                )
            }
        }
    }
}

@Composable
fun AnvilSoftwareChoiceRow(
    title: String,
    description: String,
    @DrawableRes iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null,
    tagStyle: AnvilChoiceTagStyle = AnvilChoiceTagStyle.Neutral,
    @DrawableRes badgeIconRes: Int? = null,
    rowPadding: PaddingValues = PaddingValues(start = 12.dp, top = 12.dp, end = 16.dp, bottom = 12.dp),
    iconMarginEnd: Dp = 12.dp,
    descriptionMinLines: Int = 1,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(rowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnvilRadioMark(selected = selected)
        Spacer(Modifier.width(10.dp))
        SoftwareChoiceIcon(
            iconRes = iconRes,
            badgeIconRes = badgeIconRes,
            modifier = Modifier.padding(end = iconMarginEnd),
        )
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = AnvilTextStyles.CardTitle.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = colors.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tag != null) {
                    Spacer(Modifier.width(8.dp))
                    AnvilChoiceTag(text = tag, style = tagStyle)
                }
            }
            Spacer(Modifier.size(3.dp))
            Text(
                text = description,
                style = AnvilTextStyles.BodySmall.copy(
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Normal,
                ),
                color = colors.secondaryText,
                minLines = descriptionMinLines,
            )
        }
    }
}

data class AnvilVersionChoice(
    val key: String,
    val label: String,
)

@Composable
fun AnvilVersionChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(start = 20.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnvilRadioMark(selected = selected)
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = AnvilTextStyles.Body.copy(
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Normal,
            ),
            color = colors.primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnvilVersionPickerSheet(
    choices: List<AnvilVersionChoice>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = "Select Minecraft version",
    subtitle: String? = null,
) {
    val colors = AnvilThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val maxListHeight = LocalConfiguration.current.screenHeightDp.dp * 0.6f
    val rowHeightPx = with(LocalDensity.current) { 52.dp.roundToPx() }
    var pendingKey by remember { mutableStateOf<String?>(null) }
    var delivered by remember { mutableStateOf(false) }
    val visibleSelection = pendingKey ?: selectedKey

    val deliverSelection: (String) -> Unit = { key ->
        if (!delivered) {
            delivered = true
            onSelect(key)
        }
    }

    LaunchedEffect(visibleSelection, choices) {
        val index = choices.indexOfFirst { it.key == visibleSelection }
        if (index > 0) {
            withFrameNanos { }
            scrollState.scrollTo(index * rowHeightPx)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            pendingKey?.let { deliverSelection(it) }
            onDismissRequest()
        },
        sheetState = sheetState,
        modifier = modifier,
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
                .padding(top = 16.dp, bottom = 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 18.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.warningSheetHandle),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cardTinted),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_download),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = colors.accent,
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 14.dp),
                ) {
                    Text(
                        text = title,
                        style = AnvilTextStyles.CardTitle.copy(
                            fontSize = 18.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.sp,
                        ),
                        color = colors.contrast,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(Modifier.size(3.dp))
                        Text(
                            text = subtitle,
                            style = AnvilTextStyles.BodySmall.copy(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Normal,
                            ),
                            color = colors.secondaryText,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxListHeight)
                    .verticalScroll(scrollState)
                    .padding(top = 6.dp),
            ) {
                choices.forEach { choice ->
                    AnvilVersionChoiceRow(
                        label = choice.label,
                        selected = visibleSelection == choice.key,
                        onClick = {
                            if (pendingKey == null) {
                                pendingKey = choice.key
                                scope.launch {
                                    delay(140)
                                    deliverSelection(choice.key)
                                    onDismissRequest()
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}
