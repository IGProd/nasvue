package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.DockerContainer
import com.igprod.solaris.core.model.DockerCpuPriority
import com.igprod.solaris.core.model.DockerImage
import com.igprod.solaris.core.model.DockerLogLine
import com.igprod.solaris.core.model.DockerPort
import com.igprod.solaris.core.model.DockerProject
import com.igprod.solaris.core.model.DockerSettings
import com.igprod.solaris.core.model.DockerVariable
import com.igprod.solaris.core.model.DockerVolume
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream

/*
 * Container Manager (Docker), through the calls of its own DSM app: containers with what they use,
 * Compose projects and images; start, stop, restart and delete; a container's log and settings; image
 * update and import.
 */

private const val CONTAINER = "SYNO.Docker.Container"
private const val RESOURCE = "SYNO.Docker.Container.Resource"
private const val CONTAINER_LOG = "SYNO.Docker.Container.Log"
private const val IMAGE = "SYNO.Docker.Image"
private const val PROJECT = "SYNO.Docker.Project"

/** Starting, stopping or deleting waits for Docker, which can take a while for a large container. */
private const val DOCKER_TIMEOUT_MS = 120_000

/** Loading a saved image into Docker reads the whole archive: up to half an hour for a large one. */
private const val IMAGE_LOAD_TIMEOUT_MS = 1_800_000

/** How often an image update's state is read, as Container Manager reads it (every 5 s). */
private const val UPGRADE_POLL_MS = 5_000L

/** The only tag Container Manager updates: it offers Update for `latest` alone. */
const val UPDATABLE_TAG = "latest"

/** The lines of a log read at a time: the newest ones. */

/** The containers, with what each running one uses, from one request. */
suspend fun DsmClient.containers(): List<DockerContainer> {
    val (list, use) = compound(
        listOf(
            DsmCall(CONTAINER, "list", 1, mapOf("limit" to -1, "offset" to 0, "type" to "all")),
            DsmCall(RESOURCE, "get", 1),
        ),
    )
    return containersOf(list.getOrThrow(), use.getOrNull())
}

enum class ContainerAction(internal val method: String) { Start("start"), Stop("stop"), Restart("restart") }

suspend fun DsmClient.actOnContainer(name: String, action: ContainerAction) {
    call(CONTAINER, action.method, 1, mapOf("name" to name), timeoutMillis = DOCKER_TIMEOUT_MS)
}

/** Deletes the stopped container [name]; its image stays. */
suspend fun DsmClient.deleteContainer(name: String) {
    call(CONTAINER, "delete", 1, mapOf("name" to name, "force" to false), timeoutMillis = DOCKER_TIMEOUT_MS)
}

/** The newest lines of the container [name], newest first. */
/**
 * Which lines of a container's log to read, as Container Manager filters them: [keyword], the days
 * [from] and [to] (`yyyy-MM-dd`, empty for no bound), [stream] (`stdout`, `stderr`, or empty for
 * both) and the [page] of [LOG_PAGE] lines, newest first.
 */
data class LogQuery(
    val keyword: String = "",
    val from: String = "",
    val to: String = "",
    val stream: String = "",
    val page: Int = 0,
)

/** One page of a container's log and how many lines match the query in all. */
data class DockerLogPage(val lines: List<DockerLogLine>, val total: Int)

/** Lines in one page of a container's log. */
const val LOG_PAGE = 100

/** One page of the log of the container [name], the way Container Manager's Log tab reads it. */
suspend fun DsmClient.containerLog(name: String, query: LogQuery = LogQuery()): DockerLogPage {
    val data = call(
        CONTAINER_LOG,
        "get",
        1,
        mapOf(
            "name" to name,
            "from" to query.from,
            "to" to query.to,
            "level" to query.stream,
            "keyword" to query.keyword,
            "sort_dir" to "DESC",
            "offset" to query.page * LOG_PAGE,
            "limit" to LOG_PAGE,
        ),
    )
    val lines = logLinesOf(data.optJSONArray("logs"))
    return DockerLogPage(lines, data.optInt("total", query.page * LOG_PAGE + lines.size))
}

