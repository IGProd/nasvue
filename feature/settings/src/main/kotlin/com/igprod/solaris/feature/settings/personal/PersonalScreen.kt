package com.igprod.solaris.feature.settings.personal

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DialogNote
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.LinkRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.ValueRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.PersonalAccount
import com.igprod.solaris.core.model.PersonalQuota
import com.igprod.solaris.feature.settings.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.igprod.solaris.core.designsystem.R as DesignR

/**
 * DSM's user menu > Personal, in the app: the signed-in account with its
 * description and e-mail, its password, 2-step verification, its quotas, and signing out. What the app
 * does not do itself (2-step setup, display, e-mail delivery) opens DSM's own Personal page.
 */
@Composable
fun PersonalRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PersonalViewModel = viewModel(factory = PersonalViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val nas by NasRepository.get(LocalContext.current).saved.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    PersonalScreen(
        state = state,
        nasName = nas?.name,
        contentPadding = contentPadding,
        onBack = onBack,
        onSave = viewModel::save,
        onChangePassword = viewModel::changePassword,
        onSignOut = viewModel::signOut,
        onReload = viewModel::load,
        onNoticeShown = viewModel::noticeShown,
        modifier = modifier,
    )
}

private enum class Detail { Description, Email }

@Composable
internal fun PersonalScreen(
    state: PersonalUiState,
    nasName: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onSave: (description: String, email: String) -> Unit,
    onChangePassword: (current: String, new: String) -> Unit,
    onSignOut: () -> Unit,
    onReload: () -> Unit,
    onNoticeShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf<Detail?>(null) }
    var changingPassword by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    // The password dialog closes once DSM took the new password.
    LaunchedEffect(state.passwordChanges) { changingPassword = false }
    Box(modifier.fillMaxSize()) {
        SolarisPage(stringResource(R.string.personal_title), onBack, contentPadding = contentPadding) {
            Spacer(Modifier.height(16.dp))
            val account = state.account
            val failure = state.failure
            when {
                account != null -> {
                    AccountCards(
                        account = account,
                        saving = state.saving,
                        changingPassword = state.changingPassword,
                        onEdit = { editing = it },
                        onChangePassword = { changingPassword = true },
                        onSignOut = { signingOut = true },
                    )
                    state.quota?.takeIf { it.isNotEmpty() }?.let { QuotaCard(it) }
                }
                failure != null -> MessageCard(failureText(failure), action = stringResource(DesignR.string.action_retry), onAction = onReload)
                else -> LoadingRows(stringResource(R.string.personal_loading))
            }
            Spacer(Modifier.height(28.dp))
        }
        NoticeBar(
            state.notice?.let { notice -> notice.failure?.let { stringResource(notice.text) + " " + failureText(it) } ?: stringResource(notice.text) },
            onNoticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }
    val account = state.account
    val detail = editing
    if (detail != null && account != null) {
        DetailDialog(detail, account, onSave = { text ->
            editing = null
            if (detail == Detail.Description) onSave(text, account.email) else onSave(account.description, text)
        }, onDismiss = { editing = null })
    }
    if (changingPassword) {
        PasswordDialog(busy = state.changingPassword, onChange = onChangePassword, onDismiss = { changingPassword = false })
    }
    if (signingOut) {
        ConfirmDialog(
            title = stringResource(R.string.settings_sign_out_title, nasName.orEmpty()),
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

/** The account, password and sign-in cards, in the order of DSM's Personal > Account. */
@Composable
private fun AccountCards(
    account: PersonalAccount,
    saving: Boolean,
    changingPassword: Boolean,
    onEdit: (Detail) -> Unit,
    onChangePassword: () -> Unit,
    onSignOut: () -> Unit,
) {
    val notSet = stringResource(R.string.personal_not_set)
    SectionLabel(stringResource(R.string.personal_section_account))
    GlassCard {
        Column {
            InfoRow(stringResource(R.string.personal_name), account.name)
            RowDivider()
            if (account.editable) {
                ValueRow(stringResource(R.string.personal_description), account.description.ifEmpty { notSet }, onClick = { onEdit(Detail.Description) }, busy = saving)
                RowDivider()
                ValueRow(stringResource(R.string.personal_email), account.email.ifEmpty { notSet }, onClick = { onEdit(Detail.Email) }, busy = saving)
            } else {
                InfoRow(stringResource(R.string.personal_description), account.description.ifEmpty { notSet })
                RowDivider()
                InfoRow(stringResource(R.string.personal_email), account.email.ifEmpty { notSet }, body = stringResource(R.string.personal_details_locked))
            }
        }
    }
    SectionLabel(stringResource(R.string.personal_section_password))
    GlassCard {
        Column {
            if (account.canChangePassword) {
                LinkRow(stringResource(R.string.personal_change_password), enabled = !changingPassword, onClick = onChangePassword)
            } else {
                InfoRow(stringResource(R.string.personal_change_password), "", body = stringResource(R.string.personal_password_locked))
            }
            account.passwordChanged?.let { day ->
                RowDivider()
                InfoRow(stringResource(R.string.personal_password_last_changed), LocalDate.ofEpochDay(day).format(DayFormat))
            }
        }
    }
    SectionLabel(stringResource(R.string.personal_section_sign_in))
    GlassCard {
        Column {
            InfoRow(
                stringResource(R.string.personal_two_step),
                stringResource(if (account.twoStep) R.string.personal_on else R.string.personal_off),
                body = if (account.twoStepRequired) stringResource(R.string.personal_two_step_required) else null,
            )
            RowDivider()
            LinkRow(stringResource(R.string.settings_sign_out), danger = true, onClick = onSignOut)
        }
    }
}

/** Personal > Quota: each volume, and each shared folder when DSM keeps quotas per folder, with what is used. */
@Composable
private fun QuotaCard(quota: List<PersonalQuota>) {
    SectionLabel(stringResource(R.string.personal_section_quota))
    GlassCard {
        Column {
            quota.forEachIndexed { index, place ->
                if (index > 0) RowDivider()
                val title = when {
                    place.share -> place.name
                    place.name.startsWith("X") -> stringResource(R.string.personal_quota_volume_unit, place.name.drop(1))
                    else -> stringResource(R.string.personal_quota_volume, place.name)
                }
                val used = place.used?.let { sizeText(megabytes(it)) }
                val limit = place.limit
                val value = when {
                    used == null && limit == null -> stringResource(R.string.personal_quota_unknown)
                    limit == null || limit <= 0.0 -> stringResource(R.string.personal_quota_no_limit, used ?: "0")
                    else -> stringResource(R.string.personal_quota_of, used ?: "0", sizeText(megabytes(limit)))
                }
                InfoRow(title, value)
            }
        }
    }
}

private fun megabytes(value: Double): Long = (value * 1024 * 1024).toLong()

private val DayFormat: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** A line of what DSM shows and the app does not change: [value] at the end, [body] under the title. */
@Composable
private fun InfoRow(title: String, value: String, body: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SolarisType.RowTitleSmall.copy(fontWeight = FontWeight.SemiBold), color = SolarisColors.Ink)
            if (body != null) {
                Spacer(Modifier.height(2.dp))
                Text(body, style = SolarisType.CardLine, color = SolarisColors.InkSecondary)
            }
        }
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(10.dp))
            Text(
                value,
                style = SolarisType.CardLine.copy(fontWeight = FontWeight.SemiBold),
                color = SolarisColors.InkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Edits the description or the e-mail. */
@Composable
private fun DetailDialog(detail: Detail, account: PersonalAccount, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember(detail) { mutableStateOf(if (detail == Detail.Description) account.description else account.email) }
    val label = stringResource(if (detail == Detail.Description) R.string.personal_description else R.string.personal_email)
    ConfirmDialog(
        title = label,
        body = null,
        confirm = stringResource(R.string.personal_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = { onSave(text.trim()) },
        onDismiss = onDismiss,
    ) {
        SolarisField(
            text,
            { text = it },
            label,
            keyboard = if (detail == Detail.Email) KeyboardOptions(keyboardType = KeyboardType.Email) else KeyboardOptions.Default,
            onDone = { onSave(text.trim()) },
        )
    }
}

/** The current password, then the new one twice; DSM checks the current one and its password rules. */
@Composable
private fun PasswordDialog(busy: Boolean, onChange: (current: String, new: String) -> Unit, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val ready = current.isNotEmpty() && new.isNotEmpty() && new == again
    ConfirmDialog(
        title = stringResource(R.string.personal_change_password),
        body = stringResource(R.string.personal_password_body),
        confirm = stringResource(R.string.personal_password_change),
        dismiss = stringResource(DesignR.string.action_cancel),
        busy = busy,
        onConfirm = { if (ready) onChange(current, new) },
        onDismiss = onDismiss,
    ) {
        SolarisField(current, { current = it }, stringResource(R.string.personal_password_current), password = true)
        SolarisField(new, { new = it }, stringResource(R.string.personal_password_new), password = true)
        SolarisField(again, { again = it }, stringResource(R.string.personal_password_again), password = true)
        if (again.isNotEmpty() && again != new) DialogNote(stringResource(R.string.personal_password_mismatch), error = true)
    }
}
