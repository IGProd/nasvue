package com.igprod.solaris.feature.services

import android.text.format.Formatter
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
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LinkRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.ValueRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.dsm.AntivirusScan
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.AntivirusSettings
import com.igprod.solaris.core.model.AntivirusState
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.QuarantinedFile
import java.text.NumberFormat
import com.igprod.solaris.core.designsystem.R as DesignR

@Composable
fun AntivirusRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    viewModel: AntivirusViewModel = viewModel(factory = AntivirusViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    AntivirusScreen(state, contentPadding, onBack, onPackages, viewModel, modifier)
}

@Composable
internal fun AntivirusScreen(
    state: AntivirusUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: AntivirusViewModel,
    modifier: Modifier = Modifier,
) {
    var stopping by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<QuarantinedFile?>(null) }
    var deleting by remember { mutableStateOf<QuarantinedFile?>(null) }
    var restoring by remember { mutableStateOf<QuarantinedFile?>(null) }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.antivirus_title),
            onBack = onBack,
            contentPadding = contentPadding,
            menu = listOf(
                MenuChoice(stringResource(R.string.page_refresh)) { viewModel.load() },
            ),
        ) {
            val antivirus = state.antivirus
            when {
                antivirus == null && state.failure == Failure.Missing -> MessageCard(
                    stringResource(R.string.antivirus_missing),
                    action = onPackages?.let { stringResource(R.string.page_open_packages) },
                    onAction = { onPackages?.invoke() },
                )
                antivirus == null && !state.loading && state.failure != null ->
                    MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                antivirus == null -> LoadingRows(stringResource(R.string.antivirus_loading))
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Overview(antivirus, busy = state.working.any { it.startsWith(AntivirusViewModel.OVERVIEW) })
                        Actions(antivirus, state.working, viewModel, onStop = { stopping = true })
                    }
                    state.quarantine?.let { files ->
                        SectionLabel(stringResource(R.string.antivirus_quarantine))
                        Quarantine(files, state.working, onPick = { picked = it })
                    }
                    state.settings?.let { settings ->
                        SectionLabel(stringResource(R.string.antivirus_settings))
                        Settings(settings, busy = AntivirusViewModel.SETTINGS in state.working, onSave = viewModel::save)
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

    picked?.let { file ->
        ActionSheet(
            title = file.fileName,
            subtitle = file.threat.ifBlank { null },
            actions = listOf(
                SheetAction(stringResource(R.string.antivirus_restore)) { restoring = file },
                SheetAction(stringResource(R.string.antivirus_delete), danger = true) { deleting = file },
            ),
            onDismiss = { picked = null },
        )
    }
    restoring?.let { file ->
        ConfirmDialog(
            title = stringResource(R.string.antivirus_restore_title, file.fileName),
            body = stringResource(R.string.antivirus_restore_body),
            confirm = stringResource(R.string.antivirus_restore),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.restore(file)
                restoring = null
            },
            onDismiss = { restoring = null },
            danger = true,
        )
    }
    deleting?.let { file ->
        ConfirmDialog(
            title = stringResource(R.string.antivirus_delete_title, file.fileName),
            body = stringResource(R.string.antivirus_delete_body),
            confirm = stringResource(R.string.antivirus_delete),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.delete(file)
                deleting = null
            },
            onDismiss = { deleting = null },
            danger = true,
        )
    }
    if (stopping) {
        ConfirmDialog(
            title = stringResource(R.string.antivirus_stop_title),
            body = stringResource(R.string.antivirus_stop_body),
            confirm = stringResource(R.string.antivirus_stop),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.stop()
                stopping = false
            },
            onDismiss = { stopping = false },
            danger = true,
        )
    }
}

