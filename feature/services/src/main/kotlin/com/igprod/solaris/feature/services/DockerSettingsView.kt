package com.igprod.solaris.feature.services

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.ActionPill
import com.igprod.solaris.core.designsystem.component.DangerRed
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GradientButton
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.ScreenMargin
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisSwitch
import com.igprod.solaris.core.designsystem.component.TapTarget
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.icon.SolarisIcons
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.model.DockerCpuPriority
import com.igprod.solaris.core.model.DockerPort
import com.igprod.solaris.core.model.DockerSettings
import com.igprod.solaris.core.model.DockerVariable
import com.igprod.solaris.core.model.DockerVolume
import com.igprod.solaris.core.designsystem.R as DesignR

/*
 * A container's settings, as Container Manager's settings window has them: name, auto-restart, the
 * resource limit, ports, folders and environment variables. Docker changes only a stopped container,
 * so a running one shows them read only, with a way to stop it. The checks are DSM's own.
 */

/** Container Manager's smallest memory limit, in MB. */
private const val MEMORY_MIN_MB = 6L

/** The memory limit offered when the owner turns the limit on. */
private const val MEMORY_DEFAULT_MB = 512L

/** Docker's protocols of a port, as Container Manager writes them. */
private val Protocols = listOf("tcp", "udp", "tcp_udp")

/** A container name as DSM accepts it: 2 to 64 letters, digits, `_`, `.` or `-`, not starting with a sign. */
private val ContainerName = Regex("^[a-zA-Z0-9][a-zA-Z0-9_.-]{1,63}$")

/** A path in the container, as DSM accepts it. */
private val MountPath = Regex("^(/[^/ ]*)+/?$")

private const val PORT_MAX = 65_535

@Composable
internal fun ContainerSettingsView(
    page: DockerSettingsPage,
    draft: DockerSettings?,
    onDraft: (DockerSettings) -> Unit,
    running: Boolean,
    otherNames: List<String>,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onSave: (DockerSettings) -> Unit,
) {
    val profile = page.profile
    when {
        profile == null && page.failure != null ->
            MessageCard(failureText(page.failure), action = stringResource(DesignR.string.action_retry), onAction = onRetry)
        profile == null || draft == null -> LoadingRows(stringResource(R.string.docker_settings_loading))
        running -> {
            MessageCard(stringResource(R.string.docker_settings_running, page.name), action = stringResource(R.string.docker_stop), onAction = onStop)
            SettingsSummary(profile.settings)
        }
        else -> SettingsForm(draft, onDraft, otherNames, saving = page.saving, changed = draft != profile.settings, onSave = onSave)
    }
}

/** The settings of a running container, to read. */
@Composable
private fun SettingsSummary(settings: DockerSettings) {
    SectionLabel(stringResource(R.string.docker_settings_general))
    GlassCard {
        Column {
            TextRow(stringResource(R.string.docker_settings_restart), stringResource(if (settings.autoRestart) R.string.docker_yes else R.string.docker_no))
            RowDivider()
            TextRow(
                stringResource(R.string.docker_settings_limit),
                if (settings.limited) {
                    stringResource(R.string.docker_limit_line, stringResource(cpuLabel(settings.cpuPriority)), settings.memoryMb)
                } else {
                    stringResource(R.string.docker_no)
                },
            )
        }
    }
    SummaryList(R.string.docker_settings_ports, settings.ports.map { portLine(it) })
    SummaryList(R.string.docker_settings_volumes, settings.volumes.map { volumeLine(it) })
    SummaryList(R.string.docker_settings_env, settings.variables.map { "${it.key} = ${it.value}" })
}

@Composable
private fun SummaryList(@StringRes title: Int, lines: List<String>) {
    if (lines.isEmpty()) return
    SectionLabel(stringResource(title))
    GlassCard {
        Column {
            lines.forEachIndexed { index, line ->
                if (index > 0) RowDivider()
                EntryRow(line)
            }
        }
    }
}

