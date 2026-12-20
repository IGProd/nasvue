package com.igprod.solaris.feature.settings

import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ActionPill
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DangerRed
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.LinkRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowChevron
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.SolarisSwitch
import com.igprod.solaris.core.designsystem.component.ValueRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.component.nasPicture
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.DsmUpdate
import com.igprod.solaris.core.model.DsmUpdateCheck
import com.igprod.solaris.core.model.DsmUpdateRestart
import com.igprod.solaris.core.model.DsmUpdateStage
import com.igprod.solaris.core.model.PowerTask
import com.igprod.solaris.core.designsystem.R as DesignR
import com.igprod.solaris.core.pro.rememberProGate
import com.igprod.solaris.feature.settings.backup.PhotoBackupSection
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Screens the settings list leads to. */
enum class SettingsLink { Personal, Notifications, Network, Security, Users, Terminal, Pro }

@Composable
fun SettingsRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (SettingsLink) -> Unit,
    onAccounts: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val nas by NasRepository.get(LocalContext.current).saved.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    SettingsScreen(
        state,
        contentPadding,
        onBack,
        onOpen,
        onAccounts,
        viewModel::change,
        viewModel::power,
        viewModel::wake,
        viewModel::saveSchedule,
        viewModel::changeTime,
        viewModel::syncTime,
        viewModel::makeReport,
        viewModel::reportShared,
        viewModel::load,
        viewModel::noticeShown,
        modifier,
        onSignOut = viewModel::signOut,
        onReindex = viewModel::reindex,
        onBackUpConfiguration = viewModel::backUpConfiguration,
        onUpdate = UpdateActions(
            download = viewModel::downloadUpdate,
            stop = viewModel::stopUpdateDownload,
            check = viewModel::checkUpdate,
            acceptTerms = viewModel::acceptUpdateTerms,
            install = viewModel::installUpdate,
            drop = viewModel::dropUpdateCheck,
        ),
        nasName = nas?.name,
    )
}

/** DSM Update's steps, as the Update & restore card runs them. */
internal class UpdateActions(
    val download: () -> Unit = {},
    val stop: () -> Unit = {},
    val check: () -> Unit = {},
    val acceptTerms: () -> Unit = {},
    val install: () -> Unit = {},
    val drop: () -> Unit = {},
)

