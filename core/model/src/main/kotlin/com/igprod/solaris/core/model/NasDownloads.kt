package com.igprod.solaris.core.model

/** Where a task of Download Station stands, from DSM's numbers. */
enum class DownloadStatus { Waiting, Downloading, Paused, Finishing, Finished, Checking, Seeding, Extracting, Error }

/** A task of Download Station: a file, a torrent or a link it downloads to [destination]. */
data class DownloadTask(
    val id: String,
    val title: String,
    /** Bytes; 0 while Download Station does not know yet. */
    val size: Long,
    val downloaded: Long,
    /** Bytes a second. */
    val speedDown: Long,
    val speedUp: Long,
    val status: DownloadStatus,
    /** bt, http, ftp, nzb… */
    val type: String,
    /** The shared folder path it saves to, as Download Station writes it ("downloads/films"). */
    val destination: String,
    val owner: String = "",
) {
    /** 0 to 1, or null while the size is unknown. */
    val progress: Float? get() = if (size > 0) (downloaded.toFloat() / size).coerceIn(0f, 1f) else null
    val done: Boolean get() = status == DownloadStatus.Finished || status == DownloadStatus.Seeding
}

/** What every task downloads and uploads together, bytes a second. */
data class DownloadSpeeds(val down: Long, val up: Long)
