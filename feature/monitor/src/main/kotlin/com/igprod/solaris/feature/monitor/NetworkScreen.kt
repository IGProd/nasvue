package com.igprod.solaris.feature.monitor

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GlassDefaults
import com.igprod.solaris.core.designsystem.component.GlassSurface
import com.igprod.solaris.core.designsystem.component.GradientButton
import com.igprod.solaris.core.designsystem.component.HeroArt
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LinkRow
import com.igprod.solaris.core.designsystem.component.ListRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowChevron
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.ScreenMargin
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SkeletonButton
import com.igprod.solaris.core.designsystem.component.SolarisFab
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.StatusPill
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.layout.centreAt
import com.igprod.solaris.core.designsystem.layout.placeBaseline
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.ProxyRule
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.DdnsRecord
import com.igprod.solaris.core.model.NasNetwork
import com.igprod.solaris.core.model.NetInterface
import com.igprod.solaris.core.model.VpnConnection
import com.igprod.solaris.core.model.VpnKind
import com.igprod.solaris.core.model.VpnProtocol
import com.igprod.solaris.core.pro.rememberProGate
import com.igprod.solaris.core.designsystem.R as DesignR

/** The lists behind the rows of the page; the other rows open DSM, where their settings are changed. */
enum class NetworkSection(@StringRes val title: Int) {
    Interfaces(R.string.network_interfaces),
    QuickConnect(R.string.network_quickconnect),
    Firewall(R.string.network_firewall),
    Proxy(R.string.network_proxy),
    Ddns(R.string.network_ddns),
    Vpn(R.string.network_vpn),
}

/*
 * Geometry of the reference (sheet 2, second phone), from the bottom of the top bar: a 210 dp hero
 * (tick centred at 228.2, 54.7; status baselines 105, 131.5 and 148.5 from 209.5 dp in), two 91 dp
 * link tiles 9 dp apart, then one 59 dp card per row 18 dp lower and 2 dp apart. Tile: icon centred
 * at 36.8, 44.5; text from 70 dp on baselines 30, 51 and 70. Row: icon centred 44 dp in, text from
 * 91 dp on baselines 24.3 and 43.9, chevron 21.25 dp from the end. Icon boxes are the art plus its
 * clear margin, sized so the drawn icon matches the reference.
 */
private val TileHeight = 91.dp
private val TileGap = 9.dp
private val RowsTop = 18.dp
private val RowHeight = 59.dp
private val RowGap = 2.dp

private class Art(@DrawableRes val id: Int, val width: Dp, val height: Dp)

/**
 * @param onPackages opens Package Center, where VPN Server is installed or started.
 */
@Composable
fun NetworkRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    /** Opens on this section alone, as a package's own page (VPN Server, QuickConnect): its Back leaves the screen. */
    openSection: NetworkSection? = null,
    viewModel: NetworkViewModel = viewModel(factory = NetworkViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    NetworkScreen(state, contentPadding, onBack, onPackages, viewModel, modifier, openSection)
}

