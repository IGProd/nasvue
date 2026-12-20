package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.ScheduledTask
import com.igprod.solaris.core.model.TaskEnd
import com.igprod.solaris.core.model.TaskRun
import org.json.JSONArray
import org.json.JSONObject

/*
 * Task Scheduler of Control Panel, with the calls of DSM's own page: the tasks, run now, turn on or
 * off, delete, and the runs of a task with what it wrote. Tasks started by an event (boot-up,
 * shutdown) live in DSM's event scheduler, which knows them by name.
 */

private const val TASKS = "SYNO.Core.TaskScheduler"
private const val EVENTS = "SYNO.Core.EventScheduler"

/** More tasks than a NAS has: DSM's page reads them a page at a time. */
private const val TASK_LIMIT = 1000

/** The newest version of [api] the app knows, when the NAS offers it. */
private suspend fun DsmClient.version(api: String, known: Int): Int =
    newest(api)?.coerceAtMost(known) ?: throw DsmError.Unsupported(api)

suspend fun DsmClient.scheduledTasks(): List<ScheduledTask> =
    tasksOf(call(TASKS, "list", version(TASKS, 3), mapOf("offset" to 0, "limit" to TASK_LIMIT)).optJSONArray("tasks"))

/** Runs [task] now, whatever its schedule. */
suspend fun DsmClient.runTask(task: ScheduledTask) {
    if (task.event) {
        call(EVENTS, "run", 1, mapOf("task_name" to task.name))
    } else {
        call(TASKS, "run", version(TASKS, 2), mapOf("tasks" to listOf(task.reference())))
    }
}

/** Turns [task] on or off: off, it keeps its settings but no longer runs. */
suspend fun DsmClient.enableTask(task: ScheduledTask, enable: Boolean) {
    if (task.event) {
        call(EVENTS, "set_enable", 1, mapOf("task_name" to task.name, "enable" to enable))
    } else {
        call(TASKS, "set_enable", version(TASKS, 2), mapOf("status" to listOf(task.reference() + ("enable" to enable))))
    }
}

suspend fun DsmClient.deleteTask(task: ScheduledTask) {
    if (task.event) {
        call(EVENTS, "delete", 1, mapOf("task_name" to task.name))
    } else {
        call(TASKS, "delete", version(TASKS, 2), mapOf("tasks" to listOf(task.reference())))
    }
}

/** The runs DSM kept of the scheduled task [id], newest first. */
suspend fun DsmClient.taskRuns(id: Int): List<TaskRun> =
    runsOf(call(TASKS, "get_history_status_list", 1, mapOf("id" to id)).optJSONArray(LIST_DATA))

/** What the run of task [id] at [timestamp] wrote; empty when DSM does not keep the output of tasks. */
suspend fun DsmClient.taskOutput(id: Int, timestamp: String): String =
    call(TASKS, "get_history_log", 1, mapOf("id" to id, "timestamp" to timestamp)).optString("script_out")

private fun ScheduledTask.reference(): Map<String, Any> = mapOf("id" to id, "real_owner" to realOwner)

internal fun tasksOf(array: JSONArray?): List<ScheduledTask> = array.objects().mapNotNull { item ->
    val name = item.optString("name").ifEmpty { return@mapNotNull null }
    ScheduledTask(
        id = item.optInt("id", -1),
        name = name,
        type = item.optString("type"),
        action = item.optString("action"),
        owner = item.optString("owner"),
        realOwner = item.optString("real_owner").ifEmpty { item.optString("owner") },
        enabled = item.optBoolean("enable"),
        next = item.optString("next_trigger_time"),
        canRun = item.optBoolean("can_run", true),
        canEdit = item.optBoolean("can_edit", true),
        canDelete = item.optBoolean("can_delete", true),
    )
}

internal fun runsOf(array: JSONArray?): List<TaskRun> = array.objects().map { item ->
    TaskRun(
        start = item.optString("start_time"),
        stop = item.optString("stop_time"),
        end = when (item.optString("exit_type")) {
            "normal" -> TaskEnd.Normal
            "error" -> TaskEnd.Error
            "stop" -> TaskEnd.Stopped
            "by_signal" -> TaskEnd.Signal
            "running" -> TaskEnd.Running
            else -> TaskEnd.Unknown
        },
        code = if (item.isNull("exit_code")) null else item.optInt("exit_code"),
        timestamp = item.optString("timestamp"),
    )
}.sortedByDescending { it.timestamp.toLongOrNull() ?: 0L }

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

/** How often a script task runs: every day, on chosen week days, or from one date. */
enum class TaskRepeat { Daily, Weekly, Once }

/**
 * A script task as the editor shows it. [data] is the whole task DSM's own editor reads (`get` v4),
 * so a save sends back the fields the app does not show (e-mail notice, DSM's interval lists) as they came.
 */
class TaskDraft internal constructor(internal val data: JSONObject) {
    private val schedule: JSONObject get() = data.optJSONObject("schedule") ?: JSONObject()

