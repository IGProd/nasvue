package com.igprod.solaris.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.designsystem.R as DesignR

/**
 * SMB Service's own page (DSM's Control Panel > File Services > SMB): the service, then the options DSM keeps for it.
 * Each row shows only when this NAS's answer has its setting, so a DSM without one shows nothing it cannot change.
 */
internal val SmbOptions: List<SwitchSetting> = listOf(
    SwitchSetting("smb_master", SMB, "enable_local_master_browser", R.string.smb_master, R.string.smb_master_body),
    // The same switch under the name some DSM versions answer with.
    SwitchSetting("smb_master_short", SMB, "local_master", R.string.smb_master, R.string.smb_master_body),
    SwitchSetting("smb_versions", SMB, "disable_shadow_copy", R.string.smb_versions, R.string.smb_versions_body),
    SwitchSetting("smb_hide", SMB, "enable_access_based_share_enum", R.string.smb_hide, R.string.smb_hide_body),
    SwitchSetting("smb_oplock", SMB, "enable_op_lock", R.string.smb_oplock, R.string.smb_oplock_body),
    SwitchSetting("smb_leases", SMB, "enable_smb2_leases", R.string.smb_leases, R.string.smb_leases_body),
    SwitchSetting("smb_durable", SMB, "enable_durable_handles", R.string.smb_durable, R.string.smb_durable_body),
    SwitchSetting("smb_dfs", SMB, "enable_msdfs", R.string.smb_dfs, R.string.smb_dfs_body),
    SwitchSetting("smb_links", SMB, "enable_symlink", R.string.smb_links, R.string.smb_links_body),
    SwitchSetting("smb_wide_links", SMB, "enable_widelink", R.string.smb_wide_links, R.string.smb_wide_links_body),
    SwitchSetting("smb_sort", SMB, "enable_dirsort", R.string.smb_sort, R.string.smb_sort_body),
    SwitchSetting("smb_reset", SMB, "enable_reset_on_zero_vc", R.string.smb_reset, R.string.smb_reset_body),
    SwitchSetting("smb_ntlmv1", SMB, "enable_ntlmv1_auth", R.string.smb_ntlmv1, R.string.smb_ntlmv1_body, confirmOn = R.string.smb_ntlmv1_confirm),
)

/** The service switch: the Settings page's row, or the same switch under the name some DSM versions answer with. */
private val SmbServices: List<SwitchSetting>
    get() = SettingSections.flatMap { it.settings }.filterIsInstance<SwitchSetting>().filter { it.api == SMB } +
        SwitchSetting("smb_enable", SMB, "enable", R.string.settings_smb, R.string.settings_smb_body)

/** Text settings shown as they are: the workgroup, and the WINS server under either of its names. */
private val SmbTexts = listOf("workgroup" to R.string.smb_workgroup, "wins" to R.string.smb_wins, "wins_server" to R.string.smb_wins)

@Composable
fun SmbRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = viewModel(
        key = "smb",
        factory = SettingsViewModel.factory(NasRepository.get(LocalContext.current), only = listOf(SMB)),
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    SmbScreen(state, contentPadding, onBack, viewModel::change, viewModel::load, viewModel::noticeShown, modifier)
}

@Composable
internal fun SmbScreen(
    state: SettingsUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onChange: (Setting, Any) -> Unit,
    onReload: () -> Unit,
    onNoticeShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirming by remember { mutableStateOf<SwitchSetting?>(null) }
    val values = state.values
    val service = SmbServices.firstOrNull { it.offered(values) }
    val switch: @Composable (SwitchSetting) -> Unit = { setting ->
        SwitchRow(setting, setting.value(values).isOn(), setting.id in state.saving) { on ->
            if (on && setting.confirmOn != null) confirming = setting else onChange(setting, on)
        }
    }
    Box(modifier.fillMaxSize()) {
        SolarisPage(stringResource(R.string.smb_title), onBack, contentPadding = contentPadding) {
            Spacer(Modifier.height(16.dp))
            when {
                state.loading && values.isEmpty() -> LoadingRows(stringResource(R.string.settings_loading))
                state.failure != null && values.isEmpty() ->
                    MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = onReload)
                service == null -> MessageCard(stringResource(R.string.smb_none))
                else -> {
                    GlassCard {
                        Column {
                            switch(service)
                            SmbTexts.forEach { (key, title) ->
                                (values[SMB]?.get(key) as? String)?.takeIf { it.isNotBlank() }?.let { text ->
                                    RowDivider()
                                    Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)) {
                                        Text(
                                            stringResource(title),
                                            style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = SolarisColors.Ink,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        Text(text, style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
                                    }
                                }
                            }
                        }
                    }
                    val options = SmbOptions.filter { it.offered(values) }
                    if (options.isNotEmpty()) {
                        SectionLabel(stringResource(R.string.smb_options))
                        GlassCard {
                            Column {
                                options.forEachIndexed { index, setting ->
                                    if (index > 0) RowDivider()
                                    switch(setting)
                                }
                            }
                        }
                    }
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
    confirming?.let { setting ->
        ConfirmDialog(
            title = stringResource(setting.title),
            body = setting.confirmOn?.let { stringResource(it) },
            confirm = stringResource(R.string.settings_turn_on),
            dismiss = stringResource(DesignR.string.action_cancel),
            danger = true,
            onConfirm = {
                confirming = null
                onChange(setting, true)
            },
            onDismiss = { confirming = null },
        )
    }
}
