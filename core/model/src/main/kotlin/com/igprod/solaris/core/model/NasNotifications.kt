package com.igprod.solaris.core.model

/** A notification of DSM's notification center (the bell of DSM's desktop). */
data class NasNotification(
    /** The app that sent it, by DSM's class name ("SYNO.SDS.StorageManager.Instance"); often empty. */
    val app: String,
    val title: String,
    val body: String,
    val level: LogLevel,
    /** When DSM sent it, in epoch seconds. */
    val time: Long,
)
