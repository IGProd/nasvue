package com.igprod.solaris.feature.home

import android.os.SystemClock
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.AlertBadge
import com.igprod.solaris.core.designsystem.component.CheckBadge
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.CountBadge
import com.igprod.solaris.core.designsystem.component.DialogCard
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.DotGlyph
import com.igprod.solaris.core.designsystem.component.HealthDot
import com.igprod.solaris.core.designsystem.component.LiveBadge
import com.igprod.solaris.core.designsystem.component.LiveChart
import com.igprod.solaris.core.designsystem.component.RingColors
import com.igprod.solaris.core.designsystem.component.RingDefaults
import com.igprod.solaris.core.designsystem.component.RollingText
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.TabularFigures
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.rememberLiveValue
import com.igprod.solaris.core.designsystem.component.RunningLight
import com.igprod.solaris.core.designsystem.component.UsageRing
import com.igprod.solaris.core.designsystem.component.nasPicture
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.layout.placeBaseline
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisShapes
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.PackageFeature
import com.igprod.solaris.core.dsm.has
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.NasStatus
import com.igprod.solaris.core.model.UpdateState
import com.igprod.solaris.core.designsystem.format.RateUnits
import com.igprod.solaris.core.designsystem.format.rateParts
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import com.igprod.solaris.core.designsystem.R as DesignR

/*
 * Positions come from the reference dashboard (design sheet 1, measured on a 360 dp wide screen):
 * text by its start and baseline, art by its visible box. The sections stack at the reference
 * heights, so header, hero, card and tiles land where the reference has them.
 */
private val HeaderTop = 15.5.dp
private val HeaderHeight = 48.dp
private val HeroHeight = 183.25.dp
private val CardHeight = 265.5.dp

/** Room between the NAS's feet and the card, as on the reference (360 dp wide, 24 dp status bar). */
private val PedestalClearance = 22.dp
private val QuickTitleHeight = 58.45.dp
private val TileHeight = 90.7.dp
private val RingSize = 104.dp

/** [width] is the tile's share of the row: the reference draws "More" narrower than the others. */
enum class QuickAction(@StringRes val label: Int, val width: Float, val feature: PackageFeature? = null) {
    Files(R.string.home_action_files, 75f),
    Docker(R.string.home_action_docker, 76f, PackageFeature.Docker),
    Backup(R.string.home_action_backup, 75.5f, PackageFeature.Backup),
    Storage(R.string.home_action_storage, 75.5f),
    Security(R.string.home_action_security, 75.5f),
    Packages(R.string.home_action_packages, 75.5f),
    Downloads(R.string.home_action_downloads, 75.5f, PackageFeature.Downloads),
    Logs(R.string.home_action_logs, 75.5f),
    Tasks(R.string.home_action_tasks, 75.5f),
    Terminal(R.string.home_action_terminal, 75.5f),
    Network(R.string.home_action_network, 75.5f),
    Users(R.string.home_action_users, 75.5f),
    More(R.string.home_action_more, 68f),
}

/**
 * The places the owner picked, or else three this NAS has, then More. Places of a package (Docker, Backup,
 * Downloads) show only with it installed.
 */
internal fun quickActions(packages: List<NasPackage>?, picked: List<QuickAction>? = null): List<QuickAction> {
    val usable = { action: QuickAction -> action.feature?.let { packages.has(it) } ?: true }
    val shown = picked?.filter(usable) ?: QuickShortcuts.Default.filter(usable).take(3)
    return shown + QuickAction.More
}

@Composable
fun HomeRoute(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onMenu: () -> Unit = {},
    onNotifications: () -> Unit = {},
    onOverview: () -> Unit = {},
    onQuickAction: (QuickAction) -> Unit = {},
    onSignIn: () -> Unit = {},
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val packages by NasRepository.get(context).packages.collectAsStateWithLifecycle()
    val picked by remember(context) { QuickShortcuts.picked(context) }.collectAsStateWithLifecycle()
    HomeScreen(
        uiState = uiState,
        modifier = modifier,
        contentPadding = contentPadding,
        onMenu = onMenu,
        onNotifications = onNotifications,
        onOverview = onOverview,
        onQuickAction = onQuickAction,
        onSignIn = onSignIn,
        quickActions = quickActions(packages, picked),
        quickChoices = QuickShortcuts.Choices.filter { action -> action.feature?.let { packages.has(it) } ?: true },
        onQuickPicked = { QuickShortcuts.save(context, it) },
    )
}

