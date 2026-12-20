package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasGroup
import com.igprod.solaris.core.model.NasUser
import com.igprod.solaris.core.model.ShareGrant
import com.igprod.solaris.core.model.ShareRight
import org.json.JSONArray
import org.json.JSONObject

/*
 * Users and groups of Control Panel, through the calls its own pages make: the local accounts and
 * groups, creating, editing and deleting them, who is in which group, and what each account or
 * group may do in each shared folder. Passwords go sealed with DSM's own encryption.
 */

private const val USER = "SYNO.Core.User"
private const val GROUP = "SYNO.Core.Group"
private const val MEMBER = "SYNO.Core.Group.Member"
private const val PERMISSION = "SYNO.Core.Share.Permission"

/** The groups DSM keeps for itself: they cannot be renamed or deleted. */
private val SystemGroups = setOf("administrators", "users", "http")

/** Every kind of shared folder, as Control Panel asks for them. */
private val ShareTypes = listOf("dec", "local", "usb", "sata", "cluster", "c2", "cold_storage", "worm")

/** The local accounts, by name. */
suspend fun DsmClient.users(): List<NasUser> = usersOf(
    call(
        USER,
        "list",
        1,
        mapOf(
            "offset" to 0,
            "limit" to -1,
            "sort_by" to "name",
            "sort_direction" to "ASC",
            "type" to "local",
            "additional" to listOf("email", "description", "expired"),
        ),
    ).optJSONArray("users"),
)

/** The local groups, by name. */
suspend fun DsmClient.groups(): List<NasGroup> = groupsOf(
    call(GROUP, "list", 1, mapOf("offset" to 0, "limit" to -1, "name_only" to false, "type" to "local")).optJSONArray("groups"),
)

/** The accounts in [group]. */
suspend fun DsmClient.groupMembers(group: String): List<String> = namesOf(
    call(MEMBER, "list", 1, mapOf("group" to group, "ingroup" to true, "offset" to 0, "limit" to -1)).optJSONArray("users"),
)

/** The groups [user] is in, from one request that reads every group's members. */
suspend fun DsmClient.groupsOfUser(user: String, groups: List<NasGroup>): Set<String> {
    val answers = compound(groups.map { DsmCall(MEMBER, "list", 1, mapOf("group" to it.name, "ingroup" to true, "offset" to 0, "limit" to -1)) })
    return groups.zip(answers)
        .filter { (_, answer) -> user in namesOf(answer.getOrNull()?.optJSONArray("users")) }
        .mapTo(mutableSetOf()) { it.first.name }
}

/** Puts [add] in [group] and takes [remove] out of it. */
suspend fun DsmClient.changeMembers(group: String, add: List<String>, remove: List<String>) {
    call(MEMBER, "change", 1, mapOf("group" to group, "add_member" to add, "remove_member" to remove))
}

/** A new local account, in the group "users" as DSM does it; DSM's password rules apply. */
suspend fun DsmClient.createUser(name: String, password: String, description: String, email: String) {
    val params = mapOf<String, Any?>(
        "name" to name,
        "description" to description,
        "email" to email,
        "expired" to "normal",
        "cannot_chg_passwd" to false,
        "passwd_never_expire" to true,
        "notify_by_email" to false,
        "send_password" to false,
    )
    call(USER, "create", 1, params + sealed(USER, mapOf("password" to password)))
}

/**
 * Saves [user] as it is now: its description, e-mail and whether it may sign in. [password], when
 * given, replaces its password. The values DSM shows are sent back, so nothing else changes.
 */
suspend fun DsmClient.saveUser(user: NasUser, password: String? = null) {
    val params = mapOf<String, Any?>(
        "name" to user.name,
        "description" to user.description,
        "email" to user.email,
        "expired" to if (user.disabled) "now" else user.expires ?: "normal",
    )
    call(USER, "set", 1, params + (password?.let { sealed(USER, mapOf("password" to it)) } ?: emptyMap()))
}

suspend fun DsmClient.deleteUser(name: String) {
    inOlderFormOnRefusal(name, listOf(name)) { value -> call(USER, "delete", 1, mapOf("name" to value)) }
}

suspend fun DsmClient.createGroup(name: String, description: String) {
    call(GROUP, "create", 1, mapOf("name" to name, "description" to description))
}

suspend fun DsmClient.saveGroup(name: String, description: String) {
    call(GROUP, "set", 1, mapOf("name" to name, "description" to description))
}

suspend fun DsmClient.deleteGroup(name: String) {
    inOlderFormOnRefusal(listOf(name), name) { value -> call(GROUP, "delete", 1, mapOf("name" to value)) }
}

/** What the account or group [name] may do in each shared folder. */
suspend fun DsmClient.shareGrants(name: String, group: Boolean): List<ShareGrant> {
    val params = mapOf(
        "name" to name,
        "user_group_type" to if (group) "local_group" else "local_user",
        "share_type" to ShareTypes,
        "additional" to listOf("hidden", "encryption", "is_aclmode"),
    )
    val data = try {
        call(PERMISSION, "list_by_group", 1, params)
    } catch (e: DsmError.Api) {
        // Older DSM reads an account's folders with list_by_user.
        if (group) throw e
        call(PERMISSION, "list_by_user", 1, params)
    }
    return grantsOf(data.optJSONArray("shares"))
}

/** Gives the account or group [name] the right of [grant] in its shared folder. */
suspend fun DsmClient.setShareGrant(name: String, group: Boolean, grant: ShareGrant) {
    call(
        PERMISSION,
        "set_by_user_group",
        1,
        mapOf(
            "name" to name,
            "user_group_type" to if (group) "local_group" else "local_user",
            "permissions" to listOf(
                mapOf(
                    "name" to grant.share,
                    "is_readonly" to (grant.right == ShareRight.ReadOnly),
                    "is_writable" to (grant.right == ShareRight.ReadWrite),
                    "is_deny" to (grant.right == ShareRight.Deny),
                    "is_custom" to grant.custom,
                ),
            ),
        ),
    )
}

internal fun usersOf(array: JSONArray?): List<NasUser> = array.objects().mapNotNull { item ->
    val name = item.optString("name").ifEmpty { return@mapNotNull null }
    val expired = item.optString("expired")
    NasUser(
        name = name,
        description = item.optString("description"),
        email = item.optString("email"),
        disabled = expired == "now",
        expires = expired.takeIf { it.isNotBlank() && it != "now" && it != "normal" },
    )
}

internal fun groupsOf(array: JSONArray?): List<NasGroup> = array.objects().mapNotNull { item ->
    val name = item.optString("name").ifEmpty { return@mapNotNull null }
    NasGroup(name, item.optString("description"), system = name in SystemGroups)
}

internal fun grantsOf(array: JSONArray?): List<ShareGrant> = array.objects().mapNotNull { item ->
    val share = item.optString("name").ifEmpty { return@mapNotNull null }
    val right = when {
        item.optBoolean("is_deny") -> ShareRight.Deny
        item.optBoolean("is_writable") -> ShareRight.ReadWrite
        item.optBoolean("is_readonly") -> ShareRight.ReadOnly
        else -> ShareRight.None
    }
    ShareGrant(share, right, custom = item.optBoolean("is_custom"))
}

private fun namesOf(array: JSONArray?): List<String> = array.objects().mapNotNull { it.optString("name").ifEmpty { null } }

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