suspend fun DsmClient.dockerImages(): List<DockerImage> =
    imagesOf(call(IMAGE, "list", 1, mapOf("limit" to -1, "offset" to 0, "show_dsm" to false)).optJSONArray("images"))

/** Deletes the image [repository]:[tag]; Docker refuses while a container uses it. */
suspend fun DsmClient.deleteImage(repository: String, tag: String) {
    call(IMAGE, "delete", 1, mapOf("name" to repository, "tag" to tag), timeoutMillis = DOCKER_TIMEOUT_MS)
}

/**
 * Updates the image [repository] to the registry's newest [UPDATABLE_TAG], as Container Manager's Update does:
 * starts the update, then reads its state until Docker says it is finished. [progress] gets 0..1 while
 * the new image downloads, null in the other steps.
 */
suspend fun DsmClient.upgradeImage(repository: String, progress: (Float?) -> Unit = {}) {
    val task = call(IMAGE, "upgrade_start", 1, mapOf("repository" to repository), timeoutMillis = DOCKER_TIMEOUT_MS)
        .optString("task_id").ifEmpty { throw DsmError.NotDsm("no update task") }
    while (true) {
        val status = call(IMAGE, "upgrade_status", 1, mapOf("task_id" to task))
        if (status.optBoolean("finished")) return
        progress(upgradeFraction(status))
        delay(UPGRADE_POLL_MS)
    }
}

/** How far the download of an update is (0..1), or null when Docker is at another step. */
internal fun upgradeFraction(status: JSONObject): Float? {
    if (status.optString("state") != "PULLING_IMAGE") return null
    val total = status.optDouble("total", 0.0)
    if (total.isNaN() || total.isInfinite() || total <= 0) return null
    return (status.optDouble("current", 0.0) / total).toFloat().coerceIn(0f, 1f)
}

/** Loads into Docker the image saved in the NAS file [path] (a `docker save` archive), as Container Manager's Import does. */
suspend fun DsmClient.importImage(path: String) {
    call(IMAGE, "import", 1, mapOf("path" to path), timeoutMillis = IMAGE_LOAD_TIMEOUT_MS)
}

/** Sends [size] bytes of [source], a saved image named [name] on the phone, for Docker to load (Import > From the computer). */
suspend fun DsmClient.uploadImage(name: String, size: Long, source: InputStream, progress: (sent: Long) -> Unit = {}) {
    sendFile(IMAGE, "upload", 1, emptyList(), "filename", name, size, source, progress, answerMillis = IMAGE_LOAD_TIMEOUT_MS)
}

/**
 * A container's Container Manager profile, read to be changed: [settings] as Nasvue shows them, and
 * everything else kept as DSM wrote it, to be sent back unchanged.
 */
class ContainerProfile internal constructor(internal val json: JSONObject) {
    val settings: DockerSettings = settingsOf(json)
}

/** The settings of the container [name], as Container Manager's settings window reads them. */
suspend fun DsmClient.containerProfile(name: String): ContainerProfile =
    ContainerProfile(call(CONTAINER, "get", 1, mapOf("name" to name)).optJSONObject("profile") ?: throw DsmError.NotDsm("no profile for $name"))

/**
 * Gives the stopped container [name] the [settings], renamed when their name differs: the whole profile,
 * as Container Manager's settings window sends it (see [profileToSend]). DSM refuses while it runs.
 */
suspend fun DsmClient.saveContainerSettings(name: String, profile: ContainerProfile, settings: DockerSettings) {
    val changed = profileWith(profile.json, settings)
    call(
        CONTAINER,
        "set",
        1,
        mapOf("name" to name, "edit_name" to settings.name, "profile" to RawParam(profileToSend(changed).toString())),
        timeoutMillis = DOCKER_TIMEOUT_MS,
    )
}

private const val MB = 1_024L * 1_024L

