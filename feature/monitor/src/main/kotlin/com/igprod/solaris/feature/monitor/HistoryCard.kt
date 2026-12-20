package com.igprod.solaris.feature.monitor

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.igprod.solaris.core.designsystem.component.ActionPill
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.AreaChart
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.TabularFigures
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.format.rateText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.HistoryRange
import com.igprod.solaris.core.dsm.HistoryResource
import com.igprod.solaris.core.dsm.UsageHistory
import com.igprod.solaris.core.pro.rememberProGate
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import com.igprod.solaris.core.designsystem.R as DesignR

/** The spans of the chips, in DSM's order. */
private val Ranges = listOf(
    HistoryRange.Week to R.string.monitor_history_week,
    HistoryRange.Month to R.string.monitor_history_month,
    HistoryRange.HalfYear to R.string.monitor_history_half_year,
    HistoryRange.Year to R.string.monitor_history_year,
)

private val HistoryChartHeight = 132.dp

/** Most points a history line draws: about one every 1.5 dp across a phone, so a week stays readable. */
private const val MaxPoints = 240

/** [values] averaged in runs of equal length down to at most [count] points, oldest first. */
internal fun averagedDown(values: List<Float>, count: Int): List<Float> {
    if (values.size <= count) return values
    return List(count) { i ->
        val from = values.size * i / count
        val to = values.size * (i + 1) / count
        var sum = 0f
        for (j in from until to) sum += values[j]
        sum / (to - from)
    }
}

/**
 * The history of a Monitor tab (Nasvue Pro): DSM's usage history of [resource] over 7 days, 30 days,
 * 6 months or 12 months, with its average and peak. DSM keeps it only when usage history is on in
 * Resource Monitor; the card offers to turn it on.
 */
@Composable
internal fun HistoryCard(resource: HistoryResource, viewModel: HistoryViewModel) {
    val proGate = rememberProGate()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val state = uiState
    var askOn by remember { mutableStateOf(false) }
    if (proGate.unlocked) LaunchedEffect(resource) { viewModel.show(resource) }
    GlassCard(fill = GlassDefaults.PaleFill) {
        Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 18.dp)) {
            Text(
                stringResource(R.string.monitor_history),
                style = SolarisType.CardHeading,
                color = SolarisColors.Ink,
                maxLines = 1,
                modifier = Modifier.padding(start = 20.5.dp, end = 20.dp),
            )
            Spacer(Modifier.height(14.dp))
            SolarisChipTabs(
                tabs = Ranges.map { stringResource(it.second) },
                selected = Ranges.indexOfFirst { it.first == state.range },
                onSelect = { index -> proGate { viewModel.show(resource, Ranges[index].first) } },
                modifier = Modifier.padding(horizontal = 14.dp),
                equalWidths = true,
                height = 32.dp,
                textStyle = SolarisType.ChipSmall,
            )
            Spacer(Modifier.height(16.dp))
            val history = state.history
            when {
                !proGate.unlocked -> Note(stringResource(R.string.monitor_history_pro), stringResource(R.string.monitor_history_see_pro)) {
                    proGate {}
                }
                state.keptFailure != null -> Note(failureText(state.keptFailure), stringResource(DesignR.string.action_retry), onAction = viewModel::retry)
                state.kept == null -> Note(stringResource(R.string.monitor_history_loading))
                state.kept == false -> {
                    Note(stringResource(R.string.monitor_history_off), stringResource(R.string.monitor_history_turn_on)) { askOn = true }
                    state.switchFailure?.let { failure ->
                        Note(stringResource(R.string.monitor_history_switch_failed, failureText(failure)), color = SolarisColors.BadgeRed)
                    }
                }
                state.failure != null -> Note(failureText(state.failure), stringResource(DesignR.string.action_retry), onAction = viewModel::retry)
                history == null -> Note(stringResource(R.string.monitor_history_loading))
                history.isEmpty -> Note(stringResource(R.string.monitor_history_empty))
                else -> HistoryFigures(resource, history, state.range)
            }
        }
    }
    if (askOn) {
        ConfirmDialog(
            title = stringResource(R.string.monitor_history_on_title),
            body = stringResource(R.string.monitor_history_on_body),
            confirm = stringResource(R.string.monitor_history_turn_on),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                askOn = false
                viewModel.keepHistory()
            },
            onDismiss = { askOn = false },
        )
    }
}

