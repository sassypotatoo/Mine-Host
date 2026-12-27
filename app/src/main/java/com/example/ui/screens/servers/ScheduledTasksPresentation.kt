package com.example.ui.screens.servers

import com.example.R
import com.example.data.ScheduledAction
import com.example.data.ScheduledTask
import java.util.Locale
import java.util.UUID

data class ScheduledActionSpec(
    val action: ScheduledAction,
    val labelRes: Int,
    val descriptionRes: Int,
    val iconRes: Int,
)

data class ScheduledTaskForm(
    val action: ScheduledAction,
    val text: String,
    val presetIndex: Int,
    val repeatPosition: Int,
    val dailyAtMinutes: Int,
    val onlyWithPlayers: Boolean,
    val enabled: Boolean,
    val warn: Boolean,
    val warnMessage: String,
    val isEditing: Boolean,
)

/**
 * Pure presentation and editor rules recovered from Anvil MC 2.3.6:
 * `Y1/z3`, `Y1/R2` save case 4, `Y1/s3`, `Y1/u3` and
 * `CreateServerFragment.u2`. Kept free of Android resources so the rules can
 * be covered by JVM unit tests.
 */
object ScheduledTasksPresentation {
    const val DEFAULT_DAILY_MINUTES = 240
    const val FALLBACK_EVERY_MINUTES = 30

    val supportedActions: List<ScheduledAction> = ScheduledAction.entries.toList()

    /** `EVERY_MINUTE_OPTIONS.length` — repeat-spinner index of the daily option. */
    val dailyRepeatIndex: Int = ScheduledTask.EVERY_MINUTE_OPTIONS.size

    fun actionSpec(action: ScheduledAction): ScheduledActionSpec = when (action) {
        ScheduledAction.ANNOUNCE -> ScheduledActionSpec(
            action = action,
            labelRes = R.string.scheduled_action_announce,
            descriptionRes = R.string.scheduled_action_announce_desc,
            iconRes = R.drawable.anvil_ic_chat,
        )
        ScheduledAction.SAVE -> ScheduledActionSpec(
            action = action,
            labelRes = R.string.scheduled_action_save,
            descriptionRes = R.string.scheduled_action_save_desc,
            iconRes = R.drawable.anvil_ic_floppy_disk,
        )
        ScheduledAction.RESTART -> ScheduledActionSpec(
            action = action,
            labelRes = R.string.scheduled_action_restart,
            descriptionRes = R.string.scheduled_action_restart_desc,
            iconRes = R.drawable.anvil_ic_refresh,
        )
        ScheduledAction.SET_TIME -> ScheduledActionSpec(
            action = action,
            labelRes = R.string.scheduled_action_set_time,
            descriptionRes = R.string.scheduled_action_set_time_desc,
            iconRes = R.drawable.anvil_ic_clock,
        )
        ScheduledAction.SET_WEATHER -> ScheduledActionSpec(
            action = action,
            labelRes = R.string.scheduled_action_set_weather,
            descriptionRes = R.string.scheduled_action_set_weather_desc,
            iconRes = R.drawable.anvil_ic_globe,
        )
        ScheduledAction.CLEAR_ITEMS -> ScheduledActionSpec(
            action = action,
            labelRes = R.string.scheduled_action_clear_items,
            descriptionRes = R.string.scheduled_action_clear_items_desc,
            iconRes = R.drawable.anvil_ic_trash,
        )
        ScheduledAction.COMMAND -> ScheduledActionSpec(
            action = action,
            labelRes = R.string.scheduled_action_command,
            descriptionRes = R.string.scheduled_action_command_desc,
            iconRes = R.drawable.anvil_ic_terminal,
        )
        ScheduledAction.BACKUP -> ScheduledActionSpec(
            action = action,
            labelRes = R.string.scheduled_action_backup,
            descriptionRes = R.string.scheduled_action_backup_desc,
            iconRes = R.drawable.anvil_ic_cloud_upload,
        )
    }

    fun actionLabelRes(action: ScheduledAction): Int = actionSpec(action).labelRes

    fun actionDescriptionRes(action: ScheduledAction): Int = actionSpec(action).descriptionRes

    fun iconRes(action: ScheduledAction?): Int =
        action?.let { actionSpec(it).iconRes } ?: R.drawable.anvil_ic_clock

