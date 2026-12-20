package com.igprod.solaris.feature.protection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.BackupTask
import com.igprod.solaris.core.model.CloudConnection
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.designsystem.R as DesignR

@Composable
fun BackupRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    viewModel: BackupViewModel = viewModel(factory = BackupViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    BackupScreen(state, contentPadding, onBack, onPackages, viewModel, modifier)
}

@Composable
internal fun BackupScreen(
    state: BackupUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: BackupViewModel,
    modifier: Modifier = Modifier,
) {
    var cancelling by remember { mutableStateOf<BackupTask?>(null) }
    val packages = onPackages?.let { stringResource(R.string.backup_open_packages) }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.backup_title),
            onBack = onBack,
            contentPadding = contentPadding,
            menu = listOf(MenuChoice(stringResource(R.string.backup_refresh)) { viewModel.load() }),
        ) {
            SectionLabel(stringResource(R.string.backup_section_hyper))
            val tasks = state.tasks
            when {
                tasks == null && state.loading -> LoadingRows(stringResource(R.string.backup_loading))
                tasks == null && state.tasksFailure == Failure.Missing ->
                    MessageCard(stringResource(R.string.backup_hyper_missing), action = packages, onAction = { onPackages?.invoke() })
                tasks == null && state.tasksFailure != null ->
                    MessageCard(failureText(state.tasksFailure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                tasks.isNullOrEmpty() -> MessageCard(stringResource(R.string.backup_hyper_none))
                else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    tasks.forEach { task -> TaskCard(task, busy = task.key in state.working, onBackUp = { viewModel.backUp(task) }, onCancel = { cancelling = task }) }
                }
            }
            SectionLabel(stringResource(R.string.backup_section_cloud))
            val clouds = state.clouds
            when {
                clouds == null && state.loading -> LoadingRows(stringResource(R.string.backup_loading))
                clouds == null && state.cloudsFailure == Failure.Missing ->
                    MessageCard(stringResource(R.string.backup_cloud_missing), action = packages, onAction = { onPackages?.invoke() })
                clouds == null && state.cloudsFailure != null ->
                    MessageCard(failureText(state.cloudsFailure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                clouds.isNullOrEmpty() -> MessageCard(stringResource(R.string.backup_cloud_none))
                else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    clouds.forEach { connection ->
                        val busy = connection.key in state.working
                        ItemCard(
                            art = DesignR.drawable.sol_ic_cloud_sync,
                            title = connection.name,
                            lines = listOf(connection.account, cloudLine(connection)),
                            status = cloudStatus(connection) to (connection.status == "uptodate" || connection.status == "syncing"),
                            busy = busy || connection.status == "syncing",
                            onClick = {},
                            pill = when {
                                busy -> null
                                connection.paused -> stringResource(R.string.backup_resume) to { viewModel.pause(connection, pause = false) }
                                else -> stringResource(R.string.backup_pause) to { viewModel.pause(connection, pause = true) }
                            },
                        )
                    }
                }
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

    cancelling?.let { task ->
        ConfirmDialog(
            title = stringResource(R.string.backup_cancel_title, task.name),
            body = stringResource(R.string.backup_cancel_body),
            confirm = stringResource(R.string.backup_cancel),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.cancel(task)
                cancelling = null
            },
            onDismiss = { cancelling = null },
            danger = true,
        )
    }
}

@Composable
private fun TaskCard(task: BackupTask, busy: Boolean, onBackUp: () -> Unit, onCancel: () -> Unit) {
    ItemCard(
        art = DesignR.drawable.sol_ic_backup,
        title = task.name,
        lines = listOf(
            if (task.lastTime.isBlank()) stringResource(R.string.backup_never) else stringResource(R.string.backup_last, task.lastTime),
            if (task.nextTime.isBlank()) "" else stringResource(R.string.backup_next, task.nextTime),
        ),
        status = taskStatus(task),
        busy = busy || (task.running && task.progress == null),
        onClick = {},
        pill = when {
            busy -> null
            task.running -> stringResource(R.string.backup_cancel) to onCancel
            task.usable -> stringResource(R.string.backup_now) to onBackUp
            else -> null
        },
        progress = task.progress.takeIf { task.running },
    )
}

/** What the task does now, or how its last backup ended; green when all is well. */
@Composable
private fun taskStatus(task: BackupTask): Pair<String, Boolean> = when {
    !task.usable -> stringResource(R.string.backup_needs_dsm) to false
    task.running -> stringResource(
        when (task.status) {
            "waiting" -> R.string.backup_status_waiting
            "detect" -> R.string.backup_status_checking
            "restore" -> R.string.backup_status_restoring
            else -> R.string.backup_status_running
        },
    ) to true
    else -> when (task.lastResult) {
        "done", "success" -> stringResource(R.string.backup_result_done) to true
        "partial" -> stringResource(R.string.backup_result_partial) to false
        "fail", "failed", "error" -> stringResource(R.string.backup_result_failed) to false
        "cancel", "canceled", "cancelled" -> stringResource(R.string.backup_result_cancelled) to false
        "suspend", "suspended" -> stringResource(R.string.backup_result_suspended) to false
        else -> stringResource(R.string.backup_result_none) to false
    }
}

@Composable
private fun cloudStatus(connection: CloudConnection): String = when (connection.status) {
    "uptodate" -> stringResource(R.string.backup_cloud_uptodate)
    "syncing" -> stringResource(R.string.backup_cloud_syncing)
    "connecting" -> stringResource(R.string.backup_cloud_connecting)
    "suspended" -> stringResource(R.string.backup_cloud_paused_state)
    "error" -> stringResource(R.string.backup_cloud_error)
    else -> connection.status.replaceFirstChar { it.titlecase() }
}

@Composable
private fun cloudLine(connection: CloudConnection): String =
    if (connection.unfinished > 0) pluralStringResource(R.plurals.backup_cloud_left, connection.unfinished, connection.unfinished) else connection.cloud
