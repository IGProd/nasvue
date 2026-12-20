package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.TimeZoneChoice
import org.json.JSONArray

/*
 * Control Panel > Regional Options > Time (SYNO.Core.Region.NTP), as DSM's page calls it: "get" and
 * "set" (version 3) hold the time zone, how the NAS sets its clock ("ntp" or "manual") and the time
 * server; "listzone" gives the zones DSM knows, "sync" sets the clock from a server now and "status"
 * says whether the last sync worked. The NAS can also serve the time to the network
 * (SYNO.Core.Region.NTP.Server, "enable").
 */

const val REGION_NTP = "SYNO.Core.Region.NTP"
const val REGION_NTP_SERVER = "SYNO.Core.Region.NTP.Server"

/** DSM's page tries a sync three times before it says it failed. */
private const val SYNC_TRIES = 3

/** The time zones DSM offers, in its order (by offset), with its labels such as "(GMT+01:00) Casablanca". */
suspend fun DsmClient.timeZones(): List<TimeZoneChoice> = timeZonesOf(call(REGION_NTP, "listzone", 1).optJSONArray("zonedata"))

/** Sets the NAS's clock from [server] now, as "Update now" in DSM does. */
suspend fun DsmClient.syncTime(server: String) {
    var last: Exception? = null
    repeat(SYNC_TRIES) {
        try {
            call(REGION_NTP, "sync", 1, mapOf("server" to server))
            return
        } catch (e: DsmError.Api) {
            last = e
        }
    }
    throw last ?: DsmError.Unsupported(REGION_NTP)
}

internal fun timeZonesOf(array: JSONArray?): List<TimeZoneChoice> = buildList {
    if (array == null) return@buildList
    for (i in 0 until array.length()) {
        val zone = array.optJSONObject(i) ?: continue
        val value = zone.optString("value")
        if (value.isNotEmpty()) add(TimeZoneChoice(value, zone.optString("display").ifEmpty { value }))
    }
}