    /** Recovered `s3.b()`: action requires a text payload. */
    fun supportsText(action: ScheduledAction): Boolean =
        action == ScheduledAction.ANNOUNCE || action == ScheduledAction.COMMAND

    /** Recovered `s3.b()` branch in `a()`: action uses a preset spinner. */
    fun supportsPreset(action: ScheduledAction): Boolean =
        action == ScheduledAction.SET_TIME || action == ScheduledAction.SET_WEATHER

    /** Recovered `s3.a()`: action has warning switch and warning-message input. */
    fun warnable(action: ScheduledAction): Boolean =
        action == ScheduledAction.RESTART || action == ScheduledAction.CLEAR_ITEMS

    fun choicesForPreset(action: ScheduledAction): List<String> = when (action) {
        ScheduledAction.SET_TIME -> ScheduledTask.TIME_PRESETS
        ScheduledAction.SET_WEATHER -> ScheduledTask.WEATHER_PRESETS
        else -> emptyList()
    }

    fun timePresetLabelRes(value: String?): Int = when (value) {
        "noon" -> R.string.scheduled_time_noon
        "night" -> R.string.scheduled_time_night
        "midnight" -> R.string.scheduled_time_midnight
        else -> R.string.scheduled_time_day
    }

    fun weatherPresetLabelRes(value: String?): Int = when (value) {
        "rain" -> R.string.scheduled_weather_rain
        "thunder" -> R.string.scheduled_weather_thunder
        else -> R.string.scheduled_weather_clear
    }

    fun presetLabelRes(action: ScheduledAction, value: String?): Int = when (action) {
        ScheduledAction.SET_TIME -> timePresetLabelRes(value)
        else -> weatherPresetLabelRes(value)
    }

    fun presetTitleRes(action: ScheduledAction): Int = when (action) {
        ScheduledAction.SET_TIME -> R.string.scheduled_sheet_label_time_preset
        else -> R.string.scheduled_sheet_label_weather_preset
    }

    /** Recovered `a(firstSupportedAction)` with the edit-form defaults applied in `b1`. */
    fun initialForm(existing: ScheduledTask?): ScheduledTaskForm {
        val action = existing?.actionEnum ?: supportedActions.first()
        val isEditing = existing != null
        val text = if (isEditing && supportsText(action)) existing?.payload.orEmpty() else ""
        val presetIndex = if (isEditing && supportsPreset(action)) {
            choicesForPreset(action).indexOf(existing?.payload).coerceAtLeast(0)
        } else {
            0
        }
        val every = existing?.everyMinutes ?: 0
        val repeatPosition = when {
            existing == null -> ScheduledTask.EVERY_MINUTE_OPTIONS.indexOf(30).coerceAtLeast(0)
            every > 0 -> ScheduledTask.EVERY_MINUTE_OPTIONS.indexOf(every).coerceAtLeast(0)
            else -> dailyRepeatIndex
        }
        val dailyAtMinutes = if (existing != null && every <= 0) {
            (existing.dailyAtMinutes ?: DEFAULT_DAILY_MINUTES).coerceIn(0, 1439)
        } else {
            DEFAULT_DAILY_MINUTES
        }
        return ScheduledTaskForm(
            action = action,
            text = text,
            presetIndex = presetIndex,
            repeatPosition = repeatPosition,
            dailyAtMinutes = dailyAtMinutes,
            // `z3.a(first)` calls c(action == ANNOUNCE) before the user touches a switch.
            onlyWithPlayers = existing?.onlyWithPlayers ?: (action == ScheduledAction.ANNOUNCE),
            enabled = existing?.enabled ?: true,
            warn = if (isEditing && warnable(action)) existing?.warn ?: true else true,
            warnMessage = if (isEditing && warnable(action)) existing?.warnMessage.orEmpty() else "",
            isEditing = isEditing,
        )
    }

    fun title(actionLabel: String, payloadLabel: String?): String =
        if (!payloadLabel.isNullOrBlank()) "$actionLabel: $payloadLabel" else actionLabel

    fun subtitle(
        scheduleLabel: String,
        onlyWithPlayers: Boolean,
        enabled: Boolean,
        onlyPlayersLabel: String,
        pausedLabel: String,
    ): String = buildList {
        add(scheduleLabel)
        if (onlyWithPlayers) add(onlyPlayersLabel)
        if (!enabled) add(pausedLabel)
    }.joinToString(" · ")

