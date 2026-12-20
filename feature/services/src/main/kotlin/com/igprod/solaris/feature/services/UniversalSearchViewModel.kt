package com.igprod.solaris.feature.services

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.reindexFolders
import com.igprod.solaris.core.dsm.searchIndex
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.IndexedFolder
import com.igprod.solaris.core.model.SearchIndex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UniversalSearchUiState(
    val loading: Boolean = true,
    /** Universal Search's indexing; null while unread or when the NAS did not give it ([failure]). */
    val index: SearchIndex? = null,
    val failure: Failure? = null,
    /** Folders (by path) asked to be indexed again, or [UniversalSearchViewModel.ALL], until the NAS answers. */
    val working: Set<String> = emptySet(),
    val notice: PageNotice? = null,
)

/** The index reads files now: its status changes every few seconds. */
internal val SearchIndex.indexing: Boolean
    get() = status == "processing" || status == "checking" || folders.any { it.status == "processing" || it.status == "checking" }

/** Universal Search: how far its file index is, each indexed folder, and indexing a folder again. */
class UniversalSearchViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(UniversalSearchUiState())
    val uiState: StateFlow<UniversalSearchUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answer kept on the phone shows at once; the NAS is read right after.
        viewModelScope.launch {
            val index = repository.kept { it.searchIndex() }
            state.update { it.copy(index = it.index ?: index) }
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

    private suspend fun read() {
        val result = attempt { repository.read { it.searchIndex() } }
        val failure = result.exceptionOrNull()?.failure()
        state.update { it.copy(index = result.getOrNull() ?: it.index.takeIf { failure != Failure.Missing }, failure = failure) }
    }

    /** Reads again at once when the page shows again, then every 2 seconds while the index reads files, every 5 otherwise. */
    suspend fun watch() = beat.run({ if (state.value.index?.indexing == true) LiveRead.BUSY_MS else LiveRead.PAGE_MS }) { read() }

    fun reindex(folder: IndexedFolder) =
        work(folder.path, R.string.indexing_folder_started, folder.name, R.string.indexing_folder_failed, listOf(folder.path))

    fun reindexAll() {
        val paths = state.value.index?.folders.orEmpty().map { it.path }
        if (paths.isNotEmpty()) work(ALL, R.string.indexing_all_started, null, R.string.indexing_all_failed, paths)
    }

    private fun work(key: String, @StringRes done: Int, subject: String?, @StringRes failed: Int, paths: List<String>) {
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.reindexFolders(paths) } }
            read()
            state.update { current ->
                current.copy(
                    working = current.working - key,
                    notice = result.exceptionOrNull()?.let { PageNotice(failed, subject, it.failure()) } ?: PageNotice(done, subject),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    companion object {
        /** The key of "Index all again". */
        internal const val ALL = "*"

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { UniversalSearchViewModel(repository) }
        }
    }
}
