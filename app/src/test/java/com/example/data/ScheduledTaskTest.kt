package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Behavior tests for the Anvil-ported [ScheduledTask] model and its
 * persistence semantics. Robolectric provides the real org.json runtime.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ScheduledTaskTest {

    @Test
    fun `constructor defaults match the Anvil synthetic constructor`() {
        val task = ScheduledTask(action = "RESTART")
        assertTrue(task.id.isNotBlank())
        assertNull(task.payload)
        assertNull(task.everyMinutes)
        assertNull(task.dailyAtMinutes)
        assertEquals(false, task.onlyWithPlayers)
        assertEquals(true, task.enabled)
        assertEquals(true, task.warn)
        assertNull(task.warnMessage)
    }

    @Test
    fun `actionEnum matches exact enum names only`() {
        for (action in ScheduledAction.entries) {
            assertEquals(action, ScheduledTask(action = action.name).actionEnum)
        }
        assertNull(ScheduledTask(action = "restart").actionEnum)
        assertNull(ScheduledTask(action = "Restart").actionEnum)
        assertNull(ScheduledTask(action = "BOGUS").actionEnum)
        assertNull(ScheduledTask(action = "").actionEnum)
    }

    @Test
    fun `constants match the Anvil static initializer`() {
        assertEquals("{seconds}", ScheduledTask.SECONDS_TOKEN)
        assertEquals(listOf("day", "noon", "night", "midnight"), ScheduledTask.TIME_PRESETS)
        assertEquals(listOf("clear", "rain", "thunder"), ScheduledTask.WEATHER_PRESETS)
        assertTrue(ScheduledTask.EVERY_MINUTE_OPTIONS.contentEquals(intArrayOf(15, 30, 60, 120, 240, 360, 720)))
    }

    @Test
    fun `fromJson tolerates null blank and malformed input`() {
        assertEquals(emptyList<ScheduledTask>(), ScheduledTask.fromJson(null))
        assertEquals(emptyList<ScheduledTask>(), ScheduledTask.fromJson(""))
        assertEquals(emptyList<ScheduledTask>(), ScheduledTask.fromJson("not json"))
        assertEquals(emptyList<ScheduledTask>(), ScheduledTask.fromJson("{}"))
    }

    @Test
    fun `fromJson drops tasks with unknown actions but keeps known ones`() {
        val json = """[
            {"id":"a","action":"RESTART"},
            {"id":"b","action":"DESTROY_EVERYTHING"},
            {"id":"c","action":"save"},
            {"id":"d","action":"ANNOUNCE","payload":"hello"}
        ]""".trimIndent()
        val tasks = ScheduledTask.fromJson(json)
        assertEquals(listOf("a", "d"), tasks.map { it.id })
        assertEquals("hello", tasks[1].payload)
    }

    @Test
    fun `fromJson generates a random id when missing`() {
        val tasks = ScheduledTask.fromJson("""[{"action":"SAVE"},{"action":"SAVE"}]""")
        assertEquals(2, tasks.size)
        assertTrue(tasks[0].id.isNotBlank())
        assertTrue(tasks[1].id.isNotBlank())
        assertTrue(tasks[0].id != tasks[1].id)
    }

    @Test
    fun `fromJson json null values keep constructor defaults`() {
        val json = """[{"action":"RESTART","enabled":null,"warn":null,"payload":null,"everyMinutes":null}]"""
        val task = ScheduledTask.fromJson(json).single()
        assertEquals(true, task.enabled)
        assertEquals(true, task.warn)
        assertNull(task.payload)
        assertNull(task.everyMinutes)
    }

    @Test
    fun `fromJson reads all fields`() {
        val json = """[{
            "id":"task-1","action":"ANNOUNCE","payload":"Server restarting",
            "everyMinutes":30,"dailyAtMinutes":720,"onlyWithPlayers":true,
            "enabled":false,"warn":false,"warnMessage":"brb {seconds}"
        }]""".trimIndent()
        val task = ScheduledTask.fromJson(json).single()
        assertEquals(
            ScheduledTask(
                id = "task-1", action = "ANNOUNCE", payload = "Server restarting",
                everyMinutes = 30, dailyAtMinutes = 720, onlyWithPlayers = true,
                enabled = false, warn = false, warnMessage = "brb {seconds}",
            ),
            task,
        )
    }

    @Test
    fun `toJson returns null for empty list`() {
        assertNull(ScheduledTask.toJson(emptyList()))
    }

    @Test
    fun `toJson writes all nine keys including explicit nulls`() {
        val json = ScheduledTask.toJson(listOf(ScheduledTask(id = "x", action = "SAVE")))
        assertNotNull(json)
        val obj = JSONArray(json).getJSONObject(0)
        for (key in listOf("id", "action", "payload", "everyMinutes", "dailyAtMinutes", "onlyWithPlayers", "enabled", "warn", "warnMessage")) {
            assertTrue("missing key $key", obj.has(key))
        }
        assertEquals(JSONObject.NULL, obj.get("payload"))
        assertEquals(JSONObject.NULL, obj.get("everyMinutes"))
        assertEquals(JSONObject.NULL, obj.get("dailyAtMinutes"))
        assertEquals(JSONObject.NULL, obj.get("warnMessage"))
    }

    @Test
    fun `json round trip preserves all fields`() {
        val tasks = listOf(
            ScheduledTask(
                id = "task-1", action = "RESTART", everyMinutes = 60,
                warnMessage = "Restarting in {seconds}s",
            ),
            ScheduledTask(
                id = "task-2", action = "SET_TIME", payload = "night",
                dailyAtMinutes = 0, onlyWithPlayers = true, enabled = false, warn = false,
            ),
        )
        assertEquals(tasks, ScheduledTask.fromJson(ScheduledTask.toJson(tasks)))
    }
}
