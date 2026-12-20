package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.FavoriteFolder
import com.igprod.solaris.core.model.FolderPage
import com.igprod.solaris.core.model.FolderSize
import com.igprod.solaris.core.model.NasFile
import com.igprod.solaris.core.model.ShareLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/*
 * File Station, through the calls DSM's own File Station makes: the shared folders and what they
 * hold, a page at a time; new folders, renames, copies, moves and deletes; sharing links and
 * favorites; searches, folder sizes, zips and extracts. Uploads and downloads are in DsmClient.
 * Deletes, copies, moves, searches, sizes, zips and extracts run as DSM tasks that the app follows
 * until they end, and stops on DSM when the owner cancels.
 */

private const val LIST = "SYNO.FileStation.List"
private const val CREATE_FOLDER = "SYNO.FileStation.CreateFolder"
private const val RENAME = "SYNO.FileStation.Rename"
private const val DELETE = "SYNO.FileStation.Delete"
private const val COPY_MOVE = "SYNO.FileStation.CopyMove"
private const val SHARING = "SYNO.FileStation.Sharing"
private const val FAVORITE = "SYNO.FileStation.Favorite"
internal const val SEARCH = "SYNO.FileStation.Search"
internal const val DIR_SIZE = "SYNO.FileStation.DirSize"
private const val COMPRESS = "SYNO.FileStation.Compress"
private const val EXTRACT = "SYNO.FileStation.Extract"

/** How often a running task is asked how far it got. */
private const val TASK_POLL_MS = 700L

/** Most entries a search shows; past it the owner types more words. */
const val SEARCH_LIMIT = 500

/** Sharing links and favorites come in one page; DSM's own File Station shows them the same way. */
private const val LIST_LIMIT = 1_000

private val ShareAdditional = listOf("real_path", "volume_status")
private val FileAdditional = listOf("size", "time")

/** DSM codes of a parameter it could not read: the call is sent once more in the older form. */
private val BadParameter = setOf(101, 120)

/** The newest version of [api] the app knows, when the NAS offers it. */
private suspend fun DsmClient.version(api: String, known: Int): Int =
    newest(api)?.coerceAtMost(known) ?: throw DsmError.Unsupported(api)

/** The shared folders this account can open, by name. */
suspend fun DsmClient.sharedFolders(): List<NasFile> = filesOf(
    call(
        LIST,
        "list_share",
        version(LIST, 2),
        mapOf("sort_by" to "name", "sort_direction" to "asc", "additional" to ShareAdditional),
    ).optJSONArray("shares"),
)

/** [limit] entries of [folder] from [offset], in File Station's order: folders first, then by name. */
suspend fun DsmClient.listFolder(folder: String, offset: Int, limit: Int): FolderPage {
    val data = call(
        LIST,
        "list",
        version(LIST, 2),
        mapOf(
            "folder_path" to folder,
            "offset" to offset,
            "limit" to limit,
            "sort_by" to "name",
            "sort_direction" to "asc",
            "filetype" to "all",
            "additional" to FileAdditional,
        ),
    )
    val files = filesOf(data.optJSONArray("files"))
    return FolderPage(files, data.optInt("total", offset + files.size))
}

/** The file at [path] as File Station sees it now (its size and last change), or null when it is not there. */
suspend fun DsmClient.fileInfo(path: String): NasFile? {
    val data = call(LIST, "getinfo", version(LIST, 2), mapOf("path" to listOf(path), "additional" to FileAdditional))
    // A path DSM cannot find comes back with an error code of its own (408) instead of its details.
    val found = data.optJSONArray("files").objects().filterNot { it.has("code") }
    return filesOf(JSONArray(found)).firstOrNull { it.path == path }
}

/** Makes the folder [name] in [parent]; DSM refuses a name that is there already. */
suspend fun DsmClient.createFolder(parent: String, name: String): NasFile? = filesOf(
    call(
        CREATE_FOLDER,
        "create",
        version(CREATE_FOLDER, 2),
        mapOf("folder_path" to listOf(parent), "name" to listOf(name), "force_parent" to false, "additional" to FileAdditional),
    ).optJSONArray("folders"),
).firstOrNull()

/** Gives the file or folder at [path] the name [name], in the same folder. */
suspend fun DsmClient.renameFile(path: String, name: String): NasFile? = filesOf(
    call(
        RENAME,
        "rename",
        version(RENAME, 2),
        mapOf("path" to listOf(path), "name" to listOf(name), "additional" to FileAdditional),
    ).optJSONArray("files"),
).firstOrNull()

/** Deletes [paths], folders with everything in them; [progress] gets 0..1 as DSM counts it. */
suspend fun DsmClient.deleteFiles(paths: List<String>, progress: (Float) -> Unit = {}) {
    val version = version(DELETE, 2)
    val task = call(DELETE, "start", version, mapOf("path" to paths, "recursive" to true, "accurate_progress" to false))
        .optString("taskid")
    follow(DELETE, version, task, progress)
}

