package com.igprod.solaris.feature.monitor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GradientButton
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SkeletonButton
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisFab
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.ValueRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.FIREWALL_ALL
import com.igprod.solaris.core.dsm.FIREWALL_ALLOW
import com.igprod.solaris.core.dsm.FIREWALL_ALL_INTERFACES
import com.igprod.solaris.core.dsm.FIREWALL_DROP
import com.igprod.solaris.core.dsm.FIREWALL_MAX_RULES
import com.igprod.solaris.core.dsm.FIREWALL_VPN
import com.igprod.solaris.core.dsm.FirewallRule
import com.igprod.solaris.core.dsm.firewallMask
import com.igprod.solaris.core.dsm.firewallPorts
import com.igprod.solaris.core.dsm.isIpAddress
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NetInterface
import java.util.Locale
import com.igprod.solaris.core.designsystem.R as DesignR

/*
 * The firewall profile editor, as DSM's "Edit Rules" window: the profile's name, one rule list per
 * adapter (every interface first, then each interface and VPN), what happens to traffic no rule
 * matched, and a form per rule. Nothing reaches DSM before Save; the profile in use while the
 * firewall is on is applied at once, after the owner confirmed.
 */

private const val NAME_LIMIT = 32
private val Inset = Modifier.padding(horizontal = 10.5.dp)

/** DSM's protocols for ports typed in, in the order the chips show them. */
private val Protocols = listOf("tcp", "udp", FIREWALL_ALL, "icmp", "igmp")

/** DSM's source kinds, in the order the chips show them. */
private val Sources = listOf(FIREWALL_ALL, "ip", "iprange", "netmask", "geoip")

private const val PORTS_ALL = 0
private const val PORTS_TYPED = 1
private const val PORTS_APPS = 2

@Composable
internal fun FirewallEditorPage(
    editor: FirewallEditing,
    interfaces: List<NetInterface>,
    applies: Boolean,
    profiles: List<String>,
    inUse: String,
    contentPadding: PaddingValues,
    viewModel: NetworkViewModel,
    modifier: Modifier = Modifier,
) {
    editor.rule?.let { form ->
        BackHandler { viewModel.closeFirewallRule() }
        FirewallRulePage(form, editor, contentPadding, viewModel, modifier)
        return
    }
    FirewallProfilePage(editor, interfaces, applies, profiles, inUse, contentPadding, viewModel, modifier)
}

