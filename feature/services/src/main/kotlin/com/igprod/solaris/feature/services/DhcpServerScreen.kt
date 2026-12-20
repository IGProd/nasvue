package com.igprod.solaris.feature.services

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.DhcpInterface
import com.igprod.solaris.core.model.DhcpSubnet
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.designsystem.R as DesignR

@Composable
fun DhcpServerRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    viewModel: DhcpServerViewModel = viewModel(factory = DhcpServerViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    DhcpServerScreen(state, contentPadding, onBack, onPackages, viewModel, modifier)
}

/** What the owner is asked before it happens. */
private sealed interface DhcpAsk {
    data class Switch(val item: DhcpInterface, val name: String, val enabled: Boolean) : DhcpAsk
    data class Clear(val device: DhcpDevice, val name: String) : DhcpAsk
}

@Composable
internal fun DhcpServerScreen(
    state: DhcpServerUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: DhcpServerViewModel,
    modifier: Modifier = Modifier,
) {
    var asking by remember { mutableStateOf<DhcpAsk?>(null) }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            stringResource(R.string.dhcp_title),
            onBack = onBack,
            contentPadding = contentPadding,
            menu = listOf(
                MenuChoice(stringResource(R.string.page_refresh)) { viewModel.load() },
            ),
        ) {
            val interfaces = state.interfaces
            when {
                interfaces == null && state.failure == Failure.Missing -> MessageCard(
                    stringResource(R.string.dhcp_missing),
                    action = onPackages?.let { stringResource(R.string.page_open_packages) },
                    onAction = { onPackages?.invoke() },
                )
                interfaces == null && !state.loading && state.failure != null ->
                    MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                interfaces == null -> LoadingRows(stringResource(R.string.dhcp_loading))
                interfaces.isEmpty() -> MessageCard(stringResource(R.string.dhcp_none))
                else -> interfaces.forEach { item ->
                    Interface(item, state.working, onAsk = { asking = it })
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

    when (val ask = asking) {
        is DhcpAsk.Switch -> ConfirmDialog(
            title = stringResource(if (ask.enabled) R.string.dhcp_start_title else R.string.dhcp_stop_title, ask.name),
            body = stringResource(if (ask.enabled) R.string.dhcp_start_body else R.string.dhcp_stop_body),
            confirm = stringResource(if (ask.enabled) R.string.dhcp_start else R.string.dhcp_stop),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.setEnabled(ask.item, ask.name, ask.enabled)
                asking = null
            },
            onDismiss = { asking = null },
            danger = !ask.enabled,
        )
        is DhcpAsk.Clear -> ConfirmDialog(
            title = stringResource(R.string.dhcp_clear_title, ask.name),
            body = stringResource(R.string.dhcp_clear_body),
            confirm = stringResource(R.string.dhcp_clear),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.clearLease(ask.device, ask.name)
                asking = null
            },
            onDismiss = { asking = null },
            danger = true,
        )
        null -> Unit
    }
}

