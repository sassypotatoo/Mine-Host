package com.example.ui.screens.servers

import com.example.R
import com.example.data.ScheduledAction
import com.example.data.ScheduledTask
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledTasksPresentationTest {

    @Test
    fun supportedActionsFollowRecoveredEnumOrder() {
        assertEquals(
            listOf(
                ScheduledAction.ANNOUNCE,
                ScheduledAction.SAVE,
                ScheduledAction.RESTART,
                ScheduledAction.SET_TIME,
                ScheduledAction.SET_WEATHER,
                ScheduledAction.CLEAR_ITEMS,
                ScheduledAction.COMMAND,
                ScheduledAction.BACKUP,
            ),
            ScheduledTasksPresentation.supportedActions,
        )
        assertEquals(ScheduledTask.EVERY_MINUTE_OPTIONS.size, ScheduledTasksPresentation.dailyRepeatIndex)
        assertEquals(7, ScheduledTasksPresentation.dailyRepeatIndex)
    }

    @Test
    fun actionSpecsMapLabelsDescriptionsAndIcons() {
        val expected = mapOf(
            ScheduledAction.ANNOUNCE to Triple(R.string.scheduled_action_announce, R.string.scheduled_action_announce_desc, R.drawable.anvil_ic_chat),
            ScheduledAction.SAVE to Triple(R.string.scheduled_action_save, R.string.scheduled_action_save_desc, R.drawable.anvil_ic_floppy_disk),
            ScheduledAction.RESTART to Triple(R.string.scheduled_action_restart, R.string.scheduled_action_restart_desc, R.drawable.anvil_ic_refresh),
            ScheduledAction.SET_TIME to Triple(R.string.scheduled_action_set_time, R.string.scheduled_action_set_time_desc, R.drawable.anvil_ic_clock),
            ScheduledAction.SET_WEATHER to Triple(R.string.scheduled_action_set_weather, R.string.scheduled_action_set_weather_desc, R.drawable.anvil_ic_globe),
            ScheduledAction.CLEAR_ITEMS to Triple(R.string.scheduled_action_clear_items, R.string.scheduled_action_clear_items_desc, R.drawable.anvil_ic_trash),
            ScheduledAction.COMMAND to Triple(R.string.scheduled_action_command, R.string.scheduled_action_command_desc, R.drawable.anvil_ic_terminal),
            ScheduledAction.BACKUP to Triple(R.string.scheduled_action_backup, R.string.scheduled_action_backup_desc, R.drawable.anvil_ic_cloud_upload),
        )
        for ((action, values) in expected) {
            val spec = ScheduledTasksPresentation.actionSpec(action)
            assertEquals(action, spec.action)
            assertEquals(values.first, spec.labelRes)
            assertEquals(values.second, spec.descriptionRes)
            assertEquals(values.third, spec.iconRes)
            assertEquals(values.first, ScheduledTasksPresentation.actionLabelRes(action))
            assertEquals(values.second, ScheduledTasksPresentation.actionDescriptionRes(action))
        }
        assertEquals(R.drawable.anvil_ic_clock, ScheduledTasksPresentation.iconRes(null))
    }

    @Test
    fun backupLabelsUseHonestLocalBackupWording() {
        val spec = ScheduledTasksPresentation.actionSpec(ScheduledAction.BACKUP)
        assertEquals(R.string.scheduled_action_backup, spec.labelRes)
        assertEquals(R.string.scheduled_action_backup_desc, spec.descriptionRes)
    }

    @Test
    fun actionCapabilitiesMatchRecoveredFlags() {
        val text = ScheduledAction.entries.filter { ScheduledTasksPresentation.supportsText(it) }
        val preset = ScheduledAction.entries.filter { ScheduledTasksPresentation.supportsPreset(it) }
        val warnable = ScheduledAction.entries.filter { ScheduledTasksPresentation.warnable(it) }
        assertEquals(listOf(ScheduledAction.ANNOUNCE, ScheduledAction.COMMAND), text)
        assertEquals(listOf(ScheduledAction.SET_TIME, ScheduledAction.SET_WEATHER), preset)
        assertEquals(listOf(ScheduledAction.RESTART, ScheduledAction.CLEAR_ITEMS), warnable)
        assertEquals(ScheduledTask.TIME_PRESETS, ScheduledTasksPresentation.choicesForPreset(ScheduledAction.SET_TIME))
        assertEquals(ScheduledTask.WEATHER_PRESETS, ScheduledTasksPresentation.choicesForPreset(ScheduledAction.SET_WEATHER))
        assertTrue(ScheduledTasksPresentation.choicesForPreset(ScheduledAction.SAVE).isEmpty())
    }

    @Test
    fun presetLabelsCoverRecoveredValuesAndFallback() {
        assertEquals(R.string.scheduled_time_day, ScheduledTasksPresentation.timePresetLabelRes("day"))
        assertEquals(R.string.scheduled_time_noon, ScheduledTasksPresentation.timePresetLabelRes("noon"))
        assertEquals(R.string.scheduled_time_night, ScheduledTasksPresentation.timePresetLabelRes("night"))
        assertEquals(R.string.scheduled_time_midnight, ScheduledTasksPresentation.timePresetLabelRes("midnight"))
        assertEquals(R.string.scheduled_time_day, ScheduledTasksPresentation.timePresetLabelRes("unknown"))
        assertEquals(R.string.scheduled_weather_clear, ScheduledTasksPresentation.weatherPresetLabelRes("clear"))
        assertEquals(R.string.scheduled_weather_rain, ScheduledTasksPresentation.weatherPresetLabelRes("rain"))
        assertEquals(R.string.scheduled_weather_thunder, ScheduledTasksPresentation.weatherPresetLabelRes("thunder"))
        assertEquals(R.string.scheduled_weather_clear, ScheduledTasksPresentation.weatherPresetLabelRes(null))
        assertEquals(R.string.scheduled_sheet_label_time_preset, ScheduledTasksPresentation.presetTitleRes(ScheduledAction.SET_TIME))
        assertEquals(R.string.scheduled_sheet_label_weather_preset, ScheduledTasksPresentation.presetTitleRes(ScheduledAction.SET_WEATHER))
    }

    @Test
    fun newFormDefaultsMatchRecoveredSheetInitialisation() {
        val form = ScheduledTasksPresentation.initialForm(null)
        assertEquals(ScheduledAction.ANNOUNCE, form.action)
        assertEquals("", form.text)
        assertEquals(0, form.presetIndex)
        assertEquals(1, form.repeatPosition)
        assertEquals(ScheduledTasksPresentation.DEFAULT_DAILY_MINUTES, form.dailyAtMinutes)
        assertTrue(form.onlyWithPlayers)
        assertTrue(form.enabled)
        assertTrue(form.warn)
        assertEquals("", form.warnMessage)
        assertFalse(form.isEditing)
    }

    @Test
    fun existingFormRestoresFieldsAndClampsDailyTime() {
        val existing = ScheduledTask(
            id = "task-1",
            action = "SET_WEATHER",
            payload = "thunder",
            everyMinutes = null,
            dailyAtMinutes = 365,
            onlyWithPlayers = false,
            enabled = false,
            warn = true,
            warnMessage = null,
        )
        val form = ScheduledTasksPresentation.initialForm(existing)
        assertEquals(ScheduledAction.SET_WEATHER, form.action)
        assertEquals("", form.text)
        assertEquals(2, form.presetIndex)
        assertEquals(ScheduledTasksPresentation.dailyRepeatIndex, form.repeatPosition)
        assertEquals(365, form.dailyAtMinutes)
        assertFalse(form.onlyWithPlayers)
        assertFalse(form.enabled)
        assertTrue(form.isEditing)

        val clamped = ScheduledTasksPresentation.initialForm(
            existing.copy(dailyAtMinutes = 9999),
        )
        assertEquals(1439, clamped.dailyAtMinutes)
        val low = ScheduledTasksPresentation.initialForm(
            existing.copy(dailyAtMinutes = -10),
        )
        assertEquals(0, low.dailyAtMinutes)
        val missingDaily = ScheduledTasksPresentation.initialForm(
            existing.copy(dailyAtMinutes = null),
        )
        assertEquals(ScheduledTasksPresentation.DEFAULT_DAILY_MINUTES, missingDaily.dailyAtMinutes)
    }

    @Test
    fun existingFormUsesKnownRepeatOptionOrFallsBackToFirst() {
        val base = ScheduledTask(id = "id", action = "SAVE", everyMinutes = 120)
        val form = ScheduledTasksPresentation.initialForm(base)
        assertEquals(3, form.repeatPosition)
        assertEquals(ScheduledTasksPresentation.DEFAULT_DAILY_MINUTES, form.dailyAtMinutes)

        val unknown = ScheduledTasksPresentation.initialForm(base.copy(everyMinutes = 45))
        assertEquals(0, unknown.repeatPosition)

        val daily = ScheduledTasksPresentation.initialForm(
            ScheduledTask(id = "id", action = "SAVE", everyMinutes = 0, dailyAtMinutes = 10),
        )
        assertEquals(ScheduledTasksPresentation.dailyRepeatIndex, daily.repeatPosition)
        assertEquals(10, daily.dailyAtMinutes)
    }

    @Test
    fun existingWarnableFormRestoresWarnAndUntrimmedMessage() {
        val existing = ScheduledTask(
            id = "restart-1",
            action = "RESTART",
            everyMinutes = 60,
            onlyWithPlayers = true,
            enabled = true,
            warn = false,
            warnMessage = "  Restarting!  ",
        )
        val form = ScheduledTasksPresentation.initialForm(existing)
        assertFalse(form.warn)
        assertEquals("  Restarting!  ", form.warnMessage)
        assertEquals("", form.text)
        assertEquals(2, form.repeatPosition)

        val nonWarnable = ScheduledTasksPresentation.initialForm(
            ScheduledTask(id = "save-1", action = "SAVE", everyMinutes = 60, warnMessage = "kept?"),
        )
        assertTrue(nonWarnable.warn)
        assertEquals("", nonWarnable.warnMessage)
    }

    @Test
    fun existingTextAndCommandPayloadsAreRestored() {
        val announce = ScheduledTasksPresentation.initialForm(
            ScheduledTask(id = "a", action = "ANNOUNCE", payload = "Hello world", everyMinutes = 15),
        )
        assertEquals(ScheduledAction.ANNOUNCE, announce.action)
        assertEquals("Hello world", announce.text)
        assertEquals(0, announce.repeatPosition)

        val command = ScheduledTasksPresentation.initialForm(
            ScheduledTask(id = "c", action = "COMMAND", payload = "say hi", everyMinutes = 30),
        )
        assertEquals(ScheduledAction.COMMAND, command.action)
        assertEquals("say hi", command.text)
        assertFalse(command.onlyWithPlayers)
    }

    @Test
    fun resolvePayloadTrimsTextAndSelectsPresets() {
        assertEquals("hello", ScheduledTasksPresentation.resolvePayload(ScheduledAction.ANNOUNCE, "  hello  ", 0))
        assertEquals("say hi", ScheduledTasksPresentation.resolvePayload(ScheduledAction.COMMAND, " say hi ", 3))
        assertEquals("day", ScheduledTasksPresentation.resolvePayload(ScheduledAction.SET_TIME, "ignored", 0))
        assertEquals("midnight", ScheduledTasksPresentation.resolvePayload(ScheduledAction.SET_TIME, "ignored", 3))
        assertNull(ScheduledTasksPresentation.resolvePayload(ScheduledAction.SET_TIME, "ignored", 4))
        assertEquals("clear", ScheduledTasksPresentation.resolvePayload(ScheduledAction.SET_WEATHER, "ignored", 0))
        assertEquals("thunder", ScheduledTasksPresentation.resolvePayload(ScheduledAction.SET_WEATHER, "ignored", 2))
        assertNull(ScheduledTasksPresentation.resolvePayload(ScheduledAction.SET_WEATHER, "ignored", 3))
        assertNull(ScheduledTasksPresentation.resolvePayload(ScheduledAction.SAVE, "ignored", 0))
        assertNull(ScheduledTasksPresentation.resolvePayload(ScheduledAction.BACKUP, "ignored", 0))
    }

    @Test
    fun buildTaskCreatesRecoveredNewAnnouncementTask() {
        val task = ScheduledTasksPresentation.buildTask(
            existing = null,
            action = ScheduledAction.ANNOUNCE,
            text = "  Server event at noon  ",
            presetIndex = 0,
            repeatPosition = 1,
            dailyAtMinutes = 999,
            onlyWithPlayers = true,
            enabledSwitch = false,
            warnSwitch = false,
            warnMessage = "ignored",
        )
        requireNotNull(task)
        assertTrue(task.id.isNotBlank())
        assertEquals("ANNOUNCE", task.action)
        assertEquals("Server event at noon", task.payload)
        assertEquals(30, task.everyMinutes)
        assertNull(task.dailyAtMinutes)
        assertTrue(task.onlyWithPlayers)
        assertTrue(task.enabled)
        assertTrue(task.warn)
        assertNull(task.warnMessage)
    }

    @Test
    fun newTaskIdsAreDistinct() {
        val first = ScheduledTasksPresentation.buildTask(
            null, ScheduledAction.SAVE, "", 0, 1, 240, false, true, true, "",
        )
        val second = ScheduledTasksPresentation.buildTask(
            null, ScheduledAction.SAVE, "", 0, 1, 240, false, true, true, "",
        )
        requireNotNull(first)
        requireNotNull(second)
        assertNotEquals(first.id, second.id)
    }

    @Test
    fun buildTaskDailyModePersistsExistingIdAndSwitchState() {
        val existing = ScheduledTask(
            id = "restart-id",
            action = "SAVE",
            everyMinutes = 30,
            enabled = true,
        )
        val task = ScheduledTasksPresentation.buildTask(
            existing = existing,
            action = ScheduledAction.RESTART,
            text = "",
            presetIndex = 0,
            repeatPosition = ScheduledTasksPresentation.dailyRepeatIndex,
            dailyAtMinutes = 240,
            onlyWithPlayers = false,
            enabledSwitch = false,
            warnSwitch = true,
            warnMessage = "",
        )
        requireNotNull(task)
        assertEquals("restart-id", task.id)
        assertEquals("RESTART", task.action)
        assertNull(task.payload)
        assertNull(task.everyMinutes)
        assertEquals(240, task.dailyAtMinutes)
        assertFalse(task.onlyWithPlayers)
        assertFalse(task.enabled)
        assertTrue(task.warn)
        assertNull(task.warnMessage)
    }

    @Test
    fun buildTaskIntervalModeStoresEveryMinutesAndNullDailyTime() {
        val task = ScheduledTasksPresentation.buildTask(
            null, ScheduledAction.SET_TIME, "", 2, 4, 123, false, true, true, "",
        )
        requireNotNull(task)
        assertEquals("SET_TIME", task.action)
        assertEquals("night", task.payload)
        assertEquals(240, task.everyMinutes)
        assertNull(task.dailyAtMinutes)
    }

    @Test
    fun warnMessageIsUntrimmedAndSavedRegardlessOfWarnSwitch() {
        val off = ScheduledTasksPresentation.buildTask(
            null, ScheduledAction.RESTART, "", 0, 1, 240, false, true, false, "  Restart soon  ",
        )
        requireNotNull(off)
        assertFalse(off.warn)
        assertEquals("  Restart soon  ", off.warnMessage)

        val spaces = ScheduledTasksPresentation.buildTask(
            null, ScheduledAction.CLEAR_ITEMS, "", 0, 1, 240, false, true, true, "   ",
        )
        requireNotNull(spaces)
        assertTrue(spaces.warn)
        assertEquals("   ", spaces.warnMessage)

        val empty = ScheduledTasksPresentation.buildTask(
            null, ScheduledAction.CLEAR_ITEMS, "", 0, 1, 240, false, true, true, "",
        )
        requireNotNull(empty)
        assertNull(empty.warnMessage)
    }

    @Test
    fun buildTaskRejectsBlankTextInvalidPresetAndInvalidDailyTime() {
        assertNull(
            ScheduledTasksPresentation.buildTask(
                null, ScheduledAction.ANNOUNCE, "   ", 0, 1, 240, true, true, true, "",
            ),
        )
        assertNull(
            ScheduledTasksPresentation.buildTask(
                null, ScheduledAction.COMMAND, "", 0, 1, 240, false, true, true, "",
            ),
        )
        assertNull(
            ScheduledTasksPresentation.buildTask(
                null, ScheduledAction.SET_TIME, "", 9, 1, 240, false, true, true, "",
            ),
        )
        assertNull(
            ScheduledTasksPresentation.buildTask(
                null, ScheduledAction.SET_WEATHER, "", -1, 1, 240, false, true, true, "",
            ),
        )
        assertNull(
            ScheduledTasksPresentation.buildTask(
                null, ScheduledAction.SAVE, "", 0, ScheduledTasksPresentation.dailyRepeatIndex, 1440, false, true, true, "",
            ),
        )
        assertNull(
            ScheduledTasksPresentation.buildTask(
                null, ScheduledAction.SAVE, "", 0, ScheduledTasksPresentation.dailyRepeatIndex, -1, false, true, true, "",
            ),
        )
    }

    @Test
    fun buildTaskFallsBackToThirtyMinutesForUnknownPosition() {
        val task = ScheduledTasksPresentation.buildTask(
            null, ScheduledAction.SAVE, "", 0, 99, 240, false, true, true, "",
        )
        requireNotNull(task)
        assertEquals(30, task.everyMinutes)
        assertNull(task.dailyAtMinutes)
    }

    @Test
    fun buildTaskReplacesExistingTaskInPlaceAndAppendsNewOnes() {
        val first = ScheduledTask(id = "one", action = "SAVE", everyMinutes = 30)
        val second = ScheduledTask(id = "two", action = "BACKUP", everyMinutes = 60)
        val replacement = second.copy(enabled = false)
        val updated = ScheduledTasksPresentation.saveInto(listOf(first, second), replacement)
        assertEquals(listOf(first, replacement), updated)
        assertEquals(2, updated.size)
        val appended = replacement.copy(id = "three")
        assertEquals(listOf(first, second, appended), ScheduledTasksPresentation.saveInto(listOf(first, second), appended))
    }

    @Test
    fun removeOnlyRemovesMatchingTask() {
        val one = ScheduledTask(id = "one", action = "SAVE", everyMinutes = 30)
        val two = ScheduledTask(id = "two", action = "BACKUP", everyMinutes = 60)
        assertEquals(listOf(two), ScheduledTasksPresentation.remove(listOf(one, two), "one"))
        assertEquals(listOf(one, two), ScheduledTasksPresentation.remove(listOf(one, two), "missing"))
    }

    @Test
    fun titleAndSubtitleMatchRecoveredRowFormatting() {
        assertEquals("Set time: Night", ScheduledTasksPresentation.title("Set time", "Night"))
        assertEquals("Save world", ScheduledTasksPresentation.title("Save world", null))
        assertEquals("Save world", ScheduledTasksPresentation.title("Save world", "  "))
        assertEquals("Every 30 min", ScheduledTasksPresentation.subtitle("Every 30 min", false, true, "players only", "paused"))
        assertEquals("Daily at 4:00 AM · players only", ScheduledTasksPresentation.subtitle("Daily at 4:00 AM", true, true, "players only", "paused"))
        assertEquals("Every 1 hour · players only · paused", ScheduledTasksPresentation.subtitle("Every 1 hour", true, false, "players only", "paused"))
        assertEquals("Every 2 hours · paused", ScheduledTasksPresentation.subtitle("Every 2 hours", false, false, "players only", "paused"))
    }

    @Test
    fun scheduleLabelUsesLocalizedArrayFallbackAndDailyFormat() {
        val options = listOf("15 min", "30 min", "1 hour", "2 hours", "4 hours", "6 hours", "12 hours")
        val locale = Locale.getDefault()
        assertEquals(
            String.format(locale, "Every %1\$s", "1 hour"),
            ScheduledTasksPresentation.scheduleLabel(
                60, null, options, "Every %1\$s", "%1\$d min", "Daily at %1\$s", "4:00 AM",
            ),
        )
        assertEquals(
            String.format(locale, "Every %1\$s", String.format(locale, "%1\$d min", 45)),
            ScheduledTasksPresentation.scheduleLabel(
                45, null, options, "Every %1\$s", "%1\$d min", "Daily at %1\$s", "4:00 AM",
            ),
        )
        assertEquals(
            String.format(locale, "Every %1\$s", String.format(locale, "%1\$d min", 60)),
            ScheduledTasksPresentation.scheduleLabel(
                60, null, emptyList(), "Every %1\$s", "%1\$d min", "Daily at %1\$s", "4:00 AM",
            ),
        )
        assertEquals(
            String.format(locale, "Daily at %1\$s", "4:00 AM"),
            ScheduledTasksPresentation.scheduleLabel(
                null, 240, options, "Every %1\$s", "%1\$d min", "Daily at %1\$s", "4:00 AM",
            ),
        )
        assertEquals(
            String.format(locale, "Daily at %1\$s", "4:00 AM"),
            ScheduledTasksPresentation.scheduleLabel(
                0, 240, options, "Every %1\$s", "%1\$d min", "Daily at %1\$s", "4:00 AM",
            ),
        )
    }

    @Test
    fun restartWarningHintReplacesAllSecondsPlaceholders() {
        assertEquals(
            "Server restarts in {seconds} seconds and again in {seconds} seconds!",
            ScheduledTasksPresentation.restartWarningHint("Server restarts in %1\$d seconds and again in %1\$d seconds!"),
        )
        assertEquals("No placeholder", ScheduledTasksPresentation.restartWarningHint("No placeholder"))
    }

    @Test
    fun isValidChecksActionPayloadAndSchedule() {
        assertFalse(ScheduledTasksPresentation.isValid(ScheduledTask(action = "UNKNOWN", everyMinutes = 30)))
        assertTrue(ScheduledTasksPresentation.isValid(ScheduledTask(action = "ANNOUNCE", payload = "hi", everyMinutes = 15)))
        assertFalse(ScheduledTasksPresentation.isValid(ScheduledTask(action = "ANNOUNCE", payload = " ", everyMinutes = 15)))
        assertFalse(ScheduledTasksPresentation.isValid(ScheduledTask(action = "COMMAND", payload = null, dailyAtMinutes = 240)))
        assertTrue(ScheduledTasksPresentation.isValid(ScheduledTask(action = "COMMAND", payload = "say hi", dailyAtMinutes = 0)))
        assertFalse(ScheduledTasksPresentation.isValid(ScheduledTask(action = "SET_TIME", payload = "dusk", everyMinutes = 15)))
        assertTrue(ScheduledTasksPresentation.isValid(ScheduledTask(action = "SET_TIME", payload = "midnight", everyMinutes = 15)))
        assertFalse(ScheduledTasksPresentation.isValid(ScheduledTask(action = "SET_WEATHER", payload = null, everyMinutes = 15)))
        assertTrue(ScheduledTasksPresentation.isValid(ScheduledTask(action = "SET_WEATHER", payload = "rain", everyMinutes = 15)))
        assertTrue(ScheduledTasksPresentation.isValid(ScheduledTask(action = "BACKUP", everyMinutes = 30)))
        assertFalse(ScheduledTasksPresentation.isValid(ScheduledTask(action = "BACKUP", everyMinutes = null, dailyAtMinutes = null)))
        assertFalse(ScheduledTasksPresentation.isValid(ScheduledTask(action = "SAVE", dailyAtMinutes = 1440)))
        assertTrue(ScheduledTasksPresentation.isValid(ScheduledTask(action = "SAVE", dailyAtMinutes = 1439)))
        assertFalse(ScheduledTasksPresentation.isValid(ScheduledTask(action = "SAVE", everyMinutes = 0, dailyAtMinutes = -1)))
    }
}