@Composable
internal fun HomeScreen(
    uiState: HomeUiState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
    onMenu: () -> Unit = {},
    onNotifications: () -> Unit = {},
    onOverview: () -> Unit = {},
    onQuickAction: (QuickAction) -> Unit = {},
    onSignIn: () -> Unit = {},
    quickActions: List<QuickAction> = quickActions(null),
    quickChoices: List<QuickAction> = emptyList(),
    onQuickPicked: (List<QuickAction>) -> Unit = {},
) {
    val nas = uiState.nas
    var editingQuick by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val width = maxWidth
        // The stage scales with the width, so on a wide screen (a small display size) the NAS stands lower: the hero
        // grows with it, so the card never climbs over the NAS. At the reference's 360 dp it is
        // HeroHeight.
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val heroHeight = maxOf(HeroHeight, width * (PedestalY / StageWidth) + PedestalClearance - statusBar - HeaderTop - HeaderHeight)
        Box(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            HeroBackdrop(width, uiState)
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(bottom = contentPadding.calculateBottomPadding()),
            ) {
                Spacer(Modifier.height(HeaderTop))
                HomeHeader(width, nas.unreadNotifications, onMenu, onNotifications)
                HeroInfo(uiState, heroHeight, onSignIn)
                if (uiState.demo) DemoNote()
                OverviewCard(uiState, onOverview)
                TrafficCard(uiState.live, onOverview)
                QuickActions(quickActions, onQuickAction, onEdit = { editingQuick = true }.takeIf { quickChoices.isNotEmpty() })
            }
        }
    }
    if (editingQuick) {
        QuickEditor(
            shown = quickActions.filter { it != QuickAction.More },
            choices = quickChoices,
            onSave = { picked ->
                editingQuick = false
                onQuickPicked(picked)
            },
            onDismiss = { editingQuick = false },
        )
    }
}

/** The owner picks the places of the Quick row, up to [QuickShortcuts.MAX], in the order of [choices]. */
@Composable
private fun QuickEditor(shown: List<QuickAction>, choices: List<QuickAction>, onSave: (List<QuickAction>) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf(shown.toSet()) }
    ConfirmDialog(
        title = stringResource(R.string.home_quick_edit_title),
        body = pluralStringResource(R.plurals.home_quick_edit_body, QuickShortcuts.MAX, QuickShortcuts.MAX),
        confirm = stringResource(R.string.home_quick_edit_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = { onSave(choices.filter { it in picked }) },
        onDismiss = onDismiss,
    ) {
        // The dialog scrolls a long list itself, title and buttons in view.
        DialogCard {
            Column {
                choices.forEachIndexed { index, action ->
                    if (index > 0) RowDivider()
                    ToggleRow(
                        stringResource(action.label),
                        checked = action in picked,
                        onCheckedChange = { wanted ->
                            picked = if (wanted && picked.size < QuickShortcuts.MAX) picked + action else picked - action
                        },
                    )
                }
            }
        }
    }
}

