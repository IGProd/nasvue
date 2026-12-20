package com.igprod.solaris.feature.onboarding

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.igprod.solaris.core.dsm.CertificateInfo
import com.igprod.solaris.core.dsm.DemoNas
import com.igprod.solaris.core.dsm.DsmEndpoint
import com.igprod.solaris.core.dsm.DsmError
import com.igprod.solaris.core.dsm.FoundNas
import com.igprod.solaris.core.dsm.NasFinder
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.dsm.SavedNas
import com.igprod.solaris.core.dsm.trustedByPhoneAt
import com.igprod.solaris.core.dsm.typedAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Step { Welcome, Accounts, Finder, SignIn, Otp }

/** What the owner typed on the sign-in screen. Port stays text while it is edited. */
data class SignInForm(
    val host: String = "",
    val port: String = DsmEndpoint.DEFAULT_HTTPS_PORT.toString(),
    val https: Boolean = true,
    val account: String = "",
    val password: String = "",
    val otp: String = "",
    /** Name and model when the NAS came from the finder, for the header of the sign-in card. */
    val nasName: String = "",
    val model: String = "",
)

/** Why the last attempt failed, as the screens explain it. */
enum class Problem {
    Unreachable,
    NotDsm,
    WrongCredentials,
    AccountDisabled,
    NotAdmin,
    OtpWrong,
    OtpSetupRequired,
    IpBlocked,
    PasswordExpired,
    MissingFields,
    Other,
}

data class CertificatePrompt(val certificate: CertificateInfo, val changed: Boolean)

data class OnboardingState(
    val step: Step = Step.Welcome,
    val scanning: Boolean = false,
    /** The phone is on a VPN: the finder also asked the networks behind it, host by host. */
    val viaVpn: Boolean = false,
    /** Null until the first search ended. */
    val found: List<FoundNas>? = null,
    val form: SignInForm = SignInForm(),
    val busy: Boolean = false,
    val problem: Problem? = null,
    val certificate: CertificatePrompt? = null,
    /** Every NAS saved on this phone, and the id of the one the app shows. */
    val saved: List<SavedNas> = emptyList(),
    val shownId: String? = null,
    /** The saved NAS this sign-in changes; null when it adds a NAS. */
    val editing: String? = null,
    /** The saved NAS the owner asked to remove, until they confirm or keep it. */
    val removing: SavedNas? = null,
    /** Signed in and saved. */
    val done: Boolean = false,
    /** Another saved NAS is shown now. */
    val switched: Boolean = false,
)

/**
 * Onboarding: find the NAS on the network (or type its address), trust its certificate when the
 * phone does not know it, sign in with the DSM account, and give the 2-step code when DSM asks.
 * Success saves the NAS in [NasRepository], which switches the app to the dashboard. Its pages also
 * serve the dashboard: the saved NAS ([Step.Accounts]: show one, change one, remove one, add one),
 * and a new sign-in to the NAS shown when DSM refused the saved one ([editing] that NAS).
 */
class OnboardingViewModel(private val repository: NasRepository, start: Step, editing: String?) : ViewModel() {

    private val state = MutableStateFlow(
        OnboardingState(step = start, editing = editing, form = formOf(repository.accounts.value.firstOrNull { it.id == editing })),
    )
    val uiState: StateFlow<OnboardingState> = state.asStateFlow()

    /** Fingerprint the owner trusted for the NAS of this sign-in, saved with it on success. */
    private var trusted: String? = repository.accounts.value.firstOrNull { it.id == editing }?.certificateSha256
    private var scan: Job? = null

    /** The steps Back returns to, the last one on top. */
    private val trail = ArrayDeque<Step>()

    init {
        viewModelScope.launch {
            combine(repository.accounts, repository.saved) { all, shown -> all to shown?.id }.collect { (all, shown) ->
                state.update { it.copy(saved = all, shownId = shown) }
            }
        }
    }

