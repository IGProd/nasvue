package com.igprod.solaris.feature.settings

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
import com.igprod.solaris.core.dsm.checkDsmUpdate
import com.igprod.solaris.core.dsm.downloadDsmUpdate
import com.igprod.solaris.core.dsm.dsmUpdate
import com.igprod.solaris.core.dsm.dsmUpdateOffer
import com.igprod.solaris.core.dsm.exportConfiguration
import com.igprod.solaris.core.dsm.installDsmUpdate
import com.igprod.solaris.core.dsm.stopDsmUpdateDownload
import com.igprod.solaris.core.dsm.failure
import com.igprod.solaris.core.dsm.mediaReindexing
import com.igprod.solaris.core.dsm.REGION_NTP
import com.igprod.solaris.core.dsm.REGION_NTP_SERVER
import com.igprod.solaris.core.dsm.powerSchedule
import com.igprod.solaris.core.dsm.readSettings
import com.igprod.solaris.core.dsm.reindexMedia
import com.igprod.solaris.core.dsm.restartNas
import com.igprod.solaris.core.dsm.savePowerSchedule
import com.igprod.solaris.core.dsm.shutDownNas
import com.igprod.solaris.core.dsm.storage
import com.igprod.solaris.core.dsm.syncTime
import com.igprod.solaris.core.dsm.timeZones
import com.igprod.solaris.core.dsm.writeSettings
import com.igprod.solaris.core.model.DsmUpdate
import com.igprod.solaris.core.model.DsmUpdateCheck
import com.igprod.solaris.core.model.DsmUpdateOffer
import com.igprod.solaris.core.model.DsmUpdateStage
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.NasStatus
import com.igprod.solaris.core.model.PowerTask
import com.igprod.solaris.core.model.TimeZoneChoice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDateTime

/** One setting of DSM on the Settings screen: [key] in the settings of [api]. */
sealed interface Setting {
    val id: String
    val api: String
    val key: String

    @get:StringRes
    val title: Int

    @get:StringRes
    val body: Int?

    /** A switch that must be on for this setting to show, as DSM's page greys the setting out otherwise. */
    val needs: SwitchSetting? get() = null
}

/**
 * On or off. [confirmOn] and [confirmOff] ask first, with that text, when the change weakens the NAS. [alsoWhenOn]
 * is what DSM's page changes too when the switch goes on.
 */
data class SwitchSetting(
    override val id: String,
    override val api: String,
    override val key: String,
    @StringRes override val title: Int,
    @StringRes override val body: Int? = null,
    @StringRes val confirmOn: Int? = null,
    @StringRes val confirmOff: Int? = null,
    override val needs: SwitchSetting? = null,
    val alsoWhenOn: SettingChange? = null,
) : Setting

/** [changes] to the settings of [api], made only when [onlyIf] (a switch of [api]) is on, or always without it. */
data class SettingChange(val api: String, val changes: Map<String, Any>, val onlyIf: String? = null)

/** One of [choices]: DSM's value and its label. A value DSM has that the app does not know shows as it is. */
data class ChoiceSetting(
    override val id: String,
    override val api: String,
    override val key: String,
    @StringRes override val title: Int,
    @StringRes override val body: Int? = null,
    val choices: List<Pair<Any, Int>>,
) : Setting

data class SettingSection(@StringRes val title: Int, val settings: List<Setting>)

/** DSM's Wake-on-LAN switch, shown in the Power card next to waking the NAS now (Hardware & Power > Power in DSM). */
val WakeOnLan = SwitchSetting("wol", "SYNO.Core.Hardware.PowerRecovery", "wol1", R.string.settings_wol, R.string.settings_wol_body)

/**
 * What DSM installs by itself, as Update & Restore > DSM Update > Update Settings sets it (`autoupdate_type`; DSM's page
 * checks "hotfix-security" first). Values and labels follow DSM's page: "hotfix-security" installs important updates,
 * "hotfix" the latest ones, "notify" only tells. DSM hides "notify" on a NAS whose synoinfo lacks
 * show_autoupdatetype_notify="yes"; the app still offers it. Shown in the Update & restore card; the schedule is not
 * sent, so DSM keeps it.
 */
