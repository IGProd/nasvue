package com.igprod.solaris.feature.monitor

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.LinkState
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.LiveReading
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.LiveSample
import com.igprod.solaris.core.model.NasStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** What System Monitor shows: the shared live readings and the temperature and uptime of the NAS. */
data class MonitorUiState(
    val link: LinkState = LinkState.Connecting,
    /** Oldest first; each at the time the NAS took it ([SystemClock.elapsedRealtime]). */
    val readings: List<LiveReading> = emptyList(),
    /** How far behind the clock the charts draw, so their lines never wait for the next reading. */
    val delayMillis: Long = 1_000,
    /** Null until the NAS answered. */
    val status: NasStatus? = null,
    /** [SystemClock.elapsedRealtime] when [NasStatus.uptimeSeconds] was read, so the uptime counts on. */
    val statusReadAt: Long = 0,
) {
    val latest: LiveSample? get() = readings.lastOrNull()?.sample
}

/**
 * CPU, memory, drives and network from the readings Home started (so the charts are full at once),
 * temperature and uptime every [STATUS_MS].
 */
class MonitorViewModel(private val repository: NasRepository) : ViewModel() {

    private val status = flow<Pair<NasStatus?, Long>> {
        // What Home read last, so the tiles do not wait; then the NAS's own answers.
        emit(repository.status.value to 0L)
        while (true) {
            val fresh = try {
                repository.overview(checkUpdate = false)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (fresh != null) emit(fresh to SystemClock.elapsedRealtime())
            delay(if (fresh != null) STATUS_MS else RETRY_MS)
        }
    }

    val uiState: StateFlow<MonitorUiState> = combine(repository.liveHistory, status) { live, (nas, readAt) ->
        MonitorUiState(live.link, live.readings, live.delayMillis, nas, readAt)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        MonitorUiState(status = repository.status.value),
    )

    companion object {
        /** Charts show the last two minutes. */
        const val WINDOW_MS = 120_000L

        private const val STATUS_MS = LiveRead.HEAVY_MS
        private const val RETRY_MS = 10_000L
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { MonitorViewModel(repository) }
        }
    }
}
