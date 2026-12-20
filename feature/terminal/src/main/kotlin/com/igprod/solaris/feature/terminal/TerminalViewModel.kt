package com.igprod.solaris.feature.terminal

import android.app.Application
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.SshService
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.setSshService
import com.igprod.solaris.core.dsm.sshService
import com.igprod.solaris.core.model.Failure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TerminalUiState(
    /** DSM's SSH service; null while it is read. */
    val service: SshService? = null,
    val serviceFailure: Failure? = null,
    /** True while DSM turns SSH on or off. */
    val switching: Boolean = false,
    val switchFailure: Failure? = null,
    /** The sign-in could not be read from the phone (the NAS was removed meanwhile). */
    val loginFailure: Failure? = null,
    /** Connect was asked on the demo NAS, which has no shell to open. */
    val demoShell: Boolean = false,
)

/** The Terminal screen (Nasvue Pro): DSM's SSH service, then a shell in [Shells]. */
class TerminalViewModel(private val context: Application, private val repository: NasRepository) : ViewModel() {
    private val state = MutableStateFlow(TerminalUiState())
    val uiState: StateFlow<TerminalUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        load()
    }

    fun load() {
        state.update { it.copy(serviceFailure = null) }
        viewModelScope.launch {
            attempt { repository.withClient { it.sshService() } }
                .onSuccess { service -> state.update { it.copy(service = service) } }
                .onFailure { e -> state.update { it.copy(serviceFailure = e.failure()) } }
        }
    }

    /**
     * SSH turned on or off elsewhere (DSM's web pages, another phone) shows here too: read again at once when the page
     * shows again, then every few seconds while it shows.
     */
    suspend fun watch() = beat.run({ LiveRead.PAGE_MS }) {
        if (!state.value.switching) {
            attempt { repository.withClient { it.sshService() } }
                .onSuccess { service -> state.update { if (it.switching) it else it.copy(service = service, serviceFailure = null) } }
        }
    }

    /** Turns DSM's SSH service on or off, then reads it again. */
    fun setSsh(enabled: Boolean) {
        if (state.value.switching) return
        state.update { it.copy(switching = true, switchFailure = null) }
        viewModelScope.launch {
            attempt { repository.withClient { client -> client.setSshService(enabled); client.sshService() } }
                .onSuccess { service -> state.update { it.copy(service = service, switching = false) } }
                .onFailure { e -> state.update { it.copy(switching = false, switchFailure = e.failure()) } }
        }
    }

    /** Opens a shell on the NAS in use with its saved account, on DSM's SSH port. */
    fun connect() {
        val service = state.value.service ?: return
        // The demo NAS has no SSH server: the page says so, where reaching it would fail as if the NAS were away.
        if (repository.saved.value?.endpoint?.isDemo == true) {
            state.update { it.copy(demoShell = true) }
            return
        }
        state.update { it.copy(loginFailure = null, demoShell = false) }
        viewModelScope.launch {
            attempt { repository.shellLogin() }
                .onSuccess { login -> Shells.open(context, login, service.port) }
                .onFailure { e -> state.update { it.copy(loginFailure = e.failure()) } }
        }
    }

    fun disconnect() = Shells.close()

    companion object {
        fun factory(context: Context, repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { TerminalViewModel(context.applicationContext as Application, repository) }
        }
    }
}
