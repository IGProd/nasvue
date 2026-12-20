package com.igprod.solaris.core.dsm

import org.json.JSONObject

/*
 * DSM settings the way Control Panel reads and saves them: each page's `get`, read together in one
 * request, and its `set` with the whole form sent back, the changed values in it.
 */

private const val SYSTEM = "SYNO.Core.System"

/** DSM errors of a parameter it does not take or does not like. */
private val ParameterErrors = setOf(101, 114, 120)

/** The settings of each of [apis] (its `get` answer as plain values); an API this NAS lacks or refuses is left out. */
suspend fun DsmClient.readSettings(apis: Collection<String>): Map<String, Map<String, Any?>> {
    val asked = apis.distinct()
    val versions = asked.associateWith { newest(it) }
    val offered = asked.filter { versions[it] != null }
    val answers = compound(offered.map { api -> DsmCall(api, "get", versions.getValue(api)!!) })
    return offered.zip(answers).mapNotNull { (api, answer) -> answer.getOrNull()?.let { api to it.plainValues() } }.toMap()
}

/**
 * Saves [changes] to the settings of [api], sending back the rest of [current] as DSM's own form
 * does. When DSM does not take the whole form, it gets the changed values alone.
 */
suspend fun DsmClient.writeSettings(api: String, current: Map<String, Any?>, changes: Map<String, Any>) {
    val version = newest(api) ?: throw DsmError.Unsupported(api)
    try {
        call(api, "set", version, current.filterValues { it != null } + changes)
    } catch (e: DsmError.Api) {
        if (e.code !in ParameterErrors) throw e
        call(api, "set", version, changes)
    }
}

/** Restarts the NAS. It stops answering until DSM is back, a few minutes later. */
suspend fun DsmClient.restartNas() {
    call(SYSTEM, "reboot", newest(SYSTEM)?.coerceAtMost(2) ?: 1)
}

/** Shuts the NAS down. It stays off until someone powers it on (or Wake on LAN wakes it). */
suspend fun DsmClient.shutDownNas() {
    call(SYSTEM, "shutdown", newest(SYSTEM)?.coerceAtMost(2) ?: 1)
}

private const val MEDIA_INDEXING = "SYNO.Core.MediaIndexing"

/** True while the Indexing Service reads the media of the indexed folders again (Control Panel's `status`). */
suspend fun DsmClient.mediaReindexing(): Boolean = call(MEDIA_INDEXING, "status", 1).optBoolean("reindexing")

/** Control Panel > Indexing Service > Re-index: photos, music and videos are indexed again from the start. */
suspend fun DsmClient.reindexMedia() {
    call(MEDIA_INDEXING, "reindex", 1)
}

/** The top-level values of a DSM answer that a form holds: booleans, numbers and text. */
internal fun JSONObject.plainValues(): Map<String, Any?> = buildMap {
    for (key in keys()) {
        if (key == VALUE_DATA) continue
        when (val value = opt(key)) {
            is Boolean, is Number, is String -> put(key, value)
        }
    }
}
