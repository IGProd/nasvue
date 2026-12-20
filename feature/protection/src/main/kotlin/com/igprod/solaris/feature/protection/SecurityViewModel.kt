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
import com.igprod.solaris.core.dsm.SecurityTexts
import com.igprod.solaris.core.dsm.accountProtection
import com.igprod.solaris.core.dsm.addAutoBlockRule
import com.igprod.solaris.core.dsm.allowedAddresses
import com.igprod.solaris.core.dsm.assignCertificate
import com.igprod.solaris.core.dsm.attempt
import com.igprod.solaris.core.dsm.blockedAddresses
import com.igprod.solaris.core.dsm.certificates
import com.igprod.solaris.core.dsm.connections
import com.igprod.solaris.core.dsm.createLetsEncrypt
import com.igprod.solaris.core.dsm.deleteCertificate
import com.igprod.solaris.core.dsm.disallow
import com.igprod.solaris.core.dsm.dosProtection
import com.igprod.solaris.core.dsm.endConnections
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.letsEncryptEmails
import com.igprod.solaris.core.dsm.lockedClients
import com.igprod.solaris.core.dsm.renewCertificate
import com.igprod.solaris.core.dsm.saveAccountProtection
import com.igprod.solaris.core.dsm.saveAdaptiveMfa
import com.igprod.solaris.core.dsm.saveAutoBlock
import com.igprod.solaris.core.dsm.saveCertificate
import com.igprod.solaris.core.dsm.saveDosProtection
import com.igprod.solaris.core.dsm.saveSessionRules
import com.igprod.solaris.core.dsm.saveTwoFactorMember
import com.igprod.solaris.core.dsm.saveTwoFactorScope
import com.igprod.solaris.core.dsm.security
import com.igprod.solaris.core.dsm.securityChecks
import com.igprod.solaris.core.dsm.securityTexts
import com.igprod.solaris.core.dsm.signInSettings
import com.igprod.solaris.core.dsm.startSecurityScan
import com.igprod.solaris.core.dsm.stopSecurityScan
import com.igprod.solaris.core.dsm.twoFactorMembers
import com.igprod.solaris.core.dsm.unblock
import com.igprod.solaris.core.dsm.unlock
import com.igprod.solaris.core.model.AccountProtection
import com.igprod.solaris.core.model.AutoBlock
import com.igprod.solaris.core.model.BlockedAddress
import com.igprod.solaris.core.model.CertificateService
import com.igprod.solaris.core.model.DosProtection
import com.igprod.solaris.core.model.LockedClient
import com.igprod.solaris.core.model.NasConnection
import com.igprod.solaris.core.model.NasCertificate
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasSecurity
import com.igprod.solaris.core.model.ScanCheck
import com.igprod.solaris.core.model.SessionRules
import com.igprod.solaris.core.model.SignInSettings
import com.igprod.solaris.core.model.TwoFactorMember
import com.igprod.solaris.core.model.TwoFactorScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SecurityNotice(@StringRes val text: Int, val subject: String = "", val failure: Failure? = null)

/** What the Security Center shows. */
data class SecurityUiState(
    val loading: Boolean = true,
    /** Null until the NAS answers; the last answer stays while a later read fails. */
    val security: NasSecurity? = null,
    val failure: Failure? = null,
    /** Security Advisor's checks; null until their list is first opened. */
    val checks: List<ScanCheck>? = null,
    val checksFailure: Failure? = null,
    /** Auto Block's block list; null until its list is first opened. */
    val blocked: List<BlockedAddress>? = null,
    val blockedFailure: Failure? = null,
    /** Auto Block's allow list; null until its list is first opened. */
    val allowed: List<BlockedAddress>? = null,
    val allowedFailure: Failure? = null,
    /** The NAS's certificates; null until DSM first answers. */
    val certificates: List<NasCertificate>? = null,
    val certificatesFailure: Failure? = null,
    /** E-mail addresses used with Let's Encrypt before. */
    val letsEncryptEmails: List<String> = emptyList(),
    /** Account Protection; null until DSM answers, and on a NAS (or an account) it does not answer. */
    val accountProtection: AccountProtection? = null,
    /** The clients Account Protection locked out; null until read. */
    val locked: List<LockedClient>? = null,
    val lockedFailure: Failure? = null,
    /** DoS protection of each network interface; null until DSM answers, and on a NAS without it. */
    val dos: List<DosProtection>? = null,
    /** Who is connected to the NAS now; null until DSM first answers. */
    val connections: List<NasConnection>? = null,
    val connectionsFailure: Failure? = null,
    /** DSM's sign-in settings: 2-factor, adaptive MFA and sessions; null until DSM first answers. */
    val signIn: SignInSettings? = null,
    val signInFailure: Failure? = null,
    /** The accounts and groups DSM lists for [TwoFactorScope.Chosen]; null until read. */
    val twoFactorMembers: List<TwoFactorMember>? = null,
    val twoFactorMembersFailure: Failure? = null,
    /** The scan ([SCAN_KEY]), the rule ([RULE_KEY]) and the addresses ("ip:address") with an action on its way. */
    val working: Set<String> = emptySet(),
    val notice: SecurityNotice? = null,
)

