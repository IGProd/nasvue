package com.igprod.solaris.feature.monitor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.ActionJournal
import com.igprod.solaris.core.dsm.LiveHistory
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.systemLogs
import com.igprod.solaris.core.model.LogEntry
import com.igprod.solaris.core.model.LogKind
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.abs
import java.time.format.DateTimeFormatter

/**
 * The Activity tab: CPU, memory and drive load and the network rates from the live readings Home
 * started, and the last file transfers and sign-ins of Log Center, read every [EVENTS_MS].
 */
class ActivityViewModel(private val repository: NasRepository) : ViewModel() {

    /**
     * Null until Log Center answered; empty when it has nothing (or the account may not read it). Read again
     * every [EVENTS_MS], and soon after each action of the owner, so the NAS's own lines follow it.
     */
    private val events = channelFlow<List<ActivityEvent>?> {
        send(null)
        val acted = Channel<Unit>(Channel.CONFLATED)
        launch { ActionJournal.recent.drop(1).collect { acted.trySend(Unit) } }
        while (true) {
            send(recentEvents())
            withTimeoutOrNull(EVENTS_MS) {
                acted.receive()
                delay(LOG_SETTLE_MS)
            }
        }
    }

    val uiState: StateFlow<ActivityUiState> =
        combine(repository.liveHistory, events, ActionJournal.recent) { live, recent, journal -> activityOf(live, mergeEvents(recent, journal)) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                activityOf(repository.liveHistory.value, mergeEvents(null, ActionJournal.recent.value)),
            )

    private suspend fun recentEvents(): List<ActivityEvent> = coroutineScope {
        val files = async { attempt { repository.withClient { it.systemLogs(LogKind.FileTransfer, limit = EVENTS) } }.getOrNull()?.entries.orEmpty() }
        val signIns = async { attempt { repository.withClient { it.systemLogs(LogKind.Connection, limit = EVENTS) } }.getOrNull()?.entries.orEmpty() }
        (files.await().map { it.fileEvent() } + signIns.await().map { it.connectionEvent() })
            .sortedByDescending { it.at }
            .take(EVENTS)
    }

    companion object {
        private const val EVENTS = 6
        private const val EVENTS_MS = LiveRead.PAGE_MS

        /** DSM writes its log line a moment after the action. */
        private const val LOG_SETTLE_MS = 3_000L
        private const val STOP_TIMEOUT_MS = 5_000L

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { ActivityViewModel(repository) }
        }
    }
}

/** At most this many lines in the Recent Activities card. */
private const val SHOWN_EVENTS = 8

/**
 * The owner's own actions in this run (live, from [ActionJournal]) with Log Center's lines, newest first; null
 * while Log Center has not answered and the owner did nothing yet.
 */
internal fun mergeEvents(logs: List<ActivityEvent>?, journal: List<ActionJournal.Entry>): List<ActivityEvent>? {
    if (logs == null && journal.isEmpty()) return null
    // An upload Log Center wrote too ("Upload IMG_1.jpg") shows once: the NAS's line names the account.
    val own = journal
        .filterNot { entry -> logs.orEmpty().any { it.title.equals(entry.title, ignoreCase = true) && it.at.near(entry.at) } }
        .map { ActivityEvent(EventKind.Action, it.title, it.detail, it.at, failed = !it.ok) }
    return (own + logs.orEmpty()).sortedByDescending { it.at }.take(SHOWN_EVENTS)
}

/** Minutes between the phone's and the NAS's times of one event: their clocks may differ a little. */
private const val SAME_EVENT_MINUTES = 5L

private fun LocalDateTime?.near(other: LocalDateTime): Boolean =
    this != null && abs(Duration.between(this, other).toMinutes()) <= SAME_EVENT_MINUTES

/** Points of the transfer curves: the last readings, scaled together so both curves share one height. */
private const val CURVE_POINTS = 33
private const val MEBIBYTE = 1_048_576.0

internal fun activityOf(live: LiveHistory, events: List<ActivityEvent>?): ActivityUiState {
    val latest = live.readings.lastOrNull()?.sample
    val recent = live.readings.takeLast(CURVE_POINTS).map { it.sample }
    val top = recent.maxOfOrNull { maxOf(it.receivedPerSecond, it.sentPerSecond) }?.coerceAtLeast(1L)?.toFloat() ?: 1f
    return ActivityUiState(
        cpuPercent = latest?.cpuPercent ?: 0,
        ramPercent = latest?.ramPercent ?: 0,
        diskPercent = latest?.diskPercent ?: 0,
        downloadMbs = (latest?.receivedPerSecond ?: 0L) / MEBIBYTE,
        uploadMbs = (latest?.sentPerSecond ?: 0L) / MEBIBYTE,
        downloadHistory = recent.map { it.receivedPerSecond / top },
        uploadHistory = recent.map { it.sentPerSecond / top },
        events = events,
    )
}

/** A file transfer of Log Center: what was done to which file, where, by whom. */
internal fun LogEntry.fileEvent(): ActivityEvent {
    val path = text.trim()
    val name = path.substringAfterLast('/').ifEmpty { path }
    val folder = path.substringBeforeLast('/', "").ifEmpty { "/" }
    val word = command.lowercase()
    val kind = when {
        UploadCommands.any { it in word } -> EventKind.Upload
        ReadCommands.any { it in word } -> EventKind.Share
        else -> EventKind.Sync
    }
    val action = command.replace('_', ' ').trim().replaceFirstChar { it.uppercase() }
    return ActivityEvent(
        kind = kind,
        title = listOf(action, name).filter { it.isNotEmpty() }.joinToString(" "),
        detail = listOf(folder, who).filter { it.isNotEmpty() }.joinToString(" • "),
        at = logTimeOf(time),
    )
}

/** A sign-in of Log Center ("User [ana] from [10.0.0.4] signed in to [DSM] successfully via [password]"). */
internal fun LogEntry.connectionEvent(): ActivityEvent = ActivityEvent(
    kind = EventKind.Login,
    title = text.replace("[", "").replace("]", "").trim(),
    detail = listOf(who, ip).filter { it.isNotEmpty() }.joinToString(" • "),
    at = logTimeOf(time),
)

private val UploadCommands = listOf("upload", "write", "create", "mkdir", "add")
private val ReadCommands = listOf("download", "read", "open")

/** Log Center writes "2026/12/03 10:28:01"; some packages use dashes. */
internal fun logTimeOf(text: String): LocalDateTime? = LogTimes.firstNotNullOfOrNull { format ->
    runCatching { LocalDateTime.parse(text.trim(), format) }.getOrNull()
}

private val LogTimes = listOf(
    DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
)
