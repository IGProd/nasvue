package com.igprod.solaris.core.model

/**
 * One reading of the NAS's load, as DSM's Resource Monitor takes it every few seconds. Percentages
 * are 0..100, rates bytes per second, sizes bytes.
 */
data class LiveSample(
    val cpuPercent: Int,
    val ramPercent: Int,
    /** Traffic of all network interfaces together, bytes per second. */
    val receivedPerSecond: Long,
    val sentPerSecond: Long,
    /** How busy the drives are together (share of time they work), and what they read and write. */
    val diskPercent: Int = 0,
    val diskReadPerSecond: Long = 0,
    val diskWritePerSecond: Long = 0,
    val cpu: CpuLoad = CpuLoad(),
    val memory: MemoryUse = MemoryUse(),
    /** Each network interface (eth0, bond0…), without the total. */
    val interfaces: List<InterfaceTraffic> = emptyList(),
    val drives: List<DriveActivity> = emptyList(),
    val volumes: List<DriveActivity> = emptyList(),
    /** When the NAS took this reading, seconds since 1970 by its clock; 0 when DSM does not say. */
    val takenAt: Long = 0,
)

/** CPU load by kind, and the load averages over 1, 5 and 15 minutes (processes waiting to run). */
data class CpuLoad(
    val userPercent: Int = 0,
    val systemPercent: Int = 0,
    val otherPercent: Int = 0,
    val loadAverage1: Float = 0f,
    val loadAverage5: Float = 0f,
    val loadAverage15: Float = 0f,
)

/** Memory as DSM counts it: [installedBytes] in the NAS, [totalBytes] the system can use. */
data class MemoryUse(
    val installedBytes: Long = 0,
    val totalBytes: Long = 0,
    val availableBytes: Long = 0,
    val cachedBytes: Long = 0,
    val bufferBytes: Long = 0,
    val swapTotalBytes: Long = 0,
    val swapPercent: Int = 0,
) {
    /** Memory programs hold: neither free nor cache. */
    val usedBytes: Long get() = (totalBytes - availableBytes - cachedBytes - bufferBytes).coerceAtLeast(0)
}

data class InterfaceTraffic(val name: String, val receivedPerSecond: Long, val sentPerSecond: Long)

/** A drive or a volume: how busy it is and what it reads and writes per second. */
data class DriveActivity(val name: String, val percent: Int, val readPerSecond: Long, val writePerSecond: Long)
