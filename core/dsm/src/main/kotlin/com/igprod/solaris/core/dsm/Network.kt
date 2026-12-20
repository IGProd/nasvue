package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.DdnsRecord
import com.igprod.solaris.core.model.NasNetwork
import com.igprod.solaris.core.model.NetInterface
import com.igprod.solaris.core.model.VpnConnection
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/*
 * The Network screen: interfaces, QuickConnect, DDNS, firewall and reverse proxy as the Control Panel
 * of DSM reads them, and who is connected to VPN Server, in one compound request. Changes: QuickConnect
 * and the firewall on or off (as DSM's QuickConnect and Firewall pages save them), DDNS hostnames
 * added, changed, updated and deleted (as DSM's DDNS form does), and VPN Server's disconnect.
 */

private const val INTERFACES = "SYNO.Core.Network.Interface"
private const val QUICKCONNECT = "SYNO.Core.QuickConnect"
private const val DDNS = "SYNO.Core.DDNS.Record"
private const val DDNS_PROVIDERS = "SYNO.Core.DDNS.Provider"
private const val DDNS_PUBLIC_IP = "SYNO.Core.DDNS.ExtIP"

/** DSM's own DDNS provider: its hostnames are registered with the NAS's Synology account. */
const val SYNOLOGY_DDNS = "Synology"

/** What DSM sends for a family of addresses the hostname does not follow. */
private const val NO_IPV4 = "0.0.0.0"
private const val NO_IPV6 = "0:0:0:0:0:0:0:0"
private const val DEFAULT_ROUTE = "default"
private const val NO_ROUTE = "disabled"
private const val FIREWALL = "SYNO.Core.Security.Firewall"
private const val PROXY = "SYNO.Core.AppPortal.ReverseProxy"
private const val FIREWALL_PROFILE = "SYNO.Core.Security.Firewall.Profile"
private const val FIREWALL_APPLY = "SYNO.Core.Security.Firewall.Profile.Apply"
private const val APPLY_CHECKS = 90

/** DSM's answer when a firewall profile would block the device that applies it: DSM keeps it off. */
const val FIREWALL_BLOCKS_THIS_DEVICE = 1103
private const val VPN_CONNECTIONS = "SYNO.VPNServer.Management.Connection"
private const val VPN_LIMIT = 200

suspend fun DsmClient.network(): NasNetwork {
    val answers = compound(
        listOf(
            DsmCall(INTERFACES, "list", 1),
            // Control Panel asks version 2 when the NAS has it.
            DsmCall(QUICKCONNECT, "get", if (supports(QUICKCONNECT, 2)) 2 else 1),
            DsmCall(DDNS, "list", 1),
            DsmCall(FIREWALL, "get", 1),
            DsmCall(PROXY, "list", 1),
            DsmCall(VPN_CONNECTIONS, "enum", 1, mapOf("start" to 0, "limit" to VPN_LIMIT, "sort" to "login_time", "dir" to "DESC")),
            DsmCall(VPN_STATUS, "status_load", 1),
        ),
    )
    // Without the interfaces there is nothing to show: their failure is the screen's.
    val interfaces = answers[0].getOrThrow()
    val (quickConnect, ddns, firewall, proxy, vpn) = answers.drop(1).map { it.getOrNull() }
    return networkOf(interfaces, quickConnect, ddns, firewall, proxy, vpn, answers[6].getOrNull())
}

/** Disconnects [connection] from VPN Server, as its Connection List does. */
/** Turns QuickConnect on or off with its [id], as DSM's QuickConnect page saves it (`set_server_alias`). */
suspend fun DsmClient.setQuickConnect(enabled: Boolean, id: String) {
    call(QUICKCONNECT, "set_server_alias", if (supports(QUICKCONNECT, 2)) 2 else 1, mapOf("enabled" to enabled, "server_alias" to id))
}

/** Turns the firewall off, as DSM's Firewall page does. */
suspend fun DsmClient.disableFirewall() {
    call(FIREWALL, "set", 1, mapOf("set_type" to "disable"))
}

/** The names of the firewall profiles DSM keeps. */
suspend fun DsmClient.firewallProfiles(): List<String> {
    val names = call(FIREWALL_PROFILE, "list", 1).optJSONArray("profile_names") ?: return emptyList()
    return (0 until names.length()).mapNotNull { names.optString(it).ifEmpty { null } }.sortedBy { it.lowercase() }
}

/**
 * Turns the firewall on with [profile], or applies another profile, as DSM's Firewall page does: DSM
 * applies the profile as a job, checked here every second. When the profile's rules would block this
 * phone, DSM refuses with [FIREWALL_BLOCKS_THIS_DEVICE] and keeps the firewall as it was.
 */
