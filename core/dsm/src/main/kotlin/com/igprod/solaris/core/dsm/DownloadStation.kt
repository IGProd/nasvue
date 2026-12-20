package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.DownloadSpeeds
import com.igprod.solaris.core.model.DownloadStatus
import com.igprod.solaris.core.model.DownloadTask
import org.json.JSONArray
import org.json.JSONObject

/*
 * Download Station, with the calls of its own DSM app (SYNO.DownloadStation2): the tasks with what
 * they downloaded, the total speeds, add a link, pause, resume and delete. eMule tasks stay in DSM,
 * as Download Station keeps them on a page of their own.
 */

private const val TASK = "SYNO.DownloadStation2.Task"
private const val STATISTIC = "SYNO.DownloadStation2.Task.Statistic"
private const val LOCATION = "SYNO.DownloadStation2.Settings.Location"

/** Every task but eMule's, as Download Station's main list asks for them. */
private val NotEmule: Map<String, Any> = mapOf("type" to listOf("emule"), "type_inverse" to true)

/** More tasks than one list holds. */
private const val TASK_LIMIT = 500

/** Download Station's number for a finished task. */
private const val FINISHED = 5

/** The tasks and the total speeds, from one request. */
suspend fun DsmClient.downloads(): Pair<List<DownloadTask>, DownloadSpeeds?> {
    val (list, speeds) = compound(
        listOf(
            DsmCall(TASK, "list", 2, NotEmule + mapOf("offset" to 0, "limit" to TASK_LIMIT, "additional" to listOf("detail", "transfer"))),
            DsmCall(STATISTIC, "get", 1, NotEmule),
        ),
    )
    return downloadsOf(list.getOrThrow().optJSONArray("task")) to speeds.getOrNull()?.let(::speedsOf)
}

suspend fun DsmClient.pauseDownloads(ids: List<String>) {
    call(TASK, "pause", 2, mapOf("id" to ids))
}

suspend fun DsmClient.resumeDownloads(ids: List<String>) {
    call(TASK, "resume", 2, mapOf("id" to ids))
}

/** Deletes the tasks [ids]; files a task finished stay in its folder. */
suspend fun DsmClient.deleteDownloads(ids: List<String>) {
    call(TASK, "delete", 2, mapOf("id" to ids, "force_complete" to false))
}

/** Pauses every task, or resumes every task, as Download Station's own buttons do. */
suspend fun DsmClient.pauseAllDownloads(pause: Boolean) {
    call(TASK, if (pause) "pause_condition" else "resume_condition", 2, NotEmule)
}

/** Removes the finished tasks from the list; their files stay. */
suspend fun DsmClient.clearFinishedDownloads() {
    call(TASK, "delete_condition", 2, NotEmule + ("status" to listOf(FINISHED)))
}

/**
 * Downloads [url] (a web link, an FTP link or a magnet link) into Download Station's default folder,
 * and returns that folder. Throws [DsmError.Api] 0 when the owner has not chosen one in Download Station.
 */
suspend fun DsmClient.addDownload(url: String): String {
    val destination = call(LOCATION, "get", 1).optString("default_destination")
    if (destination.isEmpty()) throw DsmError.Api(LOCATION, NO_DESTINATION)
    call(TASK, "create", 2, mapOf("type" to "url", "url" to listOf(url), "destination" to destination, "create_list" to false))
    return destination
}

/** The code [addDownload] throws when Download Station has no default folder yet. */
const val NO_DESTINATION = 0

internal fun downloadsOf(array: JSONArray?): List<DownloadTask> = array.objects().mapNotNull { item ->
    val id = item.optString("id").ifEmpty { return@mapNotNull null }
    val detail = item.optJSONObject("additional")?.optJSONObject("detail")
    val transfer = item.optJSONObject("additional")?.optJSONObject("transfer")
    DownloadTask(
        id = id,
        title = item.optString("title").ifEmpty { id },
        size = item.optLong("size"),
        downloaded = transfer?.optLong("size_downloaded") ?: 0L,
        speedDown = transfer?.optLong("speed_download") ?: 0L,
        speedUp = transfer?.optLong("speed_upload") ?: 0L,
        status = downloadStatusOf(item.optInt("status")),
        type = item.optString("type"),
        destination = detail?.optString("destination").orEmpty(),
        owner = item.optString("username"),
    )
}

/** Download Station's numbers: 1 waiting … 15 waiting for a captcha, 100 and up an error. */
internal fun downloadStatusOf(code: Int): DownloadStatus = when (code) {
    2 -> DownloadStatus.Downloading
    3 -> DownloadStatus.Paused
    4, 14 -> DownloadStatus.Finishing
    5, 13 -> DownloadStatus.Finished
    6 -> DownloadStatus.Checking
    7, 8 -> DownloadStatus.Seeding
    10, 11, 12 -> DownloadStatus.Extracting
    in 100..Int.MAX_VALUE -> DownloadStatus.Error
    else -> DownloadStatus.Waiting
}

internal fun speedsOf(data: JSONObject): DownloadSpeeds = DownloadSpeeds(data.optLong("download_rate"), data.optLong("upload_rate"))

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
