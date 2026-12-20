package com.igprod.solaris.feature.protection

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
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.backUpNow
import com.igprod.solaris.core.dsm.backupTasks
import com.igprod.solaris.core.dsm.cancelBackup
import com.igprod.solaris.core.dsm.cloudConnections
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.pauseCloudSync
import com.igprod.solaris.core.model.BackupTask
import com.igprod.solaris.core.model.CloudConnection
import com.igprod.solaris.core.model.Failure
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BackupNotice(@StringRes val text: Int, val subject: String, val failure: Failure? = null)

data class BackupUiState(
    val loading: Boolean = true,
    /** Hyper Backup's tasks; null while unread or when the NAS did not give them ([tasksFailure]). */
    val tasks: List<BackupTask>? = null,
    val tasksFailure: Failure? = null,
    val clouds: List<CloudConnection>? = null,
    val cloudsFailure: Failure? = null,
    /** Tasks ("task:id") and connections ("cloud:id") with an action on its way. */
    val working: Set<String> = emptySet(),
    val notice: BackupNotice? = null,
)

internal val BackupTask.key: String get() = "task:$id"
internal val CloudConnection.key: String get() = "cloud:$id"

/** Backup & Recovery: Hyper Backup's tasks and Cloud Sync's connections, with what the owner does to them. */
class BackupViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val tasks = repository.kept { it.backupTasks() }
            val clouds = repository.kept { it.cloudConnections() }
            state.update { it.copy(tasks = it.tasks ?: tasks, clouds = it.clouds ?: clouds) }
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

    /** Both apps at once; one the NAS lacks fails alone. */
    private suspend fun read() {
        val (t, c) = coroutineScope {
            val tasks = async { attempt { repository.read { it.backupTasks() } } }
            val clouds = async { attempt { repository.read { it.cloudConnections() } } }
            tasks.await() to clouds.await()
        }
        state.update {
            it.copy(
                tasks = t.getOrNull() ?: it.tasks.takeIf { t.exceptionOrNull()?.failure() != Failure.Missing },
                tasksFailure = t.exceptionOrNull()?.failure(),
                clouds = c.getOrNull() ?: it.clouds.takeIf { c.exceptionOrNull()?.failure() != Failure.Missing },
                cloudsFailure = c.exceptionOrNull()?.failure(),
            )
        }
    }

    /** Reads again at once when the page shows again, then every 2 seconds while a backup runs or a connection syncs, every 5 otherwise. */
    suspend fun watch() = beat.run({
        val current = state.value
        val busy = current.tasks.orEmpty().any { it.running } || current.clouds.orEmpty().any { it.status == "syncing" }
        if (busy) LiveRead.BUSY_MS else LiveRead.PAGE_MS
    }) { read() }

    fun backUp(task: BackupTask) = work(task.key, R.string.backup_started, task.name) { it.backUpNow(task.id) }

    fun cancel(task: BackupTask) = work(task.key, R.string.backup_cancelled, task.name) { it.cancelBackup(task.id) }

    fun pause(connection: CloudConnection, pause: Boolean) =
        work(connection.key, if (pause) R.string.backup_cloud_paused else R.string.backup_cloud_resumed, connection.name) {
            it.pauseCloudSync(connection.id, pause)
        }

    private fun work(key: String, @StringRes done: Int, subject: String, block: suspend (DsmClient) -> Unit) {
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { block(it) } }
            read()
            state.update { current ->
                current.copy(
                    working = current.working - key,
                    notice = result.exceptionOrNull()?.let { BackupNotice(R.string.backup_failed, subject, it.failure()) } ?: BackupNotice(done, subject),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    companion object {

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { BackupViewModel(repository) }
        }
    }
}
