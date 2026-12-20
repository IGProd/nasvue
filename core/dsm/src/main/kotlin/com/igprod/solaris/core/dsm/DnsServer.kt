package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.DnsRecord
import com.igprod.solaris.core.model.DnsServer
import com.igprod.solaris.core.model.DnsZone
import org.json.JSONArray
import org.json.JSONObject

// DNS Server's calls and fields, as the package's own page (app/dns.js) sends and reads them.
private const val ZONE = "SYNO.DNSServer.Zone"
private const val RECORD = "SYNO.DNSServer.Zone.Record"
private const val RESOLUTION = "SYNO.DNSServer.ResolutionConf"

/** The most records one zone shows; the package's own grid pages them 100 at a time. */
private const val RECORD_LIMIT = 1_000

/** The resolution service (its forwarders) and every zone, as the Resolution and Zones pages read them. */
suspend fun DsmClient.dnsServer(): DnsServer {
    val answers = compound(listOf(DsmCall(ZONE, "list", 1, mapOf("offset" to 0, "limit" to -1)), DsmCall(RESOLUTION, "get", 1)))
    // Without the zones there is nothing to show: their failure is the page's.
    return dnsServerOf(answers[0].getOrThrow(), answers[1].getOrNull())
}

/** The records of [zone], sorted by name as the zone's record list sorts them. */
suspend fun DsmClient.dnsRecords(zone: DnsZone): List<DnsRecord> = dnsRecordsOf(
    call(
        RECORD,
        "list",
        1,
        mapOf(
            "zone_name" to zone.name,
            "domain_name" to zone.domain,
            "zone_type" to zone.type,
            "sort_by" to "rr_owner",
            "sort_direction" to "ASC",
            "filter_by" to "",
            "start" to 0,
            "limit" to RECORD_LIMIT,
        ),
    ),
)

/** Turns [zone] on or off, as the Zones page's Enable and Disable do through the zone type's own API. */
suspend fun DsmClient.setDnsZone(zone: DnsZone, enabled: Boolean) {
    val api = when (zone.type) {
        "master" -> "SYNO.DNSServer.Zone.MasterZoneConf"
        "slave" -> "SYNO.DNSServer.Zone.SlaveZoneConf"
        "forward" -> "SYNO.DNSServer.Zone.ForwardZoneConf"
        else -> throw DsmError.Unsupported(ZONE)
    }
    call(api, "set", 1, mapOf("zone_name" to zone.name, "zone_enable" to enabled))
}

/** Deletes [record] of [zone], as the record list's Delete does: DSM finds it by its whole line. */
suspend fun DsmClient.deleteDnsRecord(zone: DnsZone, record: DnsRecord) {
    val item = JSONObject()
        .put("zone_name", zone.name)
        .put("domain_name", zone.domain)
        .put("rr_owner", record.owner)
        .put("rr_type", record.type)
        .put("rr_ttl", record.ttl)
        .put("rr_info", record.info)
        .put("full_record", record.full)
    call(RECORD, "delete", 1, mapOf("items" to RawParam(JSONArray().put(item).toString())))
}

/** Turns the resolution service on or off, as the Resolution page's first box does. */
suspend fun DsmClient.setDnsResolution(enabled: Boolean) {
    call(RESOLUTION, "set", 1, mapOf("resolve_enable" to enabled))
}

internal fun dnsServerOf(zones: JSONObject, resolution: JSONObject?): DnsServer = DnsServer(
    resolution = resolution?.takeIf { it.has("resolve_enable") }?.optBoolean("resolve_enable"),
    forwarding = resolution?.optBoolean("forward_enable") == true,
    forwarders = listOfNotNull(resolution?.optString("forwarder1"), resolution?.optString("forwarder2")).filter { it.isNotBlank() },
    zones = zones.optJSONArray("items").objects().map { zone ->
        DnsZone(
            name = zone.optString("zone_name"),
            type = zone.optString("zone_type"),
            domain = zone.optString("domain_name"),
            enabled = zone.optBoolean("zone_enable"),
            domainType = zone.optString("domain_type"),
            readOnly = zone.optBoolean("is_readonly"),
        )
    },
)

internal fun dnsRecordsOf(data: JSONObject): List<DnsRecord> = data.optJSONArray("items").objects().map { record ->
    DnsRecord(
        owner = record.optString("rr_owner"),
        ttl = record.optString("rr_ttl"),
        type = record.optString("rr_type"),
        info = record.optString("rr_info"),
        full = record.optString("full_record"),
    )
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