/**
 * Copies [paths] into [destination], or moves them there with [move]. With [overwrite] null DSM
 * stops at a name that is there already (error 1003); true replaces it, false skips it.
 */
suspend fun DsmClient.copyFiles(
    paths: List<String>,
    destination: String,
    move: Boolean,
    overwrite: Boolean? = null,
    progress: (Float) -> Unit = {},
) {
    val version = version(COPY_MOVE, 3)
    val task = call(
        COPY_MOVE,
        "start",
        version,
        mapOf(
            "path" to paths,
            "dest_folder_path" to destination,
            "remove_src" to move,
            "accurate_progress" to false,
            "overwrite" to overwrite,
        ),
    ).optString("taskid")
    follow(COPY_MOVE, version, task, progress)
}

/** What [paths] hold, all levels down, as File Station's Properties counts it. */
suspend fun DsmClient.folderSize(paths: List<String>): FolderSize {
    val version = version(DIR_SIZE, 2)
    val task = call(DIR_SIZE, "start", version, mapOf("path" to paths)).optString("taskid")
    return folderSizeOf(follow(DIR_SIZE, version, task) {})
}

internal fun folderSizeOf(status: JSONObject) = FolderSize(
    bytes = status.optLong("total_size"),
    files = status.optLong("num_file"),
    folders = status.optLong("num_dir"),
)

/**
 * Searches [folders] and every folder in them for names that hold [words] (DSM puts `*` around words that have no `*`
 * or `?`). [found] gets what DSM found so far each time it is asked, at most [SEARCH_LIMIT], and true once DSM is done
 * or the limit is reached. The search is stopped and cleaned away on DSM at the end, or when the caller is cancelled.
 */
suspend fun DsmClient.searchFiles(folders: List<String>, words: String, found: (List<NasFile>, Boolean) -> Unit) {
    val version = version(SEARCH, 2)
    val task = call(SEARCH, "start", version, mapOf("folder_path" to folders, "recursive" to true, "pattern" to words))
        .optString("taskid")
    if (task.isEmpty()) throw DsmError.NotDsm("no task id from $SEARCH")
    try {
        while (true) {
            val page = call(
                SEARCH,
                "list",
                version,
                mapOf("taskid" to task, "offset" to 0, "limit" to SEARCH_LIMIT, "additional" to FileAdditional),
            )
            val files = filesOf(page.optJSONArray("files"))
            val done = page.optBoolean("finished") || files.size >= SEARCH_LIMIT
            found(files, done)
            if (done) return
            delay(TASK_POLL_MS)
        }
    } finally {
        withContext(NonCancellable) {
            runCatching { call(SEARCH, "stop", version, mapOf("taskid" to task)) }
            runCatching { call(SEARCH, "clean", version, mapOf("taskid" to task)) }
        }
    }
}

/**
 * Packs [paths] into the zip [destination], a whole path ("/photo/2026.zip"). DSM's defaults, as its Compress dialog
 * has them: zip, moderate, and a zip there already gets the files added.
 */
suspend fun DsmClient.compressFiles(paths: List<String>, destination: String, progress: (Float) -> Unit = {}) {
    val version = version(COMPRESS, 3)
    val task = call(COMPRESS, "start", version, mapOf("path" to paths, "dest_file_path" to destination)).optString("taskid")
    follow(COMPRESS, version, task, progress)
}

/**
 * Unpacks the archive [file] into [destination], or into a new folder named after the archive there with [subfolder];
 * names there already are kept. A locked archive needs its [password]: without it, or with a wrong one, DSM refuses
 * with [WRONG_ARCHIVE_PASSWORD].
 */
suspend fun DsmClient.extractArchive(
    file: String,
    destination: String,
    subfolder: Boolean,
    password: String? = null,
    progress: (Float) -> Unit = {},
) {
    val version = version(EXTRACT, 2)
    val task = call(
        EXTRACT,
        "start",
        version,
        mapOf(
            "file_path" to file,
            "dest_folder_path" to destination,
            "overwrite" to false,
            "keep_dir" to true,
            "create_subfolder" to subfolder,
            "password" to password,
        ),
    ).optString("taskid")
    follow(EXTRACT, version, task, progress)
}

/** DSM's code for an archive whose password is missing or wrong. */
const val WRONG_ARCHIVE_PASSWORD = 1403

/**
 * Follows the DSM task [task] of [api] until it ends and returns its last status; stops it on DSM when the caller is
 * cancelled.
 */
