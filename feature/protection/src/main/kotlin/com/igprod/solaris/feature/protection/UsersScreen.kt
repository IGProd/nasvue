package com.igprod.solaris.feature.protection

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DialogNote
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.LinkRow
import com.igprod.solaris.core.designsystem.component.ListRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisFab
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.StatusPill
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.ValueRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.format.sizeText
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.NasGroup
import com.igprod.solaris.core.model.NasQuota
import com.igprod.solaris.core.model.NasUser
import com.igprod.solaris.core.model.ShareGrant
import com.igprod.solaris.core.model.ShareRight
import com.igprod.solaris.core.designsystem.R as DesignR
import com.igprod.solaris.core.pro.rememberProGate

/** Accounts DSM ships with: they can be disabled, not deleted. */
private val BuiltInUsers = setOf("admin", "guest")

/** A question on the screen before something changes on the NAS. */
private sealed interface PeopleAsk {
    data object NewUser : PeopleAsk
    data object NewGroup : PeopleAsk
    data class EditUser(val user: NasUser) : PeopleAsk
    data class Password(val user: NasUser) : PeopleAsk
    data class Disable(val user: NasUser) : PeopleAsk
    data class DeleteUser(val user: NasUser) : PeopleAsk
    data class EditGroup(val group: NasGroup) : PeopleAsk
    data class DeleteGroup(val group: NasGroup) : PeopleAsk

    /** The limit of account (or group) [owner] where [quota] applies. */
    data class Quota(val owner: String, val quota: NasQuota) : PeopleAsk
}

@Composable
fun UsersRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UsersViewModel = viewModel(factory = UsersViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    UsersScreen(state, contentPadding, onBack, viewModel, modifier)
}

