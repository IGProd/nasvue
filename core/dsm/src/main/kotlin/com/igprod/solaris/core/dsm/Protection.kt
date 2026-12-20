package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.AccountProtection
import com.igprod.solaris.core.model.DosProtection
import com.igprod.solaris.core.model.LockRule
import com.igprod.solaris.core.model.LockedClient
import org.json.JSONArray
import org.json.JSONObject

/*
 * Security > Protection beside Auto Block, read and saved as DSM's Security page does: Account Protection
 * (SmartBlock), which locks out a client that fails to sign in too often, with its lists of locked accounts and
 * trusted clients, and DoS protection, on or off for each network interface.
 */

private const val SMART_BLOCK = "SYNO.Core.SmartBlock"
private const val UNTRUSTED = "SYNO.Core.SmartBlock.Untrusted"
private const val TRUSTED = "SYNO.Core.SmartBlock.Trusted"
private const val DOS = "SYNO.Core.Security.DoS"
private const val INTERFACES = "SYNO.Core.Network.Interface"

/** DSM's lists of locked clients show 50 a page, newest first; the app reads the first 500. */
private val LockedListParams = mapOf("offset" to 0, "limit" to 500, "sort_by" to "time", "sort_direction" to "DESC")

/** Account Protection's switch and its two rules. */
suspend fun DsmClient.accountProtection(): AccountProtection = accountProtectionOf(call(SMART_BLOCK, "get", 1))

/** Saves Account Protection's switch and rules, the fields of DSM's form. */
suspend fun DsmClient.saveAccountProtection(protection: AccountProtection) {
    call(SMART_BLOCK, "set", 1, accountProtectionParams(protection))
}

/** The accounts locked out on untrusted clients and the trusted clients locked out, newest first. */
suspend fun DsmClient.lockedClients(): List<LockedClient> {
    val (untrusted, trusted) = compound(listOf(DsmCall(UNTRUSTED, "list", 1, LockedListParams), DsmCall(TRUSTED, "list", 1, LockedListParams)))
        .map { it.getOrThrow() }
    return lockedOf(untrusted, trusted)
}

/** Lets [client] sign in again ("Unlock" in DSM's lists). */
suspend fun DsmClient.unlock(client: LockedClient) {
    if (client.trusted) {
        call(TRUSTED, "pardon", 1, mapOf("devices" to listOf(client.id)))
    } else {
        // An account's uid is a number in DSM's answer, and goes back as one.
        call(UNTRUSTED, "pardon", 1, mapOf("users" to listOf(client.id.toLongOrNull() ?: client.id)))
    }
}

/** DoS protection of each network interface DSM lists, as its page asks for them. */
suspend fun DsmClient.dosProtection(): List<DosProtection> {
    val adapters = call(INTERFACES, "list", 1).optJSONArray(LIST_DATA).objects().mapNotNull { it.optString("ifname").ifEmpty { null } }
    if (adapters.isEmpty()) return emptyList()
    return dosOf(call(DOS, "get", 2, mapOf("configs" to adapters.map { mapOf("adapter" to it) })))
}

/** Saves DoS protection of every interface, as DSM's page sends it. */
suspend fun DsmClient.saveDosProtection(all: List<DosProtection>) {
    call(DOS, "set", 2, mapOf("configs" to all.map { mapOf("adapter" to it.adapter, "dos_protect_enable" to it.on) }))
}

internal fun accountProtectionOf(data: JSONObject): AccountProtection = AccountProtection(
    enabled = data.optBoolean("enabled"),
    untrusted = LockRule(data.optInt("untrust_try"), data.optInt("untrust_minute"), data.optInt("untrust_lock")),
    trusted = LockRule(data.optInt("trust_try"), data.optInt("trust_minute"), data.optInt("trust_lock")),
)

internal fun accountProtectionParams(protection: AccountProtection): Map<String, Any> = mapOf(
    "enabled" to protection.enabled,
    "untrust_try" to protection.untrusted.tries,
    "untrust_minute" to protection.untrusted.minutes,
    "untrust_lock" to protection.untrusted.lockMinutes,
    "trust_try" to protection.trusted.tries,
    "trust_minute" to protection.trusted.minutes,
    "trust_lock" to protection.trusted.lockMinutes,
)

/** `Untrusted list` gives `users` (uid), `Trusted list` gives `devices` (id); both with name, time, ip and agent. */
internal fun lockedOf(untrusted: JSONObject, trusted: JSONObject): List<LockedClient> {
    fun locked(item: JSONObject, idKey: String, isTrusted: Boolean): LockedClient? {
        val id = item.opt(idKey)?.toString()?.ifEmpty { null } ?: return null
        return LockedClient(
            id = id,
            name = item.optString("name"),
            since = item.optLong("time").takeIf { it > 0 },
            ip = item.optString("ip"),
            agent = item.optString("agent"),
            trusted = isTrusted,
        )
    }
    val users = untrusted.optJSONArray("users").objects().mapNotNull { locked(it, "uid", isTrusted = false) }
    val devices = trusted.optJSONArray("devices").objects().mapNotNull { locked(it, "id", isTrusted = true) }
    return (users + devices).sortedByDescending { it.since ?: 0 }
}

/** `DoS get` answers a list: `{adapter, dos_protect_enable}` for each interface asked. */
internal fun dosOf(data: JSONObject): List<DosProtection> =
    data.optJSONArray(LIST_DATA).objects().mapNotNull { item ->
        val adapter = item.optString("adapter").ifEmpty { return@mapNotNull null }
        DosProtection(adapter, item.optBoolean("dos_protect_enable"))
    }

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