    val isNew: Boolean get() = data.optInt("id", -1) < 0
    val name: String get() = data.optString("name")
    /** The account the task runs as. */
    val owner: String get() = data.optString("owner")
    val enabled: Boolean get() = data.optBoolean("enable", true)
    val script: String get() = data.optJSONObject("extra")?.optString("script").orEmpty()
    val repeat: TaskRepeat
        get() = when {
            schedule.optInt("date_type") == 1 -> TaskRepeat.Once
            schedule.optInt("repeat_date") == REPEAT_WEEKLY -> TaskRepeat.Weekly
            else -> TaskRepeat.Daily
        }
    /** Week days, 0 = Sunday to 6 = Saturday. */
    val days: Set<Int> get() = weekDaysOf(schedule.opt("week_day"))
    /** The first day of a [TaskRepeat.Once] task as DSM writes it (`2026/12/3`), or empty. */
    val date: String get() = schedule.optString("date")
    val hour: Int get() = schedule.optInt("hour")
    val minute: Int get() = schedule.optInt("minute")
    /** Runs again every so many minutes, or [everyHours] hours, until [untilHour]; 0 and 0 run once a day. */
    val everyMinutes: Int get() = schedule.optInt("repeat_min")
    val everyHours: Int get() = schedule.optInt("repeat_hour")
    val untilHour: Int get() = schedule.optInt("last_work_hour", hour)

    /** This task with what the owner set in the editor. */
    fun edited(
        name: String,
        enabled: Boolean,
        script: String,
        repeat: TaskRepeat,
        days: Set<Int>,
        date: String,
        hour: Int,
        minute: Int,
        everyMinutes: Int,
        everyHours: Int,
        untilHour: Int,
    ): TaskDraft {
        val copy = JSONObject(data.toString()).put("name", name).put("enable", enabled)
        val extra = copy.optJSONObject("extra") ?: JSONObject().also { copy.put("extra", it) }
        extra.put("script", script)
        val plan = copy.optJSONObject("schedule") ?: JSONObject().also { copy.put("schedule", it) }
        if (repeat == TaskRepeat.Once) {
            plan.put("date_type", 1).put("date", date).put("repeat_date", 0)
        } else {
            val chosen = if (repeat == TaskRepeat.Daily) (0..6).toSet() else days
            plan.put("date_type", 0)
                .put("week_day", weekDaysValue(plan.opt("week_day"), chosen))
                .put("repeat_date", if (repeat == TaskRepeat.Daily) REPEAT_DAILY else REPEAT_WEEKLY)
        }
        val repeats = everyMinutes > 0 || everyHours > 0
        plan.put("hour", hour).put("minute", minute)
            .put("repeat_min", if (everyHours > 0) 0 else everyMinutes)
            .put("repeat_hour", everyHours)
            .put("last_work_hour", if (repeats) untilHour else hour)
        return TaskDraft(copy)
    }

    /** What DSM's editor sends: the basic fields, the schedule and the script part. */
    internal fun params(): Map<String, Any?> = buildMap {
        put("name", name)
        put("owner", owner)
        put("enable", enabled)
        if (isNew) put("type", "script") else put("id", data.optInt("id"))
        put("schedule", schedule)
        put("extra", data.optJSONObject("extra") ?: JSONObject())
    }
}

private const val REPEAT_DAILY = 1001
private const val REPEAT_WEEKLY = 1002

/** DSM writes the week days as "0,1,2" or as a list; both read the same. */
internal fun weekDaysOf(value: Any?): Set<Int> = when (value) {
    is JSONArray -> (0 until value.length()).mapNotNull { value.optString(it).trim().toIntOrNull() }.toSet()
    is String -> value.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
    is Number -> setOf(value.toInt())
    else -> emptySet()
}.filterTo(mutableSetOf()) { it in 0..6 }

/** [days] in the form DSM gave before ([old]): a list stays a list, anything else becomes "0,1,2". */
private fun weekDaysValue(old: Any?, days: Set<Int>): Any =
    if (old is JSONArray) JSONArray(days.sorted()) else days.sorted().joinToString(",")

/** [task] as DSM's editor reads it, for [saveTask]. */
suspend fun DsmClient.taskDraft(task: ScheduledTask): TaskDraft =
    TaskDraft(call(TASKS, "get", 4, mapOf("id" to task.id, "real_owner" to task.realOwner)))

/** A new script task with DSM's defaults, run by the signed-in account. */
suspend fun DsmClient.newTaskDraft(): TaskDraft = TaskDraft(call(TASKS, "get", 4, mapOf("id" to -1, "type" to "script")))

/** Creates [draft] when it is new, or saves the changes of the task it is. */
suspend fun DsmClient.saveTask(draft: TaskDraft) {
    call(TASKS, if (draft.isNew) "create" else "set", 4, draft.params())
}
