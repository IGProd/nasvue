package com.igprod.solaris.feature.settings.personal

import androidx.annotation.StringRes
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
import com.igprod.solaris.core.dsm.personalAccount
import com.igprod.solaris.core.dsm.personalQuota
import com.igprod.solaris.core.dsm.savePersonalAccount
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.PersonalAccount
import com.igprod.solaris.core.model.PersonalQuota
import com.igprod.solaris.feature.settings.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PersonalNotice(@StringRes val text: Int, val failure: Failure? = null)

data class PersonalUiState(
    val loading: Boolean = true,
    val failure: Failure? = null,
    /** The signed-in account; null until read. */
    val account: PersonalAccount? = null,
    /** Its quotas (Personal > Quota); null until read or when DSM does not give them. */
    val quota: List<PersonalQuota>? = null,
    /** True while the description or e-mail is on its way to DSM. */
    val saving: Boolean = false,
    /** True while DSM checks and sets the new password. */
    val changingPassword: Boolean = false,
    /** Counts the password changes DSM took; the dialog closes when it moves. */
    val passwordChanges: Int = 0,
    val notice: PersonalNotice? = null,
)

/** DSM's Personal page: the account shows at once from the phone's copy, then as DSM answers now. */
class PersonalViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(PersonalUiState())
    val uiState: StateFlow<PersonalUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            if (state.value.account == null) {
                repository.kept { it.personalAccount() }?.let { kept -> state.update { it.copy(loading = false, account = kept) } }
                repository.kept { it.personalQuota() }?.let { kept -> state.update { it.copy(quota = it.quota ?: kept) } }
            }
            state.update { it.copy(loading = it.account == null, failure = null) }
            attempt { repository.read { it.personalAccount() } }
                .onSuccess { account -> state.update { it.copy(loading = false, account = account) } }
                .onFailure { e -> state.update { it.copy(loading = false, failure = e.failure()) } }
            // The quota fails alone: the page keeps what it showed.
            attempt { repository.read { it.personalQuota() } }.onSuccess { quota -> state.update { it.copy(quota = quota) } }
        }
    }

    /**
     * The account changed elsewhere (DSM's web pages, another phone) shows here too: read again at once when the
     * page shows again, then every few seconds while it shows.
     */
    suspend fun watch() = beat.run({ LiveRead.HEAVY_MS }) {
        val current = state.value
        if (!current.loading && current.failure == null && !current.saving && !current.changingPassword) {
            attempt { repository.read { it.personalAccount() } }
                .onSuccess { account -> state.update { if (it.saving) it else it.copy(account = account) } }
            attempt { repository.read { it.personalQuota() } }.onSuccess { quota -> state.update { it.copy(quota = quota) } }
        }
    }

    /** Saves the description and e-mail, then shows what DSM kept. */
    fun save(description: String, email: String) {
        val before = state.value.account ?: return
        if (state.value.saving) return
        state.update { it.copy(saving = true, account = before.copy(description = description, email = email)) }
        viewModelScope.launch {
            val saved = attempt { repository.withClient { it.savePersonalAccount(description, email) } }
            val fresh = attempt { repository.read { it.personalAccount() } }.getOrNull()
            state.update { current ->
                current.copy(
                    saving = false,
                    account = fresh ?: if (saved.isSuccess) current.account else before,
                    notice = saved.exceptionOrNull()?.let { PersonalNotice(R.string.personal_not_saved, it.failure()) }
                        ?: PersonalNotice(R.string.personal_saved),
                )
            }
        }
    }

    /** Changes the password of the account the app signs in with; the phone then signs in with [new]. */
    fun changePassword(current: String, new: String) {
        if (state.value.changingPassword) return
        state.update { it.copy(changingPassword = true) }
        viewModelScope.launch {
            val changed = attempt { repository.changeOwnPassword(current, new) }
            val fresh = if (changed.isSuccess) attempt { repository.read { it.personalAccount() } }.getOrNull() else null
            state.update { now ->
                now.copy(
                    changingPassword = false,
                    passwordChanges = if (changed.isSuccess) now.passwordChanges + 1 else now.passwordChanges,
                    account = fresh ?: now.account,
                    notice = changed.exceptionOrNull()?.let { PersonalNotice(R.string.personal_password_failed, it.failure()) }
                        ?: PersonalNotice(R.string.personal_password_done),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    /** Personal > Sign out, as Settings has it. */
    fun signOut() {
        repository.signOut()
    }

    companion object {
        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { PersonalViewModel(repository) }
        }
    }
}