suspend fun DsmClient.enableFirewall(profile: String, justSaved: Boolean = false) {
    // The page's Apply sends false; true is for a profile just saved in DSM's profile editor.
    val task = call(FIREWALL_APPLY, "start", 1, mapOf("name" to profile, "profile_applying" to justSaved)).opt("task_id")
        ?: throw DsmError.Api(FIREWALL_APPLY, 0)
    try {
        repeat(APPLY_CHECKS) {
            delay(1_000)
            val status = call(FIREWALL_APPLY, "status", 1, mapOf("task_id" to task))
            if (status.has("success")) {
                if (status.optBoolean("success")) return
                throw DsmError.Api(FIREWALL_APPLY, status.optJSONObject("error")?.optInt("code") ?: 0)
            }
        }
        throw DsmError.Api(FIREWALL_APPLY, 0)
    } finally {
        // DSM's page stops the job once it ended, whatever the outcome.
        withContext(NonCancellable) { runCatching { call(FIREWALL_APPLY, "stop", 1) } }
    }
}

/** Asks DSM to send the NAS's address to every DDNS provider now, as DSM's "Update now" does. */
suspend fun DsmClient.updateDdns() {
    call(DDNS, "update_ip_address", 1)
}

/** Deletes a DDNS record; DSM knows a record by its provider. */
suspend fun DsmClient.deleteDdns(record: DdnsRecord) {
    call(DDNS, "delete", 1, mapOf("id" to listOf(record.provider)))
}

/**
 * A DDNS provider DSM knows, by its [id] and the [name] DSM shows. A [registrable] one (Synology's
 * own) registers its hostnames itself, so the app does not add them.
 */
data class DdnsProvider(val id: String, val name: String, val registrable: Boolean)

/** A DDNS hostname to add, or the changes to one. A null [password] keeps the saved one. */
data class DdnsDraft(
    val provider: String,
    val hostname: String,
    val username: String,
    val password: String?,
    val enabled: Boolean,
)

/** The DDNS providers of this NAS, custom ones included, by name. */
suspend fun DsmClient.ddnsProviders(): List<DdnsProvider> =
    ddnsProvidersOf(call(DDNS_PROVIDERS, "list", 1).optJSONArray("providers").objects())

/**
 * The providers as DSM's DDNS form lists them. Each is keyed by its `id`, the value a record saves, and
 * an `id` listed twice shows once: DSM's list keeps one row per `id`, the last one read, where it was
 * first. The name is the `provider` text, "*name" for a custom provider, or DSM's own name for the few it
 * renames. Two providers that would still read the same also show their id, so no name appears twice.
 */
internal fun ddnsProvidersOf(items: List<JSONObject>): List<DdnsProvider> {
    val byId = LinkedHashMap<String, DdnsProvider>()
    items.forEach { item ->
        val id = item.optString("id").ifEmpty { item.optString("provider") }.ifEmpty { return@forEach }
        val shown = item.optString("provider").ifEmpty { id }
        val name = if (shown.startsWith(CUSTOM_DDNS)) "*" + shown.removePrefix(CUSTOM_DDNS) else DDNS_NAMES[id] ?: shown
        byId[id] = DdnsProvider(id, name, registrable = item.optBoolean("registrable"))
    }
    val twice = byId.values.groupingBy { it.name.lowercase() }.eachCount().filterValues { it > 1 }.keys
    return byId.values.map { if (it.name.lowercase() in twice) it.copy(name = "${it.name} (${it.id})") else it }
        .sortedBy { it.name.lowercase() }
}

/** The prefix DSM gives a provider added with "Customize provider". */
private const val CUSTOM_DDNS = "USER_"

/** The providers DSM's DDNS form names otherwise than their `provider` text. */
private val DDNS_NAMES = mapOf(
    "TwoDNS.de" to "Two-DNS.de",
    "NoIP.com" to "No-IP.com",
    "DYNDNS.org" to "DYNDNS",
    "Freedns.org" to "FreeDNS",
    "TencentCloud" to "Tencent Cloud",
)

/**
 * Adds a DDNS hostname, or saves the changes to the one of [draft]'s provider, then sends the NAS's
 * address to the provider, as DSM's DDNS form does. A changed hostname keeps its own interfaces; a
 * new one follows the NAS's default route, with the public addresses DSM found.
 */
