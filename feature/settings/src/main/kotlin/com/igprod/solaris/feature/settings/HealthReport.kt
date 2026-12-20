package com.igprod.solaris.feature.settings

import com.igprod.solaris.core.designsystem.format.sizeParts
import com.igprod.solaris.core.model.NasStatus
import com.igprod.solaris.core.model.NasStorage
import com.igprod.solaris.core.model.UpdateState
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/*
 * The health report (Pro): what the dashboard and Storage Manager say, as plain text to paste in a
 * forum post or a support case. In English on purpose, the language of Synology's forums and support.
 * It leaves out what identifies the owner's NAS: its name, serial number and addresses.
 */

private const val SECONDS_PER_DAY = 86_400L
private const val SECONDS_PER_HOUR = 3_600L

/** The units of [sizeParts], in English as the rest of the report. */
private val ReportUnits = listOf("B", "KB", "MB", "GB", "TB")

/** The report of [status] and [storage] (null when it could not be read), written at [now]. */
internal fun healthReport(status: NasStatus, storage: NasStorage?, now: LocalDateTime): String = buildString {
    appendLine("Nasvue health report, ${now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))}")
    appendLine()
    appendLine("Model: ${status.model.ifBlank { "unknown" }}")
    appendLine("DSM: ${status.osVersion.ifBlank { "unknown" }}")
    appendLine("Health: ${status.health.name}${status.healthRule?.let { " ($it)" }.orEmpty()}")
    appendLine("Up for: ${uptime(status.uptimeSeconds)}")
    appendLine("CPU ${status.cpuPercent} %, memory ${status.ramPercent} %, storage ${status.storagePercent} % used")
    if (status.temperatureCelsius > 0) {
        appendLine("System temperature: ${status.temperatureCelsius} °C${if (status.temperatureWarning) " (warning)" else ""}")
    }
    appendLine(
        "DSM update: " + when (status.update) {
            UpdateState.UpToDate -> "up to date"
            UpdateState.Available -> "available${status.updateVersion?.let { " ($it)" }.orEmpty()}"
            UpdateState.Unknown -> "not checked"
        },
    )
    if (storage == null) {
        appendLine()
        appendLine("Storage: could not be read.")
        return@buildString
    }
    if (storage.pools.isNotEmpty()) {
        appendLine()
        appendLine("Storage pools")
        storage.pools.sortedBy { it.number }.forEach { pool ->
            val raid = pool.raidType.ifBlank { pool.raid }.replace('_', ' ')
            appendLine("- Pool ${pool.number} ($raid): ${words(pool.status)}, ${pool.health.name}, ${used(pool.used, pool.total)}")
        }
    }
    if (storage.volumes.isNotEmpty()) {
        appendLine()
        appendLine("Volumes")
        storage.volumes.sortedBy { it.number }.forEach { volume ->
            appendLine("- Volume ${volume.number} (${volume.fileSystem}): ${words(volume.status)}, ${volume.health.name}, ${used(volume.used, volume.total)}")
        }
    }
    if (storage.drives.isNotEmpty()) {
        appendLine()
        appendLine("Drives")
        storage.drives.forEach { drive ->
            val facts = buildList {
                add(words(drive.status))
                add(drive.health.name)
                if (drive.smart.isNotBlank()) add("SMART ${words(drive.smart)}")
                drive.temperature?.let { add("$it °C") }
                if (drive.badSectors > 0) add("${drive.badSectors} bad sectors")
                drive.life?.let { add("$it % life left") }
            }
            val kind = if (drive.ssd) "SSD" else "HDD"
            appendLine("- ${drive.name} (${drive.model.ifBlank { kind }}, ${size(drive.size)}): ${facts.joinToString(", ")}")
        }
    }
}

private fun uptime(seconds: Long): String {
    val days = seconds / SECONDS_PER_DAY
    val hours = seconds % SECONDS_PER_DAY / SECONDS_PER_HOUR
    return if (days > 0) "$days d $hours h" else "$hours h"
}

private fun used(used: Long, total: Long): String = "${size(used)} of ${size(total)} used"

private fun size(bytes: Long): String = sizeParts(bytes).let { (number, unit) -> "$number ${ReportUnits[unit]}" }

/** DSM's status words ("not_initialized") as words. */
private fun words(status: String): String = status.replace('_', ' ').trim().ifEmpty { "unknown" }
