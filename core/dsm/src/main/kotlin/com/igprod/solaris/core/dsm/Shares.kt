package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasShare
import com.igprod.solaris.core.model.ShareCheck
import com.igprod.solaris.core.model.ShareEdit
import com.igprod.solaris.core.model.ShareNote
import org.json.JSONArray
import org.json.JSONObject

/*
 * Control Panel > Shared Folder (SYNO.Core.Share), as DSM's own page calls it: "create" and "set" take
 * the settings in one "shareinfo" object, "set" and "delete" are checked first ("validate_set",
 * "validate_delete"), and DSM's page asks for the account's password again before a folder goes.
 */

private const val SHARE = "SYNO.Core.Share"
private const val PASSWORD_CONFIRM = "SYNO.Core.User.PasswordConfirm"

/** DSM's page waits ten minutes for a deletion: removing a large folder takes a while. */
private const val DELETE_TIMEOUT_MS = 600_000

/** Creating a folder or changing one can make DSM restart file services: its page waits six minutes. */
private const val SET_TIMEOUT_MS = 360_000

/** What the list asks for besides name, volume and description: the "additional" DSM's page asks for. */
private val Details = listOf(
    "hidden", "encryption", "recyclebin", "share_quota", "enable_share_cow", "enable_share_compress",
    "is_force_readonly", "is_share_moving", "is_applying_settings", "is_usb_share", "support_snapshot",
)

/** DSM's "encryption" of a folder: 1 while it is locked, 2 once its key is given. */
private const val ENCRYPTION_LOCKED = 1

/** Quota states in which DSM counts the folder's size ("v1", "v2"); others say it cannot. */
private val CountedQuota = setOf("v1", "v2")

/** The NAS's shared folders, by name. */
suspend fun DsmClient.shares(): List<NasShare> =
    sharesOf(call(SHARE, "list", 1, mapOf("shareType" to "all", "additional" to Details)).optJSONArray("shares"))

/** Makes a new shared folder. */
suspend fun DsmClient.createShare(edit: ShareEdit) {
    call(SHARE, "create", 1, mapOf("name" to edit.name, "shareinfo" to createInfo(edit)), SET_TIMEOUT_MS)
}

/** What DSM says about changing [share] to [edit]: why it refuses, what the change also does. */
suspend fun DsmClient.checkShareChange(share: NasShare, edit: ShareEdit): ShareCheck = checked {
    val answer = call(SHARE, "validate_set", 1, mapOf("name" to edit.name, "shareinfo" to changeInfo(share, edit)))
    ShareCheck(
        blocking = feasibilityOf(answer.optJSONObject("hard"), "hard"),
        warnings = notesOf(answer) + feasibilityOf(answer.optJSONObject("soft"), "soft"),
    )
}

/** Changes [share] to [edit]. A new name renames it. */
suspend fun DsmClient.saveShare(share: NasShare, edit: ShareEdit) {
    call(SHARE, "set", 1, mapOf("name" to edit.name, "shareinfo" to changeInfo(share, edit)), SET_TIMEOUT_MS)
}

/** What DSM says about deleting [name]: why it refuses (packages, user homes, FTP), what goes with it. */
suspend fun DsmClient.checkShareDelete(name: String): ShareCheck = checked {
    val answer = call(SHARE, "validate_delete", 1, mapOf("name" to listOf(name)))
    ShareCheck(
        blocking = feasibilityOf(answer.optJSONObject("hard"), "hard"),
        warnings = notesOf(answer) + feasibilityOf(answer.optJSONObject("soft"), "soft"),
    )
}

/**
 * Checks the account's [password] with DSM, as DSM's page does before a shared folder is deleted. The
 * password goes sealed with DSM's own encryption.
 */
suspend fun DsmClient.confirmPassword(password: String) {
    call(PASSWORD_CONFIRM, "auth", 2, sealed(PASSWORD_CONFIRM, mapOf("password" to password)))
}

/** Deletes shared folder [name] and every file in it. */
suspend fun DsmClient.deleteShare(name: String) {
    call(SHARE, "delete", 1, mapOf("name" to listOf(name)), DELETE_TIMEOUT_MS)
}

private const val CRYPTO = "SYNO.Core.Share.Crypto"

/** DSM's answer when an encrypted folder's password (its key) is wrong. */
const val WRONG_SHARE_KEY = 3308

/**
 * Shared Folder > Encryption > Mount: unlocks encrypted folder [name] with its [password], which goes sealed with
 * DSM's own encryption, as DSM's page sends it. A wrong one fails with [WRONG_SHARE_KEY].
 */
suspend fun DsmClient.unlockShare(name: String, password: String) {
    call(CRYPTO, "decrypt", 1, mapOf("name" to name) + sealed(CRYPTO, mapOf("password" to password)), SET_TIMEOUT_MS)
}

/** What DSM says before it locks [name] (Encryption > Unmount): why it refuses, the services it pauses meanwhile. */
suspend fun DsmClient.checkShareLock(name: String): ShareCheck = checked {
    val answer = call(CRYPTO, "validate_encrypt", 1, mapOf("name" to name))
    ShareCheck(
        blocking = feasibilityOf(answer.optJSONObject("hard"), "hard"),
        warnings = notesOf(answer) + feasibilityOf(answer.optJSONObject("soft"), "soft"),
    )
}

/** Locks encrypted folder [name]: its files stay out of reach until it is unlocked with its password. */
suspend fun DsmClient.lockShare(name: String) {
    call(CRYPTO, "encrypt", 1, mapOf("name" to name), SET_TIMEOUT_MS)
}

private const val RECYCLE_BIN = "SYNO.Core.RecycleBin"

