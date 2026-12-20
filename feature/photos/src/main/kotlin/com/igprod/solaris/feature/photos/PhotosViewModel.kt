package com.igprod.solaris.feature.photos

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.PhotoFeatures
import com.igprod.solaris.core.dsm.PhotoPage
import com.igprod.solaris.core.dsm.PhotoSet
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.deletePhotos
import com.igprod.solaris.core.dsm.downloadPhoto
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.photoFeatures
import com.igprod.solaris.core.dsm.photoFolders
import com.igprod.solaris.core.dsm.photoGroups
import com.igprod.solaris.core.dsm.photoRootFolder
import com.igprod.solaris.core.dsm.photos
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.PhotoFolder
import com.igprod.solaris.core.model.PhotoGroup
import com.igprod.solaris.core.model.PhotoGroupKind
import com.igprod.solaris.core.model.PhotoItem
import com.igprod.solaris.core.model.PhotoSpace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Synology Photos' categories, in the order its own app shows them. */
enum class PhotoTab { Photos, Albums, People, Places, Things, Tags, Folders, Videos, Recent, Favorites }

/** A list of photos read page by page. */
data class PhotoList(
    val items: List<PhotoItem> = emptyList(),
    val next: Int = 0,
    val end: Boolean = false,
    val loading: Boolean = false,
    /** The first page has been read (or failed). */
    val read: Boolean = false,
    val failure: Failure? = null,
)

/** A list of albums, people, places, things or tags; for albums, also those others shared with this account. */
data class GroupList(
    val groups: List<PhotoGroup> = emptyList(),
    val sharedWithMe: List<PhotoGroup> = emptyList(),
    val end: Boolean = false,
    val loading: Boolean = false,
    val read: Boolean = false,
    val failure: Failure? = null,
)

/** The folder view: the path from the library's top to the folder shown, its folders and its photos. */
data class FolderView(
    val path: List<PhotoFolder> = emptyList(),
    val folders: List<PhotoFolder> = emptyList(),
    val photos: PhotoList = PhotoList(),
    val loading: Boolean = false,
    val read: Boolean = false,
    val failure: Failure? = null,
)

/** A video of the viewer fetched to the phone to play: [progress] while it comes, then its [file]. */
data class VideoFetch(val id: Long, val progress: Float = 0f, val file: File? = null, val failure: Failure? = null)

data class PhotosUiState(
    /** What this NAS's Synology Photos offers; null until read. */
    val features: PhotoFeatures? = null,
    /** Synology Photos could not be read at all (not installed: [Failure.Missing]). */
    val failure: Failure? = null,
    val space: PhotoSpace = PhotoSpace.Personal,
    val tab: PhotoTab = PhotoTab.Photos,
    val lists: Map<PhotoTab, PhotoList> = emptyMap(),
    val groups: Map<PhotoTab, GroupList> = emptyMap(),
    val folder: FolderView = FolderView(),
    /** An album, person, place, thing or tag opened, and its photos. */
    val opened: PhotoGroup? = null,
    val openedPhotos: PhotoList = PhotoList(),
    /** The photo shown full screen: its place in the list shown. */
    val viewing: Int? = null,
    val video: VideoFetch? = null,
    val notice: PhotosNotice? = null,
    /** Photos chosen together in the grid shown (a long press starts it), by id. */
    val selected: Set<Long> = emptySet(),
    /** Copies on the phone ready to hand to another app (Android's share). */
    val share: List<Uri>? = null,
) {
    /** The tabs this NAS offers in the space shown. */
    val tabs: List<PhotoTab>
        get() = features?.let { f ->
            PhotoTab.entries.filter { tab ->
                when (tab) {
                    PhotoTab.Photos, PhotoTab.Videos -> true
                    PhotoTab.Albums -> f.albums
                    PhotoTab.People -> f.people
                    PhotoTab.Places -> f.places
                    PhotoTab.Things -> f.things
                    PhotoTab.Tags -> f.tags
                    PhotoTab.Folders -> f.folders
                    PhotoTab.Recent -> f.recent
                    PhotoTab.Favorites -> f.favorites
                }
            }
        } ?: listOf(PhotoTab.Photos)

    /** The photos on screen: an opened group's, the folder's, or the tab's. */
    val shown: PhotoList
        get() = when {
            opened != null -> openedPhotos
            tab == PhotoTab.Folders -> folder.photos
            else -> lists[tab] ?: PhotoList()
        }
}