@Composable
internal fun NetworkScreen(
    state: NetworkUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: NetworkViewModel,
    modifier: Modifier = Modifier,
    openSection: NetworkSection? = null,
) {
    var section by rememberSaveable { mutableStateOf(openSection) }
    var disconnecting by remember { mutableStateOf<VpnConnection?>(null) }
    var switching by remember { mutableStateOf<NetworkSwitch?>(null) }
    var deletingDdns by remember { mutableStateOf<DdnsRecord?>(null) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var applyingProfile by remember { mutableStateOf<String?>(null) }
    var deletingProxy by remember { mutableStateOf<ProxyRule?>(null) }
    BackHandler(enabled = section != null && openSection == null) { section = null }
    state.ddnsEditor?.let { editing ->
        // The form takes the page; Back closes it before the section behind it.
        BackHandler { viewModel.closeDdnsEditor() }
        DdnsEditorPage(editing, contentPadding, onSave = viewModel::saveDdns, onClose = viewModel::closeDdnsEditor, modifier = modifier)
        return
    }
    state.proxyEditor?.let { editing ->
        BackHandler { viewModel.closeProxyEditor() }
        ProxyEditorPage(editing, contentPadding, onSave = viewModel::saveProxyRule, onClose = viewModel::closeProxyEditor, modifier = modifier)
        return
    }
    state.firewallEditor?.let { editing ->
        // The editor handles Back itself: it asks before it drops changes.
        FirewallEditorPage(
            editing,
            interfaces = state.network?.interfaces.orEmpty(),
            applies = viewModel.appliesOnSave(editing),
            profiles = state.firewallProfiles.orEmpty(),
            inUse = state.network?.firewallProfile?.ifEmpty { null } ?: "default",
            contentPadding = contentPadding,
            viewModel = viewModel,
            modifier = modifier,
        )
        return
    }
    val network = state.network
    // The firewall editor is Nasvue Pro (docs/PRO.md); the switch and the profiles stay free.
    val proGate = rememberProGate()
    val menu = listOf(
        MenuChoice(stringResource(R.string.network_refresh)) { viewModel.load() },
    )

    Box(modifier.fillMaxSize()) {
        val shown = section
        if (shown == null || network == null) {
            SolarisPage(stringResource(R.string.network_title), onBack, contentPadding = contentPadding, menu = menu) {
                when {
                    network != null -> Overview(network, state.working, onOpen = { section = it })
                    state.loading -> LoadingRows(stringResource(R.string.network_loading))
                    else -> MessageCard(
                        failureText(state.failure ?: Failure.Unknown),
                        action = stringResource(DesignR.string.action_retry),
                        onAction = viewModel::load,
                    )
                }
            }
        } else {
            SolarisPage(
                stringResource(shown.title),
                onBack = { if (openSection != null) onBack() else section = null },
                contentPadding = contentPadding,
                menu = menu,
                floating = {
                    // A section's list grows from the round + button, where Users and Files keep theirs.
                    val add: Pair<Int, () -> Unit>? = when (shown) {
                        NetworkSection.Proxy -> state.proxyRules?.let { R.string.network_proxy_add to { viewModel.openProxyEditor(null) } }
                        NetworkSection.Firewall -> R.string.network_firewall_new_profile to { proGate { viewModel.openFirewallEditor(null) } }
                        NetworkSection.Ddns -> network.ddns?.let { R.string.network_ddns_add to { viewModel.openDdnsEditor(null) } }
                        else -> null
                    }
                    add?.let { (label, onClick) ->
                        SolarisFab(
                            onClick = onClick,
                            label = stringResource(label),
                            modifier = Modifier.align(Alignment.BottomEnd).offset(x = -(53.8.dp - 32.dp), y = -(119.dp - 32.dp)),
                        )
                    }
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (shown) {
                        NetworkSection.Interfaces -> Interfaces(network)
                        NetworkSection.QuickConnect -> QuickConnect(
                            network,
                            busy = NetworkViewModel.QUICKCONNECT_KEY in state.working,
                            onSwitch = { switching = it },
                            onRename = { renaming = it },
                        )
                        NetworkSection.Proxy -> {
                            LaunchedEffect(Unit) { viewModel.loadProxyRules() }
                            Proxy(
                                state.proxyRules,
                                state.working,
                                onEdit = viewModel::openProxyEditor,
                                onDelete = { deletingProxy = it },
                            )
                        }
                        NetworkSection.Firewall -> {
                            LaunchedEffect(Unit) { viewModel.loadFirewallProfiles() }
                            Firewall(
                                network,
                                busy = NetworkViewModel.FIREWALL_KEY in state.working,
                                profiles = state.firewallProfiles,
                                working = state.working,
                                onSwitch = { switching = it },
                                onProfile = { applyingProfile = it },
                                onEdit = { name -> proGate { viewModel.openFirewallEditor(name) } },
                            )
                        }
                        NetworkSection.Ddns -> Ddns(
                            network,
                            state.working,
                            onUpdate = viewModel::updateDdns,
                            onEdit = viewModel::openDdnsEditor,
                            onDelete = { deletingDdns = it },
                        )
                        NetworkSection.Vpn -> Vpn(network, state.working, onPackages, onDisconnect = { disconnecting = it })
                    }
                }
                Spacer(Modifier.height(120.dp))
            }
        }
        NoticeBar(
            state.notice?.let { notice ->
                notice.failure?.let { stringResource(notice.text, notice.subject, failureText(it)) } ?: stringResource(notice.text, notice.subject)
            },
            viewModel::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    disconnecting?.let { connection ->
        ConfirmDialog(
            title = stringResource(R.string.network_vpn_disconnect_title, connection.user),
            body = stringResource(R.string.network_vpn_disconnect_body),
            confirm = stringResource(R.string.network_vpn_disconnect),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.disconnect(connection)
                disconnecting = null
            },
            onDismiss = { disconnecting = null },
            danger = true,
        )
    }
    deletingDdns?.let { record ->
        ConfirmDialog(
            title = stringResource(R.string.network_ddns_delete_title, record.host),
            body = stringResource(R.string.network_ddns_delete_body),
            confirm = stringResource(R.string.network_ddns_delete),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.deleteDdns(record)
                deletingDdns = null
            },
            onDismiss = { deletingDdns = null },
            danger = true,
        )
    }
    deletingProxy?.let { rule ->
        ConfirmDialog(
            title = stringResource(R.string.network_proxy_delete_title, rule.sourceHost),
            body = stringResource(R.string.network_proxy_delete_body, rule.source, rule.target),
            confirm = stringResource(R.string.network_proxy_delete),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.deleteProxyRule(rule)
                deletingProxy = null
            },
            onDismiss = { deletingProxy = null },
            danger = true,
        )
    }
    applyingProfile?.let { profile ->
        ConfirmDialog(
            title = stringResource(R.string.network_firewall_apply_title, profile),
            body = stringResource(R.string.network_firewall_apply_body),
            confirm = stringResource(R.string.network_firewall_apply),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.applyFirewallProfile(profile)
                applyingProfile = null
            },
            onDismiss = { applyingProfile = null },
            danger = true,
        )
    }
    renaming?.let { id ->
        ConfirmDialog(
            title = stringResource(R.string.network_quickconnect_id_title, id),
            body = stringResource(R.string.network_quickconnect_id_body, network?.quickConnectId.orEmpty()),
            confirm = stringResource(R.string.network_quickconnect_change_id),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.renameQuickConnect(id)
                renaming = null
            },
            onDismiss = { renaming = null },
            danger = true,
        )
    }
    switching?.let { change ->
        val subject = if (change.firewall) network?.firewallProfile?.ifEmpty { null } ?: "default" else network?.quickConnectId.orEmpty()
        ConfirmDialog(
            title = stringResource(change.title),
            body = stringResource(change.body, subject),
            confirm = stringResource(if (change.on) R.string.network_turn_on else R.string.network_turn_off),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                if (change.firewall) viewModel.setFirewall(change.on) else viewModel.setQuickConnect(change.on)
                switching = null
            },
            onDismiss = { switching = null },
            danger = !change.on,
        )
    }
}

