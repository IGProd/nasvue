package com.igprod.solaris.core.dsm

import org.json.JSONArray
import org.json.JSONObject

/*
 * Firewall profiles and their rules, as DSM's profile editor (Control Panel > Security > Firewall >
 * Edit Rules, in `AdminCenter/admin_center.js`) reads and saves them. A profile keeps one rule list
 * per adapter: "global" (every interface, checked first), each network interface by its DSM name, and
 * "vpn". DSM checks a list from the top; an interface's no-match policy says what happens to traffic
 * no rule matched.
 */

private const val FIREWALL_PROFILE = "SYNO.Core.Security.Firewall.Profile"
private const val FIREWALL_GEOIP = "SYNO.Core.Security.Firewall.Geoip"

/** The rules for every interface, checked before each interface's own. */
const val FIREWALL_ALL_INTERFACES = "global"

/** VPN connections: DSM's editor always offers this adapter. */
const val FIREWALL_VPN = "vpn"

/** DSM's limits: rules in one list, and ports typed into one rule. */
const val FIREWALL_MAX_RULES = 100
const val FIREWALL_MAX_PORTS = 15

/** DSM's word for "every port", "every protocol" and "every source". */
const val FIREWALL_ALL = "all"

/** Traffic no rule matched: allowed, dropped, or (for every interface) left to the interface's rules. */
const val FIREWALL_ALLOW = "allow"
const val FIREWALL_DROP = "drop"
const val FIREWALL_NEXT = "none"

private const val MAX_PORT = 65_535
private const val IPV4_BITS = 32
private const val BYTE_MAX = 255

/** A rule as DSM keeps it; the values are DSM's own words. */
data class FirewallRule(
    val enabled: Boolean = true,
    /** DSM keeps a name per rule; its editor does not show it. */
    val name: String = "",
    /** "all", "custom", or "service" / "reserved" (DSM's built-in apps, their ids in [ports]). */
    val portGroup: String = FIREWALL_ALL,
    /** "all", ports typed in ("22,80" or "8000-8100"), or the apps' ids. */
    val ports: String = FIREWALL_ALL,
    /** For ports typed in: "destination" (the NAS's own port) or "source". */
    val portDirection: String = "",
    /** "all", "tcp", "udp", "icmp" or "igmp". */
    val protocol: String = FIREWALL_ALL,
    /** "all", "ip", "iprange", "netmask" or "geoip". */
    val sourceGroup: String = FIREWALL_ALL,
    /** "all", an address, "first-last", "address/mask", or country codes ("MA,FR"). */
    val source: String = FIREWALL_ALL,
    val allow: Boolean = true,
    val log: Boolean = false,
) {
    /** DSM's built-in apps: their ports follow the app, so the editor keeps them as they are. */
    val apps: Boolean get() = portGroup == "service" || portGroup == "reserved"
}

/** One adapter's rules in a profile, and what happens to traffic none of them matched. */
data class FirewallRules(
    val adapter: String,
    val rules: List<FirewallRule> = emptyList(),
    /** [FIREWALL_ALLOW] or [FIREWALL_DROP]; [FIREWALL_NEXT] for [FIREWALL_ALL_INTERFACES]. */
    val noMatch: String = noMatchOf(adapter),
)

/** A firewall profile: a name and its rule lists. */
data class FirewallProfile(val name: String, val adapters: List<FirewallRules> = emptyList()) {
    /** The rules of [adapter]; an adapter the profile never had has none, as in DSM's editor. */
    fun rules(adapter: String): FirewallRules = adapters.firstOrNull { it.adapter == adapter } ?: FirewallRules(adapter)

    fun with(rules: FirewallRules): FirewallProfile =
        copy(adapters = if (adapters.any { it.adapter == rules.adapter }) adapters.map { if (it.adapter == rules.adapter) rules else it } else adapters + rules)
}

private fun noMatchOf(adapter: String): String = if (adapter == FIREWALL_ALL_INTERFACES) FIREWALL_NEXT else FIREWALL_ALLOW