internal const val SCAN_KEY = "scan"
internal const val RULE_KEY = "rule"
internal const val NEW_CERTIFICATE_KEY = "cert:new"
internal const val ACCOUNTS_KEY = "accounts"
internal const val DOS_KEY = "dos"
internal const val SIGN_IN_KEY = "signin"
internal fun certificateKey(id: String): String = "cert:$id"
internal fun memberKey(member: TwoFactorMember): String = "otp:${member.group}:${member.id}"
internal fun ipKey(ip: String): String = "ip:$ip"
internal fun lockKey(client: LockedClient): String = "lock:${client.trusted}:${client.id}"
internal fun connectionKey(connection: NasConnection): String =
    "conn:" + if (connection.web) "web:${connection.deviceId}:${connection.who}" else "${connection.type}:${connection.pid}"

/** Security Advisor (scan, results), Auto Block (block list) and the firewall's state. */
class SecurityViewModel(private val repository: NasRepository) : ViewModel() {

    private val state = MutableStateFlow(SecurityUiState())
    val uiState: StateFlow<SecurityUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    /** Security Advisor's texts, read once: they only change with DSM. */
    private var texts: SecurityTexts? = null

    init {
        // The answers kept on the phone show at once; the NAS is read right after.
        viewModelScope.launch {
            val kept = repository.kept { it.security() } ?: return@launch
            state.update { if (it.security == null) it.copy(security = kept) else it }
        }
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true) }
            read()
            state.update { it.copy(loading = false) }
            // The lists behind the overview come with it, so each opens at once.
            readChecks()
            readBlocked()
            readAllowed()
            readCertificates()
            readProtection()
            readConnections()
            readSignIn()
            // DSM's 2-factor list too, once the Sign-in page showed it.
            if (state.value.twoFactorMembers != null && state.value.signIn?.twoFactor == TwoFactorScope.Chosen) readTwoFactorMembers()
        }
    }

    /** DSM's sign-in settings; a failed read keeps the last answer. */
    private suspend fun readSignIn() {
        val result = attempt { repository.read { it.signInSettings() } }
        state.update { it.copy(signIn = result.getOrNull() ?: it.signIn, signInFailure = result.exceptionOrNull()?.failure()) }
    }

    /** The accounts and groups of DSM's 2-factor list; a failed read keeps the last list. */
    private suspend fun readTwoFactorMembers() {
        val result = attempt { repository.read { it.twoFactorMembers() } }
        state.update {
            it.copy(twoFactorMembers = result.getOrNull() ?: it.twoFactorMembers, twoFactorMembersFailure = result.exceptionOrNull()?.failure())
        }
    }

    /** Reads the sign-in settings again, and DSM's 2-factor list when DSM uses it; the page shows them. */
    fun openSignIn() {
        viewModelScope.launch {
            readSignIn()
            if (state.value.signIn?.twoFactor == TwoFactorScope.Chosen) readTwoFactorMembers()
        }
    }

    /** Who must sign in with a second step; the page shows the choice at once, then what DSM keeps. */
    fun saveTwoFactor(scope: TwoFactorScope) = saveSignIn({ it.copy(twoFactor = scope) }) { it.saveTwoFactorScope(scope) }

    /** Turns adaptive MFA for administrators on or off. */
    fun saveAdaptiveMfa(on: Boolean) = saveSignIn({ it.copy(adaptiveMfa = on) }) { it.saveAdaptiveMfa(on) }

    /** Saves the session rules, every one of them, as DSM's page does. */
    fun saveSessionRules(rules: SessionRules) = saveSignIn({ it.copy(session = rules) }) { it.saveSessionRules(rules) }

    /** Shows [change] at once, as a switch in Settings does, saves it with [block], then shows what DSM keeps. */
    private fun saveSignIn(change: (SignInSettings) -> SignInSettings, block: suspend (DsmClient) -> Unit) {
        val before = state.value.signIn ?: return
        if (SIGN_IN_KEY in state.value.working) return
        val changed = change(before)
        state.update { it.copy(signIn = changed, working = it.working + SIGN_IN_KEY) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { block(it) } }
            val fresh = attempt { repository.read { it.signInSettings() } }.getOrNull()
            state.update { current ->
                current.copy(
                    signIn = fresh ?: if (result.isSuccess) changed else before,
                    working = current.working - SIGN_IN_KEY,
                    notice = result.exceptionOrNull()?.let { SecurityNotice(R.string.signin_failed, failure = it.failure()) }
                        ?: SecurityNotice(R.string.signin_saved),
                )
            }
            if (state.value.signIn?.twoFactor == TwoFactorScope.Chosen) readTwoFactorMembers()
        }
    }

    /** Whether [member] must sign in with a second step, saved alone and shown at once. */
    fun setTwoFactorMember(member: TwoFactorMember, enforced: Boolean) {
        val key = memberKey(member)
        if (key in state.value.working) return
        fun List<TwoFactorMember>.enforcing(value: Boolean) = map { if (memberKey(it) == key) it.copy(enforced = value) else it }
        state.update { it.copy(twoFactorMembers = it.twoFactorMembers?.enforcing(enforced), working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { it.saveTwoFactorMember(member, enforced) } }
            val fresh = attempt { repository.read { it.twoFactorMembers() } }.getOrNull()
            state.update { current ->
                current.copy(
                    twoFactorMembers = fresh ?: current.twoFactorMembers?.enforcing(if (result.isSuccess) enforced else member.enforced),
                    working = current.working - key,
                    notice = result.exceptionOrNull()?.let { SecurityNotice(R.string.signin_member_failed, member.name, it.failure()) }
                        ?: SecurityNotice(if (enforced) R.string.signin_member_on else R.string.signin_member_off, member.name),
                )
            }
        }
    }

    /** Who is connected now; a failed read keeps the last list. */
    private suspend fun readConnections() {
        val result = attempt { repository.read { it.connections() } }
        state.update { it.copy(connections = result.getOrNull() ?: it.connections, connectionsFailure = result.exceptionOrNull()?.failure()) }
    }

    /** Reads who is connected again; the list shows them. */
    fun openConnections() {
        viewModelScope.launch { readConnections() }
    }

    /** Ends [connection] ("Kick" in DSM's Resource Monitor). */
    fun end(connection: NasConnection) =
        work(connectionKey(connection), R.string.security_connection_ended, R.string.security_connection_end_failed, connection.who) {
            it.endConnections(listOf(connection))
        }

    /** Account Protection, its locked clients and DoS protection; what DSM does not answer stays as it was. */
    private suspend fun readProtection() {
        attempt { repository.read { it.accountProtection() } }.onSuccess { found -> state.update { it.copy(accountProtection = found) } }
        val locked = attempt { repository.read { it.lockedClients() } }
        state.update { it.copy(locked = locked.getOrNull() ?: it.locked, lockedFailure = locked.exceptionOrNull()?.failure()) }
        attempt { repository.read { it.dosProtection() } }.onSuccess { found -> state.update { it.copy(dos = found) } }
    }

    /** Reads Account Protection's locked clients again; the list shows them. */
    fun openAccounts() {
        viewModelScope.launch { readProtection() }
    }

    /** Saves Account Protection's switch and rules (Pro). */
    fun saveAccountProtection(protection: AccountProtection) =
        work(ACCOUNTS_KEY, R.string.security_accounts_saved, R.string.security_accounts_failed, "") { it.saveAccountProtection(protection) }

    /** Lets [client] sign in again. */
    fun unlock(client: LockedClient) =
        work(lockKey(client), R.string.security_unlocked, R.string.security_unlock_failed, client.name.ifEmpty { client.ip }) { it.unlock(client) }

    /** Turns DoS protection of [adapter] on or off; DSM gets every interface's switch, as its page sends them. */
    fun setDos(adapter: String, on: Boolean) {
        val all = state.value.dos ?: return
        if (DOS_KEY in state.value.working) return
        val changed = all.map { if (it.adapter == adapter) it.copy(on = on) else it }
        state.update { it.copy(dos = changed) }
        work(DOS_KEY, if (on) R.string.security_dos_on else R.string.security_dos_off, R.string.security_dos_failed, "") { it.saveDosProtection(changed) }
    }

    private suspend fun read() {
        val wasRunning = state.value.security?.scan?.running == true
        val result = attempt { repository.read { it.security() } }
        state.update { it.copy(security = result.getOrNull() ?: it.security, failure = result.exceptionOrNull()?.failure()) }
        // A scan that just ended has new results for a list that was opened.
        val running = state.value.security?.scan?.running == true
        if (wasRunning && !running && state.value.checks != null) readChecks()
    }

    /** Reads again at once when the page shows again, then every 2 seconds while a scan runs (as DSM's page does), every 10 otherwise. */
    suspend fun watch() = beat.run({ if (state.value.security?.scan?.running == true) LiveRead.BUSY_MS else LiveRead.HEAVY_MS }) { read() }

    /** Reads the result of every check; the list shows them. */
    fun openChecks() {
        viewModelScope.launch { readChecks() }
    }

    private suspend fun readChecks() {
        val texts = texts ?: attempt { repository.read { it.securityTexts() } }.getOrNull()?.also { texts = it }
        val result = attempt { repository.read { it.securityChecks(texts) } }
        state.update { it.copy(checks = result.getOrNull() ?: it.checks, checksFailure = result.exceptionOrNull()?.failure()) }
    }

    /** Reads Auto Block's block and allow lists; the lists show them. */
    fun openBlocked() {
        viewModelScope.launch {
            readBlocked()
            readAllowed()
        }
    }

    /** Reads the certificates and the e-mail addresses Let's Encrypt knows; the list shows them. */
    fun openCertificates() {
        viewModelScope.launch {
            readCertificates()
            val emails = attempt { repository.read { it.letsEncryptEmails() } }.getOrNull()
            if (emails != null) state.update { it.copy(letsEncryptEmails = emails) }
        }
    }

    private suspend fun readCertificates() {
        val result = attempt { repository.read { it.certificates() } }
        state.update { it.copy(certificates = result.getOrNull() ?: it.certificates, certificatesFailure = result.exceptionOrNull()?.failure()) }
    }

    /** Asks Let's Encrypt for a certificate of [domain] and [aliases] (Pro). It takes up to a few minutes. */
    fun createLetsEncrypt(domain: String, aliases: List<String>, email: String, description: String, asDefault: Boolean) = work(
        NEW_CERTIFICATE_KEY,
        R.string.certificates_created,
        R.string.certificates_create_failed,
        domain.trim(),
    ) { it.createLetsEncrypt(domain, aliases, email, description, asDefault) }

    /** Renews [certificate] now (Pro). */
    fun renew(certificate: NasCertificate) = work(
        certificateKey(certificate.id),
        R.string.certificates_renewed,
        R.string.certificates_renew_failed,
        certificate.commonName,
    ) { it.renewCertificate(certificate) }

    /** Makes [certificate] the default one (Pro). DSM restarts its web server. */
    fun makeDefault(certificate: NasCertificate) = work(
        certificateKey(certificate.id),
        R.string.certificates_default_done,
        R.string.certificates_default_failed,
        certificate.commonName,
    ) { it.saveCertificate(certificate.id, certificate.description, asDefault = true) }

    /** Changes the description of [certificate] (Pro). */
    fun describe(certificate: NasCertificate, description: String) = work(
        certificateKey(certificate.id),
        R.string.certificates_described,
        R.string.certificates_describe_failed,
        certificate.commonName,
    ) { it.saveCertificate(certificate.id, description.trim(), asDefault = false) }

    /** Deletes [certificate] (Pro). */
    fun deleteCertificate(certificate: NasCertificate) = work(
        certificateKey(certificate.id),
        R.string.certificates_deleted,
        R.string.certificates_delete_failed,
        certificate.commonName,
    ) { it.deleteCertificate(certificate.id) }

    /** Gives [service] the certificate [to] in place of [from] (Pro). DSM may restart its web server. */
    fun assign(service: CertificateService, from: NasCertificate, to: NasCertificate) = work(
        certificateKey(to.id),
        R.string.certificates_assigned,
        R.string.certificates_assign_failed,
        service.name,
    ) { it.assignCertificate(service, from.id, to.id) }

    private suspend fun readAllowed() {
        val result = attempt { repository.read { it.allowedAddresses() } }
        state.update { it.copy(allowed = result.getOrNull() ?: it.allowed, allowedFailure = result.exceptionOrNull()?.failure()) }
    }

    private suspend fun readBlocked() {
        val result = attempt { repository.read { it.blockedAddresses() } }
        state.update { it.copy(blocked = result.getOrNull() ?: it.blocked, blockedFailure = result.exceptionOrNull()?.failure()) }
    }

    /** Starts or stops Security Advisor's scan of every check. */
    fun scan(start: Boolean) = if (start) {
        work(SCAN_KEY, R.string.security_scan_started, R.string.security_scan_start_failed, "") { it.startSecurityScan() }
    } else {
        work(SCAN_KEY, R.string.security_scan_stopped, R.string.security_scan_stop_failed, "") { it.stopSecurityScan() }
    }

    /** Takes [address] off Auto Block's block list. */
    fun unblock(address: BlockedAddress) =
        work(ipKey(address.ip), R.string.security_unblocked, R.string.security_unblock_failed, address.ip) { it.unblock(address.ip) }

    /** Saves Auto Block's [rule] (Pro). */
    fun saveRule(rule: AutoBlock) =
        work(RULE_KEY, R.string.security_rule_saved, R.string.security_rule_failed, "") { it.saveAutoBlock(rule) }

    /** Puts [ip] on the allow list, or on the block list for [days] days (0: until removed) (Pro). */
    fun addAddress(ip: String, allow: Boolean, days: Int) = work(
        ipKey(ip.trim()),
        if (allow) R.string.security_added_allowed else R.string.security_added_blocked,
        R.string.security_add_failed,
        ip.trim(),
    ) { it.addAutoBlockRule(ip, allow, days) }

    /** Takes [address] off the allow list (Pro). */
    fun disallow(address: BlockedAddress) =
        work(ipKey(address.ip), R.string.security_disallowed, R.string.security_disallow_failed, address.ip) { it.disallow(address.ip) }

    /** Runs [block]; the notice is [done] or [failed], with [subject] (when there is one) and then the failure. */
    private fun work(key: String, @StringRes done: Int, @StringRes failed: Int, subject: String, block: suspend (DsmClient) -> Unit) {
        if (key in state.value.working) return
        state.update { it.copy(working = it.working + key) }
        viewModelScope.launch {
            val result = attempt { repository.withClient { block(it) } }
            // DSM takes a moment to show a scan that started or stopped.
            if (result.isSuccess) delay(SETTLE_MS)
            read()
            if (state.value.blocked != null) readBlocked()
            if (state.value.allowed != null) readAllowed()
            if (key.startsWith("cert:")) readCertificates()
            if (key == ACCOUNTS_KEY || key == DOS_KEY || key.startsWith("lock:")) readProtection()
            if (key.startsWith("conn:")) readConnections()
            state.update { current ->
                current.copy(
                    working = current.working - key,
                    notice = result.exceptionOrNull()?.let { SecurityNotice(failed, subject, it.failure()) }
                        ?: SecurityNotice(done, subject),
                )
            }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    companion object {
        private const val SETTLE_MS = 1_500L

        fun factory(repository: NasRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { SecurityViewModel(repository) }
        }
    }
}
