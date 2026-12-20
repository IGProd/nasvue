package com.igprod.solaris

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.igprod.solaris.core.designsystem.component.LocalBarRoom
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import com.igprod.solaris.core.designsystem.component.SolarisBackground
import com.igprod.solaris.core.designsystem.component.SolarisBottomBar
import com.igprod.solaris.core.designsystem.component.SolarisDestination
import com.igprod.solaris.core.designsystem.component.barWindow
import com.igprod.solaris.core.designsystem.component.rememberBarPosition
import com.igprod.solaris.core.designsystem.component.solarisBottomBarHeight
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.PackageFeature
import com.igprod.solaris.core.dsm.SavedNas
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.has
import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.pro.ProStore
import com.igprod.solaris.core.pro.proInDemo
import com.igprod.solaris.feature.home.HomeRoute
import com.igprod.solaris.feature.home.QuickAction
import com.igprod.solaris.feature.modules.ModulesRoute
import com.igprod.solaris.feature.modules.SearchPlace
import com.igprod.solaris.feature.modules.SearchRoute
import com.igprod.solaris.feature.modules.NasModule
import com.igprod.solaris.feature.monitor.ActivityRoute
import com.igprod.solaris.feature.onboarding.OnboardingRoute
import com.igprod.solaris.feature.onboarding.Step
import com.igprod.solaris.feature.monitor.MonitorRoute
import com.igprod.solaris.feature.monitor.NetworkRoute
import com.igprod.solaris.feature.monitor.NetworkSection
import com.igprod.solaris.feature.monitor.NotificationsRoute
import com.igprod.solaris.feature.photos.PhotosRoute
import com.igprod.solaris.feature.protection.BackupRoute
import com.igprod.solaris.feature.protection.ProRoute
import com.igprod.solaris.feature.protection.SecurityRoute
import com.igprod.solaris.feature.protection.UsersRoute
import com.igprod.solaris.feature.services.AntivirusRoute
import com.igprod.solaris.feature.services.DhcpServerRoute
import com.igprod.solaris.feature.services.DnsServerRoute
import com.igprod.solaris.feature.services.DockerRoute
import com.igprod.solaris.feature.services.DownloadsRoute
import com.igprod.solaris.feature.services.LogsRoute
import com.igprod.solaris.feature.services.PackagesRoute
import com.igprod.solaris.feature.services.StorageAnalyzerRoute
import com.igprod.solaris.feature.services.TasksRoute
import com.igprod.solaris.feature.services.UniversalSearchRoute
import com.igprod.solaris.feature.settings.SettingsLink
import com.igprod.solaris.feature.settings.SettingsRoute
import com.igprod.solaris.feature.settings.SmbRoute
import com.igprod.solaris.feature.settings.personal.PersonalRoute
import com.igprod.solaris.feature.storage.FilesRoute
import com.igprod.solaris.feature.storage.FilesStart
import com.igprod.solaris.feature.storage.StorageRoute
import com.igprod.solaris.feature.storage.TransfersPill
import com.igprod.solaris.feature.terminal.TerminalRoute
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.igprod.solaris.core.designsystem.R as DesignR

/** Every screen of the app. The four with a [tab] are the places of the bottom bar. */
enum class Screen(val tab: SolarisDestination? = null) {
    Home(SolarisDestination.Home),
    Modules(SolarisDestination.Modules),
    Activity(SolarisDestination.Activity),
    Settings(SolarisDestination.Settings),
    Storage,
    Files,
    Monitor,
    Network,
    QuickConnect,
    Notifications,
    Docker,
    Downloads,
    Packages,
    Logs,
    Tasks,
    Terminal,
    Backup,
    Users,
    Security,
    Personal,
    Pro,
    Search,
    Antivirus,
    Vpn,
    StorageAnalyzer,
    UniversalSearch,
    Dhcp,
    Dns,
    Smb,
    Photos,
}

