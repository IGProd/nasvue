package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasQuota
import org.json.JSONArray
import org.json.JSONObject

/*
 * Control Panel > User (and Group) > Quota (SYNO.Core.Quota), as DSM's own page calls it: one limit per shared folder
 * on volumes that take them, one per volume elsewhere, in MB.
 */

private const val QUOTA = "SYNO.Core.Quota"

/** DSM's quota state of a volume that can neither count nor limit space. */
private const val QUOTA_OFF = "incompatible"

/** The quotas of account [name], or of group [name] when [group], by shared folder (or volume), as DSM lists them. */
suspend fun DsmClient.quotas(name: String, group: Boolean): List<NasQuota> {
    val params = buildMap<String, Any> {
        put("name", name)
        put("support_share_quota", true)
        if (group) put("subject_type", "group")
    }
    return quotasOf(call(QUOTA, "get", 1, params).optJSONArray(if (group) "group_quota" else "user_quota"))
}

/** Sets the limit of account [name] (or group [name], [group]) where [quota] applies to [limitMb]; 0 lifts it. */
suspend fun DsmClient.setQuota(name: String, group: Boolean, quota: NasQuota, limitMb: Long) {
    val target: Map<String, Any> = quota.share?.let { mapOf("share" to it, "quota" to limitMb) } ?: mapOf("volume" to quota.volume, "quota" to limitMb)
    call(QUOTA, "set", 1, mapOf("name" to name, (if (group) "group_quota" else "user_quota") to listOf(target)))
}

/**
 * DSM's quotas by volume: a volume that takes quotas by shared folder ("support_share_quota") lists its folders,
 * another one is a quota of its own.
 */
internal fun quotasOf(volumes: JSONArray?): List<NasQuota> {
    if (volumes == null) return emptyList()
    return (0 until volumes.length()).mapNotNull { volumes.optJSONObject(it) }.flatMap { volume ->
        val path = volume.optString("volume")
        val off = volume.optString("quota_status") == QUOTA_OFF
        if (volume.optBoolean("support_share_quota")) {
            val shares = volume.optJSONArray("shares") ?: JSONArray()
            (0 until shares.length()).mapNotNull { shares.optJSONObject(it) }.mapNotNull { share ->
                share.optString("name").ifEmpty { null }?.let { name -> quotaOf(share, name, path, off) }
            }
        } else {
            listOf(quotaOf(volume, null, path, off))
        }
    }.sortedWith(compareBy({ it.volume }, { it.share?.lowercase() }))
}

private fun quotaOf(item: JSONObject, share: String?, volume: String, off: Boolean) = NasQuota(
    share = share,
    volume = volume,
    limitMb = item.optLong("quota").coerceAtLeast(0),
    usedMb = if (item.has("used") && !off) item.optLong("used").coerceAtLeast(0) else null,
    groupLimitMb = item.optLong("group_limit").coerceAtLeast(0),
    off = off,
)
