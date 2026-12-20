package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.PowerTask
import org.json.JSONArray
import org.json.JSONObject

/*
 * Control Panel > Hardware & Power > Power Schedule (SYNO.Core.Hardware.PowerSchedule), as DSM's page
 * calls it: "load" gives the start times and the shut-down times apart, "save" takes the whole schedule
 * back. Each time is {enabled, weekdays: "0,1,2", hour, min}.
 */

private const val POWER_SCHEDULE = "SYNO.Core.Hardware.PowerSchedule"

/** DSM's page holds at most this many times. */
const val MAX_POWER_TASKS = 200

/** The NAS's start times, then its shut-down times, in DSM's order. */
suspend fun DsmClient.powerSchedule(): List<PowerTask> = powerTasksOf(call(POWER_SCHEDULE, "load", 1))

/** Saves the whole schedule, as DSM's page does when its list changed. */
suspend fun DsmClient.savePowerSchedule(tasks: List<PowerTask>) {
    call(
        POWER_SCHEDULE,
        "save",
        1,
        mapOf(
            "poweron_tasks" to RawParam(powerTasksJson(tasks.filter { it.start })),
            "poweroff_tasks" to RawParam(powerTasksJson(tasks.filterNot { it.start })),
        ),
    )
}

internal fun powerTasksOf(data: JSONObject): List<PowerTask> =
    tasksOf(data.optJSONArray("poweron_tasks"), start = true) + tasksOf(data.optJSONArray("poweroff_tasks"), start = false)

private fun tasksOf(array: JSONArray?, start: Boolean): List<PowerTask> = buildList {
    if (array == null) return@buildList
    for (i in 0 until array.length()) {
        val task = array.optJSONObject(i) ?: continue
        add(
            PowerTask(
                start = start,
                enabled = task.optBoolean("enabled", true),
                days = task.optString("weekdays").split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..6 }.toSet(),
                hour = task.optInt("hour").coerceIn(0, 23),
                minute = task.optInt("min").coerceIn(0, 59),
            ),
        )
    }
}

internal fun powerTasksJson(tasks: List<PowerTask>): String = JSONArray().apply {
    tasks.forEach { task ->
        put(
            JSONObject()
                .put("enabled", task.enabled)
                .put("weekdays", task.days.sorted().joinToString(","))
                .put("hour", task.hour)
                .put("min", task.minute),
        )
    }
}.toString()
