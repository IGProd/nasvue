package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.PackageProgress
import com.igprod.solaris.core.model.PackageState
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/*
 * Package Center, through the calls DSM's own Package Center makes: the installed packages, the
 * catalog Synology offers for this model, start and stop, and install, update and uninstall. An
 * install is the download DSM makes itself (the phone sends no file), then DSM's check and install.
 */

private const val PACKAGE = "SYNO.Core.Package"
private const val SERVER = "SYNO.Core.Package.Server"
private const val CONTROL = "SYNO.Core.Package.Control"
private const val INSTALLATION = "SYNO.Core.Package.Installation"
private const val DOWNLOAD = "SYNO.Core.Package.Installation.Download"
private const val UNINSTALLATION = "SYNO.Core.Package.Uninstallation"
private const val VOLUME = "SYNO.Core.Package.Setting.Volume"

private const val POLL_MS = 1_000L

/** Installing waits for DSM to finish, which can take minutes for a large package. */
private const val INSTALL_TIMEOUT_MS = 600_000

private val Additional = listOf(
    "description", "description_enu", "dependent_packages", "beta", "distributor", "maintainer", "dsm_apps",
    "status", "startable", "installed_info", "install_type", "autoupdate", "url",
)

/** A package of Synology's catalog, with what installing it needs. */
data class CatalogPackage(
    val info: NasPackage,
    internal val link: String,
    internal val md5: String,
    internal val size: Long,
)

/** The packages installed on the NAS. */
suspend fun DsmClient.installedPackages(): List<NasPackage> =
    installedOf(call(PACKAGE, "list", newest(PACKAGE)?.coerceAtMost(2) ?: 1, mapOf("additional" to Additional)))

/**
 * The catalog Synology offers this NAS, as Package Center shows it. DSM reads it from Synology's
 * servers (and keeps it a while), so the app asks for it only when the owner looks at it.
 */
suspend fun DsmClient.packageCatalog(): List<CatalogPackage> =
    catalogOf(call(SERVER, "list", newest(SERVER)?.coerceAtMost(2) ?: 1, mapOf("blforcereload" to false, "blloadothers" to false)))

/** Installed packages with their catalog updates, then the catalog's packages not installed, by name. */
fun mergePackages(installed: List<NasPackage>, catalog: List<CatalogPackage>): List<NasPackage> {
    val offered = catalog.associateBy { it.info.id }
    val mine = installed.map { nas ->
        val newer = offered[nas.id]?.info?.version?.takeIf { compareVersions(it, nas.version) > 0 }
        nas.copy(
            update = newer,
            downloadBytes = offered[nas.id]?.size,
            categories = offered[nas.id]?.info?.categories.orEmpty(),
            categoryNames = offered[nas.id]?.info?.categoryNames.orEmpty(),
        )
    }
    val ids = installed.mapTo(HashSet()) { it.id }
    return (mine + catalog.filter { it.info.id !in ids }.map { it.info }).sortedBy { it.name.lowercase() }
}

suspend fun DsmClient.startPackage(id: String) {
    call(CONTROL, "start", 1, mapOf("id" to id), INSTALL_TIMEOUT_MS)
}

suspend fun DsmClient.stopPackage(id: String) {
    call(CONTROL, "stop", 1, mapOf("id" to id), INSTALL_TIMEOUT_MS)
}

/** Removes the package and its settings from the NAS. */
suspend fun DsmClient.uninstallPackage(id: String) {
    call(UNINSTALLATION, "uninstall", 1, mapOf("id" to id, "dsm_apps" to ""), INSTALL_TIMEOUT_MS)
}

/**
 * Installs [target] the way Package Center does: the packages it needs first (from [catalog], unless
 * [installed] has them), then DSM downloads it, checks it and installs it on DSM's install volume,
 * and starts it. [onProgress] follows each package by id.
 */