/**
 * Phone layouts are 360 dp designs: in a window narrower than [TwoPaneMinWidth] the app keeps a
 * column at most this wide in the middle (the page background still fills the window).
 */
internal val MaxContentWidth = 520.dp

/** How long the dashboard lets Home read first before it fills the copies of the other screens. */
private const val WARM_DELAY_MS = 1_500L

/**
 * From this width (tablets, unfolded foldables, desktop windows) the app fills the window with two
 * panes: the tab's page with the bar, at a phone's width, and beside it the page opened from it.
 */
private val TwoPaneMinWidth = 720.dp
private val TabPaneMinWidth = 360.dp
private val TabPaneMaxWidth = 412.dp

/** The second pane with nothing opened in it, beside a tab other than Home. */
private data object NothingOpen

private val BackStackSaver = listSaver<SnapshotStateList<Screen>, String>(
    save = { stack -> stack.map { it.name } },
    restore = { names -> names.map(Screen::valueOf).toMutableStateList() },
)

/** What the onboarding's pages show over the dashboard: the saved NAS, or a new sign-in to the one shown. */
private enum class Cover { Accounts, SignIn }

@Composable
fun SolarisApp() {
    val context = LocalContext.current
    val repository = remember(context) { NasRepository.get(context) }
    val saved by repository.saved.collectAsStateWithLifecycle()
    // Every Pro feature opens on the demo NAS (core/pro proInDemo).
    LaunchedEffect(saved) { proInDemo.value = saved?.endpoint?.isDemo == true }
    // After Sign out, the saved NAS waits for its password: nothing of it shows before.
    val signedOut by repository.signedOut.collectAsStateWithLifecycle()
    var cover by rememberSaveable { mutableStateOf<Cover?>(null) }
    // Each opening of the onboarding's pages starts afresh.
    var run by rememberSaveable { mutableIntStateOf(0) }
    // A Pro action on the onboarding's pages (another NAS) opens the Pro page over the dashboard.
    val proAsked by remember(context) { ProStore.get(context) }.asked.collectAsStateWithLifecycle()
    LaunchedEffect(proAsked) { if (proAsked && saved != null) cover = null }
    val nas = saved
    if (nas == null || cover != null || signedOut) {
        val start = when {
            cover == Cover.Accounts -> Step.Accounts
            nas == null -> Step.Welcome
            else -> Step.SignIn
        }
        // The onboarding's scenery fills the window; it keeps its steps to a phone's width itself.
        SolarisBackground {
            // Opened from the dashboard (Accounts, signing in again), these pages keep its bar; a place tapped there closes them.
            val barred = nas != null && cover != null && !signedOut
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalBarRoom provides if (barred) solarisBottomBarHeight() + 12.dp else 0.dp) {
                    ScopedViewModels("onboarding", "$run-$start", clearWhenGone = true) {
                        OnboardingRoute(
                            start = start,
                            editing = if (start == Step.SignIn) nas?.id else null,
                            // Back, a sign-in or another NAS picked returns to the dashboard; after Sign out only a sign-in does.
                            onClose = if (cover == null || signedOut) null else ({ cover = null }),
                        )
                    }
                }
                if (barred) {
                    val place by BarPlaces.shown.collectAsStateWithLifecycle()
                    SolarisBottomBar(
                        selected = place,
                        onSelect = { tapped ->
                            BarPlaces.ask(tapped)
                            cover = null
                        },
                        modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = MaxContentWidth),
                    )
                }
            }
        }
        return
    }
    // Another NAS gets screens of its own: nothing of the one before shows on them.
    ScopedViewModels("dashboard", nas.id) {
        Dashboard(
            nas = nas,
            onSignIn = {
                run++
                cover = Cover.SignIn
            },
            onAccounts = {
                run++
                cover = Cover.Accounts
            },
        )
    }
}