/** A short message at the bottom of the page: [text] with [name], or the [failure] it met. */
data class PhotosNotice(val text: Int, val name: String = "", val failure: Failure? = null)

/**
 * Synology Photos inside Nasvue (the app is the gallery, in its own design, with every category
 * Photos shows): the timeline, albums, people, places, things, tags, folders, videos, recent additions and favorites,
 * in the Personal Space or the Shared Space, read page by page and kept live.
 */
class PhotosViewModel(private val repository: NasRepository, private val context: Application) : ViewModel() {

    private val state = MutableStateFlow(PhotosUiState())
    val uiState: StateFlow<PhotosUiState> = state.asStateFlow()
    private val beat = LiveBeat()
    private var paging: Job? = null

    /** The photo whose original waits for the owner to choose where it goes (Android's "save as"). */
    var pendingSave: PhotoItem? = null

    /** The photos chosen that wait for the phone folder the owner picks. */
    var pendingSaveAll: List<PhotoItem>? = null

    init {
        viewModelScope.launch {
            // What the phone kept from last time shows at once; the NAS is read right after.
            val kept = repository.kept { client ->
                client.photoFeatures(PhotoSpace.Personal) to client.photos(PhotoSpace.Personal, PhotoSet.All, 0, PAGE)
            }
            if (kept != null && state.value.features == null && kept.first.installed) {
                state.update { it.copy(features = kept.first, lists = it.lists + (PhotoTab.Photos to kept.second.toList())) }
            }
            start()
        }
    }

    /** Reads what Synology Photos offers in the space shown, then the tab shown. */
    fun start() {
        viewModelScope.launch {
            val space = state.value.space
            val result = attempt { repository.read { it.photoFeatures(space) } }
            val features = result.getOrNull()
            state.update {
                when {
                    features == null -> it.copy(failure = result.exceptionOrNull()?.failure() ?: Failure.Unknown)
                    !features.installed -> it.copy(failure = Failure.Missing)
                    else -> it.copy(features = features, failure = null, tab = it.tab.takeIf { tab -> tab in it.copy(features = features).tabs } ?: PhotoTab.Photos)
                }
            }
            if (features?.installed == true) refresh()
        }
    }

    fun selectTab(tab: PhotoTab) {
        if (tab == state.value.tab && state.value.opened == null) return
        state.update { it.copy(tab = tab, opened = null, openedPhotos = PhotoList(), viewing = null, selected = emptySet()) }
        loadTab()
    }

    fun selectSpace(space: PhotoSpace) {
        if (space == state.value.space) return
        paging?.cancel()
        state.update { PhotosUiState(features = it.features, space = space) }
        start()
    }

    /** Reads the tab shown again from its start. */
    fun refresh() {
        val current = state.value
        when {
            current.opened != null -> loadPhotos(fresh = true)
            current.tab == PhotoTab.Folders -> openFolder(current.folder.path.lastOrNull())
            else -> {
                state.update { it.copy(lists = it.lists - it.tab, groups = it.groups - it.tab) }
                loadTab()
            }
        }
    }

    private fun loadTab() {
        val current = state.value
        when (current.tab) {
            PhotoTab.Albums, PhotoTab.People, PhotoTab.Places, PhotoTab.Things, PhotoTab.Tags ->
                if (current.groups[current.tab]?.read != true) loadGroups()
            PhotoTab.Folders -> if (!current.folder.read) openFolder(null)
            else -> if (current.lists[current.tab]?.read != true) loadPhotos(fresh = true)
        }
    }

