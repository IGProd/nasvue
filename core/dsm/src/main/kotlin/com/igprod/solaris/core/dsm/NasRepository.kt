package com.igprod.solaris.core.dsm

import android.content.Context
import android.os.Build
import com.igprod.solaris.core.model.LiveSample
import com.igprod.solaris.core.model.NasPackage
import com.igprod.solaris.core.model.NasStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections

/**
 * The app's link to the NAS saved on this phone: signs in, keeps the session of the NAS the app
 * shows, signs in again when DSM ends it, and moves to another saved NAS when the owner picks one.
 */
class NasRepository private constructor(context: Context) {

    /** A signed-in client and the saved NAS it speaks to. */
    private class Link(val nasId: String, val client: DsmClient)

    private val appContext = context.applicationContext
    private val store = NasAccountStore(context)
    private val mutex = Mutex()
    private var link: Link? = null

    private val savedNas = MutableStateFlow(store.active())
    private val savedAccounts = MutableStateFlow(store.all())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val liveReader = NasLive(scope) { live() }

    /** The NAS the app shows; null until onboarding signed in. */
    val saved: StateFlow<SavedNas?> = savedNas.asStateFlow()

    /** Every NAS saved on this phone, in the order they were added. */
    val accounts: StateFlow<List<SavedNas>> = savedAccounts.asStateFlow()

    private val signedOutNas = MutableStateFlow(signedOutNow())

    /** True after the owner signed out of the NAS shown: the app asks its password before it shows anything of it. */
    val signedOut: StateFlow<Boolean> = signedOutNas.asStateFlow()

    /**
     * CPU, memory and network traffic as often as DSM renews them while a screen collects it, with
     * the last readings, shared by every screen.
     */
    val liveHistory: StateFlow<LiveHistory> get() = liveReader.history

    private val lastStatus = MutableStateFlow<NasStatus?>(null)

    /** The last dashboard values read, so a screen that opens shows them until its own read comes. */
    val status: StateFlow<NasStatus?> = lastStatus.asStateFlow()

    private val answers = NasAnswers(File(appContext.noBackupFilesDir, "answers"))
    private val installed = MutableStateFlow<List<NasPackage>?>(null)
    private val wakeStore = NasWake(appContext)

    /** The saved NAS whose MAC addresses this run has read already. */
    private val macsRead: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /**
     * The packages installed on the NAS shown, as last read (kept on the phone, so they show at a cold
     * start); null until known. A screen that needs a package shows only when it is here.
     */
    val packages: StateFlow<List<NasPackage>?> = installed.asStateFlow()

    init {
        restorePackages()
        scope.launch { NasSshHosts.keepOnly(appContext, store.all().map { it.id }) }
    }

    /**
     * Runs the read [block] on the NAS shown, as [withClient] does, and keeps its answers on the phone,
     * so [kept] can show them at once next time.
     */
    suspend fun <T> read(block: suspend (DsmClient) -> T): T = withLink { link ->
        withContext(KeepAnswers(answers, link.nasId, scope)) { block(link.client) }
    }