/** A change of QuickConnect or the firewall, asked first: either can cut devices off the NAS. */
private enum class NetworkSwitch(@StringRes val title: Int, @StringRes val body: Int, val on: Boolean, val firewall: Boolean) {
    QuickConnectOn(R.string.network_quickconnect_on_title, R.string.network_quickconnect_on_body, on = true, firewall = false),
    QuickConnectOff(R.string.network_quickconnect_off_title, R.string.network_quickconnect_off_body, on = false, firewall = false),
    FirewallOn(R.string.network_firewall_on_title, R.string.network_firewall_on_body, on = true, firewall = true),
    FirewallOff(R.string.network_firewall_off_title, R.string.network_firewall_off_body, on = false, firewall = true),
}

/**
 * The state of the link in one card, all drawn by the page (no hero picture, as on Storage): the
 * network glyph in a disc of the state's colour with its mark, the state and one line about it.
 */
@Composable
private fun Summary(connected: Boolean) {
    val colour = if (connected) SolarisColors.Healthy else SolarisColors.BadgeRed
    GlassCard(Modifier.padding(horizontal = ScreenMargin)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(92.dp)) {
                Box(Modifier.fillMaxSize().clip(CircleShape).background(colour.copy(alpha = 0.12f)))
                ArtIcon(DesignR.drawable.sol_ic_network, 52.dp, Modifier.align(Alignment.Center))
                ArtIcon(
                    if (connected) DesignR.drawable.sol_ic_check_green else DesignR.drawable.sol_ic_warning,
                    28.dp,
                    Modifier.align(Alignment.BottomEnd),
                )
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(if (connected) R.string.network_connected else R.string.network_disconnected),
                    style = SolarisType.StatusTitleCompact,
                    color = SolarisColors.Ink,
                    maxLines = 1,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(if (connected) R.string.network_healthy_body else R.string.network_down_body).replace('\n', ' '),
                    style = SolarisType.StatusBodyCompact,
                    color = SolarisColors.InkSecondary,
                )
            }
        }
    }
}

