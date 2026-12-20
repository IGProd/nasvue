package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.PowerTask
import com.igprod.solaris.core.model.clashes
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerScheduleTest {

    @Test
    fun loadGivesStartsThenShutDowns() {
        val data = JSONObject(
            """{"poweron_tasks":[{"enabled":true,"weekdays":"1,2,3,4,5","hour":7,"min":30}],
               "poweroff_tasks":[{"enabled":false,"weekdays":"0,6","hour":23,"min":5},{"enabled":true,"weekdays":"9,x","hour":1,"min":0}]}""",
        )
        assertEquals(
            listOf(
                PowerTask(start = true, enabled = true, days = setOf(1, 2, 3, 4, 5), hour = 7, minute = 30),
                PowerTask(start = false, enabled = false, days = setOf(0, 6), hour = 23, minute = 5),
                PowerTask(start = false, enabled = true, days = emptySet(), hour = 1, minute = 0),
            ),
            powerTasksOf(data),
        )
        assertTrue(powerTasksOf(JSONObject("{}")).isEmpty())
    }

    @Test
    fun saveWritesDsmsShape() {
        val json = JSONArray(powerTasksJson(listOf(PowerTask(start = false, enabled = true, days = setOf(6, 0), hour = 22, minute = 45))))
        val task = json.getJSONObject(0)
        assertEquals(true, task.getBoolean("enabled"))
        assertEquals("0,6", task.getString("weekdays"))
        assertEquals(22, task.getInt("hour"))
        assertEquals(45, task.getInt("min"))
    }

    @Test
    fun sameTimeOnASameDayClashes() {
        val tasks = listOf(
            PowerTask(start = true, enabled = true, days = setOf(1, 2), hour = 7, minute = 0),
            PowerTask(start = false, enabled = true, days = setOf(0), hour = 23, minute = 0),
        )
        assertTrue(tasks.clashes(PowerTask(start = false, enabled = true, days = setOf(2, 3), hour = 7, minute = 0), except = null))
        assertFalse(tasks.clashes(PowerTask(start = true, enabled = true, days = setOf(3), hour = 7, minute = 0), except = null))
        // The task being changed does not clash with itself.
        assertFalse(tasks.clashes(tasks[0].copy(minute = 0), except = 0))
    }
}