suspend fun DsmClient.saveDdns(draft: DdnsDraft, adding: Boolean) {
    val saved = if (adding) null else ddnsRecords().firstOrNull { it.optString("provider") == draft.provider }
    val v4 = saved?.optString("interface_v4")?.ifEmpty { null } ?: DEFAULT_ROUTE
    val v6 = saved?.optString("interface_v6")?.ifEmpty { null } ?: DEFAULT_ROUTE
    val wan = call(DDNS_PUBLIC_IP, "list", if (supports(DDNS_PUBLIC_IP, 2)) 2 else 1)
        .optJSONArray(LIST_DATA).objects()
        .firstOrNull { it.optString("type") == "WAN" }
    val params = mutableMapOf<String, Any?>(
        "id" to if (adding) null else draft.provider,
        "enable" to draft.enabled,
        "provider" to draft.provider,
        "hostname" to draft.hostname,
        "username" to draft.username,
        "net" to (saved?.optString("net")?.ifEmpty { null } ?: "DEFAULT"),
        "ip" to address(v4, wan?.optString("ip"), saved?.optString("ip"), NO_IPV4),
        "ipv6" to address(v6, wan?.optString("ipv6"), saved?.optString("ipv6"), NO_IPV6),
        "interface_v4" to v4,
        "interface_v6" to v6,
        "heartbeat" to (saved?.optBoolean("heartbeat") ?: false),
    )
    when {
        draft.provider == SYNOLOGY_DDNS -> params["passwd"] = SYNOLOGY_DDNS
        draft.password != null -> params["passwd"] = draft.password
    }
    call(DDNS, if (adding) "create" else "set", 1, params)
    call(DDNS, "update_ip_address", 1, mapOf("id" to draft.provider))
}

/**
 * A reverse proxy rule: requests to the source (protocol, hostname, port) go on to the destination.
 * An empty [uuid] is a rule not saved yet.
 */
data class ProxyRule(
    val uuid: String = "",
    val description: String = "",
    val sourceHttps: Boolean = true,
    val sourceHost: String = "",
    val sourcePort: Int = 443,
    val targetHttps: Boolean = false,
    val targetHost: String = "localhost",
    val targetPort: Int = 80,
)

/** DSM's protocols for both ends of a rule. */
private const val PROXY_HTTP = 0
private const val PROXY_HTTPS = 1

/** The reverse proxy rules of the Login Portal, as DSM lists them. */
suspend fun DsmClient.proxyRules(): List<ProxyRule> = proxyEntries().mapNotNull(::proxyRuleOf)

/**
 * Adds [rule], or saves it over the rule with its UUID, as DSM's Reverse Proxy editor does. A
 * change keeps the rule's other settings (custom headers, timeouts, access control, HSTS); a new
 * rule gets DSM's defaults for them.
 */
suspend fun DsmClient.saveProxyRule(rule: ProxyRule) {
    val adding = rule.uuid.isEmpty()
    val entry = if (adding) newProxyEntry() else proxyEntries().firstOrNull { it.optString("UUID") == rule.uuid } ?: throw DsmError.Api(PROXY, 0)
    entry.put("description", rule.description)
    val source = entry.optJSONObject("frontend") ?: JSONObject().also { entry.put("frontend", it) }
    source.put("fqdn", rule.sourceHost).put("port", rule.sourcePort).put("protocol", if (rule.sourceHttps) PROXY_HTTPS else PROXY_HTTP)
    val target = entry.optJSONObject("backend") ?: JSONObject().also { entry.put("backend", it) }
    target.put("fqdn", rule.targetHost).put("port", rule.targetPort).put("protocol", if (rule.targetHttps) PROXY_HTTPS else PROXY_HTTP)
    call(PROXY, if (adding) "create" else "update", 1, mapOf("entry" to entry))
}

/** Deletes the rule with [uuid]. */
suspend fun DsmClient.deleteProxyRule(uuid: String) {
    call(PROXY, "delete", 1, mapOf("uuids" to RawParam(JSONArray(listOf(uuid)).toString())))
}

private suspend fun DsmClient.proxyEntries(): List<JSONObject> =
    call(PROXY, "list", 1).let { it.optJSONArray("entries") ?: it.firstArray() }.objects()

/** DSM's new rule (its editor's defaults), before the two ends are filled in. */
private fun newProxyEntry(): JSONObject = JSONObject()
    .put("description", "")
    .put("proxy_connect_timeout", 60)
    .put("proxy_read_timeout", 60)
    .put("proxy_send_timeout", 60)
    .put("proxy_http_version", 1)
    .put("proxy_intercept_errors", false)
    .put("frontend", JSONObject().put("acl", JSONObject.NULL).put("https", JSONObject().put("hsts", false)))
    .put("backend", JSONObject())
    .put("customize_headers", JSONArray())