@Composable
internal fun UsersScreen(
    state: UsersUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: UsersViewModel,
    modifier: Modifier = Modifier,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var ask by remember { mutableStateOf<PeopleAsk?>(null) }
    var choosing by remember { mutableStateOf<ShareGrant?>(null) }
    // Share permissions are Nasvue Pro (docs/PRO.md).
    val proGate = rememberProGate()
    val detail = state.detail
    // The password rules' page, over the lists.
    var rulesShown by rememberSaveable { mutableStateOf(false) }
    var ruleNumber by remember { mutableStateOf<RuleNumber?>(null) }
    BackHandler(enabled = detail != null) { viewModel.close() }
    BackHandler(enabled = rulesShown) { rulesShown = false }
    LaunchedEffect(rulesShown) { if (rulesShown) viewModel.openRules() }

    Box(modifier.fillMaxSize()) {
        SolarisPage(
            if (rulesShown) stringResource(R.string.rules_title) else detail?.name ?: stringResource(R.string.users_title),
            onBack = {
                when {
                    rulesShown -> rulesShown = false
                    detail != null -> viewModel.close()
                    else -> onBack()
                }
            },
            contentPadding = contentPadding,
            menu = listOfNotNull(
                MenuChoice(stringResource(R.string.users_refresh)) {
                    if (rulesShown) {
                        viewModel.openRules()
                    } else {
                        viewModel.load()
                        detail?.let { viewModel.open(it.name, it.group) }
                    }
                },
                if (rulesShown) {
                    null
                } else {
                    MenuChoice(stringResource(R.string.rules_title)) {
                        viewModel.close()
                        rulesShown = true
                    }
                },
            ),
            floating = {
                if (detail == null && !rulesShown && state.failure == null && !state.loading) {
                    SolarisFab(
                        onClick = { ask = if (tab == 0) PeopleAsk.NewUser else PeopleAsk.NewGroup },
                        label = stringResource(if (tab == 0) R.string.users_add else R.string.groups_add),
                        modifier = Modifier.align(Alignment.BottomEnd).offset(x = -(53.8.dp - 32.dp), y = -(119.dp - 32.dp)),
                    )
                }
            },
        ) {
            Spacer(Modifier.height(18.dp))
            when {
                rulesShown -> PasswordRulesPage(state, onSave = viewModel::saveRules, onNumber = { ruleNumber = it }, onRetry = viewModel::openRules)
                detail != null && detail.group -> GroupDetail(
                    state,
                    detail,
                    onAsk = { ask = it },
                    onLink = viewModel::link,
                    rights = GrantChoice(choosing?.share, onOpen = { grant -> proGate { choosing = grant } }, onClose = { choosing = null }, onGrant = viewModel::grant),
                    onQuota = { quota -> proGate { ask = PeopleAsk.Quota(detail.name, quota) } },
                )
                detail != null -> UserDetail(
                    state,
                    detail,
                    onAsk = { ask = it },
                    onEnable = { viewModel.saveUser(it.copy(disabled = false)) },
                    onLink = viewModel::link,
                    rights = GrantChoice(choosing?.share, onOpen = { grant -> proGate { choosing = grant } }, onClose = { choosing = null }, onGrant = viewModel::grant),
                    // Quotas are Nasvue Pro, as share permissions are (docs/PRO.md); reading them stays free.
                    onQuota = { quota -> proGate { ask = PeopleAsk.Quota(detail.name, quota) } },
                )
                else -> {
                    SolarisChipTabs(
                        tabs = listOf(stringResource(R.string.users_tab_users), stringResource(R.string.users_tab_groups)),
                        selected = tab,
                        onSelect = { tab = it },
                        modifier = Modifier.padding(horizontal = 10.5.dp),
                        equalWidths = true,
                        textStyle = SolarisType.ChipSmall,
                    )
                    Spacer(Modifier.height(16.dp))
                    when {
                        state.loading && state.users.isEmpty() -> LoadingRows(stringResource(R.string.users_loading))
                        state.failure != null && state.users.isEmpty() ->
                            MessageCard(failureText(state.failure), action = stringResource(DesignR.string.action_retry), onAction = viewModel::load)
                        tab == 0 -> UserList(state.users, state.me, onOpen = { viewModel.open(it.name, group = false) })
                        else -> GroupList(state.groups, onOpen = { viewModel.open(it.name, group = true) })
                    }
                }
            }
            Spacer(Modifier.height(120.dp))
        }
        NoticeBar(
            state.notice?.let { noticeText(it) },
            viewModel::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    Dialogs(ask, state.busy, viewModel, onDone = { ask = null })
    val rules = state.rules
    val number = ruleNumber
    if (rules != null && number != null) {
        RuleNumberDialog(
            rules,
            number,
            onSave = {
                viewModel.saveRules(it)
                ruleNumber = null
            },
            onDismiss = { ruleNumber = null },
        )
    }
}

@Composable
private fun UserList(users: List<NasUser>, me: String?, onOpen: (NasUser) -> Unit) {
    if (users.isEmpty()) {
        MessageCard(stringResource(R.string.users_none))
        return
    }
    users.forEachIndexed { index, user ->
        val line = when {
            user.disabled -> stringResource(R.string.users_disabled_line)
            user.expires != null -> stringResource(R.string.users_expires_line, user.expires.orEmpty())
            else -> user.description.ifBlank { user.email }
        }
        ListRow(
            title = if (user.name == me) "${user.name} · ${stringResource(R.string.users_me)}" else user.name,
            subtitle = line.takeIf { it.isNotBlank() }?.let(::AnnotatedString),
            onClick = { onOpen(user) },
            leading = { ArtIcon(DesignR.drawable.sol_ic_user, 46.dp) },
        )
        if (index < users.lastIndex) RowDivider(Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun GroupList(groups: List<NasGroup>, onOpen: (NasGroup) -> Unit) {
    if (groups.isEmpty()) {
        MessageCard(stringResource(R.string.groups_none))
        return
    }
    groups.forEachIndexed { index, group ->
        val line = group.description.ifBlank { if (group.system) stringResource(R.string.groups_system_line) else "" }
        ListRow(
            title = group.name,
            subtitle = line.takeIf { it.isNotBlank() }?.let(::AnnotatedString),
            onClick = { onOpen(group) },
            leading = { ArtIcon(DesignR.drawable.sol_ic_users, 46.dp) },
        )
        if (index < groups.lastIndex) RowDivider(Modifier.padding(horizontal = 4.dp))
    }
}

@Composable
private fun UserDetail(
    state: UsersUiState,
    detail: PeopleDetail,
    onAsk: (PeopleAsk) -> Unit,
    onEnable: (NasUser) -> Unit,
    onLink: (String, Boolean) -> Unit,
    rights: GrantChoice,
    onQuota: (NasQuota) -> Unit,
) {
    val user = state.users.firstOrNull { it.name == detail.name } ?: NasUser(detail.name)
    val mine = user.name == state.me
    Header(
        art = DesignR.drawable.sol_ic_user,
        title = user.name,
        lines = listOf(user.description, user.email),
        status = if (user.disabled) stringResource(R.string.users_status_disabled) else stringResource(R.string.users_status_active),
        positive = !user.disabled,
    )
    SectionLabel(stringResource(R.string.users_title))
    GlassCard {
        Column {
            LinkRow(stringResource(R.string.users_edit), enabled = !state.busy) { onAsk(PeopleAsk.EditUser(user)) }
            RowDivider()
            LinkRow(stringResource(R.string.users_change_password), enabled = !state.busy) { onAsk(PeopleAsk.Password(user)) }
            if (!mine) {
                RowDivider()
                if (user.disabled) {
                    // Enabling weakens nothing: it is done at once.
                    LinkRow(stringResource(R.string.users_enable), enabled = !state.busy) { onEnable(user) }
                } else {
                    LinkRow(stringResource(R.string.users_disable), danger = true, enabled = !state.busy) { onAsk(PeopleAsk.Disable(user)) }
                }
            }
            if (!mine && user.name !in BuiltInUsers) {
                RowDivider()
                LinkRow(stringResource(R.string.users_delete), danger = true, enabled = !state.busy) { onAsk(PeopleAsk.DeleteUser(user)) }
            }
        }
    }
    Links(stringResource(R.string.users_section_groups), state.groups.map { it.name }, detail, onLink)
    Grants(detail, rights)
    Quotas(detail, onQuota)
}

@Composable
private fun GroupDetail(
    state: UsersUiState,
    detail: PeopleDetail,
    onAsk: (PeopleAsk) -> Unit,
    onLink: (String, Boolean) -> Unit,
    rights: GrantChoice,
    onQuota: (NasQuota) -> Unit,
) {
    val group = state.groups.firstOrNull { it.name == detail.name } ?: NasGroup(detail.name)
    Header(
        art = DesignR.drawable.sol_ic_users,
        title = group.name,
        lines = listOf(group.description, if (group.system) stringResource(R.string.groups_system_line) else ""),
    )
    if (!group.system) {
        SectionLabel(stringResource(R.string.users_tab_groups))
        GlassCard {
            Column {
                LinkRow(stringResource(R.string.users_edit), enabled = !state.busy) { onAsk(PeopleAsk.EditGroup(group)) }
                RowDivider()
                LinkRow(stringResource(R.string.users_delete), danger = true, enabled = !state.busy) { onAsk(PeopleAsk.DeleteGroup(group)) }
            }
        }
    }
    Links(stringResource(R.string.users_section_members), state.users.map { it.name }, detail, onLink)
    Grants(detail, rights)
    Quotas(detail, onQuota)
}

@Composable
private fun Header(art: Int, title: String, lines: List<String>, status: String? = null, positive: Boolean = true) {
    GlassCard {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtIcon(art, 58.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = SolarisType.NoticeTitle, color = SolarisColors.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                lines.filter { it.isNotBlank() }.forEach { Text(it, style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary) }
                if (status != null) {
                    Spacer(Modifier.height(4.dp))
                    StatusPill(status, positive)
                }
            }
        }
    }
}

/** The groups of an account, or the accounts of a group, each with a switch. */
@Composable
private fun Links(title: String, all: List<String>, detail: PeopleDetail, onLink: (String, Boolean) -> Unit) {
    SectionLabel(title)
    val links = detail.links
    when {
        links == null && detail.failure != null -> MessageCard(failureText(detail.failure))
        links == null -> MessageCard(stringResource(R.string.users_reading))
        else -> GlassCard {
            Column {
                all.forEachIndexed { index, name ->
                    if (index > 0) RowDivider()
                    ToggleRow(name, checked = name in links, onCheckedChange = { onLink(name, it) }, busy = name in detail.saving)
                }
            }
        }
    }
}

/**
 * The right being chosen on the folder rows: the folder [open] (its drop menu shows), and what a tap on a
 * row ([onOpen]), outside the menu ([onClose]) and on a right ([onGrant]) does.
 */
private class GrantChoice(val open: String?, val onOpen: (ShareGrant) -> Unit, val onClose: () -> Unit, val onGrant: (ShareGrant) -> Unit)

/** What the account or group may do in each shared folder; a tap drops the four rights under the row. */
@Composable
private fun Grants(detail: PeopleDetail, rights: GrantChoice) {
    SectionLabel(stringResource(R.string.users_section_folders))
    val grants = detail.grants
    when {
        grants == null && detail.failure != null -> MessageCard(failureText(detail.failure))
        grants == null -> MessageCard(stringResource(R.string.users_reading))
        else -> GlassCard {
            Column {
                grants.forEachIndexed { index, grant ->
                    if (index > 0) RowDivider()
                    val label = rightLabel(grant.right)
                    Box {
                        ValueRow(
                            grant.share,
                            if (grant.custom) stringResource(R.string.users_right_custom, label) else label,
                            onClick = { rights.onOpen(grant) },
                            busy = grant.share in detail.saving,
                        )
                        if (rights.open == grant.share) {
                            DropMenu(
                                choices = ShareRight.entries.map { right ->
                                    // A custom set of rights is none of the four: any choice replaces it.
                                    val inUse = right == grant.right && !grant.custom
                                    MenuChoice(rightLabel(right), selected = inUse) { if (!inUse) rights.onGrant(grant.copy(right = right)) }
                                },
                                onDismiss = rights.onClose,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The account's or group's limit in each shared folder, or on each volume where DSM sets quotas by volume; a tap
 * changes it. Left out on a NAS that answers no quotas, and where DSM can neither count nor limit space.
 */
@Composable
private fun Quotas(detail: PeopleDetail, onOpen: (NasQuota) -> Unit) {
    val quotas = detail.quotas?.filterNot { it.off }
    if (quotas == null && detail.quotaFailure != null) return
    SectionLabel(stringResource(R.string.users_section_quota))
    when {
        quotas == null -> MessageCard(stringResource(R.string.users_reading))
        quotas.isEmpty() -> MessageCard(stringResource(R.string.users_quota_none))
        else -> GlassCard {
            Column {
                quotas.forEachIndexed { index, quota ->
                    if (index > 0) RowDivider()
                    ValueRow(quotaPlace(quota), quotaText(quota), onClick = { onOpen(quota) }, busy = quotaKey(quota) in detail.saving)
                }
            }
        }
    }
}

/** Where [quota] applies: its shared folder, or "Volume 1". */
@Composable
private fun quotaPlace(quota: NasQuota): String = quota.share
    ?: VolumeNumber.matchEntire(quota.volume)?.let { stringResource(R.string.users_quota_volume, it.groupValues[1]) }
    ?: quota.volume

private val VolumeNumber = Regex("""/volume(\d+)""")

private const val BYTES_PER_MB = 1024L * 1024L
private const val MB_PER_GB = 1024L

/** "12 GB of 50 GB", "50 GB", "20 GB by group" or "No limit". */
@Composable
private fun quotaText(quota: NasQuota): String {
    val used = quota.usedMb?.let { sizeText(it * BYTES_PER_MB) }
    return when {
        quota.limitMb > 0 && used != null -> stringResource(R.string.users_quota_of, used, sizeText(quota.limitMb * BYTES_PER_MB))
        quota.limitMb > 0 -> sizeText(quota.limitMb * BYTES_PER_MB)
        quota.groupLimitMb > 0 -> stringResource(R.string.users_quota_group, sizeText(quota.groupLimitMb * BYTES_PER_MB))
        else -> stringResource(R.string.users_quota_no_limit)
    }
}

/** A limit as typed, in GB ("50", "1.5", "1,5"), in MB: 0 when empty (no limit), null when it is not a size. */
internal fun quotaMegabytes(text: String): Long? {
    val typed = text.trim().replace(',', '.')
    if (typed.isEmpty()) return 0
    val gigabytes = typed.toBigDecimalOrNull()?.takeIf { it.signum() >= 0 } ?: return null
    return gigabytes.multiply(MB_PER_GB.toBigDecimal()).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
}

/** [mb] as the field shows it, in GB: "50", "1.5". */
private fun quotaGigabytes(mb: Long): String =
    mb.toBigDecimal().divide(MB_PER_GB.toBigDecimal(), 3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** The limit of [owner] where [quota] applies, in GB; empty for none. */
@Composable
internal fun QuotaDialog(owner: String, quota: NasQuota, onSave: (Long) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(if (quota.limitMb > 0) quotaGigabytes(quota.limitMb) else "") }
    var tried by rememberSaveable { mutableStateOf(false) }
    val limit = quotaMegabytes(text)
    ConfirmDialog(
        title = stringResource(R.string.users_quota_title, quotaPlace(quota)),
        body = stringResource(R.string.users_quota_body, owner),
        confirm = stringResource(R.string.users_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = {
            tried = true
            if (limit != null) onSave(limit)
        },
        onDismiss = onDismiss,
    ) {
        SolarisField(
            text,
            { typed -> text = typed.filter { it.isDigit() || it == '.' || it == ',' }.take(QUOTA_DIGITS) },
            label = stringResource(R.string.users_quota_field),
            placeholder = stringResource(R.string.users_quota_no_limit),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
        if (quota.groupLimitMb > 0) DialogNote(stringResource(R.string.users_quota_group_note, sizeText(quota.groupLimitMb * BYTES_PER_MB)))
        if (tried && limit == null) DialogNote(stringResource(R.string.users_quota_wrong), error = true)
    }
}

private const val QUOTA_DIGITS = 9

@Composable
private fun rightLabel(right: ShareRight): String = stringResource(
    when (right) {
        ShareRight.None -> R.string.users_right_none
        ShareRight.ReadOnly -> R.string.users_right_read
        ShareRight.ReadWrite -> R.string.users_right_write
        ShareRight.Deny -> R.string.users_right_deny
    },
)

@Composable
private fun noticeText(notice: UsersNotice): String {
    // The subject first when there is one, then why it failed.
    val subject = listOfNotNull(notice.subject.ifEmpty { null })
    val failure = listOfNotNull(notice.failure?.let { failureText(it) })
    return stringResource(notice.text, *(subject + failure).toTypedArray())
}

@Composable
private fun Dialogs(ask: PeopleAsk?, busy: Boolean, viewModel: UsersViewModel, onDone: () -> Unit) {
    val cancel = stringResource(DesignR.string.action_cancel)
    when (ask) {
        PeopleAsk.NewUser -> {
            var name by remember { mutableStateOf("") }
            var password by remember { mutableStateOf("") }
            var description by remember { mutableStateOf("") }
            var email by remember { mutableStateOf("") }
            ConfirmDialog(
                title = stringResource(R.string.users_new_user),
                body = stringResource(R.string.users_new_user_body),
                confirm = stringResource(R.string.users_create),
                dismiss = cancel,
                onConfirm = {
                    if (name.isNotBlank() && password.isNotEmpty()) {
                        viewModel.createUser(name, password, description, email)
                        onDone()
                    }
                },
                onDismiss = onDone,
                busy = busy,
            ) {
                SolarisField(name, { name = it }, label = stringResource(R.string.users_name))
                SolarisField(password, { password = it }, label = stringResource(R.string.users_password), password = true)
                SolarisField(description, { description = it }, label = stringResource(R.string.users_description))
                SolarisField(
                    email,
                    { email = it },
                    label = stringResource(R.string.users_email),
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Email),
                )
            }
        }
        PeopleAsk.NewGroup -> {
            var name by remember { mutableStateOf("") }
            var description by remember { mutableStateOf("") }
            ConfirmDialog(
                title = stringResource(R.string.groups_new_group),
                body = null,
                confirm = stringResource(R.string.users_create),
                dismiss = cancel,
                onConfirm = {
                    if (name.isNotBlank()) {
                        viewModel.createGroup(name, description)
                        onDone()
                    }
                },
                onDismiss = onDone,
                busy = busy,
            ) {
                SolarisField(name, { name = it }, label = stringResource(R.string.users_name))
                SolarisField(description, { description = it }, label = stringResource(R.string.users_description))
            }
        }
        is PeopleAsk.EditUser -> {
            var description by remember { mutableStateOf(ask.user.description) }
            var email by remember { mutableStateOf(ask.user.email) }
            ConfirmDialog(
                title = stringResource(R.string.users_edit_title, ask.user.name),
                body = null,
                confirm = stringResource(R.string.users_save),
                dismiss = cancel,
                onConfirm = {
                    viewModel.saveUser(ask.user.copy(description = description.trim(), email = email.trim()))
                    onDone()
                },
                onDismiss = onDone,
                busy = busy,
            ) {
                SolarisField(description, { description = it }, label = stringResource(R.string.users_description))
                SolarisField(
                    email,
                    { email = it },
                    label = stringResource(R.string.users_email),
                    keyboard = KeyboardOptions(keyboardType = KeyboardType.Email),
                )
            }
        }
        is PeopleAsk.Password -> {
            var password by remember { mutableStateOf("") }
            ConfirmDialog(
                title = stringResource(R.string.users_password_title, ask.user.name),
                body = null,
                confirm = stringResource(R.string.users_save),
                dismiss = cancel,
                onConfirm = {
                    if (password.isNotEmpty()) {
                        viewModel.saveUser(ask.user, password)
                        onDone()
                    }
                },
                onDismiss = onDone,
                busy = busy,
            ) {
                SolarisField(password, { password = it }, label = stringResource(R.string.users_new_password), password = true)
            }
        }
        is PeopleAsk.Disable -> ConfirmDialog(
            title = stringResource(R.string.users_disable_title, ask.user.name),
            body = stringResource(R.string.users_disable_body),
            confirm = stringResource(R.string.users_disable),
            dismiss = cancel,
            onConfirm = {
                viewModel.saveUser(ask.user.copy(disabled = true))
                onDone()
            },
            onDismiss = onDone,
            danger = true,
            busy = busy,
        )
        is PeopleAsk.DeleteUser -> ConfirmDialog(
            title = stringResource(R.string.users_delete_title, ask.user.name),
            body = stringResource(R.string.users_delete_body),
            confirm = stringResource(R.string.users_delete),
            dismiss = cancel,
            onConfirm = {
                viewModel.deleteUser(ask.user.name)
                onDone()
            },
            onDismiss = onDone,
            danger = true,
            busy = busy,
        )
        is PeopleAsk.EditGroup -> {
            var description by remember { mutableStateOf(ask.group.description) }
            ConfirmDialog(
                title = stringResource(R.string.users_edit_title, ask.group.name),
                body = null,
                confirm = stringResource(R.string.users_save),
                dismiss = cancel,
                onConfirm = {
                    viewModel.saveGroup(ask.group.name, description)
                    onDone()
                },
                onDismiss = onDone,
                busy = busy,
            ) {
                SolarisField(description, { description = it }, label = stringResource(R.string.users_description))
            }
        }
        is PeopleAsk.DeleteGroup -> ConfirmDialog(
            title = stringResource(R.string.groups_delete_title, ask.group.name),
            body = stringResource(R.string.groups_delete_body),
            confirm = stringResource(R.string.users_delete),
            dismiss = cancel,
            onConfirm = {
                viewModel.deleteGroup(ask.group.name)
                onDone()
            },
            onDismiss = onDone,
            danger = true,
            busy = busy,
        )
        is PeopleAsk.Quota -> QuotaDialog(
            ask.owner,
            ask.quota,
            onSave = { limit ->
                viewModel.setQuota(ask.quota, limit)
                onDone()
            },
            onDismiss = onDone,
        )
        null -> Unit
    }
}
