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
import com.igprod.solaris.core.dsm.TaskDraft
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.deleteTask
import com.igprod.solaris.core.dsm.enableTask
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.newTaskDraft
import com.igprod.solaris.core.dsm.runTask
import com.igprod.solaris.core.dsm.saveTask
import com.igprod.solaris.core.dsm.scheduledTasks
import com.igprod.solaris.core.dsm.taskDraft
import com.igprod.solaris.core.dsm.taskOutput
import com.igprod.solaris.core.dsm.taskRuns
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.ScheduledTask
import com.igprod.solaris.core.model.TaskRun
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The task the screen shows on its own, with its runs and the output of the run the owner opened. */
data class TaskDetail(
    val key: String,
    val runs: List<TaskRun>? = null,
    val runsFailure: Failure? = null,
    /** The timestamp of the run whose output shows. */
    val shownRun: String? = null,
    /** Null while it is read. */
    val output: String? = null,
    val outputFailure: Failure? = null,
)

data class TasksNotice(@StringRes val text: Int, val subject: String, val failure: Failure? = null)

data class TasksUiState(
    val loading: Boolean = true,
    val failure: Failure? = null,
    val tasks: List<ScheduledTask> = emptyList(),
    /** Tasks with an action on its way, by [key]. */
    val working: Set<String> = emptySet(),
    val detail: TaskDetail? = null,
    val notice: TasksNotice? = null,
    /** The task editor, while it is open. */
    val editor: TaskEditing? = null,
)

/** The task editor: [draft] is null while DSM's form loads; [saving] while the save is on its way. */
data class TaskEditing(val draft: TaskDraft? = null, val failure: Failure? = null, val saving: Boolean = false)

/** Scheduled tasks are known by their id; tasks started by an event, by their name. */
internal val ScheduledTask.key: String get() = if (event) "event:$name" else "task:$id"

/** Task Scheduler: the tasks, run now, on or off, delete, and what each run did. */
class TasksViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(TasksUiState())
    val uiState: StateFlow<TasksUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val kept = repository.kept { it.scheduledTasks() } ?: return@launch
            state.update { if (it.loading && it.tasks.isEmpty()) it.copy(tasks = kept) else it }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true, failure = null) }
            attempt { repository.read { it.scheduledTasks() } }
                .onSuccess { tasks -> state.update { it.copy(loading = false, tasks = tasks) } }
                .onFailure { e -> state.update { it.copy(loading = false, failure = e.failure()) } }
        }
    }

    /** Runs, results and changes made elsewhere show here too: read again every few seconds while the screen is in front. */
    suspend fun watch() = beat.run({ LiveRead.PAGE_MS }) {
        if (state.value.failure == null && state.value.working.isEmpty() && state.value.editor == null) {
            attempt { repository.read { it.scheduledTasks() } }.onSuccess { tasks -> state.update { it.copy(tasks = tasks) } }
        }
    }

    fun run(task: ScheduledTask) = work(task, R.string.tasks_ran, after = { if (!task.event) runsOf(task, wait = true) }) { it.runTask(task) }

    fun enable(task: ScheduledTask, on: Boolean) =
        work(task, if (on) R.string.tasks_turned_on else R.string.tasks_turned_off) { it.enableTask(task, on) }

    fun delete(task: ScheduledTask) = work(task, R.string.tasks_deleted, after = { close() }) { it.deleteTask(task) }

    private fun work(task: ScheduledTask, @StringRes done: Int, after: () -> Unit = {}, block: suspend (DsmClient) -> Unit) {
        if (task.key in state.value.working) return
        state.update { it.copy(working = it.working + task.key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { block(it) } }
            val tasks = attempt { repository.read { it.scheduledTasks() } }.getOrNull()
            state.update { current ->
                current.copy(
                    working = current.working - task.key,
                    tasks = tasks ?: current.tasks,
                    notice = result.exceptionOrNull()?.let { TasksNotice(R.string.tasks_failed, task.name, it.failure()) }
                        ?: TasksNotice(done, task.name),
                )
            }
            if (result.isSuccess) after()
        }
    }

    fun open(task: ScheduledTask) {
        state.update { it.copy(detail = TaskDetail(task.key)) }
        if (!task.event) runsOf(task)
    }

    fun close() {
        state.update { it.copy(detail = null) }
    }

    /** Reads the runs of [task] again; just after it was started, DSM needs a moment to list the new run. */
    private fun runsOf(task: ScheduledTask, wait: Boolean = false) {
        viewModelScope.launch {
            if (wait) delay(RUN_LISTED_MS)
            val runs = attempt { repository.withClient { it.taskRuns(task.id) } }
            state.update { current ->
                val detail = current.detail?.takeIf { it.key == task.key } ?: return@update current
                current.copy(detail = detail.copy(runs = runs.getOrNull() ?: detail.runs, runsFailure = runs.exceptionOrNull()?.failure()))
            }
        }
    }

    /** Shows what [run] wrote, or hides it when it shows. */
    fun output(task: ScheduledTask, run: TaskRun) {
        val detail = state.value.detail ?: return
        if (detail.shownRun == run.timestamp) {
            state.update { it.copy(detail = detail.copy(shownRun = null, output = null, outputFailure = null)) }
            return
        }
        state.update { it.copy(detail = detail.copy(shownRun = run.timestamp, output = null, outputFailure = null)) }
        viewModelScope.launch {
            val output = attempt { repository.withClient { it.taskOutput(task.id, run.timestamp) } }
            state.update { current ->
                val shown = current.detail?.takeIf { it.shownRun == run.timestamp } ?: return@update current
                current.copy(detail = shown.copy(output = output.getOrNull() ?: "", outputFailure = output.exceptionOrNull()?.failure()))
            }
        }
    }

    /** Opens the editor on a new script task with DSM's defaults. */
    fun newTask() = openEditor { it.newTaskDraft() }

    /** Opens the editor on [task] (script tasks). */
    fun editTask(task: ScheduledTask) = openEditor { it.taskDraft(task) }

    private fun openEditor(read: suspend (DsmClient) -> TaskDraft) {
        state.update { it.copy(editor = TaskEditing()) }
        viewModelScope.launch {
            val result = attempt { repository.withClient(read) }
            state.update { current ->
                val editor = current.editor ?: return@update current
                current.copy(editor = editor.copy(draft = result.getOrNull(), failure = result.exceptionOrNull()?.failure()))
            }
        }
    }

    /** Creates or changes the task; the editor closes when DSM took it. */
    fun saveTask(draft: TaskDraft) {
        if (state.value.editor?.saving == true) return
        state.update { it.copy(editor = it.editor?.copy(draft = draft, saving = true, failure = null)) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.saveTask(draft) } }
            val failure = result.exceptionOrNull()?.failure()
            if (failure == null) {
                state.update { it.copy(editor = null, notice = TasksNotice(R.string.tasks_saved, draft.name)) }
                load()
            } else {
                state.update { it.copy(editor = it.editor?.copy(saving = false, failure = failure)) }
            }
        }
    }

    fun closeEditor() {
        state.update { it.copy(editor = null) }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    companion object {
        private const val RUN_LISTED_MS = 1_500L

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { TasksViewModel(repository) }
        }
    }
}
