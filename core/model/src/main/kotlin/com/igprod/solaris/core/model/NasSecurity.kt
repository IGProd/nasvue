package com.igprod.solaris.core.model

/** The Security Center: Security Advisor's last scan, Auto Block and the firewall. */
data class NasSecurity(
    /** Null when this account may not read Security Advisor. */
    val scan: SecurityScan?,
    /** Null when this account may not read Auto Block. */
    val autoBlock: AutoBlock?,
    /** How many addresses Auto Block keeps out now; null when unknown. */
    val blocked: Int?,
    /** Null when this account may not read the firewall. */
    val firewall: Boolean?,
    val firewallProfile: String = "",
) {
    /** The worst of the scan's findings, a firewall that is off and an Auto Block that is off. */
    val health: NasHealth
        get() = listOfNotNull(
            scan?.health,
            NasHealth.Warning.takeIf { firewall == false },
            NasHealth.Warning.takeIf { autoBlock?.enabled == false },
        ).maxOrNull() ?: NasHealth.Healthy
}

/** Security Advisor's scan: where it is, and what each category of checks found. */
data class SecurityScan(
    /** running, stopping or updating while it works; firstScan before the first scan; afterwards the word of its outcome. */
    val status: String,
    /** 0 to 100 while a scan runs. */
    val progress: Int,
    /** Seconds since 1970 when the last scan ended; null when none did. */
    val lastScan: Long?,
    val categories: List<ScanCategory>,
) {
    val running: Boolean get() = status in RunningWords
    val neverRan: Boolean get() = lastScan == null && status == FIRST_SCAN

    /** Failed checks that need a look, across the categories. */
    val problems: Int get() = categories.sumOf { it.problems }

    val health: NasHealth get() = categories.map { it.health }.maxOrNull() ?: NasHealth.Healthy

    private companion object {
        const val FIRST_SCAN = "firstScan"
        val RunningWords = setOf("running", "stopping", "updating")
    }
}

/** One category of Security Advisor's checks: malware, systemCheck, userInfo, network, update or securitySetting. */
data class ScanCategory(
    val id: String,
    /** 0 to 100; 100 when its checks are done. */
    val progress: Int,
    /** How many checks the category has. */
    val total: Int,
    /** Failed checks by how bad they are; only counts above zero. */
    val failed: Map<ScanSeverity, Int>,
) {
    val problems: Int get() = failed.filterKeys { it.problem }.values.sum()

    val health: NasHealth
        get() = when {
            failed.keys.any { it.critical } -> NasHealth.Critical
            problems > 0 -> NasHealth.Warning
            else -> NasHealth.Healthy
        }
}

/** How bad a failed check is, in Security Advisor's words, worst first. */
enum class ScanSeverity(val word: String, val problem: Boolean, val critical: Boolean) {
    Danger("danger", problem = true, critical = true),
    Risk("risk", problem = true, critical = true),
    Warning("warning", problem = true, critical = false),
    OutOfDate("outOfDate", problem = true, critical = false),
    Info("info", problem = false, critical = false),
    Safe("safe", problem = false, critical = false),
    ;

    companion object {
        fun of(word: String): ScanSeverity? = entries.firstOrNull { it.word == word }
    }
}

/** One check of Security Advisor and what it found in the last scan. */
data class ScanCheck(
    val id: String,
    val category: String,
    val severity: ScanSeverity,
    /** pass, fail, running, or another word of DSM. */
    val status: String,
    /** What the check found, in DSM's words when the texts could be read. */
    val text: String,
    /** Why the check matters; empty when unknown. */
    val purpose: String,
) {
    val passed: Boolean get() = status == "pass"
    val running: Boolean get() = status == "running"
}

/** Auto Block: an address that fails to sign in [attempts] times within [withinMinutes] is kept out. */
data class AutoBlock(
    val enabled: Boolean,
    val attempts: Int,
    val withinMinutes: Int,
    /** When true, a block ends after [expireDays] days; otherwise it lasts until removed. */
    val expires: Boolean,
    val expireDays: Int,
)

/** An address on Auto Block's block list. */
data class BlockedAddress(
    val ip: String,
    /** Seconds since 1970 when it was blocked; null when unknown. */
    val since: Long?,
    /** Seconds since 1970 when the block ends; null when it lasts until removed. */
    val until: Long?,
)

/**
 * Account Protection (DSM's SmartBlock): a client that fails to sign in too often is locked out for a while, by
 * the [untrusted] rule, or by the [trusted] one for a client that signed in before.
 */
data class AccountProtection(val enabled: Boolean, val untrusted: LockRule, val trusted: LockRule)

/** [tries] failed sign-ins within [minutes] minutes lock the client out for [lockMinutes] minutes. */
data class LockRule(val tries: Int, val minutes: Int, val lockMinutes: Int)

/** An account locked out on an untrusted client, or a [trusted] client locked out, by Account Protection. */
data class LockedClient(
    /** DSM's id: the account's uid on an untrusted client, the client's id on a trusted one. */
    val id: String,
    /** The account, or the trusted client's name. */
    val name: String,
    /** Seconds since 1970 when it was locked; null when unknown. */
    val since: Long?,
    val ip: String,
    /** The browser or app that tried. */
    val agent: String,
    val trusted: Boolean,
)

/** DoS protection of one network interface ([adapter]: DSM's name, eth0, bond0, pppoe…). */
data class DosProtection(val adapter: String, val on: Boolean)

/** Someone connected to the NAS now, as DSM's Resource Monitor > Connections lists it. */
data class NasConnection(
    /** The account. */
    val who: String,
    /** The address it comes from. */
    val from: String,
    /** The service: "HTTP/HTTPS" for DSM and its apps, otherwise "SMB", "AFP", "FTP", "rsync"… */
    val type: String,
    /** What a web connection runs (DSM, an app); empty for the other services. */
    val description: String,
    /** How long it has been connected, in seconds by the NAS's clock; null when DSM does not say. */
    val seconds: Long?,
    /** DSM's id of a web connection's device; empty for the other services. */
    val deviceId: String,
    /** The process of a service connection; 0 for a web one. */
    val pid: Long,
    /** Whether DSM can end it ("Kick"). */
    val canEnd: Boolean,
    /** The connection this app is using. */
    val current: Boolean,
) {
    val web: Boolean get() = type == "HTTP/HTTPS"
}