/** What Antivirus Essential does now, its definitions, and how far a scan or an update went. */
@Composable
private fun Overview(antivirus: AntivirusState, busy: Boolean) {
    val context = LocalContext.current
    val separator = stringResource(R.string.page_separator)
    val numbers = remember { NumberFormat.getIntegerInstance() }
    val definitions = antivirus.definitions?.let { date ->
        stringResource(if (antivirus.definitionsOld) R.string.antivirus_definitions_old else R.string.antivirus_definitions, date)
    } ?: stringResource(R.string.antivirus_definitions_unknown)
    val found = antivirus.handled.toInt()
    val detail = when {
        antivirus.scanning && antivirus.total > 0 -> listOfNotNull(
            stringResource(R.string.antivirus_scanned, numbers.format(antivirus.scanned), numbers.format(antivirus.total)),
            stringResource(R.string.antivirus_round, antivirus.round, antivirus.rounds).takeIf { antivirus.rounds > 1 },
            pluralStringResource(R.plurals.antivirus_found, found, found).takeIf { found > 0 },
        ).joinToString(separator)
        antivirus.updating && antivirus.download > 0 -> stringResource(
            R.string.antivirus_downloaded,
            Formatter.formatShortFileSize(context, antivirus.downloaded),
            Formatter.formatShortFileSize(context, antivirus.download),
        )
        antivirus.quarantined > 0 -> pluralStringResource(R.plurals.antivirus_quarantined, antivirus.quarantined, antivirus.quarantined)
        else -> stringResource(R.string.antivirus_quarantine_empty)
    }
    ItemCard(
        art = DesignR.drawable.sol_ic_security,
        title = statusTitle(antivirus),
        lines = listOf(definitions, detail),
        status = statusPill(antivirus),
        busy = busy || (antivirus.active && antivirus.progress == null),
        onClick = {},
        progress = antivirus.progress,
    )
}

/** The Overview's buttons, as DSM's page shows and enables them for the status. */
@Composable
private fun Actions(antivirus: AntivirusState, working: Set<String>, viewModel: AntivirusViewModel, onStop: () -> Unit) {
    val idle = working.none { it.startsWith(AntivirusViewModel.OVERVIEW) }
    val rows = buildList<@Composable () -> Unit> {
        if (antivirus.scanning) {
            if (antivirus.canPause) {
                add {
                    LinkRow(stringResource(if (antivirus.paused) R.string.antivirus_resume else R.string.antivirus_pause), enabled = idle) {
                        viewModel.pause(!antivirus.paused)
                    }
                }
            }
            if (antivirus.canStop) add { LinkRow(stringResource(R.string.antivirus_stop), danger = true, enabled = idle, onClick = onStop) }
        } else {
            when (antivirus.status) {
                "infected", "completed" -> add { LinkRow(stringResource(R.string.antivirus_acknowledge), enabled = idle) { viewModel.acknowledge() } }
                "danger" -> {
                    add { LinkRow(stringResource(R.string.antivirus_retry), enabled = idle) { viewModel.retry() } }
                    add { LinkRow(stringResource(R.string.antivirus_clear), enabled = idle) { viewModel.clearWarning() } }
                }
            }
            add { LinkRow(stringResource(R.string.antivirus_full_scan), enabled = idle && antivirus.canScan) { viewModel.scan(AntivirusScan.Full) } }
            add { LinkRow(stringResource(R.string.antivirus_system_scan), enabled = idle && antivirus.canScan) { viewModel.scan(AntivirusScan.System) } }
            add { LinkRow(stringResource(R.string.antivirus_update), enabled = idle && !antivirus.active) { viewModel.update() } }
        }
    }
    if (rows.isEmpty()) return
    GlassCard {
        Column {
            rows.forEachIndexed { index, row ->
                if (index > 0) RowDivider()
                row()
            }
        }
    }
}

@Composable
private fun Quarantine(files: List<QuarantinedFile>, working: Set<String>, onPick: (QuarantinedFile) -> Unit) {
    if (files.isEmpty()) {
        MessageCard(stringResource(R.string.antivirus_quarantine_none))
        return
    }
    val separator = stringResource(R.string.page_separator)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        files.forEach { file ->
            val busy = file.key in working
            ItemCard(
                art = DesignR.drawable.sol_ic_warning,
                title = file.fileName,
                lines = listOf(
                    file.path.substringBeforeLast('/', ""),
                    listOf(file.threat, file.time).filter { it.isNotBlank() }.joinToString(separator),
                ),
                status = null,
                busy = busy,
                onClick = { if (!busy) onPick(file) },
            )
        }
    }
}

