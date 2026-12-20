package com.igprod.solaris.core.dsm

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskDraftTest {

    private fun template(weekDay: Any) = TaskDraft(
        JSONObject()
            .put("id", -1)
            .put("name", "")
            .put("owner", "admin")
            .put("enable", true)
            .put(
                "schedule",
                JSONObject().put("date_type", 0).put("week_day", weekDay).put("repeat_date", 1001).put("hour", 0).put("minute", 0)
                    .put("repeat_min_store_config", JSONArray(listOf(1, 5, 10))),
            )
            .put("extra", JSONObject().put("notify_enable", false).put("script", "")),
    )

    @Test
    fun weeklyTaskKeepsDsmFieldsAndDayFormat() {
        val draft = template("0,1,2,3,4,5,6").edited(
            name = "Nightly sync",
            enabled = true,
            script = "rsync -a /volume1/a /volume1/b",
            repeat = TaskRepeat.Weekly,
            days = setOf(5, 1),
            date = "",
            hour = 2,
            minute = 30,
            everyMinutes = 0,
            everyHours = 0,
            untilHour = 23,
        )
        val params = draft.params()
        assertTrue(draft.isNew)
        assertEquals("script", params["type"])
        assertFalse(params.containsKey("id"))
        val schedule = params["schedule"] as JSONObject
        assertEquals("1,5", schedule.getString("week_day"))
        assertEquals(1002, schedule.getInt("repeat_date"))
        assertEquals(2, schedule.getInt("last_work_hour"))
        assertEquals(3, schedule.getJSONArray("repeat_min_store_config").length())
        assertEquals("rsync -a /volume1/a /volume1/b", (params["extra"] as JSONObject).getString("script"))
        assertEquals(TaskRepeat.Weekly, draft.repeat)
        assertEquals(setOf(1, 5), draft.days)
    }

    @Test
    fun repeatsAndListDaysStayInDsmForm() {
        val draft = template(JSONArray(listOf(0, 6))).edited(
            name = "Every 15 minutes",
            enabled = false,
            script = "date",
            repeat = TaskRepeat.Daily,
            days = emptySet(),
            date = "",
            hour = 8,
            minute = 0,
            everyMinutes = 15,
            everyHours = 0,
            untilHour = 20,
        )
        val schedule = draft.params()["schedule"] as JSONObject
        assertEquals(7, schedule.getJSONArray("week_day").length())
        assertEquals(15, schedule.getInt("repeat_min"))
        assertEquals(20, schedule.getInt("last_work_hour"))
        assertEquals(setOf(0, 1, 2, 3, 4, 5, 6), weekDaysOf(" 0, 1,2,3,4,5,6"))
    }
}
