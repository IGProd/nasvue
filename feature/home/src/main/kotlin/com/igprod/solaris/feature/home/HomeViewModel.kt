package com.igprod.solaris.feature.home

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.DsmError
import com.igprod.solaris.core.dsm.LinkState
import com.igprod.solaris.core.dsm.LiveHistory
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.SavedNas
import com.igprod.solaris.core.dsm.needsSignIn
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/** Where the link to the NAS stands. */
enum class Connection {
    /** First answer not there yet: Home shows the saved name and model. */
    Connecting,

    /** Values are fresh from the NAS. */
    Live,

    /** The NAS did not answer the last time; Home keeps the last values. */
    Offline,

    /** DSM refused the saved sign-in (password changed, 2-step code needed, account blocked). */
    SignInNeeded,
}

/**
 * The live readings Home draws and counts with, oldest first: CPU and RAM in percent, the whole
 * NAS's network traffic in bytes per second.
 */
data class LiveLines(
    /** [SystemClock.elapsedRealtime] of each reading, for the time axis. */
    val times: List<Long> = emptyList(),
    val cpu: List<Float> = emptyList(),
    val ram: List<Float> = emptyList(),
    val received: List<Float> = emptyList(),
    val sent: List<Float> = emptyList(),
    /** How far behind the clock the chart draws, so its line never waits for the next reading. */
    val delayMillis: Long = 1_000,
)

data class HomeUiState(
    val nas: NasStatus,
    val connection: Connection,
    val live: LiveLines = LiveLines(),
    /** [SystemClock.elapsedRealtime] when [NasStatus.uptimeSeconds] was read, so the screen can count on. */
    val uptimeReadAt: Long = 0L,
    /** The NAS shown is the demo NAS (sample data, no NAS): Home says so. */
    val demo: Boolean = false,
)

/** The dashboard part of Home: temperature, storage, health, updates. */
private data class Overview(val nas: NasStatus, val connection: Connection, val readAt: Long)

/**
 * Keeps Home live while it is visible, as DSM's Resource Monitor does: CPU, memory and network once
 * a second from the shared live readings (the chart keeps its history across screens), the rest of
 * the dashboard every [OVERVIEW_MS], the DSM update check every [UPDATE_CHECK_MS]. After a failure it
 * tries again every [RETRY_MS].
 */
class HomeViewModel(private val repository: NasRepository) : ViewModel() {

    private val overview = flow {
        var last = placeholder(repository.saved.value)
        var updateCheckedAt = 0L
        var readAt = 0L
        while (true) {
            val connection = try {
                val checkUpdate = System.currentTimeMillis() - updateCheckedAt > UPDATE_CHECK_MS
                val fresh = repository.overview(checkUpdate)
                // The NAS asks the Synology update server: at most every 30 minutes, answered or not.
                if (checkUpdate) updateCheckedAt = System.currentTimeMillis()
                last = if (checkUpdate) fresh else fresh.copy(update = last.update, updateVersion = last.updateVersion)
                readAt = SystemClock.elapsedRealtime()
                Connection.Live
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is DsmError && e.needsSignIn()) Connection.SignInNeeded else Connection.Offline
            }
            emit(Overview(last, connection, readAt))
            delay(if (connection == Connection.Live) OVERVIEW_MS else RETRY_MS)
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(overview, repository.liveHistory) { overview, live ->
        val latest = live.latest
        val nas = if (latest == null) overview.nas else overview.nas.copy(cpuPercent = latest.cpuPercent, ramPercent = latest.ramPercent)
        HomeUiState(nas, connection(overview.connection, live), lines(live), overview.readAt, demo = isDemo())
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        HomeUiState(placeholder(repository.saved.value), Connection.Connecting, demo = isDemo()),
    )

    private fun isDemo(): Boolean = repository.saved.value?.endpoint?.isDemo == true

    companion object {
        /** Time the traffic chart shows: the last minute. */
        const val TRAFFIC_WINDOW_MS = 60_000L

        // Temperature, storage and health: read again every few seconds while Home shows (every page live).
        private const val OVERVIEW_MS = LiveRead.HEAVY_MS
        private const val RETRY_MS = 10_000L
        private const val UPDATE_CHECK_MS = 30 * 60_000L
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { HomeViewModel(repository) }
        }
    }
}

/** Live once readings come in; a refused sign-in or a silent NAS wins over older good news. */
private fun connection(overview: Connection, live: LiveHistory): Connection = when {
    overview == Connection.SignInNeeded || live.link == LinkState.SignInNeeded -> Connection.SignInNeeded
    live.link == LinkState.Live -> Connection.Live
    live.link == LinkState.Offline -> Connection.Offline
    else -> overview
}

private fun lines(live: LiveHistory): LiveLines {
    val readings = live.readings
    return LiveLines(
        times = readings.map { it.at },
        cpu = readings.map { it.sample.cpuPercent.toFloat() },
        ram = readings.map { it.sample.ramPercent.toFloat() },
        received = readings.map { it.sample.receivedPerSecond.toFloat() },
        sent = readings.map { it.sample.sentPerSecond.toFloat() },
        delayMillis = live.delayMillis,
    )
}

/** What Home shows before the NAS answers: the saved name and model, no values yet. */
private fun placeholder(saved: SavedNas?) = NasStatus(
    name = saved?.name.orEmpty(),
    model = saved?.model.orEmpty(),
    osVersion = "",
    health = NasHealth.Healthy,
    cpuPercent = 0,
    ramPercent = 0,
    storagePercent = 0,
    temperatureCelsius = 0,
    uptimeSeconds = 0,
    bays = saved?.bays ?: 0,
)
