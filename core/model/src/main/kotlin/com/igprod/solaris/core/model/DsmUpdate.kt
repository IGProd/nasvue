package com.igprod.solaris.core.model

/** Where DSM's own update is, as Control Panel > Update & Restore > DSM Update shows it. */
enum class DsmUpdateStage { UpToDate, Available, Downloading, Downloaded, Installing, Busy }

/** What Synology offers this NAS: an Update of its DSM version, and a newer DSM version ("promotion" in DSM). */
data class DsmUpdateOffer(val update: String? = null, val promotion: String? = null) {
    /** The one the app offers to download: the Update of this version first, as the safer step. */
    val next: String? get() = update ?: promotion

    /** DSM's download target for [next]. */
    val target: String get() = if (update != null || promotion == null) "update" else "promotion"
}

/** The update DSM has downloaded, as its status gives it: what DSM's page checks before it installs. */
data class DsmUpdatePatch(
    val build: Int,
    val nano: Int,
    /** True for a new DSM version, false for an Update of the same version ("smallupdate"). */
    val newVersion: Boolean,
    val rebootNow: Boolean = false,
    val restartAll: Boolean = false,
    val restartSome: Boolean = false,
    /** Packages DSM restarts after a small update, when it restarts only some. */
    val restartPackages: List<String> = emptyList(),
)

/** DSM's update now. */
data class DsmUpdate(
    val stage: DsmUpdateStage,
    /** The update, as DSM names it ("DSM 7.4.1-90080 Update 3"); null when DSM does not say. */
    val version: String? = null,
    /** Download progress, 0 to 100. */
    val percent: Int = 0,
    val patch: DsmUpdatePatch? = null,
    /** MB a volume must have free when DSM is busy for want of space; null when it is busy for another reason. */
    val needsMegabytes: Long? = null,
    /** The last download failed; it can start again. */
    val failed: Boolean = false,
)

/** How the NAS comes back once DSM installed the update. */
enum class DsmUpdateRestart { Reboot, AllServices, SomeServices, None }

/** What DSM says before it installs, as its page shows it in the confirm, the EULA and the warning windows. */
data class DsmUpdateCheck(
    /** False when DSM cannot install now. */
    val canInstall: Boolean = true,
    /** Services and tasks that must finish before DSM installs (its hard check). */
    val running: List<String> = emptyList(),
    /** DSM's own reason it cannot install now. */
    val reason: String? = null,
    /** Services and tasks DSM stops during the update. */
    val stopping: List<String> = emptyList(),
    /** DSM's note on this update when it can go on anyway. */
    val note: String? = null,
    /** The End User License Agreement to accept first; null when DSM does not ask. */
    val terms: String? = null,
    val restart: DsmUpdateRestart = DsmUpdateRestart.AllServices,
    /** What DSM restarts when it restarts only some services and packages. */
    val restarting: List<String> = emptyList(),
)
