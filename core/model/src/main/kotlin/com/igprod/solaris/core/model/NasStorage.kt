package com.igprod.solaris.core.model

/** What Storage Manager shows: the storage pools, the volumes on them and the drives under them. */
/** A USB or eSATA drive, or an SD card, plugged into the NAS (Control Panel > External Devices). */
data class ExternalDrive(
    /** DSM's id, which eject takes. */
    val id: String,
    /** DSM's name for it: "USB Disk 1". */
    val title: String,
    /** Maker and model, as the drive tells them; empty when unknown. */
    val product: String,
    val sizeBytes: Long,
    /** DSM's kind: usbDisk, sdCard or eSataDisk. */
    val kind: String,
    /** DSM's word: normal, formatting… */
    val status: String,
    /** The shared folder it shows as (usbshare1); empty when none. */
    val share: String,
) {
    val esata: Boolean get() = kind == "eSataDisk"
}

data class NasStorage(
    val pools: List<StoragePool>,
    val volumes: List<StorageVolume>,
    val drives: List<StorageDrive>,
    /** Drives kept as hot spares. */
    val hotSpares: Int = 0,
    /** SSD caches. */
    val caches: Int = 0,
) {
    val used: Long get() = volumes.sumOf { it.used }
    val total: Long get() = volumes.sumOf { it.total }

    /** The worst of what the pools, the volumes and the drives say. */
    val health: NasHealth
        get() = (pools.map { it.health } + volumes.map { it.health } + drives.map { it.health }).maxOrNull() ?: NasHealth.Healthy

    /** Something runs on the storage now (a check, a repair, a S.M.A.R.T. test): worth reading again soon. */
    val busy: Boolean get() = pools.any { it.busy } || volumes.any { it.busy } || drives.any { it.testing }

    fun pool(id: String): StoragePool? = pools.firstOrNull { it.id == id }
    fun drive(id: String): StorageDrive? = drives.firstOrNull { it.id == id }
}

/** A storage pool: drives joined in one RAID, holding the volumes. */
data class StoragePool(
    val id: String,
    /** DSM's number for it, as in "Storage Pool 1". */
    val number: Int,
    /** What the owner wrote about it in DSM; often empty. */
    val description: String,
    /** DSM's word for its RAID: basic, raid_1, shr_with_1_disk_protect… */
    val raid: String,
    /** DSM's word for its state: normal, degraded, crashed… */
    val status: String,
    val health: NasHealth,
    val used: Long,
    val total: Long,
    /** Ids of its drives ("sata1"). */
    val drives: List<String>,
    /** What DSM does on it now (none, data_scrubbing, expanding, repairing…). */
    val step: String,
    /** How far [step] is, 0 to 1, when DSM says. */
    val progress: Float?,
    /** Data scrubbing: whether the owner can start it by hand, and DSM's word for where it is. */
    val canScrub: Boolean,
    val scrubbing: String,
    /** When data scrubbing last ended, in epoch seconds; 0 when it never ran. */
    val lastScrub: Long,
    /** "single" when the pool is one RAID; data scrubbing goes through the volume API then. */
    val raidType: String = "",
    /** What the pool holds when it holds one thing only ("volume_1", "iscsilun_1"); often empty. */
    val deployPath: String = "",
) {
    val scrubbingRunning: Boolean get() = scrubbing.endsWith("_running")
    val busy: Boolean get() = (step.isNotEmpty() && step != "none") || scrubbingRunning
}

/** A volume: where the shared folders live ("/volume1"). */
data class StorageVolume(
    val id: String,
    /** DSM's number for it, as in "Volume 1". */
    val number: Int,
    /** Where it is mounted: "/volume1". */
    val path: String,
    val description: String,
    /** Id of its storage pool. */
    val pool: String,
    /** btrfs, ext4… */
    val fileSystem: String,
    val status: String,
    val health: NasHealth,
    val used: Long,
    val total: Long,
    val step: String,
    val progress: Float?,
) {
    val busy: Boolean get() = step.isNotEmpty() && step != "none"
}

/** A drive in a bay, an M.2 slot or an expansion unit. */
data class StorageDrive(
    val id: String,
    /** For the S.M.A.R.T. calls: "/dev/sata1". */
    val device: String,
    /** As DSM names it: "Drive 1", "M.2 Drive 1". */
    val name: String,
    val model: String,
    val size: Long,
    /** Degrees Celsius; null when DSM does not say. */
    val temperature: Int?,
    /** DSM's word for the drive: normal, warning, crashed, failing… */
    val status: String,
    val health: NasHealth,
    /** S.M.A.R.T.'s word: normal, warning, abnormal, failing… */
    val smart: String,
    val ssd: Boolean,
    /** SATA, NVMe, SAS… */
    val kind: String,
    /** Id of the pool it serves ("reuse_1"); empty when it serves none. */
    val pool: String,
    val badSectors: Int,
    /** Remaining life in percent, for drives that report it. */
    val life: Int?,
    val canTest: Boolean,
    val testing: Boolean,
    /** How far the S.M.A.R.T. test is, 0 to 1, when DSM says. */
    val testProgress: Float?,
)
