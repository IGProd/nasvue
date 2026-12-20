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
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GradientButton
import com.igprod.solaris.core.designsystem.component.LinkRow
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SkeletonButton
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.DdnsDraft
import com.igprod.solaris.core.dsm.SYNOLOGY_DDNS

/**
 * Add a DDNS hostname, or change one, as DSM's DDNS form does: the provider (fixed once added), the
 * hostname, the account at the provider and, when changed, its password. Synology's own hostnames
 * belong to the NAS's Synology account, so only their on/off changes here.
 */
@Composable
internal fun DdnsEditorPage(
    editing: DdnsEditing,
    contentPadding: PaddingValues,
    onSave: (DdnsDraft) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val record = editing.record
    SolarisPage(
        stringResource(if (record == null) R.string.network_ddns_add else R.string.network_ddns_edit),
        onBack = onClose,
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        Spacer(Modifier.height(18.dp))
        DdnsForm(editing, onSave)
        Spacer(Modifier.height(120.dp))
    }
}

@Composable
private fun DdnsForm(editing: DdnsEditing, onSave: (DdnsDraft) -> Unit) {
    val record = editing.record
    val adding = record == null
    var provider by rememberSaveable { mutableStateOf(record?.provider.orEmpty()) }
    var hostname by rememberSaveable { mutableStateOf(record?.host.orEmpty()) }
    var username by rememberSaveable { mutableStateOf(record?.username.orEmpty()) }
    var password by rememberSaveable { mutableStateOf("") }
    var enabled by rememberSaveable { mutableStateOf(record?.enabled ?: true) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val synology = provider == SYNOLOGY_DDNS
    val inset = Modifier.padding(horizontal = 10.5.dp)
    val noCorrection = KeyboardOptions(autoCorrectEnabled = false)

    SectionLabel(stringResource(R.string.network_ddns_provider))
    if (adding) {
        val providers = editing.providers
        val chosen = providers?.firstOrNull { it.id == provider }
        when {
            providers == null && editing.failure != null -> MessageCard(failureText(editing.failure))
            else -> GlassCard {
                LinkRow(
                    chosen?.name ?: stringResource(if (providers == null) R.string.network_ddns_providers_loading else R.string.network_ddns_choose),
                    enabled = providers != null,
                ) { choosing = true }
                if (choosing && providers != null) {
                    DropMenu(
                        choices = providers.filter { !it.registrable && it.id != SYNOLOGY_DDNS }.map { choice ->
                            MenuChoice(choice.name, selected = choice.id == provider) {
                                provider = choice.id
                                problem = null
                            }
                        },
                        onDismiss = { choosing = false },
                    )
                }
            }
        }
    } else {
        Text(
            provider,
            style = SolarisType.RowBody,
            color = SolarisColors.Ink,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    }

    if (synology) {
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.network_ddns_synology_note, hostname),
            style = SolarisType.ReadingLabel,
            color = SolarisColors.InkSecondary,
            modifier = Modifier.padding(horizontal = 14.dp),
        )
    } else {
        SectionLabel(stringResource(R.string.network_ddns_section_account))
        SolarisField(
            hostname,
            {
                hostname = it
                problem = null
            },
            stringResource(R.string.network_ddns_hostname),
            inset,
            placeholder = stringResource(R.string.network_ddns_hostname_hint),
            keyboard = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
        )
        Spacer(Modifier.height(10.dp))
        SolarisField(
            username,
            {
                username = it
                problem = null
            },
            stringResource(R.string.network_ddns_username),
            inset,
            keyboard = noCorrection,
        )
        Spacer(Modifier.height(10.dp))
        SolarisField(
            password,
            {
                password = it
                problem = null
            },
            stringResource(R.string.network_ddns_password),
            inset,
            placeholder = if (adding) "" else stringResource(R.string.network_ddns_password_keep),
            password = true,
        )
    }
    if (!adding) {
        Spacer(Modifier.height(12.dp))
        GlassCard { ToggleRow(stringResource(R.string.network_ddns_enabled), checked = enabled, onCheckedChange = { enabled = it }) }
    }

    problem?.let {
        Spacer(Modifier.height(10.dp))
        Text(stringResource(it), style = SolarisType.ReadingLabel, color = SolarisColors.BadgeRed, modifier = Modifier.padding(start = 14.dp))
    }
    editing.failure?.takeIf { editing.providers != null || !adding }?.let {
        Spacer(Modifier.height(10.dp))
        MessageCard(stringResource(R.string.network_ddns_save_failed, failureText(it)))
    }
    Spacer(Modifier.height(16.dp))
    if (editing.saving) {
        SkeletonButton(inset)
    } else {
        GradientButton(
            stringResource(R.string.network_ddns_save),
            onClick = {
                val host = hostname.trim()
                problem = when {
                    provider.isEmpty() -> R.string.network_ddns_provider_needed
                    synology -> null
                    host.isEmpty() || host.any { it.isWhitespace() } -> R.string.network_ddns_hostname_needed
                    username.isBlank() -> R.string.network_ddns_username_needed
                    adding && password.isEmpty() -> R.string.network_ddns_password_needed
                    else -> null
                }
                if (problem == null) {
                    onSave(
                        DdnsDraft(
                            provider = provider,
                            hostname = host,
                            username = username.trim(),
                            password = password.ifEmpty { null },
                            enabled = enabled,
                        ),
                    )
                }
            },
            modifier = inset.fillMaxWidth(),
        )
    }
}