/** The rules of the profile [name]. */
suspend fun DsmClient.firewallProfile(name: String): FirewallProfile =
    firewallProfileOf(name, call(FIREWALL_PROFILE, "get", 1, mapOf("name" to name)))

/**
 * Saves [edited], as DSM's profile editor does: a new profile ([original] null) is created first, a
 * changed name renamed first, then the rule lists are saved. Lists the user did not change go back
 * as DSM sent them. With [apply] (the profile in use while the firewall is on) DSM applies the saved
 * rules at once, and refuses with [FIREWALL_BLOCKS_THIS_DEVICE] when they would block this phone.
 */
suspend fun DsmClient.saveFirewallProfile(original: FirewallProfile?, edited: FirewallProfile, apply: Boolean) {
    val saved = when {
        original == null -> {
            call(FIREWALL_PROFILE, "create", 1, mapOf("name" to edited.name))
            JSONObject()
        }
        else -> {
            if (original.name != edited.name) call(FIREWALL_PROFILE, "rename", 1, mapOf("name" to original.name, "new_name" to edited.name))
            call(FIREWALL_PROFILE, "get", 1, mapOf("name" to edited.name))
        }
    }
    val profile = firewallProfileJson(saved, original, edited)
    call(FIREWALL_PROFILE, "set", 1, mapOf("profile" to profile, "profile_applying" to apply))
    if (apply) enableFirewall(edited.name, justSaved = true)
}

/** Copies the profile [name] as [copy], as DSM's profile list does. */
suspend fun DsmClient.cloneFirewallProfile(name: String, copy: String) {
    call(FIREWALL_PROFILE, "clone", 1, mapOf("name" to name, "clone_name" to copy))
}

/** Deletes the profile [name]; the screen does not offer it for the profile in use. */
suspend fun DsmClient.deleteFirewallProfile(name: String) {
    call(FIREWALL_PROFILE, "delete", 1, mapOf("name" to name))
}

/** The country codes a rule can name ("MA", "FR"…), from DSM's own list. */
suspend fun DsmClient.firewallCountries(): List<String> =
    call(FIREWALL_GEOIP, "list", 1).optJSONArray("countries").objects()
        .mapNotNull { it.optString("country_code").uppercase().ifEmpty { null } }
        .distinct()

/** DSM's `get` answer: one `{policy, rules}` object per adapter, beside the profile's name. */
internal fun firewallProfileOf(name: String, data: JSONObject): FirewallProfile = FirewallProfile(
    name = name,
    adapters = data.keys().asSequence().sorted().mapNotNull { adapter ->
        val list = data.optJSONObject(adapter) ?: return@mapNotNull null
        FirewallRules(
            adapter = adapter,
            rules = list.optJSONArray("rules").objects().map(::firewallRuleOf),
            noMatch = list.optString("policy").ifEmpty { noMatchOf(adapter) },
        )
    }.toList(),
)

private fun firewallRuleOf(item: JSONObject): FirewallRule = FirewallRule(
    enabled = item.optBoolean("enable", true),
    name = item.optString("name"),
    portGroup = item.optString("port_group").ifEmpty { FIREWALL_ALL },
    ports = item.optString("ports").ifEmpty { FIREWALL_ALL },
    portDirection = item.optString("port_direction"),
    protocol = item.optString("protocol").ifEmpty { FIREWALL_ALL },
    sourceGroup = item.optString("source_ip_group").ifEmpty { FIREWALL_ALL },
    source = item.optString("source_ip").ifEmpty { FIREWALL_ALL },
    allow = item.optString("policy") != FIREWALL_DROP,
    log = item.optBoolean("log"),
)

/**
 * The profile DSM's `set` takes: what DSM [saved], with the rule lists that differ from [original]
 * written as DSM's editor writes them, and the name.
 */
