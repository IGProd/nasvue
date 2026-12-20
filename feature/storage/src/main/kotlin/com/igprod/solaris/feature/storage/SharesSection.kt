package com.igprod.solaris.feature.storage

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DialogCard
import com.igprod.solaris.core.designsystem.component.DialogNote
import com.igprod.solaris.core.designsystem.component.DialogSection
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.RowChevron
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.ValueRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.model.NasShare
import com.igprod.solaris.core.model.ShareEdit
import com.igprod.solaris.core.model.ShareNote
import com.igprod.solaris.core.model.StorageVolume
import java.util.Locale
import com.igprod.solaris.core.designsystem.R as DesignR

/** A dialog the shared folders open. */
internal sealed interface ShareAsk {
    data object New : ShareAsk
    data class Edit(val share: NasShare) : ShareAsk
    data class EmptyBin(val share: NasShare) : ShareAsk
    data class Unlock(val share: NasShare) : ShareAsk
}

/** True when the sheet offers to empty the recycle bin of [share]: it has one, and it is not "homes" (one bin per user). */
internal fun canEmptyBin(share: NasShare): Boolean = share.recycleBin && !share.name.equals("homes", ignoreCase = true)

private const val NAME_MAX = 32
private const val DESCRIPTION_MAX = 64
private const val MB_PER_GB = 1024
private const val BYTES_PER_MB = 1024L * 1024L
private const val SHORT_SERVICE = 4

/**
 * Control Panel > Shared Folder: every shared folder, each opening its actions; the page's + button
 * makes a new one. Free, like users (docs/PRO.md).
 */
@Composable
internal fun Shares(state: StorageUiState, onOpen: (NasShare) -> Unit) {
    if (NEW_SHARE_KEY in state.working) MessageCard(stringResource(R.string.shares_creating))
    val list = state.shares
    val failure = state.sharesFailure
    val volumes = state.storage?.volumes.orEmpty()
    when {
        list == null && failure != null -> MessageCard(failureText(failure))
        list == null -> LoadingRows(stringResource(R.string.shares_loading))
        list.isEmpty() -> MessageCard(stringResource(R.string.shares_none))
        else -> {
            val dot = stringResource(R.string.storage_separator)
            list.forEach { share ->
                ItemCard(
                    art = DesignR.drawable.sol_ic_files,
                    title = share.name,
                    lines = listOf(
                        listOf(volumeLabel(share.volume, volumes), share.description).filter(String::isNotEmpty).joinToString(dot),
                        traits(share).joinToString(dot),
                    ),
                    status = when {
                        share.locked -> stringResource(R.string.shares_locked) to false
                        share.readOnly -> stringResource(R.string.shares_read_only) to false
                        else -> null
                    },
                    busy = share.key in state.working || share.busy,
                    onClick = { onOpen(share) },
                    maxLines = 2,
                )
            }
        }
    }
}

/** What a shared folder has on: recycle bin, hidden, encrypted, quota and its use, Btrfs features. */
@Composable
private fun traits(share: NasShare): List<String> = buildList {
    add(
        stringResource(
            when {
                !share.recycleBin -> R.string.shares_trait_no_bin
                share.recycleBinAdminOnly -> R.string.shares_trait_bin_admins
                else -> R.string.shares_trait_bin
            },
        ),
    )
    if (share.hidden) add(stringResource(R.string.shares_trait_hidden))
    if (share.encrypted) add(stringResource(R.string.shares_trait_encrypted))
    val quota = share.quotaMb ?: 0
    val used = share.usedMb
    when {
        quota > 0 && used != null -> add(stringResource(R.string.shares_trait_quota, sizeText(used * BYTES_PER_MB), sizeText(quota * BYTES_PER_MB)))
        quota > 0 -> add(stringResource(R.string.shares_trait_quota_only, sizeText(quota * BYTES_PER_MB)))
        used != null -> add(stringResource(R.string.shares_trait_used, sizeText(used * BYTES_PER_MB)))
    }
    if (share.checksum == true) add(stringResource(R.string.shares_trait_checksum))
    if (share.compression == true) add(stringResource(R.string.shares_trait_compressed))
    if (share.external) add(stringResource(R.string.shares_trait_external))
}

