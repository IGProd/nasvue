package com.igprod.solaris.feature.monitor

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.AreaChart
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.RingColors
import com.igprod.solaris.core.designsystem.component.RowChevron
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.UsageRing
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.layout.centreAt
import com.igprod.solaris.core.designsystem.layout.placeBaseline
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import com.igprod.solaris.core.designsystem.R as DesignR

/** Look of a recent activity: its art, sized (art plus clear margin, dp) to match the reference. */
enum class EventKind(@DrawableRes val art: Int, val width: Float, val height: Float) {
    Upload(DesignR.drawable.sol_ic_files, 37.9f, 36.7f),
    Sync(DesignR.drawable.sol_ic_sync, 35.4f, 34f),
    Share(DesignR.drawable.sol_ic_share, 34.1f, 36.6f),
    Login(DesignR.drawable.sol_ic_user, 36f, 40.6f),

    /** Something the owner did through the app (see ActionJournal). */
    Action(DesignR.drawable.sol_ic_tasks, 35.5f, 36.8f),
}

/** [at] is null when Log Center's time could not be read; [failed] when DSM refused the owner's action. */
data class ActivityEvent(val kind: EventKind, val title: String, val detail: String, val at: LocalDateTime?, val failed: Boolean = false)

/** Live load, transfer rates with their recent history (heights 0 to 1, oldest first) and the latest events. */
data class ActivityUiState(
    val cpuPercent: Int,
    val ramPercent: Int,
    val diskPercent: Int,
    val downloadMbs: Double,
    val uploadMbs: Double,
    val downloadHistory: List<Float>,
    val uploadHistory: List<Float>,
    /** Newest first; null until Log Center answered. */
    val events: List<ActivityEvent>?,
)

/*
 * Geometry of the reference (sheet 2, fourth phone), from the bottom of the top bar: three cards
 * 9.5 dp apart, the first 10 dp down.
 * Resource Overview, 193.5 dp: art centred at 42.45, 38.3; heading and line on baselines 29.5 and
 * 50 from 82 dp in; three 107 dp gauge tiles 75.5 dp down, 8.5 dp in from the start, 7 dp from the
 * end and 8.5 dp apart, each with an 89 dp ring (9 dp band) whose centre is 54.7 dp down the tile,
 * arc from 12 o'clock after a lighter lead-in from 9 o'clock; label and figure baselines 37 and 63 dp
 * into the ring.
 * Transfer Activity, 191 dp: heading baseline 30 dp; two 61.5 dp rate panels 42.5 dp down, 9 dp in
 * and 5.5 dp apart; the two curves fill the card from 104 dp down.
 * Recent Activities: heading baseline 28.5 dp, 53.5 dp rows from 42 dp down, 9.5 dp in.
 * Redesigned (the reference's separate row frames, 1.5 dp apart,
 * looked stacked): one inner panel per day under its label, rows split by hairlines.
 */
private val CardsTop = 10.dp
private val CardGap = 9.5.dp
private val OverviewHeight = 193.5.dp
private val TransferHeight = 191.dp
private val RingSize = 89.dp
private val RingTop = 10.2.dp
private val EventHeight = 53.5.dp

