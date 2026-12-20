package com.igprod.solaris.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DialogNote
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.LinkRow
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.RowChevron
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.REGION_NTP
import com.igprod.solaris.core.dsm.REGION_NTP_SERVER
import com.igprod.solaris.core.model.TimeZoneChoice
import com.igprod.solaris.core.designsystem.R as DesignR

/** Time servers offered in one tap, with their chip labels; any other name or address can be typed. */
private val KnownServers = listOf("time.google.com" to "Google", "pool.ntp.org" to "NTP Pool", "time.cloudflare.com" to "Cloudflare")

private const val SERVER_MAX = 255

/** DSM's clock follows a time server ("ntp") or was set by hand ("manual"). */
private const val BY_SERVER = "ntp"

/** The NAS serving the time to the network, a plain DSM switch. */
internal val TimeServe = SwitchSetting("time_serve", REGION_NTP_SERVER, "enable", R.string.time_serve, R.string.time_serve_body)

/** Ids of the time rows while DSM saves them. */
internal const val TIME_ZONE_ID = "time_zone"
internal const val TIME_SERVER_ID = "time_server"
internal const val TIME_SYNC_ID = "time_sync"

/**
 * Settings > Time, DSM's Regional Options > Time: the time zone, the server the clock follows with
 * "Sync now", and whether the NAS serves the time to the network. Shows only when DSM answers.
 */
@Composable
internal fun TimeSection(
    values: Map<String, Map<String, Any?>>,
    zones: List<TimeZoneChoice>?,
    saving: Set<String>,
    onZone: (String) -> Unit,
    onServer: (String) -> Unit,
    onSync: () -> Unit,
    onServe: (Boolean) -> Unit,
) {
    val time = values[REGION_NTP] ?: return
    val zone = time["timezone"]?.toString().orEmpty()
    val byServer = time["enable_ntp"]?.toString() == BY_SERVER
    val server = time["server"]?.toString().orEmpty()
    var choosingZone by rememberSaveable { mutableStateOf(false) }
    var editingServer by rememberSaveable { mutableStateOf(false) }

    SectionLabel(stringResource(R.string.settings_section_time))
    GlassCard {
        Column {
            Box {
                ValueRow(
                    stringResource(R.string.time_zone),
                    zones?.firstOrNull { it.value == zone }?.display ?: zone,
                    busy = TIME_ZONE_ID in saving || zones == null,
                ) { choosingZone = true }
                if (choosingZone && zones != null) {
                    DropMenu(
                        choices = zones.map { choice ->
                            MenuChoice(choice.display, selected = choice.value == zone) { if (choice.value != zone) onZone(choice.value) }
                        },
                        onDismiss = { choosingZone = false },
                        heading = stringResource(R.string.time_zone_body),
                    )
                }
            }
            RowDivider()
            ValueRow(
                stringResource(R.string.time_server),
                if (byServer) server else stringResource(R.string.time_server_manual),
                busy = TIME_SERVER_ID in saving,
            ) { editingServer = true }
            if (byServer && server.isNotBlank()) {
                RowDivider()
                LinkRow(stringResource(R.string.time_sync), enabled = TIME_SYNC_ID !in saving, onClick = onSync)
            }
            if (TimeServe.offered(values)) {
                RowDivider()
                SwitchRow(TimeServe, TimeServe.value(values).isOn(), TimeServe.id in saving, onServe)
            }
        }
    }

    if (editingServer) {
        ServerDialog(server.ifBlank { KnownServers.first().first }, onSave = { name ->
            editingServer = false
            onServer(name)
        }, onDismiss = { editingServer = false })
    }
}

/** The time server: one of [KnownServers] in a tap, or any name or address typed. */
@Composable
private fun ServerDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    var tried by rememberSaveable { mutableStateOf(false) }
    val clean = name.trim()
    val valid = clean.isNotEmpty() && clean.length <= SERVER_MAX && clean.all { it.isLetterOrDigit() || it in ".-:" }
    ConfirmDialog(
        title = stringResource(R.string.time_server),
        body = stringResource(R.string.time_server_body),
        confirm = stringResource(R.string.time_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = {
            tried = true
            if (valid) onSave(clean)
        },
        onDismiss = onDismiss,
    ) {
        SolarisField(name, { name = it.take(SERVER_MAX) }, label = stringResource(R.string.time_server))
        SolarisChipTabs(
            KnownServers.map { it.second },
            selected = KnownServers.indexOfFirst { it.first == clean },
            onSelect = { name = KnownServers[it].first },
            equalWidths = true,
            textStyle = SolarisType.ChipSmall,
        )
        if (tried && !valid) DialogNote(stringResource(R.string.time_server_invalid), error = true)
    }
}

/** A setting whose value reads under its title, such as a long time zone name; a tap changes it. */
@Composable
private fun ValueRow(title: String, value: String, busy: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = !busy, role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = SolarisColors.Ink)
            Spacer(Modifier.height(2.dp))
            Text(value, style = SolarisType.CardLine, color = if (busy) SolarisColors.InkMuted else SolarisColors.Orange)
        }
        RowChevron()
    }
}
