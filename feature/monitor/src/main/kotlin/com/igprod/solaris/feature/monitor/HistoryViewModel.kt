package com.igprod.solaris.feature.monitor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.DsmError
import com.igprod.solaris.core.dsm.HistoryRange
import com.igprod.solaris.core.dsm.HistoryResource
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.UsageHistory
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.keepUsageHistory
import com.igprod.solaris.core.dsm.usageHistory
import com.igprod.solaris.core.dsm.usageHistoryKept
import com.igprod.solaris.core.model.Failure
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HistoryUiState(
    /** Whether DSM keeps usage history; null while it is read. */
    val kept: Boolean? = null,
    val keptFailure: Failure? = null,
    /** True while DSM turns usage history on. */
    val switching: Boolean = false,
    val switchFailure: Failure? = null,
    val range: HistoryRange = HistoryRange.Week,
    /** The history of the tab's resource over [range]; null while it is read. */
    val history: UsageHistory? = null,
    val failure: Failure? = null,
)

/** History charts of the Monitor tabs (Nasvue Pro): DSM's usage history, each span read once per visit. */
class HistoryViewModel(private val repository: NasRepository) : ViewModel() {
    private val state = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = state.asStateFlow()

    private val read = mutableMapOf<Pair<HistoryResource, HistoryRange>, UsageHistory>()
    private var resource: HistoryResource? = null
    private var loading: Job? = null

    /** Shows the history of [resource] over [range]: as read before on this visit, or from DSM. */
    fun show(resource: HistoryResource, range: HistoryRange = state.value.range) {
        this.resource = resource
        state.update { it.copy(range = range, history = read[resource to range], failure = null) }
        load()
    }

    fun retry() {
        state.update { it.copy(keptFailure = null, failure = null) }
        load()
    }

    /** Turns DSM's usage history on, then reads the setting and the history again. */
    fun keepHistory() {
        if (state.value.switching) return
        state.update { it.copy(switching = true, switchFailure = null) }
        viewModelScope.launch {
            attempt { repository.withClient { client -> client.keepUsageHistory(true); client.usageHistoryKept() } }
                .onSuccess { kept ->
                    state.update { it.copy(switching = false, kept = kept) }
                    load()
                }
                .onFailure { e -> state.update { it.copy(switching = false, switchFailure = e.failure()) } }
        }
    }

    private fun load() {
        val resource = resource ?: return
        val range = state.value.range
        if (state.value.kept != null && (resource to range) in read) return
        loading?.cancel()
        loading = viewModelScope.launch {
            val kept = state.value.kept ?: attempt { repository.withClient { it.usageHistoryKept() } }
                // A DSM without the setting may still answer the history itself.
                .recoverCatching { e -> if (e is DsmError.Unsupported) true else throw e }
                .onFailure { e -> state.update { it.copy(keptFailure = e.failure()) } }
                .getOrNull() ?: return@launch
            state.update { it.copy(kept = kept, keptFailure = null) }
            if (!kept) return@launch
            attempt { repository.withClient { it.usageHistory(resource, range) } }
                .onSuccess { history ->
                    read[resource to range] = history
                    if (this@HistoryViewModel.resource == resource && state.value.range == range) {
                        state.update { it.copy(history = history) }
                    }
                }
                .onFailure { e -> state.update { it.copy(failure = e.failure()) } }
        }
    }

    companion object {
        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { HistoryViewModel(repository) }
        }
    }
}