val AutoUpdate = ChoiceSetting(
    "auto_update",
    "SYNO.Core.Upgrade.Setting",
    "autoupdate_type",
    R.string.settings_auto_update,
    R.string.settings_auto_update_body,
    listOf(
        "hotfix-security" to R.string.settings_auto_update_security,
        "hotfix" to R.string.settings_auto_update_latest,
        "notify" to R.string.settings_auto_update_notify,
    ),
)

/** What a setting is now, as DSM said or as the owner just set it. */
fun Setting.value(values: Map<String, Map<String, Any?>>): Any? = values[api]?.get(key)

/** True when DSM's answer holds this setting: the app shows only what this NAS has. */
fun Setting.offered(values: Map<String, Map<String, Any?>>): Boolean = values[api]?.containsKey(key) == true

/** True when the setting shows: this NAS has it, and the switch it [needs] is on (or this NAS lacks that switch). */
fun Setting.shown(values: Map<String, Map<String, Any?>>): Boolean =
    offered(values) && needs.let { it == null || !it.offered(values) || it.value(values).isOn() }

/** DSM's booleans come as true and false, sometimes as "yes"/"no" or 1/0. */
fun Any?.isOn(): Boolean = when (this) {
    is Boolean -> this
    is Number -> toInt() != 0
    is String -> equals("true", ignoreCase = true) || equals("yes", ignoreCase = true) || this == "1"
    else -> false
}

internal const val SMB = "SYNO.Core.FileServ.SMB"
private const val AFP = "SYNO.Core.FileServ.AFP"
private const val NFS = "SYNO.Core.FileServ.NFS"
private const val FTP = "SYNO.Core.FileServ.FTP"
private const val SFTP = "SYNO.Core.FileServ.FTP.SFTP"
private const val RSYNC = "SYNO.Backup.Service.NetworkBackup"
private const val TERMINAL = "SYNO.Core.Terminal"
private const val SNMP = "SYNO.Core.SNMP"
private const val WEB = "SYNO.Core.Web.DSM"
private const val BEEP = "SYNO.Core.Hardware.BeepControl"
private const val RECOVERY = "SYNO.Core.Hardware.PowerRecovery"
private const val FAN = "SYNO.Core.Hardware.FanSpeed"
private const val HIBERNATION = "SYNO.Core.Hardware.Hibernation"
private const val ZRAM = "SYNO.Core.Hardware.ZRAM"
private const val LED = "SYNO.Core.Hardware.Led.Brightness"
private const val THUMBNAILS = "SYNO.Core.MediaIndexing.ThumbnailQuality"
private const val TRANSFER_LOG = "SYNO.Core.SyslogClient.FileTransfer"
private const val DISCOVERY = "SYNO.Core.FileServ.ServiceDiscovery"
private const val BONJOUR_PRINTERS = "SYNO.Core.ExternalDevice.Printer.BonjourSharing"
private const val REFLINK = "SYNO.Core.FileServ.ReflinkCopy"

/** DSM's flag that a change (memory compression, for one) takes effect only after a restart. */
internal const val NEED_REBOOT = "SYNO.Core.Hardware.NeedReboot"

private val Afp = SwitchSetting("afp", AFP, "enable_afp", R.string.settings_afp, R.string.settings_afp_body)
private val Bonjour = SwitchSetting("bonjour", WEB, "enable_avahi", R.string.settings_bonjour, R.string.settings_bonjour_body)

/**
 * Time Machine over SMB, as File Services > Advanced saves it: with SMB on, DSM's page also sets SMB up the way
 * Time Machine needs it (SMB3, opportunistic locking, durable handles, SMB2 leases).
 */
private val TimeMachineSmb = SwitchSetting(
    "time_machine_smb",
    DISCOVERY,
    "enable_smb_time_machine",
    R.string.settings_time_machine_smb,
    R.string.settings_time_machine_smb_body,
    needs = Bonjour,
    alsoWhenOn = SettingChange(
        SMB,
        mapOf("enable_samba" to true, "smb_max_protocol" to 3, "enable_op_lock" to true, "enable_durable_handles" to true, "enable_smb2_leases" to true),
        onlyIf = "enable_samba",
    ),
)