@Composable
private fun Overview(
    network: NasNetwork,
    working: Set<String>,
    onOpen: (NetworkSection) -> Unit,
) {
    val changing = stringResource(R.string.network_changing)
    val separator = stringResource(R.string.network_separator)
    val enabled = stringResource(R.string.network_enabled)
    val disabled = stringResource(R.string.network_disabled)
    val unknown = stringResource(R.string.network_unknown)
    val wired = network.interfaces.filter { !it.wireless && it.type != "pppoe" }
    val wireless = network.interfaces.firstOrNull { it.wireless }
    val fastest = wired.filter { it.connected }.maxByOrNull { it.speedMbps }
    val main = network.interfaces.firstOrNull { it.connected && it.ip.isNotEmpty() }

    Spacer(Modifier.height(6.dp))
    Summary(network.connected)
    Spacer(Modifier.height(12.dp))
    Row(Modifier.padding(horizontal = ScreenMargin), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
        LinkTile(
            Art(DesignR.drawable.sol_ic_lan, 50.8.dp, 47.6.dp),
            stringResource(R.string.network_lan),
            fastest?.let { speedText(it.speedMbps) } ?: "—",
            stringResource(if (fastest != null) R.string.network_connected else R.string.network_disconnected),
            Modifier.weight(1f),
        )
        if (wireless != null) {
            LinkTile(
                Art(DesignR.drawable.sol_ic_wifi, 51.1.dp, 42.6.dp),
                stringResource(R.string.network_wifi),
                wireless.ip.ifEmpty { stringResource(R.string.network_no_address) },
                stringResource(if (wireless.connected) R.string.network_connected else R.string.network_disconnected),
                Modifier.weight(1f),
            )
        } else {
            LinkTile(
                Art(DesignR.drawable.sol_ic_network, 50.dp, 47.dp),
                stringResource(R.string.network_address),
                main?.ip ?: stringResource(R.string.network_no_address),
                main?.let { stringResource(if (it.dhcp) R.string.network_dhcp else R.string.network_manual) }.orEmpty(),
                Modifier.weight(1f),
            )
        }
    }
    Spacer(Modifier.height(RowsTop))
    Column(Modifier.padding(horizontal = ScreenMargin), verticalArrangement = Arrangement.spacedBy(RowGap)) {
        ServiceCard(
            Art(DesignR.drawable.sol_ic_interfaces, 51.7.dp, 48.2.dp),
            stringResource(R.string.network_interfaces),
            listOfNotNull(
                pluralStringResource(R.plurals.network_interface_count, network.interfaces.size, network.interfaces.size),
                fastest?.takeIf { it.speedMbps > 0 }?.let { speedText(it.speedMbps) },
            ).joinToString(separator),
            onClick = { onOpen(NetworkSection.Interfaces) },
        )
        ServiceCard(
            Art(DesignR.drawable.sol_ic_quickconnect, 57.1.dp, 43.6.dp),
            stringResource(R.string.network_quickconnect),
            when {
                NetworkViewModel.QUICKCONNECT_KEY in working -> changing
                network.quickConnect == null -> unknown
                network.quickConnect == true -> listOf(enabled, network.quickConnectId).filter { it.isNotEmpty() }.joinToString(separator)
                else -> disabled
            },
            onClick = { onOpen(NetworkSection.QuickConnect) },
        )
        val ddns = network.ddns
        ServiceCard(
            Art(DesignR.drawable.sol_ic_ddns, 44.4.dp, 45.9.dp),
            stringResource(R.string.network_ddns),
            when {
                ddns == null -> unknown
                ddns.none { it.enabled } -> disabled
                else -> listOf(
                    if (ddns.filter { it.enabled }.all { it.working }) enabled else stringResource(R.string.network_check),
                    ddns.first { it.enabled }.host,
                ).joinToString(separator)
            },
            onClick = { onOpen(NetworkSection.Ddns) },
        )
        val vpn = network.vpn
        ServiceCard(
            Art(DesignR.drawable.sol_ic_security, 39.7.dp, 45.1.dp),
            stringResource(R.string.network_vpn),
            if (vpn == null) {
                stringResource(R.string.network_not_running)
            } else {
                listOf(stringResource(R.string.network_running), pluralStringResource(R.plurals.network_vpn_connected, vpn.size, vpn.size)).joinToString(separator)
            },
            onClick = { onOpen(NetworkSection.Vpn) },
        )
        ServiceCard(
            Art(DesignR.drawable.sol_ic_layers_violet, 47.5.dp, 49.7.dp),
            stringResource(R.string.network_proxy),
            network.proxyRules?.let { pluralStringResource(R.plurals.network_rules, it, it) } ?: unknown,
            onClick = { onOpen(NetworkSection.Proxy) },
        )
        ServiceCard(
            Art(DesignR.drawable.sol_ic_firewall, 47.6.dp, 42.9.dp),
            stringResource(R.string.network_firewall),
            when {
                NetworkViewModel.FIREWALL_KEY in working -> changing
                network.firewall == null -> unknown
                network.firewall == true -> listOf(enabled, network.firewallProfile).filter { it.isNotEmpty() }.joinToString(separator)
                else -> disabled
            },
            onClick = { onOpen(NetworkSection.Firewall) },
        )
    }
    Spacer(Modifier.height(16.dp))
}

