package com.igprod.solaris.feature.services

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.clearDhcpClients
import com.igprod.solaris.core.dsm.dhcpServer
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.setDhcpServer
import com.igprod.solaris.core.model.DhcpInterface
import com.igprod.solaris.core.model.Failure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DhcpServerUiState(
    val loading: Boolean = true,
    /** The wired interfaces with their servers; null while unread or when the NAS did not give them ([failure]). */
    val interfaces: List<DhcpInterface>? = null,
    val failure: Failure? = null,
    /** Interfaces ("if:eth0") and leases ("lease:mac") with an action on its way. */
    val working: Set<String> = emptySet(),
    val notice: PageNotice? = null,
)

/** One device of an interface's list: its lease, its reserved address, or both. */
internal data class DhcpDevice(val mac: String, val ip: String, val hostname: String, val expires: String, val leased: Boolean, val reserved: Boolean)

/** The leases and the reservations of [this] in one list, as the package's client list merges them. */
internal val DhcpInterface.devices: List<DhcpDevice>
    get() {
        val kept = reservations.associateBy { it.mac.lowercase() }
        val leased = clients.map { client ->
            val reservation = kept[client.mac.lowercase()]
            DhcpDevice(client.mac, reservation?.ip ?: client.ip, reservation?.hostname?.ifBlank { null } ?: client.hostname, client.expires, leased = true, reserved = reservation != null)
        }
        val leasedMacs = clients.map { it.mac.lowercase() }.toSet()
        val waiting = reservations.filter { it.mac.lowercase() !in leasedMacs }.map { DhcpDevice(it.mac, it.ip, it.hostname, "", leased = false, reserved = true) }
        return leased + waiting
    }

/** DHCP Server: each wired interface's server, its ranges, the devices it lent an address to, and turning it on or off. */
class DhcpServerViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(DhcpServerUiState())
    val uiState: StateFlow<DhcpServerUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answer kept on the phone shows at once; the NAS is read right after.
        viewModelScope.launch {
            val interfaces = repository.kept { it.dhcpServer() }
            state.update { it.copy(interfaces = it.interfaces ?: interfaces) }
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
        val result = attempt { repository.read { it.dhcpServer() } }
        val failure = result.exceptionOrNull()?.failure()
        state.update { it.copy(interfaces = result.getOrNull() ?: it.interfaces.takeIf { failure != Failure.Missing }, failure = failure) }
    }

    /** Leases come and go: reads again at once when the page shows again, then every few seconds while it shows. */
    suspend fun watch() = beat.run({ LiveRead.PAGE_MS }) { read() }

    fun setEnabled(item: DhcpInterface, name: String, enabled: Boolean) = work(
        "if:${item.ifname}",
        if (enabled) R.string.dhcp_started else R.string.dhcp_stopped,
        name,
        R.string.dhcp_failed,
    ) { repository.withClient { it.setDhcpServer(item.ifname, enabled) } }

    internal fun clearLease(device: DhcpDevice, name: String) = work("lease:${device.mac}", R.string.dhcp_lease_cleared, name, R.string.dhcp_failed) {
        repository.withClient { it.clearDhcpClients(listOf(device.mac)) }
    }

    private fun work(key: String, @StringRes done: Int, subject: String, @StringRes failed: Int, block: suspend () -> Unit) {
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { block() }
            read()
            state.update { current ->
                current.copy(
                    working = current.working - key,
                    notice = result.exceptionOrNull()?.let { PageNotice(failed, subject, it.failure()) } ?: PageNotice(done, subject),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    companion object {

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { DhcpServerViewModel(repository) }
        }
    }
}
