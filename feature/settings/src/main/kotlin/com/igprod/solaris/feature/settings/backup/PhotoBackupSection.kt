package com.igprod.solaris.feature.settings.backup

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.ValueRow
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.pro.rememberProGate
import com.igprod.solaris.feature.settings.R
import com.igprod.solaris.core.designsystem.R as DesignR

/** Settings > Photo backup (Nasvue Pro): the camera folder of the phone to a folder of the NAS in use. */
@Composable
internal fun PhotoBackupSection() {
    val context = LocalContext.current
    val state by PhotoBackup.state(context).collectAsStateWithLifecycle()
    val saved by remember { NasRepository.get(context).saved }.collectAsStateWithLifecycle()
    val proGate = rememberProGate()
    var askScope by remember { mutableStateOf(false) }
    var editFolder by remember { mutableStateOf(false) }
    // After Android's answer: on with photos readable, else the row says what is missing.
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (PhotoBackup.canRead(context, state.videos)) askScope = !state.on
    }
    val nas = saved ?: return

    SectionLabel(stringResource(R.string.settings_section_backup))
    GlassCard {
        // GlassCard is a Box: the rows stack in a Column.
        Column {
            ToggleRow(
                stringResource(R.string.settings_backup),
                checked = state.on && proGate.unlocked,
                onCheckedChange = { wanted ->
                    if (!wanted) {
                        PhotoBackup.turnOff(context)
                    } else {
                        proGate {
                            if (PhotoBackup.canRead(context, state.videos)) askScope = true else permission.launch(PhotoBackup.permissions(state.videos).toTypedArray())
                        }
                    }
                },
                body = statusText(state, nas.id, nas.name),
                busy = state.running,
            )
            if (state.on && proGate.unlocked) {
                RowDivider()
                ValueRow(stringResource(R.string.settings_backup_folder), state.folder, onClick = { editFolder = true })
                RowDivider()
                ToggleRow(
                    stringResource(R.string.settings_backup_videos),
                    checked = state.videos,
                    onCheckedChange = { videos ->
                        PhotoBackup.update(context) { it.copy(videos = videos) }
                        if (videos && !PhotoBackup.canRead(context, true)) permission.launch(PhotoBackup.permissions(true).toTypedArray())
                    },
                )
                RowDivider()
                ToggleRow(
                    stringResource(R.string.settings_backup_wifi),
                    checked = state.wifiOnly,
                    onCheckedChange = { wifi -> PhotoBackup.update(context) { it.copy(wifiOnly = wifi) } },
                )
                RowDivider()
                ToggleRow(
                    stringResource(R.string.settings_backup_charging),
                    checked = state.chargingOnly,
                    onCheckedChange = { charging -> PhotoBackup.update(context) { it.copy(chargingOnly = charging) } },
                )
                RowDivider()
                ValueRow(
                    stringResource(R.string.settings_backup_now),
                    "",
                    onClick = { PhotoBackup.runNow(context) },
                    body = stringResource(if (state.wifiOnly) R.string.settings_backup_now_wifi else R.string.settings_backup_now_body),
                    busy = state.running,
                )
            }
        }
    }
    if (askScope) {
        ActionSheet(
            title = stringResource(R.string.settings_backup_scope_title),
            subtitle = stringResource(R.string.settings_backup_scope_body, nas.name, state.folder),
            actions = listOf(
                SheetAction(stringResource(R.string.settings_backup_scope_new)) { PhotoBackup.turnOn(context, nas.id, all = false) },
                SheetAction(stringResource(R.string.settings_backup_scope_all)) { PhotoBackup.turnOn(context, nas.id, all = true) },
            ),
            onDismiss = { askScope = false },
        )
    }
    if (editFolder) {
        var folder by remember { mutableStateOf(state.folder) }
        ConfirmDialog(
            title = stringResource(R.string.settings_backup_folder),
            body = stringResource(R.string.settings_backup_folder_body),
            confirm = stringResource(R.string.settings_backup_folder_save),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                editFolder = false
                PhotoBackup.update(context) { it.copy(folder = normalFolder(folder)) }
            },
            onDismiss = { editFolder = false },
        ) {
            SolarisField(folder, { folder = it }, label = stringResource(R.string.settings_backup_folder), placeholder = PhotoBackup.DEFAULT_FOLDER)
        }
    }
}

/** What the backup did last, or why it waits. */
@Composable
private fun statusText(state: PhotoBackupState, nasId: String, nasName: String): String = when {
    !state.on -> stringResource(R.string.settings_backup_body)
    state.nasId != nasId || state.problem == BackupProblem.OtherNas -> stringResource(R.string.settings_backup_other_nas)
    state.problem == BackupProblem.Permission -> stringResource(R.string.settings_backup_permission)
    state.running -> stringResource(R.string.settings_backup_running, nasName)
    state.problem == BackupProblem.Failed -> stringResource(R.string.settings_backup_failed)
    state.lastRunAt == 0L -> stringResource(R.string.settings_backup_waiting, nasName)
    else -> pluralStringResource(
        R.plurals.settings_backup_done,
        state.lastSent,
        state.lastSent,
        DateUtils.getRelativeTimeSpanString(state.lastRunAt).toString(),
        nasName,
    )
}

/** A NAS folder as File Station wants it: from the root, no slash at the end. */
internal fun normalFolder(text: String): String =
    text.trim().trimEnd('/').let { if (it.isEmpty()) PhotoBackup.DEFAULT_FOLDER else if (it.startsWith("/")) it else "/$it" }
