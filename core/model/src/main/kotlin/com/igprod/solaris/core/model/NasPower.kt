package com.igprod.solaris.core.model

/**
 * One time of DSM's power schedule (Control Panel > Hardware & Power > Power Schedule): the NAS starts
 * ([start]) or shuts down at [hour]:[minute] on [days], 0 being Sunday as DSM counts.
 */
data class PowerTask(
    val start: Boolean,
    val enabled: Boolean,
    val days: Set<Int>,
    val hour: Int,
    val minute: Int,
)

/**
 * True when [task] falls at the same hour and minute as another one on a same day, start or shut-down
 * alike: DSM's page refuses that. [except] is the index of the task being changed, null for a new one.
 */
fun List<PowerTask>.clashes(task: PowerTask, except: Int?): Boolean = withIndex().any { (index, other) ->
    index != except && other.hour == task.hour && other.minute == task.minute && other.days.any { it in task.days }
}
