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
import com.igprod.solaris.core.dsm.deleteDnsRecord
import com.igprod.solaris.core.dsm.dnsRecords
import com.igprod.solaris.core.dsm.dnsServer
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.setDnsResolution
import com.igprod.solaris.core.dsm.setDnsZone
import com.igprod.solaris.core.model.DnsRecord
import com.igprod.solaris.core.model.DnsServer
import com.igprod.solaris.core.model.DnsZone
import com.igprod.solaris.core.model.Failure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DnsServerUiState(
    val loading: Boolean = true,
    /** The resolution service and the zones; null while unread or when the NAS did not give them ([failure]). */
    val server: DnsServer? = null,
    val failure: Failure? = null,
    /** The zone whose records show, by its DSM id; null on the zone list. */
    val zone: String? = null,
    /** The records of [zone]; null while unread or when the read failed ([recordsFailure]). */
    val records: List<DnsRecord>? = null,
    val recordsFailure: Failure? = null,
    /** Zones ("zone:name"), records ("record:line") and the resolution service ([DnsServerViewModel.RESOLUTION]) with an action on its way. */
    val working: Set<String> = emptySet(),
    val notice: PageNotice? = null,
)

/** DNS Server: the resolution service, the zones (on, off, their records) and deleting a record. */
class DnsServerViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(DnsServerUiState())
    val uiState: StateFlow<DnsServerUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answer kept on the phone shows at once; the NAS is read right after.
        viewModelScope.launch {
            val server = repository.kept { it.dnsServer() }
            state.update { it.copy(server = it.server ?: server) }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true) }
            read()
            state.value.zone?.let { readRecords(it) }
            state.update { it.copy(loading = false) }
        }
    }

    private suspend fun read() {
        val result = attempt { repository.read { it.dnsServer() } }
        val failure = result.exceptionOrNull()?.failure()
        state.update { it.copy(server = result.getOrNull() ?: it.server.takeIf { failure != Failure.Missing }, failure = failure) }
    }

    private suspend fun readRecords(name: String) {
        val zone = state.value.server?.zones?.firstOrNull { it.name == name } ?: return
        val result = attempt { repository.read { it.dnsRecords(zone) } }
        state.update { current ->
            if (current.zone != name) {
                current
            } else {
                current.copy(records = result.getOrNull() ?: current.records, recordsFailure = result.exceptionOrNull()?.failure())
            }
        }
    }

    /** Opens the records of [zone]. */
    fun open(zone: DnsZone) {
        state.update { it.copy(zone = zone.name, records = null, recordsFailure = null) }
        viewModelScope.launch { readRecords(zone.name) }
    }

    /** Back to the zone list. */
    fun close() {
        state.update { it.copy(zone = null, records = null, recordsFailure = null) }
    }

    /** Zones turned on or off elsewhere show here too: reads again at once when the page shows again, then every few seconds. */
    suspend fun watch() = beat.run({ LiveRead.PAGE_MS }) { read() }

    fun setResolution(enabled: Boolean) = work(
        RESOLUTION,
        if (enabled) R.string.dns_resolution_started else R.string.dns_resolution_stopped,
        null,
        R.string.dns_failed,
    ) { repository.withClient { it.setDnsResolution(enabled) } }

    fun setZone(zone: DnsZone, enabled: Boolean) = work(
        "zone:${zone.name}",
        if (enabled) R.string.dns_zone_started else R.string.dns_zone_stopped,
        zone.domain.ifBlank { zone.name },
        R.string.dns_zone_failed,
    ) { repository.withClient { it.setDnsZone(zone, enabled) } }

    fun delete(zone: DnsZone, record: DnsRecord) = work(
        "record:${record.full}",
        R.string.dns_record_deleted,
        ownerName(record),
        R.string.dns_record_failed,
    ) {
        repository.withClient { it.deleteDnsRecord(zone, record) }
        readRecords(zone.name)
    }

    private fun work(key: String, @StringRes done: Int, subject: String?, @StringRes failed: Int, block: suspend () -> Unit) {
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
        /** The key of the resolution service's switch. */
        internal const val RESOLUTION = "resolution"

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { DnsServerViewModel(repository) }
        }
    }
}