    /**
     * Recovered `ScheduledTask.scheduleLabel`: known every-minute options use the
     * matching localized array entry, unknown positive values fall back to minutes,
     * and everyMinutes <= 0 uses the daily-at label.
     */
    fun scheduleLabel(
        everyMinutes: Int?,
        dailyAtMinutes: Int?,
        everyOptionLabels: List<String>,
        everyLabelFormat: String,
        minutesFormat: String,
        dailyLabelFormat: String,
        dailyTimeText: String,
    ): String {
        val every = everyMinutes ?: 0
        if (every > 0) {
            val index = ScheduledTask.EVERY_MINUTE_OPTIONS.indexOf(every)
            val option = if (index in everyOptionLabels.indices) {
                everyOptionLabels[index]
            } else {
                String.format(Locale.getDefault(), minutesFormat, every)
            }
            return String.format(Locale.getDefault(), everyLabelFormat, option)
        }
        return String.format(Locale.getDefault(), dailyLabelFormat, dailyTimeText)
    }

    /** Recovered `z3.a()` hint: replaces the `%1$d` placeholder with `{seconds}`. */
    fun restartWarningHint(raw: String): String =
        raw.replace("%1\$d", ScheduledTask.SECONDS_TOKEN)

    fun resolvePayload(action: ScheduledAction, text: String, presetIndex: Int): String? = when (action) {
        ScheduledAction.ANNOUNCE, ScheduledAction.COMMAND -> text.trim()
        ScheduledAction.SET_TIME -> ScheduledTask.TIME_PRESETS.getOrNull(presetIndex)
        ScheduledAction.SET_WEATHER -> ScheduledTask.WEATHER_PRESETS.getOrNull(presetIndex)
        else -> null
    }

    /** Recovered `R2` save branch validation without capability filtering. */
    fun isValid(task: ScheduledTask): Boolean {
        val action = task.actionEnum ?: return false
        if (supportsText(action) && task.payload.isNullOrBlank()) return false
        if (action == ScheduledAction.SET_TIME && task.payload !in ScheduledTask.TIME_PRESETS) return false
        if (action == ScheduledAction.SET_WEATHER && task.payload !in ScheduledTask.WEATHER_PRESETS) return false
        val every = task.everyMinutes ?: 0
        val daily = task.dailyAtMinutes ?: -1
        return every > 0 || daily in 0..1439
    }

    /**
     * Recovered save handler `R2` case 4. Returns null when the resulting task is
     * invalid, matching Anvil's no-op after the blank-text Toast path.
     */
    fun buildTask(
        existing: ScheduledTask?,
        action: ScheduledAction,
        text: String,
        presetIndex: Int,
        repeatPosition: Int,
        dailyAtMinutes: Int,
        onlyWithPlayers: Boolean,
        enabledSwitch: Boolean,
        warnSwitch: Boolean,
        warnMessage: String,
    ): ScheduledTask? {
        val dailyMode = repeatPosition == dailyRepeatIndex
        val everyMinutes = if (dailyMode) {
            null
        } else {
            ScheduledTask.EVERY_MINUTE_OPTIONS.getOrElse(repeatPosition) { FALLBACK_EVERY_MINUTES }
        }
        val task = ScheduledTask(
            id = existing?.id ?: UUID.randomUUID().toString(),
            action = action.name,
            payload = resolvePayload(action, text, presetIndex),
            everyMinutes = everyMinutes,
            dailyAtMinutes = if (dailyMode) dailyAtMinutes else null,
            onlyWithPlayers = onlyWithPlayers,
            enabled = if (existing == null) true else enabledSwitch,
            warn = if (warnable(action)) warnSwitch else true,
            warnMessage = if (warnable(action)) {
                warnMessage.takeIf { it.isNotEmpty() }
            } else {
                null
            },
        )
        return task.takeIf(::isValid)
    }

    fun saveInto(tasks: List<ScheduledTask>, saved: ScheduledTask): List<ScheduledTask> {
        val index = tasks.indexOfFirst { it.id == saved.id }
        return if (index >= 0) {
            tasks.toMutableList().also { it[index] = saved }
        } else {
            tasks + saved
        }
    }

    fun remove(tasks: List<ScheduledTask>, taskId: String): List<ScheduledTask> =
        tasks.filterNot { it.id == taskId }
}