// Gauge rings, sampled along the reference rings: arc edges from 12 o'clock to the value and the track after
// the arc's end (see RingColors). No lead-in from 9 o'clock: like Home's CPU ring, each starts at 12 and turns
// clockwise (the lead-in read as a ring going backwards).
private val GaugeCpu = RingColors(
    inner = listOf(
        Color(0xFF1B9DF8), Color(0xFF37A9F9), Color(0xFF60B2FD), Color(0xFF67B5FC),
        Color(0xFF87C0FD), Color(0xFF84BAFC), Color(0xFF9BC5FD),
    ),
    outer = listOf(
        Color(0xFF32BCFD), Color(0xFF43C1FD), Color(0xFF5EBEFD), Color(0xFF6EB9FD),
        Color(0xFF87C1FB), Color(0xFF87BEFC), Color(0xFF99C8FC),
    ),
    track = listOf(
        0f to Color(0xFFA3CCFC), 8f to Color(0xFFB4CFFD), 48f to Color(0xFFCED7FA), 72f to Color(0xFFE0DCEC),
        96f to Color(0xFFE7DEE9), 120f to Color(0xFFD5DAF2), 136f to Color(0xFFC5D7F9), 144f to Color(0xFFC2D9FB),
        160f to Color(0xFFACD1FD), 176f to Color(0xFFA7D4FE), 181f to Color(0xFF9DD2FE),
    ),
    glow = Color(0xFF22AEF8),
)
private val GaugeRam = RingColors(
    inner = listOf(
        Color(0xFFF9960E), Color(0xFFF7910B), Color(0xFFF89804), Color(0xFFFEA708), Color(0xFFFBAE08),
        Color(0xFFFEB407), Color(0xFFFCBA05), Color(0xFFFEC919), Color(0xFFFFD421), Color(0xFFFEC70A),
        Color(0xFFFDCB16), Color(0xFFFECB2B), Color(0xFFFECB2B),
    ),
    outer = listOf(
        Color(0xFFFED745), Color(0xFFFEBF0F), Color(0xFFFCB808), Color(0xFFFDB507), Color(0xFFFEAC02),
        Color(0xFFFDAE17), Color(0xFFFEAD0C), Color(0xFFFDA709), Color(0xFFFEA603), Color(0xFFFBA203),
        Color(0xFFFEA406), Color(0xFFFDA20D), Color(0xFFFDA20D),
    ),
    track = listOf(
        0f to Color(0xFFFECA85), 8f to Color(0xFFFED095), 24f to Color(0xFFFECB89), 48f to Color(0xFFFECF96),
        58f to Color(0xFFFECD92),
    ),
    glow = Color(0xFFFFAE1A),
)
private val GaugeDisk = RingColors(
    inner = listOf(
        Color(0xFFF73E38), Color(0xFFFA5851), Color(0xFFFA544E), Color(0xFFFD7063), Color(0xFFFC5E57),
        Color(0xFFFE7167), Color(0xFFFF7D6F), Color(0xFFFE8C79), Color(0xFFFE8F7F), Color(0xFFFD8373),
        Color(0xFFFC7265), Color(0xFFFD8376), Color(0xFFFD8E83), Color(0xFFFB8A7E), Color(0xFFFC9685),
        Color(0xFFFD9785),
    ),
    outer = listOf(
        Color(0xFFFE8479), Color(0xFFFE8074), Color(0xFFFD7E72), Color(0xFFFD786C), Color(0xFFFC5952),
        Color(0xFFFC564F), Color(0xFFFD4944), Color(0xFFFE4743), Color(0xFFFB4441), Color(0xFFFE4740),
        Color(0xFFFE4343), Color(0xFFFD4D4C), Color(0xFFFD7065), Color(0xFFFD8A7B), Color(0xFFFEA08F),
        Color(0xFFFDA291),
    ),
    track = listOf(0f to Color(0xFFFEA391), 8f to Color(0xFFFD8B64)),
    glow = Color(0xFFFC5E4E),
)

// Curve colours from start to end, measured along the reference; pale ends fade the lines in and out.
internal val DownloadLine = listOf(
    Color(0xFFE4F1DA), Color(0xFF61C93D), Color(0xFF4AC82B), Color(0xFF34B823),
    Color(0xFF36B922), Color(0xFF3DBD2C), Color(0xFF47C033), Color(0xFFC8E6B4),
)
internal val UploadLine = listOf(
    Color(0xFFFDDDB8), Color(0xFFFBAD4A), Color(0xFFFB8F2E), Color(0xFFFC8228),
    Color(0xFFFB7A22), Color(0xFFFD7E1E), Color(0xFFFB8319), Color(0xFFFD9227),
)

/**
 * @param onTransfers opens System Monitor, with the full charts.
 * @param onEvents opens Log Center.
 */
@Composable
fun ActivityRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onTransfers: () -> Unit = {},
    onEvents: () -> Unit = {},
    viewModel: ActivityViewModel = viewModel(factory = ActivityViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ActivityScreen(state, contentPadding, onBack, onTransfers, onEvents, modifier)
}

