package com.example.ui.components

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ScheduledAction
import com.example.data.ScheduledTask
import com.example.ui.screens.servers.ScheduledTasksPresentation
import com.example.ui.theme.AnvilTextStyles
import com.example.ui.theme.AnvilThemeTokens
import java.util.Calendar
import java.util.Locale

/**
 * Recovered Anvil scheduled-task UI: fragment_create_server.xml scheduled
 * section, item_scheduled_task.xml rows and sheet_scheduled_task.xml editor.
 * All state is persisted through MineHost's existing ScheduledTask model;
 * row actions execute through the existing ScheduledTaskWorker.
 */

@Composable
fun AnvilScheduledTasksSection(
    tasks: List<ScheduledTask>,
    onAdd: () -> Unit,
    onEdit: (ScheduledTask) -> Unit,
    onRemove: (ScheduledTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = AnvilThemeTokens.colors
    AnvilSettingsCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_clock),
                contentDescription = stringResource(R.string.cd_scheduled_tasks),
                tint = colors.accent,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.create_server_section_scheduled_tasks),
                modifier = Modifier.weight(1f),
                style = AnvilTextStyles.CardTitle.copy(
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    letterSpacing = 0.06.em,
                ),
                color = colors.contrast,
            )
        }
        AnvilSettingsDivider()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = stringResource(R.string.create_server_desc_scheduled_tasks),
                style = AnvilTextStyles.BodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = colors.secondaryText,
            )
            Spacer(Modifier.height(4.dp))
            tasks.forEach { task ->
                key(task.id) {
                    AnvilScheduledTaskRow(
                        task = task,
                        onEdit = { onEdit(task) },
                        onRemove = { onRemove(task) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            AnvilScheduledAddButton(onClick = onAdd)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    painter = painterResource(R.drawable.anvil_ic_info),
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(14.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.create_server_scheduled_tasks_hint),
                    modifier = Modifier.weight(1f),
                    style = AnvilTextStyles.BodySmall.copy(lineHeight = 19.sp),
                    color = colors.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun AnvilScheduledTaskRow(
    task: ScheduledTask,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val action = task.actionEnum
    val actionLabel = if (action != null) {
        stringResource(ScheduledTasksPresentation.actionLabelRes(action))
    } else {
        task.action
    }
    val payloadLabel = taskPayloadLabel(task)
    val title = ScheduledTasksPresentation.title(actionLabel, payloadLabel)
    val subtitle = ScheduledTasksPresentation.subtitle(
        scheduleLabel = taskScheduleLabel(task),
        onlyWithPlayers = task.onlyWithPlayers,
        enabled = task.enabled,
        onlyPlayersLabel = stringResource(R.string.scheduled_row_only_players),
        pausedLabel = stringResource(R.string.scheduled_row_paused),
    )
    val removeShape = RoundedCornerShape(8.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(colors.cardTinted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(ScheduledTasksPresentation.iconRes(action)),
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier
                    .size(22.dp)
                    .alpha(if (task.enabled) 1f else 0.4f),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp, end = 8.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.alpha(if (task.enabled) 1f else 0.5f),
                style = AnvilTextStyles.Body.copy(fontSize = 14.sp, lineHeight = 18.sp),
                color = colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(1.dp))
            Text(
                text = subtitle,
                style = AnvilTextStyles.BodySmall,
                color = colors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(removeShape)
                .background(Color(0x1AFF5252))
                .border(1.dp, Color(0x2AFF5252), removeShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.anvil_ic_close),
                contentDescription = stringResource(R.string.cd_remove_scheduled_task),
                tint = Color(0xFFF87171),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun AnvilScheduledAddButton(onClick: () -> Unit) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(colors.card)
            .drawBehind {
                val strokeWidth = 1.dp.toPx()
                val inset = strokeWidth / 2f
                drawRoundRect(
                    color = colors.border,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - strokeWidth, size.height - strokeWidth),
                    cornerRadius = CornerRadius(8.dp.toPx() - inset, 8.dp.toPx() - inset),
                    style = Stroke(
                        width = strokeWidth,
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(6.dp.toPx(), 4.dp.toPx()),
                            0f,
                        ),
                    ),
                )
            }
            .clickable(onClick = onClick),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.anvil_ic_add),
            contentDescription = null,
            tint = colors.secondaryText,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(R.string.create_server_add_scheduled_task),
            style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
            color = colors.secondaryText,
        )
    }
}

@Composable
private fun taskPayloadLabel(task: ScheduledTask): String? = when (task.actionEnum) {
    ScheduledAction.ANNOUNCE, ScheduledAction.COMMAND -> task.payload
    ScheduledAction.SET_TIME -> stringResource(
        ScheduledTasksPresentation.timePresetLabelRes(task.payload),
    )
    ScheduledAction.SET_WEATHER -> stringResource(
        ScheduledTasksPresentation.weatherPresetLabelRes(task.payload),
    )
    else -> null
}

@Composable
private fun taskScheduleLabel(task: ScheduledTask): String {
    val context = LocalContext.current
    val everyOptions = stringArrayResource(R.array.scheduled_every_options).toList()
    val everyLabelFormat = stringResource(R.string.scheduled_every_label)
    val minutesFormat = stringResource(R.string.scheduled_minutes)
    val dailyLabelFormat = stringResource(R.string.scheduled_daily_label)
    val dailyTimeText = formatDailyTime(context, task.dailyAtMinutes ?: 0)
    return ScheduledTasksPresentation.scheduleLabel(
        everyMinutes = task.everyMinutes,
        dailyAtMinutes = task.dailyAtMinutes,
        everyOptionLabels = everyOptions,
        everyLabelFormat = everyLabelFormat,
        minutesFormat = minutesFormat,
        dailyLabelFormat = dailyLabelFormat,
        dailyTimeText = dailyTimeText,
    )
}

private fun formatDailyTime(context: Context, minutes: Int): String {
    val calendar = Calendar.getInstance()
    calendar.set(Calendar.HOUR_OF_DAY, minutes / 60)
    calendar.set(Calendar.MINUTE, minutes % 60)
    calendar.set(Calendar.SECOND, 0)
    return DateFormat.getTimeFormat(context).format(calendar.time)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnvilScheduledTaskSheet(
    existing: ScheduledTask?,
    onDismissRequest: () -> Unit,
    onSave: (ScheduledTask) -> Unit,
) {
    val colors = AnvilThemeTokens.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val initial = remember(existing) { ScheduledTasksPresentation.initialForm(existing) }
    var action by remember(existing) { mutableStateOf(initial.action) }
    var text by remember(existing) { mutableStateOf(initial.text) }
    var presetIndex by remember(existing) { mutableStateOf(initial.presetIndex) }
    var repeatPosition by remember(existing) { mutableStateOf(initial.repeatPosition) }
    var dailyAtMinutes by remember(existing) { mutableStateOf(initial.dailyAtMinutes) }
    var onlyWithPlayers by remember(existing) { mutableStateOf(initial.onlyWithPlayers) }
    var enabled by remember(existing) { mutableStateOf(initial.enabled) }
    var warn by remember(existing) { mutableStateOf(initial.warn) }
    var warnMessage by remember(existing) { mutableStateOf(initial.warnMessage) }
    var touched by remember(existing) { mutableStateOf(initial.isEditing) }
    var showTimePicker by remember(existing) { mutableStateOf(false) }

    val actionLabels = ScheduledTasksPresentation.supportedActions.map {
        context.getString(ScheduledTasksPresentation.actionLabelRes(it))
    }
    val actionIndex = ScheduledTasksPresentation.supportedActions.indexOf(action).coerceAtLeast(0)
    val actionDescription = context.getString(ScheduledTasksPresentation.actionDescriptionRes(action))

    val presetValues = ScheduledTasksPresentation.choicesForPreset(action)
    val presetLabels = presetValues.map {
        context.getString(ScheduledTasksPresentation.presetLabelRes(action, it))
    }

    val everyOptions = stringArrayResource(R.array.scheduled_every_options)
    val repeatChoices = remember(everyOptions, context) {
        val everyLabelFormat = context.getString(R.string.scheduled_every_label)
        everyOptions.map {
            String.format(Locale.getDefault(), everyLabelFormat, it)
        } + context.getString(R.string.scheduled_sheet_repeat_daily)
    }
    val repeatValue = repeatChoices.getOrElse(repeatPosition) {
        repeatChoices.firstOrNull().orEmpty()
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = colors.card,
        contentColor = colors.contrast,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 16.dp, bottom = 32.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.warningSheetHandle),
            )
            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.anvil_ic_clock),
                        contentDescription = null,
                        tint = colors.background,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            if (existing == null) {
                                R.string.scheduled_sheet_title_add
                            } else {
                                R.string.scheduled_sheet_title_edit
                            },
                        ),
                        style = AnvilTextStyles.ToolbarTitle,
                        color = colors.contrast,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.scheduled_sheet_subtitle),
                        style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                    )
                }
            }
            Spacer(Modifier.height(20.dp))

            // Action card
            AnvilSettingsCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.scheduled_sheet_label_action),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                            color = colors.contrast,
                        )
                        AnvilSheetSpinner(
                            value = actionLabels.getOrElse(actionIndex) {
                                actionLabels.firstOrNull().orEmpty()
                            },
                            choices = actionLabels,
                            onSelectIndex = { index ->
                                val next = ScheduledTasksPresentation.supportedActions.getOrNull(index)
                                if (next != null && next != action) {
                                    action = next
                                    presetIndex = 0
                                    if (!touched) {
                                        onlyWithPlayers = next == ScheduledAction.ANNOUNCE
                                    }
                                }
                            },
                            minWidth = 150.dp,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = actionDescription,
                        style = AnvilTextStyles.BodySmall.copy(lineHeight = 19.sp),
                        color = colors.secondaryText,
                    )

                    if (ScheduledTasksPresentation.supportsText(action)) {
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = stringResource(
                                if (action == ScheduledAction.ANNOUNCE) {
                                    R.string.scheduled_sheet_label_message
                                } else {
                                    R.string.scheduled_sheet_label_command
                                },
                            ),
                            style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                            color = colors.contrast,
                        )
                        Spacer(Modifier.height(8.dp))
                        AnvilSheetInput(
                            value = text,
                            onValueChange = { next ->
                                text = if (next.length > 200) next.take(200) else next
                            },
                            hint = stringResource(
                                if (action == ScheduledAction.ANNOUNCE) {
                                    R.string.scheduled_sheet_hint_message
                                } else {
                                    R.string.scheduled_sheet_hint_command
                                },
                            ),
                            capitalization = if (action == ScheduledAction.ANNOUNCE) {
                                KeyboardCapitalization.Sentences
                            } else {
                                KeyboardCapitalization.None
                            },
                            focusManager = focusManager,
                        )
                    }

                    if (ScheduledTasksPresentation.supportsPreset(action)) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(ScheduledTasksPresentation.presetTitleRes(action)),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                color = colors.contrast,
                            )
                            AnvilSheetSpinner(
                                value = presetLabels.getOrElse(presetIndex) {
                                    presetLabels.firstOrNull().orEmpty()
                                },
                                choices = presetLabels,
                                onSelectIndex = { index -> presetIndex = index },
                                minWidth = 130.dp,
                            )
                        }
                    }

                    if (ScheduledTasksPresentation.warnable(action)) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.scheduled_sheet_label_warn),
                                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                    color = colors.contrast,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(
                                        if (action == ScheduledAction.RESTART) {
                                            R.string.scheduled_sheet_desc_warn_restart
                                        } else {
                                            R.string.scheduled_sheet_desc_warn_clear
                                        },
                                    ),
                                    style = AnvilTextStyles.BodySmall,
                                    color = colors.secondaryText,
                                )
                            }
                            AnvilSwitch(
                                checked = warn,
                                onCheckedChange = {
                                    warn = it
                                    touched = true
                                },
                            )
                        }
                        if (warn) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(
                                    if (action == ScheduledAction.RESTART) {
                                        R.string.scheduled_sheet_desc_warn_message_restart
                                    } else {
                                        R.string.scheduled_sheet_desc_warn_message
                                    },
                                ),
                                style = AnvilTextStyles.BodySmall,
                                color = colors.secondaryText,
                            )
                            Spacer(Modifier.height(8.dp))
                            val warnHint = if (action == ScheduledAction.RESTART) {
                                ScheduledTasksPresentation.restartWarningHint(
                                    context.getString(R.string.scheduled_restart_warning),
                                )
                            } else {
                                context.getString(R.string.scheduled_clear_items_warning)
                            }
                            AnvilSheetInput(
                                value = warnMessage,
                                onValueChange = { next ->
                                    warnMessage = if (next.length > 200) next.take(200) else next
                                },
                                hint = warnHint,
                                capitalization = KeyboardCapitalization.Sentences,
                                focusManager = focusManager,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // Repeat card
            AnvilSettingsCard {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.scheduled_sheet_label_repeat),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                            color = colors.contrast,
                        )
                        AnvilSheetSpinner(
                            value = repeatValue,
                            choices = repeatChoices,
                            onSelectIndex = { index -> repeatPosition = index },
                            minWidth = 150.dp,
                        )
                    }

                    if (repeatPosition == ScheduledTasksPresentation.dailyRepeatIndex) {
                        AnvilSettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showTimePicker = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.scheduled_sheet_label_time),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                color = colors.contrast,
                            )
                            val timeShape = RoundedCornerShape(12.dp)
                            Row(
                                modifier = Modifier
                                    .clip(timeShape)
                                    .background(colors.button)
                                    .border(1.dp, colors.border, timeShape)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = formatDailyTime(context, dailyAtMinutes),
                                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                    color = colors.contrast,
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    painter = painterResource(R.drawable.anvil_ic_edit),
                                    contentDescription = null,
                                    tint = colors.secondaryText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    AnvilSettingsDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.scheduled_sheet_label_only_players),
                                style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                color = colors.contrast,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.scheduled_sheet_desc_only_players),
                                style = AnvilTextStyles.BodySmall,
                                color = colors.secondaryText,
                            )
                        }
                        AnvilSwitch(
                            checked = onlyWithPlayers,
                            onCheckedChange = {
                                onlyWithPlayers = it
                                touched = true
                            },
                        )
                    }

                    if (existing != null) {
                        AnvilSettingsDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.scheduled_sheet_label_enabled),
                                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                                    color = colors.contrast,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stringResource(R.string.scheduled_sheet_desc_enabled),
                                    style = AnvilTextStyles.BodySmall,
                                    color = colors.secondaryText,
                                )
                            }
                            AnvilSwitch(
                                checked = enabled,
                                onCheckedChange = { enabled = it },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))

            AnvilPrimaryButton(
                text = stringResource(R.string.scheduled_sheet_save),
                onClick = {
                    val blankText = ScheduledTasksPresentation.supportsText(action) && text.trim().isEmpty()
                    if (blankText) {
                        Toast.makeText(
                            context,
                            R.string.scheduled_sheet_error_empty,
                            Toast.LENGTH_SHORT,
                        ).show()
                    } else {
                        val task = ScheduledTasksPresentation.buildTask(
                            existing = existing,
                            action = action,
                            text = text,
                            presetIndex = presetIndex,
                            repeatPosition = repeatPosition,
                            dailyAtMinutes = dailyAtMinutes,
                            onlyWithPlayers = onlyWithPlayers,
                            enabledSwitch = enabled,
                            warnSwitch = warn,
                            warnMessage = warnMessage,
                        )
                        if (task != null) {
                            onSave(task)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClick = onDismissRequest),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = AnvilTextStyles.Body.copy(fontSize = 15.sp, lineHeight = 20.sp),
                    color = colors.secondaryText,
                )
            }
        }
    }

    if (showTimePicker) {
        DisposableEffect(context, showTimePicker) {
            val dialog = TimePickerDialog(
                context,
                { _, hourOfDay, minute ->
                    dailyAtMinutes = hourOfDay * 60 + minute
                    showTimePicker = false
                },
                (dailyAtMinutes / 60).coerceIn(0, 23),
                (dailyAtMinutes % 60).coerceIn(0, 59),
                DateFormat.is24HourFormat(context),
            )
            dialog.setOnDismissListener { showTimePicker = false }
            dialog.show()
            onDispose { dialog.dismiss() }
        }
    }
}