@Composable
private fun SettingsForm(
    draft: DockerSettings,
    onDraft: (DockerSettings) -> Unit,
    otherNames: List<String>,
    saving: Boolean,
    changed: Boolean,
    onSave: (DockerSettings) -> Unit,
) {
    val nameProblem = when {
        !ContainerName.matches(draft.name) -> R.string.docker_bad_name
        draft.name in otherNames -> R.string.docker_name_taken
        else -> null
    }
    val memoryProblem = if (draft.limited && draft.memoryMb < MEMORY_MIN_MB) R.string.docker_bad_memory else null
    val canSave = changed && !saving && nameProblem == null && memoryProblem == null

    SectionLabel(stringResource(R.string.docker_settings_general))
    GlassCard {
        Column(Modifier.padding(vertical = 6.dp)) {
            Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                SolarisField(draft.name, { onDraft(draft.copy(name = it)) }, label = stringResource(R.string.docker_settings_name))
            }
            nameProblem?.let { ProblemLine(it) }
            RowDivider()
            ToggleRow(R.string.docker_settings_restart, R.string.docker_settings_restart_body, draft.autoRestart) {
                onDraft(draft.copy(autoRestart = it))
            }
            RowDivider()
            ToggleRow(R.string.docker_settings_limit, R.string.docker_settings_limit_body, draft.limited) { on ->
                onDraft(draft.copy(limited = on, memoryMb = if (on && draft.memoryMb < MEMORY_MIN_MB) MEMORY_DEFAULT_MB else draft.memoryMb))
            }
            if (draft.limited) {
                Text(
                    stringResource(R.string.docker_settings_cpu),
                    style = SolarisType.CardLine,
                    color = SolarisColors.InkSecondary,
                    modifier = Modifier.padding(start = 18.dp, top = 4.dp, bottom = 8.dp),
                )
                SolarisChipTabs(
                    tabs = DockerCpuPriority.entries.map { stringResource(cpuLabel(it)) },
                    selected = draft.cpuPriority.ordinal,
                    onSelect = { onDraft(draft.copy(cpuPriority = DockerCpuPriority.entries[it])) },
                    modifier = Modifier.padding(horizontal = 10.dp),
                    equalWidths = true,
                    textStyle = SolarisType.ChipSmall,
                )
                var memory by remember { mutableStateOf(draft.memoryMb.toString()) }
                Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    SolarisField(
                        memory,
                        { typed ->
                            memory = typed.filter(Char::isDigit).take(7)
                            onDraft(draft.copy(memoryMb = memory.toLongOrNull() ?: 0L))
                        },
                        label = stringResource(R.string.docker_settings_memory),
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
                memoryProblem?.let { ProblemLine(it) }
            }
        }
    }

    SectionLabel(stringResource(R.string.docker_settings_ports))
    GlassCard {
        Column {
            draft.ports.forEach { port ->
                EntryRow(portLine(port), onRemove = { onDraft(draft.copy(ports = draft.ports - port)) })
                RowDivider()
            }
            PortAdder(draft.ports) { onDraft(draft.copy(ports = draft.ports + it)) }
        }
    }

    SectionLabel(stringResource(R.string.docker_settings_volumes))
    GlassCard {
        Column {
            draft.volumes.forEach { volume ->
                EntryRow(volumeLine(volume), onRemove = { onDraft(draft.copy(volumes = draft.volumes - volume)) })
                RowDivider()
            }
            VolumeAdder(draft.volumes) { onDraft(draft.copy(volumes = draft.volumes + it)) }
        }
    }

    SectionLabel(stringResource(R.string.docker_settings_env))
    var editing by remember { mutableStateOf<DockerVariable?>(null) }
    GlassCard {
        Column {
            draft.variables.forEach { variable ->
                EntryRow(
                    "${variable.key} = ${variable.value}",
                    onClick = {
                        // Changing a variable: it leaves the list and waits in the fields below.
                        editing = variable
                        onDraft(draft.copy(variables = draft.variables - variable))
                    },
                    onRemove = { onDraft(draft.copy(variables = draft.variables - variable)) },
                )
                RowDivider()
            }
            VariableAdder(draft.variables, editing, onDone = { editing = null }) { onDraft(draft.copy(variables = draft.variables + it)) }
        }
    }

    Spacer(Modifier.height(26.dp))
    GradientButton(
        stringResource(if (saving) R.string.docker_settings_saving else R.string.docker_settings_save),
        onClick = { if (canSave) onSave(draft) },
        modifier = Modifier.padding(horizontal = ScreenMargin * 2).alpha(if (canSave) 1f else 0.45f),
    )
}

