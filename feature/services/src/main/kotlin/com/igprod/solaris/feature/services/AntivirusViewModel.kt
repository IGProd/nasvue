package com.igprod.solaris.feature.services

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.AntivirusScan
import com.igprod.solaris.core.dsm.DsmClient
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.acknowledgeAntivirusScan
import com.igprod.solaris.core.dsm.antivirusSettings
import com.igprod.solaris.core.dsm.antivirusState
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.clearAntivirusWarning
import com.igprod.solaris.core.dsm.deleteQuarantined
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.pauseAntivirusScan
import com.igprod.solaris.core.dsm.quarantinedFiles
import com.igprod.solaris.core.dsm.restoreQuarantined
import com.igprod.solaris.core.dsm.retryAntivirusFiles
import com.igprod.solaris.core.dsm.saveAntivirusSettings
import com.igprod.solaris.core.dsm.startAntivirusScan
import com.igprod.solaris.core.dsm.stopAntivirusScan
import com.igprod.solaris.core.dsm.updateAntivirus
import com.igprod.solaris.core.model.AntivirusSettings
import com.igprod.solaris.core.model.AntivirusState
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.QuarantinedFile
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AntivirusUiState(
    val loading: Boolean = true,
    /** The Overview; null while unread or when the NAS did not give it ([failure]). */
    val antivirus: AntivirusState? = null,
    val failure: Failure? = null,
    val quarantine: List<QuarantinedFile>? = null,
    val settings: AntivirusSettings? = null,
    /** Actions on their way: the Overview's ("av:..."), the settings', and quarantined files' ("file:..."). */
    val working: Set<String> = emptySet(),
    val notice: PageNotice? = null,
)

internal val QuarantinedFile.key: String get() = "file:$volume/$name"
internal val QuarantinedFile.fileName: String get() = path.substringAfterLast('/')

/** A scan, an update or a second pass over infected files is under way: the Overview changes every few seconds. */
internal val AntivirusState.active: Boolean
    get() = scanning || updating || status == "reprocessing" || status == "installvirusdef"

/** Antivirus Essential: its scans, its virus definitions, the files in quarantine and its settings. */
class AntivirusViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(AntivirusUiState())
    val uiState: StateFlow<AntivirusUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val antivirus = repository.kept { it.antivirusState() }
            val quarantine = repository.kept { it.quarantinedFiles() }
            val settings = repository.kept { it.antivirusSettings() }
            state.update {
                it.copy(antivirus = it.antivirus ?: antivirus, quarantine = it.quarantine ?: quarantine, settings = it.settings ?: settings)
            }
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

    /** The Overview, the quarantine and the settings at once; a NAS without the package fails all three. */
    private suspend fun read() {
        val (overview, quarantine, settings) = coroutineScope {
            val overview = async { attempt { repository.read { it.antivirusState() } } }
            val quarantine = async { attempt { repository.read { it.quarantinedFiles() } } }
            val settings = async { attempt { repository.read { it.antivirusSettings() } } }
            Triple(overview.await(), quarantine.await(), settings.await())
        }
        val failure = overview.exceptionOrNull()?.failure()
        val gone = failure == Failure.Missing
        state.update {
            it.copy(
                antivirus = overview.getOrNull() ?: it.antivirus.takeIf { !gone },
                failure = failure,
                quarantine = quarantine.getOrNull() ?: it.quarantine.takeIf { !gone },
                settings = settings.getOrNull() ?: it.settings.takeIf { !gone },
            )
        }
    }

    private suspend fun readOverview() {
        val overview = attempt { repository.read { it.antivirusState() } }
        state.update { it.copy(antivirus = overview.getOrNull() ?: it.antivirus, failure = overview.exceptionOrNull()?.failure()) }
    }

    /** Reads again at once when the page shows again, then the Overview every 2 seconds while a scan or an update runs, everything every 5 otherwise. */
    suspend fun watch() = beat.run({ if (state.value.antivirus?.active == true) LiveRead.BUSY_MS else LiveRead.PAGE_MS }) {
        if (state.value.antivirus?.active == true) {
            readOverview()
            // The scan or update just ended: its quarantine and definitions show at once.
            if (state.value.antivirus?.active != true) read()
        } else {
            read()
        }
    }

    fun scan(scan: AntivirusScan) = work(
        OVERVIEW + "scan",
        if (scan == AntivirusScan.Full) R.string.antivirus_full_started else R.string.antivirus_system_started,
    ) { it.startAntivirusScan(scan) }

    fun pause(pause: Boolean) = work(OVERVIEW + "pause", if (pause) R.string.antivirus_paused else R.string.antivirus_resumed) {
        it.pauseAntivirusScan(pause)
    }

    fun stop() = work(OVERVIEW + "stop", R.string.antivirus_stopped) { it.stopAntivirusScan() }

    fun acknowledge() = work(OVERVIEW + "ack", R.string.antivirus_acknowledged) { it.acknowledgeAntivirusScan() }

    fun retry() = work(OVERVIEW + "retry", R.string.antivirus_retried) { it.retryAntivirusFiles() }

    fun clearWarning() = work(OVERVIEW + "clear", R.string.antivirus_cleared) { it.clearAntivirusWarning() }

    fun update() = work(OVERVIEW + "update", R.string.antivirus_update_started) { it.updateAntivirus() }

    /** Deleting and restoring run as a task on the NAS: the list is read again once it had time to finish. */
    fun delete(file: QuarantinedFile) =
        work(file.key, R.string.antivirus_file_deleted, file.fileName, R.string.antivirus_file_failed, TASK_MS) { it.deleteQuarantined(listOf(file)) }

    fun restore(file: QuarantinedFile) =
        work(file.key, R.string.antivirus_file_restored, file.fileName, R.string.antivirus_file_failed, TASK_MS) { it.restoreQuarantined(listOf(file)) }

    /** Shows the new settings at once; a refusal puts back what the NAS keeps. */
    fun save(settings: AntivirusSettings) {
        if (SETTINGS in state.value.working) return
        state.update { it.copy(settings = settings) }
        work(SETTINGS, R.string.antivirus_saved) { it.saveAntivirusSettings(settings) }
    }

    private fun work(
        key: String,
        @StringRes done: Int,
        subject: String? = null,
        @StringRes failed: Int = R.string.antivirus_failed,
        settle: Long = 0,
        block: suspend (DsmClient) -> Unit,
    ) {
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { block(it) } }
            if (result.isSuccess && settle > 0) delay(settle)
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
        /** Prefix of the Overview's actions, which share its busy state. */
        internal const val OVERVIEW = "av:"
        internal const val SETTINGS = "settings"
        private const val TASK_MS = 2_000L

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { AntivirusViewModel(repository) }
        }
    }
}
