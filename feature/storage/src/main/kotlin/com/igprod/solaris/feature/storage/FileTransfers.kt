package com.igprod.solaris.feature.storage

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.igprod.solaris.core.dsm.ActionJournal
import com.igprod.solaris.core.dsm.DsmError
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

enum class TransferKind { Upload, Download, Open }

sealed interface TransferState {
    data object Waiting : TransferState
    data object Running : TransferState
    data object Done : TransferState

    /** The upload was refused: the folder has a file of that name. */
    data object Exists : TransferState
    data class Failed(val failure: Failure) : TransferState
    data object Cancelled : TransferState
}

/**
 * An upload to the NAS, a download from it, or a file fetched to be opened on the phone. [nasPath]
 * is the folder an upload goes to, or the path a download comes from.
 */
data class Transfer(
    val id: Long,
    val kind: TransferKind,
    val name: String,
    val nasPath: String,
    val size: Long?,
    val done: Long = 0,
    val state: TransferState = TransferState.Waiting,
    /** Where the file is on the phone once it is there: the document chosen, or the copy to open. */
    val local: Uri? = null,
) {
    val finished: Boolean get() = state != TransferState.Waiting && state != TransferState.Running
}

/**
 * Uploads and downloads of the app, one after the other so the NAS and the phone's link are not
 * shared out. They live as long as the app does, not as long as a screen, so leaving Files does not
 * stop them.
 */
