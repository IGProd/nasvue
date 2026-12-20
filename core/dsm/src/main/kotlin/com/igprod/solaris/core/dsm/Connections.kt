package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasConnection
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Who is connected to the NAS now, and "Kick", read and sent as DSM's Resource Monitor > Connections does
 * (`SYNO.Core.CurrentConnection`, a JSON-format API).
 */

private const val CONNECTIONS = "SYNO.Core.CurrentConnection"

/** DSM's page asks for a page at a time, newest first; the app reads the first 500. */
private val ConnectionsParams = mapOf("offset" to 0, "start" to 0, "limit" to 500, "sort_by" to "time", "sort_direction" to "DESC")

/** The connections to the NAS now, newest first. */
suspend fun DsmClient.connections(): List<NasConnection> = connectionsOf(call(CONNECTIONS, "get", 1, ConnectionsParams))

/** Ends [connections] as DSM's "Kick" does: web ones by their device, the other services by their process. */
suspend fun DsmClient.endConnections(connections: List<NasConnection>) {
    call(CONNECTIONS, "kick_connection", 1, endParams(connections))
}

internal fun endParams(connections: List<NasConnection>): Map<String, Any> {
    val (web, services) = connections.partition { it.web }
    return mapOf(
        "service_conn" to services.map { mapOf("pid" to it.pid, "type" to it.type, "who" to it.who, "from" to it.from) },
        "http_conn" to web.map { mapOf("did" to it.deviceId, "who" to it.who, "descr" to it.description, "from" to it.from) },
    )
}

internal fun connectionsOf(data: JSONObject): List<NasConnection> {
    val now = connectionTime(data.opt("systime"))
    return data.optJSONArray("items").objects().map { item ->
        val since = connectionTime(item.opt("time"))
        NasConnection(
            who = item.optString("who"),
            from = item.optString("from"),
            type = item.optString("type").ifEmpty { item.optString("protocol") },
            description = item.optString("descr"),
            seconds = if (now != null && since != null) (now - since).coerceAtLeast(0) else null,
            deviceId = item.optString("did"),
            pid = item.optLong("pid"),
            canEnd = item.optBoolean("can_be_kicked"),
            current = item.optBoolean("is_current_connected"),
        )
    }
}

/**
 * A time of DSM's list in seconds: "2026/12/6 23:10:05" by the NAS's clock, as DSM's page reads it, or seconds since
 * 1970. Only differences between two of them count, so the NAS's time zone does not matter.
 */
internal fun connectionTime(value: Any?): Long? = when (value) {
    is Number -> value.toLong()
    is String -> value.trim().toLongOrNull() ?: runCatching { LocalDateTime.parse(value.trim(), ConnectionTime).toEpochSecond(ZoneOffset.UTC) }.getOrNull()
    else -> null
}

private val ConnectionTime = DateTimeFormatter.ofPattern("yyyy/M/d H:mm:ss", Locale.US)

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