/** The settings Nasvue shows, read from a container's [profile]. */
internal fun settingsOf(profile: JSONObject): DockerSettings {
    val cpu = profile.optInt("cpu_priority", 0)
    val memory = profile.optLong("memory_limit", 0L)
    return DockerSettings(
        name = profile.optString("name").removePrefix("/"),
        autoRestart = profile.optBoolean("enable_restart_policy"),
        // DSM's window counts the limit as on only when both are set.
        limited = cpu != 0 && memory != 0L,
        cpuPriority = DockerCpuPriority.entries.firstOrNull { it.value == cpu } ?: DockerCpuPriority.Medium,
        memoryMb = memory / MB,
        ports = profile.optJSONArray("port_bindings").objects().mapNotNull(::portOf),
        volumes = profile.optJSONArray("volume_bindings").objects().mapNotNull(::volumeOf),
        variables = profile.optJSONArray("env_variables").objects()
            .map { DockerVariable(it.optString("key"), it.optString("value")) }
            .filter { it.key.isNotEmpty() },
    )
}

private fun portOf(item: JSONObject): DockerPort? {
    val container = item.opt("container_port")?.toString()?.toIntOrNull() ?: return null
    val host = item.opt("host_port")?.toString()?.toIntOrNull()?.takeIf { it > 0 }
    return DockerPort(host, container, item.optString("type").ifEmpty { "tcp" })
}

private fun volumeOf(item: JSONObject): DockerVolume? {
    val share = item.optString("host_volume_file")
    val path = share.ifEmpty { item.optString("host_absolute_path") }.ifEmpty { return null }
    return DockerVolume(path, item.optString("mount_point"), item.optString("type") == "ro", absolute = share.isEmpty())
}

/**
 * [profile] with [settings] written in and every other field as it was. A port or volume the owner did not
 * change keeps DSM's own entry (with the fields Nasvue does not show); a new one is written as DSM's
 * window writes it.
 */
internal fun profileWith(profile: JSONObject, settings: DockerSettings): JSONObject {
    val out = JSONObject(profile.toString())
    out.put("name", settings.name)
    out.put("enable_restart_policy", settings.autoRestart)
    out.put("cpu_priority", if (settings.limited) settings.cpuPriority.value else 0)
    out.put("memory_limit", if (settings.limited) settings.memoryMb * MB else 0L)
    val oldPorts = profile.optJSONArray("port_bindings").objects()
    out.put(
        "port_bindings",
        JSONArray(
            settings.ports.map { port ->
                oldPorts.firstOrNull { portOf(it) == port }
                    ?: JSONObject().put("host_port", port.host ?: 0).put("container_port", port.container).put("type", port.protocol)
            },
        ),
    )
    val oldVolumes = profile.optJSONArray("volume_bindings").objects()
    out.put(
        "volume_bindings",
        JSONArray(
            settings.volumes.map { volume ->
                oldVolumes.firstOrNull { volumeOf(it) == volume } ?: JSONObject().apply {
                    put(if (volume.absolute) "host_absolute_path" else "host_volume_file", volume.nasPath)
                    put("mount_point", volume.mountPath)
                    put("type", if (volume.readOnly) "ro" else "rw")
                    // A path DSM knew keeps what it was (a folder or a file); Nasvue adds folders.
                    put("is_directory", oldVolumes.firstOrNull { volumeOf(it)?.nasPath == volume.nasPath }?.optBoolean("is_directory", true) ?: true)
                }
            },
        ),
    )
    out.put("env_variables", JSONArray(settings.variables.map { JSONObject().put("key", it.key).put("value", it.value) }))
    return out
}

/**
 * The profile as Container Manager sends it back: without the command, which its window keeps apart, and with a
 * port open to both TCP and UDP as one binding of each.
 */