@Composable
internal fun ActivityScreen(
    state: ActivityUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onTransfers: () -> Unit,
    onEvents: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rate = remember { NumberFormat.getNumberInstance().apply { minimumFractionDigits = 1; maximumFractionDigits = 1 } }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val time = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm"), locale)
    }
    val day = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale) }
    val today = LocalDate.now()
    SolarisPage(stringResource(R.string.activity_title), onBack, modifier, contentPadding) {
        Spacer(Modifier.height(CardsTop))
        GlassCard(Modifier.height(OverviewHeight), fill = GlassDefaults.PaleFill) {
            ArtIcon(DesignR.drawable.sol_ic_coins, 55.8.dp, Modifier.centreAt(42.45.dp, 38.3.dp), height = 58.4.dp)
            Text(
                stringResource(R.string.activity_overview),
                style = SolarisType.CardHeading,
                color = SolarisColors.Ink,
                maxLines = 1,
                modifier = Modifier.padding(end = 10.dp).placeBaseline(x = 82.dp, baseline = 29.5.dp),
            )
            Text(
                stringResource(R.string.activity_overview_body),
                style = SolarisType.CardLine,
                color = SolarisColors.InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 10.dp).placeBaseline(x = 83.5.dp, baseline = 50.dp),
            )
            Row(
                Modifier
                    .padding(start = 8.5.dp, end = 7.dp, top = 75.5.dp)
                    .fillMaxWidth()
                    .height(107.dp),
                horizontalArrangement = Arrangement.spacedBy(8.5.dp),
            ) {
                GaugeTile(state.cpuPercent, stringResource(R.string.activity_cpu), GaugeCpu, Modifier.weight(1f))
                GaugeTile(state.ramPercent, stringResource(R.string.activity_ram), GaugeRam, Modifier.weight(1f))
                GaugeTile(state.diskPercent, stringResource(R.string.activity_disk), GaugeDisk, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(CardGap))
        GlassCard(Modifier.height(TransferHeight), fill = GlassDefaults.PaleFill) {
            AreaChart(state.downloadHistory, DownloadLine, Modifier.padding(top = 104.dp).fillMaxSize(), fillAlpha = 0.32f, fadeDepth = 48.dp)
            AreaChart(state.uploadHistory, UploadLine, Modifier.padding(top = 104.dp).fillMaxSize(), fillAlpha = 0.3f)
            CardHeader(stringResource(R.string.activity_transfers), baseline = 30.dp, x = 17.2.dp, chevronY = 24.25.dp, onClick = onTransfers)
            Row(
                Modifier
                    .padding(start = 9.dp, end = 9.dp, top = 42.5.dp)
                    .fillMaxWidth()
                    .height(61.5.dp),
                horizontalArrangement = Arrangement.spacedBy(5.5.dp),
            ) {
                RatePanel(
                    SolarisIcons.ArrowDown,
                    SolarisColors.Download,
                    stringResource(R.string.monitor_rate, rate.format(state.downloadMbs)),
                    stringResource(R.string.activity_downloading),
                    Modifier.weight(1f),
                )
                RatePanel(
                    SolarisIcons.ArrowUp,
                    SolarisColors.Upload,
                    stringResource(R.string.monitor_rate, rate.format(state.uploadMbs)),
                    stringResource(R.string.activity_uploading),
                    Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(CardGap))
        GlassCard(fill = GlassDefaults.PaleFill) {
            CardHeader(stringResource(R.string.activity_recent), baseline = 28.5.dp, x = 16.1.dp, chevronY = 23.75.dp, onClick = onEvents)
            Column(
                Modifier
                    .padding(start = 9.5.dp, end = 9.5.dp, top = 42.dp, bottom = 9.5.dp)
                    .animateContentSize(),
            ) {
                val events = state.events
                if (events.isNullOrEmpty()) {
                    Text(
                        stringResource(if (events == null) R.string.activity_events_loading else R.string.activity_events_none),
                        style = SolarisType.CardLine,
                        color = SolarisColors.InkMuted,
                        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 2.dp, bottom = 8.dp),
                    )
                }
                // Newest first, so the days come in order; lines without a time come last, unlabelled.
                events.orEmpty().groupBy { it.at?.toLocalDate() }.entries.forEachIndexed { index, (date, list) ->
                    if (date != null) {
                        EventDay(
                            when (date) {
                                today -> stringResource(R.string.notifications_today)
                                today.minusDays(1) -> stringResource(R.string.notifications_yesterday)
                                else -> date.format(day)
                            },
                            first = index == 0,
                        )
                    }
                    GlassSurface(
                        Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        fill = GlassDefaults.InnerFill,
                        shadowRadius = 6.dp,
                        shadowOffset = 2.dp,
                        shadowAlpha = 0.14f,
                    ) {
                        Column {
                            list.forEachIndexed { row, event ->
                                if (row > 0) RowDivider(Modifier.padding(start = 45.dp))
                                key(event) { EventRow(event, event.at?.format(time).orEmpty(), onEvents) }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Heading of a card that opens a fuller view, with its chevron 21.6 dp from the end. */
@Composable
private fun CardHeader(title: String, baseline: Dp, x: Dp, chevronY: Dp, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Text(title, style = SolarisType.CardHeading, color = SolarisColors.Ink, maxLines = 1, modifier = Modifier.padding(end = 40.dp).placeBaseline(x = x, baseline = baseline))
        RowChevron(
            Modifier
                .align(Alignment.TopEnd)
                .padding(end = 21.6.dp - 3.75.dp, top = chevronY - 6.75.dp)
                .size(7.5.dp, 13.5.dp),
        )
    }
}

@Composable
private fun GaugeTile(percent: Int, label: String, colors: RingColors, modifier: Modifier = Modifier) {
    GlassSurface(
        modifier.fillMaxHeight(),
        shape = RoundedCornerShape(18.dp),
        fill = GlassDefaults.InnerFill,
        shadowRadius = 8.dp,
        shadowOffset = 3.dp,
        shadowAlpha = 0.16f,
    ) {
        UsageRing(
            progress = percent / 100f,
            colors = colors,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = RingTop).size(RingSize),
            startAngle = -90f,
            strokeWidth = 9.dp,
            // The sampled track already holds the light next to the arc.
            glowRadius = 0.dp,
        ) {
            Text(label, style = SolarisType.GaugeLabel, color = SolarisColors.Ink, maxLines = 1, modifier = Modifier.align(Alignment.TopCenter).placeBaseline(baseline = 37.dp))
            Text(
                stringResource(R.string.monitor_percent, percent),
                style = SolarisType.GaugeValue,
                color = SolarisColors.Ink,
                maxLines = 1,
                modifier = Modifier.align(Alignment.TopCenter).placeBaseline(baseline = 63.dp),
            )
        }
    }
}

@Composable
private fun RatePanel(arrow: ImageVector, tint: Color, value: String, label: String, modifier: Modifier = Modifier) {
    GlassSurface(
        modifier.fillMaxHeight(),
        shape = RoundedCornerShape(15.dp),
        fill = GlassDefaults.InnerFill,
        shadowRadius = 6.dp,
        shadowOffset = 2.dp,
        shadowAlpha = 0.14f,
    ) {
        Icon(arrow, contentDescription = null, tint = tint, modifier = Modifier.centreAt(29.4.dp, 28.25.dp).size(25.dp, 28.5.dp))
        Text(value, style = SolarisType.ReadingValue, color = SolarisColors.Ink, maxLines = 1, modifier = Modifier.padding(end = 6.dp).placeBaseline(x = 54.5.dp, baseline = 27.5.dp))
        Text(label, style = SolarisType.ReadingLabel, color = SolarisColors.InkSecondary, maxLines = 1, modifier = Modifier.padding(end = 6.dp).placeBaseline(x = 54.5.dp, baseline = 48.5.dp))
    }
}

/** The day above a group of recent events. */
@Composable
private fun EventDay(label: String, first: Boolean) {
    Text(
        label,
        style = SolarisType.NoticeTime,
        color = SolarisColors.InkSecondary,
        maxLines = 1,
        modifier = Modifier.padding(start = 8.dp, top = if (first) 0.dp else 12.dp, bottom = 6.dp),
    )
}

/** One recent event: art, what happened, where (or that DSM refused it), and the time on the title line. */
@Composable
private fun EventRow(event: ActivityEvent, time: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(EventHeight)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        ArtIcon(event.kind.art, event.kind.width.dp, Modifier.centreAt(30.5.dp, EventHeight / 2), height = event.kind.height.dp)
        Text(
            event.title,
            style = SolarisType.EventTitle,
            color = SolarisColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 56.dp).placeBaseline(x = 61.dp, baseline = 21.3.dp),
        )
        val failed = stringResource(R.string.activity_event_failed)
        Text(
            if (event.failed) listOf(failed, event.detail).filter { it.isNotEmpty() }.joinToString(" • ") else event.detail,
            style = SolarisType.CardLine,
            color = if (event.failed) SolarisColors.BadgeRed else SolarisColors.InkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 14.dp).placeBaseline(x = 60.5.dp, baseline = 39.dp),
        )
        Text(
            time,
            style = SolarisType.NoticeTime,
            color = SolarisColors.InkSecondary,
            maxLines = 1,
            modifier = Modifier.align(Alignment.TopEnd).padding(end = 10.dp).placeBaseline(baseline = 21.3.dp),
        )
    }
}