/** The settings DSM's Settings tab gives: what to do with a threat, and the four switches of a scan. */
@Composable
private fun Settings(settings: AntivirusSettings, busy: Boolean, onSave: (AntivirusSettings) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val save = { changed: AntivirusSettings -> if (!busy) onSave(changed) }
    GlassCard {
        Column {
            Box {
                val leave = settings.virusAction == "do_nothing"
                ValueRow(
                    stringResource(R.string.antivirus_virus_action),
                    stringResource(if (leave) R.string.antivirus_action_nothing else R.string.antivirus_action_quarantine),
                    onClick = { if (!busy) choosing = true },
                    busy = busy,
                )
                if (choosing) {
                    DropMenu(
                        choices = listOf(
                            MenuChoice(stringResource(R.string.antivirus_action_quarantine), selected = !leave) {
                                if (leave) save(settings.copy(virusAction = "quarantine_it"))
                            },
                            MenuChoice(stringResource(R.string.antivirus_action_nothing), selected = leave) {
                                if (!leave) save(settings.copy(virusAction = "do_nothing"))
                            },
                        ),
                        onDismiss = { choosing = false },
                    )
                }
            }
            RowDivider()
            ToggleRow(stringResource(R.string.antivirus_update_first), settings.updateFirst, { save(settings.copy(updateFirst = it)) })
            RowDivider()
            ToggleRow(
                stringResource(R.string.antivirus_smart_scan),
                settings.smartScan,
                { save(settings.copy(smartScan = it)) },
                body = stringResource(R.string.antivirus_smart_scan_body),
            )
            RowDivider()
            ToggleRow(
                stringResource(R.string.antivirus_listed_types),
                settings.listedTypesOnly,
                { save(settings.copy(listedTypesOnly = it)) },
                body = stringResource(R.string.antivirus_listed_types_body),
            )
            RowDivider()
            ToggleRow(
                stringResource(R.string.antivirus_allow_list),
                settings.allowList,
                { save(settings.copy(allowList = it)) },
                body = stringResource(R.string.antivirus_allow_list_body),
            )
        }
    }
}

@Composable
private fun statusTitle(antivirus: AntivirusState): String = stringResource(
    when (antivirus.status) {
        "secure" -> R.string.antivirus_status_secure
        "preparing" -> R.string.antivirus_status_preparing
        "scanning" -> if (antivirus.paused) R.string.antivirus_status_paused else R.string.antivirus_status_scanning
        "updating", "installvirusdef" -> R.string.antivirus_status_updating
        "infected" -> R.string.antivirus_status_infected
        "completed" -> R.string.antivirus_status_completed
        "danger" -> R.string.antivirus_status_danger
        "reprocessing" -> R.string.antivirus_status_reprocessing
        "scan_failed" -> R.string.antivirus_status_scan_failed
        "update_failed", "local_update_failed" -> R.string.antivirus_status_update_failed
        "licenseexpired" -> R.string.antivirus_status_licence_expired
        "licenseinvalid" -> R.string.antivirus_status_licence_invalid
        "timeerror" -> R.string.antivirus_status_time
        "mydserror" -> R.string.antivirus_status_account
        else -> R.string.antivirus_status_other
    },
)

/** A short word for the status; none while a scan or an update runs, since the title and progress say it. */
@Composable
private fun statusPill(antivirus: AntivirusState): Pair<String, Boolean>? = when (antivirus.status) {
    "secure", "completed" -> stringResource(R.string.antivirus_pill_ok) to true
    "preparing", "scanning", "reprocessing", "updating", "installvirusdef" -> null
    "infected" -> stringResource(R.string.antivirus_pill_found) to false
    else -> stringResource(R.string.antivirus_pill_check) to false
}
