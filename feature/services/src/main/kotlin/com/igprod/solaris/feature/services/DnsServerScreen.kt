package com.igprod.solaris.feature.services

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.DnsRecord
import com.igprod.solaris.core.model.DnsServer
import com.igprod.solaris.core.model.DnsZone
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.designsystem.R as DesignR

@Composable
fun DnsServerRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onPackages: (() -> Unit)? = null,
    viewModel: DnsServerViewModel = viewModel(factory = DnsServerViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    DnsServerScreen(state, contentPadding, onBack, onPackages, viewModel, modifier)
}

/** What the owner is asked before it happens. */
private sealed interface DnsAsk {
    data class Resolution(val enabled: Boolean) : DnsAsk
    data class Zone(val zone: DnsZone, val name: String, val enabled: Boolean) : DnsAsk
    data class Delete(val zone: DnsZone, val record: DnsRecord) : DnsAsk
}

@Composable
internal fun DnsServerScreen(
    state: DnsServerUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onPackages: (() -> Unit)?,
    viewModel: DnsServerViewModel,
    modifier: Modifier = Modifier,
) {
    var asking by remember { mutableStateOf<DnsAsk?>(null) }
    val server = state.server
    val open = state.zone?.let { name -> server?.zones?.firstOrNull { it.name == name } }
    BackHandler(enabled = state.zone != null) { viewModel.close() }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            open?.let { zoneName(it) } ?: stringResource(R.string.dns_title),
            onBack = { if (state.zone != null) viewModel.close() else onBack() },
            contentPadding = contentPadding,
            menu = listOf(
                MenuChoice(stringResource(R.string.page_refresh)) { viewModel.load() },
            ),
        ) {
            when {
                server == null && state.failure == Failure.Missing -> MessageCard(
                    stringResource(R.string.dns_missing),
                    action = onPackages?.let { stringResource(R.string.page_open_packages) },
                    onAction = { onPackages?.invoke() },
                )
                server == null && !state.loading && state.failure != null ->
                    MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                server == null -> LoadingRows(stringResource(R.string.dns_loading))
                open != null -> Records(open, state, onAsk = { asking = it }, onRetry = { viewModel.open(open) })
                else -> Zones(server, state.working, onOpen = viewModel::open, onAsk = { asking = it })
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
        is DnsAsk.Resolution -> ConfirmDialog(
            title = stringResource(if (ask.enabled) R.string.dns_resolution_on_title else R.string.dns_resolution_off_title),
            body = stringResource(if (ask.enabled) R.string.dns_resolution_on_body else R.string.dns_resolution_off_body),
            confirm = stringResource(if (ask.enabled) R.string.dns_turn_on else R.string.dns_turn_off),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.setResolution(ask.enabled)
                asking = null
            },
            onDismiss = { asking = null },
            danger = !ask.enabled,
        )
        is DnsAsk.Zone -> ConfirmDialog(
            title = stringResource(if (ask.enabled) R.string.dns_zone_on_title else R.string.dns_zone_off_title, ask.name),
            body = stringResource(if (ask.enabled) R.string.dns_zone_on_body else R.string.dns_zone_off_body),
            confirm = stringResource(if (ask.enabled) R.string.dns_turn_on else R.string.dns_turn_off),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.setZone(ask.zone, ask.enabled)
                asking = null
            },
            onDismiss = { asking = null },
            danger = !ask.enabled,
        )
        is DnsAsk.Delete -> ConfirmDialog(
            title = stringResource(R.string.dns_delete_title, ask.record.type, ownerName(ask.record)),
            body = stringResource(R.string.dns_delete_body),
            confirm = stringResource(R.string.dns_delete),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.delete(ask.zone, ask.record)
                asking = null
            },
            onDismiss = { asking = null },
            danger = true,
        )
        null -> Unit
    }
}

/** The resolution service's switch, then every zone with its kind and its switch. */
@Composable
private fun Zones(server: DnsServer, working: Set<String>, onOpen: (DnsZone) -> Unit, onAsk: (DnsAsk) -> Unit) {
    server.resolution?.let { on ->
        GlassCard {
            ToggleRow(
                stringResource(R.string.dns_resolution),
                checked = on,
                onCheckedChange = { onAsk(DnsAsk.Resolution(it)) },
                body = if (server.forwarding && server.forwarders.isNotEmpty()) {
                    stringResource(R.string.dns_resolution_forwarders, server.forwarders.joinToString(", "))
                } else {
                    stringResource(R.string.dns_resolution_body)
                },
                busy = DnsServerViewModel.RESOLUTION in working,
            )
        }
    }
    SectionLabel(pluralStringResource(R.plurals.dns_zones, server.zones.size, server.zones.size))
    if (server.zones.isEmpty()) {
        MessageCard(stringResource(R.string.dns_no_zones))
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        server.zones.forEach { zone -> ZoneCard(zone, busy = "zone:${zone.name}" in working, onOpen, onAsk) }
    }
}

