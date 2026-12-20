package com.igprod.solaris.feature.monitor

import com.igprod.solaris.core.dsm.DdnsDraft
import com.igprod.solaris.core.dsm.DdnsProvider
import com.igprod.solaris.core.dsm.DsmClient
import com.igprod.solaris.core.dsm.DsmError
import com.igprod.solaris.core.dsm.FIREWALL_ALL_INTERFACES
import com.igprod.solaris.core.dsm.FIREWALL_BLOCKS_THIS_DEVICE
import com.igprod.solaris.core.dsm.FirewallProfile
import com.igprod.solaris.core.dsm.FirewallRule
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.ProxyRule
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.cloneFirewallProfile
import com.igprod.solaris.core.dsm.ddnsProviders
import com.igprod.solaris.core.dsm.deleteDdns
import com.igprod.solaris.core.dsm.deleteFirewallProfile
import com.igprod.solaris.core.dsm.deleteProxyRule
import com.igprod.solaris.core.dsm.disableFirewall
import com.igprod.solaris.core.dsm.disconnectVpn
import com.igprod.solaris.core.dsm.enableFirewall
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.firewallCountries
import com.igprod.solaris.core.dsm.firewallProfile
import com.igprod.solaris.core.dsm.firewallProfiles
import com.igprod.solaris.core.dsm.network
import com.igprod.solaris.core.dsm.proxyRules
import com.igprod.solaris.core.dsm.saveDdns
import com.igprod.solaris.core.dsm.saveFirewallProfile
import com.igprod.solaris.core.dsm.saveProxyRule
import com.igprod.solaris.core.dsm.setQuickConnect
import com.igprod.solaris.core.dsm.updateDdns
import com.igprod.solaris.core.model.DdnsRecord
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasNetwork
import com.igprod.solaris.core.model.VpnConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NetworkNotice(@StringRes val text: Int, val subject: String, val failure: Failure? = null)

/** What the Network screen shows. */
data class NetworkUiState(
    val loading: Boolean = true,
    /** Null until the NAS answers; the last answer stays while a later read fails. */
    val network: NasNetwork? = null,
    val failure: Failure? = null,
    /** VPN connections ("vpn:id") being disconnected. */
    val working: Set<String> = emptySet(),
    val notice: NetworkNotice? = null,
    /** The DDNS form while it shows. */
    val ddnsEditor: DdnsEditing? = null,
    /** The firewall's profiles, once the Firewall page read them. */
    val firewallProfiles: List<String>? = null,
    /** The reverse proxy rules, once the Reverse Proxy page read them. */
    val proxyRules: List<ProxyRule>? = null,
    /** The reverse proxy form while it shows. */
    val proxyEditor: ProxyEditing? = null,
    /** The firewall profile editor while it shows. */
    val firewallEditor: FirewallEditing? = null,
)

/**
 * The firewall profile editor: the profile as DSM sent it ([original], null for a new one), the
 * changes made to it, the adapter whose rules show, the rule form, and the save.
 */
data class FirewallEditing(
    val original: FirewallProfile?,
    val profile: FirewallProfile,
    val adapter: String = FIREWALL_ALL_INTERFACES,
    val rule: FirewallRuleEditing? = null,
    /** False until DSM sent the profile: an editor on a profile it could not read changes nothing. */
    val ready: Boolean = true,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val failure: Failure? = null,
    /** DSM refused to apply the saved rules: they would block this phone. */
    val blocksPhone: Boolean = false,
    /** The country codes DSM knows, once a rule's country list opened. */
    val countries: List<String>? = null,
) {
    val changed: Boolean get() = original == null || original != profile
}

/** The rule form: the rule's place in its list (-1 for a new rule) and the rule. */
data class FirewallRuleEditing(val index: Int, val rule: FirewallRule)

internal fun firewallKey(profile: String): String = "fwprofile:$profile"

/** The reverse proxy form on [rule] (a new one has no UUID), and its save. */
data class ProxyEditing(val rule: ProxyRule, val failure: Failure? = null, val saving: Boolean = false)

internal val ProxyRule.key: String get() = "proxy:$uuid"

/** The DDNS form: the [record] changed (null for a new one), DSM's [providers] once read, and the save. */
data class DdnsEditing(
    val record: DdnsRecord? = null,
    val providers: List<DdnsProvider>? = null,
    val failure: Failure? = null,
    val saving: Boolean = false,
)

internal val VpnConnection.key: String get() = "vpn:$id:$user"
internal val DdnsRecord.key: String get() = "ddns:$provider"