    fun findNas() {
        go(Step.Finder)
        scan?.cancel()
        scan = viewModelScope.launch {
            val started = SystemClock.elapsedRealtime()
            val vpn = repository.onVpn()
            state.update { it.copy(scanning = true, viaVpn = vpn) }
            val found = coroutineScope {
                val local = async { runCatching { NasFinder.search() }.getOrDefault(emptyList()) }
                // Multicast stays on the local network: behind a VPN, the saved NAS and the networks
                // the VPN reaches are asked host by host, at the same time.
                val remote = async { if (vpn) runCatching { repository.findOverVpn() }.getOrDefault(emptyList()) else emptyList() }
                (local.await() + remote.await()).distinctBy { it.host }
            }
            // The scan animation stays long enough to be seen, even when the answer is quick.
            delay((MIN_SCAN_MS - (SystemClock.elapsedRealtime() - started)).coerceAtLeast(0L))
            state.update { it.copy(scanning = false, found = found) }
        }
    }

    fun pick(nas: FoundNas) {
        val form = newForm()
        go(Step.SignIn)
        state.update {
            it.copy(
                editing = null,
                form = form.copy(
                    host = nas.host,
                    port = nas.httpsPort.toString(),
                    https = true,
                    nasName = nas.name,
                    model = nas.model,
                ),
            )
        }
    }

    fun enterManually() {
        val form = newForm()
        go(Step.SignIn)
        state.update { it.copy(editing = null, form = form.copy(nasName = "", model = "")) }
    }

    /** Signs in to a saved NAS again, its fields filled in, to change its address, account or password. */
    fun change(nas: SavedNas) {
        trusted = nas.certificateSha256
        go(Step.SignIn)
        state.update { it.copy(editing = nas.id, form = formOf(nas)) }
    }

    /** Shows [nas] in the app instead of the NAS shown now. */
    fun show(nas: SavedNas) {
        viewModelScope.launch {
            repository.switchTo(nas.id)
            state.update { it.copy(switched = true) }
        }
    }

    fun askRemove(nas: SavedNas) {
        state.update { it.copy(removing = nas) }
    }

    fun keep() {
        state.update { it.copy(removing = null) }
    }

    /** Forgets the NAS the owner asked to remove, on this phone only. */
    fun remove() {
        val nas = state.value.removing ?: return
        state.update { it.copy(removing = null) }
        viewModelScope.launch { repository.remove(nas.id) }
    }

    fun edit(change: (SignInForm) -> SignInForm) {
        state.update { it.copy(form = change(it.form), problem = null) }
    }

    /** HTTPS on and off move the port between the DSM pair (5001 and 5000, 18501 and 18500). */
    fun setHttps(https: Boolean) = edit { form ->
        val port = form.port.toIntOrNull()
        val moved = when {
            port == null || https == form.https -> form.port
            https -> (port + 1).toString()
            else -> (port - 1).toString()
        }
        form.copy(https = https, port = moved)
    }

    fun signIn() {
        // A pasted DSM address ("https://nas.example.com:5001/"): its host goes in the address, its scheme and port
        // in their fields, as the owner meant them.
        val typed = typedAddress(state.value.form.host)
        if (typed.host != state.value.form.host || typed.https != null || typed.port != null) {
            edit { it.copy(host = typed.host, https = typed.https ?: it.https, port = typed.port?.toString() ?: it.port) }
        }
        val form = state.value.form
        val port = form.port.toIntOrNull()
        val otpNeeded = state.value.step == Step.Otp
        if (form.host.isBlank() || port == null || port !in 1..MAX_PORT || form.account.isBlank() || form.password.isEmpty() ||
            (otpNeeded && form.otp.length < OTP_MIN_LENGTH)
        ) {
            state.update { it.copy(problem = Problem.MissingFields) }
            return
        }
        val endpoint = DsmEndpoint(form.host.trim(), port, form.https)
        enter {
            repository.signIn(
                endpoint,
                trusted,
                form.account.trim(),
                form.password,
                form.otp.takeIf { otpNeeded },
                replacing = state.value.editing,
            )
        }
    }

    /** Whether [signIn] now would keep a second NAS on this phone, which is Nasvue Pro ([NasRepository.addsSecondNas]). */
    fun addsSecondNas(): Boolean {
        val form = state.value.form
        // A form signIn refuses saves nothing.
        val port = form.port.toIntOrNull() ?: return false
        return repository.addsSecondNas(DsmEndpoint(form.host.trim(), port, form.https), form.account.trim(), state.value.editing)
    }

    /** Opens the demo NAS: sample data on every page, nothing sent anywhere ([DemoNas]). */
    fun tryDemo() = enter { repository.signIn(DemoNas.endpoint, null, DemoNas.ACCOUNT, DemoNas.PASSWORD) }

