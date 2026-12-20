package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.SessionRules
import com.igprod.solaris.core.model.SignInSettings
import com.igprod.solaris.core.model.TwoFactorMember
import com.igprod.solaris.core.model.TwoFactorScope
import org.json.JSONObject

/*
 * Control Panel > Security, as DSM's own pages read and save it: Account > 2-factor authentication
 * (SYNO.Core.OTP.EnforcePolicy), adaptive MFA for administrators (SYNO.SecureSignIn.AMFA.Policy, with the Secure SignIn
 * package) and Security > Security's session rules (SYNO.Core.Security.DSM). None of these restart DSM's web server.
 */

internal const val TWO_FACTOR = "SYNO.Core.OTP.EnforcePolicy"
private const val ADAPTIVE = "SYNO.SecureSignIn.AMFA.Policy"
private const val SESSION = "SYNO.Core.Security.DSM"
private const val MAIL = "SYNO.Core.Notification.Mail.Conf"
private const val OTP = "SYNO.Core.OTP"
private const val USERS = "local_user"
private const val GROUPS = "local_group"

/** A home NAS has far fewer accounts: DSM's page reads them 20 at a time. */
private const val MEMBERS_LIMIT = 1000

/** DSM's sign-in settings in one request; what DSM does not answer stays null. */
suspend fun DsmClient.signInSettings(): SignInSettings {
    val (enforce, adaptive, session, mail, otp) = compound(
        listOf(
            DsmCall(TWO_FACTOR, "get", 1),
            DsmCall(ADAPTIVE, "get", 1),
            DsmCall(SESSION, "get", 6),
            DsmCall(MAIL, "get", 1),
            DsmCall(OTP, "get_one", 2),
        ),
    )
    return signInSettingsOf(enforce.getOrNull(), adaptive.getOrNull(), session.getOrNull(), mail.getOrNull(), otp.getOrNull())
}

/** Who must sign in with a second step. DSM's page sends "none" with its switch off. */
suspend fun DsmClient.saveTwoFactorScope(scope: TwoFactorScope) {
    call(TWO_FACTOR, "set", 1, mapOf("enable_otp_enforcement" to (scope != TwoFactorScope.Nobody), "otp_enforce_option" to enforceOptionOf(scope)))
}

/** The local accounts, then the local groups, of DSM's list for [TwoFactorScope.Chosen]. */
suspend fun DsmClient.twoFactorMembers(): List<TwoFactorMember> =
    membersOf(call(TWO_FACTOR, "list", 1, memberParams(USERS)), group = false) +
        membersOf(call(TWO_FACTOR, "list", 1, memberParams(GROUPS)), group = true)

/** Whether [member] must use a second step, saved alone as DSM's list saves what changed. */
suspend fun DsmClient.saveTwoFactorMember(member: TwoFactorMember, enforced: Boolean) {
    call(
        TWO_FACTOR,
        "custom_set",
        1,
        mapOf("type" to if (member.group) GROUPS else USERS, "settings" to listOf(mapOf("id" to member.id, "is_enforced" to enforced))),
    )
}

/** Adaptive MFA for the administrators group, on or off: DSM's page offers nothing else. */
suspend fun DsmClient.saveAdaptiveMfa(on: Boolean) {
    call(ADAPTIVE, "set", 1, mapOf("type" to if (on) "admin" else "none"))
}

/** Saves [rules], every one of them, as DSM's page does. */
suspend fun DsmClient.saveSessionRules(rules: SessionRules) {
    call(SESSION, "set", 6, sessionParamsOf(rules))
}

private fun memberParams(type: String): Map<String, Any> = mapOf("offset" to 0, "limit" to MEMBERS_LIMIT, "type" to type)

internal fun signInSettingsOf(
    enforce: JSONObject?,
    adaptive: JSONObject?,
    session: JSONObject?,
    mail: JSONObject?,
    otp: JSONObject?,
): SignInSettings = SignInSettings(
    twoFactor = enforce?.let { scopeOf(it.optString("otp_enforce_option")) },
    adaptiveMfa = adaptive?.let { it.optString("type") == "admin" },
    session = session?.let(::sessionRulesOf),
    mailOn = mail?.takeIf { it.has("enable_mail") }?.optBoolean("enable_mail"),
    ownTwoFactor = otp?.takeIf { it.has("otp_set") }?.optBoolean("otp_set"),
)

internal fun scopeOf(option: String): TwoFactorScope = when (option) {
    "admin" -> TwoFactorScope.Admins
    "user" -> TwoFactorScope.Everyone
    "custom" -> TwoFactorScope.Chosen
    else -> TwoFactorScope.Nobody
}

internal fun enforceOptionOf(scope: TwoFactorScope): String = when (scope) {
    TwoFactorScope.Nobody -> "none"
    TwoFactorScope.Admins -> "admin"
    TwoFactorScope.Everyone -> "user"
    TwoFactorScope.Chosen -> "custom"
}

internal fun membersOf(answer: JSONObject, group: Boolean): List<TwoFactorMember> {
    val items = answer.optJSONArray("data") ?: return emptyList()
    return (0 until items.length()).mapNotNull { items.optJSONObject(it) }.map { item ->
        TwoFactorMember(item.optString("id"), item.optString("name"), item.optString("desc"), group, item.optBoolean("is_enforced"))
    }
}

internal fun sessionRulesOf(data: JSONObject): SessionRules {
    val defaults = SessionRules()
    return SessionRules(
        logoutMinutes = data.optInt("timeout", defaults.logoutMinutes),
        staySignedIn = data.optBoolean("allow_stay_signed_in_option", defaults.staySignedIn),
        trustDevices = data.optBoolean("allow_trust_device_2fa_option", defaults.trustDevices),
        lostDevice = data.optBoolean("allow_2fa_device_lost_option", defaults.lostDevice),
        skipIpCheck = data.optBoolean("skip_ip_checking", defaults.skipIpCheck),
        csrf = data.optBoolean("enable_csrf_protection", defaults.csrf),
        csp = data.optBoolean("csp_header_option", defaults.csp),
        clearOnRestart = data.optBoolean("restart_clean_session", defaults.clearOnRestart),
    )
}

internal fun sessionParamsOf(rules: SessionRules): Map<String, Any> = mapOf(
    "timeout" to rules.logoutMinutes,
    "allow_stay_signed_in_option" to rules.staySignedIn,
    "allow_trust_device_2fa_option" to rules.trustDevices,
    "allow_2fa_device_lost_option" to rules.lostDevice,
    "skip_ip_checking" to rules.skipIpCheck,
    "enable_csrf_protection" to rules.csrf,
    "csp_header_option" to rules.csp,
    "restart_clean_session" to rules.clearOnRestart,
)
