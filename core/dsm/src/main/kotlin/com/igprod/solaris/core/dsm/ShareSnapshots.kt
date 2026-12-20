package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.ShareSnapshot
import com.igprod.solaris.core.model.ShareSnapshots
import org.json.JSONArray
import org.json.JSONObject
import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneOffset

/*
 * Shared Folder > Snapshots (SYNO.Core.Share.Snapshot), as DSM's own page calls it for a folder on Btrfs: the list,
 * a snapshot taken by hand, its description and lock, deleting, and whether the snapshots show in the folder.
 */

private const val SNAPSHOT = "SYNO.Core.Share.Snapshot"

/** DSM's page waits two minutes for a snapshot call, or two seconds a snapshot when it deletes more than 60. */
private const val SNAPSHOT_TIMEOUT_MS = 120_000
private const val DELETE_MS_EACH = 2_000

/** The setting that shows the snapshots in the folder, as its "#snapshot" folder. */
private const val VISIBLE = "enable_snapshot_browsing"

/** DSM's longest snapshot description, in UTF-8 bytes. */
const val SNAPSHOT_DESCRIPTION_BYTES = 511

/** The snapshots of shared folder [name], newest first, and whether they show in it. */
suspend fun DsmClient.shareSnapshots(name: String): ShareSnapshots {
    val list = DsmCall(
        SNAPSHOT,
        "list",
        2,
        mapOf(
            "name" to name,
            "offset" to 0,
            "limit" to -1,
            // As DSM's page: the snapshots DSM hides stay out.
            "filter" to mapOf("attr" to listOf("!hide==true")),
            "additional" to listOf("desc", "lock", "schedule_snapshot"),
        ),
    )
    val setting = DsmCall(SNAPSHOT, "get_share_conf", 1, mapOf("name" to name, "sharesnapinfo" to listOf(VISIBLE)))
    val (snapshots, visible) = compound(listOf(list, setting))
    return ShareSnapshots(
        share = name,
        snapshots = snapshotsOf(snapshots.getOrThrow().optJSONArray("snapshots")),
        visible = visible.getOrNull()?.takeIf { it.has(VISIBLE) }?.optBoolean(VISIBLE),
    )
}

/** Takes a snapshot of shared folder [name] now, with [description]; a [lock]ed one stays until it is deleted by hand. */
suspend fun DsmClient.takeShareSnapshot(name: String, description: String, lock: Boolean) {
    call(SNAPSHOT, "create", 1, mapOf("name" to name, "snapinfo" to snapInfo(description, lock)), SNAPSHOT_TIMEOUT_MS)
}

/** Changes the description and the lock of [snapshot] of shared folder [name]. */
suspend fun DsmClient.saveShareSnapshot(name: String, snapshot: String, description: String, lock: Boolean) {
    call(SNAPSHOT, "set", 1, mapOf("name" to name, "snapshot" to snapshot, "snapinfo" to snapInfo(description, lock)), SNAPSHOT_TIMEOUT_MS)
}

/** Deletes [snapshots] of shared folder [name]. DSM answers the ones it could not delete; the call then fails. */
suspend fun DsmClient.deleteShareSnapshots(name: String, snapshots: List<String>) {
    val answer = call(SNAPSHOT, "delete", 1, mapOf("name" to name, "snapshots" to snapshots), maxOf(DELETE_MS_EACH * snapshots.size, SNAPSHOT_TIMEOUT_MS))
    val failed = answer.optJSONArray(LIST_DATA)?.takeIf { it.length() > 0 } ?: return
    throw DsmError.Api(SNAPSHOT, deleteErrorOf(failed), failed.toString())
}

/** Shows the snapshots of shared folder [name] in it, as its "#snapshot" folder, or hides them ([visible] false). */
suspend fun DsmClient.showShareSnapshots(name: String, visible: Boolean) {
    call(SNAPSHOT, "set_share_conf", 1, mapOf("name" to name, "sharesnapinfo" to mapOf(VISIBLE to visible)))
}

private fun snapInfo(description: String, lock: Boolean): Map<String, Any> = mapOf("desc" to description, "lock" to lock)

/** The error of DSM's first failed deletion: its answer holds one {snapshot: error} per snapshot it kept. */
internal fun deleteErrorOf(failed: JSONArray): Int {
    val first = failed.optJSONObject(0) ?: return 0
    return first.keys().asSequence().firstNotNullOfOrNull { key -> (first.opt(key) as? Number)?.toInt() } ?: 0
}

internal fun snapshotsOf(array: JSONArray?): List<ShareSnapshot> {
    if (array == null) return emptyList()
    return (0 until array.length()).mapNotNull { array.optJSONObject(it) }.mapNotNull { item: JSONObject ->
        val name = item.optString("time").ifEmpty { return@mapNotNull null }
        ShareSnapshot(
            name = name,
            takenAt = snapshotTime(name),
            description = item.optString("desc"),
            locked = item.optBoolean("lock"),
            scheduled = item.optBoolean("schedule_snapshot"),
        )
    }.sortedWith(compareByDescending<ShareSnapshot> { it.takenAt ?: Long.MIN_VALUE }.thenByDescending { it.name })
}

/**
 * DSM's name of a snapshot: the time it was taken where the NAS is, after that place's offset from UTC, which DSM
 * leaves out at UTC and writes "+01" or "+0530" elsewhere.
 */
private val SnapshotName = Regex("""^GMT([+-]\d{2}(?:\d{2})?)?-(\d{4})\.(\d{2})\.(\d{2})-(\d{2})\.(\d{2})\.(\d{2})$""")

/** When the snapshot [name] was taken, in milliseconds since 1970, read as DSM's page reads it; null for another name. */
internal fun snapshotTime(name: String): Long? {
    val match = SnapshotName.matchEntire(name) ?: return null
    val (offset, year, month, day, hour, minute, second) = match.destructured
    return try {
        LocalDateTime.of(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), minute.toInt(), second.toInt())
            .toInstant(if (offset.isEmpty()) ZoneOffset.UTC else ZoneOffset.of(offset))
            .toEpochMilli()
    } catch (_: DateTimeException) {
        null
    }
}