/**
 * The settings the screen offers, by section, as DSM's Control Panel names them. Each has one place in the app (owner,
 * 5 Dec 2026: no duplicates): SSH is on the Terminal page, QuickConnect and the firewall on the Network page, Auto
 * Block on the Security page, Wake-on-LAN in the Power card ([WakeOnLan]).
 */
val SettingSections: List<SettingSection> = listOf(
    SettingSection(
        R.string.settings_section_files,
        listOf(
            SwitchSetting("smb", SMB, "enable_samba", R.string.settings_smb, R.string.settings_smb_body),
            Afp,
            SwitchSetting("afp_log", TRANSFER_LOG, "afp", R.string.settings_afp_log, R.string.settings_transfer_log_body, needs = Afp),
            SwitchSetting("nfs", NFS, "enable_nfs", R.string.settings_nfs, R.string.settings_nfs_body),
            SwitchSetting("ftp", FTP, "enable_ftp", R.string.settings_ftp, R.string.settings_ftp_body),
            SwitchSetting("ftps", FTP, "enable_ftps", R.string.settings_ftps, R.string.settings_ftps_body),
            // DSM's FTP page keeps one transfer log for FTP and FTPS.
            SwitchSetting("ftp_log", TRANSFER_LOG, "ftp", R.string.settings_ftp_log, R.string.settings_transfer_log_body),
            SwitchSetting("sftp", SFTP, "enable", R.string.settings_sftp, R.string.settings_sftp_body),
            SwitchSetting("rsync", RSYNC, "enable", R.string.settings_rsync, R.string.settings_rsync_body),
        ),
    ),
    // File Services > Advanced: how computers find the NAS, and copies inside a Btrfs volume.
    SettingSection(
        R.string.settings_section_files_advanced,
        listOf(
            SwitchSetting("ssdp", WEB, "enable_ssdp", R.string.settings_ssdp, R.string.settings_ssdp_body),
            Bonjour,
            SwitchSetting(
                "bonjour_printers",
                BONJOUR_PRINTERS,
                "enable_bonjour_support",
                R.string.settings_bonjour_printers,
                R.string.settings_bonjour_printers_body,
                needs = Bonjour,
            ),
            TimeMachineSmb,
            SwitchSetting(
                "time_machine_afp",
                DISCOVERY,
                "enable_afp_time_machine",
                R.string.settings_time_machine_afp,
                R.string.settings_time_machine_afp_body,
                needs = Bonjour,
            ),
            SwitchSetting("reflink", REFLINK, "reflink_copy_enable", R.string.settings_reflink, R.string.settings_reflink_body),
        ),
    ),
    SettingSection(
        R.string.settings_section_access,
        listOf(
            SwitchSetting(
                "telnet",
                TERMINAL,
                "enable_telnet",
                R.string.settings_telnet,
                R.string.settings_telnet_body,
                confirmOn = R.string.settings_telnet_confirm,
            ),
            SwitchSetting("snmp", SNMP, "enable_snmp", R.string.settings_snmp, R.string.settings_snmp_body),
            SwitchSetting("https", WEB, "enable_https_redirect", R.string.settings_https_redirect, R.string.settings_https_redirect_body),
        ),
    ),
    SettingSection(
        R.string.settings_section_hardware,
        listOf(
            ChoiceSetting(
                "fan",
                FAN,
                "dual_fan_speed",
                R.string.settings_fan,
                R.string.settings_fan_body,
                listOf("quietfan" to R.string.settings_fan_quiet, "coolfan" to R.string.settings_fan_cool, "fullfan" to R.string.settings_fan_full),
            ),
            ChoiceSetting(
                "hibernation",
                HIBERNATION,
                "internal_hd_idletime",
                R.string.settings_hibernation,
                R.string.settings_hibernation_body,
                listOf(
                    0 to R.string.settings_never,
                    10 to R.string.settings_minutes_10,
                    20 to R.string.settings_minutes_20,
                    30 to R.string.settings_minutes_30,
                    60 to R.string.settings_hour_1,
                    120 to R.string.settings_hours_2,
                    180 to R.string.settings_hours_3,
                    300 to R.string.settings_hours_5,
                ),
            ),
            SwitchSetting("recovery", RECOVERY, "rc_power_config", R.string.settings_power_recovery, R.string.settings_power_recovery_body),
            SwitchSetting("zram", ZRAM, "enable_zram", R.string.settings_zram, R.string.settings_zram_body),
            // Only models whose lights dim answer (DSM's "support_led_brightness_adjustment").
            ChoiceSetting(
                "led",
                LED,
                "led_brightness",
                R.string.settings_led,
                R.string.settings_led_body,
                listOf(
                    0 to R.string.settings_led_0,
                    1 to R.string.settings_led_1,
                    2 to R.string.settings_led_2,
                    3 to R.string.settings_led_3,
                    4 to R.string.settings_led_4,
                    5 to R.string.settings_led_5,
                    6 to R.string.settings_led_6,
                    7 to R.string.settings_led_7,
                ),
            ),
            SwitchSetting("beep_fan", BEEP, "fan_fail", R.string.settings_beep_fan),
            SwitchSetting("beep_volume", BEEP, "volume_crash", R.string.settings_beep_volume),
            SwitchSetting("beep_on", BEEP, "poweron_beep", R.string.settings_beep_power_on),
            SwitchSetting("beep_off", BEEP, "poweroff_beep", R.string.settings_beep_power_off),
        ),
    ),
    SettingSection(
        R.string.settings_section_indexing,
        listOf(
            ChoiceSetting(
                "thumbnails",
                THUMBNAILS,
                "thumbnail_quality",
                R.string.settings_thumbnails,
                R.string.settings_thumbnails_body,
                listOf("normal" to R.string.settings_thumbnails_normal, "high" to R.string.settings_thumbnails_high),
            ),
        ),
    ),
)

