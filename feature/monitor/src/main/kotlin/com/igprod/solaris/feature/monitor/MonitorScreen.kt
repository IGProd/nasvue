package com.igprod.solaris.feature.monitor

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.LiveBadge
import com.igprod.solaris.core.designsystem.component.LiveChart
import com.igprod.solaris.core.designsystem.component.RollingText
import com.igprod.solaris.core.designsystem.component.TabularFigures
import com.igprod.solaris.core.designsystem.component.rememberLiveValue
import com.igprod.solaris.core.designsystem.component.ScreenMargin
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.format.rateParts
import com.igprod.solaris.core.designsystem.format.rateText
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.layout.centreAt
import com.igprod.solaris.core.designsystem.layout.placeBaseline
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.dsm.HistoryResource
import com.igprod.solaris.core.dsm.LinkState
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.DriveActivity
import com.igprod.solaris.core.model.LiveSample
import java.util.Locale
import kotlin.math.roundToInt

/*
 * Geometry of the reference (sheet 2, first phone), from the bottom of the top bar: 34 dp chips
 * 21.5 dp down, three 106.5 dp chart cards 26.5 dp under them and 11 dp apart, two 77.5 dp stat
 * tiles 11.5 dp lower and 12 dp apart, then the 127 dp Network card 21.5 dp further down. Inside a
 * chart card the title and the figure sit on baselines 29.5 dp and 71.5 dp down, and the chart fills
 * the card from 30 dp down to its bottom edge.
 */
private val ChipsTop = 21.5.dp
private val ChipsHeight = 34.dp
private val CardsTop = 26.5.dp
private val CardHeight = 106.5.dp
private val CardGap = 11.dp
private val TilesTop = 11.5.dp
private val TileHeight = 77.5.dp
private val TileGap = 12.dp
private val NetworkTop = 21.5.dp
private val NetworkHeight = 127.dp

/** The tabs' large chart card: the figure over its own band, the chart under it. */
private val LargeCardHeight = 196.dp
private val LargeChartTop = 84.dp

// Line colours from start to end, measured along each chart; the fill under the line takes the same.
internal val CpuLine = listOf(
    Color(0xFFE8F1F6), Color(0xFFAEE1FA), Color(0xFF48B7FC), Color(0xFF0688FC),
    Color(0xFF0072FE), Color(0xFF0051FB), Color(0xFF005AF9), Color(0xFF005CFB),
)
internal val MemoryLine = listOf(
    Color(0xFFFBEBEE), Color(0xFFF7D4EB), Color(0xFFE5AFEF), Color(0xFFC466F9),
    Color(0xFFAF4FF6), Color(0xFF992DF4), Color(0xFF952BF9), Color(0xFF8B2CF6),
)
private val DiskLine = listOf(
    Color(0xFFFDE3C4), Color(0xFFFBB464), Color(0xFFFB831F), Color(0xFFFD6203),
    Color(0xFFFD6404), Color(0xFFFB4F00), Color(0xFFFB4209), Color(0xFFFB3B21),
)

private const val Placeholder = "–"

@Composable
fun MonitorRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MonitorViewModel = viewModel(factory = MonitorViewModel.factory(NasRepository.get(LocalContext.current))),
    historyViewModel: HistoryViewModel = viewModel(factory = HistoryViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    MonitorScreen(state, contentPadding, onBack, modifier, history = { resource -> HistoryCard(resource, historyViewModel) })
}

/** One value of every reading, oldest first, with the readings' times. */
private class Line(val times: List<Long>, val values: List<Float>)

@Composable
private fun rememberLine(state: MonitorUiState, value: (LiveSample) -> Number): Line = remember(state.readings) {
    Line(state.readings.map { it.at }, state.readings.map { value(it.sample).toFloat() })
}

