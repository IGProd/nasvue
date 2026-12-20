package com.igprod.solaris.core.model

/**
 * Antivirus Essential's state as its Overview page shows it. [status] is DSM's word: secure, preparing, scanning,
 * updating, infected or completed (a scan ended, waiting for OK), danger (files it could not handle), reprocessing,
 * scan_failed, update_failed, local_update_failed, installvirusdef, licenseexpired, licenseinvalid, timeerror,
 * mydserror.
 */
data class AntivirusState(
    val status: String,
    /** A scan in progress that the owner paused. */
    val paused: Boolean = false,
    val scanned: Long = 0,
    /** Infected files the scan handled (quarantined or left, as the settings say). */
    val handled: Long = 0,
    /** Infected files it could not handle. */
    val failed: Long = 0,
    /** Files one scan round goes through; 0 while DSM counts them. */
    val total: Long = 0,
    val round: Int = 0,
    val rounds: Int = 0,
    /** Release of the virus definitions as DSM gives it ("2026-12-4 21:05"); null when DSM does not know it. */
    val definitions: String? = null,
    /** Definitions DSM calls obsolete. */
    val definitionsOld: Boolean = false,
    val quarantined: Int = 0,
    /** Bytes of new definitions downloaded, of [download], while updating. */
    val downloaded: Long = 0,
    val download: Long = 0,
    /** Days left of a paid or trial licence: "0" or "Unknown" stop scans after one ends, as DSM's page does. */
    val licenceDays: String = "",
    val canPause: Boolean = true,
    val canStop: Boolean = true,
) {
    val scanning: Boolean get() = status == "scanning" || status == "preparing"
    val updating: Boolean get() = status == "updating"

    /** Whether a full or system scan can start now, as DSM's page enables its scan buttons. */
    val canScan: Boolean
        get() = when (status) {
            "secure", "scan_failed", "local_update_failed" -> true
            "infected", "completed", "danger" -> licenceDays != "0" && licenceDays != "Unknown"
            else -> false
        }

    /** The share done of a scan (all rounds) or of an update, 0 to 1; null when DSM gives no count yet. */
    val progress: Float?
        get() = when {
            scanning && total > 0 && scanned > 0 && rounds > 0 ->
                ((round - 1).coerceAtLeast(0).toFloat() / rounds + scanned.toFloat() / (total * rounds)).coerceIn(0f, 0.99f)
            updating && download > 0 -> (downloaded.toFloat() / download).coerceIn(0f, 1f)
            else -> null
        }
}

/**
 * A file Antivirus Essential moved to quarantine, at its shared folder path. [name] (the stored file's name) and
 * [volume] are how DSM finds it to delete or restore it.
 */
data class QuarantinedFile(val path: String, val threat: String, val time: String, val name: String = "", val volume: String = "")

/**
 * Antivirus Essential's settings. [virusAction] is DSM's word, quarantine_it or do_nothing; the others are its
 * switches: the allow list, only the listed file types, smart scan, and new definitions before each scan.
 */
data class AntivirusSettings(
    val virusAction: String,
    val allowList: Boolean,
    val listedTypesOnly: Boolean,
    val smartScan: Boolean,
    val updateFirst: Boolean,
)

/** A protocol of VPN Server, as its Overview shows it: on, running (on and working), its clients and addresses. */
data class VpnProtocol(val kind: VpnKind, val enabled: Boolean, val running: Boolean, val clients: Int, val range: String)

/** VPN Server's protocols, with DSM's number for each (prtltype). */
enum class VpnKind(val code: Int) {
    PPTP(1),
    L2TP(2),
    OpenVPN(3),
    ;

    companion object {
        fun of(code: Int): VpnKind? = entries.firstOrNull { it.code == code }
    }
}

/**
 * A Storage Analyzer report: [status] is DSM's word, collect_data while it runs, success, fail, or anything else
 * for ready. [days] are the week days it runs on, Sunday first, when [scheduled].
 */
data class StorageReport(
    val id: Int,
    val name: String,
    val status: String,
    val scheduled: Boolean,
    val days: List<Int>,
    val hour: Int,
    val minute: Int,
    /** Whether a finished report can be opened. */
    val ready: Boolean,
) {
    val running: Boolean get() = status == "collect_data"
}

/** Universal Search's indexing: [status] is DSM's word (finished, processing, paused, checking, need_reindex, error). */
data class SearchIndex(val status: String, val folders: List<IndexedFolder>)

/** A folder Universal Search indexes, what it indexes there, and its own status word. */
data class IndexedFolder(
    val path: String,
    val name: String,
    val status: String,
    val documents: Boolean,
    val photos: Boolean,
    val music: Boolean,
    val videos: Boolean,
)

/** DHCP Server on one wired interface (IPv4), as the package's server list shows it. */
data class DhcpInterface(
    /** DSM's name for the interface: eth0, bond0, ovs_eth0… */
    val ifname: String,
    val enabled: Boolean,
    val primaryDns: String,
    val secondaryDns: String,
    /** The address ranges the server lends. */
    val subnets: List<DhcpSubnet>,
    /** The devices it lent an address to. */
    val clients: List<DhcpClient> = emptyList(),
    /** The addresses it keeps for one device each. */
    val reservations: List<DhcpReservation> = emptyList(),
)

/** One range of a DHCP server: [leaseSeconds] is how long a device keeps an address, when DSM says. */
data class DhcpSubnet(
    val start: String,
    val end: String,
    val netmask: String,
    val gateway: String,
    val active: Boolean,
    val leaseSeconds: Long?,
)

/** A device with an address from the server: [mac] is DSM's client id, [expires] its own words for the end of the lease. */
data class DhcpClient(val mac: String, val ip: String, val hostname: String, val expires: String)

/** An address the server keeps for the device with [mac]. */
data class DhcpReservation(val mac: String, val ip: String, val hostname: String)

/** DNS Server: whether it resolves the names it does not hold, through which forwarders, and its zones. */
data class DnsServer(
    /** Resolution service: null when the NAS did not say. */
    val resolution: Boolean?,
    val forwarding: Boolean,
    val forwarders: List<String>,
    val zones: List<DnsZone>,
)

/** A zone of DNS Server: [type] is master, slave or forward; [domainType] forward or reverse. */
data class DnsZone(
    /** DSM's id of the zone. */
    val name: String,
    val type: String,
    /** The domain the zone answers for. */
    val domain: String,
    val enabled: Boolean,
    val domainType: String,
    val readOnly: Boolean,
)

/** A resource record of a zone, as DNS Server lists it: [full] is the whole record line DSM deletes it by. */
data class DnsRecord(val owner: String, val ttl: String, val type: String, val info: String, val full: String)