/** The owner asked the NAS to restart or to shut down. */
enum class PowerAction { Restart, ShutDown }

data class SettingsNotice(@StringRes val text: Int, val failure: Failure? = null)

data class SettingsUiState(
    val loading: Boolean = true,
    val failure: Failure? = null,
    /** Each API's settings as DSM gave them, with the owner's changes. */
    val values: Map<String, Map<String, Any?>> = emptyMap(),
    /** Settings on their way to DSM, by id. */
    val saving: Set<String> = emptySet(),
    val status: NasStatus? = null,
    /** The power action DSM took. */
    val power: PowerAction? = null,
    /** DSM's power schedule; null until read, and on a NAS without one. */
    val schedule: List<PowerTask>? = null,
    val scheduleSaving: Boolean = false,
    /** The time zones DSM offers; null until read. */
    val zones: List<TimeZoneChoice>? = null,
    /** True while the health report is being written. */
    val reporting: Boolean = false,
    /** The health report, ready to share; null once shared. */
    val report: String? = null,
    /** True while the Indexing Service reads the media folders again; null on a NAS (or account) it does not answer. */
    val reindexing: Boolean? = null,
    /** True while DSM's configuration backup is being written to the phone. */
    val backingUp: Boolean = false,
    /** DSM's own update (Update & Restore > DSM Update); null until read, and where DSM does not answer. */
    val update: DsmUpdate? = null,
    /** True while a DSM update request is on its way (download, stop, the check before installing, install). */
    val updateBusy: Boolean = false,
    /** What DSM said before installing, waiting for the owner: why it cannot, its EULA, then the confirm. */
    val updateCheck: DsmUpdateCheck? = null,
    val notice: SettingsNotice? = null,
) {
    /** DSM waits for a restart to finish a change. */
    val needsRestart: Boolean get() = values[NEED_REBOOT]?.get("need_reboot").isOn()
}

/**
 * DSM settings read together on open, each change saved at once and read back from DSM. [only] keeps a page to the
 * settings of those APIs (SMB Service's page), without the Settings page's power schedule and time zones.
 */
class SettingsViewModel(private val repository: NasRepository, private val only: List<String>? = null) : ViewModel() {

    private val state = MutableStateFlow(SettingsUiState(status = repository.status.value))
    val uiState: StateFlow<SettingsUiState> = state.asStateFlow()
    private val beat = LiveBeat()