@Composable
internal fun Dashboard(nas: SavedNas, onSignIn: () -> Unit, onAccounts: () -> Unit) {
    val backStack = rememberSaveable(saver = BackStackSaver) { mutableListOf(Screen.Home).toMutableStateList() }
    var quickOpen by rememberSaveable { mutableStateOf(false) }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val tab = backStack.lastOrNull { it.tab != null }?.tab ?: SolarisDestination.Home

    val open: (Screen) -> Unit = { screen ->
        quickOpen = false
        menuOpen = false
        if (backStack.last() != screen) backStack.add(screen)
    }
    // After Home's own reads, the phone fills its copies of the other screens, so they open at once.
    val warmRepository = NasRepository.get(LocalContext.current)
    LaunchedEffect(nas.id) {
        delay(WARM_DELAY_MS)
        warmRepository.warm()
    }
    val back: () -> Unit = {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }
    val select: (SolarisDestination) -> Unit = { destination ->
        if (destination == SolarisDestination.Quick) {
            quickOpen = !quickOpen
        } else {
            quickOpen = false
            // A place of the bar starts its own history on top of Home, so Back leads home.
            val root = Screen.entries.first { it.tab == destination }
            val next = if (root == Screen.Home) listOf(Screen.Home) else listOf(Screen.Home, root)
            if (backStack.toList() != next) {
                backStack.clear()
                backStack.addAll(next)
            }
        }
    }
    // The disc stays on Quick while the panel slides down into it, then goes back to the page's place.
    var quickLit by remember { mutableStateOf(quickOpen) }
    LaunchedEffect(quickOpen) {
        if (quickOpen) {
            quickLit = true
        } else {
            delay(QUICK_CLOSE_MS.toLong())
            quickLit = false
        }
    }
    BackHandler(enabled = quickOpen) { quickOpen = false }
    BackHandler(enabled = menuOpen) { menuOpen = false }

    // The pages drawn outside the dashboard light its place on their bar; a place tapped there opens here.
    LaunchedEffect(tab) { BarPlaces.show(tab) }
    val barAsked by BarPlaces.asked.collectAsStateWithLifecycle()
    LaunchedEffect(barAsked) {
        barAsked?.let { place ->
            BarPlaces.answered()
            select(place)
        }
    }

    // A Pro action tapped on the free plan opens the Pro page.
    val pro = ProStore.get(LocalContext.current)
    val proAsked by pro.asked.collectAsStateWithLifecycle()
    LaunchedEffect(proAsked) {
        if (proAsked) {
            pro.answered()
            open(Screen.Pro)
        }
    }

    // The transfers pill or a transfer notification opens Files, which shows its Transfers tab.
    val transfersAsked by FilesStart.transfersAsked.collectAsStateWithLifecycle()
    LaunchedEffect(transfersAsked) {
        if (transfersAsked) open(Screen.Files)
    }

    // The installed packages every screen follows: shown at once from the phone, read again here.
    val repository = NasRepository.get(LocalContext.current)
    val packages by repository.packages.collectAsStateWithLifecycle()
    LaunchedEffect(nas.id) { attempt { repository.readPackages() } }

    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val barHeight = solarisBottomBarHeight()
    // A little more than the bar, so the end of a page clears the window's bend round the halo.
    val padding = PaddingValues(bottom = barHeight + 12.dp)
    val barPosition = rememberBarPosition(if (quickLit) SolarisDestination.Quick else tab)
    val openMenu = { menuOpen = true }
    SolarisBackground {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (maxWidth >= TwoPaneMinWidth) {
                // The tab's page stays in the first pane; what it opens shows in the second.
                val rootIndex = backStack.indexOfLast { it.tab != null }
                val root = backStack[rootIndex]
                val opened = backStack.drop(rootIndex + 1)
                // Back on a tab with nothing opened returns Home, as on a phone.
                BackHandler(enabled = opened.isEmpty() && backStack.size > 1 && !quickOpen && !menuOpen, onBack = back)
                val tabPaneWidth = (maxWidth * 0.45f).coerceIn(TabPaneMinWidth, TabPaneMaxWidth)
                Row(Modifier.fillMaxSize()) {
                    Box(Modifier.width(tabPaneWidth).fillMaxHeight()) {
                        val tabPages = rememberSaveableStateHolder()
                        Crossfade(root, Modifier.fillMaxSize().barWindow(barPosition, barHeight), label = "tabPage") { shown ->
                            tabPages.SaveableStateProvider(shown.name) {
                                ScreenContent(shown, padding, open, back, onSignIn, onAccounts, openMenu)
                            }
                        }
                        TransfersPill(
                            visible = root != Screen.Files && Screen.Files !in opened && !quickOpen,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = barHeight + 10.dp),
                        )
                        QuickMenu(visible = quickOpen, packages = packages, onOpen = open, onDismiss = { quickOpen = false })
                        SolarisBottomBar(
                            selected = if (quickLit) SolarisDestination.Quick else tab,
                            onSelect = select,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            position = barPosition,
                        )
                    }
                    // Beside Home, the modules wait in the second pane until a page is opened.
                    val first: Any = if (root == Screen.Home) Screen.Modules else NothingOpen
                    val sidePadding = PaddingValues(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp)
                    NavDisplay(
                        backStack = listOf(first) + opened,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        onBack = back,
                        transitionSpec = { slide(forward = true, rtl = rtl) },
                        popTransitionSpec = { slide(forward = false, rtl = rtl) },
                        predictivePopTransitionSpec = { slide(forward = false, rtl = rtl) },
                        entryProvider = { key ->
                            NavEntry(key) {
                                if (key is Screen) ScreenContent(key, sidePadding, open, back, onSignIn, onAccounts, openMenu) else NothingOpenPage()
                            }
                        },
                    )
                }
            } else {
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = MaxContentWidth)
                        .fillMaxSize(),
                ) {
                    NavDisplay(
                        backStack = backStack,
                        // Screens end in a shaped edge above the bar instead of sliding under it.
                        modifier = Modifier.barWindow(barPosition, barHeight),
                        onBack = back,
                        transitionSpec = { slide(forward = true, rtl = rtl) },
                        popTransitionSpec = { slide(forward = false, rtl = rtl) },
                        predictivePopTransitionSpec = { slide(forward = false, rtl = rtl) },
                        entryProvider = { screen -> NavEntry(screen) { ScreenContent(screen, padding, open, back, onSignIn, onAccounts, openMenu) } },
                    )
                    TransfersPill(
                        visible = backStack.last() != Screen.Files && !quickOpen,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = barHeight + 10.dp),
                    )
                    QuickMenu(visible = quickOpen, packages = packages, onOpen = open, onDismiss = { quickOpen = false })
                    SolarisBottomBar(
                        selected = if (quickLit) SolarisDestination.Quick else tab,
                        onSelect = select,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        position = barPosition,
                    )
                }
            }
        }
        SideMenu(
            visible = menuOpen,
            nas = nas,
            packages = packages,
            current = backStack.last(),
            onOpen = open,
            onAccounts = {
                menuOpen = false
                onAccounts()
            },
            onDismiss = { menuOpen = false },
        )
    }
}