private suspend fun DsmClient.follow(api: String, version: Int, task: String, progress: (Float) -> Unit): JSONObject {
    if (task.isEmpty()) throw DsmError.NotDsm("no task id from $api")
    try {
        while (true) {
            val status = call(api, "status", version, mapOf("taskid" to task))
            taskProgress(status)?.let(progress)
            if (status.optBoolean("finished")) return status
            delay(TASK_POLL_MS)
        }
    } catch (e: CancellationException) {
        withContext(NonCancellable) { runCatching { call(api, "stop", version, mapOf("taskid" to task)) } }
        throw e
    }
}

/** How far a task got, 0..1, when DSM says. */
internal fun taskProgress(status: JSONObject): Float? =
    status.optDouble("progress").takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0f, 1f)

/** The sharing links this account made, by name. */
suspend fun DsmClient.shareLinks(): List<ShareLink> = linksOf(
    call(
        SHARING,
        "list",
        version(SHARING, 3),
        mapOf("offset" to 0, "limit" to LIST_LIMIT, "sort_by" to "name", "sort_direction" to "asc", "force_clean" to false),
    ).optJSONArray("links"),
)

/** A new link to [path] that opens it for whoever has the link. */
suspend fun DsmClient.createShareLink(path: String): ShareLink {
    val version = version(SHARING, 3)
    val data = inOlderFormOnRefusal(listOf(path), path) { value -> call(SHARING, "create", version, mapOf("path" to value)) }
    val first = data.optJSONArray("links")?.optJSONObject(0)
    first?.optJSONObject("error")?.let { throw DsmError.common(SHARING, it.optInt("code")) }
    return linksOf(data.optJSONArray("links")).firstOrNull() ?: throw DsmError.NotDsm("no link from $SHARING")
}

/** Ends the link [id]: it stops opening anything. */
suspend fun DsmClient.deleteShareLink(id: String) {
    val version = version(SHARING, 3)
    inOlderFormOnRefusal(listOf(id), id) { value -> call(SHARING, "delete", version, mapOf("id" to value)) }
}

/** The folders kept in File Station's favorites, in the owner's order. */
suspend fun DsmClient.favoriteFolders(): List<FavoriteFolder> = favoritesOf(
    call(FAVORITE, "list", version(FAVORITE, 2), mapOf("offset" to 0, "limit" to LIST_LIMIT, "status_filter" to "all"))
        .optJSONArray("favorites"),
)

/** Keeps the folder [path] in the favorites as [name], after the others. */
suspend fun DsmClient.addFavorite(path: String, name: String) {
    call(FAVORITE, "add", version(FAVORITE, 2), mapOf("path" to path, "name" to name, "index" to -1))
}

suspend fun DsmClient.removeFavorite(path: String) {
    call(FAVORITE, "delete", version(FAVORITE, 2), mapOf("path" to path))
}

/**
 * Calls [block] with [first], the form DSM's web pages send; when DSM says it cannot read that
 * parameter, once more with [older], the form of the older File Station API.
 */
internal suspend fun <T> inOlderFormOnRefusal(first: Any, older: Any, block: suspend (Any) -> T): T = try {
    block(first)
} catch (e: DsmError.Api) {
    if (e.code !in BadParameter) throw e
    block(older)
}

internal fun filesOf(array: JSONArray?): List<NasFile> = array.objects().mapNotNull { item ->
    val path = item.optString("path").ifEmpty { return@mapNotNull null }
    val folder = item.optBoolean("isdir")
    val extra = item.optJSONObject("additional")
    val volume = extra?.optJSONObject("volume_status")
    NasFile(
        path = path,
        name = item.optString("name").ifEmpty { path.substringAfterLast('/') },
        folder = folder,
        size = if (folder) null else extra?.optLong("size", -1L)?.takeIf { it >= 0 },
        modified = extra?.optJSONObject("time")?.optLong("mtime", 0L)?.takeIf { it > 0 }?.times(1_000),
        free = volume?.optLong("freespace", -1L)?.takeIf { it >= 0 },
        capacity = volume?.optLong("totalspace", -1L)?.takeIf { it > 0 },
    )
}

internal fun linksOf(array: JSONArray?): List<ShareLink> = array.objects().mapNotNull { item ->
    val id = item.optString("id").ifEmpty { return@mapNotNull null }
    val url = item.optString("url").ifEmpty { return@mapNotNull null }
    val path = item.optString("path")
    ShareLink(
        id = id,
        url = url,
        path = path,
        name = item.optString("name").ifEmpty { path.substringAfterLast('/') },
        folder = item.optBoolean("isFolder"),
        expires = item.optString("date_expired").takeIf { it.isNotBlank() && it != "0" },
        password = item.optBoolean("has_password"),
        valid = item.optString("status", "valid") == "valid",
    )
}

internal fun favoritesOf(array: JSONArray?): List<FavoriteFolder> = array.objects().mapNotNull { item ->
    val path = item.optString("path").ifEmpty { return@mapNotNull null }
    FavoriteFolder(path, item.optString("name").ifEmpty { path.substringAfterLast('/') }, item.optString("status") == "broken")
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
