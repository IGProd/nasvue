package com.igprod.solaris.feature.protection

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.DsmClient
import com.igprod.solaris.core.dsm.LiveBeat
import com.igprod.solaris.core.dsm.LiveRead
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.changeMembers
import com.igprod.solaris.core.dsm.createGroup
import com.igprod.solaris.core.dsm.createUser
import com.igprod.solaris.core.dsm.deleteGroup
import com.igprod.solaris.core.dsm.deleteUser
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.groupMembers
import com.igprod.solaris.core.dsm.groups
import com.igprod.solaris.core.dsm.groupsOfUser
import com.igprod.solaris.core.dsm.passwordRules
import com.igprod.solaris.core.dsm.quotas
import com.igprod.solaris.core.dsm.savePasswordRules
import com.igprod.solaris.core.dsm.saveGroup
import com.igprod.solaris.core.dsm.saveUser
import com.igprod.solaris.core.dsm.setQuota
import com.igprod.solaris.core.dsm.setShareGrant
import com.igprod.solaris.core.dsm.shareGrants
import com.igprod.solaris.core.dsm.users
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasGroup
import com.igprod.solaris.core.model.NasQuota
import com.igprod.solaris.core.model.NasUser
import com.igprod.solaris.core.model.PasswordRules
import com.igprod.solaris.core.model.ShareGrant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The account or group opened: its groups (or members) and its shared folders, as DSM gave them. */
data class PeopleDetail(
    val name: String,
    val group: Boolean,
    /** The groups of an account, or the accounts of a group; null while they are read. */
    val links: Set<String>? = null,
    val grants: List<ShareGrant>? = null,
    val failure: Failure? = null,
    /** Groups, accounts or shared folders whose change is on its way to DSM; quotas as [quotaKey]. */
    val saving: Set<String> = emptySet(),
    /** Its quotas by shared folder (or volume); null while they are read, and on a NAS without quotas. */
    val quotas: List<NasQuota>? = null,
    val quotaFailure: Failure? = null,
)

/** A quota's change on its way, in [PeopleDetail.saving]. */
internal fun quotaKey(quota: NasQuota): String = "quota:${quota.volume}/${quota.share.orEmpty()}"

data class UsersNotice(@StringRes val text: Int, val subject: String = "", val failure: Failure? = null)

data class UsersUiState(
    val loading: Boolean = true,
    val failure: Failure? = null,
    val users: List<NasUser> = emptyList(),
    val groups: List<NasGroup> = emptyList(),
    /** The account the app signed in with: it cannot delete or disable itself. */
    val me: String? = null,
    val detail: PeopleDetail? = null,
    /** A create, edit or delete on its way. */
    val busy: Boolean = false,
    val notice: UsersNotice? = null,
    /** DSM's password rules, once their page opened; null until DSM answers. */
    val rules: PasswordRules? = null,
    val rulesFailure: Failure? = null,
    val rulesSaving: Boolean = false,
)

