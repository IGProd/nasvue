package com.igprod.solaris.core.dsm

import kotlinx.coroutines.delay
import java.io.OutputStream

/*
 * Control Panel > Update & Restore > Configuration Backup > Back up configuration, as DSM's page does it: `start`
 * makes DSM write its settings to a .dss file, `status` (every second) says when the file is ready, and `download`
 * sends it.
 */

private const val CONFIG_BACKUP = "SYNO.Backup.Config.Backup"
private const val POLL_MS = 1_000L

/** DSM writes the file in seconds; past this many tries the backup counts as failed. */
private const val POLLS_MAX = 300

/** Writes DSM's configuration backup (.dss) to [sink] and returns its size. */
suspend fun DsmClient.exportConfiguration(sink: OutputStream): Long {
    var task: Any = call(CONFIG_BACKUP, "start", 1).opt("task_id") ?: throw DsmError.NotDsm("no task_id")
    repeat(POLLS_MAX) {
        val status = call(CONFIG_BACKUP, "status", 1, mapOf("task_id" to task))
        if (status.optBoolean("finish")) {
            // DSM's page downloads the task its status names.
            task = status.opt("task_id") ?: task
            return fetch(CONFIG_BACKUP, "download", 1, mapOf("task_id" to task), sink)
        }
        delay(POLL_MS)
    }
    throw DsmError.NotDsm("the configuration backup did not finish")
}
