package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.AutoBlock
import com.igprod.solaris.core.model.BlockedAddress
import com.igprod.solaris.core.model.NasSecurity
import com.igprod.solaris.core.model.ScanCategory
import com.igprod.solaris.core.model.ScanCheck
import com.igprod.solaris.core.model.ScanSeverity
import com.igprod.solaris.core.model.SecurityScan
import org.json.JSONArray
import org.json.JSONObject

/*
 * The Security Center: Security Advisor (its scan and the result of each check), Auto Block and the
 * firewall, read the way DSM's own pages read them. Actions: start and stop a scan, and take an
 * address off Auto Block's block list. Auto Block's settings, the firewall and 2-step sign-in stay
 * with DSM: a change there can lock the owner out of the NAS.
 */

private const val SCAN_STATUS = "SYNO.Core.SecurityScan.Status"
private const val SCAN_OPERATION = "SYNO.Core.SecurityScan.Operation"
private const val AUTO_BLOCK = "SYNO.Core.Security.AutoBlock"
private const val AUTO_BLOCK_RULES = "SYNO.Core.Security.AutoBlock.Rules"
private const val FIREWALL = "SYNO.Core.Security.Firewall"
private const val DENY = "deny"
private const val ALLOW = "allow"
private const val ALL_CHECKS = "ALL"

/** Auto Block's own page lists 250 addresses a page. */
private const val BLOCKED_LIMIT = 250

/** Security Advisor's state, Auto Block and the firewall, in one request. */
suspend fun DsmClient.security(): NasSecurity {
    val answers = compound(
        listOf(
            DsmCall(SCAN_STATUS, "system_get", 1),
            DsmCall(AUTO_BLOCK, "get", 1),
            DsmCall(AUTO_BLOCK_RULES, "list", 1, mapOf("offset" to 0, "limit" to 1, "type" to DENY)),
            DsmCall(FIREWALL, "get", 1),
        ),
    )
    // With nothing readable there is nothing to show: the first failure is the screen's.
    if (answers.all { it.isFailure }) answers.first().getOrThrow()
    val (scan, autoBlock, blocked, firewall) = answers.map { it.getOrNull() }
    return securityOf(scan, autoBlock, blocked, firewall)
}

/** Starts a scan of every check, as "Scan" on Security Advisor's overview does. */
suspend fun DsmClient.startSecurityScan() {
    call(SCAN_OPERATION, "start", 1, mapOf("items" to ALL_CHECKS))
}

/** Stops the running scan. */
suspend fun DsmClient.stopSecurityScan() {
    call(SCAN_OPERATION, "stop", 1, mapOf("items" to ALL_CHECKS))
}

/** Security Advisor's texts, as its own page loads them. */
class SecurityTexts internal constructor(internal val strings: Map<String, String>)

/** Security Advisor's texts in [language] (DSM's code, such as "enu"); DSM serves them without a session. */
suspend fun DsmClient.securityTexts(language: String = "enu"): SecurityTexts =
    SecurityTexts(stringsOf(webText("webman/modules/SecurityScan/texts/$language/strings")))

/** Every check of the last scan and what it found, worst first, with DSM's words when [texts] has them. */
suspend fun DsmClient.securityChecks(texts: SecurityTexts?): List<ScanCheck> =
    checksOf(call(SCAN_STATUS, "rule_get", 1, mapOf("items" to ALL_CHECKS)), texts?.strings.orEmpty())

/** The addresses Auto Block keeps out, newest first. */
suspend fun DsmClient.blockedAddresses(): List<BlockedAddress> =
    blockedOf(call(AUTO_BLOCK_RULES, "list", 1, mapOf("offset" to 0, "limit" to BLOCKED_LIMIT, "type" to DENY)))

/** Takes [ip] off Auto Block's block list: it may try to sign in again. */
suspend fun DsmClient.unblock(ip: String) {
    call(AUTO_BLOCK_RULES, "delete", 1, mapOf("type" to DENY, "ip" to listOf(ip)))
}

/** Saves Auto Block's rule: on or off, how many failed sign-ins within how many minutes, and when a block ends. */
suspend fun DsmClient.saveAutoBlock(rule: AutoBlock) {
    call(AUTO_BLOCK, "set", 1, autoBlockParams(rule))
}

/** The addresses Auto Block never blocks, newest first. */
suspend fun DsmClient.allowedAddresses(): List<BlockedAddress> =
    blockedOf(call(AUTO_BLOCK_RULES, "list", 1, mapOf("offset" to 0, "limit" to BLOCKED_LIMIT, "type" to ALLOW)))

/**
 * Puts [ip] on Auto Block's allow list (never blocked) or on its block list for [days] days (0: until
 * removed). DSM's page sends the same, and replaces a rule the address already has.
 */
suspend fun DsmClient.addAutoBlockRule(ip: String, allow: Boolean, days: Int = 0) {
    call(AUTO_BLOCK_RULES, "create", 1, autoBlockRuleParams(ip, allow, days))
}

/** Takes [ip] off Auto Block's allow list: it may be blocked again. */
suspend fun DsmClient.disallow(ip: String) {
    call(AUTO_BLOCK_RULES, "delete", 1, mapOf("type" to ALLOW, "ip" to listOf(ip)))
}

/** `AutoBlock set`, with the names of DSM's Security page. */
internal fun autoBlockParams(rule: AutoBlock): Map<String, Any> = mapOf(
    "enable" to rule.enabled,
    "attempts" to rule.attempts,
    "within_mins" to rule.withinMinutes,
    "enable_expire" to rule.expires,
    "expire_day" to rule.expireDays,
)

