package com.example.connectionhelp

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens

private data class ChoiceRow(
    val iconRes: Int,
    val title: String,
    val summary: String?,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectionHelpSheet(
    facts: ConnectionHelpFacts,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenConsole: () -> Unit = {},
    onOpenNetworkAccess: () -> Unit = {},
    onOpenOverview: () -> Unit = {},
    onStartServer: () -> Unit = {},
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var answers by remember { mutableStateOf(ConnectionHelpAnswers()) }
    var pageStack by remember { mutableStateOf(listOf(ConnectionHelpPage.CLIENT)) }
    val page = pageStack.lastOrNull() ?: ConnectionHelpPage.CLIENT
    val stepInfo = ConnectionHelpPresentation.stepInfo(page, answers)

    fun push(next: ConnectionHelpPage) {
        pageStack = pageStack + next
    }

    fun back() {
        if (pageStack.size > 1) pageStack = pageStack.dropLast(1)
    }

    fun performAction(finding: ConnectionHelpFinding) {
        when (finding.action) {
            FindingAction.COPY_ADDRESS -> {
                val text = finding.copyText
                if (!text.isNullOrBlank()) {
                    clipboardManager.setText(AnnotatedString(text))
                    Toast.makeText(context, "Address copied", Toast.LENGTH_SHORT).show()
                }
            }
            FindingAction.OPEN_SETTINGS -> {
                onDismiss()
                onOpenSettings()
            }
            FindingAction.OPEN_CONSOLE -> {
                onDismiss()
                onOpenConsole()
            }
            FindingAction.OPEN_NETWORK_ACCESS -> {
                onDismiss()
                onOpenNetworkAccess()
            }
            FindingAction.OPEN_OVERVIEW -> {
                onDismiss()
                onOpenOverview()
            }
            FindingAction.START_SERVER,
            FindingAction.WAKE_SERVER -> {
                onDismiss()
                onStartServer()
            }
            null -> Unit
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 24.dp, bottom = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.warningSheetHandle),
            )
            Spacer(Modifier.height(8.dp))

            Box(Modifier.fillMaxWidth().height(40.dp)) {
                if (pageStack.size > 1) {
                    IconButton(
                        onClick = { back() },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = (-8).dp)
                            .size(40.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.anvil_ic_arrow_back),
                            contentDescription = "Back",
                            tint = colors.secondaryText,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(72.dp)
                        .height(4.dp)
                        .clearAndSetSemantics {
                            contentDescription = "Step ${stepInfo.current} of ${stepInfo.total}"
                        },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    repeat(stepInfo.total) { index ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (index < stepInfo.current) colors.accent else colors.border),
                        )
                    }
                }
            }

            when (page) {
                ConnectionHelpPage.CLIENT -> QuestionPage(
                    title = ConnectionHelpPresentation.CLIENT_TITLE,
                    subtitle = ConnectionHelpPresentation.CLIENT_SUBTITLE,
                ) {
                    ChoiceCard(
                        rows = ConnectionHelpClient.values().map { client ->
                            ChoiceRow(
                                iconRes = clientIconRes(client),
                                title = client.title,
                                summary = client.summary,
                                onClick = {
                                    answers = answers.copy(client = client)
                                    push(ConnectionHelpPage.LOCATION)
                                },
                            )
                        },
                    )
                }
                ConnectionHelpPage.LOCATION -> QuestionPage(
                    title = ConnectionHelpPresentation.LOCATION_TITLE,
                    subtitle = ConnectionHelpPresentation.LOCATION_SUBTITLE,
                ) {
                    ChoiceCard(
                        rows = ConnectionHelpLocation.values().map { location ->
                            ChoiceRow(
                                iconRes = locationIconRes(location),
                                title = location.title,
                                summary = location.summary,
                                onClick = {
                                    answers = answers.copy(location = location)
                                    push(ConnectionHelpPage.SYMPTOM)
                                },
                            )
                        },
                    )
                }
                ConnectionHelpPage.SYMPTOM -> QuestionPage(
                    title = ConnectionHelpPresentation.SYMPTOM_TITLE,
                    subtitle = ConnectionHelpPresentation.SYMPTOM_SUBTITLE,
                ) {
                    SymptomGroups(
                        onSelect = { symptom ->
                            val next = ConnectionHelpPresentation.addressStepNeeded(answers.client, symptom)
                            answers = answers.copy(symptom = symptom, addressSkipped = false)
                            push(if (next) ConnectionHelpPage.ADDRESS else ConnectionHelpPage.RESULT)
                        },
                    )
                }
                ConnectionHelpPage.ADDRESS -> AddressPage(
                    answers = answers,
                    onAddressChange = { answers = answers.copy(typedAddress = it, addressSkipped = false) },
                    onPortChange = { value ->
                        answers = answers.copy(
                            typedPort = value.filter { it.isDigit() }.take(5),
                            addressSkipped = false,
                        )
                    },
                    onCheck = {
                        answers = answers.copy(
                            typedAddress = answers.typedAddress.trim(),
                            typedPort = answers.typedPort.trim(),
                            addressSkipped = false,
                        )
                        push(ConnectionHelpPage.RESULT)
                    },
                    onSkip = {
                        answers = answers.copy(addressSkipped = true)
                        push(ConnectionHelpPage.RESULT)
                    },
                )
                ConnectionHelpPage.RESULT -> {
                    val result = ConnectionHelpPresentation.buildResult(facts, answers)
                    ResultPage(
                        result = result,
                        onFixed = onDismiss,
                        onNotIt = { push(ConnectionHelpPage.STUCK) },
                        onAction = { performAction(it) },
                    )
                }
                ConnectionHelpPage.STUCK -> StuckPage(
                    summary = ConnectionHelpPresentation.buildStuckSummary(facts, answers),
                    onOpenConsole = {
                        onDismiss()
                        onOpenConsole()
                    },
                    onOpenNetwork = {
                        onDismiss()
                        onOpenNetworkAccess()
                    },
                    onCopyDetails = {
                        clipboardManager.setText(
                            AnnotatedString(ConnectionHelpPresentation.buildStuckSummary(facts, answers))
                        )
                        Toast.makeText(context, ConnectionHelpPresentation.STUCK_COPY_CONFIRM, Toast.LENGTH_SHORT).show()
                    },
                    onClose = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun QuestionPage(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = colors.contrast,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(20.dp))
        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), content = content)
    }
}

