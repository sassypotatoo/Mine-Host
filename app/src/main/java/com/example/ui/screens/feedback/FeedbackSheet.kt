package com.example.ui.screens.feedback

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.backend.BackendRegistry
import com.example.feedback.FeedbackCategory
import com.example.feedback.FeedbackDeviceInfo
import com.example.feedback.FeedbackLogState
import com.example.feedback.FeedbackLogRow
import com.example.feedback.FeedbackPresentation
import com.example.feedback.FeedbackProvider
import com.example.ui.components.AnvilSwitch
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import kotlinx.coroutines.launch

/**
 * Recovered sheet_feedback.xml UI.
 *
 * Recreates the handle, 44dp tinted feedback tile, title/subtitle, category pills, multiline
 * message input with 2,000-character cap and late counter, problem-only log attachment row,
 * device-info toggle, optional signed-in contact row, Send pill and success panel. Real
 * drafts persist locally. Submission and log upload go through [FeedbackProvider]; the
 * default provider is unavailable and returns honest failures instead of fake success.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackSheet(
    signedInEmail: String?,
    logs: List<String>,
    deviceInfo: FeedbackDeviceInfo,
    appVersionName: String,
    appVersionCode: Int,
    onDismissRequest: () -> Unit,
    onRequireSignIn: () -> Unit,
    source: String = "profile",
    provider: FeedbackProvider = BackendRegistry.feedback,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val contactEmail = signedInEmail?.trim()?.takeIf { it.isNotEmpty() }
    val prefs = remember(context) {
        context.applicationContext.getSharedPreferences(
            FeedbackPresentation.DRAFT_PREFS,
            Context.MODE_PRIVATE,
        )
    }

    var category by remember {
        mutableStateOf(
            FeedbackPresentation.categoryFromKey(
                prefs.getString(FeedbackPresentation.DRAFT_CATEGORY_KEY, null),
            ) ?: FeedbackCategory.IDEA,
        )
    }
    var message by remember {
        mutableStateOf(prefs.getString(FeedbackPresentation.DRAFT_TEXT_KEY, "").orEmpty())
    }
    var includeDeviceInfo by remember { mutableStateOf(true) }
    var allowContactReply by remember { mutableStateOf(false) }
    var logState by remember { mutableStateOf<FeedbackLogState>(FeedbackLogState.Empty) }
    var sending by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }

    fun persistDraftIfNeeded() {
        if (sent) return
        val editor = prefs.edit()
        if (message.isBlank()) {
            editor.remove(FeedbackPresentation.DRAFT_TEXT_KEY)
                .remove(FeedbackPresentation.DRAFT_CATEGORY_KEY)
        } else {
            editor.putString(FeedbackPresentation.DRAFT_TEXT_KEY, message)
                .putString(FeedbackPresentation.DRAFT_CATEGORY_KEY, category.key)
        }
        editor.apply()
    }

    fun dismiss() {
        persistDraftIfNeeded()
        onDismissRequest()
    }

    fun attachLog() {
        if (logs.isEmpty() || logState is FeedbackLogState.Uploading) return
        logState = FeedbackLogState.Uploading
        val logSnapshot = logs.toList()
        scope.launch {
            provider.uploadLog(logSnapshot).fold(
                onSuccess = { attachment ->
                    logState = if (attachment.reference.isBlank()) {
                        FeedbackLogState.Failed("The log upload didn't return an attachment.")
                    } else {
                        FeedbackLogState.Attached(attachment)
                    }
                },
                onFailure = { failure ->
                    logState = FeedbackLogState.Failed(
                        failure.message?.trim()?.takeIf { it.isNotEmpty() },
                    )
                },
            )
        }
    }

    fun submit() {
        if (sending) return
        if (contactEmail == null) {
            persistDraftIfNeeded()
            onDismissRequest()
            onRequireSignIn()
            return
        }
        if (message.trim().length < FeedbackPresentation.MIN_MESSAGE_LENGTH) return
        errorMessage = null
        sending = true
        val attachment = (logState as? FeedbackLogState.Attached)?.attachment
        val draft = FeedbackPresentation.buildDraft(
            category = category,
            message = message,
            includeDeviceInfo = includeDeviceInfo,
            deviceInfo = deviceInfo,
            signedInEmail = contactEmail,
            allowContactReply = allowContactReply,
            attachment = attachment,
            source = source,
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
        )
        scope.launch {
            provider.submit(draft).fold(
                onSuccess = {
                    sending = false
                    sent = true
                    prefs.edit()
                        .remove(FeedbackPresentation.DRAFT_TEXT_KEY)
                        .remove(FeedbackPresentation.DRAFT_CATEGORY_KEY)
                        .apply()
                },
                onFailure = { failure ->
                    sending = false
                    errorMessage = FeedbackPresentation.failureMessage(failure)
                },
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = { dismiss() },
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
                .padding(top = 16.dp, bottom = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 20.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.warningSheetHandle),
            )

            AnimatedVisibility(
                visible = !sent,
                enter = fadeIn(tween(200)),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    FeedbackHeader()
                    CategoryPills(
                        selected = category,
                        enabled = !sending,
                        onSelect = { category = it },
                    )
                    MessageInput(
                        value = message,
                        hint = FeedbackPresentation.hint(category),
                        enabled = !sending,
                        onValueChange = { updated ->
                            message = updated.take(FeedbackPresentation.MAX_MESSAGE_LENGTH)
                        },
                    )
                    val counter = FeedbackPresentation.counterText(message.length)
                    if (counter != null) {
                        Text(
                            text = counter,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, top = 6.dp),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                            color = colors.secondaryText,
                            textAlign = TextAlign.End,
                        )
                    }
                    if (category == FeedbackCategory.PROBLEM) {
                        AttachLogRow(
                            row = FeedbackPresentation.logRow(logState, logs.isNotEmpty()),
                            onAttach = { attachLog() },
                            onRemove = { logState = FeedbackLogState.Empty },
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, top = 16.dp)
                            .height(1.dp)
                            .background(colors.border),
                    )
                    DeviceInfoRow(
                        checked = includeDeviceInfo,
                        enabled = !sending,
                        onToggle = { includeDeviceInfo = it },
                    )
                    if (contactEmail != null) {
                        ContactRow(
                            email = contactEmail,
                            checked = allowContactReply,
                            enabled = !sending,
                            onToggle = { allowContactReply = it },
                        )
                    }

                    val signedIn = contactEmail != null
                    val uploadingLog = logState is FeedbackLogState.Uploading
                    val sendEnabled = FeedbackPresentation.isSendEnabled(
                        signedIn = signedIn,
                        message = message,
                        sending = sending,
                        uploadingLog = uploadingLog,
                    )
                    val sendLabel = FeedbackPresentation.sendLabel(signedIn)
                    val sendAlpha = FeedbackPresentation.sendButtonAlpha(
                        signedIn = signedIn,
                        message = message,
                        sending = sending,
                        uploadingLog = uploadingLog,
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 24.dp, top = 16.dp),
                    ) {
                        Button(
                            onClick = { submit() },
                            enabled = sendEnabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .alpha(sendAlpha),
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.background,
                                disabledContainerColor = colors.accent,
                                disabledContentColor = colors.background,
                            ),
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Text(
                                text = if (sending) "" else sendLabel,
                                style = AnvilTextStyles.Button.copy(
                                    fontSize = 16.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = colors.background,
                            )
                        }
                        if (sending) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(24.dp),
                                color = colors.background,
                                strokeWidth = 2.dp,
                            )
                        }
                    }

                    val error = errorMessage
                    if (error != null) {
                        Text(
                            text = error,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, top = 10.dp),
                            style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                            color = colors.danger,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = sent,
                enter = fadeIn(tween(200)),
            ) {
                FeedbackSuccess(onClose = { dismiss() })
            }
        }
    }
}

@Composable
private fun FeedbackHeader() {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.cardTinted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_feedback),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = colors.accent,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp),
        ) {
            Text(
                text = FeedbackPresentation.TITLE,
                style = AnvilTextStyles.ToolbarTitle.copy(
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.contrast,
            )
            Text(
                text = FeedbackPresentation.SUBTITLE,
                modifier = Modifier.padding(top = 2.dp),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 18.sp),
                color = colors.secondaryText,
            )
        }
    }
}

@Composable
private fun CategoryPills(
    selected: FeedbackCategory,
    enabled: Boolean,
    onSelect: (FeedbackCategory) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 20.dp),
    ) {
        FeedbackPresentation.categories.forEach { option ->
            val isSelected = option.category == selected
            val shape = RoundedCornerShape(50)
            Box(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .clip(shape)
                    .background(
                        if (isSelected) colors.accent.copy(alpha = 0.1f) else colors.button,
                    )
                    .border(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) colors.accent else colors.border,
                        shape = shape,
                    )
                    .clickable(enabled = enabled) { onSelect(option.category) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Text(
                    text = option.label,
                    style = AnvilTextStyles.CardTitle.copy(
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = if (isSelected) colors.accent else colors.secondaryText,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun MessageInput(
    value: String,
    hint: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(12.dp)
    val textStyle = AnvilTextStyles.Body.copy(
        fontSize = 15.sp,
        lineHeight = 21.sp,
        color = colors.contrast,
    )
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 14.dp)
            .clip(shape)
            .background(colors.button)
            .border(1.dp, colors.border, shape),
        enabled = enabled,
        textStyle = textStyle,
        cursorBrush = SolidColor(colors.accent),
        minLines = 4,
        maxLines = 8,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            autoCorrectEnabled = true,
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Default,
        ),
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = hint,
                        style = TextStyle(
                            fontFamily = AnvilTextStyles.Body.fontFamily,
                            fontSize = 15.sp,
                            lineHeight = 21.sp,
                        ),
                        color = colors.secondaryText,
                    )
                }
                innerTextField()
            }
        },
    )
}

@Composable
private fun AttachLogRow(
    row: FeedbackLogRow,
    onAttach: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, top = 10.dp)
            .heightIn(min = 56.dp)
            .alpha(row.alpha)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.cardTinted)
            .clickable(enabled = row.enabled, onClick = onAttach)
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (row.showProgress) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = colors.secondaryText,
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_logs),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.secondaryText,
                )
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 8.dp),
        ) {
            Text(
                text = row.title,
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 19.sp),
                color = colors.contrast,
            )
            Text(
                text = row.detail,
                modifier = Modifier.padding(top = 2.dp),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = if (row.detailIsError) colors.danger else colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (row.showRemove) {
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_close),
                    contentDescription = FeedbackPresentation.ATTACH_LOG_REMOVE,
                    modifier = Modifier.size(18.dp),
                    tint = colors.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun DeviceInfoRow(
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onToggle(!checked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = FeedbackPresentation.DEVICE_INFO_TITLE,
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = colors.contrast,
            )
            Text(
                text = FeedbackPresentation.DEVICE_INFO_DESC,
                modifier = Modifier.padding(top = 2.dp),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.secondaryText,
            )
        }
        AnvilSwitch(
            checked = checked,
            onCheckedChange = onToggle,
            enabled = enabled,
        )
    }
}

@Composable
private fun ContactRow(
    email: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onToggle(!checked) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = FeedbackPresentation.CONTACT_TITLE,
                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                color = colors.contrast,
            )
            Text(
                text = FeedbackPresentation.contactDescription(email),
                modifier = Modifier.padding(top = 2.dp),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Checkbox(
            checked = checked,
            onCheckedChange = if (enabled) onToggle else null,
            enabled = enabled,
            colors = CheckboxDefaults.colors(
                checkedColor = colors.accent,
                uncheckedColor = colors.secondaryText,
                checkmarkColor = colors.background,
                disabledCheckedColor = colors.accent.copy(alpha = 0.35f),
                disabledUncheckedColor = colors.secondaryText.copy(alpha = 0.35f),
            ),
        )
    }
}

@Composable
private fun FeedbackSuccess(onClose: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .size(72.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.cardTinted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_check),
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = colors.highlight,
            )
        }
        Text(
            text = FeedbackPresentation.SUCCESS_TITLE,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 20.dp),
            style = AnvilTextStyles.ToolbarTitle.copy(
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = colors.contrast,
            textAlign = TextAlign.Center,
        )
        Text(
            text = FeedbackPresentation.SUCCESS_MESSAGE,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, top = 12.dp),
            style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 23.sp),
            color = colors.secondaryText,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onClose,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accent,
                contentColor = colors.background,
            ),
            contentPadding = PaddingValues(0.dp),
        ) {
            Text(
                text = FeedbackPresentation.CLOSE,
                style = AnvilTextStyles.Button.copy(
                    fontSize = 16.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = colors.background,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}
