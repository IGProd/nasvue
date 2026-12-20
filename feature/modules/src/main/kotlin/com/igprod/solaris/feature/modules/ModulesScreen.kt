package com.igprod.solaris.feature.modules

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.innerPage
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.OrangeFill
import com.igprod.solaris.core.designsystem.component.RowChevron
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.TapTarget
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.component.packageArt
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.layout.centreAt
import com.igprod.solaris.core.designsystem.layout.placeBaseline
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisShapes
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.PackageFeature
import com.igprod.solaris.core.dsm.has
import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.PackageState
import com.igprod.solaris.core.designsystem.R as DesignR
import com.igprod.solaris.core.pro.Plan
import com.igprod.solaris.core.pro.ProStore
import com.igprod.solaris.core.pro.rememberProGate

/**
 * The functions of DSM itself in the Modules hub, in reading order; the packages the NAS has installed
 * follow them as its apps. [artWidth] and [artHeight] are the
 * icon's size on the reference (sheet 1, second phone); each icon keeps its own size there.
 * [description] is the line under the name in the list layout.
 */
enum class NasModule(
    @StringRes val label: Int,
    @StringRes val description: Int,
    @DrawableRes val art: Int,
    val artWidth: Float,
    val artHeight: Float,
) {
    Files(R.string.module_files, R.string.module_files_desc, DesignR.drawable.sol_ic_files, 71.5f, 68.1f),
    Storage(R.string.module_storage, R.string.module_storage_desc, DesignR.drawable.sol_ic_storage, 67.1f, 71.5f),
    Security(R.string.module_security, R.string.module_security_desc, DesignR.drawable.sol_ic_security, 59.4f, 68.4f),
    Network(R.string.module_network, R.string.module_network_desc, DesignR.drawable.sol_ic_network, 69.3f, 64.9f),
    Backups(R.string.module_backups, R.string.module_backups_desc, DesignR.drawable.sol_ic_backup, 74.7f, 59.4f),
    Packages(R.string.module_packages, R.string.module_packages_desc, DesignR.drawable.sol_ic_packages, 64.5f, 63.9f),
    Users(R.string.module_users, R.string.module_users_desc, DesignR.drawable.sol_ic_users, 60.4f, 59.4f),
    Tasks(R.string.module_tasks, R.string.module_tasks_desc, DesignR.drawable.sol_ic_tasks, 66.5f, 69f),
    Logs(R.string.module_logs, R.string.module_logs_desc, DesignR.drawable.sol_ic_logs, 57f, 66.8f),
    Terminal(R.string.module_terminal, R.string.module_terminal_desc, DesignR.drawable.sol_ic_terminal, 70f, 63.6f),
}

/** How the Modules screen lays the applications out; the owner's choice is kept on the phone. */
enum class ModulesLayout { List, Grid }

private const val PREFS = "modules"
private const val KEY_LAYOUT = "layout"

/*
 * Geometry of the reference (distances under the status bar): title baseline 48.5 dp, subtitle
 * baseline 73.5 dp, grid from 110 dp with 12.5 dp margins, 11 dp between columns and 13 dp between
 * rows. The mock-up's rows differ a little in height; each row keeps its own (height, icon centre,
 * label baseline). Pro banner 76.5 dp tall, 19 dp under the grid.
 */
private val GridTop = 110.dp
private val GridMargin = 12.5.dp
private val ColumnGap = 11.dp
private val RowGap = 13.dp
private class TileRow(val height: Dp, val artCentreY: Dp, val labelBaseline: Dp)
private val TileRows = listOf(
    TileRow(118.5.dp, 49.5.dp, 102.dp),
    TileRow(115.5.dp, 48.4.dp, 99.5.dp),
    TileRow(109.dp, 45.dp, 93.5.dp),
    TileRow(112.dp, 46.dp, 96.75.dp),
)
private val BannerGap = 19.dp
private val BannerHeight = 76.5.dp

/** The art files keep a thin clear margin (4 % a side), so their box is the visible icon plus that. */
private const val ArtMargin = 1.08f