    /** The next page of the photos shown, when the grid nears its end. */
    fun more() {
        val shown = state.value.shown
        if (shown.read && !shown.end && !shown.loading && shown.failure == null) loadPhotos(fresh = false)
    }

    /** The next page of the groups shown. */
    fun moreGroups() {
        val list = state.value.groups[state.value.tab] ?: return
        if (list.read && !list.end && !list.loading && list.failure == null) loadGroups(more = true)
    }

    private fun setFor(current: PhotosUiState): PhotoSet? = when {
        current.opened != null -> PhotoSet.Group(current.opened)
        current.tab == PhotoTab.Folders -> current.folder.path.lastOrNull()?.let { PhotoSet.Folder(it.id) }
        current.tab == PhotoTab.Photos -> PhotoSet.All
        current.tab == PhotoTab.Videos -> PhotoSet.Videos
        current.tab == PhotoTab.Recent -> PhotoSet.Recent
        current.tab == PhotoTab.Favorites -> PhotoSet.Favorites
        else -> null
    }

    private fun loadPhotos(fresh: Boolean) {
        val current = state.value
        val set = setFor(current) ?: return
        val space = current.space
        val from = if (fresh) 0 else current.shown.next
        updateShown(current) { it.copy(loading = true, failure = null) }
        paging = viewModelScope.launch {
            val result = attempt { repository.read { it.photos(space, set, from, PAGE) } }
            state.update { now ->
                // The owner moved on meanwhile: this page is for a list no longer shown.
                if (setFor(now) != set || now.space != space) return@update now
                withShown(now) { list ->
                    result.fold(
                        onSuccess = { page ->
                            val items = if (fresh) page.items else list.items + page.items.filter { new -> list.items.none { it.id == new.id } }
                            list.copy(items = items, next = page.next, end = page.end, loading = false, read = true, failure = null)
                        },
                        onFailure = { list.copy(loading = false, read = true, failure = it.failure()) },
                    )
                }
            }
        }
    }

    private fun loadGroups(more: Boolean = false) {
        val current = state.value
        val kind = current.tab.kind() ?: return
        val tab = current.tab
        val space = current.space
        val list = current.groups[tab] ?: GroupList()
        val from = if (more) list.groups.size else 0
        state.update { it.copy(groups = it.groups + (tab to list.copy(loading = true, failure = null))) }
        viewModelScope.launch {
            val result = attempt {
                repository.read { client ->
                    val page = client.photoGroups(space, kind, from, GROUP_PAGE)
                    // Albums others shared with this account come after the owner's own, read once.
                    val shared = if (kind == PhotoGroupKind.Album && !more) {
                        attempt { client.photoGroups(space, kind, 0, GROUP_PAGE, sharedWithMe = true) }.getOrNull().orEmpty()
                    } else {
                        null
                    }
                    page to shared
                }
            }
            state.update { now ->
                if (now.space != space) return@update now
                val before = now.groups[tab] ?: GroupList()
                val next = result.fold(
                    onSuccess = { (page, shared) ->
                        before.copy(
                            groups = if (more) before.groups + page.filter { new -> before.groups.none { it.id == new.id } } else page,
                            sharedWithMe = shared ?: before.sharedWithMe,
                            end = page.size < GROUP_PAGE,
                            loading = false,
                            read = true,
                            failure = null,
                        )
                    },
                    onFailure = { before.copy(loading = false, read = true, failure = it.failure()) },
                )
                now.copy(groups = now.groups + (tab to next))
            }
        }
    }

    /** Opens an album, a person, a place, a thing or a tag. */
    fun open(group: PhotoGroup) {
        state.update { it.copy(opened = group, openedPhotos = PhotoList(), viewing = null, selected = emptySet()) }
        loadPhotos(fresh = true)
    }