@Composable
private fun FirewallProfilePage(
    editor: FirewallEditing,
    interfaces: List<NetInterface>,
    applies: Boolean,
    profiles: List<String>,
    inUse: String,
    contentPadding: PaddingValues,
    viewModel: NetworkViewModel,
    modifier: Modifier,
) {
    var leaving by remember { mutableStateOf(false) }
    var choosingAdapter by remember { mutableStateOf(false) }
    var confirmingApply by remember { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    val original = editor.original
    fun leave() {
        if (editor.ready && editor.changed) leaving = true else viewModel.closeFirewallEditor()
    }
    BackHandler { leave() }

    val copyLabel = stringResource(R.string.network_firewall_copy_profile)
    val deleteLabel = stringResource(R.string.network_firewall_delete_profile)
    val menu = buildList {
        if (original != null && editor.ready) {
            add(MenuChoice(copyLabel) { copying = true })
            if (original.name != inUse) add(MenuChoice(deleteLabel, onClick = { deleting = true }))
        }
    }
    val adapters = (listOf(FIREWALL_ALL_INTERFACES) + interfaces.map { it.name } + FIREWALL_VPN + editor.profile.adapters.map { it.adapter }).distinct()
    val adapterNames = adapters.map { adapterName(it, interfaces) }

    SolarisPage(
        original?.name ?: stringResource(R.string.network_firewall_new_profile),
        onBack = ::leave,
        modifier = modifier,
        contentPadding = contentPadding,
        menu = menu,
        floating = {
            if (editor.ready && editor.profile.rules(editor.adapter).rules.size < FIREWALL_MAX_RULES) {
                SolarisFab(
                    onClick = { viewModel.openFirewallRule(-1) },
                    label = stringResource(R.string.network_firewall_add_rule),
                    modifier = Modifier.align(Alignment.BottomEnd).offset(x = -(53.8.dp - 32.dp), y = -(119.dp - 32.dp)),
                )
            }
        },
    ) {
        Spacer(Modifier.height(18.dp))
        when {
            !editor.ready && editor.loading -> LoadingRows(stringResource(R.string.network_firewall_loading), Inset, rows = 3)
            !editor.ready -> MessageCard(
                failureText(editor.failure ?: Failure.Unknown),
                action = stringResource(DesignR.string.action_retry),
                onAction = { viewModel.openFirewallEditor(original?.name) },
            )
            else -> {
                SolarisField(
                    editor.profile.name,
                    { typed ->
                        problem = null
                        viewModel.editFirewall { it.copy(profile = it.profile.copy(name = typed)) }
                    },
                    stringResource(R.string.network_firewall_profile_name),
                    Inset,
                    keyboard = KeyboardOptions(autoCorrectEnabled = false),
                )
                SectionLabel(stringResource(R.string.network_firewall_rules))
                GlassCard {
                    ValueRow(
                        stringResource(R.string.network_firewall_applies_to),
                        adapterNames[adapters.indexOf(editor.adapter).coerceAtLeast(0)],
                        onClick = { choosingAdapter = true },
                    )
                    if (choosingAdapter) {
                        DropMenu(
                            choices = adapters.mapIndexed { index, adapter ->
                                MenuChoice(adapterNames[index], selected = adapter == editor.adapter) {
                                    viewModel.editFirewall { it.copy(adapter = adapter) }
                                }
                            },
                            onDismiss = { choosingAdapter = false },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                val list = editor.profile.rules(editor.adapter)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (list.rules.isEmpty()) MessageCard(stringResource(R.string.network_firewall_no_rules))
                    list.rules.forEachIndexed { index, rule ->
                        ItemCard(
                            art = DesignR.drawable.sol_ic_firewall,
                            title = portsText(rule),
                            lines = listOf(sourceText(rule), actionText(rule)),
                            status = null,
                            busy = false,
                            onClick = { viewModel.openFirewallRule(index) },
                            pill = stringResource(R.string.network_firewall_remove_rule) to { viewModel.removeFirewallRule(index) },
                            maxLines = 2,
                        )
                    }
                }
                if (editor.adapter == FIREWALL_ALL_INTERFACES) {
                    Spacer(Modifier.height(12.dp))
                    Hint(stringResource(R.string.network_firewall_all_interfaces_hint))
                } else {
                    SectionLabel(stringResource(R.string.network_firewall_no_match))
                    Chips(
                        listOf(stringResource(R.string.network_firewall_allow), stringResource(R.string.network_firewall_deny)),
                        selected = if (list.noMatch == FIREWALL_DROP) 1 else 0,
                    ) { pick ->
                        viewModel.editFirewall {
                            val shown = it.profile.rules(it.adapter)
                            it.copy(profile = it.profile.with(shown.copy(noMatch = if (pick == 1) FIREWALL_DROP else FIREWALL_ALLOW)))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Hint(stringResource(R.string.network_firewall_no_match_hint))
                }
                problem?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(it), style = SolarisType.ReadingLabel, color = SolarisColors.BadgeRed, modifier = Modifier.padding(start = 14.dp))
                }
                editor.failure?.let {
                    Spacer(Modifier.height(10.dp))
                    MessageCard(
                        if (editor.blocksPhone) {
                            stringResource(R.string.network_firewall_save_blocks_phone)
                        } else {
                            stringResource(R.string.network_firewall_save_failed, failureText(it))
                        },
                    )
                }
                Spacer(Modifier.height(16.dp))
                if (editor.saving) {
                    SkeletonButton(Inset)
                } else {
                    GradientButton(
                        stringResource(if (applies) R.string.network_firewall_save_apply else R.string.network_proxy_save),
                        onClick = {
                            val name = editor.profile.name.trim()
                            problem = profileNameProblem(name, original?.name, profiles)
                            if (problem == null) {
                                viewModel.editFirewall { it.copy(profile = it.profile.copy(name = name)) }
                                if (applies) confirmingApply = true else viewModel.saveFirewallEditor()
                            }
                        },
                        modifier = Inset.fillMaxWidth(),
                    )
                }
            }
        }
        Spacer(Modifier.height(120.dp))
    }

    if (confirmingApply) {
        ConfirmDialog(
            title = stringResource(R.string.network_firewall_save_apply_title, editor.profile.name),
            body = stringResource(R.string.network_firewall_save_apply_body),
            confirm = stringResource(R.string.network_firewall_apply),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                confirmingApply = false
                viewModel.saveFirewallEditor()
            },
            onDismiss = { confirmingApply = false },
            danger = true,
        )
    }
    if (leaving) {
        ConfirmDialog(
            title = stringResource(R.string.network_firewall_leave_title),
            body = stringResource(R.string.network_firewall_leave_body),
            confirm = stringResource(R.string.network_firewall_leave),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                leaving = false
                viewModel.closeFirewallEditor()
            },
            onDismiss = { leaving = false },
            danger = true,
        )
    }
    if (copying && original != null) {
        var copy by remember { mutableStateOf(original.name + " 2") }
        var copyProblem by remember { mutableStateOf<Int?>(null) }
        ConfirmDialog(
            title = stringResource(R.string.network_firewall_copy_title, original.name),
            body = copyProblem?.let { stringResource(it) },
            confirm = stringResource(R.string.network_firewall_copy),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                val name = copy.trim()
                copyProblem = profileNameProblem(name, null, profiles)
                if (copyProblem == null) {
                    copying = false
                    viewModel.cloneFirewallProfile(original.name, name)
                }
            },
            onDismiss = { copying = false },
        ) {
            SolarisField(copy, {
                copy = it
                copyProblem = null
            }, label = stringResource(R.string.network_firewall_profile_name))
        }
    }
    if (deleting && original != null) {
        ConfirmDialog(
            title = stringResource(R.string.network_firewall_delete_title, original.name),
            body = stringResource(R.string.network_firewall_delete_body),
            confirm = stringResource(R.string.network_firewall_delete),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                deleting = false
                viewModel.deleteFirewallProfile(original.name)
            },
            onDismiss = { deleting = false },
            danger = true,
        )
    }
}