@Composable
private fun HistoryFigures(resource: HistoryResource, history: UsageHistory, range: HistoryRange) {
    val colors = when (resource) {
        HistoryResource.Cpu -> listOf(CpuLine)
        HistoryResource.Memory -> listOf(MemoryLine)
        HistoryResource.Network -> listOf(DownloadLine, UploadLine)
    }
    // Drawn as Activity draws its traffic: download over upload, the first fill fading out early.
    val shown = remember(history) { history.lines.map { averagedDown(it, MaxPoints) } }
    val scale = if (resource == HistoryResource.Network) (shown.maxOf { it.maxOrNull() ?: 0f } * 1.25f).coerceAtLeast(1f) else 100f
    Box(Modifier.fillMaxWidth().height(HistoryChartHeight)) {
        shown.forEachIndexed { index, line ->
            AreaChart(
                points = line.map { it / scale },
                line = colors[index % colors.size],
                modifier = Modifier.fillMaxSize(),
                fillAlpha = if (index == 0) 0.32f else 0.3f,
                fadeDepth = if (index == 0 && shown.size > 1) 48.dp else Dp.Unspecified,
            )
        }
    }
    val points = history.lines.maxOf { it.size }
    if (history.endSeconds > 0 && history.intervalSeconds > 0) {
        Row(Modifier.fillMaxWidth().padding(start = 20.5.dp, end = 20.dp, top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(dayText(history.endSeconds - history.intervalSeconds * (points - 1), range), style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
            Text(dayText(history.endSeconds, range), style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
        }
    }
    Row(Modifier.fillMaxWidth().padding(start = 20.5.dp, end = 20.dp, top = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Figure(stringResource(R.string.monitor_history_average), history.lines.map { if (it.isEmpty()) 0f else it.average().toFloat() }, resource, Modifier.weight(1f))
        Figure(stringResource(R.string.monitor_history_peak), history.lines.map { it.maxOrNull() ?: 0f }, resource, Modifier.weight(1f))
    }
}

/** One figure of every line: a percentage, or download and upload rates. */
@Composable
private fun Figure(label: String, values: List<Float>, resource: HistoryResource, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = SolarisType.RowBodySmall, color = SolarisColors.InkSecondary, maxLines = 1)
        Text(
            if (resource == HistoryResource.Network) {
                stringResource(R.string.monitor_traffic_value, rateText(values[0].toLong()), rateText(values.getOrElse(1) { 0f }.toLong()))
            } else {
                stringResource(R.string.monitor_percent, values[0].roundToInt())
            },
            style = SolarisType.RowTitleSmall.merge(TabularFigures),
            color = SolarisColors.Ink,
            maxLines = 1,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun Note(text: String, action: String? = null, color: Color = SolarisColors.InkSecondary, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = SolarisType.NoticeBody, color = color, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(12.dp))
            ActionPill(action, onAction)
        }
    }
}

/** The day (7 and 30 days) or the month (6 and 12 months) of [epochSeconds], in the phone's language. */
private fun dayText(epochSeconds: Long, range: HistoryRange): String {
    val locale = Locale.getDefault()
    val skeleton = if (range == HistoryRange.Week || range == HistoryRange.Month) "dMMM" else "MMMyyyy"
    val formatter = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
    return formatter.format(Instant.ofEpochSecond(epochSeconds).atZone(ZoneId.systemDefault()))
}