@Composable
internal fun SettingsScreen(
    state: SettingsUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpen: (SettingsLink) -> Unit,
    onAccounts: () -> Unit,
    onChange: (Setting, Any) -> Unit,
    onPower: (PowerAction) -> Unit,
    onWake: () -> Unit,
    onSaveSchedule: (List<PowerTask>) -> Unit,
    onChangeTime: (String, Map<String, Any>) -> Unit,
    onSyncTime: () -> Unit,
    onReport: () -> Unit,
    onReportShared: () -> Unit,
    onReload: () -> Unit,
    onNoticeShown: () -> Unit,
    modifier: Modifier = Modifier,
    onSignOut: () -> Unit = {},
    onReindex: () -> Unit = {},
    onBackUpConfiguration: (open: () -> OutputStream?) -> Unit = {},
    onUpdate: UpdateActions = UpdateActions(),
    /** The saved NAS's name: the Sign out question names it even before DSM's status comes, or when it never does. */
    nasName: String? = null,
) {
    var choosing by remember { mutableStateOf<ChoiceSetting?>(null) }
    var stoppingDownload by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<Pair<SwitchSetting, Boolean>?>(null) }
    var power by remember { mutableStateOf<PowerAction?>(null) }
    val proGate = rememberProGate()
    val activity = LocalActivity.current
    val context = LocalContext.current
    val reportTitle = stringResource(R.string.report_subject)
    val shareTitle = stringResource(R.string.report_share)
    // Update & Restore > Back up configuration: the owner picks where the .dss file goes on the phone.
    val configFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DSS_TYPE)) { uri ->
        if (uri != null) onBackUpConfiguration { context.contentResolver.openOutputStream(uri, "wt") }
    }
    // The report goes to the app the owner picks (mail, a chat, a forum).
    LaunchedEffect(state.report) {
        val report = state.report ?: return@LaunchedEffect
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, reportTitle)
            .putExtra(Intent.EXTRA_TEXT, report)
        val chooser = Intent.createChooser(send, shareTitle)
        if (activity != null) activity.startActivity(chooser) else context.startActivity(chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        onReportShared()
    }
    Box(modifier.fillMaxSize()) {
        SolarisPage(stringResource(R.string.settings_title), onBack, contentPadding = contentPadding) {
            Spacer(Modifier.height(16.dp))
            NasCard(state, onAccounts)
            SectionLabel(stringResource(R.string.settings_section_app))
            GlassCard {
                Column {
                    LinkRow(stringResource(R.string.settings_link_accounts), onClick = onAccounts)
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_link_personal)) { onOpen(SettingsLink.Personal) }
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_link_users)) { onOpen(SettingsLink.Users) }
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_link_security)) { onOpen(SettingsLink.Security) }
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_link_network)) { onOpen(SettingsLink.Network) }
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_link_terminal)) { onOpen(SettingsLink.Terminal) }
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_link_notifications)) { onOpen(SettingsLink.Notifications) }
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_report), enabled = !state.reporting) { proGate(onReport) }
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_link_pro)) { onOpen(SettingsLink.Pro) }
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_sign_out), danger = true) { signingOut = true }
                }
            }
            AppearanceSection()
            AlertsSection()
            PhotoBackupSection()
            when {
                state.loading && state.values.isEmpty() -> LoadingRows(stringResource(R.string.settings_loading))
                state.failure != null && state.values.isEmpty() -> Message(failureText(state.failure), stringResource(DesignR.string.action_retry), onReload)
                else -> {
                    val card: @Composable (SettingSection) -> Unit = { section ->
                        val shown = section.settings.filter { it.shown(state.values) }
                        // Indexing Service's Re-index, on a NAS (and an account) whose indexing answers.
                        val reindex = section.title == R.string.settings_section_indexing && state.reindexing != null
                        if (shown.isNotEmpty() || reindex) {
                            SectionLabel(stringResource(section.title))
                            GlassCard {
                                Column {
                                    if (reindex) {
                                        val running = state.reindexing == true
                                        ValueRow(
                                            stringResource(R.string.settings_reindex),
                                            stringResource(if (running) R.string.settings_reindexing else R.string.settings_reindex_action),
                                            onClick = onReindex,
                                            body = stringResource(R.string.settings_reindex_body),
                                            busy = running,
                                        )
                                        if (shown.isNotEmpty()) RowDivider()
                                    }
                                    shown.forEachIndexed { i, setting ->
                                        if (i > 0) RowDivider()
                                        when (setting) {
                                            is SwitchSetting -> SwitchRow(setting, setting.value(state.values).isOn(), setting.id in state.saving) { on ->
                                                val ask = if (on) setting.confirmOn else setting.confirmOff
                                                if (ask != null) confirming = setting to on else onChange(setting, on)
                                            }
                                            is ChoiceSetting -> Box {
                                                val value = setting.value(state.values)
                                                ChoiceRow(setting, value, setting.id in state.saving) { choosing = setting }
                                                if (choosing == setting) {
                                                    DropMenu(
                                                        choices = setting.choices.map { (choice, label) ->
                                                            val inUse = choice.toString() == value.toString()
                                                            MenuChoice(stringResource(label), selected = inUse) { if (!inUse) onChange(setting, choice) }
                                                        },
                                                        onDismiss = { choosing = null },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Control Panel's order: File Sharing and Connectivity, then System (Regional Options before
                    // Hardware & Power), then Services (Indexing Service).
                    val system = SettingSections.indexOfFirst { it.title == R.string.settings_section_hardware }.takeIf { it >= 0 } ?: SettingSections.size
                    SettingSections.take(system).forEach { card(it) }
                    TimeSection(
                        state.values,
                        state.zones,
                        state.saving,
                        onZone = { onChangeTime(TIME_ZONE_ID, mapOf("timezone" to it)) },
                        onServer = { onChangeTime(TIME_SERVER_ID, mapOf("enable_ntp" to "ntp", "server" to it)) },
                        onSync = onSyncTime,
                        onServe = { onChange(TimeServe, it) },
                    )
                    SettingSections.drop(system).forEach { card(it) }
                }
            }
            SectionLabel(stringResource(R.string.settings_section_power))
            GlassCard {
                Column {
                    // Wake-on-LAN in one place: DSM's switch that lets the NAS be woken, then waking it.
                    if (WakeOnLan.offered(state.values)) {
                        SwitchRow(WakeOnLan, WakeOnLan.value(state.values).isOn(), WakeOnLan.id in state.saving) { on -> onChange(WakeOnLan, on) }
                        RowDivider()
                    }
                    // Waking works while the NAS is off, so this row shows even when DSM does not answer.
                    LinkRow(stringResource(R.string.settings_wake), onClick = { proGate(onWake) })
                    RowDivider()
                    if (state.needsRestart) {
                        Text(
                            stringResource(R.string.settings_restart_needed),
                            style = SolarisType.CardLine,
                            color = SolarisColors.BadgeRed,
                            modifier = Modifier.padding(start = 18.dp, end = 14.dp, top = 12.dp),
                        )
                    }
                    LinkRow(stringResource(R.string.settings_restart), onClick = { power = PowerAction.Restart })
                    RowDivider()
                    LinkRow(stringResource(R.string.settings_shut_down), danger = true, onClick = { power = PowerAction.ShutDown })
                }
            }
            state.schedule?.let { PowerScheduleSection(it, state.scheduleSaving, onSaveSchedule) }
            SectionLabel(stringResource(R.string.settings_section_update_restore))
            GlassCard {
                Column {
                    state.update?.let { update ->
                        UpdateRow(update, state.updateBusy, onUpdate, onAskStop = { stoppingDownload = true })
                        RowDivider()
                    }
                    if (AutoUpdate.offered(state.values)) {
                        Box {
                            val value = AutoUpdate.value(state.values)
                            ChoiceRow(AutoUpdate, value, AutoUpdate.id in state.saving) { choosing = AutoUpdate }
                            if (choosing == AutoUpdate) {
                                DropMenu(
                                    choices = AutoUpdate.choices.map { (choice, label) ->
                                        val inUse = choice.toString() == value.toString()
                                        MenuChoice(stringResource(label), selected = inUse) { if (!inUse) onChange(AutoUpdate, choice) }
                                    },
                                    onDismiss = { choosing = null },
                                )
                            }
                        }
                        RowDivider()
                    }
                    ValueRow(
                        stringResource(R.string.settings_config_backup),
                        stringResource(if (state.backingUp) R.string.settings_config_saving else R.string.settings_config_save),
                        onClick = { configFile.launch(configFileName(state.status?.name)) },
                        body = stringResource(R.string.settings_config_backup_body),
                        busy = state.backingUp,
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
        NoticeBar(
            state.notice?.let { notice -> notice.failure?.let { stringResource(notice.text) + " " + failureText(it) } ?: stringResource(notice.text) },
            onNoticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }
    confirming?.let { (setting, on) ->
        ConfirmDialog(
            title = stringResource(setting.title),
            body = stringResource((if (on) setting.confirmOn else setting.confirmOff)!!),
            confirm = stringResource(if (on) R.string.settings_turn_on else R.string.settings_turn_off),
            dismiss = stringResource(DesignR.string.action_cancel),
            danger = true,
            onConfirm = {
                confirming = null
                onChange(setting, on)
            },
            onDismiss = { confirming = null },
        )
    }
    power?.let { action ->
        ConfirmDialog(
            title = stringResource(if (action == PowerAction.Restart) R.string.settings_restart_title else R.string.settings_shut_down_title),
            body = stringResource(if (action == PowerAction.Restart) R.string.settings_restart_body else R.string.settings_shut_down_body),
            confirm = stringResource(if (action == PowerAction.Restart) R.string.settings_restart else R.string.settings_shut_down),
            dismiss = stringResource(DesignR.string.action_cancel),
            danger = true,
            onConfirm = {
                power = null
                onPower(action)
            },
            onDismiss = { power = null },
        )
    }
    if (stoppingDownload) {
        ConfirmDialog(
            title = stringResource(R.string.settings_update_stop_title),
            body = stringResource(R.string.settings_update_stop_body),
            confirm = stringResource(R.string.settings_update_stop),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                stoppingDownload = false
                onUpdate.stop()
            },
            onDismiss = { stoppingDownload = false },
        )
    }
    state.updateCheck?.let { check -> UpdateCheckDialog(check, state.update?.version, onUpdate) }
    if (signingOut) {
        ConfirmDialog(
            title = stringResource(R.string.settings_sign_out_title, (state.status?.name ?: nasName).orEmpty()),
            body = stringResource(R.string.settings_sign_out_body),
            confirm = stringResource(R.string.settings_sign_out),
            dismiss = stringResource(DesignR.string.action_cancel),
            danger = true,
            onConfirm = {
                signingOut = false
                onSignOut()
            },
            onDismiss = { signingOut = false },
        )
    }
}

/** DSM's configuration backups are .dss files; the phone sees them as plain bytes. */
private const val DSS_TYPE = "application/octet-stream"

/** "HomeVault_20261207.dss", as DSM names its own backups: the NAS's name and the day. */
internal fun configFileName(nasName: String?, day: LocalDate = LocalDate.now()): String {
    val name = nasName.orEmpty().replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "NAS" }
    return "${name}_${day.format(DateTimeFormatter.BASIC_ISO_DATE)}.dss"
}

/** DSM Update in the Update & restore card: where DSM is with its update, and the one step it offers now. */
@Composable
private fun UpdateRow(update: DsmUpdate, busy: Boolean, actions: UpdateActions, onAskStop: () -> Unit) {
    val title = stringResource(R.string.settings_update)
    val version = update.version ?: "DSM"
    when (update.stage) {
        DsmUpdateStage.UpToDate -> ValueRow(title, stringResource(R.string.settings_update_none), onClick = {}, busy = true)
        DsmUpdateStage.Available -> ValueRow(
            title,
            stringResource(R.string.settings_update_download),
            onClick = actions.download,
            body = stringResource(if (update.failed) R.string.settings_update_available_failed else R.string.settings_update_available, version),
            busy = busy,
        )
        DsmUpdateStage.Downloading -> ValueRow(
            title,
            stringResource(R.string.settings_update_percent, update.percent),
            onClick = onAskStop,
            body = stringResource(R.string.settings_update_downloading, version),
            busy = busy,
        )
        DsmUpdateStage.Downloaded -> ValueRow(
            title,
            stringResource(R.string.settings_update_install),
            onClick = actions.check,
            body = stringResource(R.string.settings_update_downloaded, version),
            busy = busy,
        )
        DsmUpdateStage.Installing -> ValueRow(
            title,
            stringResource(R.string.settings_update_installing),
            onClick = {},
            body = stringResource(R.string.settings_update_installing_body),
            busy = true,
        )
        DsmUpdateStage.Busy -> ValueRow(
            title,
            stringResource(R.string.settings_update_busy),
            onClick = {},
            body = update.needsMegabytes?.let { stringResource(R.string.settings_update_space, it) } ?: stringResource(R.string.settings_update_busy_body),
            busy = true,
        )
    }
}

/** What DSM said before installing, in the order its page shows it: why it cannot, its EULA, then the confirm. */
@Composable
private fun UpdateCheckDialog(check: DsmUpdateCheck, version: String?, actions: UpdateActions) {
    when {
        !check.canInstall -> ConfirmDialog(
            title = stringResource(R.string.settings_update_blocked_title),
            body = listOfNotNull(
                check.reason,
                check.running.takeIf { it.isNotEmpty() }?.let { names ->
                    stringResource(R.string.settings_update_running, names.joinToString("\n") { "• $it" })
                },
            ).joinToString("\n\n").ifBlank { stringResource(R.string.settings_update_busy_body) },
            confirm = stringResource(R.string.settings_update_ok),
            dismiss = null,
            onConfirm = actions.drop,
            onDismiss = actions.drop,
        )
        check.terms != null -> ConfirmDialog(
            title = stringResource(R.string.settings_update_terms_title),
            body = check.terms,
            confirm = stringResource(R.string.settings_update_agree),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = actions.acceptTerms,
            onDismiss = actions.drop,
        )
        else -> ConfirmDialog(
            title = stringResource(R.string.settings_update_confirm_title, version ?: "DSM"),
            body = listOfNotNull(
                when (check.restart) {
                    DsmUpdateRestart.Reboot -> stringResource(R.string.settings_update_reboot)
                    DsmUpdateRestart.AllServices -> stringResource(R.string.settings_update_restart_all)
                    DsmUpdateRestart.SomeServices -> if (check.restarting.isEmpty()) {
                        stringResource(R.string.settings_update_restart_unnamed)
                    } else {
                        stringResource(R.string.settings_update_restart_some, check.restarting.joinToString(", "))
                    }
                    DsmUpdateRestart.None -> stringResource(R.string.settings_update_restart_none)
                },
                check.stopping.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.settings_update_stopping, it.joinToString(", ")) },
                check.note,
            ).joinToString("\n\n"),
            confirm = stringResource(R.string.settings_update_install),
            dismiss = stringResource(DesignR.string.action_cancel),
            danger = true,
            onConfirm = actions.install,
            onDismiss = actions.drop,
        )
    }
}

@Composable
private fun NasCard(state: SettingsUiState, onAccounts: () -> Unit) {
    val nas = state.status ?: return
    GlassCard {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onAccounts).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(nasPicture(nas.look)), contentDescription = null, modifier = Modifier.size(64.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(nas.name, style = SolarisType.NoticeTitle, color = SolarisColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(listOf(nas.model, nas.osVersion).filter { it.isNotBlank() }.joinToString(" · "), style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary)
                if (state.power != null) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        stringResource(if (state.power == PowerAction.Restart) R.string.settings_restarting else R.string.settings_shutting_down),
                        style = SolarisType.NoticeBody.copy(fontWeight = FontWeight.SemiBold),
                        color = SolarisColors.Orange,
                    )
                }
            }
            RowChevron()
        }
    }
}

@Composable
internal fun SwitchRow(setting: SwitchSetting, on: Boolean, saving: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(setting.title), style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = SolarisColors.Ink)
            setting.body?.let {
                Spacer(Modifier.height(2.dp))
                Text(stringResource(it), style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
            }
        }
        Spacer(Modifier.width(12.dp))
        // Dimmed while DSM saves the change.
        SolarisSwitch(on, onCheckedChange = { if (!saving) onChange(it) }, modifier = Modifier.alpha(if (saving) 0.5f else 1f))
    }
}

@Composable
private fun ChoiceRow(setting: ChoiceSetting, value: Any?, saving: Boolean, onClick: () -> Unit) {
    val label = setting.choices.firstOrNull { it.first.toString() == value.toString() }?.let { stringResource(it.second) } ?: value?.toString().orEmpty()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = !saving, role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(setting.title), style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = SolarisColors.Ink)
            setting.body?.let {
                Spacer(Modifier.height(2.dp))
                Text(stringResource(it), style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(label, style = SolarisType.CardLine.copy(fontWeight = FontWeight.SemiBold), color = if (saving) SolarisColors.InkMuted else SolarisColors.Orange)
        Spacer(Modifier.width(8.dp))
        RowChevron()
    }
}

@Composable
private fun Message(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Spacer(Modifier.height(16.dp))
    GlassCard {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary, textAlign = TextAlign.Center)
            if (action != null) {
                Spacer(Modifier.height(14.dp))
                ActionPill(action, onAction)
            }
        }
    }
}
