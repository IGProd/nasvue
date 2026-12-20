package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.IndexedFolder
import com.igprod.solaris.core.model.SearchIndex
import org.json.JSONArray
import org.json.JSONObject

// Universal Search's calls and fields, as the package's own page (ui/Finder.js) sends and reads them.
private const val FOLDER = "SYNO.Finder.FileIndexing.Folder"

/** The indexing status (Settings > File Index) and every indexed folder with its own status. */
suspend fun DsmClient.searchIndex(): SearchIndex {
    val params = mapOf("direction" to "asc", "sort_by" to "path", "offset" to 0, "additional" to RawParam("[\"status\"]"))
    val summary = call(FOLDER, "summary", 1, params)
    val list = call(FOLDER, "list", 1, params)
    return searchIndexOf(summary, list)
}

/** Indexes [paths] again from the start; DSM's "Re-index" sends the paths as one JSON list. */
suspend fun DsmClient.reindexFolders(paths: List<String>) {
    call(FOLDER, "reindex", 1, mapOf("path" to RawParam(JSONArray(paths).toString())))
}

internal fun searchIndexOf(summary: JSONObject, list: JSONObject): SearchIndex = SearchIndex(
    status = summary.optString("status").ifBlank { "finished" },
    folders = list.optJSONArray("folder").objects().map { item ->
        IndexedFolder(
            path = item.optString("path"),
            name = item.optString("name").ifBlank { item.optString("path").substringAfterLast('/') },
            status = item.optJSONObject("additional")?.optJSONObject("status")?.optString("text").orEmpty(),
            documents = item.optBoolean("document"),
            photos = item.optBoolean("photo"),
            music = item.optBoolean("audio"),
            videos = item.optBoolean("video"),
        )
    },
)

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
