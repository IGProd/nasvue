package com.igprod.solaris.feature.services

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.DsmClient
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.addDownload
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.clearFinishedDownloads
import com.igprod.solaris.core.dsm.deleteDownloads
import com.igprod.solaris.core.dsm.downloads
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.pauseAllDownloads
import com.igprod.solaris.core.dsm.pauseDownloads
import com.igprod.solaris.core.dsm.resumeDownloads
import com.igprod.solaris.core.model.DownloadSpeeds
import com.igprod.solaris.core.model.DownloadTask
import com.igprod.solaris.core.model.Failure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DownloadsNotice(@StringRes val text: Int, val subject: String = "", val failure: Failure? = null)

data class DownloadsUiState(
    val loading: Boolean = true,
    val failure: Failure? = null,
    val tasks: List<DownloadTask> = emptyList(),
    val speeds: DownloadSpeeds? = null,
    /** Tasks with an action on its way, by id; [ALL] while an action on every task runs. */
    val working: Set<String> = emptySet(),
    val adding: Boolean = false,
    val notice: DownloadsNotice? = null,
)

/** Marks an action on every task in [DownloadsUiState.working]. */
internal const val ALL = "*"

/** Download Station: what it downloads and how fast, add a link, pause, resume and delete. */
class DownloadsViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(DownloadsUiState())
    val uiState: StateFlow<DownloadsUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val (tasks, speeds) = repository.kept { it.downloads() } ?: return@launch
            state.update { if (it.loading && it.tasks.isEmpty()) it.copy(tasks = tasks, speeds = speeds) else it }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true, failure = null) }
            attempt { repository.read { it.downloads() } }
                .onSuccess { (tasks, speeds) -> state.update { it.copy(loading = false, tasks = tasks, speeds = speeds) } }
                .onFailure { e -> state.update { it.copy(loading = false, failure = e.failure()) } }
        }
    }

    /** Progress and speeds as Download Station shows them: read again every few seconds while the screen is in front. */
    suspend fun watch() = beat.run({ LiveRead.BUSY_MS }) { if (state.value.failure == null) quietly() }

    private suspend fun quietly() {
        attempt { repository.read { it.downloads() } }.onSuccess { (tasks, speeds) -> state.update { it.copy(tasks = tasks, speeds = speeds) } }
    }

    fun pause(task: DownloadTask) = work(task.id, R.string.downloads_paused, task.title) { it.pauseDownloads(listOf(task.id)) }

    fun resume(task: DownloadTask) = work(task.id, R.string.downloads_resumed, task.title) { it.resumeDownloads(listOf(task.id)) }

    fun delete(task: DownloadTask) = work(task.id, R.string.downloads_deleted, task.title) { it.deleteDownloads(listOf(task.id)) }

    fun pauseAll(pause: Boolean) = work(ALL, if (pause) R.string.downloads_all_paused else R.string.downloads_all_resumed) { it.pauseAllDownloads(pause) }

    fun clearFinished() = work(ALL, R.string.downloads_cleared) { it.clearFinishedDownloads() }

    private fun work(key: String, @StringRes done: Int, subject: String = "", block: suspend (DsmClient) -> Unit) {
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { block(it) } }
            quietly()
            state.update { current ->
                current.copy(
                    working = current.working - key,
                    notice = result.exceptionOrNull()?.let {
                        DownloadsNotice(if (subject.isEmpty()) R.string.downloads_failed_all else R.string.downloads_failed, subject, it.failure())
                    }
                        ?: DownloadsNotice(done, subject),
                )
            }
        }
    }

    fun add(url: String) {
        val link = url.trim()
        if (link.isEmpty() || state.value.adding) return
        state.update { it.copy(adding = true) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.addDownload(link) } }
            quietly()
            state.update { current ->
                current.copy(
                    adding = false,
                    notice = result.fold(
                        onSuccess = { DownloadsNotice(R.string.downloads_added, it) },
                        onFailure = { DownloadsNotice(R.string.downloads_add_failed, link, it.failure()) },
                    ),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    companion object {

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { DownloadsViewModel(repository) }
        }
    }
}