private fun proxyRuleOf(entry: JSONObject): ProxyRule? {
    val uuid = entry.optString("UUID").ifEmpty { return null }
    val source = entry.optJSONObject("frontend") ?: return null
    val target = entry.optJSONObject("backend") ?: return null
    return ProxyRule(
        uuid = uuid,
        description = entry.text("description"),
        sourceHttps = source.optInt("protocol") == PROXY_HTTPS,
        sourceHost = source.text("fqdn"),
        sourcePort = source.optInt("port"),
        targetHttps = target.optInt("protocol") == PROXY_HTTPS,
        targetHost = target.text("fqdn"),
        targetPort = target.optInt("port"),
    )
}

/** A text value; a JSON null (DSM's "any host") reads as empty, not as "null". */
private fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)

private suspend fun DsmClient.ddnsRecords(): List<JSONObject> =
    call(DDNS, "list", 1).let { it.optJSONArray("records") ?: it.firstArray() }.objects()

/** The address DSM's form sends for one family: none, the public one found, or the interface's own. */
private fun address(route: String, public: String?, saved: String?, none: String): String = when (route) {
    NO_ROUTE -> none
    DEFAULT_ROUTE -> public?.ifEmpty { null }?.takeUnless { it == "-" } ?: none
    else -> saved?.ifEmpty { null } ?: public?.ifEmpty { null } ?: none
}

suspend fun DsmClient.disconnectVpn(connection: VpnConnection) {
    call(
        VPN_CONNECTIONS,
        "kick",
        1,
        mapOf(
            "id" to connection.id,
            "user" to connection.user,
            "prtltype" to connection.protocol,
            "ip_from" to connection.from,
            "ip_as" to connection.address,
        ),
    )
}

internal fun networkOf(
    interfaces: JSONObject?,
    quickConnect: JSONObject?,
    ddns: JSONObject?,
    firewall: JSONObject?,
    proxy: JSONObject?,
    vpn: JSONObject?,
    vpnStatus: JSONObject? = null,
): NasNetwork = NasNetwork(
    interfaces = (interfaces?.optJSONArray(LIST_DATA) ?: interfaces?.firstArray()).objects().mapNotNull(::interfaceOf),
    quickConnect = quickConnect?.takeIf { it.has("enabled") }?.optBoolean("enabled"),
    quickConnectId = quickConnect?.optString("server_alias").orEmpty(),
    ddns = ddns?.let { data -> (data.optJSONArray("records") ?: data.firstArray()).objects().mapNotNull(::ddnsOf) },
    firewall = firewall?.takeIf { it.has("enable_firewall") }?.optBoolean("enable_firewall"),
    firewallProfile = firewall?.optString("profile_name").orEmpty(),
    proxyRules = proxy?.let { data -> (data.optJSONArray("entries") ?: data.firstArray())?.length() ?: 0 },
    vpn = vpn?.let { data -> (data.optJSONArray("items") ?: data.firstArray()).objects().mapNotNull(::vpnOf) },
    vpnProtocols = vpnStatus?.let(::vpnProtocolsOf)?.takeIf { it.isNotEmpty() },
)

private fun interfaceOf(item: JSONObject): NetInterface? {
    val name = item.optString("ifname").ifEmpty { return null }
    return NetInterface(
        name = name,
        type = item.optString("type"),
        connected = item.optString("status") == "connected",
        ip = item.optString("ip"),
        mask = item.optString("mask"),
        speedMbps = item.optInt("speed").coerceAtLeast(0),
        dhcp = item.optBoolean("use_dhcp"),
    )
}

private fun ddnsOf(item: JSONObject): DdnsRecord? {
    val host = item.optString("hostname").ifEmpty { return null }
    return DdnsRecord(
        host = host,
        provider = item.optString("provider"),
        status = item.optString("status"),
        enabled = item.optBoolean("enable", true),
        username = item.optString("username"),
    )
}

private fun vpnOf(item: JSONObject): VpnConnection? {
    val user = item.optString("user").ifEmpty { return null }
    return VpnConnection(
        id = item.optString("id"),
        user = user,
        from = item.optString("ip_from"),
        address = item.optString("ip_as"),
        protocol = vpnProtocolName(item.optString("prtltype")),
        seconds = item.optString("login_time").toLongOrNull()?.takeIf { it >= 0 },
    )
}

/** The list of an answer whose key this app does not know. */
private fun JSONObject.firstArray(): JSONArray? = keys().asSequence().firstNotNullOfOrNull { optJSONArray(it) }

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
