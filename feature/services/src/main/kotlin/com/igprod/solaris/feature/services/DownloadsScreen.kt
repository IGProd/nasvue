package com.igprod.solaris.feature.services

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisFab
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.format.rateText
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NO_DESTINATION
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.DownloadStatus
import com.igprod.solaris.core.model.DownloadTask
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.designsystem.R as DesignR

@Composable
fun DownloadsRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    viewModel: DownloadsViewModel = viewModel(factory = DownloadsViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    DownloadsScreen(state, contentPadding, onBack, onPackages, viewModel, modifier)
}

@Composable
internal fun DownloadsScreen(
    state: DownloadsUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: DownloadsViewModel,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<DownloadTask?>(null) }
    var deleting by remember { mutableStateOf<DownloadTask?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val usable = state.failure == null || state.tasks.isNotEmpty()

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.downloads_title),
            onBack = onBack,
            contentPadding = contentPadding,
            menu = buildList {
                add(MenuChoice(stringResource(R.string.downloads_refresh)) { viewModel.load() })
                if (usable) {
                    add(MenuChoice(stringResource(R.string.downloads_pause_all)) { viewModel.pauseAll(pause = true) })
                    add(MenuChoice(stringResource(R.string.downloads_resume_all)) { viewModel.pauseAll(pause = false) })
                    add(MenuChoice(stringResource(R.string.downloads_clear_finished)) { viewModel.clearFinished() })
                }
            },
            floating = {
                if (!state.loading && usable) {
                    SolarisFab(
                        onClick = { adding = true },
                        label = stringResource(R.string.downloads_add),
                        modifier = Modifier.align(Alignment.BottomEnd).offset(x = -(53.8.dp - 32.dp), y = -(119.dp - 32.dp)),
                    )
                }
            },
        ) {
            Spacer(Modifier.height(18.dp))
            when {
                state.loading && state.tasks.isEmpty() -> LoadingRows(stringResource(R.string.downloads_loading))
                state.failure == Failure.Missing -> MessageCard(
                    stringResource(R.string.downloads_missing),
                    action = onPackages?.let { stringResource(R.string.docker_open_packages) },
                    onAction = { onPackages?.invoke() },
                )
                state.failure != null && state.tasks.isEmpty() ->
                    MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                else -> {
                    Summary(state)
                    Spacer(Modifier.height(14.dp))
                    SolarisChipTabs(
                        tabs = listOf(stringResource(R.string.downloads_tab_active), stringResource(R.string.downloads_tab_finished)),
                        selected = tab,
                        onSelect = { tab = it },
                        modifier = Modifier.padding(horizontal = 10.5.dp),
                        equalWidths = true,
                        textStyle = SolarisType.ChipSmall,
                    )
                    Spacer(Modifier.height(16.dp))
                    val shown = state.tasks.filter { it.done == (tab == 1) }
                    if (shown.isEmpty()) {
                        MessageCard(stringResource(if (tab == 0) R.string.downloads_none_active else R.string.downloads_none_finished))
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            shown.forEach { task ->
                                val busy = task.id in state.working || ALL in state.working
                                ItemCard(
                                    art = DesignR.drawable.sol_ic_download_station,
                                    title = task.title,
                                    lines = listOf(amountLine(task), task.destination),
                                    status = statusLabel(task) to (task.status != DownloadStatus.Error && task.status != DownloadStatus.Paused),
                                    busy = busy,
                                    onClick = { picked = task },
                                    pill = when {
                                        busy -> null
                                        task.status == DownloadStatus.Paused || task.status == DownloadStatus.Error ->
                                            stringResource(R.string.downloads_resume) to { viewModel.resume(task) }
                                        !task.done -> stringResource(R.string.downloads_pause) to { viewModel.pause(task) }
                                        else -> null
                                    },
                                    progress = task.progress.takeIf { !task.done },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(120.dp))
        }
        NoticeBar(
            state.notice?.let { noticeText(it) },
            viewModel::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    picked?.let { task ->
        ActionSheet(
            title = task.title,
            subtitle = task.destination.ifBlank { null },
            leading = { ArtIcon(DesignR.drawable.sol_ic_download_station, 46.dp) },
            actions = buildList {
                if (task.status == DownloadStatus.Paused || task.status == DownloadStatus.Error) {
                    add(SheetAction(stringResource(R.string.downloads_resume)) { viewModel.resume(task) })
                } else if (!task.done) {
                    add(SheetAction(stringResource(R.string.downloads_pause)) { viewModel.pause(task) })
                }
                add(SheetAction(stringResource(R.string.downloads_delete), danger = true) { deleting = task })
            },
            onDismiss = { picked = null },
        )
    }
    val cancel = stringResource(DesignR.string.action_cancel)
    deleting?.let { task ->
        ConfirmDialog(
            title = stringResource(R.string.downloads_delete_title, task.title),
            body = stringResource(if (task.done) R.string.downloads_delete_done_body else R.string.downloads_delete_body),
            confirm = stringResource(R.string.downloads_delete),
            dismiss = cancel,
            onConfirm = {
                viewModel.delete(task)
                deleting = null
            },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
    if (adding) {
        var link by rememberSaveable { mutableStateOf("") }
        ConfirmDialog(
            title = stringResource(R.string.downloads_add_title),
            body = stringResource(R.string.downloads_add_body),
            confirm = stringResource(R.string.downloads_add_confirm),
            dismiss = cancel,
            onConfirm = {
                viewModel.add(link)
                adding = false
            },
            onDismiss = { adding = false },
        ) {
            SolarisField(
                value = link,
                onValueChange = { link = it },
                label = stringResource(R.string.downloads_link),
                placeholder = stringResource(R.string.downloads_link_hint),
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        }
    }
}

/** The total speeds, and how many tasks download, wait or are done. */
@Composable
private fun Summary(state: DownloadsUiState) {
    GlassCard {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
            val speeds = state.speeds
            Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                Speed(stringResource(R.string.downloads_speed_down), speeds?.down ?: state.tasks.sumOf { it.speedDown })
                Speed(stringResource(R.string.downloads_speed_up), speeds?.up ?: state.tasks.sumOf { it.speedUp })
            }
            Spacer(Modifier.height(10.dp))
            val active = state.tasks.count { it.status == DownloadStatus.Downloading }
            val finished = state.tasks.count { it.done }
            Text(
                stringResource(R.string.downloads_counts, active, state.tasks.size - active - finished, finished),
                style = SolarisType.ReadingLabel,
                color = SolarisColors.InkSecondary,
            )
        }
    }
}

@Composable
private fun Speed(label: String, bytesPerSecond: Long) {
    Column {
        Text(label, style = SolarisType.ReadingLabel, color = SolarisColors.InkSecondary)
        Text(rateText(bytesPerSecond), style = SolarisType.ReadingValue, color = SolarisColors.Ink)
    }
}

@Composable
private fun amountLine(task: DownloadTask): String = when {
    task.size <= 0 -> stringResource(R.string.downloads_size_unknown)
    task.done -> sizeText(task.size)
    task.status == DownloadStatus.Downloading ->
        stringResource(R.string.downloads_amount_speed, sizeText(task.downloaded), sizeText(task.size), rateText(task.speedDown))
    else -> stringResource(R.string.downloads_amount, sizeText(task.downloaded), sizeText(task.size))
}

@Composable
private fun statusLabel(task: DownloadTask): String = stringResource(
    when (task.status) {
        DownloadStatus.Waiting -> R.string.downloads_status_waiting
        DownloadStatus.Downloading -> R.string.downloads_status_downloading
        DownloadStatus.Paused -> R.string.downloads_status_paused
        DownloadStatus.Finishing -> R.string.downloads_status_finishing
        DownloadStatus.Finished -> R.string.downloads_status_finished
        DownloadStatus.Checking -> R.string.downloads_status_checking
        DownloadStatus.Seeding -> R.string.downloads_status_seeding
        DownloadStatus.Extracting -> R.string.downloads_status_extracting
        DownloadStatus.Error -> R.string.downloads_status_error
    },
)

@Composable
private fun noticeText(notice: DownloadsNotice): String {
    val failure = notice.failure ?: return stringResource(notice.text, notice.subject)
    val why = if (failure == Failure.Refused(NO_DESTINATION)) stringResource(R.string.downloads_no_destination) else failureText(failure)
    return if (notice.subject.isEmpty()) stringResource(notice.text, why) else stringResource(notice.text, notice.subject, why)
}
