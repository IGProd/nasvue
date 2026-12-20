package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.CpuLoad
import com.igprod.solaris.core.model.DriveActivity
import com.igprod.solaris.core.model.InterfaceTraffic
import com.igprod.solaris.core.model.LiveSample
import com.igprod.solaris.core.model.MemoryUse
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasStatus
import com.igprod.solaris.core.model.UpdateState
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads what the dashboard shows from the NAS, with the APIs the DSM web interface uses itself:
 * SYNO.Core.System (model, DSM version, temperature, uptime), SYNO.Core.System.SystemHealth (host
 * name and the Healthy / Warning / Critical state of the DSM health widget), SYNO.Core.System.Utilization
 * (CPU and RAM), SYNO.Storage.CGI.Storage (volumes and bays) and SYNO.Core.Upgrade.Server (updates).
 *
 * A part the NAS does not offer or refuses is left out instead of failing the whole overview; an
 * ended session still fails, so the caller can sign in again. The update check asks the Synology
 * update server through the NAS, so callers skip it ([checkUpdate] false) on frequent refreshes.
 */
suspend fun DsmClient.overview(checkUpdate: Boolean = true): NasStatus = coroutineScope {
    val info = async { part { call("SYNO.Core.System", "info", 1) } }
    val health = async { part { call("SYNO.Core.System.SystemHealth", "get", 1) } }
    val usage = async { part { call("SYNO.Core.System.Utilization", "get", 1) } }
    val storage = async { part { call("SYNO.Storage.CGI.Storage", "load_info", 1) } }
    val update = async { if (checkUpdate) part { updateCheck() } else null }
    overviewOf(info.await(), health.await(), usage.await(), storage.await(), update.await())
}

/**
 * CPU, memory, drives and network right now: the reading DSM's Resource Monitor repeats. Without
 * parameters DSM answers every resource, on old and new versions alike.
 */
suspend fun DsmClient.liveSample(): LiveSample = liveSampleOf(call("SYNO.Core.System.Utilization", "get", 1))

/**
 * A [LiveSample] from the `data` of SYNO.Core.System.Utilization get. DSM gives memory in KiB, load
 * averages times 100, rates in bytes per second, and `time` when it took the figures.
 */
internal fun liveSampleOf(usage: JSONObject): LiveSample {
    val network = usage.optJSONArray("network").objects()
    val total = network.firstOrNull { it.optString("device") == "total" }
    val disks = usage.optJSONObject("disk")
    val diskTotal = disks?.optJSONObject("total")
    val cpu = usage.optJSONObject("cpu")
    val memory = usage.optJSONObject("memory")
    return LiveSample(
        cpuPercent = cpuPercent(cpu),
        ramPercent = memory?.optInt("real_usage")?.coerceIn(0, 100) ?: 0,
        receivedPerSecond = total?.rate("rx") ?: 0L,
        sentPerSecond = total?.rate("tx") ?: 0L,
        diskPercent = diskTotal?.optInt("utilization")?.coerceIn(0, 100) ?: 0,
        diskReadPerSecond = diskTotal?.rate("read_byte") ?: 0L,
        diskWritePerSecond = diskTotal?.rate("write_byte") ?: 0L,
        cpu = CpuLoad(
            userPercent = cpu?.optInt("user_load")?.coerceIn(0, 100) ?: 0,
            systemPercent = cpu?.optInt("system_load")?.coerceIn(0, 100) ?: 0,
            otherPercent = cpu?.optInt("other_load")?.coerceIn(0, 100) ?: 0,
            loadAverage1 = cpu.loadAverage("1min_load"),
            loadAverage5 = cpu.loadAverage("5min_load"),
            loadAverage15 = cpu.loadAverage("15min_load"),
        ),
        memory = MemoryUse(
            installedBytes = memory.kib("memory_size"),
            totalBytes = memory.kib("total_real"),
            availableBytes = memory.kib("avail_real"),
            cachedBytes = memory.kib("cached"),
            bufferBytes = memory.kib("buffer"),
            swapTotalBytes = memory.kib("total_swap"),
            swapPercent = memory?.optInt("swap_usage")?.coerceIn(0, 100) ?: 0,
        ),
        interfaces = network.filter { it.optString("device").let { name -> name.isNotEmpty() && name != "total" } }
            .map { InterfaceTraffic(it.optString("device"), it.rate("rx"), it.rate("tx")) },
        drives = disks?.optJSONArray("disk").objects().map(::activity),
        volumes = usage.optJSONObject("space")?.optJSONArray("volume").objects().map(::activity),
        takenAt = usage.optLong("time").coerceAtLeast(0L),
    )
}

/** The CPU load DSM shows: user, system and other load together. */
private fun cpuPercent(cpu: JSONObject?): Int =
    cpu?.let { (it.optInt("user_load") + it.optInt("system_load") + it.optInt("other_load")).coerceIn(0, 100) } ?: 0

/** A drive (`Drive 1`) or a volume (`volume1`), named as DSM shows it. */
private fun activity(item: JSONObject) = DriveActivity(
    name = item.optString("display_name").ifEmpty { item.optString("device") },
    percent = item.optInt("utilization").coerceIn(0, 100),
    readPerSecond = item.rate("read_byte"),
    writePerSecond = item.rate("write_byte"),
)

private fun JSONObject.rate(key: String): Long = optLong(key).coerceAtLeast(0L)

