package com.igprod.solaris

import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.PackageState

/** The Nasvue screen for what a package does, when the app has one. */
internal fun NasPackage.screen(): Screen? = when (id) {
    "ContainerManager", "Docker" -> Screen.Docker
    "LogCenter" -> Screen.Logs
    "DownloadStation" -> Screen.Downloads
    "FileStation" -> Screen.Files
    "StorageManager" -> Screen.Storage
    // The Backup screen lists Hyper Backup's tasks and Cloud Sync's connections (pause, resume).
    "HyperBackup", "CloudSync" -> Screen.Backup
    // QuickConnect's switch and ID: the Network screen's QuickConnect section, on its own.
    "QuickConnect" -> Screen.QuickConnect
    "AntiVirus" -> Screen.Antivirus
    "VPNCenter" -> Screen.Vpn
    "StorageAnalyzer" -> Screen.StorageAnalyzer
    "SynoFinder" -> Screen.UniversalSearch
    "DhcpServer" -> Screen.Dhcp
    "DNSServer" -> Screen.Dns
    // Synology Photos is the app's own gallery, never its web page.
    "SynologyPhotos" -> Screen.Photos
    // SMB Service has no page of its own in DSM (its settings sit in Control Panel); Nasvue gives it one.
    "SMBService" -> Screen.Smb
    else -> null
}

/**
 * Opens a package the owner tapped: its Nasvue screen; a stopped package opens Package Center, where it starts.
 * Nasvue never opens DSM's pages (the app manages the NAS itself), so a package without a
 * Nasvue screen shows no Open.
 */
internal fun NasPackage.openWith(open: (Screen) -> Unit) {
    if (state == PackageState.Stopped) return open(Screen.Packages)
    screen()?.let(open)
}