/** The NAS plate behind header and hero: full width, 1.5 times as tall, from the top of the screen. */
@Composable
private fun HeroBackdrop(width: Dp, state: HomeUiState) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(2f / 3f),
    ) {
        Image(
            painter = painterResource(DesignR.drawable.sol_home_stage),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // The picture of this NAS's shape stands on the pedestal; stage pixels scale with the width.
        val px = width / StageWidth
        val picture = painterResource(nasPicture(state.nas.look))
        val spot = NasSpot.of(picture.intrinsicSize.takeIf { it.isSpecified } ?: Size(640f, 640f))
        Box(
            Modifier
                .offset(x = px * (PedestalX - spot.footWidth * 0.6f), y = px * (PedestalY - spot.footWidth * 0.11f))
                .size(px * spot.footWidth * 1.2f, px * spot.footWidth * 0.18f)
                .drawBehind {
                    // A soft contact shadow, so the NAS stands on the pedestal instead of floating.
                    scale(scaleX = 1f, scaleY = size.height / size.width) {
                        drawCircle(
                            Brush.radialGradient(
                                listOf(StageShadow.copy(alpha = 0.25f), StageShadow.copy(alpha = 0f)),
                                center = center,
                                radius = size.width / 2f,
                            ),
                            radius = size.width / 2f,
                        )
                    }
                },
        )
        Image(
            painter = picture,
            contentDescription = null,
            modifier = Modifier
                .offset(x = px * spot.left, y = px * spot.top)
                .size(px * spot.width, px * spot.height),
        )
        // The mark sits on the NAS's lower right corner. It shows the DSM health once the NAS
        // answered: a tick when Healthy, an exclamation mark when Warning or Critical.
        val mark = Modifier
            .offset(x = px * spot.markX - 25.5.dp, y = px * spot.markY - 25.5.dp)
            .size(51.dp)
        if (state.connection == Connection.Live) {
            when (state.nas.health) {
                NasHealth.Healthy -> CheckBadge(mark)
                NasHealth.Warning -> AlertBadge(critical = false, modifier = mark)
                NasHealth.Critical -> AlertBadge(critical = true, modifier = mark)
            }
        }
    }
}

/*
 * sol_home_stage is 1024 px wide: the NAS's feet rest at (PedestalX, PedestalY) on its pedestal,
 * where the reference's NAS stands. A desktop NAS is as tall as the reference's; wide models are
 * made smaller so they keep clear of the name on the left.
 */
private const val StageWidth = 1024f
private const val PedestalX = 714f
private const val PedestalY = 708f
private const val NasHeight = 352f
private const val NasMaxWidth = 500f

/** Transparent margin the NAS pictures keep around the object: 24 px of a 640 px long side. */
private const val ArtMargin = 24f / 640f
private val StageShadow = Color(0xFF8A3A0C)

/** Box of a NAS picture of [image] size on the stage, its visible width and the health mark's centre, in stage px. */
private class NasSpot(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val footWidth: Float,
    val markX: Float,
    val markY: Float,
) {
    companion object {
        fun of(image: Size): NasSpot {
            val margin = ArtMargin * maxOf(image.width, image.height)
            val visibleWidth = image.width - 2f * margin
            val visibleHeight = image.height - 2f * margin
            val scale = minOf(NasHeight / visibleHeight, NasMaxWidth / visibleWidth)
            val shown = visibleWidth * scale
            return NasSpot(
                left = PedestalX - image.width * scale / 2f,
                top = PedestalY - (image.height - margin) * scale,
                width = image.width * scale,
                height = image.height * scale,
                footWidth = shown,
                markX = PedestalX + shown / 2f,
                markY = PedestalY - 83f,
            )
        }
    }
}

@Composable
private fun HomeHeader(width: Dp, unread: Int, onMenu: () -> Unit, onNotifications: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(HeaderHeight),
    ) {
        HeaderButton(onMenu, Modifier.offset(x = 7.dp, y = (-0.35).dp)) {
            Icon(
                SolarisIcons.Menu,
                contentDescription = stringResource(R.string.home_open_menu),
                tint = SolarisColors.Ink,
                modifier = Modifier.size(23.dp, 18.dp),
            )
        }
        // The brand sits left of centre: mark centred 58.85 dp left of the middle, word from 32.5 dp.
        val logoPad = artPad(36.5.dp, 31.6.dp)
        Image(
            painter = painterResource(DesignR.drawable.sol_logo_mark),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .offset(
                    x = width / 2 - 58.85.dp - (36.5.dp + logoPad) / 2,
                    y = 26.4.dp - (31.6.dp + logoPad) / 2,
                )
                .size(36.5.dp + logoPad, 31.6.dp + logoPad),
        )
        Text(
            stringResource(R.string.home_brand),
            style = SolarisType.Brand,
            color = SolarisColors.Ink,
            modifier = Modifier.placeBaseline(x = width / 2 - 32.5.dp, baseline = 34.9.dp),
        )
        val bellLabel = pluralStringResource(R.plurals.home_notifications, unread, unread)
        HeaderButton(
            onNotifications,
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-14.95).dp, y = 0.3.dp),
        ) {
            Icon(SolarisIcons.Bell, bellLabel, tint = SolarisColors.Ink, modifier = Modifier.size(36.dp))
        }
        if (unread > 0) {
            CountBadge(
                unread,
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-17.5).dp, y = 3.5.dp)
                    .size(17.5.dp),
            )
        }
    }
}

