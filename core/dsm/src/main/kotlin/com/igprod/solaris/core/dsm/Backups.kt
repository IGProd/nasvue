package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.BackupTask
import com.igprod.solaris.core.model.CloudConnection
import org.json.JSONArray
import org.json.JSONObject

/*
 * The backup apps of the NAS: Hyper Backup's tasks (back up now, cancel) and Cloud Sync's connections
 * (pause, resume), with the calls of their own DSM apps.
 */

private const val BACKUP_TASK = "SYNO.Backup.Task"
private const val CLOUD_SYNC = "SYNO.CloudSync"

/** What Hyper Backup's own list asks for with each task; sent as written, whatever the API's format. */
private val BackupAdditional = RawParam("""["last_bkp_time","next_bkp_time","last_bkp_result","is_modified","last_bkp_progress"]""")

suspend fun DsmClient.backupTasks(): List<BackupTask> =
    backupTasksOf(call(BACKUP_TASK, "list", 1, mapOf("additional" to BackupAdditional)).optJSONArray("task_list"))

/** Starts a backup of task [id] now, whatever its schedule. */
suspend fun DsmClient.backUpNow(id: Int) {
    call(BACKUP_TASK, "backup", 1, mapOf("task_id" to id))
}

/** Stops the backup task [id] runs; the versions it made before stay. */
suspend fun DsmClient.cancelBackup(id: Int) {
    call(BACKUP_TASK, "cancel", 1, mapOf("task_id" to id, "task_state" to "backupable"))
}

suspend fun DsmClient.cloudConnections(): List<CloudConnection> =
    connectionsOf(call(CLOUD_SYNC, "list_conn", 1, mapOf("is_tray" to false, "group_by" to "group_by_user")).optJSONArray("conn"))

/** Pauses or resumes the Cloud Sync connection [id], as its Pause button in DSM does. */
suspend fun DsmClient.pauseCloudSync(id: Int, pause: Boolean) {
    call(CLOUD_SYNC, if (pause) "pause" else "resume", 1, mapOf("connection_id" to id))
}

internal fun backupTasksOf(array: JSONArray?): List<BackupTask> = array.objects().mapNotNull { item ->
    val id = item.optInt("task_id", -1).takeIf { it >= 0 } ?: return@mapNotNull null
    val progress = when (val value = item.opt("last_bkp_progress")) {
        is Number -> value.toFloat()
        is JSONObject -> value.optDouble("progress", value.optDouble("percent", Double.NaN)).toFloat()
        else -> Float.NaN
    }
    BackupTask(
        id = id,
        name = item.optString("name").ifEmpty { "#$id" },
        state = item.optString("state"),
        status = item.optString("status"),
        lastTime = item.optString("last_bkp_time"),
        nextTime = item.optString("next_bkp_time"),
        lastResult = item.optString("last_bkp_result"),
        progress = progress.takeIf { !it.isNaN() }?.let { (it / 100f).coerceIn(0f, 1f) },
    )
}

internal fun connectionsOf(array: JSONArray?): List<CloudConnection> = array.objects().mapNotNull { item ->
    val id = item.optInt("id", -1).takeIf { it >= 0 } ?: return@mapNotNull null
    CloudConnection(
        id = id,
        name = item.optString("task_display_name").ifEmpty { item.optString("task_name") }.ifEmpty { item.optString("type") },
        cloud = item.optString("type"),
        account = item.optString("user_name"),
        status = item.optString("status"),
        unfinished = item.optInt("unfinished_files"),
    )
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