    /** Opens [folder] in the folder view (the library's top when null): its folders, then its photos. */
    fun openFolder(folder: PhotoFolder?) {
        val space = state.value.space
        state.update { it.copy(folder = it.folder.copy(loading = true, failure = null), viewing = null, selected = emptySet()) }
        viewModelScope.launch {
            val result = attempt {
                repository.read { client ->
                    val target = folder ?: client.photoRootFolder(space)
                    target to client.photoFolders(space, target.id, 0, FOLDER_PAGE)
                }
            }
            val opened = result.getOrNull()
            state.update { now ->
                if (now.space != space) return@update now
                if (opened == null) {
                    now.copy(folder = now.folder.copy(loading = false, read = true, failure = result.exceptionOrNull()?.failure()))
                } else {
                    val (target, folders) = opened
                    val path = now.folder.path.takeWhile { it.id != target.id } + target
                    now.copy(folder = FolderView(path = if (folder == null) listOf(target) else path, folders = folders, read = true))
                }
            }
            if (opened != null) loadPhotos(fresh = true)
        }
    }

    /**
     * Back inside the page: the viewer, then the photos chosen, then an opened group, then the folder above; false when
     * nothing was left to close.
     */
    fun back(): Boolean {
        val current = state.value
        when {
            current.viewing != null -> closeViewer()
            current.selected.isNotEmpty() -> clearSelection()
            current.opened != null -> state.update { it.copy(opened = null, openedPhotos = PhotoList()) }
            current.tab == PhotoTab.Folders && current.folder.path.size > 1 -> openFolder(current.folder.path[current.folder.path.size - 2])
            else -> return false
        }
        return true
    }

    fun view(index: Int) {
        state.update { it.copy(viewing = index) }
    }

    fun viewed(index: Int) {
        state.update { it.copy(viewing = index) }
        val shown = state.value.shown
        if (index >= shown.items.size - NEAR_END) more()
    }

    fun closeViewer() {
        dropVideo()
        state.update { it.copy(viewing = null) }
    }

