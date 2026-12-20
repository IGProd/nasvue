package com.igprod.solaris.feature.monitor

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.GradientButton
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SkeletonButton
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.ProxyRule

private const val MAX_PORT = 65_535

/**
 * Add a reverse proxy rule, or change one, as DSM's Reverse Proxy editor does: a description, the
 * source (protocol, hostname, port) and the destination it goes on to.
 */
@Composable
internal fun ProxyEditorPage(
    editing: ProxyEditing,
    contentPadding: PaddingValues,
    onSave: (ProxyRule) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SolarisPage(
        stringResource(if (editing.rule.uuid.isEmpty()) R.string.network_proxy_add else R.string.network_proxy_edit),
        onBack = onClose,
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        Spacer(Modifier.height(18.dp))
        ProxyForm(editing, onSave)
        Spacer(Modifier.height(120.dp))
    }
}

@Composable
private fun ProxyForm(editing: ProxyEditing, onSave: (ProxyRule) -> Unit) {
    val rule = editing.rule
    var description by rememberSaveable { mutableStateOf(rule.description) }
    var sourceHttps by rememberSaveable { mutableStateOf(rule.sourceHttps) }
    var sourceHost by rememberSaveable { mutableStateOf(rule.sourceHost) }
    var sourcePort by rememberSaveable { mutableStateOf(rule.sourcePort.takeIf { it > 0 }?.toString().orEmpty()) }
    var targetHttps by rememberSaveable { mutableStateOf(rule.targetHttps) }
    var targetHost by rememberSaveable { mutableStateOf(rule.targetHost) }
    var targetPort by rememberSaveable { mutableStateOf(rule.targetPort.takeIf { it > 0 }?.toString().orEmpty()) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    val inset = Modifier.padding(horizontal = 10.5.dp)
    val host = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri)
    val number = KeyboardOptions(keyboardType = KeyboardType.Number)

    SolarisField(description, { description = it }, stringResource(R.string.network_proxy_description), inset)

    SectionLabel(stringResource(R.string.network_proxy_source))
    Protocol(sourceHttps) { sourceHttps = it }
    Spacer(Modifier.height(10.dp))
    SolarisField(sourceHost, {
        sourceHost = it
        problem = null
    }, stringResource(R.string.network_proxy_hostname), inset, placeholder = stringResource(R.string.network_proxy_source_hint), keyboard = host)
    Spacer(Modifier.height(10.dp))
    SolarisField(sourcePort, {
        sourcePort = it
        problem = null
    }, stringResource(R.string.network_proxy_port), inset, keyboard = number)

    SectionLabel(stringResource(R.string.network_proxy_destination))
    Protocol(targetHttps) { targetHttps = it }
    Spacer(Modifier.height(10.dp))
    SolarisField(targetHost, {
        targetHost = it
        problem = null
    }, stringResource(R.string.network_proxy_hostname), inset, placeholder = "localhost", keyboard = host)
    Spacer(Modifier.height(10.dp))
    SolarisField(targetPort, {
        targetPort = it
        problem = null
    }, stringResource(R.string.network_proxy_port), inset, keyboard = number)

    problem?.let {
        Spacer(Modifier.height(10.dp))
        Text(stringResource(it), style = SolarisType.ReadingLabel, color = SolarisColors.BadgeRed, modifier = Modifier.padding(start = 14.dp))
    }
    editing.failure?.let {
        Spacer(Modifier.height(10.dp))
        MessageCard(stringResource(R.string.network_proxy_save_failed, failureText(it)))
    }
    Spacer(Modifier.height(16.dp))
    if (editing.saving) {
        SkeletonButton(inset)
    } else {
        GradientButton(
            stringResource(R.string.network_proxy_save),
            onClick = {
                val from = sourceHost.trim()
                val to = targetHost.trim()
                val fromPort = sourcePort.trim().toIntOrNull()
                val toPort = targetPort.trim().toIntOrNull()
                problem = when {
                    from.isEmpty() || to.isEmpty() || (from + to).any { it.isWhitespace() } -> R.string.network_proxy_host_needed
                    fromPort == null || toPort == null || fromPort !in 1..MAX_PORT || toPort !in 1..MAX_PORT -> R.string.network_proxy_port_needed
                    else -> null
                }
                if (problem == null && fromPort != null && toPort != null) {
                    onSave(
                        rule.copy(
                            description = description.trim(),
                            sourceHttps = sourceHttps,
                            sourceHost = from,
                            sourcePort = fromPort,
                            targetHttps = targetHttps,
                            targetHost = to,
                            targetPort = toPort,
                        ),
                    )
                }
            },
            modifier = inset.fillMaxWidth(),
        )
    }
}

/** HTTP or HTTPS, as two chips. */
@Composable
private fun Protocol(https: Boolean, onChange: (Boolean) -> Unit) {
    SolarisChipTabs(
        tabs = listOf("HTTP", "HTTPS"),
        selected = if (https) 1 else 0,
        onSelect = { onChange(it == 1) },
        modifier = Modifier.padding(horizontal = 10.5.dp),
        equalWidths = true,
        textStyle = SolarisType.ChipSmall,
    )
}
