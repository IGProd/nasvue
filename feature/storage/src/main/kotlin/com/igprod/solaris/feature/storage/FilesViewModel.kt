package com.igprod.solaris.feature.storage

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.addFavorite
import com.igprod.solaris.core.dsm.WRONG_ARCHIVE_PASSWORD
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.compressFiles
import com.igprod.solaris.core.dsm.copyFiles
import com.igprod.solaris.core.dsm.createFolder
import com.igprod.solaris.core.dsm.createShareLink
import com.igprod.solaris.core.dsm.deleteFiles
import com.igprod.solaris.core.dsm.deleteShareLink
import com.igprod.solaris.core.dsm.extractArchive
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.favoriteFolders
import com.igprod.solaris.core.dsm.folderSize
import com.igprod.solaris.core.dsm.listFolder
import com.igprod.solaris.core.dsm.removeFavorite
import com.igprod.solaris.core.dsm.renameFile
import com.igprod.solaris.core.dsm.searchFiles
import com.igprod.solaris.core.dsm.shareLinks
import com.igprod.solaris.core.dsm.sharedFolders
import com.igprod.solaris.core.model.FavoriteFolder
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.FolderPage
import com.igprod.solaris.core.model.FolderSize
import com.igprod.solaris.core.model.NasFile
import com.igprod.solaris.core.model.ShareLink
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/** Work running on the NAS for the owner: a delete, a copy, a move, a zip or an extract, and how far DSM says it got. */
data class FileTask(val id: Long, val kind: TaskKind, val label: String, val progress: Float? = null)

enum class TaskKind { Delete, Copy, Move, Compress, Extract }

/** A search of the folder shown and the folders in it (every shared folder at the top): what DSM found so far. */
data class FileSearch(val words: String, val files: List<NasFile> = emptyList(), val finished: Boolean = false, val failure: Failure? = null)

/** The size of [file] for its dialog: null while DSM counts it. */
data class SizeCount(val file: NasFile, val size: FolderSize? = null, val failure: Failure? = null)

/** An archive DSM opens only with its password; [wrong] once a password was refused. */
data class LockedArchive(val file: NasFile, val wrong: Boolean)

/** Files picked to be copied or moved, waiting for the folder they go to. */
data class Clip(val files: List<NasFile>, val move: Boolean)

/** One line for the owner: [text] about [subject], and what went wrong when something did. */
data class FilesNotice(@StringRes val text: Int, val subject: String = "", val failure: Failure? = null)

data class FilesUiState(
    /** The folder shown; null for the shared folders. */
    val folder: String? = null,
    val files: List<NasFile> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val failure: Failure? = null,
    /** The sharing links; null until they are read. */
    val links: List<ShareLink>? = null,
    val linksFailure: Failure? = null,
    /** The favorite folders; null until they are read. */
    val favorites: List<FavoriteFolder>? = null,
    val favoritesFailure: Failure? = null,
    val tasks: List<FileTask> = emptyList(),
    val clip: Clip? = null,
    /** A link just made, for the share sheet. */
    val madeLink: ShareLink? = null,
    val notice: FilesNotice? = null,
    val search: FileSearch? = null,
    val size: SizeCount? = null,
    val locked: LockedArchive? = null,
)

/** File Station: the folders of the NAS a page at a time, and what the owner does with them. */
class FilesViewModel(private val repository: NasRepository, private val transfers: FileTransfers) : ViewModel() {

    private val state = MutableStateFlow(FilesUiState())
    val uiState: StateFlow<FilesUiState> = state.asStateFlow()

    private var loading: Job? = null
    private var searching: Job? = null
    private var counting: Job? = null
    private val taskIds = AtomicLong()
    private val beat = LiveBeat()

    /** The file whose download waits for the owner to pick where it goes; it outlives a rotation. */
    var pendingSave: NasFile? = null

    init {
        open(null)
        // The actions of a folder say whether it is a favorite already.
        loadFavorites()
        viewModelScope.launch {
            // An upload into the folder shown adds a file to it.
            transfers.folderChanges.collect { folder -> if (folder == state.value.folder) refresh() }
        }
    }

    /** Shows [folder], or the shared folders when it is null. */
    fun open(folder: String?) {
        clearSearch()
        state.update { it.copy(folder = folder, files = emptyList(), total = 0, loading = true, failure = null) }
        load(folder, keep = emptyList())
    }

