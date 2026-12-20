package com.igprod.solaris.feature.services

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.generateStorageReport
import com.igprod.solaris.core.dsm.storageReports
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.StorageReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StorageAnalyzerUiState(
    val loading: Boolean = true,
    /** Storage Analyzer's reports; null while unread or when the NAS did not give them ([failure]). */
    val reports: List<StorageReport>? = null,
    val failure: Failure? = null,
    /** Reports asked to be made now, until the NAS answers. */
    val working: Set<Int> = emptySet(),
    val notice: PageNotice? = null,
)

/** Storage Analyzer: its reports, when they run, and making one now. */
class StorageAnalyzerViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(StorageAnalyzerUiState())
    val uiState: StateFlow<StorageAnalyzerUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answer kept on the phone shows at once; the NAS is read right after.
        viewModelScope.launch {
            val reports = repository.kept { it.storageReports() }
            state.update { it.copy(reports = it.reports ?: reports) }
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
        val result = attempt { repository.read { it.storageReports() } }
        val failure = result.exceptionOrNull()?.failure()
        state.update {
            it.copy(reports = result.getOrNull() ?: it.reports.takeIf { failure != Failure.Missing }, failure = failure)
        }
    }

    /** Reads again at once when the page shows again, then every 2 seconds while a report is being made, every 5 otherwise. */
    suspend fun watch() = beat.run({ if (state.value.reports.orEmpty().any { it.running }) LiveRead.BUSY_MS else LiveRead.PAGE_MS }) { read() }

    /** DSM's "Generate report now": the NAS gathers the data, then the report is ready to open in DSM. */
    fun makeNow(report: StorageReport) {
        if (report.id in state.value.working) return
        state.update { it.copy(working = it.working + report.id) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.generateStorageReport(report.id) } }
            read()
            state.update { current ->
                current.copy(
                    working = current.working - report.id,
                    notice = result.exceptionOrNull()?.let { PageNotice(R.string.analyzer_report_failed, report.name, it.failure()) }
                        ?: PageNotice(R.string.analyzer_report_started, report.name),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    companion object {

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { StorageAnalyzerViewModel(repository) }
        }
    }
}
