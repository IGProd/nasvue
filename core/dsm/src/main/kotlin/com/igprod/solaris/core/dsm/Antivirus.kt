package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.AntivirusSettings
import com.igprod.solaris.core.model.AntivirusState
import com.igprod.solaris.core.model.QuarantinedFile
import org.json.JSONArray
import org.json.JSONObject

// Antivirus Essential's calls and fields, as the package's own page (app/antivirus.js) sends and reads them.
private const val GENERAL = "SYNO.AntiVirus.General"
private const val SCAN = "SYNO.AntiVirus.Scan"
private const val QUARANTINE = "SYNO.AntiVirus.Quarantine"
private const val CONFIG = "SYNO.AntiVirus.Config"

/** The scans the Overview starts: every shared folder, or DSM's system files only. */
enum class AntivirusScan(internal val method: String) {
    Full("start_full"),
    System("start_system"),
}

/** The Overview, as its page polls it every 3 seconds. */
suspend fun DsmClient.antivirusState(): AntivirusState = antivirusStateOf(call(GENERAL, "get_sys_info", 1))

suspend fun DsmClient.startAntivirusScan(scan: AntivirusScan) {
    call(SCAN, scan.method, 1)
}

suspend fun DsmClient.pauseAntivirusScan(pause: Boolean) {
    call(SCAN, if (pause) "pause" else "resume", 1)
}

suspend fun DsmClient.stopAntivirusScan() {
    call(SCAN, "stop", 1)
}

/** The OK under a finished scan's result: the Overview goes back to its usual state. */
suspend fun DsmClient.acknowledgeAntivirusScan() {
    call(SCAN, "ack_result", 1)
}

/** Danger state: tries the files it could not handle again ("Process again"). */
suspend fun DsmClient.retryAntivirusFiles() {
    call(QUARANTINE, "retry", 1)
}

/** Danger state: forgets the files it could not handle ("Clear warning"). */
suspend fun DsmClient.clearAntivirusWarning() {
    call(QUARANTINE, "clear_failed_list", 1)
}

/** Downloads new virus definitions. */
suspend fun DsmClient.updateAntivirus() {
    call(GENERAL, "update", 1)
}

suspend fun DsmClient.quarantinedFiles(limit: Int = QUARANTINE_PAGE): List<QuarantinedFile> =
    quarantinedOf(call(QUARANTINE, "load", 1, mapOf("start" to 0, "limit" to limit)).optJSONArray("quarantineArray"))

/** Deletes quarantined files for good: DSM's Delete starts a quarantine task with each file's volume and stored name. */
suspend fun DsmClient.deleteQuarantined(files: List<QuarantinedFile>) {
    call(QUARANTINE, "task_delete_list", 1, quarantineParams(files, "deleteNames"))
}

/** Puts quarantined files back where they were, as DSM's Restore does without adding them to the allow list. */
suspend fun DsmClient.restoreQuarantined(files: List<QuarantinedFile>) {
    call(QUARANTINE, "task_restore_list", 1, quarantineParams(files, "restoreNames"))
}

private fun quarantineParams(files: List<QuarantinedFile>, names: String): Map<String, Any> = mapOf(
    "volumes" to RawParam(JSONArray(files.map { it.volume }).toString()),
    names to RawParam(JSONArray(files.map { it.name }).toString()),
)

suspend fun DsmClient.antivirusSettings(): AntivirusSettings = antivirusSettingsOf(call(CONFIG, "get", 1))

/** Saves the whole settings at once, as the Settings page sends them (one JSON object). */
suspend fun DsmClient.saveAntivirusSettings(settings: AntivirusSettings) {
    val config = JSONObject()
        .put("enableWhitelist", settings.allowList)
        .put("virusAction", settings.virusAction)
        .put("scanExtensionOnly", settings.listedTypesOnly)
        .put("smartScan", settings.smartScan)
        .put("updateBeforeScan", settings.updateFirst)
    call(CONFIG, "set", 1, mapOf("config" to RawParam(config.toString())))
}

private const val QUARANTINE_PAGE = 100

internal fun antivirusStateOf(data: JSONObject): AntivirusState {
    val scan = data.optJSONObject("scan") ?: JSONObject()
    val button = data.optJSONObject("button") ?: JSONObject()
    val release = data.optString("releaseDate")
    return AntivirusState(
        status = data.optString("sysStatus"),
        paused = button.optBoolean("isPaused"),
        scanned = scan.optLong("scanned"),
        handled = scan.optLong("processed"),
        failed = scan.optLong("failed"),
        total = data.optLong("scanFileCountTotal"),
        round = data.optInt("scanRoundIndex"),
        rounds = data.optInt("scanRoundTotal"),
        definitions = release.takeIf { it.isNotBlank() && it != "Unknown" },
        definitionsOld = data.optString("updaterStatus") == "obsolete",
        quarantined = data.optInt("quarantineCount"),
        downloaded = data.optLong("downloadSizeNow"),
        download = data.optLong("downloadSizeTotal"),
        licenceDays = data.optString("licenceExpire"),
        canPause = !button.optBoolean("isPauseDisabled"),
        canStop = !button.optBoolean("isStopDisabled"),
    )
}

/** Each file at its shared folder path, as the Quarantine page shows it. */
internal fun quarantinedOf(array: JSONArray?): List<QuarantinedFile> = array.objects().map { item ->
    val original = item.optString("originalPath")
    val volume = item.optString("volumePath")
    val share = item.optString("sharePath")
    val path = if (share.isNotEmpty() && volume.isNotEmpty() && original.startsWith(volume)) share + original.substring(volume.length) else original
    QuarantinedFile(path, item.optString("threat"), item.optString("quarantineTime"), item.optString("renamedName"), volume)
}

internal fun antivirusSettingsOf(data: JSONObject) = AntivirusSettings(
    virusAction = data.optString("virusAction").ifBlank { "quarantine_it" },
    allowList = data.optBoolean("enableWhitelist"),
    listedTypesOnly = data.optBoolean("scanExtensionOnly"),
    smartScan = data.optBoolean("smartScan"),
    updateFirst = data.optBoolean("updateBeforeScan"),
)

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