@Composable
private fun HeaderButton(onClick: () -> Unit, modifier: Modifier, icon: @Composable () -> Unit) {
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { icon() }
}

private data class HealthLook(@StringRes val label: Int, val text: Color, val dotLight: Color, val dotDark: Color)

private fun NasHealth.look(): HealthLook = when (this) {
    NasHealth.Healthy -> HealthLook(
        R.string.home_health_healthy,
        SolarisColors.Healthy,
        SolarisColors.HealthyDotLight,
        SolarisColors.HealthyDotDark,
    )
    NasHealth.Warning -> HealthLook(R.string.home_health_warning, SolarisColors.Timer, SolarisColors.FabTop, SolarisColors.Timer)
    NasHealth.Critical -> HealthLook(
        R.string.home_health_critical,
        SolarisColors.BadgeRed,
        SolarisColors.Thermometer,
        SolarisColors.BadgeRed,
    )
}

/** Status line while the NAS has not answered (yet). */
private fun Connection.look(): HealthLook? = when (this) {
    Connection.Live -> null
    Connection.Connecting -> HealthLook(R.string.home_connecting, SolarisColors.InkMuted, Color(0xFFE4DEE1), Color(0xFFB0A6AC))
    Connection.Offline -> HealthLook(R.string.home_offline, SolarisColors.InkMuted, Color(0xFFC9C0C5), Color(0xFF8A8086))
    Connection.SignInNeeded -> HealthLook(
        R.string.home_sign_in_needed,
        SolarisColors.BadgeRed,
        SolarisColors.Thermometer,
        SolarisColors.BadgeRed,
    )
}

@Composable
private fun HeroInfo(state: HomeUiState, height: Dp, onSignIn: () -> Unit) {
    val nas = state.nas
    val look = state.connection.look() ?: nas.health.look()
    Box(
        Modifier
            .fillMaxWidth()
            .height(height),
    ) {
        Text(
            nas.name,
            style = SolarisType.HeroTitle,
            color = SolarisColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.placeBaseline(19.5.dp, 65.dp),
        )
        HealthDot(
            look.dotLight,
            look.dotDark,
            Modifier
                .offset(19.dp, 80.dp)
                .size(18.5.dp),
            // The sign follows the connection first: the last health read means nothing while the NAS is away.
            glyph = when (state.connection) {
                Connection.Live -> if (nas.health == NasHealth.Healthy) DotGlyph.Shine else DotGlyph.Alert
                Connection.Connecting -> DotGlyph.Busy
                Connection.Offline -> DotGlyph.Off
                Connection.SignInNeeded -> DotGlyph.Alert
            },
        )
        val signIn = state.connection == Connection.SignInNeeded
        Text(
            stringResource(look.label),
            style = SolarisType.HeroStatus,
            color = look.text,
            modifier = Modifier
                .placeBaseline(43.dp, 94.5.dp)
                .then(if (signIn) Modifier.clickable(onClick = onSignIn, role = Role.Button) else Modifier),
        )
        Text(
            // "DSM 7.4.1 Update 2" is too wide beside the NAS; the update line says whether DSM is current.
            if (nas.osVersion.isEmpty()) nas.model else stringResource(R.string.home_device_line, nas.model, nas.osVersion.substringBefore(" Update")),
            style = SolarisType.HeroMeta,
            color = SolarisColors.Ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(end = 150.dp)
                .placeBaseline(19.dp, 127.8.dp),
        )
        if (state.connection == Connection.Live) UpdateLine(nas)
    }
}

