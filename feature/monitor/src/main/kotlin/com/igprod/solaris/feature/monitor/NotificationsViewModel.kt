package com.igprod.solaris.feature.monitor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.NotificationTexts
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.clearNotifications
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.notificationTexts
import com.igprod.solaris.core.dsm.notifications
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** How "Clear all" went; [failure] is null when it worked. */
data class ClearOutcome(val failure: Failure?)

data class NotificationsUiState(
    val loading: Boolean = true,
    /** Newest first; null until the NAS answers. The last answer stays while a later read fails. */
    val notifications: List<NasNotification>? = null,
    val failure: Failure? = null,
    val clearing: Boolean = false,
    val cleared: ClearOutcome? = null,
)

/** DSM's notification center, read again every minute while the screen shows. */
class NotificationsViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(NotificationsUiState())
    val uiState: StateFlow<NotificationsUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    /** DSM's texts for the notifications: read once, then kept. */
    private var texts: NotificationTexts? = null

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val kept = repository.kept { client -> client.notifications(attempt { client.notificationTexts() }.getOrNull()) } ?: return@launch
            state.update { if (it.notifications == null) it.copy(notifications = kept) else it }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true) }
            read()
            state.update { it.copy(loading = false) }
            refreshTexts()
        }
    }

    /**
     * One call for the list. DSM's texts are a large answer that barely changes, so the copy kept on the phone
     * (or read earlier in this run) renders the list: today's notifications show as fast as in DSM.
     */
    private suspend fun read() {
        val nas = repository.saved.value?.id
        val known = texts ?: nas?.let { freshTexts[it] } ?: repository.kept { it.notificationTexts() }
        texts = known
        val result = attempt {
            repository.read { client ->
                val strings = known ?: attempt { client.notificationTexts() }.getOrNull()?.also { remember(nas, it) }
                client.notifications(strings)
            }
        }
        state.update { it.copy(notifications = result.getOrNull() ?: it.notifications, failure = result.exceptionOrNull()?.failure()) }
    }

    /** Texts taken from the phone's copy are read from the NAS once a run, after the list shows, in case DSM changed them. */
    private suspend fun refreshTexts() {
        val nas = repository.saved.value?.id ?: return
        if (freshTexts.containsKey(nas)) return
        val result = attempt {
            repository.read { client ->
                val fresh = client.notificationTexts().also { remember(nas, it) }
                client.notifications(fresh)
            }
        }
        result.getOrNull()?.let { list -> state.update { it.copy(notifications = list) } }
    }

    private fun remember(nas: String?, fresh: NotificationTexts) {
        texts = fresh
        if (nas != null) freshTexts[nas] = fresh
    }

    suspend fun watch() = beat.run({ LiveRead.PAGE_MS }) { read() }

    fun clear() {
        if (state.value.clearing) return
        state.update { it.copy(clearing = true) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.clearNotifications() } }
            read()
            state.update { it.copy(clearing = false, cleared = ClearOutcome(result.exceptionOrNull()?.failure())) }
        }
    }

    fun clearedShown() {
        state.update { it.copy(cleared = null) }
    }

    companion object {

        /** DSM's texts read from each NAS in this run: fetched once a run, not at each visit. */
        private val freshTexts = ConcurrentHashMap<String, NotificationTexts>()

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { NotificationsViewModel(repository) }
        }
    }
}
