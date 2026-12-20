package com.igprod.solaris.core.model

/** A task of Task Scheduler, scheduled or started by an event (boot-up, shutdown). */
data class ScheduledTask(
    val id: Int,
    val name: String,
    /** DSM's word: script, beep, service, recycle, event_script… */
    val type: String,
    /** What it does, in DSM's words ("Run: rsync -aP …"). */
    val action: String,
    val owner: String,
    /** The account DSM runs it as; DSM asks for it with the [id]. */
    val realOwner: String,
    val enabled: Boolean,
    /** When it runs next, as DSM writes it ("2024-09-09 12:26"); empty when it has no next run. */
    val next: String,
    val canRun: Boolean = true,
    val canEdit: Boolean = true,
    val canDelete: Boolean = true,
) {
    /** Started by an event rather than a schedule: DSM keeps these in its event scheduler, by name. */
    val event: Boolean get() = type.startsWith("event")
}

/** How a run of a task ended, in DSM's words. */
enum class TaskEnd { Normal, Error, Stopped, Signal, Running, Unknown }

/** One run of a task: when it started and stopped, how it ended and its exit code. */
data class TaskRun(val start: String, val stop: String, val end: TaskEnd, val code: Int?, val timestamp: String)
