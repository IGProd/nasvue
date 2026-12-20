package com.igprod.solaris.feature.storage

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.DsmClient
import com.igprod.solaris.core.dsm.DsmError
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.checkShareChange
import com.igprod.solaris.core.dsm.WRONG_SHARE_KEY
import com.igprod.solaris.core.dsm.checkShareDelete
import com.igprod.solaris.core.dsm.checkShareLock
import com.igprod.solaris.core.dsm.confirmPassword
import com.igprod.solaris.core.dsm.createShare
import com.igprod.solaris.core.dsm.deleteShare
import com.igprod.solaris.core.dsm.deleteShareSnapshots
import com.igprod.solaris.core.dsm.eject
import com.igprod.solaris.core.dsm.emptyRecycleBin
import com.igprod.solaris.core.dsm.externalDrives
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.lockShare
import com.igprod.solaris.core.dsm.saveShare
import com.igprod.solaris.core.dsm.saveShareSnapshot
import com.igprod.solaris.core.dsm.shareSnapshots
import com.igprod.solaris.core.dsm.shares
import com.igprod.solaris.core.dsm.showShareSnapshots
import com.igprod.solaris.core.dsm.smartTest
import com.igprod.solaris.core.dsm.startScrubbing
import com.igprod.solaris.core.dsm.stopScrubbing
import com.igprod.solaris.core.dsm.storage
import com.igprod.solaris.core.dsm.takeShareSnapshot
import com.igprod.solaris.core.dsm.unlockShare
import com.igprod.solaris.core.model.ExternalDrive
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasShare
import com.igprod.solaris.core.model.NasStorage
import com.igprod.solaris.core.model.ShareCheck
import com.igprod.solaris.core.model.ShareEdit
import com.igprod.solaris.core.model.ShareSnapshot
import com.igprod.solaris.core.model.ShareSnapshots
import com.igprod.solaris.core.model.StorageDrive
import com.igprod.solaris.core.model.StoragePool
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StorageNotice(@StringRes val text: Int, val subject: String, val failure: Failure? = null)

/** What Storage Health shows. */
data class StorageUiState(
    val loading: Boolean = true,
    /** Null until the NAS answers; the last answer stays while a later read fails. */
    val storage: NasStorage? = null,
    val failure: Failure? = null,
    /** Pools ("pool:id"), drives ("drive:id") and shared folders ("share:name") with an action on its way. */
    val working: Set<String> = emptySet(),
    val notice: StorageNotice? = null,
    /** The shared folders, null until the NAS answers; the last answer stays while a later read fails. */
    val shares: List<NasShare>? = null,
    val sharesFailure: Failure? = null,
    /** What DSM said before a change or a deletion, while the owner reads it. */
    val shareReview: ShareReview? = null,
    /** USB and eSATA drives and SD cards plugged in; null until DSM answers, and on a NAS (or account) it does not. */
    val externalDrives: List<ExternalDrive>? = null,
    /** The snapshots of the shared folder whose page was opened last; null until DSM answers. */
    val snapshots: ShareSnapshots? = null,
    val snapshotsFailure: Failure? = null,
)

/** DSM's [check] of a change of [share] to [edit], or of its deletion when [edit] is null. */
data class ShareReview(val share: NasShare, val edit: ShareEdit?, val check: ShareCheck, val lock: Boolean = false)

internal val StoragePool.key: String get() = "pool:$id"
internal val StorageDrive.key: String get() = "drive:$id"
internal val NasShare.key: String get() = shareKey(name)
internal val ExternalDrive.key: String get() = "external:$id"
internal fun shareKey(name: String): String = "share:$name"
internal const val NEW_SHARE_KEY = "share:"

/** The snapshots of shared folder [share] shown in it or hidden. */
internal fun snapshotsKey(share: String): String = "snapshots:$share"

/** A snapshot of shared folder [share] on its way. */
internal fun newSnapshotKey(share: String): String = "snapshots:$share:new"

/** A change or a deletion of [snapshot] of shared folder [share]. */
internal fun snapshotKey(share: String, snapshot: ShareSnapshot): String = "snapshot:$share/${snapshot.name}"

/** DSM's "shared folder exists" (SYNO.Core.Share create). */
private const val SHARE_EXISTS = 3301

/**
 * Storage Manager: pools, volumes and drives, data scrubbing and S.M.A.R.T. tests; and Control Panel's
 * shared folders: new, change, delete.
 */
class StorageViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(StorageUiState())
    val uiState: StateFlow<StorageUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val kept = repository.kept { it.storage() }
            val keptShares = repository.kept { it.shares() }
            state.update { it.copy(storage = it.storage ?: kept, shares = it.shares ?: keptShares) }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true) }
            read()
            state.update { it.copy(loading = false) }
        }
    }

    private suspend fun read() = coroutineScope {
        val shares = async { readShares() }
        val external = async {
            attempt { repository.read { it.externalDrives() } }.onSuccess { drives -> state.update { it.copy(externalDrives = drives) } }
        }
        val result = attempt { repository.read { it.storage() } }
        state.update { it.copy(storage = result.getOrNull() ?: it.storage, failure = result.exceptionOrNull()?.failure()) }
        shares.await()
        external.await()
    }

    /** Ejects [drive], so it can be unplugged safely. */
    fun eject(drive: ExternalDrive) = work(drive.key, R.string.storage_ejected, drive.title) { it.eject(drive) }

    private suspend fun readShares() {
        val result = attempt { repository.read { it.shares() } }
        state.update { it.copy(shares = result.getOrNull() ?: it.shares, sharesFailure = result.exceptionOrNull()?.failure()) }
    }

    /** Reads again at once when the page shows again, then every 2 seconds while a check, a repair or a test runs, every 10 otherwise. */
    suspend fun watch() = beat.run({
        val busy = state.value.storage?.busy == true || state.value.shares.orEmpty().any { it.busy }
        if (busy) LiveRead.BUSY_MS else LiveRead.HEAVY_MS
    }) { read() }

    /** Starts or stops data scrubbing of [pool]; [name] is how the page calls it. */
    fun scrub(pool: StoragePool, start: Boolean, name: String) =
        work(pool.key, if (start) R.string.storage_scrub_started else R.string.storage_scrub_stopped, name) {
            if (start) it.startScrubbing(pool) else it.stopScrubbing(pool)
        }

    fun test(drive: StorageDrive, start: Boolean) =
        work(drive.key, if (start) R.string.storage_test_started else R.string.storage_test_stopped, drive.name) {
            it.smartTest(drive, start)
        }

    /** Makes the shared folder [edit] describes. */
    fun createShare(edit: ShareEdit) = work(NEW_SHARE_KEY, R.string.shares_created, edit.name, failed = ::shareFailure) { it.createShare(edit) }

    /**
     * Asks DSM about changing [share] to [edit] first, as DSM's page does: a change DSM refuses, or
     * one that does more (pausing file services), waits in [StorageUiState.shareReview]; any other is saved.
     */
    fun reviewChange(share: NasShare, edit: ShareEdit) = review(share, edit, then = { saveShare(share, edit) }) { it.checkShareChange(share, edit) }

    /** Saves [edit] on [share]; a new name renames it. */
    fun saveShare(share: NasShare, edit: ShareEdit) =
        work(share.key, R.string.shares_saved, edit.name, failed = ::shareFailure) { it.saveShare(share, edit) }

    /** Asks DSM about deleting [share]; its answer waits in [StorageUiState.shareReview] for the owner. */
    fun reviewDelete(share: NasShare) = review(share, null, then = null) { it.checkShareDelete(share.name) }

    /**
     * Deletes [share] and its files, once DSM takes the account's [password] again, as DSM's own page
     * asks for it. A wrong password deletes nothing.
     */
    fun deleteShare(share: NasShare, password: String) =
        work(share.key, R.string.shares_deleted, share.name, failed = { error -> if (error is PasswordRefused) R.string.shares_password_wrong else R.string.storage_failed }) { client ->
            try {
                client.confirmPassword(password)
            } catch (error: DsmError.Api) {
                throw PasswordRefused(error)
            }
            client.deleteShare(share.name)
        }

    /** Deletes for good what the recycle bin of [share] holds. */
    fun emptyRecycleBin(share: NasShare) = work(share.key, R.string.shares_bin_emptied, share.name) { it.emptyRecycleBin(share.name) }

    /** Unlocks encrypted [share] with its [password] (DSM's Encryption > Mount); a wrong one leaves it locked. */
    fun unlockShare(share: NasShare, password: String) = work(
        share.key,
        R.string.shares_unlock_done,
        share.name,
        failed = { error -> if ((error.failure() as? Failure.Refused)?.code == WRONG_SHARE_KEY) R.string.shares_unlock_wrong else R.string.storage_failed },
    ) { it.unlockShare(share.name, password) }

    /** Asks DSM about locking [share] (Encryption > Unmount); its answer waits for the owner, who confirms it. */
    fun reviewLock(share: NasShare) = review(share, null, then = null, lock = true) { it.checkShareLock(share.name) }

    /** Locks encrypted [share]: its files stay out of reach until it is unlocked again. */
    fun lockShare(share: NasShare) = work(share.key, R.string.shares_lock_done, share.name) { it.lockShare(share.name) }

    fun reviewShown() {
        state.update { it.copy(shareReview = null) }
    }

    /** Reads the snapshots of shared folder [share] for its page; those of another folder go at once. */
    fun openSnapshots(share: String) {
        if (state.value.snapshots?.share != share) state.update { it.copy(snapshots = null, snapshotsFailure = null) }
        viewModelScope.launch { readSnapshots(share) }
    }

    private suspend fun readSnapshots(share: String) {
        val result = attempt { repository.read { it.shareSnapshots(share) } }
        state.update { current ->
            current.copy(
                snapshots = result.getOrNull() ?: current.snapshots?.takeIf { it.share == share },
                snapshotsFailure = result.exceptionOrNull()?.failure(),
            )
        }
    }

    /** Takes a snapshot of [share] now; a [lock]ed one stays until it is deleted by hand. */
    fun takeSnapshot(share: String, description: String, lock: Boolean) =
        work(newSnapshotKey(share), R.string.snapshots_taken, share, after = { readSnapshots(share) }) { it.takeShareSnapshot(share, description, lock) }

    /** Saves the [description] and the [lock] of [snapshot] of [share]. */
    fun saveSnapshot(share: String, snapshot: ShareSnapshot, description: String, lock: Boolean) =
        work(snapshotKey(share, snapshot), R.string.snapshots_saved, share, after = { readSnapshots(share) }) {
            it.saveShareSnapshot(share, snapshot.name, description, lock)
        }

    /** Deletes [snapshot] of [share]: its copy of the files goes, the folder stays as it is. */
    fun deleteSnapshot(share: String, snapshot: ShareSnapshot) =
        work(snapshotKey(share, snapshot), R.string.snapshots_deleted, share, after = { readSnapshots(share) }) {
            it.deleteShareSnapshots(share, listOf(snapshot.name))
        }

    /** Shows the snapshots of [share] in it, as its "#snapshot" folder, or hides them. */
    fun showSnapshots(share: String, visible: Boolean) =
        work(snapshotsKey(share), if (visible) R.string.snapshots_shown else R.string.snapshots_hidden, share, after = { readSnapshots(share) }) {
            it.showShareSnapshots(share, visible)
        }

    private fun review(share: NasShare, edit: ShareEdit?, then: (() -> Unit)?, lock: Boolean = false, block: suspend (DsmClient) -> ShareCheck) {
        if (share.key in state.value.working) return
        state.update { it.copy(working = it.working + share.key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient(block) }
            state.update { it.copy(working = it.working - share.key) }
            val check = result.getOrElse { error ->
                state.update { it.copy(notice = StorageNotice(R.string.storage_failed, share.name, error.failure())) }
                return@launch
            }
            if (then != null && check.blocking.isEmpty() && check.warnings.isEmpty()) {
                then()
            } else {
                state.update { it.copy(shareReview = ShareReview(share, edit, check, lock)) }
            }
        }
    }

    private fun shareFailure(error: Throwable): Int =
        if ((error.failure() as? Failure.Refused)?.code == SHARE_EXISTS) R.string.shares_exists else R.string.storage_failed

    private fun work(
        key: String,
        @StringRes done: Int,
        subject: String,
        failed: (Throwable) -> Int = { R.string.storage_failed },
        /** What is read again once DSM answered: the storage and the shared folders, unless said otherwise. */
        after: suspend () -> Unit = { read() },
        block: suspend (DsmClient) -> Unit,
    ) {
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { block(it) } }
            // DSM takes a moment to show a started job in load_info.
            if (result.isSuccess) delay(SETTLE_MS)
            after()
            state.update { current ->
                current.copy(
                    working = current.working - key,
                    notice = result.exceptionOrNull()?.let { StorageNotice(failed(it), subject, it.failure()) } ?: StorageNotice(done, subject),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    /** DSM did not take the password typed to delete a shared folder. */
    private class PasswordRefused(cause: DsmError.Api) : Exception(cause.message, cause)

    companion object {
        private const val SETTLE_MS = 2_000L

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { StorageViewModel(repository) }
        }
    }
}