/** The network of the NAS, read again now and then while the screen shows. */
class NetworkViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(NetworkUiState())
    val uiState: StateFlow<NetworkUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val kept = repository.kept { it.network() } ?: return@launch
            state.update { if (it.network == null) it.copy(network = kept) else it }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true) }
            read()
            state.update { it.copy(loading = false) }
        }
    }

    private suspend fun read() {
        val result = attempt { repository.read { it.network() } }
        state.update { it.copy(network = result.getOrNull() ?: it.network, failure = result.exceptionOrNull()?.failure()) }
    }

    suspend fun watch() = beat.run({ LiveRead.HEAVY_MS }) { read() }

    fun disconnect(connection: VpnConnection) {
        val key = connection.key
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.disconnectVpn(connection) } }
            read()
            state.update { current ->
                current.copy(
                    working = current.working - key,
                    notice = result.exceptionOrNull()?.let { NetworkNotice(R.string.network_vpn_failed, connection.user, it.failure()) }
                        ?: NetworkNotice(R.string.network_vpn_disconnected, connection.user),
                )
            }
        }
    }

    /** Turns QuickConnect on or off; the screen asked first. */
    fun setQuickConnect(on: Boolean) {
        val id = state.value.network?.quickConnectId.orEmpty()
        if (on && id.isEmpty()) {
            state.update { it.copy(notice = NetworkNotice(R.string.network_quickconnect_no_id, "")) }
            return
        }
        change(QUICKCONNECT_KEY, { it.setQuickConnect(on, id) }) { failure ->
            when {
                failure != null -> NetworkNotice(R.string.network_quickconnect_failed, id, failure)
                on -> NetworkNotice(R.string.network_quickconnect_turned_on, id)
                else -> NetworkNotice(R.string.network_quickconnect_turned_off, id)
            }
        }
    }

    /** Turns the firewall on with its profile, or off; the screen asked first. */
    fun setFirewall(on: Boolean) {
        val profile = state.value.network?.firewallProfile?.ifEmpty { null } ?: DEFAULT_PROFILE
        change(FIREWALL_KEY, { if (on) it.enableFirewall(profile) else it.disableFirewall() }) { failure ->
            when {
                failure != null -> NetworkNotice(R.string.network_firewall_failed, profile, failure)
                on -> NetworkNotice(R.string.network_firewall_turned_on, profile)
                else -> NetworkNotice(R.string.network_firewall_turned_off, profile)
            }
        }
    }

    /** Applies another firewall profile, as DSM's Firewall page does; the firewall stays on. */
    fun applyFirewallProfile(profile: String) = change(FIREWALL_KEY, { it.enableFirewall(profile) }) { failure ->
        if (failure != null) {
            NetworkNotice(R.string.network_firewall_apply_failed, profile, failure)
        } else {
            NetworkNotice(R.string.network_firewall_applied, profile)
        }
    }

    /** Reads the firewall's profiles for the Firewall page; a failed read leaves the list out. */
    fun loadFirewallProfiles() {
        viewModelScope.launch {
            attempt { repository.withClient { it.firewallProfiles() } }.onSuccess { names ->
                state.update { it.copy(firewallProfiles = names) }
            }
        }
    }

    /** Opens the profile editor on the profile [name], read from DSM, or on a new profile. */
    fun openFirewallEditor(name: String?) {
        if (name == null) {
            state.update { it.copy(firewallEditor = FirewallEditing(original = null, profile = FirewallProfile(""))) }
            return
        }
        val placeholder = FirewallProfile(name)
        state.update { it.copy(firewallEditor = FirewallEditing(placeholder, placeholder, ready = false, loading = true)) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.firewallProfile(name) } }
            state.update { current ->
                val editor = current.firewallEditor?.takeIf { !it.ready && it.profile.name == name } ?: return@update current
                current.copy(
                    firewallEditor = result.fold(
                        onSuccess = { editor.copy(original = it, profile = it, ready = true, loading = false) },
                        onFailure = { editor.copy(loading = false, failure = it.failure()) },
                    ),
                )
            }
        }
    }

    fun closeFirewallEditor() {
        state.update { it.copy(firewallEditor = null) }
    }

    /** Changes the profile being edited: its name, an adapter's rules, the adapter shown, the rule form. */
    fun editFirewall(change: (FirewallEditing) -> FirewallEditing) {
        state.update { current ->
            val editor = current.firewallEditor?.takeIf { it.ready && !it.saving } ?: return@update current
            current.copy(firewallEditor = change(editor).copy(failure = null, blocksPhone = false))
        }
    }

    /** Opens the rule form on the rule at [index] of the list shown, or on a new rule (-1). */
    fun openFirewallRule(index: Int) = editFirewall { editor ->
        editor.copy(rule = FirewallRuleEditing(index, editor.profile.rules(editor.adapter).rules.getOrNull(index) ?: FirewallRule()))
    }

    fun closeFirewallRule() = editFirewall { it.copy(rule = null) }

    /** Puts the rule of the form in the list shown, at [position] from the top. */
    fun keepFirewallRule(rule: FirewallRule, position: Int) = editFirewall { editor ->
        val form = editor.rule ?: return@editFirewall editor
        val list = editor.profile.rules(editor.adapter)
        val rules = list.rules.toMutableList()
        if (form.index in rules.indices) rules.removeAt(form.index)
        rules.add(position.coerceIn(0, rules.size), rule)
        editor.copy(profile = editor.profile.with(list.copy(rules = rules)), rule = null)
    }

    fun removeFirewallRule(index: Int) = editFirewall { editor ->
        val list = editor.profile.rules(editor.adapter)
        editor.copy(profile = editor.profile.with(list.copy(rules = list.rules.filterIndexed { place, _ -> place != index })))
    }

    /** Reads the countries a rule can name, once per editor. */
    fun loadFirewallCountries() {
        if (state.value.firewallEditor?.countries != null) return
        viewModelScope.launch {
            attempt { repository.withClient { it.firewallCountries() } }.onSuccess { codes ->
                state.update { current -> current.firewallEditor?.let { current.copy(firewallEditor = it.copy(countries = codes)) } ?: current }
            }
        }
    }

    /** True when [editor]'s profile is the one in use while the firewall is on: saving it applies it. */
    fun appliesOnSave(editor: FirewallEditing): Boolean {
        val network = state.value.network ?: return false
        return editor.original != null && network.firewall == true && network.firewallProfile == editor.original.name
    }

    /** Saves the profile being edited; the screen asked first when DSM applies it at once. */
    fun saveFirewallEditor() {
        val editor = state.value.firewallEditor ?: return
        if (editor.saving || !editor.ready) return
        val apply = appliesOnSave(editor)
        state.update { it.copy(firewallEditor = editor.copy(saving = true, failure = null, blocksPhone = false)) }
        viewModelScope.launch {
            val error = attempt { repository.withClient { it.saveFirewallProfile(editor.original, editor.profile, apply) } }.exceptionOrNull()
            loadFirewallProfiles()
            if (error == null) {
                val saved = if (apply) R.string.network_firewall_saved_applied else R.string.network_firewall_saved
                state.update { it.copy(firewallEditor = null, notice = NetworkNotice(saved, editor.profile.name)) }
                read()
            } else {
                val blocked = (error as? DsmError.Api)?.code == FIREWALL_BLOCKS_THIS_DEVICE
                state.update { current ->
                    current.copy(firewallEditor = current.firewallEditor?.copy(saving = false, failure = error.failure(), blocksPhone = blocked))
                }
            }
        }
    }

    /** Copies the profile [name] as [copy]. */
    fun cloneFirewallProfile(name: String, copy: String) = change(
        firewallKey(name),
        { client ->
            client.cloneFirewallProfile(name, copy)
            val names = client.firewallProfiles()
            state.update { it.copy(firewallProfiles = names) }
        },
    ) { failure ->
        failure?.let { NetworkNotice(R.string.network_firewall_clone_failed, name, it) } ?: NetworkNotice(R.string.network_firewall_cloned, copy)
    }

    /** Deletes the profile [name]; the screen asked first, and never offers the profile in use. */
    fun deleteFirewallProfile(name: String) = change(
        firewallKey(name),
        { client ->
            client.deleteFirewallProfile(name)
            val names = client.firewallProfiles()
            state.update { current ->
                current.copy(firewallProfiles = names, firewallEditor = current.firewallEditor?.takeUnless { it.original?.name == name })
            }
        },
    ) { failure ->
        failure?.let { NetworkNotice(R.string.network_firewall_delete_failed, name, it) } ?: NetworkNotice(R.string.network_firewall_deleted, name)
    }

    /** Reads the reverse proxy rules for their page; a failed read keeps the last list. */
    fun loadProxyRules() {
        viewModelScope.launch {
            attempt { repository.withClient { it.proxyRules() } }.onSuccess { rules ->
                state.update { it.copy(proxyRules = rules) }
            }
        }
    }

    /** Opens the reverse proxy form on [rule], or on a new rule. */
    fun openProxyEditor(rule: ProxyRule?) {
        state.update { it.copy(proxyEditor = ProxyEditing(rule ?: ProxyRule())) }
    }

    fun closeProxyEditor() {
        state.update { it.copy(proxyEditor = null) }
    }

    fun saveProxyRule(rule: ProxyRule) {
        val editor = state.value.proxyEditor ?: return
        if (editor.saving) return
        state.update { it.copy(proxyEditor = editor.copy(saving = true, failure = null)) }
        viewModelScope.launch {
            val error = attempt {
                repository.withClient { client ->
                    client.saveProxyRule(rule)
                    val rules = client.proxyRules()
                    state.update { it.copy(proxyRules = rules) }
                }
            }.exceptionOrNull()
            if (error == null) {
                state.update { it.copy(proxyEditor = null, notice = NetworkNotice(R.string.network_proxy_saved, rule.sourceHost)) }
                read()
            } else {
                state.update { current -> current.copy(proxyEditor = current.proxyEditor?.copy(saving = false, failure = error.failure())) }
            }
        }
    }

    fun deleteProxyRule(rule: ProxyRule) = change(
        rule.key,
        { client ->
            client.deleteProxyRule(rule.uuid)
            val rules = client.proxyRules()
            state.update { it.copy(proxyRules = rules) }
        },
    ) { failure ->
        if (failure != null) {
            NetworkNotice(R.string.network_proxy_delete_failed, rule.sourceHost, failure)
        } else {
            NetworkNotice(R.string.network_proxy_deleted, rule.sourceHost)
        }
    }

    /** Gives QuickConnect a new ID; DSM keeps it on. */
    fun renameQuickConnect(id: String) = change(QUICKCONNECT_KEY, { it.setQuickConnect(true, id) }) { failure ->
        if (failure != null) {
            NetworkNotice(R.string.network_quickconnect_id_failed, id, failure)
        } else {
            NetworkNotice(R.string.network_quickconnect_id_changed, id)
        }
    }

    /** Opens the DDNS form on [record], or on a new hostname; a new one reads DSM's providers. */
    fun openDdnsEditor(record: DdnsRecord?) {
        state.update { it.copy(ddnsEditor = DdnsEditing(record)) }
        if (record != null) return
        viewModelScope.launch {
            val providers = attempt { repository.withClient { it.ddnsProviders() } }
            state.update { current ->
                val editor = current.ddnsEditor ?: return@update current
                current.copy(
                    ddnsEditor = providers.fold(
                        onSuccess = { editor.copy(providers = it) },
                        onFailure = { editor.copy(failure = it.failure()) },
                    ),
                )
            }
        }
    }

    fun saveDdns(draft: DdnsDraft) {
        val editor = state.value.ddnsEditor ?: return
        if (editor.saving) return
        state.update { it.copy(ddnsEditor = editor.copy(saving = true, failure = null)) }
        viewModelScope.launch {
            val error = attempt { repository.withClient { it.saveDdns(draft, adding = editor.record == null) } }.exceptionOrNull()
            if (error == null) {
                state.update { it.copy(ddnsEditor = null, notice = NetworkNotice(R.string.network_ddns_saved, draft.hostname)) }
                read()
            } else {
                state.update { current -> current.copy(ddnsEditor = current.ddnsEditor?.copy(saving = false, failure = error.failure())) }
            }
        }
    }

    fun closeDdnsEditor() {
        state.update { it.copy(ddnsEditor = null) }
    }

    /** Sends the NAS's address to every DDNS provider now. */
    fun updateDdns() = change(DDNS_KEY, { it.updateDdns() }) { failure ->
        failure?.let { NetworkNotice(R.string.network_ddns_update_failed, "", it) } ?: NetworkNotice(R.string.network_ddns_updated, "")
    }

    /** Deletes a DDNS record; the screen asked first. */
    fun deleteDdns(record: DdnsRecord) = change(record.key, { it.deleteDdns(record) }) { failure ->
        failure?.let { NetworkNotice(R.string.network_ddns_delete_failed, record.host, it) } ?: NetworkNotice(R.string.network_ddns_deleted, record.host)
    }

    private fun change(key: String, action: suspend (DsmClient) -> Unit, notice: (Failure?) -> NetworkNotice) {
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val error = attempt { repository.withClient { action(it) } }.exceptionOrNull()
            read()
            val shown = if ((error as? DsmError.Api)?.code == FIREWALL_BLOCKS_THIS_DEVICE) {
                NetworkNotice(R.string.network_firewall_blocks_phone, "")
            } else {
                notice(error?.failure())
            }
            state.update { it.copy(working = it.working - key, notice = shown) }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    companion object {
        internal const val QUICKCONNECT_KEY = "quickconnect"
        internal const val FIREWALL_KEY = "firewall"
        internal const val DDNS_KEY = "ddns"
        private const val DEFAULT_PROFILE = "default"

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { NetworkViewModel(repository) }
        }
    }
}