/** Says the NAS shown is the demo NAS: its data are samples, what is changed is not kept, and where to add a real NAS. */
@Composable
private fun DemoNote() {
    GlassSurface(
        Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 19.dp, vertical = 13.dp)) {
            Text(stringResource(R.string.home_demo_title), style = SolarisType.MetricTitle, color = SolarisColors.Ink)
            Text(
                stringResource(R.string.home_demo_body),
                style = SolarisType.BannerBody,
                color = SolarisColors.InkSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** DSM update state under the device line: a tick when DSM is up to date, an amber mark when not. */
@Composable
private fun UpdateLine(nas: NasStatus) {
    val (text, color) = when (nas.update) {
        UpdateState.UpToDate -> stringResource(R.string.home_up_to_date) to SolarisColors.Healthy
        UpdateState.Available -> stringResource(R.string.home_update_available) to SolarisColors.Timer
        UpdateState.Unknown -> return
    }
    val mark = Modifier
        .offset(19.dp, 140.5.dp)
        .size(15.dp)
    if (nas.update == UpdateState.UpToDate) CheckBadge(mark) else AlertBadge(critical = false, modifier = mark)
    Text(
        text,
        style = SolarisType.CardLine,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .padding(end = 150.dp)
            .placeBaseline(40.dp, 152.5.dp),
    )
}

@Composable
private fun OverviewCard(state: HomeUiState, onOpen: () -> Unit) {
    val nas = state.nas
    val known = state.connection != Connection.Connecting
    val live = state.connection == Connection.Live
    GlassSurface(
        Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .height(CardHeight),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(55.75.dp)
                .clickable(role = Role.Button, onClick = onOpen),
        ) {
            Text(
                stringResource(R.string.home_system_overview),
                style = SolarisType.SectionTitle,
                color = SolarisColors.Ink,
                modifier = Modifier.placeBaseline(19.9.dp, 37.75.dp),
            )
            LiveBadge(
                live = live,
                label = stringResource(
                    when (state.connection) {
                        Connection.Live -> R.string.home_live
                        Connection.Connecting -> R.string.home_connecting
                        Connection.Offline -> R.string.home_offline
                        Connection.SignInNeeded -> R.string.home_sign_in_needed
                    },
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-42).dp, y = 18.dp),
            )
            Icon(
                SolarisIcons.ChevronRight,
                contentDescription = null,
                tint = SolarisColors.Ink,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-22).dp, y = 23.75.dp)
                    .size(8.dp, 15.dp),
            )
        }
        CardDivider(top = 55.25.dp)
        // Ring centres as fractions of the card width, and arcs placed where the reference draws them.
        BoxWithConstraints(
            Modifier
                .offset(y = 71.92.dp)
                .fillMaxWidth(),
        ) {
            val ring = { fraction: Float -> Modifier.offset(x = maxWidth * fraction - RingSize / 2) }
            // CPU and RAM follow the live lines; storage glides to each new reading.
            val live = state.live
            val cpu = rememberLiveValue(live.times, live.cpu, live.delayMillis)
            val ram = rememberLiveValue(live.times, live.ram, live.delayMillis)
            val storage by animateFloatAsState(nas.storagePercent.toFloat(), tween(900, easing = FastOutSlowInEasing), label = "storageRing")
            // All three arcs start at 12 o'clock (the CPU ring started off to the side).
            OverviewRing({ cpu.value ?: nas.cpuPercent.toFloat() }, stringResource(R.string.home_cpu), RingDefaults.Cpu, RING_TOP, ring(0.1763f))
            OverviewRing({ ram.value ?: nas.ramPercent.toFloat() }, stringResource(R.string.home_ram), RingDefaults.Ram, RING_TOP, ring(0.5057f))
            OverviewRing(
                { storage },
                stringResource(R.string.home_storage),
                RingDefaults.Storage,
                RING_TOP,
                ring(0.8291f),
            )
        }
        CardDivider(top = 191.45.dp)
        Image(
            rememberVectorPainter(SolarisIcons.Thermometer),
            contentDescription = null,
            modifier = Modifier
                .offset(23.8.dp, 204.85.dp)
                .size(22.dp, 35.5.dp),
        )
        StatTexts(
            value = if (known) stringResource(R.string.home_temperature_value, nas.temperatureCelsius) else Placeholder,
            label = stringResource(R.string.home_temperature),
            x = 59.3.dp,
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth(0.5f)
                .fillMaxHeight(),
        ) {
            Box(
                Modifier
                    .offset(x = 0.5.dp, y = 200.25.dp)
                    .size(1.dp, 51.dp)
                    .background(SolarisColors.Divider),
            )
            Icon(
                SolarisIcons.Stopwatch,
                contentDescription = null,
                tint = SolarisColors.Timer,
                modifier = Modifier
                    .offset(19.75.dp, 204.85.dp)
                    .size(32.dp, 34.dp),
            )
            UptimeStat(nas.uptimeSeconds, state.uptimeReadAt, known)
        }
        // A light runs round the card while the values stream in.
        RunningLight(SolarisShapes.Card, live)
    }
}