internal fun profileToSend(profile: JSONObject): JSONObject {
    val sent = JSONObject(profile.toString())
    sent.remove("cmd")
    val ports = sent.optJSONArray("port_bindings") ?: return sent
    val split = JSONArray()
    ports.objects().forEach { port ->
        if (port.optString("type") == "tcp_udp") {
            split.put(JSONObject(port.toString()).put("type", "tcp"))
            split.put(JSONObject(port.toString()).put("type", "udp"))
        } else {
            split.put(port)
        }
    }
    return sent.put("port_bindings", split)
}

suspend fun DsmClient.dockerProjects(): List<DockerProject> = projectsOf(call(PROJECT, "list", 1))

/** Starts or stops every container of the Compose project [id]. */
suspend fun DsmClient.runProject(id: String, run: Boolean) {
    call(PROJECT, if (run) "start" else "stop", 1, mapOf("id" to id), timeoutMillis = DOCKER_TIMEOUT_MS)
}

internal fun containersOf(list: JSONObject, use: JSONObject?): List<DockerContainer> {
    val usage = use?.optJSONArray("resources").objects().associateBy { it.optString("name") }
    return list.optJSONArray("containers").objects().mapNotNull { item ->
        val name = item.optString("name").removePrefix("/").ifEmpty { return@mapNotNull null }
        val state = item.optJSONObject("State")
        val status = item.optString("status").ifEmpty { item.optString("state") }.ifEmpty { state?.optString("Status").orEmpty() }
        val running = state?.optBoolean("Running") == true || status.equals("running", ignoreCase = true)
        val used = usage[name]
        DockerContainer(
            name = name,
            image = item.optString("image"),
            running = running,
            status = status.ifEmpty { if (running) "running" else "stopped" },
            fromPackage = item.optBoolean("is_package"),
            cpu = used?.optDouble("cpu")?.takeIf { running && !it.isNaN() },
            memory = used?.optLong("memory", -1L)?.takeIf { running && it >= 0 },
        )
    }
}

internal fun imagesOf(array: JSONArray?): List<DockerImage> = array.objects().mapNotNull { item ->
    val repository = item.optString("repository").ifEmpty { return@mapNotNull null }
    val tags = item.optJSONArray("tags")?.let { tags -> (0 until tags.length()).mapNotNull { tags.optString(it).ifEmpty { null } } }.orEmpty()
    DockerImage(
        id = item.optString("id"),
        repository = repository,
        tags = tags,
        size = item.optLong("size", -1L).takeIf { it >= 0 },
        upgradable = item.optBoolean("upgradable"),
    )
}

/** Projects come as an object keyed by their ids (or, on some DSM, as a list). */
internal fun projectsOf(data: JSONObject): List<DockerProject> {
    val items = data.optJSONArray("projects")?.objects()
        ?: data.keys().asSequence().mapNotNull { data.optJSONObject(it) }.toList()
    return items.mapNotNull { item ->
        val id = item.optString("id").ifEmpty { return@mapNotNull null }
        DockerProject(
            id = id,
            name = item.optString("name").ifEmpty { id },
            status = item.optString("status"),
            path = item.optString("share_path").ifEmpty { item.optString("path") },
            containers = item.optJSONArray("containerIds")?.length() ?: 0,
        )
    }.sortedBy { it.name.lowercase() }
}

internal fun logLinesOf(array: JSONArray?): List<DockerLogLine> = array.objects().map { item ->
    DockerLogLine(
        time = item.optString("created"),
        text = item.optString("text").replace(TerminalCodes, "").trimEnd(),
        error = item.optString("stream") == "stderr",
    )
}

/** Colour and cursor codes of terminals in a log line; DSM removes them before it shows the line. */
private val TerminalCodes = Regex(
    "[\\u001B\\u009B][\\[\\]()#;?]*(?:(?:(?:(?:;[-a-zA-Z\\d/#&.:=?%@~_]+)*|[a-zA-Z\\d]+(?:;[-a-zA-Z\\d/#&.:=?%@~_]*)*)?\\u0007)" +
        "|(?:(?:\\d{1,4}(?:;\\d{0,4})*)?[\\dA-PR-TZcf-ntqry=><~]))",
)

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
