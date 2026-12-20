package com.igprod.solaris.core.model

/**
 * A shared folder, as Control Panel > Shared Folder shows it. Its path on the NAS is
 * "[volume]/[name]".
 */
data class NasShare(
    val name: String,
    val description: String = "",
    /** The volume it lives on, as DSM writes it: "/volume1". */
    val volume: String = "",
    /** Left out of the network neighbourhood of Windows and macOS. */
    val hidden: Boolean = false,
    /** Users do not see the sub-folders and files they may not open. */
    val hideUnreadable: Boolean = false,
    val recycleBin: Boolean = false,
    /** Only administrators may open its recycle bin. */
    val recycleBinAdminOnly: Boolean = false,
    /** Encrypted; [locked] while its key is not given. */
    val encrypted: Boolean = false,
    val locked: Boolean = false,
    /** On Btrfs: data checksums for advanced data integrity. Null when DSM tells nothing (other file systems). */
    val checksum: Boolean? = null,
    /** On Btrfs: files are compressed. Null when DSM tells nothing. */
    val compression: Boolean? = null,
    /** The quota in MB, 0 for none. Null when its volume takes no quota. */
    val quotaMb: Long? = null,
    /** The space it takes in MB, when DSM counts it. */
    val usedMb: Long? = null,
    /** DSM is moving it to another volume or applying a change. */
    val busy: Boolean = false,
    /** On a USB or eSATA drive. */
    val external: Boolean = false,
    /** DSM keeps it read-only, whatever the permissions say. */
    val readOnly: Boolean = false,
    /** On Btrfs: DSM takes snapshots of it (Shared Folder > Snapshots). */
    val snapshots: Boolean = false,
)

/** A snapshot of a shared folder: a read-only copy of its files at [takenAt], as DSM's snapshot list shows it. */
data class ShareSnapshot(
    /** DSM's name for it, the time it was taken where the NAS is and that place's offset: "GMT+01-2026.12.07-03.00.01". */
    val name: String,
    /** When it was taken, in milliseconds since 1970; null when DSM's name does not say. */
    val takenAt: Long?,
    val description: String = "",
    /** DSM's retention rules never delete a locked snapshot. */
    val locked: Boolean = false,
    /** Taken by DSM's snapshot schedule, not by hand. */
    val scheduled: Boolean = false,
)

/**
 * The snapshots of shared folder [share], newest first. [visible] when they show in it as its "#snapshot" folder;
 * null when DSM did not say.
 */
data class ShareSnapshots(val share: String, val snapshots: List<ShareSnapshot>, val visible: Boolean?)

/**
 * A new shared folder, or the settings of one, as the owner fills them in. [checksum], [compression]
 * and [quotaMb] are null where the volume does not offer them (not Btrfs).
 */
data class ShareEdit(
    val name: String,
    val description: String = "",
    val volume: String,
    val hidden: Boolean = false,
    val hideUnreadable: Boolean = false,
    val recycleBin: Boolean = true,
    val recycleBinAdminOnly: Boolean = true,
    val checksum: Boolean? = null,
    val compression: Boolean? = null,
    val quotaMb: Long? = null,
)

/** What DSM answers before a shared folder changes or goes away. */
data class ShareCheck(
    /** Why DSM refuses: nothing happens. */
    val blocking: List<ShareNote> = emptyList(),
    /** What the change does too; the owner confirms it. */
    val warnings: List<ShareNote> = emptyList(),
)

/** One reason in a [ShareCheck]: DSM's [kind] ("warning_homes", "warning_pause_service") and the [names] it gives. */
data class ShareNote(val kind: String, val names: List<String>)