internal fun firewallProfileJson(saved: JSONObject, original: FirewallProfile?, edited: FirewallProfile): JSONObject {
    val profile = JSONObject(saved.toString())
    edited.adapters.forEach { list ->
        if (original != null && original.rules(list.adapter) == list) return@forEach
        val target = profile.optJSONObject(list.adapter) ?: JSONObject().also { profile.put(list.adapter, it) }
        target.put("policy", list.noMatch)
        target.put("rules", JSONArray(list.rules.map(::firewallRuleJson)))
    }
    return profile.put("name", edited.name)
}

/** A rule with the ten fields DSM's editor sends, no more. */
private fun firewallRuleJson(rule: FirewallRule): JSONObject = JSONObject()
    .put("enable", rule.enabled)
    .put("name", rule.name)
    .put("port_direction", rule.portDirection)
    .put("port_group", rule.portGroup)
    .put("ports", rule.ports)
    .put("protocol", rule.protocol)
    .put("source_ip_group", rule.sourceGroup)
    .put("source_ip", rule.source)
    .put("policy", if (rule.allow) FIREWALL_ALLOW else FIREWALL_DROP)
    .put("log", rule.log)

/**
 * Ports as DSM's rule editor takes them: up to [FIREWALL_MAX_PORTS] ports split by commas, or one
 * range "first-last". The text without spaces, or null when it is neither.
 */
fun firewallPorts(text: String): String? {
    val ports = text.filterNot { it.isWhitespace() }
    if ('-' in ports) {
        val ends = ports.split('-')
        val first = ends.getOrNull(0)?.toIntOrNull()
        val last = ends.getOrNull(1)?.toIntOrNull()
        return ports.takeIf { ends.size == 2 && first != null && last != null && first in 1..MAX_PORT && last in 1..MAX_PORT && first < last }
    }
    val list = ports.split(',')
    val valid = list.size in 1..FIREWALL_MAX_PORTS && list.all { it.toIntOrNull() in 1..MAX_PORT }
    return list.joinToString(",").takeIf { valid }
}

/** An IPv4 or IPv6 address, written out (no host names). */
fun isIpAddress(text: String): Boolean = ipv4Of(text) != null || isIpv6(text)

/**
 * A subnet mask for a rule's source: dotted ("255.255.255.0") or a prefix length ("24"). The dotted
 * mask DSM keeps, or null when [text] is neither.
 */
fun firewallMask(text: String): String? {
    val trimmed = text.trim()
    val prefix = trimmed.removePrefix("/").toIntOrNull()
    val bits = if (prefix != null) {
        if (prefix !in 0..IPV4_BITS) return null
        if (prefix == 0) 0L else (FULL_MASK shl (IPV4_BITS - prefix)) and FULL_MASK
    } else {
        val mask = ipv4Of(trimmed) ?: return null
        // A mask is ones then zeros: the host part plus one is a power of two.
        val host = mask.inv() and FULL_MASK
        if (host and (host + 1) != 0L) return null
        mask
    }
    return (3 downTo 0).joinToString(".") { ((bits shr (it * 8)) and BYTE_MAX.toLong()).toString() }
}

private const val FULL_MASK = 0xFFFFFFFFL

private fun ipv4Of(text: String): Long? {
    val parts = text.trim().split('.')
    if (parts.size != 4) return null
    return parts.fold(0L) { value, part ->
        val byte = part.toIntOrNull()?.takeIf { it in 0..BYTE_MAX && part.length <= 3 } ?: return null
        (value shl 8) or byte.toLong()
    }
}

private fun isIpv6(text: String): Boolean {
    val address = text.trim()
    if (':' !in address || address.count { it == ':' } > 7 || address.indexOf("::") != address.lastIndexOf("::")) return false
    if (address.contains(":::")) return false
    val groups = address.split(':')
    // Eight groups, or fewer around one "::".
    if (if ("::" in address) groups.size > 8 else groups.size != 8) return false
    return groups.all { group -> group.length <= 4 && group.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' } }
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