/** The form under the ports that adds one. */
@Composable
private fun PortAdder(ports: List<DockerPort>, onAdd: (DockerPort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var host by remember { mutableStateOf("") }
    var inside by remember { mutableStateOf("") }
    var protocol by remember { mutableIntStateOf(0) }
    if (!open) {
        AddRow(R.string.docker_port_add) { open = true }
        return
    }
    val hostPort = host.toIntOrNull()
    val containerPort = inside.toIntOrNull()
    val problem = when {
        containerPort == null || containerPort !in 1..PORT_MAX -> R.string.docker_bad_port
        host.isNotEmpty() && (hostPort == null || hostPort !in 1..PORT_MAX) -> R.string.docker_bad_port
        ports.any { it.container == containerPort } -> R.string.docker_port_taken
        hostPort != null && ports.any { it.host == hostPort } -> R.string.docker_port_taken
        else -> null
    }
    Column(Modifier.padding(vertical = 8.dp)) {
        Row(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SolarisField(
                host,
                { host = it.filter(Char::isDigit).take(5) },
                label = stringResource(R.string.docker_port_nas),
                placeholder = stringResource(R.string.docker_port_auto),
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            SolarisField(
                inside,
                { inside = it.filter(Char::isDigit).take(5) },
                label = stringResource(R.string.docker_port_container),
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        SolarisChipTabs(
            tabs = listOf(stringResource(R.string.docker_tcp), stringResource(R.string.docker_udp), stringResource(R.string.docker_tcp_udp)),
            selected = protocol,
            onSelect = { protocol = it },
            modifier = Modifier.padding(horizontal = 10.dp),
            equalWidths = true,
            textStyle = SolarisType.ChipSmall,
        )
        if (inside.isNotEmpty()) problem?.let { ProblemLine(it) }
        AdderButtons(
            canAdd = problem == null,
            onCancel = {
                open = false
                host = ""
                inside = ""
            },
            onAdd = {
                onAdd(DockerPort(hostPort?.takeIf { it > 0 }, containerPort ?: return@AdderButtons, Protocols[protocol]))
                open = false
                host = ""
                inside = ""
            },
        )
    }
}

/** The form under the folders that adds one. */
@Composable
private fun VolumeAdder(volumes: List<DockerVolume>, onAdd: (DockerVolume) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var nasPath by remember { mutableStateOf("") }
    var mountPath by remember { mutableStateOf("") }
    var readOnly by remember { mutableStateOf(false) }
    if (!open) {
        AddRow(R.string.docker_volume_add) { open = true }
        return
    }
    val problem = when {
        !nasPath.startsWith("/") || nasPath.length < 2 -> R.string.docker_bad_path
        !MountPath.matches(mountPath) -> R.string.docker_bad_path
        volumes.any { it.mountPath == mountPath } -> R.string.docker_path_taken
        else -> null
    }
    Column(Modifier.padding(vertical = 8.dp)) {
        Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SolarisField(nasPath, { nasPath = it.trim() }, label = stringResource(R.string.docker_volume_nas), placeholder = "/docker/app")
            SolarisField(mountPath, { mountPath = it.trim() }, label = stringResource(R.string.docker_volume_mount), placeholder = "/data")
        }
        ToggleRow(R.string.docker_volume_read_only, null, readOnly) { readOnly = it }
        if (nasPath.isNotEmpty() && mountPath.isNotEmpty()) problem?.let { ProblemLine(it) }
        AdderButtons(
            canAdd = problem == null,
            onCancel = {
                open = false
                nasPath = ""
                mountPath = ""
            },
            onAdd = {
                onAdd(DockerVolume(nasPath.trimEnd('/').ifEmpty { "/" }, mountPath, readOnly))
                open = false
                nasPath = ""
                mountPath = ""
                readOnly = false
            },
        )
    }
}

/** The form under the environment variables that adds one, or changes [editing]. */
@Composable
private fun VariableAdder(variables: List<DockerVariable>, editing: DockerVariable?, onDone: () -> Unit, onAdd: (DockerVariable) -> Unit) {
    var open by remember(editing) { mutableStateOf(editing != null) }
    var key by remember(editing) { mutableStateOf(editing?.key.orEmpty()) }
    var value by remember(editing) { mutableStateOf(editing?.value.orEmpty()) }
    if (!open) {
        AddRow(R.string.docker_env_add) { open = true }
        return
    }
    val problem = when {
        key.isBlank() -> R.string.docker_env_empty
        variables.any { it.key == key } -> R.string.docker_env_taken
        else -> null
    }
    Column(Modifier.padding(vertical = 8.dp)) {
        Column(Modifier.padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SolarisField(key, { key = it.trim() }, label = stringResource(R.string.docker_env_key), placeholder = "TZ")
            SolarisField(value, { value = it }, label = stringResource(R.string.docker_env_value), placeholder = "Africa/Casablanca")
        }
        if (key.isNotEmpty()) problem?.let { ProblemLine(it) }
        AdderButtons(
            canAdd = problem == null,
            onCancel = {
                // A variable being changed goes back as it was.
                editing?.let(onAdd)
                open = false
                key = ""
                value = ""
                onDone()
            },
            onAdd = {
                onAdd(DockerVariable(key, value))
                open = false
                key = ""
                value = ""
                onDone()
            },
        )
    }
}

@Composable
private fun AdderButtons(canAdd: Boolean, onCancel: () -> Unit, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
    ) {
        ActionPill(stringResource(DesignR.string.action_cancel), onCancel)
        ActionPill(stringResource(R.string.docker_add), { if (canAdd) onAdd() }, Modifier.alpha(if (canAdd) 1f else 0.45f))
    }
}

@Composable
private fun AddRow(@StringRes label: Int, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(SolarisIcons.Plus, contentDescription = null, tint = SolarisColors.Orange, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(12.dp))
        Text(stringResource(label), style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = SolarisColors.Orange)
    }
}

/** One port, folder or variable: its line, and a cross that removes it when it can be changed. */
@Composable
private fun EntryRow(line: String, onClick: (() -> Unit)? = null, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(start = 18.dp, end = if (onRemove != null) 4.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(line, style = SolarisType.CardLine, color = SolarisColors.Ink, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        if (onRemove != null) {
            TapTarget(onRemove, stringResource(R.string.docker_remove)) {
                Icon(SolarisIcons.Close, contentDescription = null, tint = SolarisColors.InkSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun TextRow(title: String, value: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = SolarisColors.Ink, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(value, style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
    }
}

@Composable
private fun ToggleRow(@StringRes title: Int, @StringRes body: Int?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .padding(start = 18.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = SolarisColors.Ink)
            body?.let {
                Spacer(Modifier.height(2.dp))
                Text(stringResource(it), style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
            }
        }
        Spacer(Modifier.width(12.dp))
        SolarisSwitch(checked, onChange)
    }
}

@Composable
private fun ProblemLine(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = SolarisType.CardLine,
        color = DangerRed,
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 4.dp),
    )
}

@StringRes
private fun cpuLabel(priority: DockerCpuPriority): Int = when (priority) {
    DockerCpuPriority.Low -> R.string.docker_cpu_low
    DockerCpuPriority.Medium -> R.string.docker_cpu_medium
    DockerCpuPriority.High -> R.string.docker_cpu_high
}

@Composable
private fun portLine(port: DockerPort): String {
    val protocol = when (port.protocol) {
        "udp" -> stringResource(R.string.docker_udp)
        "tcp_udp" -> stringResource(R.string.docker_tcp_udp)
        else -> stringResource(R.string.docker_tcp)
    }
    val host = port.host?.toString() ?: stringResource(R.string.docker_port_auto)
    return stringResource(R.string.docker_port_line, host, port.container, protocol)
}

@Composable
private fun volumeLine(volume: DockerVolume): String {
    val line = "${volume.nasPath} → ${volume.mountPath}"
    return if (volume.readOnly) stringResource(R.string.docker_volume_line_read_only, line) else line
}