    /**
     * The read [block] answered from what the NAS shown answered last time, without the network; null
     * when the phone did not keep every answer it needs. A screen shows it while it reads the NAS.
     */
    suspend fun <T> kept(block: suspend (DsmClient) -> T): T? {
        val nas = savedNas.value ?: return null
        return withContext(Dispatchers.IO + ReplayAnswers(answers, nas.id)) {
            try {
                block(DsmClient(nas.endpoint, nas.certificateSha256))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
        }
    }

    /** The saved NAS whose screens this run filled the phone's copies for already. */
    private val warmed: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /**
     * Fills the phone's copies of what the main screens read (pages open at once, without
     * "Reading…"), once a run per NAS and one read after the other, so the NAS is not flooded. A screen opened later
     * shows its copy at once and reads the NAS right after; reads for packages that are not installed are skipped.
     */
    suspend fun warm() {
        val nasId = savedNas.value?.id ?: return
        if (!warmed.add(nasId)) return
        val ids = (installed.value ?: runCatching { readPackages() }.getOrNull()).orEmpty().filter { it.installed }.mapTo(HashSet()) { it.id }
        val reads: List<suspend (DsmClient) -> Any?> = buildList {
            add { it.storage() }
            add { it.shares() }
            add { it.network() }
            add { it.security() }
            add { it.users() to it.groups() }
            add { it.scheduledTasks() }
            add { client -> client.notifications(runCatching { client.notificationTexts() }.getOrNull()) }
            if ("ContainerManager" in ids || "Docker" in ids) add { it.containers() }
            if ("DownloadStation" in ids) add { it.downloads() }
            if ("HyperBackup" in ids) add { it.backupTasks() }
            if ("CloudSync" in ids) add { it.cloudConnections() }
            add { it.packageCatalog() }
        }
        for (block in reads) {
            if (savedNas.value?.id != nasId) return
            try {
                read(block)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // That screen reads the NAS itself when it opens.
            }
        }
    }

    /** Reads the installed packages of the NAS shown again; every screen that follows [packages] sees them. */
    suspend fun readPackages(): List<NasPackage> {
        val (nasId, list) = withLink { link ->
            link.nasId to withContext(KeepAnswers(answers, link.nasId, scope)) { link.client.installedPackages() }
        }
        if (savedNas.value?.id == nasId) installed.value = list
        return list
    }

    /** The packages of the NAS shown now: those kept on the phone until [readPackages] answers. */
    private fun restorePackages() {
        installed.value = null
        val nasId = savedNas.value?.id ?: return
        scope.launch {
            val list = kept { it.installedPackages() } ?: return@launch
            if (savedNas.value?.id == nasId) installed.compareAndSet(null, list)
        }
    }

    /** Dashboard values of the NAS shown; [checkUpdate] false skips the DSM update check. */
    suspend fun overview(checkUpdate: Boolean = true): NasStatus {
        val (nasId, status) = withLink { it.nasId to it.client.overview(checkUpdate) }
        // An answer of the NAS shown before a switch tells nothing about the one shown now.
        if (savedNas.value?.id == nasId) {
            remember(nasId, status)
            lastStatus.value = status
            learnMacs(nasId)
        }
        return status
    }

    /** True when the phone knows the MAC address of the NAS shown, which [wake] needs. */
    fun canWake(): Boolean = savedNas.value?.let { wakeStore.macs(it.id).isNotEmpty() } == true

    /**
     * Sends the Wake-on-LAN packet of the NAS shown on the phone's network. False when the phone does
     * not know its MAC address yet (it learns it while the NAS answers); throws when nothing was sent.
     */
    suspend fun wake(): Boolean {
        val nas = savedNas.value ?: return false
        val macs = wakeStore.macs(nas.id).ifEmpty { return false }
        NasWake.send(appContext, macs, nas.endpoint.host)
        return true
    }

    /** Keeps the MAC addresses of [nasId] once a run, so Wake-on-LAN works while the NAS is off. */
    private fun learnMacs(nasId: String) {
        if (!macsRead.add(nasId)) return
        scope.launch {
            try {
                withLink { link -> if (link.nasId == nasId) link.client.macAddresses() else null }
                    ?.takeIf { it.isNotEmpty() }
                    ?.let { wakeStore.save(nasId, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Read again on the next run.
                macsRead.remove(nasId)
            }
        }
    }

    /** CPU, memory and network traffic now: one light call, for screens that show the NAS live. */
    suspend fun live(): LiveSample = withClient { it.liveSample() }

    /** True while the phone reaches networks through a VPN, where the multicast finder cannot see. */
    fun onVpn(): Boolean = VpnSweep.active(appContext)

    /**
     * NAS behind the phone's VPN: the NAS saved on this phone, at the address each was saved with,
     * and the networks the VPN reaches, asked host by host on DSM's standard ports and on those of
     * the saved NAS. For a phone on a VPN only.
     */
    suspend fun findOverVpn(): List<FoundNas> = VpnSweep.search(appContext, accounts.value)

    /** Runs [block] with a signed-in client of the NAS shown; signs in again once when DSM ended the session. */
    suspend fun <T> withClient(block: suspend (DsmClient) -> T): T = withLink { block(it.client) }

    /** The SSH sign-in of the NAS shown (Terminal): its address, DSM account and password. */
    suspend fun shellLogin(): ShellLogin = withContext(Dispatchers.IO) {
        val nas = store.active() ?: throw DsmError.NotSignedIn()
        val password = store.password(nas.id) ?: throw DsmError.NotSignedIn()
        ShellLogin(nas.id, nas.name, nas.endpoint.host.removeSurrounding("[", "]"), nas.account, password)
    }

    private suspend fun <T> withLink(block: suspend (Link) -> T): T {
        val first = connected()
        return try {
            block(first)
        } catch (_: DsmError.SessionExpired) {
            mutex.withLock { if (link === first) link = null }
            block(connected())
        }
    }

    /**
     * Onboarding, first step: is the DSM web API there? Throws [DsmError.UntrustedCertificate] (ask
     * the owner, then probe again with its fingerprint), [DsmError.MovedToHttps], [DsmError.Unreachable]
     * or [DsmError.NotDsm].
     */
    suspend fun probe(endpoint: DsmEndpoint, certificateSha256: String?) {
        DsmClient(endpoint, certificateSha256).apis()
    }

    /**
     * Onboarding, sign-in: signs in with what the owner typed, saves the NAS and shows it. [replacing]
     * is the saved NAS the owner edits; the same account at the same address also takes the place of
     * the one saved before. Either way its DSM device token goes with the sign-in, so DSM does not
     * ask a 2-step code it trusts this phone for.
     *
     * Throws [DsmError.OtpRequired] for accounts with 2-step verification (ask for the code, call
     * again with it; DSM then trusts this phone), and [DsmError.NotAllowed] for accounts that are not
     * administrators, since the system APIs answer administrators only.
     */
    suspend fun signIn(
        endpoint: DsmEndpoint,
        certificateSha256: String?,
        account: String,
        password: String,
        otpCode: String? = null,
        replacing: String? = null,
    ): NasStatus {
        val all = store.all()
        val known = all.firstOrNull { it.id == replacing } ?: all.firstOrNull { it.sameAccount(endpoint, account) }
        val deviceId = known?.takeIf { it.account.equals(account, ignoreCase = true) }?.let { store.deviceId(it.id) }
        val candidate = DsmClient(endpoint, certificateSha256)
        val session = candidate.login(DsmLogin(account, password, deviceName, deviceId), otpCode)
        try {
            candidate.call("SYNO.Core.System", "info", 1)
        } catch (e: DsmError.NotAllowed) {
            candidate.logout()
            throw e
        }
        val status = candidate.overview()
        val nas = SavedNas(known?.id ?: NasAccountStore.newId(), endpoint, account, status.name, status.model, status.bays, certificateSha256)
        store.save(nas, password, session.deviceId)
        use(Link(nas.id, candidate))
        lastStatus.value = status
        refresh()
        restorePackages()
        return status
    }

    /**
     * Whether [signIn] with these values would keep a second NAS on this phone. The first NAS is free, a second one
     * is Nasvue Pro (docs/PRO.md); the demo NAS never counts, so trying it first costs nothing, and changing it into
     * a real NAS adds one.
     */
    fun addsSecondNas(endpoint: DsmEndpoint, account: String, replacing: String? = null): Boolean =
        secondNas(savedAccounts.value, endpoint, account, replacing)

    /** Shows the saved NAS [id] instead of the one before; it signs in with the next request. */
    suspend fun switchTo(id: String) {
        if (savedNas.value?.id == id || store.all().none { it.id == id }) return
        store.activate(id)
        use(null)
        lastStatus.value = null
        refresh()
        restorePackages()
    }

    /**
     * Forgets the saved NAS [id] on this phone, with its password, DSM device token and the SSH keys trusted
     * for it; the NAS itself is not changed. When it was the one shown, the next saved NAS takes its place.
     */
    suspend fun remove(id: String) {
        val shown = savedNas.value?.id == id
        store.remove(id)
        wakeStore.forget(id)
        withContext(Dispatchers.IO) {
            answers.forget(id)
            NasSshHosts.forget(appContext, id)
        }
        if (shown) {
            use(null)
            lastStatus.value = null
        }
        refresh()
        if (shown) restorePackages()
    }

    /**
     * Signs out of the NAS shown: ends its DSM session and forgets its password and what the phone kept of it. The
     * NAS stays saved with its address, account and DSM device token, so signing in again asks only the password
     * (and no 2-step code for a phone DSM trusts). It runs on the app's scope: leaving the screen does not stop it.
     */
    fun signOut() {
        val nas = savedNas.value ?: return
        scope.launch {
            use(null)
            store.forgetPassword(nas.id)
            answers.forget(nas.id)
            lastStatus.value = null
            installed.value = null
            refresh()
        }
    }

    /**
     * Personal > Change password, for the account the app signs in with: once DSM took [new], the phone
     * keeps it in place of [current], so the next sign-in works.
     */
    suspend fun changeOwnPassword(current: String, new: String) {
        if (savedNas.value == null) throw DsmError.SessionExpired()
        withClient { it.changeOwnPassword(current, new) }
        keepPassword(new)
    }

    /** The account the app signs in with has [password] now (Personal, or Users & Groups): the next sign-in uses it. */
    fun keepPassword(password: String) {
        savedNas.value?.let { store.updatePassword(it.id, password) }
    }

    /**
     * Makes [next] the link of the NAS shown. The session before ends on its NAS in the background,
     * so a NAS out of reach does not hold the switch, and the readings start afresh.
     */
    private suspend fun use(next: Link?) {
        val previous = mutex.withLock { link.also { link = next } }
        if (previous != null && previous.client !== next?.client) scope.launch { previous.client.logout() }
        liveReader.clear()
    }

    private suspend fun connected(): Link = mutex.withLock {
        link ?: run {
            val nas = store.active() ?: throw DsmError.NotSignedIn()
            val password = store.password(nas.id) ?: throw DsmError.NotSignedIn()
            val deviceId = store.deviceId(nas.id)
            val fresh = DsmClient(nas.endpoint, nas.certificateSha256)
            val session = fresh.login(DsmLogin(nas.account, password, deviceName, deviceId))
            session.deviceId?.takeIf { it != deviceId }?.let { store.updateDeviceId(nas.id, it) }
            Link(nas.id, fresh).also { link = it }
        }
    }

    /** Keeps name, model and bays so the next start shows them before the NAS answers. */
    private fun remember(nasId: String, status: NasStatus) {
        val nas = store.all().firstOrNull { it.id == nasId } ?: return
        if (nas.name == status.name && nas.model == status.model && nas.bays == status.bays) return
        store.updateIdentity(nasId, status.name, status.model, status.bays)
        refresh()
    }

    private fun refresh() {
        savedAccounts.value = store.all()
        savedNas.value = store.active()
        signedOutNas.value = signedOutNow()
    }

    private fun signedOutNow(): Boolean = store.active()?.let { !store.hasPassword(it.id) } == true

    companion object {
        /** How this phone appears in the DSM list of trusted devices (2-step verification). */
        private val deviceName = "Nasvue (${Build.MANUFACTURER} ${Build.MODEL})"

        @Volatile
        private var instance: NasRepository? = null

        fun get(context: Context): NasRepository = instance ?: synchronized(this) {
            instance ?: NasRepository(context.applicationContext).also { instance = it }
        }
    }
}

/**
 * Whether saving [endpoint] and [account] among [saved] keeps two NAS besides the demo. The sign-in replaces the NAS
 * [replacing], or the one with the same account at the same address, as [NasRepository.signIn] does.
 */
internal fun secondNas(saved: List<SavedNas>, endpoint: DsmEndpoint, account: String, replacing: String?): Boolean {
    if (endpoint.isDemo) return false
    val known = saved.firstOrNull { it.id == replacing } ?: saved.firstOrNull { it.sameAccount(endpoint, account) }
    return saved.any { !it.endpoint.isDemo && it.id != known?.id }
}

/** The same DSM account at the same address (DSM account names ignore case, and so do host names). */
private fun SavedNas.sameAccount(other: DsmEndpoint, otherAccount: String): Boolean =
    endpoint.host.equals(other.host, ignoreCase = true) && endpoint.port == other.port && endpoint.https == other.https &&
        account.equals(otherAccount, ignoreCase = true)
