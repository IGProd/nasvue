package com.igprod.solaris.feature.services

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.clearLogs
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.systemLogs
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.LogEntry
import com.igprod.solaris.core.model.LogKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LogsUiState(
    val kind: LogKind = LogKind.General,
    val keyword: String = "",
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val failure: Failure? = null,
    val entries: List<LogEntry> = emptyList(),
    val total: Int = 0,
    val clearing: Boolean = false,
    /** Set once the owner cleared the log: with why it was not, if it was not. */
    val cleared: ClearResult? = null,
    val exporting: Boolean = false,
    /** Set once an export ended: the lines written, or why it failed. */
    val exported: ExportResult? = null,
)

data class ClearResult(val failure: Failure? = null)

/**
 * [fresh] (the first page as the NAS has it now) above the lines [shown] already, each line once. When the line on
 * top is no longer on the first page (more new lines than a page, or the log was cleared), the first page alone.
 */
internal fun newestFirst(fresh: List<LogEntry>, shown: List<LogEntry>): List<LogEntry> {
    val top = shown.firstOrNull() ?: return fresh
    val at = fresh.indexOf(top)
    return if (at < 0) fresh else fresh.take(at) + shown
}

data class ExportResult(val lines: Int = 0, val failure: Failure? = null)

/** Log Center: the NAS's logs by kind, newest first, searched on the NAS, a page at a time. */
class LogsViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(LogsUiState())
    val uiState: StateFlow<LogsUiState> = state.asStateFlow()
    private var reading: Job? = null
    private val beat = LiveBeat()

    init {
        load()
    }

    fun choose(kind: LogKind) {
        if (kind == state.value.kind) return
        state.update { it.copy(kind = kind, entries = emptyList(), total = 0) }
        load()
    }

    /** Searches once the owner stops typing, so the NAS reads its logs once per search. */
    fun search(keyword: String) {
        if (keyword == state.value.keyword) return
        state.update { it.copy(keyword = keyword) }
        load(wait = SEARCH_WAIT_MS)
    }

    fun load(wait: Long = 0) {
        reading?.cancel()
        reading = viewModelScope.launch {
            if (wait > 0) delay(wait)
            val (kind, keyword) = state.value.let { it.kind to it.keyword }
            state.update { it.copy(loading = true, failure = null) }
            attempt { repository.withClient { it.systemLogs(kind, keyword, limit = PAGE) } }
                .onSuccess { page -> state.update { it.copy(loading = false, entries = page.entries, total = page.total) } }
                .onFailure { e -> state.update { it.copy(loading = false, failure = e.failure(), entries = emptyList(), total = 0) } }
        }
    }

    /**
     * New lines show at the top as the NAS writes them: the first page is read again at once when the page shows
     * again, then every few seconds while it shows; the pages read below it stay.
     */
    suspend fun watch() = beat.run({ LiveRead.PAGE_MS }) {
        val current = state.value
        if (!current.loading && !current.loadingMore && !current.clearing && current.failure == null) {
            attempt { repository.withClient { it.systemLogs(current.kind, current.keyword, limit = PAGE) } }.onSuccess { page ->
                state.update { now ->
                    if (now.kind != current.kind || now.keyword != current.keyword || now.loading || now.loadingMore) {
                        now
                    } else {
                        now.copy(entries = newestFirst(page.entries, now.entries), total = page.total)
                    }
                }
            }
        }
    }

    fun more() {
        val current = state.value
        if (current.loading || current.loadingMore || current.entries.size >= current.total) return
        state.update { it.copy(loadingMore = true) }
        reading = viewModelScope.launch {
            val page = attempt { repository.withClient { it.systemLogs(current.kind, current.keyword, offset = current.entries.size, limit = PAGE) } }
            state.update {
                it.copy(
                    loadingMore = false,
                    entries = page.getOrNull()?.let { more -> it.entries + more.entries } ?: it.entries,
                    total = page.getOrNull()?.total ?: it.total,
                )
            }
        }
    }

    fun clear() {
        val kind = state.value.kind
        state.update { it.copy(clearing = true) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.clearLogs(kind) } }
            state.update { it.copy(clearing = false, cleared = ClearResult(result.exceptionOrNull()?.failure())) }
            load()
        }
    }

    fun clearedShown() {
        state.update { it.copy(cleared = null) }
    }

    /**
     * Writes the log in view, with its search, to the file the owner chose ([uri]) as CSV: up to
     * [EXPORT_MAX] lines, newest first, read a page of [EXPORT_PAGE] at a time.
     */
    fun export(resolver: ContentResolver, uri: Uri) {
        if (state.value.exporting) return
        val (kind, keyword) = state.value.let { it.kind to it.keyword }
        state.update { it.copy(exporting = true) }
        viewModelScope.launch {
            val result = attempt {
                val lines = mutableListOf<LogEntry>()
                while (lines.size < EXPORT_MAX) {
                    val page = repository.withClient {
                        it.systemLogs(kind, keyword, offset = lines.size, limit = minOf(EXPORT_PAGE, EXPORT_MAX - lines.size))
                    }
                    lines += page.entries
                    if (page.entries.isEmpty() || lines.size >= page.total) break
                }
                withContext(Dispatchers.IO) {
                    val out = resolver.openOutputStream(uri) ?: error("The file could not be opened.")
                    out.use { it.write(logsCsv(lines).toByteArray()) }
                }
                lines.size
            }
            state.update { it.copy(exporting = false, exported = ExportResult(result.getOrDefault(0), result.exceptionOrNull()?.failure())) }
        }
    }

    fun exportedShown() {
        state.update { it.copy(exported = null) }
    }

    companion object {
        private const val PAGE = 100
        private const val EXPORT_PAGE = 1_000
        private const val EXPORT_MAX = 10_000
        private const val SEARCH_WAIT_MS = 500L

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { LogsViewModel(repository) }
        }
    }
}