@Composable
internal fun MonitorScreen(
    state: MonitorUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    history: @Composable (HistoryResource) -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // The charts are live, as the readings come in (no choice of 1, 2 or 5 minutes, just live).
    SolarisPage(
        stringResource(R.string.monitor_title),
        onBack,
        modifier,
        contentPadding,
        trailing = {
            LiveBadge(
                live = state.link == LinkState.Live,
                label = stringResource(
                    when (state.link) {
                        LinkState.Live -> R.string.monitor_live
                        LinkState.Connecting -> R.string.monitor_connecting
                        LinkState.Offline -> R.string.monitor_offline
                        LinkState.SignInNeeded -> R.string.monitor_sign_in_needed
                    },
                ),
            )
        },
    ) {
        Spacer(Modifier.height(ChipsTop))
        SolarisChipTabs(
            tabs = listOf(
                stringResource(R.string.monitor_tab_overview),
                stringResource(R.string.monitor_tab_cpu),
                stringResource(R.string.monitor_tab_ram),
                stringResource(R.string.monitor_tab_network),
            ),
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.padding(start = 10.5.dp, end = 10.dp),
            height = ChipsHeight,
            textStyle = SolarisType.ChipSmall,
        )
        Spacer(Modifier.height(CardsTop))
        when (tab) {
            0 -> OverviewTab(state)
            1 -> CpuTab(state, history)
            2 -> MemoryTab(state, history)
            else -> NetworkTab(state, history)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun OverviewTab(state: MonitorUiState) {
    val latest = state.latest
    MetricCard(stringResource(R.string.monitor_cpu), rememberLine(state) { it.cpuPercent }, state.delayMillis, CpuLine)
    Spacer(Modifier.height(CardGap))
    MetricCard(stringResource(R.string.monitor_memory), rememberLine(state) { it.ramPercent }, state.delayMillis, MemoryLine)
    Spacer(Modifier.height(CardGap))
    MetricCard(stringResource(R.string.monitor_disk), rememberLine(state) { it.diskPercent }, state.delayMillis, DiskLine)
    Spacer(Modifier.height(TilesTop))
    Row(Modifier.padding(horizontal = ScreenMargin), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
        val nas = state.status
        StatTile(
            value = nas?.let { stringResource(R.string.monitor_temperature_value, it.temperatureCelsius) } ?: Placeholder,
            label = stringResource(R.string.monitor_temperature),
            modifier = Modifier.weight(1f),
        ) {
            Image(
                rememberVectorPainter(SolarisIcons.Thermometer),
                contentDescription = null,
                modifier = Modifier.centreAt(33.7.dp, 37.3.dp).size(24.5.dp, 39.5.dp),
            )
        }
        StatTile(
            value = nas?.let { uptimeText(it.uptimeSeconds + sinceRead(state.statusReadAt)) } ?: Placeholder,
            label = stringResource(R.string.monitor_uptime),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                SolarisIcons.Stopwatch,
                contentDescription = null,
                tint = SolarisColors.Timer,
                modifier = Modifier.centreAt(34.2.dp, 35.7.dp).size(34.5.dp, 37.5.dp),
            )
        }
    }
    Spacer(Modifier.height(NetworkTop))
    NetworkCard(rememberLine(state) { it.receivedPerSecond }, rememberLine(state) { it.sentPerSecond }, state.delayMillis)
    if (latest != null && (latest.drives.isNotEmpty() || latest.volumes.isNotEmpty())) {
        Spacer(Modifier.height(CardGap))
        DetailCard(stringResource(R.string.monitor_drives)) {
            latest.drives.forEach { DriveRow(it) }
            latest.volumes.forEach { DriveRow(it.copy(name = volumeName(it.name))) }
        }
    }
}

@Composable
private fun CpuTab(state: MonitorUiState, history: @Composable (HistoryResource) -> Unit) {
    val cpu = state.latest?.cpu
    LargeChartCard(
        title = stringResource(R.string.monitor_cpu),
        figure = Figure.Percent,
        lines = listOf(rememberLine(state) { it.cpuPercent }),
        colors = listOf(CpuLine),
        delayMillis = state.delayMillis,
        top = 100f,
    )
    Spacer(Modifier.height(CardGap))
    DetailCard(stringResource(R.string.monitor_details)) {
        DetailRow(stringResource(R.string.monitor_cpu_user), cpu?.let { stringResource(R.string.monitor_percent, it.userPercent) })
        DetailRow(stringResource(R.string.monitor_cpu_system), cpu?.let { stringResource(R.string.monitor_percent, it.systemPercent) })
        DetailRow(stringResource(R.string.monitor_cpu_other), cpu?.let { stringResource(R.string.monitor_percent, it.otherPercent) })
        DetailRow(
            stringResource(R.string.monitor_load_average),
            cpu?.let { stringResource(R.string.monitor_load_values, load(it.loadAverage1), load(it.loadAverage5), load(it.loadAverage15)) },
            note = stringResource(R.string.monitor_load_note),
        )
    }
    Spacer(Modifier.height(CardGap))
    history(HistoryResource.Cpu)
}

@Composable
private fun MemoryTab(state: MonitorUiState, history: @Composable (HistoryResource) -> Unit) {
    val memory = state.latest?.memory
    LargeChartCard(
        title = stringResource(R.string.monitor_memory),
        figure = Figure.Percent,
        lines = listOf(rememberLine(state) { it.ramPercent }),
        colors = listOf(MemoryLine),
        delayMillis = state.delayMillis,
        top = 100f,
    )
    Spacer(Modifier.height(CardGap))
    DetailCard(stringResource(R.string.monitor_details)) {
        DetailRow(stringResource(R.string.monitor_memory_used), memory?.let { sizeText(it.usedBytes) }, note = stringResource(R.string.monitor_memory_used_note))
        DetailRow(stringResource(R.string.monitor_memory_cached), memory?.let { sizeText(it.cachedBytes + it.bufferBytes) }, note = stringResource(R.string.monitor_memory_cached_note))
        DetailRow(stringResource(R.string.monitor_memory_free), memory?.let { sizeText(it.availableBytes) })
        DetailRow(stringResource(R.string.monitor_memory_total), memory?.let { sizeText(it.totalBytes) })
        if (memory != null && memory.installedBytes > 0) DetailRow(stringResource(R.string.monitor_memory_installed), sizeText(memory.installedBytes))
        if (memory != null && memory.swapTotalBytes > 0) {
            DetailRow(stringResource(R.string.monitor_swap), stringResource(R.string.monitor_swap_value, memory.swapPercent, sizeText(memory.swapTotalBytes)))
        }
    }
    Spacer(Modifier.height(CardGap))
    history(HistoryResource.Memory)
}

@Composable
private fun NetworkTab(state: MonitorUiState, history: @Composable (HistoryResource) -> Unit) {
    val latest = state.latest
    LargeChartCard(
        title = stringResource(R.string.monitor_network),
        figure = Figure.Traffic,
        lines = listOf(rememberLine(state) { it.receivedPerSecond }, rememberLine(state) { it.sentPerSecond }),
        colors = listOf(listOf(SolarisColors.Download), listOf(SolarisColors.Upload)),
        delayMillis = state.delayMillis,
        top = null,
    )
    if (latest != null && latest.interfaces.isNotEmpty()) {
        Spacer(Modifier.height(CardGap))
        DetailCard(stringResource(R.string.monitor_interfaces)) {
            latest.interfaces.forEach {
                DetailRow(interfaceName(it.name), stringResource(R.string.monitor_traffic_value, rateText(it.receivedPerSecond), rateText(it.sentPerSecond)))
            }
        }
    }
    Spacer(Modifier.height(CardGap))
    history(HistoryResource.Network)
}

/** A small chart card of the overview: title, the percentage at the line's head, the last two minutes. */
@Composable
private fun MetricCard(title: String, line: Line, delayMillis: Long, colors: List<Color>) {
    val value = rememberLiveValue(line.times, line.values, delayMillis)
    GlassCard(Modifier.height(CardHeight).semantics(mergeDescendants = true) {}, fill = GlassDefaults.PaleFill) {
        LiveChart(
            series = listOf(line.values),
            times = line.times,
            lines = listOf(colors),
            windowMillis = MonitorViewModel.WINDOW_MS,
            modifier = Modifier.padding(top = 30.dp).fillMaxSize(),
            delayMillis = delayMillis,
            top = 100f,
            strokeWidth = 2.6.dp,
        )
        Text(
            title,
            style = SolarisType.MetricTitle,
            color = SolarisColors.Ink,
            maxLines = 1,
            modifier = Modifier.placeBaseline(x = 20.5.dp, baseline = 29.5.dp),
        )
        PercentFigure(value, SolarisType.MetricValue, Modifier.placeBaseline(x = 20.5.dp, baseline = 71.5.dp))
    }
}

/** What the large chart card writes over its lines. */
private enum class Figure {
    /** One line in percent. */
    Percent,

    /** Download and upload lines, in bytes per second. */
    Traffic,
}

/** The large chart of a tab: title, the figure at the lines' head, then the lines under them. */
@Composable
private fun LargeChartCard(
    title: String,
    figure: Figure,
    lines: List<Line>,
    colors: List<List<Color>>,
    delayMillis: Long,
    top: Float?,
) {
    val values = lines.map { rememberLiveValue(it.times, it.values, delayMillis) }
    GlassCard(Modifier.height(LargeCardHeight).semantics(mergeDescendants = true) {}, fill = GlassDefaults.PaleFill) {
        LiveChart(
            series = lines.map { it.values },
            times = lines.firstOrNull()?.times.orEmpty(),
            lines = colors,
            windowMillis = MonitorViewModel.WINDOW_MS,
            modifier = Modifier.padding(top = LargeChartTop, bottom = 8.dp).fillMaxSize(),
            delayMillis = delayMillis,
            top = top,
            strokeWidth = 2.6.dp,
        )
        Text(
            title,
            style = SolarisType.MetricTitle,
            color = SolarisColors.Ink,
            maxLines = 1,
            modifier = Modifier.placeBaseline(x = 20.5.dp, baseline = 29.5.dp),
        )
        val place = Modifier.placeBaseline(x = 20.5.dp, baseline = 68.dp)
        when (figure) {
            Figure.Percent -> PercentFigure(values[0], SolarisType.MetricValue, place)
            Figure.Traffic -> TrafficFigure(values[0], values[1], SolarisType.ReadingValue, place)
        }
    }
}

/** A percentage that follows a live line: composed again only when its whole number changes. */
@Composable
private fun PercentFigure(value: State<Float?>, style: TextStyle, modifier: Modifier) {
    val number by remember(value) { derivedStateOf { value.value?.roundToInt() } }
    Text(
        number?.let { stringResource(R.string.monitor_percent, it) } ?: Placeholder,
        style = style.merge(TabularFigures),
        color = SolarisColors.Ink,
        maxLines = 1,
        modifier = modifier,
    )
}

/** Download and upload that follow their lines: "↓ 243 KB/s ↑ 193 KB/s". */
@Composable
private fun TrafficFigure(received: State<Float?>, sent: State<Float?>, style: TextStyle, modifier: Modifier) {
    val parts by remember(received, sent) {
        derivedStateOf {
            val r = received.value ?: return@derivedStateOf null
            val s = sent.value ?: return@derivedStateOf null
            rateParts(r.toLong()) to rateParts(s.toLong())
        }
    }
    Text(
        parts?.let { (r, s) -> stringResource(R.string.monitor_traffic_value, rateText(r), rateText(s)) } ?: Placeholder,
        style = style.merge(TabularFigures),
        color = SolarisColors.Ink,
        maxLines = 1,
        modifier = modifier,
    )
}

/** Temperature and uptime: icon on the left, figure over its label. */
@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    GlassSurface(modifier.height(TileHeight).semantics(mergeDescendants = true) {}, fill = GlassDefaults.PaleFill) {
        icon()
        RollingText(value, style = SolarisType.ReadingValue, color = SolarisColors.Ink, modifier = Modifier.placeBaseline(x = 63.5.dp, baseline = 35.75.dp))
        Text(label, style = SolarisType.ReadingLabel, color = SolarisColors.Ink, maxLines = 1, modifier = Modifier.placeBaseline(x = 63.5.dp, baseline = 57.5.dp))
    }
}

/*
 * Network card: title baseline 31.5 dp down; a lighter inner panel 6 dp in from the sides, 48 dp
 * down and 75.5 dp tall holds the download half and, past a divider 4.5 dp right of its middle,
 * the upload half.
 */
@Composable
private fun NetworkCard(received: Line, sent: Line, delayMillis: Long) {
    val download = rememberLiveValue(received.times, received.values, delayMillis)
    val upload = rememberLiveValue(sent.times, sent.values, delayMillis)
    GlassCard(Modifier.height(NetworkHeight), fill = GlassDefaults.PaleFill) {
        Text(
            stringResource(R.string.monitor_network),
            style = SolarisType.RowTitle,
            color = SolarisColors.Ink,
            modifier = Modifier.placeBaseline(x = 20.5.dp, baseline = 31.5.dp),
        )
        GlassSurface(
            Modifier
                .padding(start = 6.dp, end = 6.dp, top = 48.dp)
                .fillMaxWidth()
                .height(75.5.dp),
            shape = RoundedCornerShape(15.dp),
            fill = GlassDefaults.InnerFill,
            shadowRadius = 8.dp,
            shadowOffset = 3.dp,
            shadowAlpha = 0.16f,
        ) {
            Row(Modifier.fillMaxSize()) {
                RateCell(
                    SolarisIcons.ArrowDown,
                    SolarisColors.Download,
                    download,
                    stringResource(R.string.monitor_download),
                    arrowX = 30.7.dp,
                    arrowY = 35.5.dp,
                    valueX = 54.5.dp,
                    labelX = 56.dp,
                    modifier = Modifier.weight(1f),
                )
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    Box(
                        Modifier
                            .offset(x = 3.75.dp, y = 16.5.dp)
                            .size(1.5.dp, 45.dp)
                            .background(themed(Color(0xFFE9D6D2), Color(0xFF313539))),
                    )
                    RateCell(
                        SolarisIcons.ArrowUp,
                        SolarisColors.Upload,
                        upload,
                        stringResource(R.string.monitor_upload),
                        arrowX = 40.3.dp,
                        arrowY = 37.dp,
                        valueX = 68.dp,
                        labelX = 68.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun RateCell(
    arrow: ImageVector,
    tint: Color,
    value: State<Float?>,
    label: String,
    arrowX: Dp,
    arrowY: Dp,
    valueX: Dp,
    labelX: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxHeight().semantics(mergeDescendants = true) {}) {
        Icon(arrow, contentDescription = null, tint = tint, modifier = Modifier.centreAt(arrowX, arrowY).size(26.5.dp, 31.dp))
        val parts by remember(value) { derivedStateOf { value.value?.let { rateParts(it.toLong()) } } }
        Text(
            parts?.let { rateText(it) } ?: Placeholder,
            style = SolarisType.ReadingValue.merge(TabularFigures),
            color = SolarisColors.Ink,
            maxLines = 1,
            modifier = Modifier.placeBaseline(x = valueX, baseline = 34.dp),
        )
        Text(label, style = SolarisType.RateLabel, color = SolarisColors.Ink, maxLines = 1, modifier = Modifier.placeBaseline(x = labelX, baseline = 56.5.dp))
    }
}

/** A card of label and value rows under a heading. */
@Composable
private fun DetailCard(title: String, rows: @Composable () -> Unit) {
    GlassCard(fill = GlassDefaults.PaleFill) {
        Column(Modifier.fillMaxWidth().padding(start = 20.5.dp, end = 20.dp, top = 18.dp, bottom = 18.dp)) {
            Text(title, style = SolarisType.CardHeading, color = SolarisColors.Ink, maxLines = 1)
            rows()
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String?, note: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = SolarisType.RowBodySmall, color = SolarisColors.InkSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note != null) {
                Text(note, style = SolarisType.CardLine, color = SolarisColors.InkFaint, modifier = Modifier.padding(top = 3.dp))
            }
        }
        Text(value ?: Placeholder, style = SolarisType.RowTitleSmall.merge(TabularFigures), color = SolarisColors.Ink, maxLines = 1)
    }
}

/** A drive or a volume: how busy it is, and what it reads and writes. */
@Composable
private fun DriveRow(drive: DriveActivity) {
    DetailRow(
        drive.name,
        stringResource(R.string.monitor_percent, drive.percent),
        note = stringResource(R.string.monitor_drive_rates, rateText(drive.readPerSecond), rateText(drive.writePerSecond)),
    )
}

/** Load average with two decimals, as DSM writes it. */
private fun load(value: Float): String = String.format(Locale.getDefault(), "%.2f", value)

/** Seconds since [readAt] ([SystemClock.elapsedRealtime]); 0 when unknown. */
private fun sinceRead(readAt: Long): Long = if (readAt > 0) (SystemClock.elapsedRealtime() - readAt).coerceAtLeast(0) / 1_000 else 0

@Composable
private fun uptimeText(seconds: Long): String {
    val days = (seconds / 86_400).toInt()
    val hours = (seconds / 3_600).toInt()
    val minutes = (seconds / 60).toInt()
    return when {
        days >= 1 -> pluralStringResource(R.plurals.monitor_uptime_days, days, days)
        hours >= 1 -> pluralStringResource(R.plurals.monitor_uptime_hours, hours, hours)
        else -> pluralStringResource(R.plurals.monitor_uptime_minutes, minutes, minutes)
    }
}

/** DSM's names for network ports: eth0 is LAN 1, bond0 Bond 1 (also behind Open vSwitch, ovs_eth0). */
@Composable
private fun interfaceName(device: String): String {
    val name = device.removePrefix("ovs_")
    val number = name.takeLastWhile(Char::isDigit).toIntOrNull()
    return when {
        number != null && name.startsWith("eth") -> stringResource(R.string.monitor_lan, number + 1)
        number != null && name.startsWith("bond") -> stringResource(R.string.monitor_bond, number + 1)
        else -> device
    }
}

/** "volume1" as DSM shows it: Volume 1. */
@Composable
private fun volumeName(name: String): String {
    val number = name.removePrefix("volume").toIntOrNull()
    return if (name.startsWith("volume") && number != null) stringResource(R.string.monitor_volume, number) else name
}