    /**
     * Searches the folder shown and every folder in it, or every shared folder at the top, for names that hold [words];
     * what DSM finds shows as it comes.
     */
    fun search(words: String) {
        val clean = words.trim().ifEmpty { return }
        val folders = state.value.folder?.let(::listOf) ?: state.value.files.map(NasFile::path)
        if (folders.isEmpty()) return
        searching?.cancel()
        state.update { it.copy(search = FileSearch(clean)) }
        searching = viewModelScope.launch {
            attempt {
                repository.withClient { client ->
                    client.searchFiles(folders, clean) { files, finished ->
                        state.update { s -> s.copy(search = s.search?.takeIf { it.words == clean }?.copy(files = files, finished = finished)) }
                    }
                }
            }.onFailure { e ->
                state.update { s -> s.copy(search = s.search?.takeIf { it.words == clean }?.copy(finished = true, failure = e.failure())) }
            }
        }
    }

    /** Ends the search shown; DSM stops it. */
    fun clearSearch() {
        searching?.cancel()
        searching = null
        state.update { it.copy(search = null) }
    }

    /** Counts what [file] holds, all levels down, for its size dialog. */
    fun countSize(file: NasFile) {
        counting?.cancel()
        state.update { it.copy(size = SizeCount(file)) }
        counting = viewModelScope.launch {
            attempt { repository.withClient { it.folderSize(listOf(file.path)) } }
                .onSuccess { size -> state.update { s -> s.copy(size = s.size?.takeIf { it.file == file }?.copy(size = size)) } }
                .onFailure { e -> state.update { s -> s.copy(size = s.size?.takeIf { it.file == file }?.copy(failure = e.failure())) } }
        }
    }

    /** The size dialog closed: a count still running stops on DSM. */
    fun sizeShown() {
        counting?.cancel()
        counting = null
        state.update { it.copy(size = null) }
    }

    /** The folder above the one shown; above a shared folder are the shared folders. */
    fun up() {
        val folder = state.value.folder ?: return
        open(folder.substringBeforeLast('/', "").takeIf { it.isNotEmpty() })
    }

    fun refresh() {
        state.update { it.copy(loading = true, failure = null) }
        load(state.value.folder, keep = emptyList())
    }

    /**
     * Files added, renamed or deleted elsewhere (DSM's web pages, a computer, another phone) show here too: the folder
     * shown is read again at once when the page shows again, then every few seconds while it shows, as many files as
     * it shows.
     */
    suspend fun watch() = beat.run({ LiveRead.HEAVY_MS }) {
        val current = state.value
        if (!current.loading && !current.loadingMore && current.failure == null) {
            val folder = current.folder
            attempt {
                repository.withClient { client ->
                    if (folder == null) {
                        client.sharedFolders().let { FolderPage(it, it.size) }
                    } else {
                        client.listFolder(folder, 0, maxOf(current.files.size, PAGE))
                    }
                }
            }.onSuccess { page ->
                state.update { now -> if (now.folder != folder || now.loading || now.loadingMore) now else now.copy(files = page.files, total = page.total) }
            }
        }
    }

    /** The next page of the folder shown. */
    fun more() {
        val current = state.value
        if (current.loading || current.loadingMore || current.folder == null || current.files.size >= current.total) return
        state.update { it.copy(loadingMore = true) }
        load(current.folder, keep = current.files)
    }

    private fun load(folder: String?, keep: List<NasFile>) {
        loading?.cancel()
        loading = viewModelScope.launch {
            val page = attempt {
                repository.withClient { client ->
                    if (folder == null) {
                        client.sharedFolders().let { FolderPage(it, it.size) }
                    } else {
                        client.listFolder(folder, keep.size, PAGE)
                    }
                }
            }
            state.update { current ->
                if (current.folder != folder) return@update current
                page.fold(
                    onSuccess = { current.copy(files = keep + it.files, total = it.total, loading = false, loadingMore = false, failure = null) },
                    onFailure = { e ->
                        if (keep.isEmpty()) {
                            current.copy(loading = false, loadingMore = false, failure = e.failure())
                        } else {
                            current.copy(loadingMore = false, notice = FilesNotice(R.string.files_more_failed, failure = e.failure()))
                        }
                    },
                )
            }
        }
    }

