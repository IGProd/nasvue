package com.igprod.solaris.feature.storage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DialogCard
import com.igprod.solaris.core.designsystem.component.DialogNote
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.dsm.SNAPSHOT_DESCRIPTION_BYTES
import com.igprod.solaris.core.model.NasShare
import com.igprod.solaris.core.model.ShareSnapshot
import java.text.DateFormat
import java.util.Date
import com.igprod.solaris.core.designsystem.R as DesignR

/** A dialog the snapshots page opens. */
internal sealed interface SnapshotAsk {
    data object Take : SnapshotAsk
    data class Edit(val snapshot: ShareSnapshot) : SnapshotAsk
    data class Delete(val snapshot: ShareSnapshot) : SnapshotAsk
}

/**
 * Shared Folder > Snapshots of [share], on Btrfs: whether they show in the folder (its "#snapshot" folder, where Files
 * copies a file back from), then each snapshot, newest first, opening its actions. The page's + button takes one.
 * Free, as the folders are (docs/PRO.md). DSM's schedule and retention rules stay in DSM's page.
 */
@Composable
internal fun Snapshots(
    share: NasShare,
    state: StorageUiState,
    onVisible: (Boolean) -> Unit,
    onOpen: (ShareSnapshot) -> Unit,
    onRetry: () -> Unit,
) {
    val shown = state.snapshots?.takeIf { it.share == share.name }
    val failure = state.snapshotsFailure
    when {
        shown == null && failure != null -> MessageCard(failureText(failure), action = stringResource(DesignR.string.action_retry), onAction = onRetry)
        shown == null -> LoadingRows(stringResource(R.string.snapshots_loading))
        else -> {
            // DSM's page leaves the setting of an encrypted folder as it is.
            val visible = shown.visible
            if (visible != null && !share.encrypted) {
                GlassCard {
                    ToggleRow(
                        stringResource(R.string.snapshots_visible),
                        visible,
                        onVisible,
                        body = stringResource(R.string.snapshots_visible_body),
                        busy = snapshotsKey(share.name) in state.working,
                    )
                }
            }
            val taking = newSnapshotKey(share.name) in state.working
            if (taking) MessageCard(stringResource(R.string.snapshots_taking))
            if (shown.snapshots.isEmpty() && !taking) MessageCard(stringResource(R.string.snapshots_none))
            val dot = stringResource(R.string.storage_separator)
            shown.snapshots.forEach { snapshot ->
                ItemCard(
                    art = DesignR.drawable.sol_ic_layers_orange,
                    title = snapshotTimeText(snapshot),
                    lines = listOf(snapshot.description, snapshotTraits(snapshot).joinToString(dot)).filter(String::isNotEmpty),
                    status = null,
                    busy = snapshotKey(share.name, snapshot) in state.working,
                    onClick = { onOpen(snapshot) },
                    maxLines = 2,
                )
            }
        }
    }
}

@Composable
private fun snapshotTraits(snapshot: ShareSnapshot): List<String> = listOfNotNull(
    stringResource(if (snapshot.scheduled) R.string.snapshots_scheduled else R.string.snapshots_by_hand),
    if (snapshot.locked) stringResource(R.string.snapshots_locked) else null,
)

/** When [snapshot] was taken, in the phone's time zone and words; DSM's name when it does not say. */
internal fun snapshotTimeText(snapshot: ShareSnapshot): String =
    snapshot.takenAt?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) } ?: snapshot.name

/** The actions of one snapshot: its description and lock, or deleting it. */
@Composable
internal fun SnapshotSheet(share: NasShare, snapshot: ShareSnapshot, onEdit: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    ActionSheet(
        title = snapshotTimeText(snapshot),
        subtitle = snapshot.description.ifEmpty { share.name },
        actions = listOf(
            SheetAction(stringResource(R.string.shares_edit), onClick = onEdit),
            SheetAction(stringResource(R.string.shares_delete), danger = true, onClick = onDelete),
        ),
        onDismiss = onDismiss,
        leading = { ArtIcon(DesignR.drawable.sol_ic_layers_orange, 46.dp) },
    )
}

/** Taking a snapshot of [share] ([snapshot] null), or the description and the lock of [snapshot]. */
@Composable
internal fun SnapshotDialog(share: NasShare, snapshot: ShareSnapshot?, onSave: (description: String, lock: Boolean) -> Unit, onDismiss: () -> Unit) {
    var description by rememberSaveable { mutableStateOf(snapshot?.description.orEmpty()) }
    var lock by rememberSaveable { mutableStateOf(snapshot?.locked ?: false) }
    val tooLong = description.trim().toByteArray(Charsets.UTF_8).size > SNAPSHOT_DESCRIPTION_BYTES
    ConfirmDialog(
        title = if (snapshot == null) stringResource(R.string.snapshots_take_title, share.name) else stringResource(R.string.snapshots_edit_title, share.name),
        body = if (snapshot == null) stringResource(R.string.snapshots_take_body) else snapshotTimeText(snapshot),
        confirm = stringResource(if (snapshot == null) R.string.snapshots_take_short else R.string.shares_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = { if (!tooLong) onSave(description.trim(), lock) },
        onDismiss = onDismiss,
    ) {
        SolarisField(description, { description = it }, label = stringResource(R.string.snapshots_description))
        if (tooLong) DialogNote(stringResource(R.string.snapshots_description_long), error = true)
        DialogCard { ToggleRow(stringResource(R.string.snapshots_lock), lock, { lock = it }, body = stringResource(R.string.snapshots_lock_body)) }
    }
}

/** Deleting [snapshot], once the owner confirms it. */
@Composable
internal fun DeleteSnapshotDialog(snapshot: ShareSnapshot, onDelete: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        title = stringResource(R.string.snapshots_delete_title, snapshotTimeText(snapshot)),
        body = stringResource(R.string.snapshots_delete_body),
        confirm = stringResource(R.string.shares_delete),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = onDelete,
        onDismiss = onDismiss,
        danger = true,
    )
}
