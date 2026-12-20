package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.DsmUpdate
import com.igprod.solaris.core.model.DsmUpdateCheck
import com.igprod.solaris.core.model.DsmUpdateOffer
import com.igprod.solaris.core.model.DsmUpdatePatch
import com.igprod.solaris.core.model.DsmUpdateRestart
import com.igprod.solaris.core.model.DsmUpdateStage
import org.json.JSONArray
import org.json.JSONObject

/*
 * DSM Update (Control Panel > Update & Restore > DSM Update), as DSM's own page runs it (admin_center.js, DSM 7.4):
 * - SYNO.Core.Upgrade.Server check (v3 with need_auto_smallupdate and need_promotion) says what Synology offers:
 *   `update`, an Update of this DSM version, and `promotion`, a newer version;
 * - SYNO.Core.Upgrade basic_status says where DSM is: none, downloading, ready_upgrade (downloaded, its patch_info),
 *   upgrading, or system_busy (with its reason and require_volume_size);
 * - SYNO.Core.Upgrade.Server.Download start v2 (target "update" or "promotion"), progress v2, cancel v1;
 * - right before its confirm: SYNO.Core.Upgrade status v1 (feasibility_check: hard and soft checks),
 *   check_having_upgradeable_drives v1 (true when drive firmware comes too: the NAS then restarts at once) and, for a
 *   new DSM version, SYNO.Core.Upgrade.PreCheck start v2 (DSM's note and the EULA);
 * - SYNO.Core.Upgrade start v1 (force, type "server") installs what was downloaded.
 */

private const val UPGRADE = "SYNO.Core.Upgrade"
private const val DOWNLOAD = "SYNO.Core.Upgrade.Server.Download"
private const val PRECHECK = "SYNO.Core.Upgrade.PreCheck"

/** basic_status's reason when DSM lacks room on a volume for the update. */
private const val NO_SPACE = "no enough volume space."

/** What Synology offers this NAS now (DSM asks Synology's update server). */
suspend fun DsmClient.dsmUpdateOffer(): DsmUpdateOffer = offerOf(updateCheck())

/** Where DSM's update is; [offer] names what is available while DSM has nothing on the way. */
suspend fun DsmClient.dsmUpdate(offer: DsmUpdateOffer): DsmUpdate {
    val status = call(UPGRADE, "basic_status", 1)
    val progress = if (status.optString("status") == "downloading") {
        answerOrNull { call(DOWNLOAD, "progress", 2, mapOf("need_download_target" to true)) }
    } else {
        null
    }
    return dsmUpdateOf(status, progress, offer)
}

/** Downloads what Synology offers for [target] ("update" or "promotion"); DSM keeps it until it is installed. */
suspend fun DsmClient.downloadDsmUpdate(target: String) {
    // DSM's page asks for the small updates too when it downloads an Update, not with a new version.
    val params = if (target == "update") mapOf("target" to target, "need_auto_smallupdate" to true) else mapOf("target" to target)
    call(DOWNLOAD, "start", 2, params)
}

/** Stops the download on its way; DSM drops what it fetched. */
suspend fun DsmClient.stopDsmUpdateDownload() {
    call(DOWNLOAD, "cancel", 1)
}

/**
 * What DSM says before it installs the downloaded [patch], asked the way its page asks right before its confirm.
 * Throws when DSM's pre-check of a new version fails, as DSM's page then stops with that error.
 */