@Composable
private fun SymptomGroups(onSelect: (ConnectionHelpSymptom) -> Unit) {
    val colors = AnvilThemeTokens.colors
    val groups = listOf(SymptomGroup.CONNECT, SymptomGroup.KICKED, SymptomGroup.PLAYING)
    Column(Modifier.fillMaxWidth()) {
        groups.forEachIndexed { groupIndex, group ->
            if (groupIndex > 0) Spacer(Modifier.height(14.dp))
            Text(
                text = group.label,
                style = AnvilTextStyles.SectionLabel.copy(
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.6.sp,
                ),
                color = colors.secondaryText,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
            ChoiceCard(
                rows = ConnectionHelpPresentation.symptomsFor(group).map { symptom ->
                    ChoiceRow(
                        iconRes = symptomIconRes(symptom),
                        title = symptom.title,
                        summary = symptom.summary,
                        onClick = { onSelect(symptom) },
                    )
                },
            )
        }
    }
}

@Composable
private fun ChoiceCard(rows: List<ChoiceRow>) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.card)
            .border(1.dp, colors.border, shape),
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 66.dp)
                        .height(1.dp)
                        .background(colors.border),
                )
            }
            ChoiceRowView(row)
        }
    }
}

@Composable
private fun ChoiceRowView(row: ChoiceRow) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = row.onClick)
            .defaultMinSize(minHeight = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                painter = painterResource(row.iconRes),
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = row.title,
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = colors.contrast,
            )
            if (!row.summary.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = row.summary,
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = colors.secondaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
private fun AddressPage(
    answers: ConnectionHelpAnswers,
    onAddressChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onCheck: () -> Unit,
    onSkip: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val isBedrock = answers.client == ConnectionHelpClient.BEDROCK
    val canCheck = answers.typedAddress.isNotBlank()
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = ConnectionHelpPresentation.ADDRESS_TITLE,
            style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = colors.contrast,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = ConnectionHelpPresentation.ADDRESS_SUBTITLE,
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            AddressField(
                label = ConnectionHelpPresentation.ADDRESS_LABEL,
                value = answers.typedAddress,
                placeholder = ConnectionHelpPresentation.ADDRESS_HINT,
                keyboardType = KeyboardType.Uri,
                onValueChange = onAddressChange,
                onDone = { if (canCheck) onCheck() },
                modifier = Modifier.weight(1f),
            )
            if (isBedrock) {
                Spacer(Modifier.width(10.dp))
                AddressField(
                    label = ConnectionHelpPresentation.PORT_LABEL,
                    value = answers.typedPort,
                    placeholder = "19132",
                    keyboardType = KeyboardType.Number,
                    onValueChange = onPortChange,
                    onDone = { if (canCheck) onCheck() },
                    modifier = Modifier.width(104.dp),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onCheck,
            enabled = canCheck,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.background,
                disabledContainerColor = colors.accent.copy(alpha = 0.35f),
                disabledContentColor = colors.background.copy(alpha = 0.6f),
            ),
            contentPadding = PaddingValues(horizontal = 20.dp),
        ) {
            Text(
                text = ConnectionHelpPresentation.ADDRESS_CHECK,
                style = AnvilTextStyles.Button.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
            )
        }
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = onSkip,
            modifier = Modifier.align(Alignment.CenterHorizontally).height(48.dp),
        ) {
            Text(
                text = ConnectionHelpPresentation.ADDRESS_SKIP,
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                color = colors.secondaryText,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AddressField(
    label: String,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(14.dp)
    Column(modifier) {
        Text(
            text = label,
            style = AnvilTextStyles.CardTitle.copy(
                fontSize = 10.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.6.sp,
            ),
            color = colors.secondaryText,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp, color = colors.contrast),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(colors.card)
                        .border(1.dp, colors.border, shape)
                        .padding(14.dp),
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                            color = colors.secondaryText,
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun ResultPage(
    result: ConnectionHelpResult,
    onFixed: () -> Unit,
    onNotIt: () -> Unit,
    onAction: (ConnectionHelpFinding) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.cardTinted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_search),
                contentDescription = null,
                tint = colors.warn,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = result.title,
            style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = colors.contrast,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = result.subtitle,
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
        if (result.showAddressOk) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(colors.button)
                    .border(1.dp, colors.border, RoundedCornerShape(6.dp))
                    .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_check),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = ConnectionHelpPresentation.ADDRESS_OK_LABEL,
                    style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = colors.secondaryText,
                )
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
            result.findings.forEach { finding ->
                FindingCard(finding = finding, onAction = onAction, modifier = Modifier.padding(bottom = 12.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onFixed,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.5.dp, colors.border),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.contrast),
            contentPadding = PaddingValues(horizontal = 20.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_check),
                contentDescription = null,
                tint = colors.contrast,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = ConnectionHelpPresentation.FIXED_LABEL,
                style = AnvilTextStyles.Button.copy(fontSize = 16.sp),
            )
        }
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = onNotIt,
            modifier = Modifier.height(48.dp),
        ) {
            Text(
                text = ConnectionHelpPresentation.NOT_IT_LABEL,
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                color = colors.secondaryText,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun FindingCard(
    finding: ConnectionHelpFinding,
    onAction: (ConnectionHelpFinding) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardTinted)
            .padding(16.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_warning),
                contentDescription = null,
                tint = colors.warn,
                modifier = Modifier.padding(top = 1.dp, end = 12.dp).size(22.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = finding.title,
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = colors.contrast,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = ConnectionHelpPresentation.LABEL_ISSUE,
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = colors.warn,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = finding.issue,
                    style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = ConnectionHelpPresentation.LABEL_FIX,
                    style = AnvilTextStyles.CardTitle.copy(fontSize = 11.sp, lineHeight = 14.sp),
                    color = colors.highlight,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = finding.fix,
                    style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = colors.secondaryText,
                )
                val actionLabel = finding.actionLabel
                if (finding.action != null && !actionLabel.isNullOrBlank()) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = { onAction(finding) },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.contrast),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        val iconRes = actionIconRes(finding.action)
                        if (iconRes != null) {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = null,
                                tint = colors.contrast,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = actionLabel,
                            style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StuckPage(
    summary: String,
    onOpenConsole: () -> Unit,
    onOpenNetwork: () -> Unit,
    onCopyDetails: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.cardTinted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_logs),
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = ConnectionHelpPresentation.STUCK_TITLE,
            style = AnvilTextStyles.ToolbarTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = colors.contrast,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = ConnectionHelpPresentation.STUCK_BODY,
            style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(20.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.cardTinted)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(12.dp),
        ) {
            Text(
                text = ConnectionHelpPresentation.STUCK_DETAILS_LABEL,
                style = AnvilTextStyles.SectionLabel.copy(
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    letterSpacing = 0.6.sp,
                ),
                color = colors.secondaryText,
                modifier = Modifier.padding(start = 2.dp, bottom = 6.dp),
            )
            Text(
                text = summary,
                style = AnvilTextStyles.BodySmall.copy(fontSize = 11.sp, lineHeight = 16.sp),
                color = colors.secondaryText,
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onOpenConsole,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.background,
            ),
            contentPadding = PaddingValues(horizontal = 20.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_logs),
                contentDescription = null,
                tint = colors.background,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = ConnectionHelpPresentation.STUCK_CONSOLE_ACTION,
                style = AnvilTextStyles.Button.copy(fontSize = 16.sp),
                color = colors.background,
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenNetwork,
            modifier = Modifier.fillMaxWidth().height(44.dp),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, colors.border),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.contrast),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_network),
                contentDescription = null,
                tint = colors.contrast,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = ConnectionHelpPresentation.STUCK_NETWORK_ACTION,
                style = AnvilTextStyles.CardTitle.copy(fontSize = 14.sp, lineHeight = 18.sp),
            )
        }
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = onCopyDetails,
            modifier = Modifier.height(40.dp),
        ) {
            Text(
                text = ConnectionHelpPresentation.STUCK_COPY_ACTION,
                style = AnvilTextStyles.Body.copy(fontSize = 13.sp),
                color = colors.secondaryText,
            )
        }
        TextButton(
            onClick = onClose,
            modifier = Modifier.height(48.dp),
        ) {
            Text(
                text = ConnectionHelpPresentation.STUCK_CLOSE,
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp),
                color = colors.secondaryText,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun clientIconRes(client: ConnectionHelpClient): Int = when (client) {
    ConnectionHelpClient.JAVA -> R.drawable.anvil_ic_edition_java
    ConnectionHelpClient.BEDROCK -> R.drawable.anvil_ic_edition_bedrock
    ConnectionHelpClient.CONSOLE -> R.drawable.anvil_ic_gamepad
}

private fun locationIconRes(location: ConnectionHelpLocation): Int = when (location) {
    ConnectionHelpLocation.THIS_PHONE -> R.drawable.anvil_ic_smartphone
    ConnectionHelpLocation.SAME_WIFI -> R.drawable.anvil_ic_wifi
    ConnectionHelpLocation.ELSEWHERE -> R.drawable.anvil_ic_globe
}

private fun symptomIconRes(symptom: ConnectionHelpSymptom): Int = when (symptom) {
    ConnectionHelpSymptom.TIMEOUT -> R.drawable.anvil_ic_clock
    ConnectionHelpSymptom.UNKNOWN_HOST -> R.drawable.anvil_ic_globe
    ConnectionHelpSymptom.WORLD -> R.drawable.anvil_ic_edition_bedrock
    ConnectionHelpSymptom.NOT_LISTED -> R.drawable.anvil_ic_wifi
    ConnectionHelpSymptom.OUTDATED -> R.drawable.anvil_ic_update
    ConnectionHelpSymptom.WHITELIST -> R.drawable.anvil_ic_shield
    ConnectionHelpSymptom.BANNED_FULL -> R.drawable.anvil_ic_lucide_users
    ConnectionHelpSymptom.SESSION -> R.drawable.anvil_ic_key
    ConnectionHelpSymptom.NOT_SIGNED_IN -> R.drawable.anvil_ic_person
    ConnectionHelpSymptom.MODS -> R.drawable.anvil_ic_stack
    ConnectionHelpSymptom.PACK -> R.drawable.anvil_ic_archive
    ConnectionHelpSymptom.MULTIPLAYER -> R.drawable.anvil_ic_block
    ConnectionHelpSymptom.LAGGY -> R.drawable.anvil_ic_bolt
    ConnectionHelpSymptom.DISCONNECTS -> R.drawable.anvil_ic_network
    ConnectionHelpSymptom.OTHER -> R.drawable.anvil_ic_info
}

private fun actionIconRes(action: FindingAction?): Int? = when (action) {
    FindingAction.OPEN_SETTINGS -> R.drawable.anvil_ic_settings
    FindingAction.OPEN_CONSOLE -> R.drawable.anvil_ic_logs
    FindingAction.OPEN_NETWORK_ACCESS -> R.drawable.anvil_ic_network
    FindingAction.OPEN_OVERVIEW -> R.drawable.anvil_ic_server
    FindingAction.START_SERVER,
    FindingAction.WAKE_SERVER -> R.drawable.anvil_ic_play_solid
    FindingAction.COPY_ADDRESS -> R.drawable.anvil_ic_copy
    null -> null
}