private const val Placeholder = "–"

/** Uptime counted on second by second from the last reading, so it moves between the NAS's answers. */
@Composable
private fun UptimeStat(seconds: Long, readAt: Long, known: Boolean) {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(readAt) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1_000L)
        }
    }
    val counted = if (readAt == 0L) seconds else seconds + ((now - readAt) / 1_000L).coerceAtLeast(0L)
    StatTexts(
        value = if (known) uptimeText(counted) else Placeholder,
        label = stringResource(R.string.home_uptime),
        x = 63.5.dp,
    )
}

/** Uptime in its largest whole unit: "24 days", "5 hours", "12 minutes". */
@Composable
private fun uptimeText(seconds: Long): String {
    val days = (seconds / 86_400).toInt()
    val hours = (seconds / 3_600).toInt()
    val minutes = (seconds / 60).toInt()
    return when {
        days >= 1 -> pluralStringResource(R.plurals.home_uptime_days, days, days)
        hours >= 1 -> pluralStringResource(R.plurals.home_uptime_hours, hours, hours)
        else -> pluralStringResource(R.plurals.home_uptime_minutes, minutes, minutes)
    }
}

@Composable
private fun CardDivider(top: Dp) {
    Box(
        Modifier
            .offset(y = top)
            .padding(start = 19.6.dp, end = 20.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(SolarisColors.Divider),
    )
}

/** 12 o'clock in [UsageRing]'s angles (0 = 3 o'clock, clockwise). */
private const val RING_TOP = -90f

/**
 * A usage ring whose [percent] may move every frame (the live line's value): the arc is drawn again
 * each frame, the figure only when its whole number changes.
 */
@Composable
private fun OverviewRing(percent: () -> Float, label: String, colors: RingColors, startAngle: Float, modifier: Modifier) {
    val current by rememberUpdatedState(percent)
    val target by remember { derivedStateOf { current() } }
    val number by remember { derivedStateOf { target.roundToInt().coerceIn(0, 100) } }
    // The figure changes at once; the arc eases to it.
    val arc by animateFloatAsState(target, tween(500, easing = FastOutSlowInEasing), label = "overviewArc")
    UsageRing(
        progress = { arc / 100f },
        colors = colors,
        // Read as one: "47 % CPU".
        modifier = modifier.size(RingSize).semantics(mergeDescendants = true) {},
        startAngle = startAngle,
    ) {
        Row(
            Modifier
                .align(Alignment.TopCenter)
                .placeBaseline(baseline = 51.43.dp),
        ) {
            Text(number.toString(), style = SolarisType.RingValue.merge(TabularFigures), color = SolarisColors.Ink, modifier = Modifier.alignByBaseline())
            Text("%", style = SolarisType.RingValue.merge(SolarisType.RingUnit), color = SolarisColors.Ink, modifier = Modifier.alignByBaseline())
        }
        Text(
            label,
            style = SolarisType.RingLabel,
            color = SolarisColors.Ink,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .placeBaseline(baseline = 72.63.dp),
        )
    }
}

@Composable
private fun StatTexts(value: String, label: String, x: Dp) {
    RollingText(value, style = SolarisType.StatValue, color = SolarisColors.Ink, modifier = Modifier.placeBaseline(x, 221.95.dp))
    Text(label, style = SolarisType.StatLabel, color = SolarisColors.InkSecondary, modifier = Modifier.placeBaseline(x, 243.75.dp))
}

/**
 * The whole NAS's network traffic of the last minute: download and upload, and their lines. The
 * figures are the exact readings, each shown when its line reaches it.
 */
@Composable
private fun TrafficCard(live: LiveLines, onOpen: () -> Unit) {
    val received = rememberLiveValue(live.times, live.received, live.delayMillis)
    val sent = rememberLiveValue(live.times, live.sent, live.delayMillis)
    Spacer(Modifier.height(14.dp))
    GlassSurface(
        Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth()
            .height(TrafficCardHeight),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .clickable(role = Role.Button, onClick = onOpen),
        ) {
            Text(
                stringResource(R.string.home_traffic),
                style = SolarisType.SectionTitle,
                color = SolarisColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 19.9.dp, end = 20.dp, top = 16.dp),
            )
            Row(Modifier.padding(start = 19.9.dp, end = 20.dp, top = 10.dp)) {
                RateStat(SolarisIcons.ArrowDown, SolarisColors.Download, { received.value?.toLong() }, stringResource(R.string.home_download), Modifier.weight(1f))
                RateStat(SolarisIcons.ArrowUp, SolarisColors.Upload, { sent.value?.toLong() }, stringResource(R.string.home_upload), Modifier.weight(1f))
            }
            LiveChart(
                series = listOf(live.received, live.sent),
                times = live.times,
                lines = listOf(listOf(SolarisColors.Download), listOf(SolarisColors.Upload)),
                windowMillis = HomeViewModel.TRAFFIC_WINDOW_MS,
                delayMillis = live.delayMillis,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
            )
        }
    }
}