class FileTransfers private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val repository = NasRepository.get(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lane = Semaphore(1)
    private val jobs = ConcurrentHashMap<Long, Job>()

    /** The phone's side of each transfer: the document picked for an upload, or the one written by a download. */
    private val phoneSide = ConcurrentHashMap<Long, Uri>()
    private val ids = AtomicLong()

    private val state = MutableStateFlow<List<Transfer>>(emptyList())
    val transfers: StateFlow<List<Transfer>> = state.asStateFlow()

    private val changedFolders = MutableSharedFlow<String>(extraBufferCapacity = 16)

    /** NAS folders an upload just added a file to. */
    val folderChanges: SharedFlow<String> = changedFolders.asSharedFlow()

    private val fetched = MutableSharedFlow<Transfer>(extraBufferCapacity = 4)

    /** Files fetched to be opened, as each arrives, for the screen to hand to a viewer. */
    val readyToOpen: SharedFlow<Transfer> = fetched.asSharedFlow()

    /** True while an upload or a download runs or waits (files fetched to open do not count). */
    val busy: Boolean get() = state.value.any { it.kind != TransferKind.Open && !it.finished }

    init {
        // Android notifications follow the transfers from the first one on, whatever page is open.
        scope.launch { TransferNotices(appContext).follow(transfers) }
    }

    /** Sends each of [documents] to the NAS folder [folder]. */
    fun upload(documents: List<Uri>, folder: String) {
        documents.forEach { document ->
            val (name, size) = describe(document)
            val transfer = add(TransferKind.Upload, name, folder, size)
            phoneSide[transfer.id] = document
            run(transfer.id) { send(transfer, overwrite = false) }
        }
    }

    /** Sends an upload the NAS refused again, replacing the file of the same name. */
    fun replace(id: Long) {
        val transfer = state.value.firstOrNull { it.id == id && it.state == TransferState.Exists } ?: return
        change(id) { it.copy(state = TransferState.Waiting, done = 0) }
        run(id) { send(transfer, overwrite = true) }
    }

    /** Writes the NAS file [file] into [document], a document the owner created; a folder comes as a ZIP. */
    fun download(file: NasFile, document: Uri) {
        val transfer = add(TransferKind.Download, file.name, file.path, file.size)
        phoneSide[transfer.id] = document
        run(transfer.id) {
            try {
                val written = repository.withClient { client ->
                    appContext.contentResolver.openOutputStream(document, "wt")?.use { sink ->
                        client.download(file.path, sink) { received -> progress(transfer.id, received) }
                    } ?: throw FileNotFoundException(document.toString())
                }
                change(transfer.id) { it.copy(done = written, state = TransferState.Done, local = document) }
            } catch (e: Throwable) {
                // Half a file is no file: the empty or partial document goes.
                runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, document) }
                throw e
            }
        }
    }

    /** Fetches [file] into the app's cache and announces it on [readyToOpen]. */
    fun open(file: NasFile) {
        val transfer = add(TransferKind.Open, file.name, file.path, file.size)
        run(transfer.id) {
            val folder = File(appContext.cacheDir, "$OPEN_FOLDER/${transfer.id}")
            // Earlier copies are not needed once the owner opens something else.
            File(appContext.cacheDir, OPEN_FOLDER).listFiles()?.forEach { old ->
                if (old.name.toLongOrNull()?.let { id -> state.value.none { it.id == id && !it.finished } } != false) old.deleteRecursively()
            }
            state.update { list -> list.map { if (it.kind == TransferKind.Open && it.finished) it.copy(local = null) else it } }
            folder.mkdirs()
            val copy = File(folder, file.name.replace('/', '_'))
            val written = repository.withClient { client ->
                FileOutputStream(copy).use { sink -> client.download(file.path, sink) { received -> progress(transfer.id, received) } }
            }
            val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.files", copy)
            change(transfer.id) { it.copy(done = written, state = TransferState.Done, local = uri) }
            state.value.firstOrNull { it.id == transfer.id }?.let { fetched.tryEmit(it) }
        }
    }

    fun cancel(id: Long) {
        jobs.remove(id)?.cancel()
        change(id) { if (it.finished) it else it.copy(state = TransferState.Cancelled) }
    }

    /** Takes the finished transfers off the list. */
    fun clearFinished() {
        state.update { list -> list.filterNot { it.finished } }
    }

    private suspend fun send(transfer: Transfer, overwrite: Boolean) {
        val document = phoneSide[transfer.id] ?: return
        try {
            repository.withClient { client ->
                // Opened inside the call, so signing in again starts from the first byte.
                appContext.contentResolver.openInputStream(document)?.use { source ->
                    client.upload(transfer.nasPath, transfer.name, transfer.size ?: -1L, overwrite, source) { sent ->
                        progress(transfer.id, sent)
                    }
                } ?: throw FileNotFoundException(document.toString())
            }
        } catch (e: DsmError.Api) {
            if (e.code != FILE_EXISTS) throw e
            change(transfer.id) { it.copy(state = TransferState.Exists) }
            return
        }
        change(transfer.id) { it.copy(done = it.size ?: it.done, state = TransferState.Done) }
        changedFolders.tryEmit(transfer.nasPath)
    }

    private fun run(id: Long, work: suspend () -> Unit) {
        // Started once it is on the map, so a quick end cannot leave it there.
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                lane.withPermit {
                    change(id) { it.copy(state = TransferState.Running) }
                    work()
                }
            } catch (e: CancellationException) {
                change(id) { if (it.finished) it else it.copy(state = TransferState.Cancelled) }
                throw e
            } catch (e: Exception) {
                change(id) { it.copy(state = TransferState.Failed(e.failure())) }
            } finally {
                jobs.remove(id)
                lastShown.remove(id)
                state.value.firstOrNull { it.id == id }?.let(::journal)
            }
        }
        jobs[id] = job
        job.start()
    }

    /** An upload or a download that ended, for the Activity tab's live list; opened files are only looked at. */
    private fun journal(transfer: Transfer) {
        val ok = when (transfer.state) {
            TransferState.Done -> true
            is TransferState.Failed -> false
            else -> return
        }
        val title = when (transfer.kind) {
            TransferKind.Upload -> appContext.getString(R.string.transfers_journal_upload, transfer.name)
            TransferKind.Download -> appContext.getString(R.string.transfers_journal_download, transfer.name)
            TransferKind.Open -> return
        }
        val folder = if (transfer.kind == TransferKind.Upload) transfer.nasPath else transfer.nasPath.substringBeforeLast('/', "/")
        ActionJournal.record(title, folder, ok)
    }

    private val lastShown = ConcurrentHashMap<Long, Long>()

    /** Progress, at most a few times a second: a large file has thousands of chunks. */
    private fun progress(id: Long, bytes: Long) {
        val now = SystemClock.elapsedRealtime()
        val last = lastShown[id] ?: 0L
        if (now - last < PROGRESS_EVERY_MS) return
        lastShown[id] = now
        change(id) { it.copy(done = bytes) }
    }

    private fun add(kind: TransferKind, name: String, nasPath: String, size: Long?): Transfer {
        val transfer = Transfer(ids.incrementAndGet(), kind, name, nasPath, size)
        state.update { it + transfer }
        return transfer
    }

    private fun change(id: Long, edit: (Transfer) -> Transfer) {
        state.update { list -> list.map { if (it.id == id) edit(it) else it } }
    }

    /** The name and size the document's app gives, when it does. */
    private fun describe(document: Uri): Pair<String, Long?> {
        runCatching {
            appContext.contentResolver.query(document, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { row ->
                if (row.moveToFirst()) {
                    val name = row.getString(0)?.takeIf { it.isNotBlank() }
                    val size = if (row.isNull(1)) null else row.getLong(1).takeIf { it >= 0 }
                    if (name != null) return name to size
                }
            }
        }
        return (document.lastPathSegment?.substringAfterLast('/') ?: "file") to null
    }

    companion object {
        /** File Station's answer to a name that is there already. */
        private const val FILE_EXISTS = 414
        private const val PROGRESS_EVERY_MS = 250L
        private const val OPEN_FOLDER = "open"

        @Volatile
        private var instance: FileTransfers? = null

        fun get(context: Context): FileTransfers = instance ?: synchronized(this) {
            instance ?: FileTransfers(context).also { instance = it }
        }
    }
}