    // Regional Options > Time has its own section, read with the rest.
    private val apis = only
        ?: (SettingSections.flatMap { it.settings }.map { it.api } + WakeOnLan.api + AutoUpdate.api + REGION_NTP + REGION_NTP_SERVER + NEED_REBOOT)
            .distinct()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            state.update { it.copy(loading = true, failure = null) }
            attempt { repository.withClient { it.readSettings(apis) } }
                .onSuccess { values -> state.update { it.copy(loading = false, values = values, status = repository.status.value) } }
                .onFailure { e -> state.update { it.copy(loading = false, failure = e.failure()) } }
            if (only != null) return@launch
            // Only models with a power schedule answer: the section shows on those alone.
            attempt { repository.withClient { it.powerSchedule() } }.onSuccess { tasks -> state.update { it.copy(schedule = tasks) } }
            if (REGION_NTP in state.value.values && state.value.zones == null) {
                attempt { repository.withClient { it.timeZones() } }.onSuccess { zones -> state.update { it.copy(zones = zones) } }
            }
            attempt { repository.withClient { it.mediaReindexing() } }.onSuccess { on -> state.update { it.copy(reindexing = on) } }
            readUpdate(askSynology = true)
        }
    }

    /** What Synology offers this NAS, asked once a visit as DSM's page asks it; null until asked. */
    private var offer: DsmUpdateOffer? = null

    /** DSM Update: what Synology offers when [askSynology] (or not asked yet), then where DSM is with it. */
    private suspend fun readUpdate(askSynology: Boolean) {
        if (askSynology || offer == null) {
            offer = attempt { repository.withClient { it.dsmUpdateOffer() } }.getOrNull() ?: offer
        }
        attempt { repository.withClient { it.dsmUpdate(offer ?: DsmUpdateOffer()) } }
            .onSuccess { update -> state.update { if (it.updateBusy) it else it.copy(update = update) } }
    }

    /**
     * Settings changed elsewhere (DSM's web pages, another phone) show here too: read again at once when the page
     * shows again, then every few seconds while it shows. Not while a change is on its way: DSM's answer to it shows.
     */
    suspend fun watch() = beat.run({ LiveRead.HEAVY_MS }) {
        val current = state.value
        if (!current.loading && current.failure == null && current.saving.isEmpty() && !current.scheduleSaving) {
            attempt { repository.withClient { it.readSettings(apis) } }
                .onSuccess { values -> state.update { if (it.saving.isEmpty()) it.copy(values = values, status = repository.status.value) else it } }
            if (current.schedule != null) {
                attempt { repository.withClient { it.powerSchedule() } }
                    .onSuccess { tasks -> state.update { if (it.scheduleSaving) it else it.copy(schedule = tasks) } }
            }
            if (current.reindexing == true) {
                attempt { repository.withClient { it.mediaReindexing() } }.onSuccess { on -> state.update { it.copy(reindexing = on) } }
            }
            // DSM's own status only (one light call); Synology's server is asked again on the next visit.
            if (current.update != null && !current.updateBusy) readUpdate(askSynology = false)
        }
    }

    /** DSM Update > Download: DSM fetches what Synology offers, then keeps it until it is installed. */
    fun downloadUpdate() = updateStep(R.string.settings_update_download_failed) { client ->
        client.downloadDsmUpdate((offer ?: DsmUpdateOffer()).target)
    }

    /** Stops the download on its way. */
    fun stopUpdateDownload() = updateStep(R.string.settings_update_stop_failed) { it.stopDsmUpdateDownload() }

    /** Install, first step: DSM checks the downloaded update as its page does; what it says shows before anything installs. */
    fun checkUpdate() {
        val update = state.value.update ?: return
        if (state.value.updateBusy) return
        state.update { it.copy(updateBusy = true) }
        viewModelScope.launch {
            attempt { repository.withClient { it.checkDsmUpdate(update.patch) } }
                .onSuccess { check -> state.update { it.copy(updateBusy = false, updateCheck = check) } }
                .onFailure { e -> state.update { it.copy(updateBusy = false, notice = SettingsNotice(R.string.settings_update_check_failed, e.failure())) } }
        }
    }

    /** The owner agreed to Synology's EULA: the confirm comes next. */
    fun acceptUpdateTerms() {
        state.update { it.copy(updateCheck = it.updateCheck?.copy(terms = null)) }
    }

    /** The owner closed what DSM said before installing: nothing installs. */
    fun dropUpdateCheck() {
        state.update { it.copy(updateCheck = null) }
    }

    /** Install, last step: DSM installs what it downloaded, then stops answering until it is done. */
    fun installUpdate() {
        state.update { it.copy(updateCheck = null) }
        updateStep(R.string.settings_update_install_failed, after = { it.copy(update = it.update?.copy(stage = DsmUpdateStage.Installing)) }) {
            it.installDsmUpdate()
        }
    }

    /** One DSM Update request ([failed] says so when DSM refuses it), then DSM's status, unless [after] sets it. */
    private fun updateStep(
        @StringRes failed: Int,
        after: ((SettingsUiState) -> SettingsUiState)? = null,
        block: suspend (DsmClient) -> Unit,
    ) {
        if (state.value.updateBusy) return
        state.update { it.copy(updateBusy = true) }
        viewModelScope.launch {
            val done = attempt { repository.withClient { block(it) } }
            done.exceptionOrNull()?.let { e -> state.update { it.copy(notice = SettingsNotice(failed, e.failure())) } }
            if (done.isSuccess && after != null) {
                state.update { after(it).copy(updateBusy = false) }
            } else {
                state.update { it.copy(updateBusy = false) }
                readUpdate(askSynology = false)
            }
        }
    }

    /**
     * Update & Restore > Back up configuration: DSM's .dss file goes to the stream [open] gives (the file the owner
     * picked on the phone).
     */
    fun backUpConfiguration(open: () -> OutputStream?) {
        if (state.value.backingUp) return
        state.update { it.copy(backingUp = true) }
        viewModelScope.launch {
            val saved = attempt {
                repository.withClient { client ->
                    val sink = withContext(Dispatchers.IO) { open() } ?: throw IOException("the phone gave no file to write")
                    sink.use { client.exportConfiguration(it) }
                }
            }
            state.update { current ->
                current.copy(
                    backingUp = false,
                    notice = saved.exceptionOrNull()?.let { SettingsNotice(R.string.settings_config_failed, it.failure()) }
                        ?: SettingsNotice(R.string.settings_config_saved),
                )
            }
        }
    }

    /** Indexing Service > Re-index: the photos, music and videos of the indexed folders are read again. */
    fun reindex() {
        if (state.value.reindexing != false) return
        state.update { it.copy(reindexing = true) }
        viewModelScope.launch {
            val started = attempt { repository.withClient { it.reindexMedia() } }
            state.update { current ->
                current.copy(
                    reindexing = started.isSuccess,
                    notice = started.exceptionOrNull()?.let { SettingsNotice(R.string.settings_reindex_failed, it.failure()) }
                        ?: SettingsNotice(R.string.settings_reindex_started),
                )
            }
        }
    }

    /** Changes DSM's time settings; "change_time" false keeps the clock as it is, as DSM's page does. */
    fun changeTime(id: String, changes: Map<String, Any>) = save(id, REGION_NTP, changes + ("change_time" to false))

    /** Sets the NAS's clock from its time server now. */
    fun syncTime() {
        val server = state.value.values[REGION_NTP]?.get("server")?.toString()?.takeIf { it.isNotBlank() } ?: return
        if (TIME_SYNC_ID in state.value.saving) return
        state.update { it.copy(saving = it.saving + TIME_SYNC_ID) }
        viewModelScope.launch {
            val synced = attempt { repository.withClient { it.syncTime(server) } }
            state.update { current ->
                current.copy(
                    saving = current.saving - TIME_SYNC_ID,
                    notice = synced.exceptionOrNull()?.let { SettingsNotice(R.string.time_not_synced, it.failure()) }
                        ?: SettingsNotice(R.string.time_synced),
                )
            }
        }
    }

    /** Reads the dashboard and the storage again and writes the health report (Pro, gated by the screen). */
    fun makeReport() {
        if (state.value.reporting) return
        state.update { it.copy(reporting = true) }
        viewModelScope.launch {
            val made = attempt {
                val status = repository.overview()
                val storage = attempt { repository.withClient { it.storage() } }.getOrNull()
                healthReport(status, storage, LocalDateTime.now())
            }
            state.update { current ->
                current.copy(
                    reporting = false,
                    report = made.getOrNull(),
                    notice = made.exceptionOrNull()?.let { SettingsNotice(R.string.report_failed, it.failure()) },
                )
            }
        }
    }

    fun reportShared() {
        state.update { it.copy(report = null) }
    }

    /** Sends the Wake-on-LAN packet of the NAS shown on the phone's network (Pro, gated by the screen). */
    fun wake() {
        viewModelScope.launch {
            val notice = attempt { repository.wake() }.fold(
                onSuccess = { sent -> SettingsNotice(if (sent) R.string.settings_wake_sent else R.string.settings_wake_unknown) },
                onFailure = { e -> SettingsNotice(R.string.settings_wake_failed, e.failure()) },
            )
            state.update { it.copy(notice = notice) }
        }
    }

    /** Saves the whole power schedule, as DSM's page does, then shows what DSM kept. */
    fun saveSchedule(tasks: List<PowerTask>) {
        val before = state.value.schedule ?: return
        if (state.value.scheduleSaving) return
        state.update { it.copy(scheduleSaving = true, schedule = tasks) }
        viewModelScope.launch {
            val saved = attempt { repository.withClient { it.savePowerSchedule(tasks) } }
            val fresh = attempt { repository.withClient { it.powerSchedule() } }.getOrNull()
            state.update { current ->
                current.copy(
                    scheduleSaving = false,
                    schedule = fresh ?: if (saved.isSuccess) tasks else before,
                    notice = saved.exceptionOrNull()?.let { SettingsNotice(R.string.schedule_not_saved, it.failure()) }
                        ?: SettingsNotice(R.string.schedule_saved),
                )
            }
        }
    }

    fun change(setting: Setting, value: Any) {
        val values = state.value.values
        val also = (setting as? SwitchSetting)?.alsoWhenOn
            ?.takeIf { value == true && it.api in values && (it.onlyIf == null || values[it.api]?.get(it.onlyIf).isOn()) }
        save(setting.id, setting.api, mapOf(setting.key to value), also)
    }

    /**
     * Saves [changes] to the settings of [api] at once ([id] shows it saving), then [also] when that worked, as
     * DSM's page saves them together, and shows what DSM kept.
     */
    private fun save(id: String, api: String, changes: Map<String, Any>, also: SettingChange? = null) {
        if (id in state.value.saving) return
        val before = state.value.values[api] ?: return
        val alsoBefore = also?.let { state.value.values[it.api] }
        state.update { it.copy(saving = it.saving + id, values = it.values + (api to before + changes)) }
        viewModelScope.launch {
            val saved = attempt {
                repository.withClient { client ->
                    client.writeSettings(api, before, changes)
                    if (also != null && alsoBefore != null) client.writeSettings(also.api, alsoBefore, also.changes)
                }
            }
            // What DSM keeps, which may differ from what was sent.
            val fresh = attempt { repository.withClient { it.readSettings(listOfNotNull(api, also?.api)) } }.getOrNull().orEmpty()
            state.update { current ->
                current.copy(
                    saving = current.saving - id,
                    values = current.values + fresh + (api to (fresh[api] ?: if (saved.isSuccess) before + changes else before)),
                    notice = saved.exceptionOrNull()?.let { SettingsNotice(R.string.settings_not_saved, it.failure()) },
                )
            }
        }
    }

    fun power(action: PowerAction) {
        viewModelScope.launch {
            attempt {
                repository.withClient { client ->
                    when (action) {
                        PowerAction.Restart -> client.restartNas()
                        PowerAction.ShutDown -> client.shutDownNas()
                    }
                }
            }
                .onSuccess {
                    state.update {
                        it.copy(
                            power = action,
                            notice = SettingsNotice(if (action == PowerAction.Restart) R.string.settings_restarting else R.string.settings_shutting_down),
                        )
                    }
                }
                .onFailure { e -> state.update { it.copy(notice = SettingsNotice(R.string.settings_power_failed, e.failure())) } }
        }
    }

    fun noticeShown() {
        state.update { it.copy(notice = null) }
    }

    /** Settings > Sign out: the app then asks the password of this NAS before it shows anything of it. */
    fun signOut() {
        repository.signOut()
    }

    companion object {
        fun factory(repository: NasRepository, only: List<String>? = null): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(repository, only) }
        }
    }
}
