package com.igprod.solaris.core.model

/**
 * A DSM account of the NAS. [disabled] when DSM keeps it from signing in; [expires] is the day it
 * stops working, as DSM writes it.
 */
data class NasUser(
    val name: String,
    val description: String = "",
    val email: String = "",
    val disabled: Boolean = false,
    val expires: String? = null,
)

/**
 * The signed-in account as DSM's Personal page shows it. [description] is what DSM calls its full
 * name. [editable] false: DSM keeps its details itself (a domain or LDAP account).
 * [canChangePassword] false: the administrator does not let it change its password. [twoStep] is
 * 2-step verification, [twoStepRequired] when the administrator asks it of this account.
 * [passwordChanged] is the day the password last changed, as days since 1 Jan 1970; null when unknown.
 */
data class PersonalAccount(
    val name: String,
    val description: String = "",
    val email: String = "",
    val editable: Boolean = true,
    val canChangePassword: Boolean = true,
    val twoStep: Boolean = false,
    val twoStepRequired: Boolean = false,
    val passwordChanged: Long? = null,
)

/**
 * The signed-in account's room on a volume, or on a shared folder when DSM keeps quotas per folder, as Personal >
 * Quota shows it. [name] is the volume's DSM name ("1", or "X1" on an expansion unit) or the shared folder's name
 * ([share]). Sizes in MB: [limit] 0 means no limit; null when DSM does not keep or count it there.
 */
data class PersonalQuota(val name: String, val share: Boolean, val limit: Double?, val used: Double?)

/** A DSM group; [system] for the groups DSM keeps for itself (administrators, users, http). */
data class NasGroup(val name: String, val description: String = "", val system: Boolean = false)

/** What an account or group may do in a shared folder, as Control Panel sets it. */
enum class ShareRight { None, ReadOnly, ReadWrite, Deny }

/** A shared folder in the permissions of an account or group; [custom] when an ACL there says more than [right]. */
data class ShareGrant(val share: String, val right: ShareRight, val custom: Boolean = false)
