package com.igprod.solaris.core.dsm

import org.json.JSONArray
import org.json.JSONObject

private const val UTILIZATION = "SYNO.Core.System.Utilization"
private const val MONITOR_SETTING = "SYNO.ResourceMonitor.Setting"

/** The spans of DSM's usage history, as Resource Monitor offers them (`time_range`). DSM keeps none shorter. */
enum class HistoryRange(internal val wire: String) {
    Week("week"),
    Month("month"),
    HalfYear("half_year"),
    Year("year"),
}

/** What a history is of: CPU and memory in percent, network traffic in bytes per second. */
enum class HistoryResource { Cpu, Memory, Network }

/**
 * One resource over a [HistoryRange], as DSM keeps it: [lines] of values taken every [intervalSeconds],
 * oldest first, the last at [endSeconds] (Unix time). CPU and memory have one line; network has received
 * then sent, every interface together. No values when DSM has none for that span yet.
 */
data class UsageHistory(val lines: List<List<Float>>, val endSeconds: Long, val intervalSeconds: Long) {
    val isEmpty: Boolean get() = lines.all { it.size < 2 }
}

/** Whether DSM keeps usage history (Resource Monitor > Settings > usage history). */
suspend fun DsmClient.usageHistoryKept(): Boolean = call(MONITOR_SETTING, "get", 1).optBoolean("enable_history")

/** Turns DSM's usage history on or off; DSM's own settings form sends this one field. */
suspend fun DsmClient.keepUsageHistory(enabled: Boolean) {
    call(MONITOR_SETTING, "set", 1, mapOf("enable_history" to enabled))
}

/**
 * The history of [resource] over [range], asked as DSM's Resource Monitor asks it (`type` history). Lists
 * and objects go as JSON text, as DSM's web pages send them.
 */
suspend fun DsmClient.usageHistory(resource: HistoryResource, range: HistoryRange): UsageHistory {
    val params = mutableMapOf<String, Any?>("type" to "history", "time_range" to range.wire)
    when (resource) {
        HistoryResource.Cpu -> params["resource"] = RawParam(JSONArray(listOf("cpu")).toString())
        HistoryResource.Memory -> {
            params["resource"] = RawParam(JSONArray(listOf("memory")).toString())
            params["graph"] = "usage"
        }
        HistoryResource.Network -> {
            params["resource"] = RawParam(JSONArray(listOf("network")).toString())
            params["interfaces"] = RawParam(JSONObject().put("network", JSONArray(networkDevices())).toString())
        }
    }
    return usageHistoryOf(resource, call(UTILIZATION, "get", 1, params))
}

/** The interfaces DSM measures right now, without its "total" line: those it keeps history for. */
private suspend fun DsmClient.networkDevices(): List<String> =
    call(UTILIZATION, "get", 1).optJSONArray("network").objects()
        .map { it.optString("device") }
        .filter { it.isNotEmpty() && it != "total" }

/**
 * A [UsageHistory] from the `data` of a history answer: `data_size` values, `time` (the last one) and
 * `interval`. CPU is user + system + other load, as DSM stacks them; network adds up the interfaces.
 */
internal fun usageHistoryOf(resource: HistoryResource, data: JSONObject): UsageHistory {
    val lines = if (data.optInt("data_size") <= 0) {
        emptyList()
    } else {
        when (resource) {
            HistoryResource.Cpu -> {
                val cpu = data.optJSONObject("cpu")
                val total = sumLines(listOf("user_load", "system_load", "other_load").map { cpu.floats(it) })
                listOf(total.map { it.coerceIn(0f, 100f) })
            }
            HistoryResource.Memory -> listOf(data.optJSONObject("memory").floats("real_usage").map { it.coerceIn(0f, 100f) })
            HistoryResource.Network -> {
                val devices = data.optJSONArray("network").objects()
                listOf(sumLines(devices.map { it.floats("rx") }), sumLines(devices.map { it.floats("tx") }))
            }
        }
    }
    return UsageHistory(lines, data.optLong("time"), data.optLong("interval"))
}

/** The numbers under [key]; a missing or odd value counts 0. */
private fun JSONObject?.floats(key: String): List<Float> {
    val array = this?.optJSONArray(key) ?: return emptyList()
    return List(array.length()) { i -> array.optDouble(i, 0.0).toFloat().takeIf { it.isFinite() && it >= 0f } ?: 0f }
}

/** [lines] added point by point, lined up on their newest points. */
private fun sumLines(lines: List<List<Float>>): List<Float> {
    val longest = lines.maxOfOrNull { it.size } ?: return emptyList()
    return List(longest) { i -> lines.sumOf { line -> line.getOrNull(line.size - longest + i)?.toDouble() ?: 0.0 }.toFloat() }
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
