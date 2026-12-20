package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasStorage
import com.igprod.solaris.core.model.StorageDrive
import com.igprod.solaris.core.model.StoragePool
import com.igprod.solaris.core.model.StorageVolume
import org.json.JSONArray
import org.json.JSONObject

/*
 * Storage Manager: the pools, volumes and drives of SYNO.Storage.CGI.Storage load_info (the one call
 * DSM's own Storage Manager reads them with), data scrubbing of a pool and the S.M.A.R.T. test of a
 * drive, with the calls and parameters of that app.
 */

private const val STORAGE = "SYNO.Storage.CGI.Storage"
private const val POOL = "SYNO.Storage.CGI.Pool"
private const val VOLUME = "SYNO.Storage.CGI.Volume"
private const val DISK = "SYNO.Core.Storage.Disk"

suspend fun DsmClient.storage(): NasStorage = storageOf(call(STORAGE, "load_info", 1))

/** Starts data scrubbing of [pool] now, whatever its schedule. */
suspend fun DsmClient.startScrubbing(pool: StoragePool) {
    call(scrubbingApi(pool), "data_scrubbing", 1, mapOf("space_id" to pool.id, "force" to false))
}

suspend fun DsmClient.stopScrubbing(pool: StoragePool) {
    call(scrubbingApi(pool), "cancel_data_scrubbing", 1, mapOf("space_id" to pool.id))
}

/** Starts a quick S.M.A.R.T. test of [drive], or stops the one it runs. */
suspend fun DsmClient.smartTest(drive: StorageDrive, start: Boolean) {
    call(DISK, "do_smart_test", 1, mapOf("device" to drive.device, "type" to if (start) "quick" else "stop"))
}

/** As Storage Manager chooses: a pool of one RAID that holds one volume scrubs through the volume API. */
internal fun scrubbingApi(pool: StoragePool): String =
    if (pool.raidType == "single" && "volume" in pool.deployPath) VOLUME else POOL

internal fun storageOf(data: JSONObject): NasStorage = NasStorage(
    pools = data.optJSONArray("storagePools").objects().mapNotNull(::poolOf).sortedBy { it.number },
    volumes = data.optJSONArray("volumes").objects().mapNotNull(::volumeOf).sortedBy { it.number },
    drives = data.optJSONArray("disks").objects()
        .sortedWith(compareBy({ it.optJSONObject("container")?.optInt("order") ?: 0 }, { it.optInt("num_id") }))
        .mapNotNull(::driveOf),
    hotSpares = data.optJSONArray("hotSpares")?.length() ?: 0,
    caches = data.optJSONArray("ssdCaches")?.length() ?: 0,
)

private fun poolOf(item: JSONObject): StoragePool? {
    val id = item.optString("id").ifEmpty { return null }
    val (status, health) = spaceState(item)
    val (step, progress) = progressOf(item.optJSONObject("progress"))
    val size = item.optJSONObject("size")
    val deployPath = item.optString("deploy_path")
    return StoragePool(
        id = id,
        number = item.optInt("num_id"),
        description = item.optString("desc"),
        raid = item.optString("device_type"),
        status = status,
        health = health,
        used = size.bytes("used"),
        total = size.bytes("total"),
        drives = item.optJSONArray("disks").strings(),
        step = step,
        progress = progress,
        canScrub = item.optJSONObject("data_scrubbing")?.optBoolean("can_do_manual") == true && "iscsilun" !in deployPath,
        scrubbing = item.optString("scrubbingStatus"),
        lastScrub = item.optLong("last_done_time").coerceAtLeast(0L),
        raidType = item.optString("raidType"),
        deployPath = deployPath,
    )
}

private fun volumeOf(item: JSONObject): StorageVolume? {
    val id = item.optString("id").ifEmpty { return null }
    val (status, health) = spaceState(item)
    val (step, progress) = progressOf(item.optJSONObject("progress"))
    val size = item.optJSONObject("size")
    return StorageVolume(
        id = id,
        number = item.optInt("num_id"),
        path = item.optString("vol_path"),
        description = item.optString("description").ifEmpty { item.optString("desc") },
        pool = item.optString("pool_path"),
        fileSystem = item.optString("fs_type"),
        status = status,
        health = health,
        used = size.bytes("used"),
        total = size.bytes("total"),
        step = step,
        progress = progress,
    )
}