/** "Volume 1" for "/volume1" when the NAS told its volumes; the path otherwise. */
@Composable
private fun volumeLabel(path: String, volumes: List<StorageVolume>): String =
    volumes.firstOrNull { it.path == path }?.let { volumeName(it) } ?: path

/**
 * The actions of one shared folder. Deleting and locking ask DSM first, then the owner; a locked folder offers to
 * unlock it (DSM's Encryption > Mount) and little else.
 */
@Composable
internal fun ShareSheet(
    share: NasShare,
    onEdit: () -> Unit,
    onEmptyBin: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onUnlock: () -> Unit = {},
    onLock: () -> Unit = {},
    onSnapshots: () -> Unit = {},
) {
    ActionSheet(
        title = share.name,
        subtitle = "${share.volume}/${share.name}",
        actions = listOfNotNull(
            if (share.locked) SheetAction(stringResource(R.string.shares_unlock), onClick = onUnlock) else null,
            if (share.locked) null else SheetAction(stringResource(R.string.shares_edit), onClick = onEdit),
            if (share.snapshots && !share.locked) SheetAction(stringResource(R.string.shares_snapshots), onClick = onSnapshots) else null,
            if (canEmptyBin(share)) SheetAction(stringResource(R.string.shares_empty_bin), onClick = onEmptyBin) else null,
            if (share.encrypted && !share.locked) SheetAction(stringResource(R.string.shares_lock), onClick = onLock) else null,
            SheetAction(stringResource(R.string.shares_delete), danger = true, onClick = onDelete),
        ),
        onDismiss = onDismiss,
        leading = { ArtIcon(DesignR.drawable.sol_ic_files, 46.dp, height = 41.dp) },
    )
}

/**
 * A new shared folder ([share] null) or the settings of [share]: name and description, then cards as in Settings: the
 * volume (chosen for a new one only: moving a folder stays in DSM's hands), the recycle bin, and "Advanced settings":
 * how it shows on the network and, on Btrfs, its data checksum (set once, when it is made), compression and quota. A
 * new folder opens with the advanced card closed, so the dialog stays short (it was too big, with
 * small cards in it); editing opens it. Create and Cancel stay in view while the form scrolls.
 */