suspend fun DsmClient.checkDsmUpdate(patch: DsmUpdatePatch?): DsmUpdateCheck {
    val feasibility = DsmCall(UPGRADE, "status", 1, mapOf("feasibility_check" to true))
    val drives = patch?.let {
        DsmCall(UPGRADE, "check_having_upgradeable_drives", 1, mapOf("upgrade_to" to mapOf("base" to it.build, "nano" to it.nano)))
    }
    // DSM's page writes its language here; the app speaks English.
    val precheck = if (patch == null || patch.newVersion) DsmCall(PRECHECK, "start", 2, mapOf("lang" to "enu", "type" to "server")) else null
    val calls = listOfNotNull(feasibility, drives, precheck)
    val answers = calls.zip(compound(calls)).toMap()
    val prechecked = precheck?.let { answers.getValue(it) }
    prechecked?.exceptionOrNull()?.let { if (it !is DsmError.Unsupported) throw it }
    return updateCheckOf(
        answers.getValue(feasibility).getOrNull(),
        drives?.let { answers.getValue(it).getOrNull() },
        prechecked?.getOrNull(),
        patch,
    )
}

/** Installs the update DSM downloaded. DSM then stops answering while it installs and restarts what it must. */
suspend fun DsmClient.installDsmUpdate() {
    call(UPGRADE, "start", 1, mapOf("force" to true, "type" to "server"))
}

/** DSM's answer, or null when DSM refuses it or lacks it. */
private suspend fun answerOrNull(block: suspend () -> JSONObject): JSONObject? = try {
    block()
} catch (_: DsmError.Api) {
    null
} catch (_: DsmError.NotAllowed) {
    null
} catch (_: DsmError.Unsupported) {
    null
}

/** What the update check offers: `update` and `promotion`, each with its version when available. */
internal fun offerOf(check: JSONObject): DsmUpdateOffer {
    fun version(key: String): String? = check.optJSONObject(key)
        ?.takeIf { it.optBoolean("available") }
        ?.let { it.optString("version").ifBlank { "DSM" } }
    return DsmUpdateOffer(update = version("update"), promotion = version("promotion"))
}

internal fun dsmUpdateOf(status: JSONObject, progress: JSONObject?, offer: DsmUpdateOffer): DsmUpdate {
    val target = status.optString("target").ifBlank { progress?.optString("target").orEmpty() }
    val version = when (target) {
        "promotion" -> offer.promotion
        "update" -> offer.update
        else -> null
    } ?: offer.next
    return when (status.optString("status")) {
        "downloading" -> if (progress?.optString("status") == "failed") {
            DsmUpdate(DsmUpdateStage.Available, version, failed = true)
        } else {
            DsmUpdate(DsmUpdateStage.Downloading, version, percent = progress?.optInt("percent")?.coerceIn(0, 100) ?: 0)
        }
        "ready_upgrade" -> DsmUpdate(DsmUpdateStage.Downloaded, version, patch = status.optJSONObject("patch_info")?.let(::patchOf))
        "upgrading" -> DsmUpdate(DsmUpdateStage.Installing, version)
        "system_busy" -> DsmUpdate(
            DsmUpdateStage.Busy,
            version,
            needsMegabytes = status.optLong("require_volume_size").takeIf { status.optString("reason") == NO_SPACE && it > 0 },
        )
        else -> if (offer.next != null) DsmUpdate(DsmUpdateStage.Available, offer.next) else DsmUpdate(DsmUpdateStage.UpToDate)
    }
}

/** basic_status's patch_info: the build DSM downloaded and how it installs. */
internal fun patchOf(info: JSONObject): DsmUpdatePatch = DsmUpdatePatch(
    build = info.optInt("buildnumber"),
    nano = info.optInt("smallfixnumber"),
    // Without a type, take it as a new version: DSM's pre-check then runs and the confirm says the NAS restarts.
    newVersion = info.optString("upgradetype") != "smallupdate",
    rebootNow = info.optString("reboot") == "now",
    restartAll = info.optBoolean("restart_all"),
    restartSome = info.optBoolean("restart_some"),
    restartPackages = info.optJSONArray("restart_pkgs").texts() +
        info.optJSONArray("restart_servs").objectList().mapNotNull { it.optString("key").ifBlank { null }?.let(::wordsOf) },
)