/** One interface: its server with its ranges and DNS, then the devices it lent an address to or keeps one for. */
@Composable
private fun Interface(item: DhcpInterface, working: Set<String>, onAsk: (DhcpAsk) -> Unit) {
    val name = interfaceName(item.ifname)
    val separator = stringResource(R.string.page_separator)
    val busy = "if:${item.ifname}" in working
    ItemCard(
        art = DesignR.drawable.sol_ic_lan,
        title = name,
        lines = item.subnets.flatMap { subnetLines(it, separator) } + listOfNotNull(dnsLine(item)) +
            listOfNotNull(stringResource(R.string.dhcp_no_range).takeIf { item.subnets.isEmpty() }),
        status = if (item.enabled) stringResource(R.string.dhcp_on) to true else stringResource(R.string.dhcp_off) to false,
        busy = busy,
        onClick = {},
        // DSM turns a server on only once it has a range.
        pill = when {
            busy || item.subnets.isEmpty() -> null
            item.enabled -> stringResource(R.string.dhcp_stop) to { onAsk(DhcpAsk.Switch(item, name, false)) }
            else -> stringResource(R.string.dhcp_start) to { onAsk(DhcpAsk.Switch(item, name, true)) }
        },
        maxLines = 2,
    )
    val devices = item.devices
    if (devices.isEmpty()) {
        Spacer(Modifier.height(10.dp))
        return
    }
    SectionLabel(pluralStringResource(R.plurals.dhcp_devices, devices.size, devices.size, name))
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        devices.forEach { device ->
            val title = device.hostname.ifBlank { stringResource(R.string.dhcp_unknown_device) }
            val clearing = "lease:${device.mac}" in working
            ItemCard(
                art = DesignR.drawable.sol_ic_network,
                title = title,
                lines = listOfNotNull(
                    listOf(device.ip, device.mac.uppercase()).filter { it.isNotBlank() }.joinToString(separator),
                    expiryLine(device),
                ),
                status = if (device.reserved) stringResource(R.string.dhcp_reserved) to true else null,
                busy = clearing,
                onClick = { if (device.leased && !clearing) onAsk(DhcpAsk.Clear(device, title)) },
            )
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** "192.168.1.100 – 192.168.1.200", then the gateway, the mask and the lease time of the range. */
@Composable
private fun subnetLines(subnet: DhcpSubnet, separator: String): List<String> = listOf(
    stringResource(R.string.dhcp_range, subnet.start, subnet.end) + if (subnet.active) "" else separator + stringResource(R.string.dhcp_range_off),
    listOfNotNull(
        subnet.gateway.takeIf { it.isNotBlank() }?.let { stringResource(R.string.dhcp_gateway, it) },
        subnet.netmask.takeIf { it.isNotBlank() }?.let { stringResource(R.string.dhcp_netmask, it) },
        subnet.leaseSeconds?.let { stringResource(R.string.dhcp_lease, leaseText(it)) },
    ).joinToString(separator),
).filter { it.isNotBlank() }

@Composable
private fun dnsLine(item: DhcpInterface): String? {
    val servers = listOf(item.primaryDns, item.secondaryDns).filter { it.isNotBlank() }
    return if (servers.isEmpty()) null else stringResource(R.string.dhcp_dns, servers.joinToString(", "))
}

/**
 * When the lease of [device] ends. The client list gives "unlimited", "expired", or the time left as
 * "days,hours,minutes"; a value in another shape shows nothing rather than raw text.
 */
@Composable
private fun expiryLine(device: DhcpDevice): String? {
    if (!device.leased) return stringResource(R.string.dhcp_not_connected)
    val expire = device.expires.trim()
    if (expire == "unlimited") return stringResource(R.string.dhcp_lease_unlimited)
    if (expire == "expired") return stringResource(R.string.dhcp_lease_expired)
    val left = expire.split(",").map { it.trim().toIntOrNull() }
    if (left.size != 3 || left.any { it == null || it < 0 }) return null
    val (days, hours, minutes) = left.map { it ?: 0 }
    // The two largest units are enough: "2 days 5 hours".
    val units = listOfNotNull(
        days.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.dhcp_days, it, it) },
        hours.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.dhcp_hours, it, it) },
        minutes.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.dhcp_minutes, it, it) },
    ).take(2).ifEmpty { listOf(pluralStringResource(R.plurals.dhcp_minutes, 1, 1)) }
    return stringResource(R.string.dhcp_expires, units.joinToString(" "))
}

/** A lease time in the largest whole unit: "1 day", "12 hours", "30 minutes". */
@Composable
private fun leaseText(seconds: Long): String = when {
    seconds % DAY == 0L -> (seconds / DAY).toInt().let { pluralStringResource(R.plurals.dhcp_days, it, it) }
    seconds % HOUR == 0L -> (seconds / HOUR).toInt().let { pluralStringResource(R.plurals.dhcp_hours, it, it) }
    seconds % MINUTE == 0L -> (seconds / MINUTE).toInt().let { pluralStringResource(R.plurals.dhcp_minutes, it, it) }
    else -> pluralStringResource(R.plurals.dhcp_seconds, seconds.toInt(), seconds.toInt())
}

private const val MINUTE = 60L
private const val HOUR = 3_600L
private const val DAY = 86_400L

/** DSM's names for its interfaces: eth0 is "LAN 1", bond0 "Bond 1", the same with Open vSwitch. */
@Composable
internal fun interfaceName(ifname: String): String {
    val bare = ifname.removePrefix("ovs_")
    val number = bare.dropWhile { !it.isDigit() }.toIntOrNull()
    return when {
        number != null && bare.startsWith("eth") -> stringResource(R.string.dhcp_lan, number + 1)
        number != null && bare.startsWith("bond") -> stringResource(R.string.dhcp_bond, number + 1)
        else -> ifname
    }
}