/** DSM's rule for a QuickConnect ID: a letter first, then letters, digits or hyphens, not a hyphen last. */
private val QuickConnectIdPattern = Regex("[a-zA-Z][a-zA-Z0-9-]*[a-zA-Z0-9]")
private const val QUICKCONNECT_ID_MAX = 32

/** Why [id] cannot replace [current] as the QuickConnect ID, or null when it can. */
@StringRes
internal fun quickConnectIdProblem(id: String, current: String): Int? = when {
    id == current -> R.string.network_quickconnect_id_same
    id.length > QUICKCONNECT_ID_MAX || !QuickConnectIdPattern.matches(id) -> R.string.network_quickconnect_id_rules
    else -> null
}

/** QuickConnect on or off, and its ID, changed here as in DSM's Control Panel. */
@Composable
private fun QuickConnect(network: NasNetwork, busy: Boolean, onSwitch: (NetworkSwitch) -> Unit, onRename: (String) -> Unit) {
    val on = network.quickConnect
    if (on == null) {
        MessageCard(stringResource(R.string.network_unknown))
        return
    }
    GlassCard {
        ToggleRow(
            stringResource(R.string.network_quickconnect),
            checked = on,
            onCheckedChange = { onSwitch(if (it) NetworkSwitch.QuickConnectOn else NetworkSwitch.QuickConnectOff) },
            busy = busy,
        )
    }
    if (!on) return
    // Keyed on the NAS's ID: once DSM takes a new one, the field shows it.
    var id by rememberSaveable(network.quickConnectId) { mutableStateOf(network.quickConnectId) }
    var problem by rememberSaveable(network.quickConnectId) { mutableStateOf<Int?>(null) }
    val inset = Modifier.padding(horizontal = 10.5.dp)
    SolarisField(
        id,
        {
            id = it
            problem = null
        },
        stringResource(R.string.network_quickconnect_id),
        inset,
        keyboard = KeyboardOptions(autoCorrectEnabled = false),
    )
    Text(
        stringResource(problem ?: R.string.network_quickconnect_id_hint),
        style = SolarisType.ReadingLabel,
        color = if (problem != null) SolarisColors.BadgeRed else SolarisColors.InkSecondary,
        modifier = Modifier.padding(horizontal = 14.dp),
    )
    if (busy) {
        SkeletonButton(inset)
    } else {
        GradientButton(
            stringResource(R.string.network_quickconnect_change_id),
            onClick = {
                val wanted = id.trim()
                problem = quickConnectIdProblem(wanted, network.quickConnectId)
                if (problem == null) onRename(wanted)
            },
            modifier = inset.fillMaxWidth(),
        )
    }
}

