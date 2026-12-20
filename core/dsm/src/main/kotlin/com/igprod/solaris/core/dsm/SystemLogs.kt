package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.LogEntry
import com.igprod.solaris.core.model.LogKind
import com.igprod.solaris.core.model.LogLevel
import com.igprod.solaris.core.model.LogPage
import org.json.JSONArray
import org.json.JSONObject

/*
 * The logs of Log Center, read the way its own page reads them: the NAS's own logs ("LOCAL"), by
 * kind, newest first, a page at a time, with its search.
 */

private const val LOG_API = "SYNO.Core.SyslogClient.Log"

/** The log types of each tab of Log Center. */
private fun LogKind.types(): String = when (this) {
    LogKind.General -> "system,netbackup"
    LogKind.Connection -> "connection"
    LogKind.FileTransfer -> "ftp,filestation,webdav,cifs,afp,tftp"
}

/** A page of the [kind] logs, newest first; [keyword] is searched on the NAS, as Log Center does. */
suspend fun DsmClient.systemLogs(kind: LogKind, keyword: String = "", offset: Int = 0, limit: Int = 100): LogPage = logPageOf(
    call(
        LOG_API,
        "list",
        1,
        mapOf(
            "start" to offset,
            "limit" to limit,
            "target" to "LOCAL",
            "logtype" to kind.types(),
            "date_from" to 0,
            "date_to" to 0,
            "keyword" to keyword,
            "level" to "",
        ),
    ),
)

/** Deletes every line of the [kind] logs, as Log Center's Clear does. */
suspend fun DsmClient.clearLogs(kind: LogKind) {
    call(LOG_API, "clear", 1, mapOf("logtype" to kind.types()))
}

internal fun logPageOf(data: JSONObject): LogPage {
    val entries = data.optJSONArray("items").objects().map { item ->
        LogEntry(
            time = item.optString("time"),
            level = levelOf(item.optString("level")),
            who = item.optString("who").ifEmpty { item.optString("username") },
            text = item.optString("descr").trim(),
            ip = item.optString("ip"),
            command = item.optString("cmd"),
            size = if (item.has("filesize")) item.optLong("filesize", -1L).takeIf { it >= 0 } else null,
        )
    }
    return LogPage(entries, data.optInt("total", entries.size))
}

/** Syslog's levels, in the three Log Center colours them by. */
internal fun levelOf(level: String): LogLevel = when (level.lowercase()) {
    "emerg", "alert", "crit", "err", "error" -> LogLevel.Error
    "warn", "warning", "notice" -> LogLevel.Warning
    else -> LogLevel.Info
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