    /** Runs the sign-in [block]; the app opens when it succeeds, and its failure shows on the page. */
    private fun enter(block: suspend () -> Unit) {
        viewModelScope.launch {
            state.update { it.copy(busy = true, problem = null) }
            val failure = try {
                block()
                // The password now waits sealed in the account store: the page keeps no copy of it.
                state.update { it.copy(done = true, form = it.form.copy(password = "")) }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e
            }
            state.update { it.copy(busy = false) }
            if (failure != null) handle(failure)
        }
    }

    fun trustCertificate() {
        val prompt = state.value.certificate ?: return
        trusted = prompt.certificate.sha256
        state.update { it.copy(certificate = null) }
        signIn()
    }

    fun dismissCertificate() {
        state.update { it.copy(certificate = null) }
    }

    /** Goes back one step; false on the first step of this run, which the screen then leaves. */
    fun back(): Boolean {
        val step = state.value.step
        val previous = trail.removeLastOrNull() ?: return false
        if (step == Step.Finder) scan?.cancel()
        state.update { it.copy(step = previous, problem = null, scanning = false, form = it.form.copy(otp = "")) }
        return true
    }

    private fun go(step: Step) {
        val current = state.value.step
        if (step != current) trail.addLast(current)
        state.update { it.copy(step = step, problem = null) }
    }

    /**
     * The form for a NAS to add: what the owner typed so far, or nothing after the form of a saved
     * NAS, whose certificate is not trusted for another either way.
     */
    private fun newForm(): SignInForm {
        trusted = null
        return if (state.value.editing != null) SignInForm() else state.value.form
    }

    private fun handle(e: Exception) {
        when (e) {
            // A certificate the owner trusted already, for a NAS saved on this phone (at this address
            // or another): asked once is enough. The ticket shows for a new or a changed one only.
            is DsmError.UntrustedCertificate if e.certificate.sha256 != trusted &&
                state.value.saved.any { it.certificateSha256 == e.certificate.sha256 } -> {
                trusted = e.certificate.sha256
                signIn()
            }
            // A NAS whose certificate this phone trusted by itself before (public CA) and now does not: a change too,
            // the red warning rather than the first-time question (security self-assessment, 13 Dec 2026).
            is DsmError.UntrustedCertificate -> state.update {
                val form = it.form
                val endpoint = form.port.toIntOrNull()?.let { port -> DsmEndpoint(form.host.trim(), port, form.https) }
                val changed = e.changed || (endpoint != null && it.saved.trustedByPhoneAt(endpoint))
                it.copy(certificate = CertificatePrompt(e.certificate, changed))
            }
            is DsmError.MovedToHttps -> {
                state.update { it.copy(form = it.form.copy(https = true, port = e.httpsPort.toString())) }
                signIn()
            }
            is DsmError.OtpRequired -> {
                go(Step.Otp)
                state.update { it.copy(form = it.form.copy(otp = "")) }
            }
            is DsmError -> state.update { it.copy(problem = e.problem()) }
            else -> state.update { it.copy(problem = Problem.Other) }
        }
    }

    companion object {
        private const val MAX_PORT = 65_535
        private const val OTP_MIN_LENGTH = 6
        private const val MIN_SCAN_MS = 4_500L

        fun factory(repository: NasRepository, start: Step, editing: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer { OnboardingViewModel(repository, start, editing) }
        }
    }
}

/** The sign-in form filled in with a saved NAS, or empty. */
private fun formOf(nas: SavedNas?): SignInForm = if (nas == null) {
    SignInForm()
} else {
    SignInForm(
        host = nas.endpoint.host,
        port = nas.endpoint.port.toString(),
        https = nas.endpoint.https,
        account = nas.account,
        nasName = nas.name,
        model = nas.model,
    )
}

private fun DsmError.problem(): Problem = when (this) {
    is DsmError.Unreachable -> Problem.Unreachable
    is DsmError.NotDsm -> Problem.NotDsm
    is DsmError.WrongCredentials -> Problem.WrongCredentials
    is DsmError.AccountDisabled -> Problem.AccountDisabled
    is DsmError.NotAllowed -> Problem.NotAdmin
    is DsmError.OtpWrong -> Problem.OtpWrong
    is DsmError.OtpSetupRequired -> Problem.OtpSetupRequired
    is DsmError.IpBlocked -> Problem.IpBlocked
    is DsmError.PasswordExpired -> Problem.PasswordExpired
    else -> Problem.Other
}
