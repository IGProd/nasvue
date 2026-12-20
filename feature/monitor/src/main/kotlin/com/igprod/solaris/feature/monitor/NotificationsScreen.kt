package com.igprod.solaris.feature.monitor

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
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
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.ScreenMargin
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.layout.placeBaseline
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.LogLevel
import com.igprod.solaris.core.model.NasNotification
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.igprod.solaris.core.designsystem.R as DesignR

/** Look of a notification: its art, sized (art plus clear margin, dp) to match the reference. */
enum class NoticeKind(@DrawableRes val art: Int, val width: Float, val height: Float) {
    Success(DesignR.drawable.sol_ic_check_green, 39.7f, 41f),
    Info(DesignR.drawable.sol_ic_info, 44.2f, 45.4f),
    Warning(DesignR.drawable.sol_ic_warning, 44.2f, 45.4f),
    Storage(DesignR.drawable.sol_ic_coins, 42.8f, 45f),
    Login(DesignR.drawable.sol_ic_user, 45.2f, 51f),
}

/** The filter chips after "All", in their order. */
enum class NoticeTopic { Alert, System, Update }

data class Notice(val kind: NoticeKind, val topic: NoticeTopic, val title: String, val body: String, val at: LocalDateTime)

/** A DSM notification as the screen shows it: warnings and errors are alerts, DSM and package updates updates. */
internal fun NasNotification.notice(zone: ZoneId): Notice {
    val words = "$app $title".lowercase()
    val topic = when {
        level != LogLevel.Info -> NoticeTopic.Alert
        UpdateWords.any { it in words } -> NoticeTopic.Update
        else -> NoticeTopic.System
    }
    val kind = when {
        level != LogLevel.Info -> NoticeKind.Warning
        StorageWords.any { it in words } -> NoticeKind.Storage
        LoginWords.any { it in words } -> NoticeKind.Login
        DoneWords.any { it in words } -> NoticeKind.Success
        else -> NoticeKind.Info
    }
    return Notice(kind, topic, title, body, LocalDateTime.ofInstant(Instant.ofEpochSecond(time), zone))
}

private val UpdateWords = listOf("upgrade", "update", "pkgcenter", "package")
private val StorageWords = listOf("storage", "volume", "drive", "disk", "pool")
private val LoginWords = listOf("login", "sign in", "signed in", "account", "user")
private val DoneWords = listOf("complete", "success", "finished", "done")

/*
 * Geometry of the reference (sheet 2, third phone), from the bottom of the top bar: equal 36 dp
 * chips 20.5 dp down; each day opens with a 53.5 dp header (label baseline 39 dp down) over its
 * cards, 2 dp apart. Card: icon centred 33 dp in and 1 dp under the middle, text from 68.5 dp, title
 * and time (11 dp from the end) on a baseline 26.5 dp down, body baselines from 46 dp down every
 * 18.3 dp kept 50 dp clear of the end, the card ending 12.6 dp under the last line but at least
 * 65 dp tall.
 */
private val ChipsTop = 20.5.dp
private val HeaderHeight = 53.5.dp
private val CardGap = 2.dp

@Composable
fun NotificationsRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: NotificationsViewModel = viewModel(factory = NotificationsViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    NotificationsScreen(state, contentPadding, onBack, viewModel, modifier)
}