/** Users and groups of Control Panel: accounts, groups, members and shared folder rights. */
class UsersViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(UsersUiState(me = repository.saved.value?.account))
    val uiState: StateFlow<UsersUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val (users, groups) = repository.kept { client -> client.users() to client.groups() } ?: return@launch
            state.update { if (it.loading && it.users.isEmpty()) it.copy(users = users, groups = groups) else it }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true, failure = null) }
            attempt { repository.read { client -> client.users() to client.groups() } }
                .onSuccess { (users, groups) -> state.update { it.copy(loading = false, users = users, groups = groups) } }
                .onFailure { e -> state.update { it.copy(loading = false, failure = e.failure()) } }
        }
    }

    /** Accounts and groups changed elsewhere show here too: read again every few seconds while the screen is in front. */
    suspend fun watch() = beat.run({ LiveRead.PAGE_MS }) {
        if (state.value.failure == null && !state.value.busy) {
            attempt { repository.read { client -> client.users() to client.groups() } }
                .onSuccess { (users, groups) -> state.update { it.copy(users = users, groups = groups) } }
        }
    }

    fun createUser(name: String, password: String, description: String, email: String) =
        change(R.string.users_created, R.string.users_create_failed, name) { it.createUser(name.trim(), password, description.trim(), email.trim()) }

    fun saveUser(user: NasUser, password: String? = null) {
        val done = when {
            password != null -> R.string.users_password_changed
            user.disabled != state.value.users.firstOrNull { it.name == user.name }?.disabled ->
                if (user.disabled) R.string.users_disabled else R.string.users_enabled
            else -> R.string.users_saved
        }
        change(done, R.string.users_save_failed, user.name) { client ->
            client.saveUser(user, password)
            // The account the app signs in with: the phone signs in with its new password from now on.
            if (password != null && user.name == state.value.me) repository.keepPassword(password)
        }
    }

    fun deleteUser(name: String) = change(R.string.users_deleted, R.string.users_delete_failed, name, closes = name) { it.deleteUser(name) }

    fun createGroup(name: String, description: String) =
        change(R.string.groups_created, R.string.groups_create_failed, name) { it.createGroup(name.trim(), description.trim()) }

    fun saveGroup(name: String, description: String) =
        change(R.string.users_saved, R.string.users_save_failed, name) { it.saveGroup(name, description.trim()) }

    fun deleteGroup(name: String) = change(R.string.groups_deleted, R.string.groups_delete_failed, name, closes = name) { it.deleteGroup(name) }

    /** Runs [work] on DSM, then reads the lists again so the screen shows what DSM keeps. */
    private fun change(
        @StringRes done: Int,
        @StringRes failed: Int,
        subject: String,
        closes: String? = null,
        work: suspend (DsmClient) -> Unit,
    ) {
        if (state.value.busy) return
        state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { work(it) } }
            val fresh = attempt { repository.read { client -> client.users() to client.groups() } }.getOrNull()
            state.update { current ->
                current.copy(
                    busy = false,
                    users = fresh?.first ?: current.users,
                    groups = fresh?.second ?: current.groups,
                    detail = current.detail.takeUnless { result.isSuccess && it?.name == closes },
                    notice = result.exceptionOrNull()?.let { UsersNotice(failed, subject, it.failure()) } ?: UsersNotice(done, subject),
                )
            }
        }
    }

    /** Opens the account or group [name] and reads its groups or members and its shared folders. */
    fun open(name: String, group: Boolean) {
        state.update { it.copy(detail = PeopleDetail(name, group)) }
        viewModelScope.launch {
            val links = attempt {
                repository.withClient { client ->
                    if (group) client.groupMembers(name).toSet() else client.groupsOfUser(name, state.value.groups)
                }
            }
            val grants = attempt { repository.withClient { it.shareGrants(name, group) } }
            val quotas = attempt { repository.withClient { it.quotas(name, group) } }
            updateDetail(name) {
                it.copy(
                    links = links.getOrNull() ?: it.links,
                    grants = grants.getOrNull() ?: it.grants,
                    failure = (links.exceptionOrNull() ?: grants.exceptionOrNull())?.failure(),
                    quotas = quotas.getOrNull() ?: it.quotas,
                    quotaFailure = quotas.exceptionOrNull()?.failure(),
                )
            }
        }
    }

    /** Sets the open account's (or group's) limit where [quota] applies to [limitMb], 0 for none; then reads what DSM keeps. */
    fun setQuota(quota: NasQuota, limitMb: Long) {
        val detail = state.value.detail ?: return
        val key = quotaKey(quota)
        if (key in detail.saving) return
        updateDetail(detail.name) { it.copy(saving = it.saving + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.setQuota(detail.name, detail.group, quota, limitMb) } }
            val fresh = attempt { repository.withClient { it.quotas(detail.name, detail.group) } }.getOrNull()
            updateDetail(detail.name) { current -> current.copy(saving = current.saving - key, quotas = fresh ?: current.quotas) }
            val subject = quota.share ?: quota.volume
            state.update {
                it.copy(
                    notice = result.exceptionOrNull()?.let { e -> UsersNotice(R.string.users_quota_failed, subject, e.failure()) }
                        ?: UsersNotice(R.string.users_quota_saved, subject),
                )
            }
        }
    }

    fun close() {
        state.update { it.copy(detail = null) }
    }

    /** Puts the open account in group [other], or the account [other] in the open group, or takes it out. */
    fun link(other: String, on: Boolean) {
        val detail = state.value.detail ?: return
        if (other in detail.saving) return
        val group = if (detail.group) detail.name else other
        val member = if (detail.group) other else detail.name
        updateDetail(detail.name) { it.copy(saving = it.saving + other) }
        viewModelScope.launch {
            val result = attempt {
                repository.withClient { it.changeMembers(group, if (on) listOf(member) else emptyList(), if (on) emptyList() else listOf(member)) }
            }
            updateDetail(detail.name) { current ->
                current.copy(
                    saving = current.saving - other,
                    links = if (result.isSuccess) current.links?.let { if (on) it + other else it - other } else current.links,
                )
            }
            result.exceptionOrNull()?.let { e -> state.update { it.copy(notice = UsersNotice(R.string.users_member_failed, other, e.failure())) } }
        }
    }

    fun grant(grant: ShareGrant) {
        val detail = state.value.detail ?: return
        if (grant.share in detail.saving) return
        updateDetail(detail.name) { it.copy(saving = it.saving + grant.share) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.setShareGrant(detail.name, detail.group, grant) } }
            // What DSM keeps, which can differ from what was sent (a deny of a group wins, for one).
            val fresh = attempt { repository.withClient { it.shareGrants(detail.name, detail.group) } }.getOrNull()
            updateDetail(detail.name) { current ->
                current.copy(
                    saving = current.saving - grant.share,
                    grants = fresh ?: current.grants?.map { if (it.share == grant.share && result.isSuccess) grant else it },
                )
            }
            result.exceptionOrNull()?.let { e -> state.update { it.copy(notice = UsersNotice(R.string.users_grant_failed, grant.share, e.failure())) } }
        }
    }

    /** Reads DSM's password rules for their page. */
    fun openRules() {
        viewModelScope.launch {
            val result = attempt { repository.read { it.passwordRules() } }
            state.update { it.copy(rules = result.getOrNull() ?: it.rules, rulesFailure = result.exceptionOrNull()?.failure()) }
        }
    }

    /** Saves [rules] at once, as a switch in Settings does, then shows what DSM keeps. */
    fun saveRules(rules: PasswordRules) {
        if (state.value.rulesSaving) return
        val before = state.value.rules
        state.update { it.copy(rules = rules, rulesSaving = true) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.savePasswordRules(rules) } }
            val fresh = attempt { repository.withClient { it.passwordRules() } }.getOrNull()
            state.update { current ->
                current.copy(
                    rulesSaving = false,
                    rules = fresh ?: if (result.isSuccess) rules else before,
                    notice = result.exceptionOrNull()?.let { UsersNotice(R.string.rules_failed, failure = it.failure()) } ?: UsersNotice(R.string.rules_saved),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    private fun updateDetail(name: String, edit: (PeopleDetail) -> PeopleDetail) {
        state.update { current -> current.copy(detail = current.detail?.let { if (it.name == name) edit(it) else it }) }
    }

    companion object {

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { UsersViewModel(repository) }
        }
    }
}