internal val ProxyRule.source: String get() = "${if (sourceHttps) "https" else "http"}://$sourceHost:$sourcePort"
internal val ProxyRule.target: String get() = "${if (targetHttps) "https" else "http"}://$targetHost:$targetPort"

/** The reverse proxy rules: a tap changes one, the pill deletes it. Nothing shows until DSM answers. */
@Composable
private fun Proxy(
    rules: List<ProxyRule>?,
    working: Set<String>,
    onEdit: (ProxyRule) -> Unit,
    onDelete: (ProxyRule) -> Unit,
) {
    when {
        rules == null -> Unit
        rules.isEmpty() -> MessageCard(stringResource(R.string.network_proxy_none))
        else -> {
            rules.forEach { rule ->
                val busy = rule.key in working
                ItemCard(
                    art = DesignR.drawable.sol_ic_layers_violet,
                    title = rule.description.ifEmpty { rule.sourceHost },
                    lines = listOf("${rule.source} → ${rule.target}"),
                    status = null,
                    busy = busy,
                    onClick = { if (!busy) onEdit(rule) },
                    pill = if (busy) null else stringResource(R.string.network_proxy_delete) to { onDelete(rule) },
                )
            }
        }
    }
}

/**
 * The firewall on or off and the profile it applies, changed here as on DSM's Firewall page, and the
 * profiles, each opening its rules.
 */