@Composable
internal fun NotificationsScreen(
    state: NotificationsUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: NotificationsViewModel,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var asking by remember { mutableStateOf(false) }
    val today = LocalDate.now()
    val notices = remember(state.notifications) { state.notifications.orEmpty().map { it.notice(ZoneId.systemDefault()) } }
    val days = remember(notices, tab) {
        notices
            .filter { tab == 0 || it.topic == NoticeTopic.entries[tab - 1] }
            .groupBy { it.at.toLocalDate() }
    }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val time = remember(locale) {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, if (DateFormat.is24HourFormat(context)) "Hm" else "hm"), locale)
    }
    val day = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale) }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.notifications_title),
            onBack,
            contentPadding = contentPadding,
            menu = listOf(
                MenuChoice(stringResource(R.string.notifications_refresh)) { viewModel.load() },
                MenuChoice(stringResource(R.string.notifications_clear)) { asking = true },
            ),
        ) {
            Spacer(Modifier.height(ChipsTop))
            SolarisChipTabs(
                tabs = listOf(
                    stringResource(R.string.notifications_tab_all),
                    stringResource(R.string.notifications_tab_alerts),
                    stringResource(R.string.notifications_tab_system),
                    stringResource(R.string.notifications_tab_updates),
                ),
                selected = tab,
                onSelect = { tab = it },
                modifier = Modifier.padding(horizontal = 10.5.dp),
                equalWidths = true,
                textStyle = SolarisType.ChipSmall,
            )
            // The list kept on the phone shows at once; newer ones join it as the NAS answers.
            when {
                state.notifications == null -> {
                    Spacer(Modifier.height(16.dp))
                    if (state.loading) {
                        LoadingRows(stringResource(R.string.notifications_loading))
                    } else {
                        MessageCard(
                            failureText(state.failure ?: Failure.Unknown),
                            action = stringResource(DesignR.string.action_retry),
                            onAction = viewModel::load,
                        )
                    }
                }
                days.isEmpty() -> {
                    Spacer(Modifier.height(16.dp))
                    MessageCard(stringResource(if (tab == 0) R.string.notifications_none else R.string.notifications_none_here))
                }
                else -> days.forEach { (date, list) ->
                    DayHeader(
                        when (date) {
                            today -> stringResource(R.string.notifications_today)
                            today.minusDays(1) -> stringResource(R.string.notifications_yesterday)
                            else -> date.format(day)
                        },
                    )
                    Column(Modifier.padding(horizontal = ScreenMargin), verticalArrangement = Arrangement.spacedBy(CardGap)) {
                        list.forEach { NoticeCard(it, it.at.format(time)) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        NoticeBar(
            state.cleared?.let { outcome ->
                outcome.failure?.let { stringResource(R.string.notifications_clear_failed, failureText(it)) } ?: stringResource(R.string.notifications_cleared)
            },
            viewModel::clearedShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    if (asking) {
        ConfirmDialog(
            title = stringResource(R.string.notifications_clear_title),
            body = stringResource(R.string.notifications_clear_body),
            confirm = stringResource(R.string.notifications_clear),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.clear()
                asking = false
            },
            onDismiss = { asking = false },
            danger = true,
        )
    }
}

@Composable
private fun DayHeader(label: String) {
    Box(Modifier.fillMaxWidth().height(HeaderHeight)) {
        Text(label, style = SolarisType.SectionLabel, color = SolarisColors.Ink, maxLines = 1, modifier = Modifier.placeBaseline(x = 15.5.dp, baseline = 39.dp))
    }
}

@Composable
private fun NoticeCard(notice: Notice, time: String) {
    GlassSurface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        fill = GlassDefaults.PaleFill,
        shadowRadius = 8.dp,
        shadowOffset = 3.dp,
        shadowAlpha = 0.18f,
    ) {
        Layout(
            content = {
                ArtIcon(notice.kind.art, notice.kind.width.dp, height = notice.kind.height.dp)
                Text(notice.title, style = SolarisType.NoticeTitle, color = SolarisColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(time, style = SolarisType.NoticeTime, color = SolarisColors.InkSecondary, maxLines = 1)
                Text(notice.body, style = SolarisType.NoticeBody, color = SolarisColors.InkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            },
            modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = {}),
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val textStart = 68.5.dp.roundToPx()
            val timeEnd = w - 11.dp.roundToPx()
            val icon = measurables[0].measure(loose)
            val clock = measurables[2].measure(loose)
            val title = measurables[1].measure(loose.copy(maxWidth = (timeEnd - clock.width - 8.dp.roundToPx() - textStart).coerceAtLeast(0)))
            val body = measurables[3].measure(loose.copy(maxWidth = (w - textStart - 50.dp.roundToPx()).coerceAtLeast(0)))
            val titleBase = 26.5.dp.roundToPx()
            val bodyBase = 46.dp.roundToPx()
            val lastBase = bodyBase + body[LastBaseline] - body[FirstBaseline]
            val h = maxOf(65.dp.roundToPx(), lastBase + 12.6.dp.roundToPx())
            layout(w, h) {
                icon.placeRelative(33.dp.roundToPx() - icon.width / 2, h / 2 + 1.dp.roundToPx() - icon.height / 2)
                title.placeRelative(textStart, titleBase - title[FirstBaseline])
                clock.placeRelative(timeEnd - clock.width, titleBase - clock[FirstBaseline])
                body.placeRelative(textStart, bodyBase - body[FirstBaseline])
            }
        }
    }
}
