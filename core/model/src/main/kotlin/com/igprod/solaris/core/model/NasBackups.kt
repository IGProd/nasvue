package com.igprod.solaris.core.model

/** A backup task of Hyper Backup. */
data class BackupTask(
    val id: Int,
    val name: String,
    /** Hyper Backup's word for whether it can back up: backupable, restore_only, broken, unauthorized… */
    val state: String,
    /** What it does now: none, backup, waiting, detect (integrity check), restore… */
    val status: String,
    /** As DSM writes them; empty when unknown. */
    val lastTime: String,
    val nextTime: String,
    /** How the last backup ended: done, partial, fail, cancel, suspend, none… */
    val lastResult: String,
    /** 0 to 1 while it backs up, when Hyper Backup says. */
    val progress: Float? = null,
) {
    val running: Boolean get() = status.isNotEmpty() && status != "none"
    /** Hyper Backup can back it up now; otherwise it needs the owner in DSM (relink, sign in to the cloud…). */
    val usable: Boolean get() = state.isEmpty() || state == "backupable"
}

/** A connection of Cloud Sync to a cloud account. */
data class CloudConnection(
    val id: Int,
    val name: String,
    /** The cloud, in Cloud Sync's words: dropbox, onedrive, gcs, s3… */
    val cloud: String,
    val account: String,
    /** uptodate, syncing, connecting, suspended, error… */
    val status: String,
    /** Files still to sync. */
    val unfinished: Int,
) {
    val paused: Boolean get() = status == "suspended"
}