/**
 * Empties the recycle bin of shared folder [name], as Shared Folder > Action > Empty Recycle Bin does. Not for
 * "homes": DSM's page empties the bins of the homes one user at a time.
 */
suspend fun DsmClient.emptyRecycleBin(name: String) {
    call(RECYCLE_BIN, "start", 1, mapOf("id" to name))
}

/** A check's answer; a refusal that gives its reasons becomes [ShareCheck.blocking]. */
private suspend fun checked(block: suspend () -> ShareCheck): ShareCheck = try {
    block()
} catch (error: DsmError.Api) {
    val reasons = error.details?.let { runCatching { notesOf(JSONObject(it)) }.getOrNull() }.orEmpty()
    if (reasons.isEmpty()) throw error
    ShareCheck(blocking = reasons)
}

internal fun sharesOf(array: JSONArray?): List<NasShare> = array.objects().mapNotNull { item ->
    val name = item.optString("name").ifEmpty { return@mapNotNull null }
    val encryption = item.optInt("encryption")
    val quotaKnown = item.has("share_quota_status") || item.has("quota_value")
    NasShare(
        name = name,
        description = item.optString("desc"),
        volume = item.optString("vol_path"),
        hidden = item.optBoolean("hidden"),
        hideUnreadable = item.optBoolean("hide_unreadable"),
        recycleBin = item.optBoolean("enable_recycle_bin"),
        recycleBinAdminOnly = item.optBoolean("recycle_bin_admin_only"),
        encrypted = encryption != 0,
        locked = encryption == ENCRYPTION_LOCKED,
        checksum = if (item.has("enable_share_cow")) item.optBoolean("enable_share_cow") else null,
        compression = if (item.has("enable_share_compress")) item.optBoolean("enable_share_compress") else null,
        quotaMb = if (quotaKnown) item.optLong("quota_value").coerceAtLeast(0) else null,
        usedMb = if (item.optString("share_quota_status") in CountedQuota && item.has("share_quota_used")) item.optLong("share_quota_used") else null,
        busy = item.optBoolean("is_share_moving") || item.optBoolean("is_applying_settings"),
        external = item.optBoolean("is_usb_share"),
        readOnly = item.optBoolean("is_force_readonly"),
        // DSM's page offers snapshots where DSM supports them, unless the folder's volume crashed.
        snapshots = item.optBoolean("support_snapshot") && !item.optBoolean("volume_crashed"),
    )
}.sortedBy { it.name.lowercase() }

/** A new folder's "shareinfo": every setting, as DSM's page sends it ("name_org" is empty for a new one). */
internal fun createInfo(edit: ShareEdit): Map<String, Any> = buildMap {
    put("name", edit.name)
    put("vol_path", edit.volume)
    put("desc", edit.description)
    put("hidden", edit.hidden)
    put("hide_unreadable", edit.hideUnreadable)
    put("enable_recycle_bin", edit.recycleBin)
    // DSM refuses an admin-only recycle bin that is off (error 3300).
    put("recycle_bin_admin_only", edit.recycleBin && edit.recycleBinAdminOnly)
    edit.checksum?.let { put("enable_share_cow", it) }
    edit.compression?.let { put("enable_share_compress", it) }
    edit.quotaMb?.let { put("share_quota", it.coerceAtLeast(0)) }
    put("name_org", "")
}

/**
 * A change's "shareinfo", as DSM's page sends it: name, volume and description always ("name_org" is
 * the name before), the rest only when it changes, so settings this page does not show stay as they are.
 */
internal fun changeInfo(share: NasShare, edit: ShareEdit): Map<String, Any> = buildMap {
    put("name", edit.name)
    put("vol_path", share.volume)
    put("desc", edit.description)
    if (edit.hidden != share.hidden) put("hidden", edit.hidden)
    if (edit.hideUnreadable != share.hideUnreadable) put("hide_unreadable", edit.hideUnreadable)
    val adminOnly = edit.recycleBin && edit.recycleBinAdminOnly
    if (edit.recycleBin != share.recycleBin || adminOnly != share.recycleBinAdminOnly) {
        put("enable_recycle_bin", edit.recycleBin)
        put("recycle_bin_admin_only", adminOnly)
    }
    edit.checksum?.takeIf { it != share.checksum }?.let { put("enable_share_cow", it) }
    edit.compression?.takeIf { it != share.compression }?.let { put("enable_share_compress", it) }
    edit.quotaMb?.takeIf { it != share.quotaMb }?.let { put("share_quota", it.coerceAtLeast(0)) }
    put("name_org", share.name)
}

/** DSM's "warning_…" reasons in [json], each with the names it gives (packages, services, folders). */
internal fun notesOf(json: JSONObject): List<ShareNote> =
    json.keys().asSequence().filter { it.startsWith("warning_") }.sorted()
        .map { kind -> ShareNote(kind, namesOf(json.opt(kind)).distinct()) }
        .toList()

/** DSM's feasibility checks ("hard": DSM refuses; "soft": it warns), one note per folder. */
internal fun feasibilityOf(json: JSONObject?, kind: String): List<ShareNote> =
    json?.keys()?.asSequence()?.sorted()?.map { folder -> ShareNote(kind, listOf(folder) + namesOf(json.opt(folder))) }?.toList().orEmpty()

/** The names in one of DSM's reasons: a name, a list of them, or objects that carry them. */
private fun namesOf(value: Any?): List<String> = when (value) {
    is JSONArray -> (0 until value.length()).flatMap { namesOf(value.opt(it)) }
    is JSONObject -> namesOf(value.opt("services")).ifEmpty {
        value.keys().asSequence().toList().sorted().flatMap { key -> namesOf(value.opt(key)) }
    }
    is String -> listOf(value).filter(String::isNotBlank)
    is Number -> listOf(value.toString())
    else -> emptyList()
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