private fun JSONObject?.kib(key: String): Long = (this?.optLong(key) ?: 0L).coerceAtLeast(0L) * 1_024

private fun JSONObject?.loadAverage(key: String): Float = (this?.optInt(key) ?: 0).coerceAtLeast(0) / 100f

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

/** DSM update check, newest form first (v2 and up answer `update.available`, v1 `available`). */
internal suspend fun DsmClient.updateCheck(): JSONObject = when {
    supports("SYNO.Core.Upgrade.Server", 3) ->
        call("SYNO.Core.Upgrade.Server", "check", 3, mapOf("need_auto_smallupdate" to true, "need_promotion" to true))
    supports("SYNO.Core.Upgrade.Server", 2) -> call("SYNO.Core.Upgrade.Server", "check", 2)
    else -> JSONObject().put("update", call("SYNO.Core.Upgrade.Server", "check", 1))
}

/** One call of the overview; only "this NAS or account cannot answer that" leaves the part out. */
private suspend fun part(block: suspend () -> JSONObject): JSONObject? = try {
    block()
} catch (_: DsmError.Unsupported) {
    null
} catch (_: DsmError.NotAllowed) {
    null
} catch (_: DsmError.Api) {
    null
}

/** Dashboard values from the `data` objects of the five calls; any of them may be missing. */
internal fun overviewOf(
    info: JSONObject?,
    health: JSONObject?,
    usage: JSONObject?,
    storage: JSONObject?,
    update: JSONObject?,
): NasStatus {
    val model = info?.optString("model").orEmpty()
        .ifEmpty { storage?.optJSONObject("env")?.optString("model_name").orEmpty() }
    val volumes = storage?.optJSONArray("volumes")
    var used = 0L
    var total = 0L
    var worstVolume = NasHealth.Healthy
    for (i in 0 until (volumes?.length() ?: 0)) {
        val volume = volumes?.optJSONObject(i) ?: continue
        val size = volume.optJSONObject("size")
        used += size?.optString("used")?.toLongOrNull() ?: 0L
        total += size?.optString("total")?.toLongOrNull() ?: 0L
        worstVolume = maxOf(worstVolume, volumeHealth(volume.optString("status")))
    }
    val pending = update?.optJSONObject("update")
    val temperatureWarning = info?.optBoolean("temperature_warning") == true || info?.optBoolean("sys_tempwarn") == true
    val rule = health?.optJSONObject("rule")
    val reported = when {
        health == null -> null
        rule == null -> NasHealth.Healthy
        else -> ruleHealth(rule.optInt("type", RULE_NORMAL))
    }
    return NasStatus(
        name = health?.optString("hostname").orEmpty().ifEmpty { model },
        model = model,
        osVersion = displayVersion(info?.optString("firmware_ver").orEmpty()),
        // The DSM health widget decides; without it, judge from the volumes and the temperature.
        health = reported ?: maxOf(worstVolume, if (temperatureWarning) NasHealth.Warning else NasHealth.Healthy),
        cpuPercent = cpuPercent(usage?.optJSONObject("cpu")),
        ramPercent = usage?.optJSONObject("memory")?.optInt("real_usage")?.coerceIn(0, 100) ?: 0,
        storagePercent = if (total > 0) ((used * 100 + total / 2) / total).toInt() else 0,
        temperatureCelsius = info?.optInt("sys_temp") ?: 0,
        uptimeSeconds = uptimeSeconds(info?.optString("up_time").orEmpty().ifEmpty { health?.optString("uptime").orEmpty() }),
        healthRule = rule?.optString("id")?.ifEmpty { null },
        update = when {
            pending == null || pending.optString("rss_result", "success") != "success" -> UpdateState.Unknown
            pending.optBoolean("available") -> UpdateState.Available
            else -> UpdateState.UpToDate
        },
        updateVersion = pending?.takeIf { it.optBoolean("available") }?.optString("version")?.ifEmpty { null },
        temperatureWarning = temperatureWarning,
        bays = storage?.optJSONObject("env")?.optString("bay_number")?.toIntOrNull() ?: 0,
    )
}

/** Rule types of the DSM health widget (SYNO.SDS.SystemInfoApp.RuleMappingUtil). */
private const val RULE_DANGER = 0
private const val RULE_ATTENTION = 1
private const val RULE_NORMAL = 2

private fun ruleHealth(type: Int) = when (type) {
    RULE_DANGER -> NasHealth.Critical
    RULE_ATTENTION -> NasHealth.Warning
    else -> NasHealth.Healthy
}

private fun volumeHealth(status: String) = when (status.lowercase()) {
    "crashed", "read_only", "readonly" -> NasHealth.Critical
    "degraded", "attention", "warning" -> NasHealth.Warning
    else -> NasHealth.Healthy
}

/** "DSM 7.4.1-90080 Update 2" becomes "DSM 7.4.1 Update 2". */
internal fun displayVersion(firmware: String): String =
    firmware.trim().replace(Regex("""^(\S+ [\d.]+)-\d+"""), "$1")

/** DSM uptime "hours:minutes:seconds" (hours past 24, "1:26:56"); a fourth leading field counts days. */
internal fun uptimeSeconds(text: String): Long {
    val parts = text.trim().split(':').map { it.toLongOrNull() ?: return 0L }
    val units = listOf(1L, 60L, 3_600L, 86_400L)
    return parts.reversed().zip(units).sumOf { (value, unit) -> value * unit }
}