/**
 * DSM's answers before its confirm, read as its page reads them: a hard check stops the update; a soft one lists what
 * stops meanwhile; the pre-check's message stops it unless DSM says it can go on; the EULA comes before the confirm.
 */
internal fun updateCheckOf(feasibility: JSONObject?, drives: JSONObject?, precheck: JSONObject?, patch: DsmUpdatePatch?): DsmUpdateCheck {
    val tasks = listOfNotNull(feasibility?.optJSONObject("poweroff"), feasibility?.optJSONObject("upgrade"))
        .flatMap { part -> part.optJSONArray("check_msg").items().map(::feasibilityText) }
        .filter { it.isNotBlank() }
        .distinct()
    val hard = feasibility?.optString("check_type") == "hard"
    val info = precheck?.takeIf { it.optBoolean("precheck") }?.optJSONObject("precheck_info")
    val message = info?.let { listOf(it.optString("message"), it.optString("leading_note")) }
        ?.map(::plainTextOf)
        ?.filter { it.isNotBlank() }
        ?.joinToString("\n")
        ?.ifBlank { null }
    val stopped = message != null && info?.opt("can_continue") != true
    val terms = precheck?.takeIf { it.optBoolean("eulacheck") }?.optString("eulacheck_content")?.let(::plainTextOf)?.ifBlank { null }
    val restart = when {
        patch == null || patch.newVersion -> DsmUpdateRestart.Reboot
        patch.rebootNow || drives?.optBoolean(VALUE_DATA) == true -> DsmUpdateRestart.Reboot
        patch.restartAll -> DsmUpdateRestart.AllServices
        patch.restartSome -> DsmUpdateRestart.SomeServices
        else -> DsmUpdateRestart.None
    }
    return DsmUpdateCheck(
        canInstall = !hard && !stopped,
        running = if (hard) tasks else emptyList(),
        reason = message.takeIf { stopped },
        stopping = if (hard) emptyList() else tasks,
        note = message.takeIf { !stopped },
        terms = terms,
        restart = restart,
        restarting = if (restart == DsmUpdateRestart.SomeServices) patch?.restartPackages.orEmpty() else emptyList(),
    )
}

/**
 * One entry of DSM's feasibility check: a JSON text with `task` (a name) and `task_i18n` (a "section:key" of DSM's
 * texts), or the text itself. The app has no copy of DSM's texts, so a key alone reads as its words.
 */
internal fun feasibilityText(item: Any): String {
    val entry = when (item) {
        is JSONObject -> item
        is String -> if (item.trimStart().startsWith("{")) runCatching { JSONObject(item) }.getOrNull() else null
        else -> null
    }
    val text = entry?.let { it.optString("task").ifBlank { it.optString("task_i18n") } } ?: item.toString()
    return if (':' in text && ' ' !in text) wordsOf(text.substringAfterLast(':')) else text.trim()
}

/** "hyper_backup_running" as "Hyper backup running". */
private fun wordsOf(key: String): String = key.replace('_', ' ').trim().replaceFirstChar { it.uppercase() }

/** DSM's messages and its EULA come as HTML: line breaks and list items stay, the rest of the markup goes. */
internal fun plainTextOf(html: String): String = html
    .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</h[1-6]>"), "\n")
    .replace(Regex("(?i)<li[^>]*>"), "• ")
    .replace(Regex("<[^>]+>"), "")
    .replace("&nbsp;", " ")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&amp;", "&")
    .lines()
    .joinToString("\n") { it.trim() }
    .replace(Regex("\n{3,}"), "\n\n")
    .trim()

private fun JSONArray?.items(): List<Any> = if (this == null) emptyList() else (0 until length()).mapNotNull { opt(it) }

private fun JSONArray?.texts(): List<String> = items().filterIsInstance<String>().filter { it.isNotBlank() }

private fun JSONArray?.objectList(): List<JSONObject> = items().filterIsInstance<JSONObject>()
