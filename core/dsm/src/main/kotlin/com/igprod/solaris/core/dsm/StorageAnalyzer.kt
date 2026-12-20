package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.StorageReport
import org.json.JSONArray
import org.json.JSONObject

// Storage Analyzer's calls and fields, as the package's own page (ui/storageanalyzer.js) sends and reads them.
private const val REPORT = "SYNO.Core.Report"

/** The reports, as Storage Analyzer's list polls them. */
suspend fun DsmClient.storageReports(): List<StorageReport> = storageReportsOf(call(REPORT, "list", 1).optJSONArray("reports"))

/** Makes a report now: DSM's "Generate report now" sends export with the report's id. */
suspend fun DsmClient.generateStorageReport(id: Int) {
    call(REPORT, "export", 1, mapOf("id" to id))
}

internal fun storageReportsOf(array: JSONArray?): List<StorageReport> = array.objects().map { item ->
    StorageReport(
        id = item.optInt("id"),
        name = item.optString("profile_name"),
        status = item.optString("status"),
        scheduled = item.optBoolean("enable_schedule"),
        days = reportDaysOf(item.opt("week_day")),
        hour = item.optInt("hour"),
        minute = item.optInt("minute"),
        ready = item.optString("link").isNotBlank(),
    )
}

/** DSM's week days, Sunday first: "0111110", or a list of "0" and "1". */
private fun reportDaysOf(value: Any?): List<Int> {
    val flags = when (value) {
        is String -> value.map { it.toString() }
        is JSONArray -> (0 until value.length()).map { value.optString(it) }
        else -> emptyList()
    }
    return flags.mapIndexedNotNull { day, flag -> day.takeIf { flag == "1" } }
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