    fun createFolder(name: String) {
        val folder = state.value.folder ?: return
        val clean = name.trim().ifEmpty { return }
        viewModelScope.launch {
            attempt { repository.withClient { it.createFolder(folder, clean) } }
                .onSuccess { refreshIfShown(folder) }
                .onFailure { e -> notify(FilesNotice(R.string.files_folder_failed, clean, e.failure())) }
        }
    }

    fun rename(file: NasFile, name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || clean == file.name) return
        val folder = file.path.substringBeforeLast('/')
        viewModelScope.launch {
            attempt { repository.withClient { it.renameFile(file.path, clean) } }
                .onSuccess { refreshIfShown(folder) }
                .onFailure { e -> notify(FilesNotice(R.string.files_rename_failed, file.name, e.failure())) }
        }
    }

    fun delete(files: List<NasFile>) {
        if (files.isEmpty()) return
        val folder = files.first().path.substringBeforeLast('/')
        runTask(TaskKind.Delete, files, R.string.files_deleted, R.string.files_delete_failed, refresh = listOf(folder)) { progress ->
            repository.withClient { it.deleteFiles(files.map(NasFile::path), progress) }
        }
    }

    /** Keeps [files] to be copied, or moved with [move], into the folder the owner opens next. */
    fun clip(files: List<NasFile>, move: Boolean) {
        state.update { it.copy(clip = Clip(files, move)) }
    }

    fun unclip() {
        state.update { it.copy(clip = null) }
    }

    /** Copies or moves the clipped files into the folder shown. */
    fun paste() {
        val clip = state.value.clip ?: return
        val destination = state.value.folder ?: return
        state.update { it.copy(clip = null) }
        val sources = clip.files.map { it.path.substringBeforeLast('/') }.distinct()
        val kind = if (clip.move) TaskKind.Move else TaskKind.Copy
        runTask(
            kind,
            clip.files,
            if (clip.move) R.string.files_moved else R.string.files_copied,
            if (clip.move) R.string.files_move_failed else R.string.files_copy_failed,
            refresh = if (clip.move) sources + destination else listOf(destination),
        ) { progress ->
            repository.withClient { it.copyFiles(clip.files.map(NasFile::path), destination, clip.move, overwrite = null, progress) }
        }
    }

    /** Packs [files] into the zip [name] next to them. */
    fun compress(files: List<NasFile>, name: String) {
        val clean = name.trim().ifEmpty { return }
        if (files.isEmpty()) return
        val folder = files.first().path.substringBeforeLast('/')
        val zip = if (clean.endsWith(".zip", ignoreCase = true)) clean else "$clean.zip"
        runTask(TaskKind.Compress, files, R.string.files_compressed, R.string.files_compress_failed, refresh = listOf(folder)) { progress ->
            repository.withClient { it.compressFiles(files.map(NasFile::path), "$folder/$zip", progress) }
        }
    }

    /**
     * Unpacks the archive [file] into a new folder named after it, next to it. A locked archive asks for its password
     * ([FilesUiState.locked]) instead of failing.
     */
    fun extract(file: NasFile, password: String? = null) {
        state.update { it.copy(locked = null) }
        val folder = file.path.substringBeforeLast('/')
        runTask(
            TaskKind.Extract,
            listOf(file),
            R.string.files_extracted,
            R.string.files_extract_failed,
            refresh = listOf(folder),
            handled = { failure ->
                val locked = failure is Failure.Refused && failure.code == WRONG_ARCHIVE_PASSWORD
                if (locked) state.update { it.copy(locked = LockedArchive(file, wrong = password != null)) }
                locked
            },
        ) { progress ->
            repository.withClient { it.extractArchive(file.path, folder, subfolder = true, password = password, progress = progress) }
        }
    }

    /** The password dialog closed without a password. */
    fun lockedShown() {
        state.update { it.copy(locked = null) }
    }

    /** Runs [work] as a task card; [handled] takes a failure the screen shows its own way, instead of the notice. */
    private fun runTask(
        kind: TaskKind,
        files: List<NasFile>,
        @StringRes done: Int,
        @StringRes failed: Int,
        refresh: List<String>,
        handled: (Failure) -> Boolean = { false },
        work: suspend ((Float) -> Unit) -> Unit,
    ) {
        val label = files.singleOrNull()?.name ?: files.size.toString()
        val task = FileTask(taskIds.incrementAndGet(), kind, label)
        state.update { it.copy(tasks = it.tasks + task) }
        viewModelScope.launch {
            val result = attempt {
                work { progress -> state.update { s -> s.copy(tasks = s.tasks.map { if (it.id == task.id) it.copy(progress = progress) else it }) } }
            }
            val failure = result.exceptionOrNull()?.failure()
            val quiet = failure != null && handled(failure)
            // A deleted or moved file leaves the search shown too.
            val gone = if (failure == null && (kind == TaskKind.Delete || kind == TaskKind.Move)) files.map(NasFile::path).toSet() else emptySet()
            state.update { s ->
                s.copy(
                    tasks = s.tasks.filterNot { it.id == task.id },
                    notice = when {
                        quiet -> s.notice
                        failure != null -> FilesNotice(failed, label, failure)
                        else -> FilesNotice(done, label)
                    },
                    search = s.search?.let { search -> search.copy(files = search.files.filterNot { it.path in gone }) },
                )
            }
            refresh.distinct().forEach { refreshIfShown(it) }
        }
    }

    /** Makes a sharing link to [file] and hands it to the screen's share sheet. */
    fun share(file: NasFile) {
        viewModelScope.launch {
            attempt { repository.withClient { it.createShareLink(file.path) } }
                .onSuccess { link -> state.update { it.copy(madeLink = link, links = it.links?.let { links -> links + link }) } }
                .onFailure { e -> notify(FilesNotice(R.string.files_link_failed, file.name, e.failure())) }
        }
    }

    fun linkShown() {
        state.update { it.copy(madeLink = null) }
    }

    fun loadLinks() {
        viewModelScope.launch {
            attempt { repository.withClient { it.shareLinks() } }
                .onSuccess { links -> state.update { it.copy(links = links, linksFailure = null) } }
                .onFailure { e -> state.update { it.copy(linksFailure = e.failure()) } }
        }
    }

    fun deleteLink(link: ShareLink) {
        viewModelScope.launch {
            attempt { repository.withClient { it.deleteShareLink(link.id) } }
                .onSuccess {
                    state.update { s -> s.copy(links = s.links?.filterNot { it.id == link.id }, notice = FilesNotice(R.string.files_link_deleted, link.name)) }
                }
                .onFailure { e -> notify(FilesNotice(R.string.files_link_delete_failed, link.name, e.failure())) }
        }
    }

    fun loadFavorites() {
        viewModelScope.launch {
            attempt { repository.withClient { it.favoriteFolders() } }
                .onSuccess { favorites -> state.update { it.copy(favorites = favorites, favoritesFailure = null) } }
                .onFailure { e -> state.update { it.copy(favoritesFailure = e.failure()) } }
        }
    }

    fun favorite(file: NasFile) {
        viewModelScope.launch {
            attempt { repository.withClient { it.addFavorite(file.path, file.name) } }
                .onSuccess {
                    notify(FilesNotice(R.string.files_favorite_added, file.name))
                    loadFavorites()
                }
                .onFailure { e -> notify(FilesNotice(R.string.files_favorite_failed, file.name, e.failure())) }
        }
    }

    fun unfavorite(path: String, name: String) {
        viewModelScope.launch {
            attempt { repository.withClient { it.removeFavorite(path) } }
                .onSuccess { state.update { s -> s.copy(favorites = s.favorites?.filterNot { it.path == path }) } }
                .onFailure { e -> notify(FilesNotice(R.string.files_favorite_failed, name, e.failure())) }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    /** Shows [notice] for something the screen did on the phone. */
    fun tell(notice: FilesNotice) {
        notify(notice)
    }

    private fun notify(notice: FilesNotice) {
        state.update { it.copy(notice = notice) }
    }

    private fun refreshIfShown(folder: String) {
        if (state.value.folder == folder) refresh()
    }

    companion object {
        /** Entries read at a time: enough to fill a few screens without making DSM list a huge folder at once. */
        const val PAGE = 200

        fun factory(repository: NasRepository, transfers: FileTransfers): ViewModelProvider.Factory = viewModelFactory {
            initializer { FilesViewModel(repository, transfers) }
        }
    }
}