    /** Fetches [item], a video, to the phone so the viewer plays it; the copy goes when the viewer closes. */
    fun playVideo(item: PhotoItem) {
        if (state.value.video?.id == item.id) return
        dropVideo()
        val space = state.value.space
        state.update { it.copy(video = VideoFetch(item.id)) }
        viewModelScope.launch {
            val folder = File(context.cacheDir, VIDEO_FOLDER).apply { mkdirs() }
            val file = File(folder, "${item.id}.${item.name.substringAfterLast('.', "mp4").lowercase().filter(Char::isLetterOrDigit)}")
            val result = attempt {
                withContext(Dispatchers.IO) {
                    file.outputStream().use { sink ->
                        var percent = -1
                        repository.withClient { client ->
                            client.downloadPhoto(space, item, sink) { received ->
                                // One step a percent: the bar moves without a new state for every chunk.
                                val now = if (item.size > 0) (received * PERCENT / item.size).toInt().coerceIn(0, PERCENT) else 0
                                if (now != percent) {
                                    percent = now
                                    state.update { current ->
                                        val video = current.video?.takeIf { it.id == item.id } ?: return@update current
                                        current.copy(video = video.copy(progress = now / PERCENT.toFloat()))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            state.update { now ->
                val video = now.video?.takeIf { it.id == item.id } ?: return@update now
                now.copy(video = result.fold({ video.copy(progress = 1f, file = file) }, { video.copy(failure = it.failure()) }))
            }
            if (result.isFailure) file.delete()
        }
    }

    private fun dropVideo() {
        state.value.video?.file?.delete()
        state.update { it.copy(video = null) }
    }

    /** Saves the original of [item] where the owner chose ([target], from Android's file picker). */
    fun save(item: PhotoItem, target: Uri) {
        val space = state.value.space
        viewModelScope.launch {
            state.update { it.copy(notice = PhotosNotice(R.string.photos_saving, item.name)) }
            val result = attempt {
                withContext(Dispatchers.IO) {
                    val sink = context.contentResolver.openOutputStream(target, "wt") ?: error("The file could not be opened.")
                    sink.use { out -> repository.withClient { client -> client.downloadPhoto(space, item, out) } }
                }
            }
            state.update {
                it.copy(
                    notice = result.exceptionOrNull()?.let { e -> PhotosNotice(R.string.photos_save_failed, item.name, e.failure()) }
                        ?: PhotosNotice(R.string.photos_saved, item.name),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    /** Adds [item] to the photos chosen, or takes it out. */
    fun toggle(item: PhotoItem) {
        state.update { it.copy(selected = if (item.id in it.selected) it.selected - item.id else it.selected + item.id) }
    }

    /** Chooses every photo read so far in the grid shown. */
    fun selectAll() {
        state.update { it.copy(selected = it.shown.items.mapTo(HashSet()) { item -> item.id }) }
    }

    fun clearSelection() {
        state.update { it.copy(selected = emptySet()) }
    }

    /** The chosen photos, in the order of the grid. */
    fun selectedItems(): List<PhotoItem> {
        val current = state.value
        return current.shown.items.filter { it.id in current.selected }
    }

    /** Deletes [items] on the NAS, then takes them off every list of the page. */
    fun delete(items: List<PhotoItem>) {
        if (items.isEmpty()) return
        val space = state.value.space
        val ids = items.mapTo(HashSet()) { it.id }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.deletePhotos(space, ids) } }
            state.update { now ->
                result.exceptionOrNull()?.let { e ->
                    return@update now.copy(notice = PhotosNotice(R.string.photos_delete_failed, failure = e.failure()))
                }
                val gone: (PhotoList) -> PhotoList = { list -> list.copy(items = list.items.filterNot { it.id in ids }) }
                val left = gone(now.shown).items.size
                now.copy(
                    lists = now.lists.mapValues { (_, list) -> gone(list) },
                    openedPhotos = gone(now.openedPhotos),
                    folder = now.folder.copy(photos = gone(now.folder.photos)),
                    selected = now.selected - ids,
                    viewing = now.viewing?.let { index -> if (left == 0) null else index.coerceAtMost(left - 1) },
                    notice = PhotosNotice(if (ids.size == 1) R.string.photos_deleted_one else R.string.photos_deleted, ids.size.toString()),
                )
            }
        }
    }

    /** Fetches the originals of [items] to the phone, then hands them to the app the owner picks (Android's share). */
    fun share(items: List<PhotoItem>) {
        if (items.isEmpty()) return
        val space = state.value.space
        viewModelScope.launch {
            state.update { it.copy(notice = PhotosNotice(R.string.photos_share_preparing, items.size.toString())) }
            val result = attempt {
                withContext(Dispatchers.IO) {
                    // In the cache folder the app's file provider serves; earlier copies go first.
                    val folder = File(context.cacheDir, SHARE_FOLDER).apply {
                        deleteRecursively()
                        mkdirs()
                    }
                    items.map { item ->
                        val copy = File(folder, "${item.id}-${item.name.replace('/', '_')}")
                        copy.outputStream().use { sink -> repository.withClient { client -> client.downloadPhoto(space, item, sink) } }
                        FileProvider.getUriForFile(context, "${context.packageName}.files", copy)
                    }
                }
            }
            state.update {
                result.fold(
                    onSuccess = { uris -> it.copy(share = uris, notice = null, selected = emptySet()) },
                    onFailure = { e -> it.copy(notice = PhotosNotice(R.string.photos_share_failed, failure = e.failure())) },
                )
            }
        }
    }

    fun shareShown() {
        state.update { it.copy(share = null) }
    }

    /** Saves the originals of [items] in the phone folder the owner chose ([tree], from Android's folder picker). */
    fun saveAll(items: List<PhotoItem>, tree: Uri) {
        if (items.isEmpty()) return
        val space = state.value.space
        viewModelScope.launch {
            state.update { it.copy(notice = PhotosNotice(R.string.photos_saving_many, items.size.toString()), selected = emptySet()) }
            val result = attempt {
                withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                    items.forEach { item ->
                        val document = DocumentsContract.createDocument(resolver, parent, mimeOf(item.name), item.name)
                            ?: error("The file could not be made.")
                        val sink = resolver.openOutputStream(document, "w") ?: error("The file could not be opened.")
                        sink.use { out -> repository.withClient { client -> client.downloadPhoto(space, item, out) } }
                    }
                }
            }
            state.update {
                it.copy(
                    notice = result.exceptionOrNull()?.let { e -> PhotosNotice(R.string.photos_save_many_failed, failure = e.failure()) }
                        ?: PhotosNotice(R.string.photos_saved_many, items.size.toString()),
                )
            }
        }
    }

    /**
     * Live (every page real time): when the page shows again, then every 10 seconds, the first page
     * of the photos shown is read again and new photos join at the top, so the place in the list stays.
     */
    suspend fun watch() = beat.run({ LiveRead.HEAVY_MS }) {
        val current = state.value
        val set = setFor(current) ?: return@run
        if (current.viewing != null || current.shown.loading || !current.shown.read) return@run
        val space = current.space
        val page = attempt { repository.read { it.photos(space, set, 0, PAGE) } }.getOrNull() ?: return@run
        state.update { now ->
            if (setFor(now) != set || now.space != space || now.viewing != null) return@update now
            withShown(now) { list -> withNewest(page, list) }
        }
    }

    private fun updateShown(current: PhotosUiState, change: (PhotoList) -> PhotoList) {
        state.update { now -> if (setFor(now) == setFor(current)) withShown(now, change) else now }
    }

    private fun withShown(now: PhotosUiState, change: (PhotoList) -> PhotoList): PhotosUiState = when {
        now.opened != null -> now.copy(openedPhotos = change(now.openedPhotos))
        now.tab == PhotoTab.Folders -> now.copy(folder = now.folder.copy(photos = change(now.folder.photos)))
        else -> now.copy(lists = now.lists + (now.tab to change(now.lists[now.tab] ?: PhotoList())))
    }

    override fun onCleared() {
        state.value.video?.file?.delete()
    }

    companion object {
        /** Photos per page: a few screens of the grid. */
        internal const val PAGE = 120
        private const val GROUP_PAGE = 100
        private const val FOLDER_PAGE = 500

        /** The viewer asks for the next page this close to the end. */
        private const val NEAR_END = 10
        private const val VIDEO_FOLDER = "photos-video"

        /** Under "open/", the cache folder the app's file provider shares (feature/storage's solaris_open_paths). */
        private const val SHARE_FOLDER = "open/photos-share"
        private const val PERCENT = 100

        fun factory(repository: NasRepository, context: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer { PhotosViewModel(repository, context.applicationContext as Application) }
        }
    }
}

private fun PhotoPage.toList() = PhotoList(items = items, next = next, end = end, read = true)

private fun PhotoTab.kind(): PhotoGroupKind? = when (this) {
    PhotoTab.Albums -> PhotoGroupKind.Album
    PhotoTab.People -> PhotoGroupKind.Person
    PhotoTab.Places -> PhotoGroupKind.Place
    PhotoTab.Things -> PhotoGroupKind.Thing
    PhotoTab.Tags -> PhotoGroupKind.Tag
    else -> null
}

/**
 * [shown] with the new photos of [fresh] (its first page read again) on top, so the place in the list stays and the
 * next page starts as many photos further; [fresh] alone when the top of [shown] is gone.
 */
internal fun withNewest(fresh: PhotoPage, shown: PhotoList): PhotoList {
    val top = shown.items.firstOrNull()
    val at = top?.let { first -> fresh.items.indexOfFirst { it.id == first.id } } ?: -1
    return if (at < 0) {
        shown.copy(items = fresh.items, next = fresh.next, end = fresh.end)
    } else {
        shown.copy(items = fresh.items.take(at) + shown.items, next = shown.next + at)
    }
}
