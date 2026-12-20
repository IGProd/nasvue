package com.igprod.solaris.feature.services

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ActionPill
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.LogEntry
import com.igprod.solaris.core.model.LogKind
import com.igprod.solaris.core.model.LogLevel
import com.igprod.solaris.core.designsystem.R as DesignR
import com.igprod.solaris.core.pro.rememberProGate
import java.time.LocalDate

/** Which lines of those read show: all, or only warnings or errors. */
private enum class LevelFilter(val label: Int, val level: LogLevel?) {
    All(R.string.logs_level_all, null),
    Warnings(R.string.logs_level_warnings, LogLevel.Warning),
    Errors(R.string.logs_level_errors, LogLevel.Error),
}

private fun LogKind.label(): Int = when (this) {
    LogKind.General -> R.string.logs_tab_general
    LogKind.Connection -> R.string.logs_tab_connection
    LogKind.FileTransfer -> R.string.logs_tab_transfers
}

@Composable
fun LogsRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LogsViewModel = viewModel(factory = LogsViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    LogsScreen(state, contentPadding, onBack, viewModel, modifier)
}

@Composable
internal fun LogsScreen(
    state: LogsUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: LogsViewModel,
    modifier: Modifier = Modifier,
) {
    var searching by rememberSaveable { mutableStateOf(state.keyword.isNotEmpty()) }
    var filter by rememberSaveable { mutableIntStateOf(LevelFilter.All.ordinal) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    val proGate = rememberProGate()
    val context = LocalContext.current
    // Export (Nasvue Pro): the owner chooses where the CSV file goes (Downloads, Drive…), then the app writes it.
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.export(context.contentResolver, uri)
    }
    val level = LevelFilter.entries[filter].level
    val shown = if (level == null) state.entries else state.entries.filter { it.level == level }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.logs_title),
            onBack = onBack,
            contentPadding = contentPadding,
            // The log search is Nasvue Pro (docs/PRO.md); closing it never is.
            onSearch = {
                if (searching) {
                    viewModel.search("")
                    searching = false
                } else {
                    proGate { searching = true }
                }
            },
            menu = listOf(
                MenuChoice(stringResource(R.string.logs_refresh)) { viewModel.load() },
                MenuChoice(stringResource(R.string.logs_export)) {
                    proGate { exportFile.launch(logsFileName(state.kind, LocalDate.now())) }
                },
                MenuChoice(stringResource(R.string.logs_clear)) { clearing = true },
            ),
        ) {
            Spacer(Modifier.height(18.dp))
            SolarisChipTabs(
                tabs = LogKind.entries.map { stringResource(it.label()) },
                selected = state.kind.ordinal,
                onSelect = { viewModel.choose(LogKind.entries[it]) },
                modifier = Modifier.padding(horizontal = 10.5.dp),
                equalWidths = true,
                textStyle = SolarisType.ChipSmall,
            )
            if (searching) {
                Spacer(Modifier.height(12.dp))
                SolarisField(
                    value = state.keyword,
                    onValueChange = viewModel::search,
                    label = stringResource(R.string.logs_search),
                    placeholder = stringResource(R.string.logs_search_hint),
                )
            }
            Spacer(Modifier.height(12.dp))
            SolarisChipTabs(
                tabs = LevelFilter.entries.map { stringResource(it.label) },
                selected = filter,
                onSelect = { filter = it },
                modifier = Modifier.padding(horizontal = 10.5.dp),
                equalWidths = true,
                textStyle = SolarisType.ChipSmall,
            )
            Spacer(Modifier.height(14.dp))
            if (state.exporting) {
                LoadingRows(stringResource(R.string.logs_exporting), rows = 1)
                Spacer(Modifier.height(10.dp))
            }
            when {
                // A new search or kind shows skeleton rows while the NAS reads it; the live reads change the list quietly.
                state.loading -> LoadingRows(stringResource(R.string.logs_loading))
                state.failure != null -> MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = { viewModel.load() })
                state.entries.isEmpty() && state.keyword.isNotEmpty() -> MessageCard(stringResource(R.string.logs_none_found))
                state.entries.isEmpty() -> MessageCard(stringResource(R.string.logs_none))
                shown.isEmpty() -> MessageCard(stringResource(R.string.logs_none_level))
                else -> GlassCard {
                    Column {
                        shown.forEachIndexed { index, entry ->
                            if (index > 0) RowDivider()
                            LogRow(entry)
                        }
                    }
                }
            }
            val left = state.total - state.entries.size
            if (!state.loading && state.failure == null && left > 0) {
                Spacer(Modifier.height(14.dp))
                if (state.loadingMore) {
                    LoadingRows(stringResource(R.string.logs_loading), rows = 2)
                } else {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ActionPill(stringResource(R.string.logs_show_more, left), viewModel::more)
                    }
                }
            }
            Spacer(Modifier.height(120.dp))
        }
        NoticeBar(
            state.cleared?.let { result ->
                result.failure?.let { stringResource(R.string.logs_clear_failed, failureText(it)) } ?: stringResource(R.string.logs_cleared)
            } ?: state.exported?.let { result ->
                result.failure?.let { stringResource(R.string.logs_export_failed, failureText(it)) }
                    ?: pluralStringResource(R.plurals.logs_exported, result.lines, result.lines)
            },
            { if (state.cleared != null) viewModel.clearedShown() else viewModel.exportedShown() },
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    if (clearing) {
        ConfirmDialog(
            title = stringResource(R.string.logs_clear_title, stringResource(state.kind.label())),
            body = stringResource(R.string.logs_clear_body),
            confirm = stringResource(R.string.logs_clear),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.clear()
                clearing = false
            },
            onDismiss = { clearing = false },
            danger = true,
            busy = state.clearing,
        )
    }
}

/** One line: its level as a dot, what happened, then who, when and from where. */
@Composable
private fun LogRow(entry: LogEntry) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(9.dp)
                .clip(CircleShape)
                .background(
                    when (entry.level) {
                        LogLevel.Error -> SolarisColors.BadgeRed
                        LogLevel.Warning -> SolarisColors.Timer
                        LogLevel.Info -> SolarisColors.HealthyDotDark
                    },
                ),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            val text = if (entry.command.isNotBlank()) "${entry.command} · ${entry.text}" else entry.text
            Text(text, style = SolarisType.NoticeBody, color = SolarisColors.Ink, maxLines = 5, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            val size = entry.size?.takeIf { it > 0 }?.let { sizeText(it) }
            Text(
                listOfNotNull(entry.who.ifBlank { null }, entry.time.ifBlank { null }, entry.ip.ifBlank { null }, size).joinToString(" · "),
                style = SolarisType.ReadingLabel,
                color = SolarisColors.InkMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