@Composable
internal fun ShareDialog(share: NasShare?, volumes: List<StorageVolume>, onSave: (ShareEdit) -> Unit, onDismiss: () -> Unit) {
    val choices = volumes.filter { it.path.isNotEmpty() }
    var name by rememberSaveable { mutableStateOf(share?.name.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(share?.description.orEmpty()) }
    var volumeIndex by rememberSaveable { mutableIntStateOf(0) }
    var choosingVolume by remember { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(share != null) }
    var hidden by rememberSaveable { mutableStateOf(share?.hidden ?: false) }
    var hideUnreadable by rememberSaveable { mutableStateOf(share?.hideUnreadable ?: false) }
    var recycleBin by rememberSaveable { mutableStateOf(share?.recycleBin ?: true) }
    var adminOnly by rememberSaveable { mutableStateOf(share?.recycleBinAdminOnly ?: true) }
    var checksum by rememberSaveable { mutableStateOf(false) }
    var compression by rememberSaveable { mutableStateOf(share?.compression ?: false) }
    var limited by rememberSaveable { mutableStateOf((share?.quotaMb ?: 0) > 0) }
    var quota by rememberSaveable { mutableStateOf(share?.quotaMb?.takeIf { it > 0 }?.let(::gigabytes).orEmpty()) }
    var tried by rememberSaveable { mutableStateOf(false) }

    val volumeIndexInRange = volumeIndex.coerceIn(0, (choices.size - 1).coerceAtLeast(0))
    val volumePath = share?.volume ?: choices.getOrNull(volumeIndexInRange)?.path.orEmpty()
    val volume = choices.firstOrNull { it.path == volumePath }
    val btrfs = if (share != null) share.checksum != null else volume?.fileSystem.equals("btrfs", ignoreCase = true)
    val quotaOffered = if (share != null) share.quotaMb != null else btrfs
    // DSM compresses only folders with data checksum, and never an encrypted one.
    val compressionOffered = share != null && share.checksum == true && !share.encrypted && share.compression != null
    val quotaMb = quota.toMegabytes()
    val nameValid = looksLikeShareName(name)
    val valid = nameValid && volumePath.isNotEmpty() && (!limited || quotaMb != null)

    ConfirmDialog(
        title = if (share == null) stringResource(R.string.shares_new) else stringResource(R.string.shares_edit_title, share.name),
        body = if (share == null) stringResource(R.string.shares_new_body) else null,
        confirm = stringResource(if (share == null) R.string.shares_create else R.string.shares_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = {
            tried = true
            if (valid) {
                onSave(
                    ShareEdit(
                        name = name,
                        description = description.trim(),
                        volume = volumePath,
                        hidden = hidden,
                        hideUnreadable = hideUnreadable,
                        recycleBin = recycleBin,
                        recycleBinAdminOnly = recycleBin && adminOnly,
                        checksum = if (share == null) checksum.takeIf { btrfs } else share.checksum,
                        compression = when {
                            share == null -> false.takeIf { btrfs }
                            compressionOffered -> compression
                            else -> share.compression
                        },
                        quotaMb = if (quotaOffered) (if (limited) quotaMb ?: 0 else 0) else null,
                    ),
                )
            }
        },
        onDismiss = onDismiss,
    ) {
        SolarisField(name, { name = it.take(NAME_MAX) }, label = stringResource(R.string.shares_name))
        if ((tried || name.isNotEmpty()) && !nameValid) DialogNote(stringResource(R.string.shares_name_invalid), error = true)
        SolarisField(description, { description = it.take(DESCRIPTION_MAX) }, label = stringResource(R.string.shares_description))

        DialogSection(stringResource(R.string.shares_section_location)) {
            if (share == null && volume == null) {
                DialogNote(stringResource(R.string.shares_no_volume), error = true)
            } else {
                DialogCard {
                    Box {
                        val free = volume?.let { stringResource(R.string.shares_volume_free, sizeText((it.total - it.used).coerceAtLeast(0))) }
                        val volumeLabel = volume?.let { volumeName(it) } ?: share?.volume.orEmpty()
                        // Editing shows where the folder is; a new one shows the volume's free space, and a choice when there are several.
                        val line = if (share != null) "${share.volume}/${share.name}" else free
                        if (share == null && choices.size > 1) {
                            ValueRow(stringResource(R.string.shares_volume), volumeLabel, body = line, onClick = { choosingVolume = true })
                        } else {
                            InfoRow(stringResource(R.string.shares_volume), body = line, value = volumeLabel)
                        }
                        if (choosingVolume) {
                            DropMenu(
                                choices = choices.mapIndexed { index, choice ->
                                    val left = sizeText((choice.total - choice.used).coerceAtLeast(0))
                                    MenuChoice(
                                        "${volumeName(choice)} · ${stringResource(R.string.shares_volume_free, left)}",
                                        selected = index == volumeIndexInRange,
                                    ) { volumeIndex = index }
                                },
                                onDismiss = { choosingVolume = false },
                            )
                        }
                    }
                }
            }
        }

        DialogSection(stringResource(R.string.shares_section_options)) {
            DialogCard {
                Column {
                    ToggleRow(stringResource(R.string.shares_bin), recycleBin, { recycleBin = it }, body = stringResource(R.string.shares_bin_body))
                    if (recycleBin) {
                        RowDivider()
                        ToggleRow(stringResource(R.string.shares_bin_admins), adminOnly, { adminOnly = it })
                    }
                }
            }
        }

        DialogCard {
            Column {
                AdvancedRow(
                    open = advanced,
                    body = stringResource(if (btrfs || quotaOffered) R.string.shares_advanced_body_btrfs else R.string.shares_advanced_body),
                ) { advanced = !advanced }
                if (advanced) {
                    RowDivider()
                    ToggleRow(stringResource(R.string.shares_hidden), hidden, { hidden = it }, body = stringResource(R.string.shares_hidden_body))
                    RowDivider()
                    ToggleRow(stringResource(R.string.shares_hide_unreadable), hideUnreadable, { hideUnreadable = it }, body = stringResource(R.string.shares_hide_unreadable_body))
                    if (btrfs) {
                        RowDivider()
                        if (share == null) {
                            ToggleRow(stringResource(R.string.shares_checksum), checksum, { checksum = it }, body = stringResource(R.string.shares_checksum_body))
                        } else {
                            InfoRow(
                                stringResource(R.string.shares_checksum),
                                body = stringResource(if (share.checksum == true) R.string.shares_checksum_on else R.string.shares_checksum_off),
                            )
                        }
                        if (compressionOffered) {
                            RowDivider()
                            ToggleRow(stringResource(R.string.shares_compression), compression, { compression = it }, body = stringResource(R.string.shares_compression_body))
                        }
                    }
                    if (quotaOffered) {
                        RowDivider()
                        ToggleRow(stringResource(R.string.shares_quota), limited, { limited = it }, body = stringResource(R.string.shares_quota_body))
                        if (limited) {
                            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
                                SolarisField(
                                    quota,
                                    { quota = it.filter { char -> char.isDigit() || char == '.' || char == ',' }.take(QUOTA_DIGITS) },
                                    label = stringResource(R.string.shares_quota_size),
                                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                )
                                if (tried && quotaMb == null) DialogNote(stringResource(R.string.shares_quota_invalid), Modifier.padding(top = 6.dp), error = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A row that only tells: [title] and [body], with [value] at its end. */
@Composable
private fun InfoRow(title: String, body: String?, value: String? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLines(title, body, Modifier.weight(1f))
        if (value != null) {
            Spacer(Modifier.width(10.dp))
            Text(value, style = SolarisType.CardLine.copy(fontWeight = FontWeight.SemiBold), color = SolarisColors.InkSecondary, maxLines = 1)
        }
    }
}

/** The row that opens and closes the advanced settings: a chevron turned down when closed, up when open. */
@Composable
private fun AdvancedRow(open: Boolean, body: String, onClick: () -> Unit) {
    val turn by animateFloatAsState(if (open) -90f else 90f, label = "advanced")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowLines(stringResource(R.string.shares_advanced), body, Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        RowChevron(Modifier.rotate(turn))
    }
}

@Composable
private fun RowLines(title: String, body: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = SolarisColors.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (body != null) {
            Spacer(Modifier.height(2.dp))
            Text(body, style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
        }
    }
}

private const val QUOTA_DIGITS = 9

/**
 * Deleting [share]: what DSM says goes with it ([warnings]), then the owner turns on "I understand"
 * and types the account's password, which DSM checks before anything goes.
 */
@Composable
internal fun DeleteShareDialog(share: NasShare, warnings: List<ShareNote>, onDelete: (password: String) -> Unit, onDismiss: () -> Unit) {
    var understood by rememberSaveable { mutableStateOf(false) }
    // Never in saved state: the password lives only while the dialog shows.
    var password by remember { mutableStateOf("") }
    var tried by rememberSaveable { mutableStateOf(false) }
    ConfirmDialog(
        title = stringResource(R.string.shares_delete_title, share.name),
        body = stringResource(R.string.shares_delete_body),
        confirm = stringResource(R.string.shares_delete),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = {
            tried = true
            if (understood && password.isNotEmpty()) onDelete(password)
        },
        onDismiss = onDismiss,
        danger = true,
    ) {
        if (warnings.isNotEmpty()) Notes(warnings, error = false)
        DialogCard { ToggleRow(stringResource(R.string.shares_delete_understand), understood, { understood = it }) }
        SolarisField(password, { password = it }, label = stringResource(R.string.shares_delete_password), password = true)
        DialogNote(stringResource(R.string.shares_delete_password_body))
        if (tried && (!understood || password.isEmpty())) DialogNote(stringResource(R.string.shares_delete_missing), error = true)
    }
}

/**
 * Unlocking encrypted [share] (DSM's Encryption > Mount): the password it was encrypted with. DSM's key file and
 * Key Manager ways stay in DSM's page.
 */
@Composable
internal fun UnlockShareDialog(share: NasShare, onUnlock: (password: String) -> Unit, onDismiss: () -> Unit) {
    // Never in saved state: the password lives only while the dialog shows.
    var password by remember { mutableStateOf("") }
    ConfirmDialog(
        title = stringResource(R.string.shares_unlock_title, share.name),
        body = stringResource(R.string.shares_unlock_body),
        confirm = stringResource(R.string.shares_unlock),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = { if (password.isNotEmpty()) onUnlock(password) },
        onDismiss = onDismiss,
    ) {
        SolarisField(password, { password = it }, label = stringResource(R.string.shares_unlock_password), password = true)
    }
}

/** DSM's answer to a check: what it refuses (one button) or what a change also does (save or not). */
@Composable
internal fun ShareReviewDialog(
    review: ShareReview,
    onSave: () -> Unit,
    onDelete: (password: String) -> Unit,
    onDone: () -> Unit,
    onLock: () -> Unit = {},
) {
    val name = review.share.name
    when {
        review.check.blocking.isNotEmpty() -> ConfirmDialog(
            title = stringResource(R.string.shares_blocked_title, name),
            body = stringResource(R.string.shares_blocked_body),
            confirm = stringResource(R.string.shares_close),
            dismiss = null,
            onConfirm = onDone,
            onDismiss = onDone,
        ) {
            Notes(review.check.blocking, error = true)
        }
        review.edit != null -> ConfirmDialog(
            title = stringResource(R.string.shares_warnings_title, review.edit.name),
            body = stringResource(R.string.shares_warnings_body),
            confirm = stringResource(R.string.shares_save),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                onSave()
                onDone()
            },
            onDismiss = onDone,
        ) {
            Notes(review.check.warnings, error = false)
        }
        // DSM's page always asks before it locks a folder, with the services it pauses when there are some.
        review.lock -> ConfirmDialog(
            title = stringResource(R.string.shares_lock_title, name),
            body = stringResource(R.string.shares_lock_body),
            confirm = stringResource(R.string.shares_lock),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                onLock()
                onDone()
            },
            onDismiss = onDone,
        ) {
            if (review.check.warnings.isNotEmpty()) Notes(review.check.warnings, error = false)
        }
        else -> DeleteShareDialog(review.share, review.check.warnings, onDelete = { password ->
            onDelete(password)
            onDone()
        }, onDismiss = onDone)
    }
}

/** DSM's reasons, one line each: red when they stop the change ([error]). */
@Composable
private fun Notes(notes: List<ShareNote>, error: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        notes.forEach { note -> DialogNote("• " + noteText(note), error = error) }
    }
}

@Composable
private fun noteText(note: ShareNote): String {
    val names = note.names.joinToString(", ") { if (note.kind.contains("service") && it.length <= SHORT_SERVICE) it.uppercase(Locale.ROOT) else it }
    return when (note.kind) {
        "warning_package", "warning_disable_package", "warning_uninstall_package" -> stringResource(R.string.shares_note_package, names)
        "warning_homes" -> stringResource(R.string.shares_note_homes)
        "warning_disable_service" -> stringResource(R.string.shares_note_service, names)
        "warning_pause_service" -> stringResource(R.string.shares_note_pause, names)
        "warning_sd_destination", "warning_usb_destination" -> stringResource(R.string.shares_note_copy, names)
        "warning_ftp_anonymousroot", "warning_ftp_userchroot" -> stringResource(R.string.shares_note_ftp, names)
        "warning_external" -> stringResource(R.string.shares_note_reserved, names)
        "warning_mount_point" -> stringResource(R.string.shares_note_mount, names)
        "hard" -> stringResource(R.string.shares_note_hard, names)
        "soft" -> stringResource(R.string.shares_note_soft, names)
        else -> stringResource(R.string.shares_note_other, note.kind.removePrefix("warning_").replace('_', ' '), names)
    }
}

/** A shared folder name DSM takes: up to 32 characters, none of its reserved ones, no dot or space in front. */
internal fun looksLikeShareName(name: String): Boolean =
    name.length in 1..NAME_MAX && !name.startsWith('.') && name.first() != ' ' && name.last() != ' ' && !ReservedChars.containsMatchIn(name)

private val ReservedChars = Regex("""[\\/:*?"<>|=+;,\[\]`]""")

/** "50" for 51200 MB, "1.5" for 1536 MB. */
private fun gigabytes(mb: Long): String =
    if (mb % MB_PER_GB == 0L) (mb / MB_PER_GB).toString() else String.format(Locale.ROOT, "%.2f", mb.toDouble() / MB_PER_GB).trimEnd('0').trimEnd('.')

/** GB as typed ("1.5", "1,5") in MB; null unless above zero. */
internal fun String.toMegabytes(): Long? =
    replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }?.let { (it * MB_PER_GB).toLong() }?.takeIf { it > 0 }