/** Why DSM would refuse [name] as a profile's name, or null: DSM checks it as it checks user names. */
internal fun profileNameProblem(name: String, current: String?, taken: List<String>): Int? = when {
    name.isEmpty() -> R.string.network_firewall_name_needed
    name.length > NAME_LIMIT || name.any { it in "\"/\\:;|=,+*?<>[]@`" } -> R.string.network_firewall_name_invalid
    name != current && taken.any { it.equals(name, ignoreCase = true) } -> R.string.network_firewall_name_taken
    else -> null
}

@Composable
private fun FirewallRulePage(
    form: FirewallRuleEditing,
    editor: FirewallEditing,
    contentPadding: PaddingValues,
    viewModel: NetworkViewModel,
    modifier: Modifier,
) {
    val rule = form.rule
    val count = editor.profile.rules(editor.adapter).rules.size
    val places = if (form.index < 0) count + 1 else count
    var enabled by rememberSaveable { mutableStateOf(rule.enabled) }
    var portsMode by rememberSaveable {
        mutableIntStateOf(
            when {
                rule.apps -> PORTS_APPS
                rule.portGroup == "custom" -> PORTS_TYPED
                else -> PORTS_ALL
            },
        )
    }
    var protocol by rememberSaveable { mutableStateOf(if (rule.portGroup == "custom") rule.protocol else "tcp") }
    var ports by rememberSaveable { mutableStateOf(if (rule.portGroup == "custom") rule.ports.replace(",", ", ") else "") }
    var fromSourcePort by rememberSaveable { mutableStateOf(rule.portDirection == "source") }
    var sourceMode by rememberSaveable { mutableIntStateOf(Sources.indexOf(rule.sourceGroup).coerceAtLeast(0)) }
    var address by rememberSaveable {
        mutableStateOf(
            when (rule.sourceGroup) {
                "ip" -> rule.source
                "netmask" -> rule.source.substringBefore('/')
                else -> ""
            },
        )
    }
    var mask by rememberSaveable { mutableStateOf(if (rule.sourceGroup == "netmask") rule.source.substringAfter('/', "") else "") }
    var rangeFrom by rememberSaveable { mutableStateOf(if (rule.sourceGroup == "iprange") rule.source.substringBefore('-') else "") }
    var rangeTo by rememberSaveable { mutableStateOf(if (rule.sourceGroup == "iprange") rule.source.substringAfter('-', "") else "") }
    var countries by rememberSaveable { mutableStateOf(if (rule.sourceGroup == "geoip") rule.source else "") }
    var allow by rememberSaveable { mutableStateOf(rule.allow) }
    var position by rememberSaveable { mutableIntStateOf(if (form.index < 0) places - 1 else form.index) }
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    var choosingCountries by rememberSaveable { mutableStateOf(false) }
    var choosingPlace by remember { mutableStateOf(false) }

    if (choosingCountries) {
        BackHandler { choosingCountries = false }
        LaunchedEffect(Unit) { viewModel.loadFirewallCountries() }
        CountriesPage(editor.countries, countries, onChange = {
            countries = it
            problem = null
        }, onDone = { choosingCountries = false }, contentPadding, modifier)
        return
    }

    val typed = { value: String -> problem = null; value }
    val noPorts = protocol == "icmp" || protocol == "igmp"
    SolarisPage(
        stringResource(if (form.index < 0) R.string.network_firewall_add_rule else R.string.network_firewall_edit_rule),
        onBack = viewModel::closeFirewallRule,
        modifier = modifier,
        contentPadding = contentPadding,
    ) {
        Spacer(Modifier.height(18.dp))
        GlassCard { ToggleRow(stringResource(R.string.network_firewall_rule_enabled), enabled, { enabled = it }) }

        SectionLabel(stringResource(R.string.network_firewall_ports))
        val portChoices = buildList {
            add(stringResource(R.string.network_firewall_ports_all))
            add(stringResource(R.string.network_firewall_ports_chosen))
            if (rule.apps) add(stringResource(R.string.network_firewall_ports_apps_chip))
        }
        Chips(portChoices, portsMode) {
            portsMode = it
            problem = null
        }
        when (portsMode) {
            PORTS_TYPED -> {
                Spacer(Modifier.height(10.dp))
                Chips(Protocols.map { if (it == FIREWALL_ALL) stringResource(R.string.network_firewall_protocol_all) else it.uppercase() }, Protocols.indexOf(protocol).coerceAtLeast(0)) {
                    protocol = Protocols[it]
                    problem = null
                }
                if (!noPorts) {
                    Spacer(Modifier.height(10.dp))
                    SolarisField(
                        ports,
                        { ports = typed(it) },
                        stringResource(R.string.network_firewall_port_list),
                        Inset,
                        placeholder = "22, 80, 8000-8100",
                        keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false),
                    )
                    Spacer(Modifier.height(10.dp))
                    Chips(
                        listOf(stringResource(R.string.network_firewall_port_destination), stringResource(R.string.network_firewall_port_source)),
                        if (fromSourcePort) 1 else 0,
                    ) { fromSourcePort = it == 1 }
                }
            }
            PORTS_APPS -> {
                Spacer(Modifier.height(8.dp))
                Hint(stringResource(R.string.network_firewall_apps_hint, rule.ports.replace(",", ", ")))
            }
        }

        SectionLabel(stringResource(R.string.network_firewall_source))
        Chips(
            listOf(
                stringResource(R.string.network_firewall_source_all),
                stringResource(R.string.network_firewall_source_ip),
                stringResource(R.string.network_firewall_source_range),
                stringResource(R.string.network_firewall_source_subnet),
                stringResource(R.string.network_firewall_source_countries),
            ),
            sourceMode,
        ) {
            sourceMode = it
            problem = null
        }
        val addressKeys = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false)
        when (Sources[sourceMode]) {
            "ip" -> {
                Spacer(Modifier.height(10.dp))
                SolarisField(address, { address = typed(it) }, stringResource(R.string.network_firewall_address), Inset, placeholder = "192.168.1.20", keyboard = addressKeys)
            }
            "iprange" -> {
                Spacer(Modifier.height(10.dp))
                SolarisField(rangeFrom, { rangeFrom = typed(it) }, stringResource(R.string.network_firewall_range_from), Inset, placeholder = "192.168.1.10", keyboard = addressKeys)
                Spacer(Modifier.height(10.dp))
                SolarisField(rangeTo, { rangeTo = typed(it) }, stringResource(R.string.network_firewall_range_to), Inset, placeholder = "192.168.1.50", keyboard = addressKeys)
            }
            "netmask" -> {
                Spacer(Modifier.height(10.dp))
                SolarisField(address, { address = typed(it) }, stringResource(R.string.network_firewall_address), Inset, placeholder = "192.168.1.0", keyboard = addressKeys)
                Spacer(Modifier.height(10.dp))
                SolarisField(mask, { mask = typed(it) }, stringResource(R.string.network_firewall_mask), Inset, placeholder = "255.255.255.0", keyboard = addressKeys)
            }
            "geoip" -> {
                Spacer(Modifier.height(10.dp))
                val names = countries.split(',').filter { it.isNotBlank() }.map { countryName(it) }
                GlassCard {
                    ValueRow(
                        stringResource(R.string.network_firewall_source_countries),
                        if (names.isEmpty()) stringResource(R.string.network_firewall_countries_none) else names.joinToString(", "),
                        onClick = { choosingCountries = true },
                    )
                }
            }
        }

        SectionLabel(stringResource(R.string.network_firewall_action))
        Chips(listOf(stringResource(R.string.network_firewall_allow), stringResource(R.string.network_firewall_deny)), if (allow) 0 else 1) { allow = it == 0 }

        if (places > 1) {
            SectionLabel(stringResource(R.string.network_firewall_order))
            GlassCard {
                ValueRow(
                    stringResource(R.string.network_firewall_position),
                    stringResource(R.string.network_firewall_position_value, position + 1, places),
                    onClick = { choosingPlace = true },
                )
                if (choosingPlace) {
                    DropMenu(
                        choices = (0 until places).map { place ->
                            MenuChoice(stringResource(R.string.network_firewall_position_value, place + 1, places), selected = place == position) { position = place }
                        },
                        onDismiss = { choosingPlace = false },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Hint(stringResource(R.string.network_firewall_order_hint))
        }

        problem?.let {
            Spacer(Modifier.height(10.dp))
            Text(stringResource(it), style = SolarisType.ReadingLabel, color = SolarisColors.BadgeRed, modifier = Modifier.padding(start = 14.dp))
        }
        Spacer(Modifier.height(16.dp))
        GradientButton(
            stringResource(R.string.network_firewall_rule_done),
            onClick = {
                val portList = firewallPorts(ports)
                val needsPorts = portsMode == PORTS_TYPED && !noPorts
                val maskText = firewallMask(mask)
                val source = Sources[sourceMode]
                problem = when {
                    needsPorts && portList == null -> R.string.network_firewall_ports_needed
                    source == "ip" && !isIpAddress(address) -> R.string.network_firewall_address_needed
                    source == "iprange" && (!isIpAddress(rangeFrom) || !isIpAddress(rangeTo)) -> R.string.network_firewall_address_needed
                    source == "netmask" && (!isIpAddress(address) || maskText == null) -> R.string.network_firewall_subnet_needed
                    source == "geoip" && countries.isBlank() -> R.string.network_firewall_country_needed
                    else -> null
                }
                if (problem == null) {
                    val kept = when (portsMode) {
                        PORTS_ALL -> rule.copy(portGroup = FIREWALL_ALL, ports = FIREWALL_ALL, portDirection = "", protocol = FIREWALL_ALL)
                        PORTS_TYPED -> rule.copy(
                            portGroup = "custom",
                            ports = if (needsPorts) portList.orEmpty() else "",
                            portDirection = if (needsPorts) (if (fromSourcePort) "source" else "destination") else "",
                            protocol = protocol,
                        )
                        else -> rule
                    }.copy(
                        enabled = enabled,
                        sourceGroup = source,
                        source = when (source) {
                            "ip" -> address.trim()
                            "iprange" -> "${rangeFrom.trim()}-${rangeTo.trim()}"
                            "netmask" -> "${address.trim()}/$maskText"
                            "geoip" -> countries
                            else -> FIREWALL_ALL
                        },
                        allow = allow,
                    )
                    viewModel.keepFirewallRule(kept, position)
                }
            },
            modifier = Inset.fillMaxWidth(),
        )
        Spacer(Modifier.height(120.dp))
    }
}

/** DSM's country list with a search; a switch per country. */
@Composable
private fun CountriesPage(
    codes: List<String>?,
    selected: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier,
) {
    var search by rememberSaveable { mutableStateOf("") }
    val chosen = selected.split(',').filter { it.isNotBlank() }.toSet()
    SolarisPage(stringResource(R.string.network_firewall_source_countries), onBack = onDone, modifier = modifier, contentPadding = contentPadding) {
        Spacer(Modifier.height(18.dp))
        SolarisField(search, { search = it }, stringResource(R.string.network_firewall_country_search), Inset)
        Spacer(Modifier.height(10.dp))
        if (codes == null) {
            LoadingRows(stringResource(R.string.network_firewall_countries_loading), Inset)
        } else {
            val named = codes.map { it to countryName(it) }.sortedBy { it.second }
            val words = search.trim()
            val shown = named.filter { (code, name) -> words.isEmpty() || name.contains(words, ignoreCase = true) || code.equals(words, ignoreCase = true) }
            GlassCard {
                Column {
                    shown.forEach { (code, name) ->
                        ToggleRow(
                            name,
                            checked = code in chosen,
                            onCheckedChange = { on -> onChange((if (on) chosen + code else chosen - code).sorted().joinToString(",")) },
                            body = code,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        GradientButton(stringResource(R.string.network_firewall_rule_done), onDone, Inset.fillMaxWidth())
        Spacer(Modifier.height(120.dp))
    }
}

@Composable
private fun Chips(labels: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    SolarisChipTabs(
        tabs = labels,
        selected = selected,
        onSelect = onSelect,
        modifier = Inset,
        equalWidths = true,
        textStyle = SolarisType.ChipSmall,
    )
}

@Composable
private fun Hint(text: String) {
    Text(text, style = SolarisType.ReadingLabel, color = SolarisColors.InkSecondary, modifier = Modifier.padding(horizontal = 14.dp))
}

@Composable
private fun adapterName(adapter: String, interfaces: List<NetInterface>): String = when (adapter) {
    FIREWALL_ALL_INTERFACES -> stringResource(R.string.network_firewall_all_interfaces)
    FIREWALL_VPN -> stringResource(R.string.network_firewall_vpn)
    else -> interfaceName(interfaces.firstOrNull { it.name == adapter } ?: NetInterface(adapter, "", false, "", "", 0, false))
}

@Composable
private fun portsText(rule: FirewallRule): String = when {
    rule.portGroup == FIREWALL_ALL -> stringResource(R.string.network_firewall_ports_all)
    rule.apps -> stringResource(R.string.network_firewall_ports_apps, rule.ports.replace(",", ", "))
    rule.protocol == "icmp" || rule.protocol == "igmp" -> rule.protocol.uppercase()
    else -> stringResource(
        if (rule.portDirection == "source") R.string.network_firewall_ports_source else R.string.network_firewall_ports_custom,
        if (rule.protocol == FIREWALL_ALL) stringResource(R.string.network_firewall_protocol_all) else rule.protocol.uppercase(),
        rule.ports.replace(",", ", "),
    )
}

@Composable
private fun sourceText(rule: FirewallRule): String = when (rule.sourceGroup) {
    FIREWALL_ALL -> stringResource(R.string.network_firewall_from_anywhere)
    "geoip" -> stringResource(R.string.network_firewall_from, rule.source.split(',').filter { it.isNotBlank() }.joinToString(", ") { countryName(it) })
    "iprange" -> stringResource(R.string.network_firewall_from_range, rule.source.substringBefore('-'), rule.source.substringAfter('-'))
    else -> stringResource(R.string.network_firewall_from, rule.source)
}

@Composable
private fun actionText(rule: FirewallRule): String {
    val action = stringResource(if (rule.allow) R.string.network_firewall_allow else R.string.network_firewall_deny)
    return if (rule.enabled) action else stringResource(R.string.network_firewall_rule_off, action)
}

/** The country's name in the phone's language; DSM's code when the phone does not know it. */
private fun countryName(code: String): String =
    runCatching { Locale.Builder().setRegion(code).build().displayCountry }.getOrNull()?.ifEmpty { null } ?: code
