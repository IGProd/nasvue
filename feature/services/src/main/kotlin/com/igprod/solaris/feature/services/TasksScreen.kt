package com.igprod.solaris.feature.services

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LinkRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisFab
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.StatusPill
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.ScheduledTask
import com.igprod.solaris.core.model.TaskEnd
import com.igprod.solaris.core.model.TaskRun
import com.igprod.solaris.core.designsystem.R as DesignR
import com.igprod.solaris.core.pro.rememberProGate

@Composable
fun TasksRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TasksViewModel = viewModel(factory = TasksViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    TasksScreen(state, contentPadding, onBack, viewModel, modifier)
}

@Composable
internal fun TasksScreen(
    state: TasksUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: TasksViewModel,
    modifier: Modifier = Modifier,
) {
    var running by remember { mutableStateOf<ScheduledTask?>(null) }
    var deleting by remember { mutableStateOf<ScheduledTask?>(null) }
    val detail = state.detail
    val task = detail?.let { shown -> state.tasks.firstOrNull { it.key == shown.key } }
    val editor = state.editor
    // Run now stays free; a new task and changes to one are Nasvue Pro (docs/PRO.md).
    val proGate = rememberProGate()
    BackHandler(enabled = detail != null && editor == null) { viewModel.close() }
    BackHandler(enabled = editor != null) { viewModel.closeEditor() }
    if (editor != null) {
        TaskEditorPage(editor, contentPadding, onSave = viewModel::saveTask, onClose = viewModel::closeEditor, modifier)
        return
    }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            task?.name ?: stringResource(R.string.tasks_title),
            onBack = { if (detail != null) viewModel.close() else onBack() },
            contentPadding = contentPadding,
            menu = listOf(
                MenuChoice(stringResource(R.string.tasks_refresh)) {
                    viewModel.load()
                    task?.let(viewModel::open)
                },
            ),
            floating = {
                if (detail == null && (state.tasks.isNotEmpty() || (!state.loading && state.failure == null))) {
                    SolarisFab(
                        onClick = { proGate(viewModel::newTask) },
                        label = stringResource(R.string.tasks_new),
                        modifier = Modifier.align(Alignment.BottomEnd).offset(x = -(53.8.dp - 32.dp), y = -(119.dp - 32.dp)),
                    )
                }
            },
        ) {
            Spacer(Modifier.height(18.dp))
            when {
                task != null -> TaskView(
                    task,
                    detail,
                    busy = task.key in state.working,
                    onRun = { running = task },
                    onEdit = { proGate { viewModel.editTask(task) } },
                    onEnable = { viewModel.enable(task, it) },
                    onDelete = { deleting = task },
                    onOutput = { viewModel.output(task, it) },
                )
                state.loading && state.tasks.isEmpty() -> LoadingRows(stringResource(R.string.tasks_loading))
                state.failure != null && state.tasks.isEmpty() ->
                    MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                state.tasks.isEmpty() -> MessageCard(stringResource(R.string.tasks_none))
                else -> TaskList(state, onOpen = viewModel::open, onRun = { running = it })
            }
            Spacer(Modifier.height(120.dp))
        }
        NoticeBar(
            state.notice?.let { notice ->
                notice.failure?.let { stringResource(notice.text, notice.subject, failureText(it)) } ?: stringResource(notice.text, notice.subject)
            },
            viewModel::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    val cancel = stringResource(DesignR.string.action_cancel)
    running?.let { picked ->
        ConfirmDialog(
            title = stringResource(R.string.tasks_run_title, picked.name),
            body = stringResource(R.string.tasks_run_body),
            confirm = stringResource(R.string.tasks_run),
            dismiss = cancel,
            onConfirm = {
                viewModel.run(picked)
                running = null
            },
            onDismiss = { running = null },
        )
    }
    deleting?.let { picked ->
        ConfirmDialog(
            title = stringResource(R.string.tasks_delete_title, picked.name),
            body = stringResource(R.string.tasks_delete_body),
            confirm = stringResource(R.string.tasks_delete),
            dismiss = cancel,
            onConfirm = {
                viewModel.delete(picked)
                deleting = null
            },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
}

@Composable
private fun TaskList(state: TasksUiState, onOpen: (ScheduledTask) -> Unit, onRun: (ScheduledTask) -> Unit) {
    val total = state.tasks.size
    Text(
        pluralStringResource(R.plurals.tasks_summary, total, total, state.tasks.count { it.enabled }),
        style = SolarisType.ReadingLabel,
        color = SolarisColors.InkSecondary,
        modifier = Modifier.padding(start = 14.dp, bottom = 10.dp),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        state.tasks.forEach { task ->
            val busy = task.key in state.working
            ItemCard(
                art = DesignR.drawable.sol_ic_tasks,
                title = task.name,
                lines = listOf(task.action, nextLine(task)),
                status = stringResource(if (task.enabled) R.string.tasks_on else R.string.tasks_off) to task.enabled,
                busy = busy,
                onClick = { onOpen(task) },
                pill = if (task.canRun && !busy) stringResource(R.string.tasks_run) to { onRun(task) } else null,
            )
        }
    }
}

@Composable
private fun TaskView(
    task: ScheduledTask,
    detail: TaskDetail,
    busy: Boolean,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onEnable: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onOutput: (TaskRun) -> Unit,
) {
    GlassCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtIcon(DesignR.drawable.sol_ic_tasks, 58.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(task.name, style = SolarisType.NoticeTitle, color = SolarisColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (task.action.isNotBlank()) {
                    Text(task.action, style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                if (task.realOwner.isNotBlank()) {
                    Text(stringResource(R.string.tasks_runs_as, task.realOwner), style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary)
                }
                Spacer(Modifier.height(4.dp))
                StatusPill(stringResource(if (task.enabled) R.string.tasks_on else R.string.tasks_off), task.enabled)
            }
        }
    }
    SectionLabel(stringResource(R.string.tasks_section_task))
    GlassCard {
        Column {
            LinkRow(stringResource(R.string.tasks_run_now), enabled = task.canRun && !busy, onClick = onRun)
            if (task.editable) {
                RowDivider()
                LinkRow(stringResource(R.string.tasks_edit), enabled = !busy, onClick = onEdit)
            }
            RowDivider()
            ToggleRow(stringResource(R.string.tasks_enabled), checked = task.enabled, onCheckedChange = onEnable, body = nextLine(task), busy = busy)
            if (task.canDelete) {
                RowDivider()
                LinkRow(stringResource(R.string.tasks_delete), danger = true, enabled = !busy, onClick = onDelete)
            }
        }
    }
    // DSM keeps the runs of scheduled tasks; those of event tasks stay in DSM.
    if (!task.event) Runs(detail, onOutput)
}

/**
 * Script tasks open in the editor. Tasks that run as root are left out for now: DSM saves those
 * through its root API, after the owner types the account password again.
 */
private val ScheduledTask.editable: Boolean get() = type == "script" && canEdit && realOwner != "root"

@Composable
private fun Runs(detail: TaskDetail, onOutput: (TaskRun) -> Unit) {
    SectionLabel(stringResource(R.string.tasks_section_runs))
    val runs = detail.runs
    when {
        runs == null && detail.runsFailure != null -> MessageCard(failureText(detail.runsFailure))
        runs == null -> LoadingRows(stringResource(R.string.tasks_runs_loading))
        runs.isEmpty() -> MessageCard(stringResource(R.string.tasks_runs_none))
        else -> GlassCard {
            Column {
                runs.forEachIndexed { index, run ->
                    if (index > 0) RowDivider()
                    RunRow(run, detail, onClick = { onOutput(run) })
                }
            }
        }
    }
}

/** One run; a tap shows what it wrote below it. */
@Composable
private fun RunRow(run: TaskRun, detail: TaskDetail, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(endColor(run)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(run.start, style = SolarisType.RowTitleSmall, color = SolarisColors.Ink, maxLines = 1)
                Text(endText(run), style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary, maxLines = 1)
            }
        }
        if (detail.shownRun == run.timestamp) {
            Spacer(Modifier.height(10.dp))
            val output = detail.output
            val quiet = SolarisType.NoticeBody
            when {
                detail.outputFailure != null -> Text(failureText(detail.outputFailure), style = quiet, color = SolarisColors.InkSecondary)
                output == null -> Text(stringResource(R.string.tasks_output_loading), style = quiet, color = SolarisColors.InkSecondary)
                output.isBlank() -> Text(stringResource(R.string.tasks_output_none), style = quiet, color = SolarisColors.InkSecondary)
                else -> Text(output.trimEnd(), style = LogStyle, color = SolarisColors.Ink)
            }
        }
    }
}

@Composable
private fun nextLine(task: ScheduledTask): String = when {
    task.event -> stringResource(R.string.tasks_on_event)
    !task.enabled -> stringResource(R.string.tasks_not_scheduled)
    task.next.isNotBlank() -> stringResource(R.string.tasks_next, task.next)
    else -> stringResource(R.string.tasks_no_next)
}

@Composable
private fun endText(run: TaskRun): String {
    val code = run.code
    return when (run.end) {
        TaskEnd.Normal -> if (code == null || code == 0) stringResource(R.string.tasks_end_done) else stringResource(R.string.tasks_end_code, code)
        TaskEnd.Error -> stringResource(R.string.tasks_end_error)
        TaskEnd.Stopped -> stringResource(R.string.tasks_end_stopped)
        TaskEnd.Signal -> stringResource(R.string.tasks_end_signal)
        TaskEnd.Running -> stringResource(R.string.tasks_end_running)
        TaskEnd.Unknown -> stringResource(R.string.tasks_end_unknown)
    }
}

private fun endColor(run: TaskRun): Color = when {
    run.end == TaskEnd.Running -> SolarisColors.Timer
    run.end == TaskEnd.Normal && (run.code ?: 0) == 0 -> SolarisColors.HealthyDotDark
    run.end == TaskEnd.Stopped -> SolarisColors.InkMuted
    else -> SolarisColors.BadgeRed
}