@Composable
private fun AnvilSheetSpinner(
    value: String,
    choices: List<String>,
    onSelectIndex: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minWidth: Dp = 150.dp,
) {
    val colors = AnvilThemeTokens.colors
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .widthIn(min = minWidth)
                .clip(shape)
                .background(colors.button)
                .border(1.dp, colors.border, shape)
                .clickable { expanded = true },
        ) {
            Text(
                text = value,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp, end = 32.dp, top = 8.dp, bottom = 8.dp),
                style = AnvilTextStyles.Body.copy(fontSize = 16.sp, lineHeight = 20.sp),
                color = colors.contrast,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
            choices.forEachIndexed { index, choice ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = choice,
                            style = AnvilTextStyles.Body.copy(fontSize = 16.sp, lineHeight = 20.sp),
                            color = colors.contrast,
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectIndex(index)
                    },
                )
            }
        }
    }
}

@Composable
private fun AnvilSheetInput(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    capitalization: KeyboardCapitalization,
    focusManager: FocusManager,
) {
    val colors = AnvilThemeTokens.colors
    val shape = RoundedCornerShape(12.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.button)
            .border(1.dp, colors.border, shape),
        singleLine = true,
        textStyle = AnvilTextStyles.Body.copy(
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = colors.contrast,
        ),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(
            capitalization = capitalization,
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        decorationBox = { innerTextField ->
            Box(
                modifier = Modifier.padding(12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && hint.isNotEmpty()) {
                    Text(
                        text = hint,
                        style = AnvilTextStyles.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                        color = colors.secondaryText,
                    )
                }
                innerTextField()
            }
        },
    )
}