suspend fun DsmClient.installPackage(
    target: CatalogPackage,
    catalog: List<CatalogPackage>,
    installed: Set<String>,
    onProgress: (id: String, PackageProgress) -> Unit,
) {
    val done = installed.toMutableSet()
    target.info.needs.filter { it !in done }.forEach { need ->
        val dependency = catalog.firstOrNull { it.info.id == need } ?: throw DsmError.Unsupported(need)
        installPackage(dependency, catalog, done, onProgress)
        done += need
    }
    val task = fetch(target) { onProgress(target.info.id, it) }
    val file = call(DOWNLOAD, "check", 1, mapOf("taskid" to task)).optString("filename")
    if (file.isEmpty()) throw DsmError.NotDsm("no downloaded package")
    onProgress(target.info.id, PackageProgress.Installing)
    val volume = installVolume()
    compound(
        listOf(
            DsmCall(
                INSTALLATION,
                "check",
                1,
                mapOf(
                    "id" to target.info.id,
                    "install_type" to "",
                    "install_on_cold_storage" to false,
                    "breakpkgs" to null,
                    "blCheckDep" to false,
                    "replacepkgs" to null,
                ),
            ),
            DsmCall(
                INSTALLATION,
                "install",
                1,
                mapOf(
                    "type" to 0,
                    "volume_path" to volume,
                    "path" to file,
                    "check_codesign" to true,
                    "force" to true,
                    "installrunpackage" to true,
                    "extra_values" to "{}",
                ),
            ),
        ),
        stopOnError = true,
        timeoutMillis = INSTALL_TIMEOUT_MS,
    ).forEach { it.getOrThrow() }
}

/** Updates [target] to the catalog's version: DSM downloads it, then upgrades in place and starts it again. */
suspend fun DsmClient.updatePackage(target: CatalogPackage, onProgress: (PackageProgress) -> Unit) {
    val task = fetch(target, onProgress)
    onProgress(PackageProgress.Installing)
    call(
        INSTALLATION,
        "upgrade",
        1,
        mapOf(
            "type" to 0,
            "check_codesign" to false,
            "force" to false,
            "installrunpackage" to true,
            "task_id" to task,
            "extra_values" to "{}",
        ),
        INSTALL_TIMEOUT_MS,
    )
}

/** Has DSM download [target] from Synology and returns DSM's task id once the file is there. */
private suspend fun DsmClient.fetch(target: CatalogPackage, onProgress: (PackageProgress) -> Unit): String {
    onProgress(PackageProgress.Downloading(0f))
    val task = call(
        INSTALLATION,
        "install",
        1,
        mapOf(
            "operation" to "install",
            "type" to 0,
            "blqinst" to false,
            "url" to target.link,
            "name" to target.info.id,
            "checksum" to target.md5,
            "filesize" to target.size,
        ),
    ).optString("taskid").ifEmpty { throw DsmError.NotDsm("no download task") }
    while (true) {
        val status = call(INSTALLATION, "status", 1, mapOf("task_id" to task))
        if (status.optBoolean("finished")) return task
        onProgress(PackageProgress.Downloading(status.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f)))
        delay(POLL_MS)
    }
}

/** DSM's volume for new packages; the first volume when DSM asks each time (error 4501). */
private suspend fun DsmClient.installVolume(): String =
    runCatching { call(VOLUME, "get", 1).optString("default_vol") }.getOrNull()?.takeIf { it.isNotEmpty() } ?: "/volume1"

internal fun installedOf(data: JSONObject): List<NasPackage> = data.optJSONArray("packages").objects().mapNotNull { item ->
    val id = item.optString("id").ifEmpty { return@mapNotNull null }
    val more = item.optJSONObject("additional") ?: JSONObject()
    val status = more.optString("status").ifEmpty { item.optString("status") }.lowercase()
    val broken = more.optJSONObject("installed_info")?.optBoolean("is_broken") == true
    NasPackage(
        id = id,
        name = item.optString("name").ifEmpty { id },
        description = more.optString("description").ifEmpty { more.optString("description_enu") },
        version = item.optString("version"),
        state = when {
            broken || "broken" in status -> PackageState.Broken
            status == "running" -> PackageState.Running
            status in BusyStates -> PackageState.Busy
            else -> PackageState.Stopped
        },
        startable = more.optBoolean("startable"),
        beta = more.optBoolean("beta"),
        maintainer = more.optString("maintainer").ifEmpty { more.optString("distributor") },
        dsmApps = more.optString("dsm_apps").split(' ').filter { it.isNotBlank() },
        needs = more.opt("dependent_packages").names(),
    )
}

