package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.PersonalAccount
import com.igprod.solaris.core.model.PersonalQuota
import org.json.JSONArray
import org.json.JSONObject

/*
 * DSM's user menu > Personal > Account, through the calls its own page makes: the signed-in account,
 * its description and e-mail, and its password, which DSM changes only with the current one. Any
 * account may use it, administrator or not. Passwords go sealed with DSM's own encryption.
 */

private const val NORMAL_USER = "SYNO.Core.NormalUser"
private const val PERSONAL_SETTINGS = "SYNO.Core.PersonalSettings"

/** The signed-in account. */
suspend fun DsmClient.personalAccount(): PersonalAccount = personalAccountOf(call(NORMAL_USER, "get", 1))

/** Saves the description and e-mail of the signed-in account. */
suspend fun DsmClient.savePersonalAccount(description: String, email: String) {
    call(NORMAL_USER, "set", 2, mapOf("fullname" to description, "email" to email))
}

/** Changes the signed-in account's password; DSM refuses it when [current] is wrong or [new] breaks its rules. */
suspend fun DsmClient.changeOwnPassword(current: String, new: String) {
    call(NORMAL_USER, "set", 2, sealed(NORMAL_USER, mapOf("old_password" to current, "password" to new)))
}

/**
 * The account's quotas, as Personal > Quota lists them: its table reads `items`, with each volume's shared folders
 * under `children` when DSM keeps quotas per folder.
 */
suspend fun DsmClient.personalQuota(): List<PersonalQuota> = personalQuotaOf(call(PERSONAL_SETTINGS, "quota", 1))

internal fun personalQuotaOf(data: JSONObject): List<PersonalQuota> = quotaRows(data.optJSONArray("items"))

private fun quotaRows(array: JSONArray?): List<PersonalQuota> {
    if (array == null) return emptyList()
    return (0 until array.length()).mapNotNull { array.optJSONObject(it) }.flatMap { row ->
        val name = row.optString("name")
        val quota = PersonalQuota(
            name = name.removePrefix("share:"),
            share = name.startsWith("share:"),
            limit = megabytesOf(row.opt("quota")),
            used = megabytesOf(row.opt("used")),
        )
        listOf(quota) + quotaRows(row.optJSONArray("children"))
    }
}

/** A size in MB, or null for DSM's "NotSupport", "-" or nothing. */
private fun megabytesOf(value: Any?): Double? = when (value) {
    is Number -> value.toDouble()
    is String -> value.toDoubleOrNull()
    else -> null
}

internal fun personalAccountOf(data: JSONObject): PersonalAccount = PersonalAccount(
    name = data.optString("username"),
    description = data.optString("fullname"),
    email = data.optString("email"),
    editable = data.optBoolean("editable", true),
    canChangePassword = !data.optBoolean("disallowchpasswd", false),
    twoStep = data.optBoolean("OTP_enable", false),
    twoStepRequired = data.optBoolean("OTP_enforced", false),
    passwordChanged = data.optLong("password_last_change", 0L).takeIf { it > 0 },
)