private val TrafficCardHeight = 196.dp

/** A rate that moves every frame: only its text is composed again, and only when it changes. */
@Composable
private fun RateStat(icon: ImageVector, tint: Color, bytesPerSecond: () -> Long?, label: String, modifier: Modifier = Modifier) {
    val current by rememberUpdatedState(bytesPerSecond)
    val parts by remember { derivedStateOf { current()?.let(::rateParts) } }
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp, 15.dp))
            Spacer(Modifier.width(6.dp))
            val shown = parts
            if (shown == null) {
                Text(Placeholder, style = SolarisType.StatValue, color = SolarisColors.Ink)
            } else {
                Text(shown.first, style = SolarisType.StatValue.merge(TabularFigures), color = SolarisColors.Ink, modifier = Modifier.alignByBaseline())
                Spacer(Modifier.width(4.dp))
                Text(stringResource(RateUnits[shown.second]), style = SolarisType.StatLabel, color = SolarisColors.InkSecondary, modifier = Modifier.alignByBaseline())
            }
        }
        Text(label, style = SolarisType.StatLabel, color = SolarisColors.InkSecondary, modifier = Modifier.padding(start = 19.dp))
    }
}

@Composable
private fun QuickActions(actions: List<QuickAction>, onAction: (QuickAction) -> Unit, onEdit: (() -> Unit)?) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(QuickTitleHeight),
    ) {
        Text(
            stringResource(R.string.home_quick_actions),
            style = SolarisType.SectionTitle,
            color = SolarisColors.Ink,
            modifier = Modifier.placeBaseline(19.7.dp, 41.35.dp),
        )
        if (onEdit != null) {
            Text(
                stringResource(R.string.home_quick_edit),
                style = SolarisType.Button,
                color = SolarisColors.InkSecondary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .clickable(role = Role.Button, onClick = onEdit)
                    .padding(start = 16.dp, end = 19.dp, top = 8.dp, bottom = 8.dp),
            )
        }
    }
    // Up to four tiles share the row as drawn; more scroll sideways at the same size.
    val scrolls = actions.size > 4
    Row(
        Modifier
            .then(if (scrolls) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth())
            .padding(start = 13.dp, end = 15.dp)
            .height(TileHeight),
        horizontalArrangement = Arrangement.spacedBy(12.5.dp),
    ) {
        actions.forEach { action ->
            QuickActionTile(
                action,
                onClick = { onAction(action) },
                modifier = (if (scrolls) Modifier.width(ScrollTileWidth) else Modifier.weight(action.width)).fillMaxHeight(),
            )
        }
    }
}

