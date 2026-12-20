package com.igprod.solaris.core.designsystem.component

import androidx.annotation.DrawableRes
import com.igprod.solaris.core.designsystem.R as DesignR

/** The app's own art for a package, by DSM package id; the package box for the others. */
@DrawableRes
fun packageArt(id: String): Int = when {
    id.startsWith("SynologyDrive") -> DesignR.drawable.sol_ic_drive_app
    id == "SynologyPhotos" || id == "SynologyMoments" || id == "PhotoStation" -> DesignR.drawable.sol_ic_photos
    id.startsWith("Surveillance") -> DesignR.drawable.sol_ic_cameras
    id == "DownloadStation" -> DesignR.drawable.sol_ic_download_station
    id in setOf("MediaServer", "AudioStation", "VideoStation", "Plex Media Server", "PlexMediaServer") -> DesignR.drawable.sol_ic_media_server
    id == "ContainerManager" || id == "Docker" -> DesignR.drawable.sol_ic_docker
    id.startsWith("HyperBackup") || id.startsWith("ActiveBackup") || id == "SnapshotReplication" -> DesignR.drawable.sol_ic_backup
    id == "CloudSync" || id == "HybridShare" -> DesignR.drawable.sol_ic_cloud_sync
    id == "USBCopy" -> DesignR.drawable.sol_ic_usb
    id == "LogCenter" -> DesignR.drawable.sol_ic_logs
    id == "FileStation" || id == "TextEditor" || id == "UniversalViewer" -> DesignR.drawable.sol_ic_files
    id == "StorageManager" || id == "StorageAnalyzer" || id == "ScsiTarget" -> DesignR.drawable.sol_ic_storage
    id in setOf("SecureSignIn", "AntiVirus", "SecurityAdvisor", "OAuthService") -> DesignR.drawable.sol_ic_security
    id in setOf("VPNCenter", "WireGuard", "DNSServer", "DhcpServer") -> DesignR.drawable.sol_ic_network
    id == "QuickConnect" -> DesignR.drawable.sol_ic_quickconnect
    id == "SMBService" -> DesignR.drawable.sol_ic_share
    id.startsWith("Node.js") || id.startsWith("PHP") || id.startsWith("Python") || id.startsWith("python") ||
        id == "Perl" || id == "WebStation" -> DesignR.drawable.sol_ic_cube_violet
    else -> DesignR.drawable.sol_ic_packages
}