/** `AutoBlock.Rules create` of one address. */
internal fun autoBlockRuleParams(ip: String, allow: Boolean, days: Int): Map<String, Any> = mapOf(
    "type" to if (allow) ALLOW else DENY,
    "ip" to listOf(ip.trim()),
    "block_days" to if (allow) 0 else days.coerceAtLeast(0),
    "overwrite" to true,
)

internal fun securityOf(scan: JSONObject?, autoBlock: JSONObject?, blocked: JSONObject?, firewall: JSONObject?): NasSecurity =
    NasSecurity(
        scan = scan?.let(::scanOf),
        autoBlock = autoBlock?.takeIf { it.has("enable") }?.let {
            AutoBlock(
                enabled = it.optBoolean("enable"),
                attempts = it.optInt("attempts"),
                withinMinutes = it.optInt("within_mins"),
                expires = it.optBoolean("enable_expire"),
                expireDays = it.optInt("expire_day"),
            )
        },
        blocked = blocked?.takeIf { it.has("total") }?.optInt("total"),
        firewall = firewall?.takeIf { it.has("enable_firewall") }?.optBoolean("enable_firewall"),
        firewallProfile = firewall?.optString("profile_name").orEmpty(),
    )

/** `system_get`: the scan's state, and a map of categories with their failed checks by severity. */
internal fun scanOf(data: JSONObject): SecurityScan {
    val items = data.optJSONObject("items")
    val categories = items?.keys()?.asSequence().orEmpty()
        .mapNotNull { items?.optJSONObject(it) }
        .map { item ->
            val fail = item.optJSONObject("fail")
            ScanCategory(
                id = item.optString("category"),
                progress = item.optInt("progress"),
                total = item.optInt("total"),
                failed = ScanSeverity.entries.associateWith { fail?.optInt(it.word) ?: 0 }.filterValues { it > 0 },
            )
        }
        .sortedBy { category -> CategoryOrder.indexOf(category.id).takeIf { it >= 0 } ?: CategoryOrder.size }
        .toList()
    return SecurityScan(
        status = data.optString("sysStatus"),
        progress = data.optInt("sysProgress").coerceIn(0, 100),
        lastScan = data.optLong("lastScanTime").takeIf { it > 0 },
        categories = categories,
    )
}

/** The order of Security Advisor's overview. */
private val CategoryOrder = listOf("malware", "systemCheck", "userInfo", "network", "update", "securitySetting")

/**
 * `rule_get`: a map of checks. A check's texts are `<strId>_desc_good`, `<strId>_desc_bad`,
 * `<strId>_desc_running` and `<strId>_purpose`; without them its id becomes readable words.
 */
internal fun checksOf(data: JSONObject, strings: Map<String, String>): List<ScanCheck> {
    val items = data.optJSONObject("items") ?: return emptyList()
    return items.keys().asSequence()
        .mapNotNull { items.optJSONObject(it) }
        .map { item ->
            val id = item.optString("id")
            val status = item.optString("status")
            val text = item.optString("strId").ifEmpty { null }
            val said = when (status) {
                "pass" -> "desc_good"
                "running" -> "desc_running"
                else -> "desc_bad"
            }
            ScanCheck(
                id = id,
                category = item.optString("category"),
                severity = ScanSeverity.of(item.optString("severity")) ?: ScanSeverity.Info,
                status = status,
                text = text?.let { strings["${it}_$said"] }?.let(::securityText) ?: readableCheck(text ?: id),
                purpose = text?.let { strings["${it}_purpose"] }?.let(::securityText).orEmpty(),
            )
        }
        // Problems first, worst first; the checks that passed after them.
        .sortedWith(compareBy<ScanCheck>({ it.passed || !it.severity.problem }, { it.severity.ordinal }, { it.text }))
        .toList()
}

/** `AutoBlock.Rules list`: `ip_info` of addresses with the time they were blocked and when the block ends (0: never). */
internal fun blockedOf(data: JSONObject): List<BlockedAddress> =
    data.optJSONArray("ip_info").objects()
        .mapNotNull { item ->
            val ip = item.optString("ip").ifEmpty { return@mapNotNull null }
            BlockedAddress(
                ip = ip,
                since = item.optLong("record_date").takeIf { it > 0 },
                until = item.optLong("expire_date").takeIf { it > 0 },
            )
        }
        .sortedByDescending { it.since ?: 0 }

/**
 * DSM's texts file: `[section]` lines and `key = "value"` lines. Keys are unique across its
 * sections, so the sections are dropped.
 */
internal fun stringsOf(text: String): Map<String, String> = text.lineSequence()
    .mapNotNull { line -> TextLine.matchEntire(line.trim()) }
    .associate { match -> match.groupValues[1] to match.groupValues[2].replace("\\\"", "\"") }

private val TextLine = Regex("""([A-Za-z0-9_.]+)\s*=\s*"(.*)"""")

/** A text of Security Advisor without its HTML and with DSM's name where it says `_OSNAME_`. */
private fun securityText(text: String): String = plain(text.replace("_OSNAME_", "DSM"))

/** "rule_autoblock_enable" reads "Autoblock enable". */
private fun readableCheck(id: String): String = id.substringAfterLast('.')
    .removePrefix("rule_")
    .replace('_', ' ')
    .trim()
    .replaceFirstChar { it.uppercase() }

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
