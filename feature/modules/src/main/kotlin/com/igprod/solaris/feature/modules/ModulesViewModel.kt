package com.igprod.solaris.feature.modules

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasPackage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ModulesUiState(
    /** The packages installed on the NAS shown; null until known. */
    val apps: List<NasPackage>? = null,
    val failure: Failure? = null,
)

/**
 * The apps of the NAS for the Modules hub and Search: the installed packages every screen shares
 * ([NasRepository.packages]), read again each time the hub shows.
 */
class ModulesViewModel(private val repository: NasRepository) : ViewModel() {

    private val failure = MutableStateFlow<Failure?>(null)
    val uiState: StateFlow<ModulesUiState> = combine(repository.packages, failure) { apps, failure -> ModulesUiState(apps, failure) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ModulesUiState(repository.packages.value))
    private var reading: Job? = null

    /** Reads the apps again; what the hub shows stays until the answer comes. */
    fun refresh() {
        reading?.cancel()
        reading = viewModelScope.launch {
            failure.value = null
            attempt { repository.readPackages() }.onFailure { e -> failure.value = e.failure() }
        }
    }

    companion object {
        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { ModulesViewModel(repository) }
        }
    }
}