private fun driveOf(item: JSONObject): StorageDrive? {
    val id = item.optString("id").ifEmpty { return null }
    val status = item.optString("overview_status").ifEmpty { item.optString("status") }
    val smart = item.optString("smart_status")
    val badSectors = item.optInt("unc").coerceAtLeast(0)
    val lowLife = item.optBoolean("below_remain_life_thr") || item.optBoolean("remain_life_danger")
    val hidden = item.optJSONArray("hide_info").strings()
    val life = when (val value = item.opt("remain_life")) {
        is Number -> value.toInt()
        is JSONObject -> value.optInt("value", -1).takeIf { value.optBoolean("trustable", true) }
        else -> null
    }?.takeIf { it in 0..100 && "remain_life" !in hidden }
    val testing = item.optBoolean("smart_testing")
    return StorageDrive(
        id = id,
        device = item.optString("device").ifEmpty { "/dev/$id" },
        name = item.optString("longName").ifEmpty { item.optString("name") }.ifEmpty { id },
        model = item.optString("model").trim(),
        size = item.bytes("size_total"),
        temperature = item.optInt("temp", -1).takeIf { it > 0 && "temp" !in hidden },
        status = status,
        health = maxOf(healthOf(status), healthOf(smart), if (badSectors > 0 || lowLife) NasHealth.Warning else NasHealth.Healthy),
        smart = smart,
        ssd = item.optBoolean("isSsd"),
        kind = item.optString("diskType"),
        pool = item.optString("used_by"),
        badSectors = badSectors,
        life = life,
        canTest = item.optBoolean("smart_test_support"),
        testing = testing,
        testProgress = if (testing) fractionOf(item.optString("testing_progress").ifEmpty { item.optString("smart_progress") }) else null,
    )
}

/**
 * The word and the health of a pool or a volume. DSM 7.2 and later put them under `space_status`, with
 * flags for the red and the orange states of Storage Manager; earlier versions give `summary_status`.
 */
private fun spaceState(item: JSONObject): Pair<String, NasHealth> {
    val space = item.optJSONObject("space_status")
    val status = space?.optString("summary_status").orEmpty()
        .ifEmpty { item.optString("summary_status") }
        .ifEmpty { item.optString("status") }
    val health = when {
        space?.optBoolean("show_danger") == true -> NasHealth.Critical
        space?.optBoolean("show_attention") == true -> NasHealth.Warning
        else -> healthOf(status)
    }
    return status to health
}

/** What DSM does on a pool or a volume (`progress.step`) and how far, when it says (`percent`, -1 when not). */
private fun progressOf(progress: JSONObject?): Pair<String, Float?> {
    val step = progress?.optString("step").orEmpty()
    val percent = progress?.opt("percent")?.toString()?.toFloatOrNull()?.takeIf { it >= 0f }
    return step to percent?.let { (it / 100f).coerceIn(0f, 1f) }
}

/** A DSM status word read as a health: crashed and failing are critical, degraded and warnings need attention. */
internal fun healthOf(word: String): NasHealth {
    val w = word.lowercase()
    return when {
        CriticalWords.any { it in w } -> NasHealth.Critical
        WarningWords.any { it in w } -> NasHealth.Warning
        else -> NasHealth.Healthy
    }
}

private val CriticalWords = listOf("crash", "fail", "critical", "danger", "broken", "read_only", "readonly")
private val WarningWords = listOf("degrad", "attention", "warn", "abnormal", "err", "missing")

/** "40%", "40" or "40.5" as 0.4; null for anything else. */
internal fun fractionOf(text: String): Float? =
    Regex("""\d+(\.\d+)?""").find(text)?.value?.toFloatOrNull()?.let { (it / 100f).coerceIn(0f, 1f) }

/** DSM writes sizes as strings of bytes ("4000787030016"), now and then as numbers. */
private fun JSONObject?.bytes(key: String): Long {
    if (this == null) return 0L
    return (optString(key).toLongOrNull() ?: optLong(key)).coerceAtLeast(0L)
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotEmpty() }