@Composable
fun ModulesRoute(
    contentPadding: PaddingValues,
    onOpen: (NasModule) -> Unit,
    onOpenApp: (NasPackage) -> Unit,
    onPro: () -> Unit,
    modifier: Modifier = Modifier,
    onSearch: () -> Unit = {},
    opensInApp: (NasPackage) -> Boolean = { false },
    viewModel: ModulesViewModel = viewModel(factory = ModulesViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var layout by remember {
        mutableStateOf(ModulesLayout.entries.firstOrNull { it.name == prefs.getString(KEY_LAYOUT, null) } ?: ModulesLayout.List)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Each time the hub shows: a package installed or stopped meanwhile shows as it is now.
    LaunchedEffect(viewModel) { viewModel.refresh() }
    ModulesScreen(
        contentPadding = contentPadding,
        apps = state,
        appActions = AppActions(opensInApp, onOpenApp, viewModel::refresh),
        layout = layout,
        onLayout = { chosen ->
            layout = chosen
            prefs.edit { putString(KEY_LAYOUT, chosen.name) }
        },
        onOpen = onOpen,
        onPro = onPro,
        onSearch = onSearch,
        modifier = modifier,
    )
}

@Composable
internal fun ModulesScreen(
    contentPadding: PaddingValues,
    apps: ModulesUiState,
    appActions: AppActions,
    layout: ModulesLayout,
    onLayout: (ModulesLayout) -> Unit,
    onOpen: (NasModule) -> Unit,
    onPro: () -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .innerPage()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(bottom = contentPadding.calculateBottomPadding()),
    ) {
        Box(Modifier.fillMaxWidth().height(GridTop)) {
            Text(
                stringResource(R.string.modules_title),
                style = SolarisType.PageTitle,
                color = SolarisColors.Ink,
                modifier = Modifier.placeBaseline(x = 22.dp, baseline = 48.5.dp),
            )
            Text(
                stringResource(R.string.modules_subtitle),
                style = SolarisType.PageSubtitle,
                color = SolarisColors.Ink,
                modifier = Modifier.placeBaseline(x = 21.5.dp, baseline = 73.5.dp),
            )
            TapTarget(
                onSearch,
                stringResource(DesignR.string.action_search),
                Modifier.align(Alignment.TopEnd).padding(end = 33.5.dp - 24.dp).padding(top = 41.25.dp - 24.dp),
            ) {
                Icon(SolarisIcons.Search, contentDescription = null, tint = SolarisColors.IconMaroon, modifier = Modifier.size(24.dp))
            }
            LayoutToggle(
                layout,
                onLayout,
                Modifier.align(Alignment.TopEnd).padding(end = 33.5.dp + 24.dp + 8.dp).padding(top = 41.25.dp - ToggleHeight / 2),
            )
        }
        AnimatedContent(
            targetState = layout,
            transitionSpec = {
                (fadeIn(tween(280, delayMillis = 60)) + scaleIn(tween(320, delayMillis = 60), initialScale = 0.96f)) togetherWith
                    fadeOut(tween(140))
            },
            label = "modulesLayout",
        ) { shown ->
            // Only what this NAS has: Backups needs Hyper Backup or Cloud Sync.
            val modules = NasModule.entries.filter { module -> module.feature?.let { apps.apps.has(it) } ?: true }.map { module ->
                HubItem(
                    module.art,
                    module.artWidth,
                    module.artHeight,
                    stringResource(module.label),
                    stringResource(module.description),
                    onClick = { onOpen(module) },
                )
            }
            val installed = appItems(apps.apps.orEmpty(), appActions)
            Column {
                SectionLabel(stringResource(R.string.modules_section_nas))
                Items(modules, shown)
                SectionLabel(stringResource(R.string.modules_section_apps))
                when {
                    apps.apps == null && apps.failure != null -> Note(
                        failureText(apps.failure),
                        action = stringResource(DesignR.string.action_retry),
                        onAction = appActions.refresh,
                    )
                    apps.apps == null -> Note(stringResource(R.string.modules_apps_loading))
                    installed.isEmpty() -> Note(stringResource(R.string.modules_apps_none))
                    else -> Items(installed, shown)
                }
            }
        }
        if (!rememberProGate().owned) {
            val pro by ProStore.get(LocalContext.current).state.collectAsStateWithLifecycle()
            Spacer(Modifier.height(BannerGap))
            ProBanner(onPro, trialDays = if (pro.plan == Plan.Trial) pro.trialDays else 0, Modifier.padding(horizontal = GridMargin))
        }
    }
}

/** One entry of the hub: a function of DSM, or an app the NAS has installed ([dimmed] while it is stopped). */
internal class HubItem(
    @DrawableRes val art: Int,
    val artWidth: Float,
    val artHeight: Float,
    val label: String,
    val description: String,
    val dimmed: Boolean = false,
    val onClick: () -> Unit,
)

/** What the hub does with the NAS's apps; the app decides which of them it opens itself. */
class AppActions(val opensInApp: (NasPackage) -> Boolean, val open: (NasPackage) -> Unit, val refresh: () -> Unit)

/** Packages the hub's DSM functions already open (Files, Storage, Logs, Backups). */
private val CoveredByModules = setOf("FileStation", "StorageManager", "LogCenter", "HyperBackup", "CloudSync")

/** The package a module reads, or null for functions of DSM itself. */
val NasModule.feature: PackageFeature?
    get() = if (this == NasModule.Backups) PackageFeature.Backup else null

/** Package art keeps the size of the hub's own icons. */
private const val AppArt = 66f

/**
 * The installed packages the owner opens: those Nasvue shows itself (never DSM's pages); the
 * others stay in Package Center.
 */
@Composable
private fun appItems(apps: List<NasPackage>, actions: AppActions): List<HubItem> = apps
    .filter { it.id !in CoveredByModules && actions.opensInApp(it) }
    .sortedBy { it.name.lowercase() }
    .map { app ->
        val running = app.state == PackageState.Running
        HubItem(
            packageArt(app.id),
            AppArt,
            AppArt,
            app.name,
            when {
                !running -> stringResource(R.string.modules_app_stopped)
                app.id == "ContainerManager" || app.id == "Docker" -> stringResource(R.string.module_docker_desc)
                app.id == "DownloadStation" -> stringResource(R.string.modules_app_downloads_desc)
                else -> app.description
            },
            dimmed = !running,
            onClick = { actions.open(app) },
        )
    }

@Composable
private fun Items(items: List<HubItem>, layout: ModulesLayout) {
    when (layout) {
        ModulesLayout.List -> ItemList(items)
        ModulesLayout.Grid -> ItemGrid(items)
    }
}

/** A line in place of the apps while they are read, or when there are none. */
@Composable
private fun Note(text: String, action: String? = null, onAction: () -> Unit = {}) {
    MessageCard(text, Modifier.padding(horizontal = GridMargin), action = action, onAction = onAction)
}

@Composable
private fun ItemGrid(items: List<HubItem>) {
    Column(
        Modifier.padding(horizontal = GridMargin),
        verticalArrangement = Arrangement.spacedBy(RowGap),
    ) {
        items.chunked(3).forEachIndexed { index, row ->
            val geometry = TileRows[index % TileRows.size]
            Row(horizontalArrangement = Arrangement.spacedBy(ColumnGap)) {
                row.forEach { item -> ModuleTile(item, geometry, Modifier.weight(1f)) }
                // A short last row keeps the tiles their width.
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private val ListRowHeight = 80.dp
private val ListArtBox = 64.dp

/** Apps the NAS has stopped show faded. */
private const val DimmedAlpha = 0.55f

/** Icons drawn smaller in the list than in the grid, each keeping its own proportions. */
private const val ListArtScale = 0.74f

@Composable
private fun ItemList(items: List<HubItem>) {
    Column(
        Modifier.padding(horizontal = GridMargin),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items.forEach { item -> ModuleRow(item) }
    }
}

@Composable
private fun ModuleRow(item: HubItem) {
    GlassSurface(
        Modifier.fillMaxWidth().height(ListRowHeight).alpha(if (item.dimmed) DimmedAlpha else 1f),
        shape = SolarisShapes.Card,
        fill = GlassDefaults.TileFill,
        shadowRadius = 10.dp,
        shadowOffset = 4.dp,
        shadowAlpha = 0.22f,
    ) {
        Row(
            Modifier
                .fillMaxSize()
                .clickable(onClick = item.onClick, role = Role.Button)
                .padding(start = 8.dp, end = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(ListArtBox), contentAlignment = Alignment.Center) {
                // A pool of warm light under the icon, as on the grid's pedestal art.
                Box(
                    Modifier
                        .matchParentSize()
                        .background(Brush.radialGradient(listOf(Color(0x40FFB547), Color(0x00FFB547)))),
                )
                ArtIcon(
                    item.art,
                    size = (item.artWidth * ArtMargin * ListArtScale).dp,
                    height = (item.artHeight * ArtMargin * ListArtScale).dp,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.label,
                    style = SolarisType.RowTitleSmall,
                    color = SolarisColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    item.description,
                    style = SolarisType.RowBodySmall,
                    color = SolarisColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            RowChevron()
        }
    }
}

private val ToggleHeight = 40.dp
private val SegmentWidth = 38.dp
private val TogglePadding = 4.dp

/** List or grid: a glass capsule whose orange thumb slides under the chosen layout. */
@Composable
private fun LayoutToggle(layout: ModulesLayout, onChange: (ModulesLayout) -> Unit, modifier: Modifier = Modifier) {
    val thumb by animateDpAsState(
        SegmentWidth * ModulesLayout.entries.indexOf(layout),
        spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
        label = "layoutThumb",
    )
    GlassSurface(
        modifier.size(SegmentWidth * ModulesLayout.entries.size + TogglePadding * 2, ToggleHeight),
        shape = CircleShape,
        fill = GlassDefaults.InnerFill,
        shadowRadius = 8.dp,
        shadowOffset = 3.dp,
        shadowAlpha = 0.24f,
    ) {
        Box(
            Modifier
                .padding(TogglePadding)
                .offset { IntOffset(thumb.roundToPx(), 0) }
                .size(SegmentWidth, ToggleHeight - TogglePadding * 2)
                .dropShadow(CircleShape, Shadow(radius = 6.dp, color = SolarisColors.OrangeGlow, offset = DpOffset(0.dp, 2.dp), alpha = 0.45f))
                .clip(CircleShape)
                .background(OrangeFill),
        )
        Row(Modifier.padding(TogglePadding).selectableGroup()) {
            ModulesLayout.entries.forEach { option ->
                val chosen = option == layout
                val tint by animateColorAsState(if (chosen) Color.White else SolarisColors.IconMaroon, tween(220), label = "layoutTint")
                val label = stringResource(if (option == ModulesLayout.List) R.string.modules_view_list else R.string.modules_view_grid)
                Box(
                    Modifier
                        .size(SegmentWidth, ToggleHeight - TogglePadding * 2)
                        .clip(CircleShape)
                        .selectable(selected = chosen, role = Role.Tab, onClick = { onChange(option) })
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    if (option == ModulesLayout.List) {
                        Icon(SolarisIcons.Rows, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp, 16.5.dp))
                    } else {
                        Icon(SolarisIcons.Grid, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun ModuleTile(item: HubItem, row: TileRow, modifier: Modifier = Modifier) {
    GlassSurface(
        modifier.height(row.height).alpha(if (item.dimmed) DimmedAlpha else 1f),
        shape = SolarisShapes.Card,
        fill = GlassDefaults.TileFill,
        shadowRadius = 12.dp,
        shadowOffset = 5.dp,
        shadowAlpha = 0.26f,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(onClick = item.onClick, role = Role.Button),
        ) {
            ArtIcon(
                item.art,
                size = (item.artWidth * ArtMargin).dp,
                height = (item.artHeight * ArtMargin).dp,
                modifier = Modifier.align(Alignment.TopCenter).centreY(row.artCentreY),
            )
            Text(
                item.label,
                style = SolarisType.ModuleLabel,
                color = SolarisColors.Ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.TopCenter).placeBaseline(baseline = row.labelBaseline),
            )
        }
    }
}

/** Keeps the horizontal place the parent gives and centres the content [y] from the top. */
private fun Modifier.centreY(y: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) {
        placeable.placeRelative(0, y.roundToPx() - placeable.height / 2)
    }
}

/** The way to the Pro page; during the free trial ([trialDays] left) its title counts the days. */
@Composable
private fun ProBanner(onClick: () -> Unit, trialDays: Int, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    GlassSurface(
        modifier.fillMaxWidth().height(BannerHeight),
        shape = shape,
        fill = Brush.horizontalGradient(
            0f to themed(Color(0xFFFDD58C), Color(0xFF4A3520)),
            0.3f to themed(Color(0xFFFDEBD6), Color(0xFF272A2F)),
            0.62f to themed(Color(0xFFFDE6DE), Color(0xFF23262A)),
            1f to themed(Color(0xFFFDD5C4), Color(0xFF3A2620)),
        ),
        shadowRadius = 14.dp,
        shadowOffset = 6.dp,
        shadowAlpha = 0.28f,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(onClick = onClick, role = Role.Button),
        ) {
            // Warm light behind the crown.
            Box(
                Modifier
                    .centreAt(48.5.dp, 38.dp)
                    .height(90.dp)
                    .fillMaxWidth(0.3f)
                    .background(Brush.radialGradient(listOf(Color(0x66FFD36A), Color(0x00FFD36A)))),
            )
            ArtIcon(DesignR.drawable.sol_ic_crown, size = (68f * ArtMargin).dp, height = (66f * ArtMargin).dp, modifier = Modifier.centreAt(48.5.dp, 38.dp))
            Text(
                if (trialDays > 0) pluralStringResource(R.plurals.modules_pro_trial_title, trialDays, trialDays) else stringResource(R.string.modules_pro_title),
                style = SolarisType.BannerTitle,
                color = SolarisColors.Ink,
                maxLines = 1,
                modifier = Modifier.padding(end = 36.dp).placeBaseline(x = 90.dp, baseline = 34.5.dp),
            )
            Text(
                stringResource(R.string.modules_pro_body),
                style = SolarisType.BannerBody,
                color = SolarisColors.InkSecondary,
                maxLines = 1,
                modifier = Modifier.padding(end = 36.dp).placeBaseline(x = 88.dp, baseline = 56.dp),
            )
            RowChevron(Modifier.align(Alignment.CenterEnd).padding(end = 19.25.dp - 4.75.dp))
        }
    }
}
