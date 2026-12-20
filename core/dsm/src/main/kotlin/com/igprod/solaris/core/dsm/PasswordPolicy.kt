package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.PasswordRules
import org.json.JSONObject

/*
 * Control Panel > User & Group > Advanced > Password settings (SYNO.Core.User.PasswordPolicy), as DSM's own page
 * reads and saves it: the strength rules sit in "strong_password", which DSM's page sends empty to turn them off.
 */

private const val POLICY = "SYNO.Core.User.PasswordPolicy"

/** DSM's password rules. */
suspend fun DsmClient.passwordRules(): PasswordRules = passwordRulesOf(call(POLICY, "get", 1))

/** Saves [rules], every one of them, as DSM's page does. */
suspend fun DsmClient.savePasswordRules(rules: PasswordRules) {
    call(POLICY, "set", 1, passwordPolicyOf(rules))
}

internal fun passwordRulesOf(answer: JSONObject): PasswordRules {
    val strong = answer.optJSONObject("strong_password") ?: JSONObject()
    val defaults = PasswordRules()
    return PasswordRules(
        // DSM's page: the rules are on when DSM answers any of them.
        enabled = strong.length() > 0,
        excludeName = strong.optBoolean("exclude_username"),
        mixedCase = strong.optBoolean("mixed_case"),
        digits = strong.optBoolean("included_numeric_char"),
        specialCharacters = strong.optBoolean("included_special_char"),
        minLengthOn = strong.optBoolean("min_length_enable"),
        minLength = strong.optInt("min_length", defaults.minLength),
        excludeCommon = strong.optBoolean("exclude_common_password"),
        excludeHistory = strong.optBoolean("exclude_history"),
        historyCount = strong.optInt("history_num", defaults.historyCount),
        changeAtFirstSignIn = answer.optBoolean("password_must_change"),
        resetByEmail = answer.optBoolean("enable_reset_passwd_by_email"),
    )
}

/** What "set" takes for [rules]: the strength rules only while they are on, an empty object otherwise. */
internal fun passwordPolicyOf(rules: PasswordRules): Map<String, Any> = mapOf(
    "enable_reset_passwd_by_email" to rules.resetByEmail,
    "password_must_change" to rules.changeAtFirstSignIn,
    "strong_password" to if (!rules.enabled) {
        emptyMap()
    } else {
        mapOf(
            "exclude_username" to rules.excludeName,
            "included_numeric_char" to rules.digits,
            "included_special_char" to rules.specialCharacters,
            "min_length_enable" to rules.minLengthOn,
            "min_length" to rules.minLength,
            "mixed_case" to rules.mixedCase,
            "exclude_common_password" to rules.excludeCommon,
            "exclude_history" to rules.excludeHistory,
            "history_num" to rules.historyCount,
        )
    },
)
