package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.ExternalDrive
import org.json.JSONArray
import org.json.JSONObject

/*
 * Control Panel > External Devices: the USB and eSATA drives and SD cards plugged into the NAS, listed and ejected
 * as DSM's page does.
 */

private const val USB = "SYNO.Core.ExternalDevice.Storage.USB"
private const val ESATA = "SYNO.Core.ExternalDevice.Storage.eSATA"
private val ListParams = mapOf("additional" to listOf("all"))

/** The external drives, USB (with SD cards) first, then eSATA. */
suspend fun DsmClient.externalDrives(): List<ExternalDrive> {
    val answers = compound(listOf(DsmCall(USB, "list", 1, ListParams), DsmCall(ESATA, "list", 1, ListParams)))
    // A NAS without an eSATA port has no eSATA API: one list is enough, and only both failing is a failure.
    if (answers.none { it.isSuccess }) answers.first().getOrThrow()
    return answers.mapNotNull { it.getOrNull() }.flatMap(::externalDrivesOf)
}

/** Ejects [drive]: DSM stops using it, and it can be unplugged safely. */
suspend fun DsmClient.eject(drive: ExternalDrive) {
    call(if (drive.esata) ESATA else USB, "eject", 1, mapOf("dev_id" to drive.id))
}

/** A `list` answer: `devices`, each with dev_id, dev_title, dev_type, producer, product, total_size_mb, status, share_name. */
internal fun externalDrivesOf(data: JSONObject): List<ExternalDrive> =
    data.optJSONArray("devices").objects().mapNotNull { item ->
        val id = item.optString("dev_id").ifEmpty { return@mapNotNull null }
        ExternalDrive(
            id = id,
            title = item.optString("dev_title").ifEmpty { id },
            product = listOf(item.optString("producer"), item.optString("product")).map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" "),
            sizeBytes = item.optLong("total_size_mb").coerceAtLeast(0) * MEBIBYTE,
            kind = item.optString("dev_type"),
            status = item.optString("status"),
            share = item.optString("share_name"),
        )
    }

private const val MEBIBYTE = 1024L * 1024L

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