/** The second pane before anything is opened in it: the mark and a line saying what goes there. */
@Composable
private fun NothingOpenPage() {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(painterResource(DesignR.drawable.sol_logo_mark), contentDescription = null, modifier = Modifier.size(64.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.pane_nothing_open),
            style = SolarisType.NoticeBody,
            color = SolarisColors.InkSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** A short slide with a fade: forward pages come in from the end, back pages from the start. */
private fun slide(forward: Boolean, rtl: Boolean): ContentTransform {
    val sign = (if (forward) 1 else -1) * (if (rtl) -1 else 1)
    return (fadeIn(tween(220)) + slideInHorizontally(tween(280)) { width -> sign * width / 8 }) togetherWith
        (fadeOut(tween(160)) + slideOutHorizontally(tween(280)) { width -> -sign * width / 12 })
}

@Composable
private fun ScreenContent(
    screen: Screen,
    padding: PaddingValues,
    open: (Screen) -> Unit,
    back: () -> Unit,
    onSignIn: () -> Unit,
    onAccounts: () -> Unit,
    onMenu: () -> Unit,
) {
    when (screen) {
        Screen.Home -> HomeRoute(
            contentPadding = padding,
            onMenu = onMenu,
            onNotifications = { open(Screen.Notifications) },
            onOverview = { open(Screen.Monitor) },
            onQuickAction = { action -> open(action.screen()) },
            onSignIn = onSignIn,
        )
        Screen.Modules -> ModulesRoute(
            padding,
            onOpen = { module -> open(module.screen()) },
            onOpenApp = { item -> item.openWith(open) },
            onPro = { open(Screen.Pro) },
            onSearch = { open(Screen.Search) },
            opensInApp = { it.screen() != null },
        )
        Screen.Activity -> ActivityRoute(padding, back, onTransfers = { open(Screen.Monitor) }, onEvents = { open(Screen.Logs) })
        Screen.Settings -> SettingsRoute(padding, back, onOpen = { link -> open(link.screen()) }, onAccounts = onAccounts)
        Screen.Storage -> StorageRoute(padding, back)
        Screen.Files -> FilesRoute(padding, back)
        Screen.Monitor -> MonitorRoute(padding, back)
        Screen.Network -> NetworkRoute(padding, back, onPackages = { open(Screen.Packages) })
        // QuickConnect's page is the Network screen's QuickConnect section, opened on its own.
        Screen.QuickConnect -> NetworkRoute(padding, back, onPackages = { open(Screen.Packages) }, openSection = NetworkSection.QuickConnect)
        Screen.Notifications -> NotificationsRoute(padding, back)
        Screen.Docker -> DockerRoute(padding, back, onPackages = { open(Screen.Packages) })
        Screen.Downloads -> DownloadsRoute(padding, back, onPackages = { open(Screen.Packages) })
        Screen.Packages -> PackagesRoute(padding, back, onOpen = { item -> item.openWith(open) }, canOpen = { it.screen() != null })
        Screen.Logs -> LogsRoute(padding, back)
        Screen.Tasks -> TasksRoute(padding, back)
        Screen.Terminal -> TerminalRoute(padding, back)
        Screen.Backup -> BackupRoute(padding, back, onPackages = { open(Screen.Packages) })
        Screen.Users -> UsersRoute(padding, back)
        // Security Advisor's scan is on the page itself; the firewall row opens the Network page, where the firewall is.
        Screen.Security -> SecurityRoute(padding, back, onOpenFirewall = { open(Screen.Network) })
        Screen.Personal -> PersonalRoute(padding, back)
        Screen.Pro -> ProRoute(padding, back)
        Screen.Search -> SearchRoute(
            padding,
            back,
            onOpenPlace = { place -> place.screen()?.let(open) ?: onAccounts() },
            onOpenApp = { item -> item.openWith(open) },
            opensInApp = { it.screen() != null },
        )
        Screen.Antivirus -> AntivirusRoute(padding, back, onPackages = { open(Screen.Packages) })
        // VPN Server's page is the Network screen's VPN section, opened on its own.
        Screen.Vpn -> NetworkRoute(padding, back, onPackages = { open(Screen.Packages) }, openSection = NetworkSection.Vpn)
        Screen.StorageAnalyzer -> StorageAnalyzerRoute(padding, back, onPackages = { open(Screen.Packages) })
        Screen.UniversalSearch -> UniversalSearchRoute(padding, back, onPackages = { open(Screen.Packages) })
        Screen.Dhcp -> DhcpServerRoute(padding, back, onPackages = { open(Screen.Packages) })
        Screen.Dns -> {
            DnsServerRoute(
                padding,
                back,
                onPackages = { open(Screen.Packages) },
            )
        }
        Screen.Photos -> PhotosRoute(padding, back, onPackages = { open(Screen.Packages) })
        Screen.Smb -> SmbRoute(padding, back)
    }
}

/** The package a screen reads, or null for screens of DSM itself. */
private val Screen.feature: PackageFeature?
    get() = when (this) {
        Screen.Backup -> PackageFeature.Backup
        Screen.Docker -> PackageFeature.Docker
        Screen.Downloads -> PackageFeature.Downloads
        Screen.Antivirus -> PackageFeature.Antivirus
        Screen.Vpn -> PackageFeature.Vpn
        Screen.StorageAnalyzer -> PackageFeature.StorageAnalyzer
        Screen.UniversalSearch -> PackageFeature.UniversalSearch
        Screen.Dhcp -> PackageFeature.Dhcp
        Screen.Dns -> PackageFeature.Dns
        Screen.Photos -> PackageFeature.Photos
        else -> null
    }

/** Whether this NAS has what the screen reads: a screen of a package shows only with it installed. */
internal fun Screen.availableWith(packages: List<NasPackage>?): Boolean = feature?.let { packages.has(it) } ?: true

private fun SettingsLink.screen(): Screen = when (this) {
    SettingsLink.Personal -> Screen.Personal
    SettingsLink.Notifications -> Screen.Notifications
    SettingsLink.Network -> Screen.Network
    SettingsLink.Security -> Screen.Security
    SettingsLink.Users -> Screen.Users
    SettingsLink.Terminal -> Screen.Terminal
    SettingsLink.Pro -> Screen.Pro
}

private fun QuickAction.screen(): Screen = when (this) {
    QuickAction.Files -> Screen.Files
    QuickAction.Docker -> Screen.Docker
    QuickAction.Backup -> Screen.Backup
    QuickAction.Storage -> Screen.Storage
    QuickAction.Security -> Screen.Security
    QuickAction.Packages -> Screen.Packages
    QuickAction.Downloads -> Screen.Downloads
    QuickAction.Logs -> Screen.Logs
    QuickAction.Tasks -> Screen.Tasks
    QuickAction.Terminal -> Screen.Terminal
    QuickAction.Network -> Screen.Network
    QuickAction.Users -> Screen.Users
    QuickAction.More -> Screen.Modules
}

/** The screen a search result opens; null for the NAS accounts, which open over the app. */
private fun SearchPlace.screen(): Screen? = when (this) {
    SearchPlace.Files -> Screen.Files
    SearchPlace.Storage -> Screen.Storage
    SearchPlace.Security -> Screen.Security
    SearchPlace.Network -> Screen.Network
    SearchPlace.Backups -> Screen.Backup
    SearchPlace.Packages -> Screen.Packages
    SearchPlace.Users -> Screen.Users
    SearchPlace.Tasks -> Screen.Tasks
    SearchPlace.Logs -> Screen.Logs
    SearchPlace.Terminal -> Screen.Terminal
    SearchPlace.Monitor -> Screen.Monitor
    SearchPlace.Activity -> Screen.Activity
    SearchPlace.Notifications -> Screen.Notifications
    SearchPlace.Docker -> Screen.Docker
    SearchPlace.Downloads -> Screen.Downloads
    SearchPlace.Settings -> Screen.Settings
    SearchPlace.Accounts -> null
}

private fun NasModule.screen(): Screen = when (this) {
    NasModule.Files -> Screen.Files
    NasModule.Storage -> Screen.Storage
    NasModule.Security -> Screen.Security
    NasModule.Network -> Screen.Network
    NasModule.Backups -> Screen.Backup
    NasModule.Packages -> Screen.Packages
    NasModule.Users -> Screen.Users
    NasModule.Tasks -> Screen.Tasks
    NasModule.Logs -> Screen.Logs
    NasModule.Terminal -> Screen.Terminal
}
