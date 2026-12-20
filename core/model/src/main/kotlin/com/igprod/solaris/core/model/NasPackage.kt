package com.igprod.solaris.core.model

/** Where a package of the NAS stands. */
enum class PackageState { Running, Stopped, Broken, Busy, NotInstalled }

/**
 * A package: installed on the NAS, offered by Synology's Package Center for this model, or both, with
 * [update] when the catalog's version is newer than the one installed.
 */
data class NasPackage(
    val id: String,
    val name: String,
    val description: String,
    /** The installed version, or the catalog's for a package not installed, as DSM writes it ("4.0.4-27894"). */
    val version: String,
    val state: PackageState,
    /** A service the owner starts and stops; false for packages that only bring tools (Node.js, Python). */
    val startable: Boolean = false,
    /** The newer version the catalog offers, or null. */
    val update: String? = null,
    /** Size of the catalog's download, bytes, or null. */
    val downloadBytes: Long? = null,
    val beta: Boolean = false,
    val maintainer: String = "",
    /** DSM web apps of the package, which open it in DSM. */
    val dsmApps: List<String> = emptyList(),
    /** Packages it needs installed first. */
    val needs: List<String> = emptyList(),
    /** Catalog categories ("multimedia", "backup", ...). */
    val categories: List<String> = emptyList(),
    /** The catalog's names of [categories], by id, in the NAS's language: what DSM's Package Center shows. */
    val categoryNames: Map<String, String> = emptyMap(),
) {
    val installed: Boolean get() = state != PackageState.NotInstalled
}

/** How far an install or an update of a package went. */
sealed interface PackageProgress {
    /** DSM fetches the package from Synology; [fraction] is 0 to 1. */
    data class Downloading(val fraction: Float) : PackageProgress

    data object Installing : PackageProgress
}