private val ScrollTileWidth = 76.dp

@Composable
private fun QuickActionTile(action: QuickAction, onClick: () -> Unit, modifier: Modifier = Modifier) {
    GlassSurface(
        modifier,
        shape = SolarisShapes.Tile,
        fill = GlassDefaults.TileFill,
        shadowRadius = 12.dp,
        shadowOffset = 5.dp,
        shadowAlpha = 0.26f,
    ) {
        Box(
            Modifier
                .matchParentSize()
                .clickable(role = Role.Button, onClick = onClick),
        ) {
            TileArt(action)
            Text(
                stringResource(action.label),
                style = if (action == QuickAction.More) SolarisType.TileLabelQuiet else SolarisType.TileLabel,
                color = SolarisColors.Ink,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .placeBaseline(baseline = 75.3.dp),
            )
        }
    }
}

/** Tile art: visible size, and centre relative to the tile (across from its middle, down from its top). */
@Composable
private fun BoxScope.TileArt(action: QuickAction) {
    if (action == QuickAction.More) {
        Icon(
            SolarisIcons.Grid,
            contentDescription = null,
            tint = SolarisColors.IconBurnt,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(x = (-0.25).dp, y = 34.55.dp - 37.4.dp / 2)
                .size(37.4.dp),
        )
        return
    }
    val art = when (action) {
        QuickAction.Files -> TileArtSpec(DesignR.drawable.sol_ic_files, 44.5.dp, 37.dp, 0.25.dp, 34.8.dp)
        QuickAction.Docker -> TileArtSpec(DesignR.drawable.sol_ic_docker, 52.5.dp, 39.5.dp, 1.75.dp, 33.55.dp)
        QuickAction.Storage -> TileArtSpec(DesignR.drawable.sol_ic_storage, 36.5.dp, 39.dp, 0.dp, 34.dp)
        QuickAction.Security -> TileArtSpec(DesignR.drawable.sol_ic_security, 33.5.dp, 38.5.dp, 0.dp, 34.dp)
        QuickAction.Packages -> TileArtSpec(DesignR.drawable.sol_ic_packages, 40.dp, 38.dp, 0.dp, 34.dp)
        QuickAction.Downloads -> TileArtSpec(DesignR.drawable.sol_ic_download_station, 40.dp, 38.dp, 0.dp, 34.dp)
        QuickAction.Logs -> TileArtSpec(DesignR.drawable.sol_ic_logs, 36.dp, 38.dp, 0.dp, 34.dp)
        QuickAction.Tasks -> TileArtSpec(DesignR.drawable.sol_ic_tasks, 38.dp, 38.dp, 0.dp, 34.dp)
        QuickAction.Terminal -> TileArtSpec(DesignR.drawable.sol_ic_terminal, 42.dp, 36.dp, 0.dp, 34.dp)
        QuickAction.Network -> TileArtSpec(DesignR.drawable.sol_ic_network, 40.dp, 38.dp, 0.dp, 34.dp)
        QuickAction.Users -> TileArtSpec(DesignR.drawable.sol_ic_users, 42.dp, 36.dp, 0.dp, 34.dp)
        else -> TileArtSpec(DesignR.drawable.sol_ic_backup, 52.5.dp, 35.dp, 0.dp, 32.8.dp)
    }
    val pad = artPad(art.width, art.height)
    Image(
        painterResource(art.res),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .offset(x = art.dx, y = art.centreY - (art.height + pad) / 2)
            .size(art.width + pad, art.height + pad),
    )
}

private data class TileArtSpec(
    @DrawableRes val res: Int,
    val width: Dp,
    val height: Dp,
    val dx: Dp,
    val centreY: Dp,
)

/** The art keeps a margin of 4% of its longer side around the drawing. */
private fun artPad(width: Dp, height: Dp): Dp = max(width, height) * 0.08f