internal fun catalogOf(data: JSONObject): List<CatalogPackage> {
    // The catalog's categories ({id, dname}): DSM's Package Center shows these names, in the NAS's language.
    val names = data.optJSONArray("categories").objects().associate { it.optString("id") to it.optString("dname") }
        .filter { (id, name) -> id.isNotEmpty() && name.isNotEmpty() }
    return (data.optJSONArray("packages").objects() + data.optJSONArray("beta_packages").objects()).mapNotNull { item ->
        val id = item.optString("id").ifEmpty { item.optString("package") }.ifEmpty { return@mapNotNull null }
        val link = item.optString("link")
        val categories = item.opt("category").names()
        CatalogPackage(
            info = NasPackage(
                id = id,
                name = item.optString("dname").ifEmpty { id },
                description = item.optString("desc"),
                version = item.optString("version"),
                state = PackageState.NotInstalled,
                startable = item.optBoolean("start", true),
                downloadBytes = item.optLong("size").takeIf { it > 0 },
                beta = item.optBoolean("beta"),
                maintainer = item.optString("maintainer"),
                needs = item.opt("deppkgs").names(),
                categories = categories,
                categoryNames = categories.mapNotNull { category -> names[category]?.let { category to it } }.toMap(),
            ),
            link = link,
            md5 = item.optString("md5"),
            size = item.optLong("size"),
        )
    }.distinctBy { it.info.id }
}

/** Compares DSM versions ("4.0.4-27894") part by part as numbers; text parts compare as text. */
fun compareVersions(a: String, b: String): Int {
    val left = a.split('.', '-')
    val right = b.split('.', '-')
    for (i in 0 until maxOf(left.size, right.size)) {
        val x = left.getOrNull(i).orEmpty()
        val y = right.getOrNull(i).orEmpty()
        val order = when {
            x.toLongOrNull() != null && y.toLongOrNull() != null -> x.toLong().compareTo(y.toLong())
            else -> x.compareTo(y)
        }
        if (order != 0) return order
    }
    return 0
}

/** States DSM reports while it works on a package. */
private val BusyStates = setOf("installing", "upgrading", "uninstalling", "starting", "stopping", "repairing", "updating")

/** Names from a JSON array of strings, the keys of a JSON object, or a comma/space separated text. */
private fun Any?.names(): List<String> = when (this) {
    is JSONArray -> (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }
    is JSONObject -> keys().asSequence().toList()
    is String -> split(',', ' ').map(String::trim).filter(String::isNotEmpty)
    else -> emptyList()
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

/**
 * Solaris screens that read the API of a package: each shows only on a NAS that has one of
 * [packages] installed (running or not). The other screens read DSM itself and show on every NAS.
 */
enum class PackageFeature(val packages: Set<String>) {
    Backup(setOf("HyperBackup", "CloudSync")),
    Docker(setOf("ContainerManager", "Docker")),
    Downloads(setOf("DownloadStation")),
    Antivirus(setOf("AntiVirus")),
    Vpn(setOf("VPNCenter")),
    StorageAnalyzer(setOf("StorageAnalyzer")),
    UniversalSearch(setOf("SynoFinder")),
    Dhcp(setOf("DhcpServer")),
    Dns(setOf("DNSServer")),
    Photos(setOf("SynologyPhotos")),
}

/** Whether one of [feature]'s packages is installed; false while the packages are not known yet. */
fun List<NasPackage>?.has(feature: PackageFeature): Boolean =
    this?.any { it.installed && it.id in feature.packages } == true