@Composable
private fun ZoneCard(zone: DnsZone, busy: Boolean, onOpen: (DnsZone) -> Unit, onAsk: (DnsAsk) -> Unit) {
    val name = zoneName(zone)
    val kind = when {
        zone.directory -> stringResource(R.string.dns_zone_directory)
        zone.type == MASTER -> stringResource(R.string.dns_zone_master)
        zone.type == SLAVE -> stringResource(R.string.dns_zone_slave)
        zone.type == FORWARD -> stringResource(R.string.dns_zone_forward)
        else -> zone.type
    }
    val line = listOfNotNull(
        kind,
        stringResource(R.string.dns_zone_reverse).takeIf { zone.domainType == REVERSE },
        stringResource(R.string.dns_zone_read_only).takeIf { zone.readOnly },
    ).filter { it.isNotBlank() }.joinToString(stringResource(R.string.page_separator))
    ItemCard(
        art = DesignR.drawable.sol_ic_ddns,
        title = name,
        lines = listOf(line),
        status = if (zone.enabled) stringResource(R.string.dns_on) to true else stringResource(R.string.dns_off) to false,
        busy = busy,
        // A forward zone sends its questions on and keeps no records.
        onClick = { if (zone.type != FORWARD) onOpen(zone) },
        // DSM turns Active Directory zones on and off only with the domain.
        pill = when {
            busy || zone.directory -> null
            zone.enabled -> stringResource(R.string.dns_turn_off) to { onAsk(DnsAsk.Zone(zone, name, false)) }
            else -> stringResource(R.string.dns_turn_on) to { onAsk(DnsAsk.Zone(zone, name, true)) }
        },
    )
}

/** The records of [zone]. Only a master zone that is not read-only changes them, as in DSM. */
@Composable
private fun Records(zone: DnsZone, state: DnsServerUiState, onAsk: (DnsAsk) -> Unit, onRetry: () -> Unit) {
    val records = state.records
    when {
        records == null && state.recordsFailure != null ->
            MessageCard(failureText(state.recordsFailure), action = stringResource(DesignR.string.action_retry), onAction = onRetry)
        records == null -> LoadingRows(stringResource(R.string.dns_records_loading))
        records.isEmpty() -> MessageCard(stringResource(R.string.dns_no_records))
        else -> {
            val editable = zone.type == MASTER && !zone.readOnly
            SectionLabel(pluralStringResource(R.plurals.dns_records, records.size, records.size))
            GlassCard {
                Column {
                    records.forEachIndexed { i, record ->
                        if (i > 0) RowDivider()
                        // The SOA record belongs to the zone's own settings.
                        val deletable = editable && record.type != "SOA"
                        RecordRow(
                            record,
                            busy = "record:${record.full}" in state.working,
                            onClick = if (deletable) ({ onAsk(DnsAsk.Delete(zone, record)) }) else null,
                        )
                    }
                }
            }
            if (!editable) {
                Text(
                    stringResource(R.string.dns_view_only),
                    style = SolarisType.NoticeTime,
                    color = SolarisColors.InkMuted,
                    modifier = Modifier.padding(start = 6.dp, top = 10.dp),
                )
            }
        }
    }
}

/** One record: its type in a badge, its name and TTL, then its value. */
@Composable
private fun RecordRow(record: DnsRecord, busy: Boolean, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null && !busy) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = 14.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)
            .alpha(if (busy) 0.5f else 1f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(56.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(SolarisColors.ChipFill)
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(record.type, style = SolarisType.Badge, color = SolarisColors.Ink, maxLines = 1)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ownerName(record),
                    style = SolarisType.TileTitle,
                    color = SolarisColors.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (record.ttl.isNotBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.dns_ttl, record.ttl), style = SolarisType.NoticeTime, color = SolarisColors.InkMuted, maxLines = 1)
                }
            }
            if (record.info.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(record.info, style = SolarisType.CardLine, color = SolarisColors.InkSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// DNS Server's zone kinds, as the package names them.
private const val MASTER = "master"
private const val SLAVE = "slave"
private const val FORWARD = "forward"
private const val REVERSE = "reverse"

/** Active Directory keeps its zones in DSM as "domain@Active Directory". */
private val DnsZone.directory: Boolean get() = name.indexOf("@Active Directory") > 0

private fun zoneName(zone: DnsZone): String = zone.domain.ifBlank { zone.name }

/** A record's name without the root's final dot: "www.example.com". */
internal fun ownerName(record: DnsRecord): String = record.owner.removeSuffix(".").ifBlank { record.owner }
