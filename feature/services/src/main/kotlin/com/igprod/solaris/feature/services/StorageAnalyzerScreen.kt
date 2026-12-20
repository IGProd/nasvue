package com.igprod.solaris.feature.services

import android.text.format.DateFormat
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.StorageReport
import java.text.DateFormatSymbols
import java.util.Calendar
import com.igprod.solaris.core.designsystem.R as DesignR

@Composable
fun StorageAnalyzerRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    viewModel: StorageAnalyzerViewModel = viewModel(factory = StorageAnalyzerViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    StorageAnalyzerScreen(state, contentPadding, onBack, onPackages, viewModel, modifier)
}

@Composable
internal fun StorageAnalyzerScreen(
    state: StorageAnalyzerUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: StorageAnalyzerViewModel,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.analyzer_title),
            onBack = onBack,
            contentPadding = contentPadding,
            menu = listOf(
                MenuChoice(stringResource(R.string.page_refresh)) { viewModel.load() },
            ),
        ) {
            val reports = state.reports
            when {
                reports == null && state.failure == Failure.Missing -> MessageCard(
                    stringResource(R.string.analyzer_missing),
                    action = onPackages?.let { stringResource(R.string.page_open_packages) },
                    onAction = { onPackages?.invoke() },
                )
                reports == null && !state.loading && state.failure != null ->
                    MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                reports == null -> LoadingRows(stringResource(R.string.analyzer_loading))
                reports.isEmpty() -> MessageCard(stringResource(R.string.analyzer_none))
                else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    reports.forEach { report ->
                        val busy = report.id in state.working
                        ItemCard(
                            art = DesignR.drawable.sol_ic_storage,
                            title = report.name,
                            lines = listOf(scheduleText(report), resultText(report)),
                            status = reportStatus(report),
                            busy = busy || report.running,
                            onClick = {},
                            pill = if (busy || report.running) null else stringResource(R.string.analyzer_make_now) to { viewModel.makeNow(report) },
                        )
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
}

/** When the report runs: its week days (DSM counts from Sunday) and its time, in the phone's own words. */
@Composable
private fun scheduleText(report: StorageReport): String {
    if (!report.scheduled || report.days.isEmpty()) return stringResource(R.string.analyzer_unscheduled)
    val context = LocalContext.current
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, report.hour)
        set(Calendar.MINUTE, report.minute)
    }.time.let { DateFormat.getTimeFormat(context).format(it) }
    if (report.days.size == 7) return stringResource(R.string.analyzer_daily, time)
    val names = DateFormatSymbols.getInstance().shortWeekdays
    val days = report.days.filter { it in 0..6 }.joinToString(", ") { names[it + Calendar.SUNDAY] }
    return stringResource(R.string.analyzer_weekly, days, time)
}

@Composable
private fun resultText(report: StorageReport): String = stringResource(
    when {
        report.running -> R.string.analyzer_result_running
        report.status == "fail" -> R.string.analyzer_result_failed
        report.ready -> R.string.analyzer_result_ready
        else -> R.string.analyzer_result_none
    },
)

@Composable
private fun reportStatus(report: StorageReport): Pair<String, Boolean>? = when {
    report.running -> stringResource(R.string.analyzer_status_running) to true
    report.status == "fail" -> stringResource(R.string.analyzer_status_failed) to false
    report.ready -> stringResource(R.string.analyzer_status_ready) to true
    else -> null
}