@Composable
private fun Firewall(
    network: NasNetwork,
    busy: Boolean,
    profiles: List<String>?,
    working: Set<String>,
    onSwitch: (NetworkSwitch) -> Unit,
    onProfile: (String) -> Unit,
    onEdit: (String) -> Unit,
) {
    val on = network.firewall
    if (on == null) {
        MessageCard(stringResource(R.string.network_unknown))
        return
    }
    GlassCard {
        ToggleRow(
            stringResource(R.string.network_firewall),
            checked = on,
            onCheckedChange = { onSwitch(if (it) NetworkSwitch.FirewallOn else NetworkSwitch.FirewallOff) },
            busy = busy,
        )
    }
    val current = network.firewallProfile.ifEmpty { "default" }
    if (on) {
        val others = profiles.orEmpty().filter { it != current }
        var choosing by rememberSaveable { mutableStateOf(false) }
        SectionLabel(stringResource(R.string.network_firewall_profile))
        GlassCard {
            LinkRow(current, enabled = !busy && others.isNotEmpty()) { choosing = true }
            if (choosing) {
                DropMenu(
                    choices = profiles.orEmpty().map { name -> MenuChoice(name, selected = name == current) { if (name != current) onProfile(name) } },
                    onDismiss = { choosing = false },
                )
            }
        }
        Text(
            stringResource(R.string.network_firewall_profile_hint),
            style = SolarisType.ReadingLabel,
            color = SolarisColors.InkSecondary,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }
    SectionLabel(stringResource(R.string.network_firewall_profiles))
    profiles?.forEach { name ->
        val line = when {
            name == current && on -> R.string.network_firewall_in_use
            name == current -> R.string.network_firewall_chosen
            else -> R.string.network_firewall_edit_rules
        }
        ItemCard(
            art = DesignR.drawable.sol_ic_firewall,
            title = name,
            lines = listOf(stringResource(line)),
            status = null,
            busy = firewallKey(name) in working,
            onClick = { onEdit(name) },
        )
    }
}

@Composable
private fun Interfaces(network: NasNetwork) {
    if (network.interfaces.isEmpty()) {
        MessageCard(stringResource(R.string.network_interfaces_none))
        return
    }
    val separator = stringResource(R.string.network_separator)
    network.interfaces.forEach { item ->
        ItemCard(
            art = when {
                item.wireless -> DesignR.drawable.sol_ic_wifi
                item.type == "pppoe" -> DesignR.drawable.sol_ic_network
                else -> DesignR.drawable.sol_ic_lan
            },
            title = interfaceName(item),
            lines = listOf(
                listOf(item.ip, item.mask).filter { it.isNotEmpty() }.joinToString(" / ").ifEmpty { stringResource(R.string.network_no_address) },
                listOfNotNull(
                    item.speedMbps.takeIf { it > 0 && item.connected }?.let { speedText(it) },
                    stringResource(if (item.dhcp) R.string.network_dhcp else R.string.network_manual).takeIf { item.ip.isNotEmpty() },
                ).joinToString(separator),
            ),
            status = stringResource(if (item.connected) R.string.network_connected else R.string.network_disconnected) to item.connected,
            busy = false,
            onClick = {},
        )
    }
}

@Composable
private fun Ddns(
    network: NasNetwork,
    working: Set<String>,
    onUpdate: () -> Unit,
    onEdit: (DdnsRecord) -> Unit,
    onDelete: (DdnsRecord) -> Unit,
) {
    val records = network.ddns
    if (!records.isNullOrEmpty()) {
        MessageCard(
            stringResource(if (NetworkViewModel.DDNS_KEY in working) R.string.network_changing else R.string.network_ddns_update_hint),
            action = stringResource(R.string.network_ddns_update),
            onAction = onUpdate,
        )
    }
    when {
        records == null -> MessageCard(stringResource(R.string.network_unknown))
        records.isEmpty() -> MessageCard(stringResource(R.string.network_ddns_none))
        else -> records.forEach { record ->
            ItemCard(
                art = DesignR.drawable.sol_ic_ddns,
                title = record.host,
                lines = listOf(record.provider),
                status = when {
                    !record.enabled -> stringResource(R.string.network_ddns_off) to false
                    record.working -> stringResource(R.string.network_ddns_normal) to true
                    else -> stringResource(R.string.network_check) to false
                },
                busy = record.key in working,
                onClick = { if (record.key !in working) onEdit(record) },
                pill = if (record.key in working) null else stringResource(R.string.network_ddns_delete) to { onDelete(record) },
            )
        }
    }
}

@Composable
private fun Vpn(network: NasNetwork, working: Set<String>, onPackages: (() -> Unit)?, onDisconnect: (VpnConnection) -> Unit) {
    val connections = network.vpn
    network.vpnProtocols?.let { protocols ->
        GlassCard {
            Column {
                protocols.forEachIndexed { index, protocol ->
                    if (index > 0) RowDivider()
                    ProtocolRow(protocol)
                }
            }
        }
        if (connections != null) SectionLabel(stringResource(R.string.network_vpn_connected_title))
    }
    when {
        connections == null -> MessageCard(
            stringResource(R.string.network_vpn_off),
            action = onPackages?.let { stringResource(R.string.network_open_packages) },
            onAction = { onPackages?.invoke() },
        )
        connections.isEmpty() -> MessageCard(stringResource(R.string.network_vpn_none))
        else -> {
            val separator = stringResource(R.string.network_separator)
            connections.forEach { connection ->
                val busy = connection.key in working
                ItemCard(
                    art = DesignR.drawable.sol_ic_security,
                    title = connection.user,
                    lines = listOf(
                        listOf(connection.protocol, connection.from).filter { it.isNotEmpty() }.joinToString(separator),
                        listOfNotNull(
                            connection.address.ifEmpty { null },
                            connection.seconds?.let { stringResource(R.string.network_vpn_for, DateUtils.formatElapsedTime(it)) },
                        ).joinToString(separator),
                    ),
                    status = null,
                    busy = busy,
                    onClick = {},
                    pill = if (busy) null else stringResource(R.string.network_vpn_disconnect) to { onDisconnect(connection) },
                )
            }
        }
    }
}

/** DSM's names for interfaces: eth0 is LAN 1, bond0 Bond 1. */
@Composable
internal fun interfaceName(item: NetInterface): String {
    val number = item.name.takeLastWhile { it.isDigit() }.toIntOrNull()
    return when {
        item.wireless -> stringResource(R.string.network_wifi)
        item.type == "pppoe" || item.name == "pppoe" -> stringResource(R.string.network_pppoe)
        number != null && "bond" in item.name -> stringResource(R.string.network_bond_name, number + 1)
        number != null && "eth" in item.name -> stringResource(R.string.network_lan_name, number + 1)
        else -> item.name
    }
}

@Composable
private fun speedText(mbps: Int): String =
    if (mbps >= 1_000) {
        val gbps = mbps / 1_000.0
        stringResource(R.string.network_speed_gbps, if (gbps % 1.0 == 0.0) gbps.toInt().toString() else String.format(LocalLocale.current.platformLocale, "%.1f", gbps))
    } else {
        stringResource(R.string.network_speed_mbps, mbps)
    }

/** One protocol of VPN Server: its name, its clients and address range when on, and whether it runs. */
@Composable
private fun ProtocolRow(protocol: VpnProtocol) {
    val separator = stringResource(R.string.network_separator)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                when (protocol.kind) {
                    VpnKind.OpenVPN -> "OpenVPN"
                    VpnKind.L2TP -> "L2TP/IPsec"
                    VpnKind.PPTP -> "PPTP"
                },
                style = SolarisType.RowTitleSmall,
                color = SolarisColors.Ink,
            )
            if (protocol.enabled) {
                Text(
                    listOf(protocol.range, pluralStringResource(R.plurals.network_vpn_clients, protocol.clients, protocol.clients))
                        .filter { it.isNotEmpty() }
                        .joinToString(separator),
                    style = SolarisType.CardLine,
                    color = SolarisColors.InkSecondary,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        when {
            protocol.running -> StatusPill(stringResource(R.string.network_vpn_protocol_running), positive = true)
            protocol.enabled -> StatusPill(stringResource(R.string.network_vpn_protocol_failed), positive = false)
            else -> Text(stringResource(R.string.network_vpn_protocol_off), style = SolarisType.CardLine, color = SolarisColors.InkMuted)
        }
    }
}

/** LAN and Wi-Fi: icon on the left, name, speed or standard, then a smaller detail that shrinks to fit. */
@Composable
private fun LinkTile(art: Art, title: String, value: String, detail: String, modifier: Modifier = Modifier) {
    GlassSurface(modifier.height(TileHeight), fill = GlassDefaults.PaleFill) {
        ArtIcon(art.id, art.width, Modifier.centreAt(36.8.dp, 44.5.dp), height = art.height)
        Text(title, style = SolarisType.TileTitle, color = SolarisColors.Ink, maxLines = 1, modifier = Modifier.padding(end = 8.dp).placeBaseline(x = 70.dp, baseline = 30.dp))
        Text(value, style = SolarisType.TileValue, color = SolarisColors.InkSecondary, maxLines = 1, modifier = Modifier.padding(end = 8.dp).placeBaseline(x = 70.dp, baseline = 51.dp))
        Text(
            detail,
            style = SolarisType.TileMeta,
            color = SolarisColors.InkSecondary,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = SolarisType.TileMeta.fontSize, stepSize = 0.2.sp),
            modifier = Modifier.padding(end = 8.dp).placeBaseline(x = 70.dp, baseline = 70.dp),
        )
    }
}

/** One network service per card: art, name and state, chevron. */
@Composable
private fun ServiceCard(art: Art, title: String, detail: String, onClick: () -> Unit) {
    GlassSurface(
        Modifier.fillMaxWidth().height(RowHeight),
        shape = RoundedCornerShape(16.dp),
        fill = GlassDefaults.PaleFill,
        shadowRadius = 8.dp,
        shadowOffset = 3.dp,
        shadowAlpha = 0.18f,
    ) {
        ListRow(
            title = title,
            subtitle = AnnotatedString(detail),
            height = RowHeight,
            leadingCentreX = 44.dp,
            textStart = 91.dp,
            titleBaseline = 24.3.dp,
            subtitleBaseline = 43.9.dp,
            titleStyle = SolarisType.RowTitleSmall,
            subtitleStyle = SolarisType.RowBodySmall,
            trailingCentreFromEnd = 21.25.dp,
            onClick = onClick,
            leading = { ArtIcon(art.id, art.width, height = art.height) },
            trailing = { RowChevron(Modifier.size(8.5.dp, 15.dp)) },
        )
    }
}
