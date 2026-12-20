package com.igprod.solaris.feature.protection

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.DialogNote
import com.igprod.solaris.core.designsystem.component.DropMenu
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SolarisField
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.ValueRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.model.SessionRules
import com.igprod.solaris.core.model.SignInSettings
import com.igprod.solaris.core.model.TwoFactorMember
import com.igprod.solaris.core.model.TwoFactorScope
import com.igprod.solaris.core.designsystem.R as DesignR

/** DSM signs a web session out after 1 to 65535 minutes without use. */
internal val LogoutMinutes = 1..65_535

/**
 * Security > Sign-in: Control Panel > Security's sign-in settings on a page of their own, so the dialogs stay
 * short: who must use 2-factor, adaptive MFA for administrators, and how DSM keeps web sessions. Each switch saves
 * at once, as Settings' switches do; the idle sign-out opens a short number dialog. Free: they protect every account.
 */
@Composable
internal fun SignInPage(
    state: SecurityUiState,
    onScope: (TwoFactorScope) -> Unit,
    onMember: (TwoFactorMember, Boolean) -> Unit,
    onAdaptive: (Boolean) -> Unit,
    onSession: (SessionRules) -> Unit,
    onLogout: () -> Unit,
    onRetry: () -> Unit,
) {
    val settings = state.signIn
    // Its own column: the section pages space their cards, and a label sits close over its card.
    Column {
        when {
            settings == null && state.signInFailure != null ->
                MessageCard(failureText(state.signInFailure), action = stringResource(DesignR.string.action_retry), onAction = onRetry)
            settings == null -> LoadingRows(stringResource(R.string.signin_reading))
            settings.twoFactor == null && settings.session == null -> MessageCard(stringResource(R.string.signin_unknown))
            else -> {
                val busy = SIGN_IN_KEY in state.working
                if (settings.twoFactor != null || settings.adaptiveMfa != null) TwoFactor(settings, busy, onScope, onAdaptive)
                if (settings.twoFactor == TwoFactorScope.Chosen) Members(state, onMember, onRetry)
                settings.session?.let { rules -> Sessions(rules, busy, onSession, onLogout) }
            }
        }
    }
}

/** Who must use 2-factor (a drop menu on its row), adaptive MFA where Secure SignIn runs, and this app's own account. */
@Composable
private fun TwoFactor(settings: SignInSettings, busy: Boolean, onScope: (TwoFactorScope) -> Unit, onAdaptive: (Boolean) -> Unit) {
    // DSM's page asks for email notifications and a running Secure SignIn before it makes anyone use 2-factor.
    val missing = when {
        settings.mailOn == false -> R.string.signin_needs_mail
        settings.adaptiveMfa == null -> R.string.signin_needs_secure_signin
        else -> null
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    SectionLabel(stringResource(R.string.signin_two_factor_section))
    GlassCard {
        Column {
            settings.twoFactor?.let { scope ->
                // Turning 2-factor off needs nothing first.
                val choices = TwoFactorScope.entries.filter { missing == null || it == TwoFactorScope.Nobody || it == scope }
                Box {
                    ValueRow(
                        stringResource(R.string.signin_two_factor),
                        scopeName(scope),
                        onClick = { choosing = true },
                        body = stringResource(
                            missing ?: if (scope == TwoFactorScope.Nobody) R.string.signin_two_factor_body_off else R.string.signin_two_factor_body,
                        ),
                        busy = busy || choices.size < 2,
                    )
                    if (choosing) {
                        DropMenu(
                            choices = choices.map { choice ->
                                MenuChoice(scopeName(choice), selected = choice == scope) { if (choice != scope) onScope(choice) }
                            },
                            onDismiss = { choosing = false },
                            heading = stringResource(R.string.signin_two_factor_heading),
                        )
                    }
                }
            }
            settings.adaptiveMfa?.let { on ->
                if (settings.twoFactor != null) RowDivider()
                ToggleRow(stringResource(R.string.signin_adaptive), on, onAdaptive, body = stringResource(R.string.signin_adaptive_body), busy = busy)
            }
        }
    }
    // DSM refuses a sign-in without 2-factor once it requires it, the app's own included.
    if (settings.ownTwoFactor == false) {
        Spacer(Modifier.height(10.dp))
        MessageCard(stringResource(R.string.signin_own_warning))
    }
}

/** DSM's list for chosen accounts and groups: a switch for each account, then for each group. */
@Composable
private fun Members(state: SecurityUiState, onMember: (TwoFactorMember, Boolean) -> Unit, onRetry: () -> Unit) {
    val members = state.twoFactorMembers
    val failure = state.twoFactorMembersFailure
    when {
        members == null && failure != null -> {
            Spacer(Modifier.height(10.dp))
            MessageCard(failureText(failure), action = stringResource(DesignR.string.action_retry), onAction = onRetry)
        }
        members == null -> {
            Spacer(Modifier.height(10.dp))
            LoadingRows(stringResource(R.string.signin_members_reading), rows = 3)
        }
        else -> {
            val (groups, accounts) = members.partition { it.group }
            MemberCard(R.string.signin_accounts, accounts, state.working, onMember)
            MemberCard(R.string.signin_groups, groups, state.working, onMember)
        }
    }
}

@Composable
private fun MemberCard(@StringRes label: Int, members: List<TwoFactorMember>, working: Set<String>, onMember: (TwoFactorMember, Boolean) -> Unit) {
    if (members.isEmpty()) return
    SectionLabel(stringResource(label))
    GlassCard {
        Column {
            members.forEachIndexed { index, member ->
                if (index > 0) RowDivider()
                ToggleRow(
                    member.name,
                    member.enforced,
                    { onMember(member, it) },
                    body = member.description.ifEmpty { null },
                    busy = memberKey(member) in working,
                )
            }
        }
    }
}

/** How DSM keeps web sessions: the idle sign-out and its switches, then how its web page guards a session. */
@Composable
private fun Sessions(rules: SessionRules, busy: Boolean, onSave: (SessionRules) -> Unit, onLogout: () -> Unit) {
    SectionLabel(stringResource(R.string.signin_sessions_section))
    GlassCard {
        Column {
            ValueRow(
                stringResource(R.string.signin_logout),
                pluralStringResource(R.plurals.security_accounts_minutes, rules.logoutMinutes, rules.logoutMinutes),
                onClick = onLogout,
                body = stringResource(R.string.signin_logout_body),
                busy = busy,
            )
            RowDivider()
            ToggleRow(stringResource(R.string.signin_stay), rules.staySignedIn, { onSave(rules.copy(staySignedIn = it)) }, body = stringResource(R.string.signin_stay_body), busy = busy)
            RowDivider()
            ToggleRow(stringResource(R.string.signin_trust), rules.trustDevices, { onSave(rules.copy(trustDevices = it)) }, body = stringResource(R.string.signin_trust_body), busy = busy)
            RowDivider()
            ToggleRow(stringResource(R.string.signin_lost), rules.lostDevice, { onSave(rules.copy(lostDevice = it)) }, body = stringResource(R.string.signin_lost_body), busy = busy)
        }
    }
    SectionLabel(stringResource(R.string.signin_web_section))
    GlassCard {
        Column {
            // DSM's switch skips the check; on here means DSM checks, as every other switch of the page is safest on.
            ToggleRow(stringResource(R.string.signin_ip_check), !rules.skipIpCheck, { onSave(rules.copy(skipIpCheck = !it)) }, body = stringResource(R.string.signin_ip_check_body), busy = busy)
            RowDivider()
            ToggleRow(stringResource(R.string.signin_csrf), rules.csrf, { onSave(rules.copy(csrf = it)) }, body = stringResource(R.string.signin_csrf_body), busy = busy)
            RowDivider()
            ToggleRow(stringResource(R.string.signin_csp), rules.csp, { onSave(rules.copy(csp = it)) }, body = stringResource(R.string.signin_csp_body), busy = busy)
            RowDivider()
            ToggleRow(stringResource(R.string.signin_restart), rules.clearOnRestart, { onSave(rules.copy(clearOnRestart = it)) }, body = stringResource(R.string.signin_restart_body), busy = busy)
        }
    }
}

/** The minutes without use before DSM signs a web session out, typed in a short dialog. */
@Composable
internal fun LogoutDialog(rules: SessionRules, onSave: (SessionRules) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(rules.logoutMinutes.toString()) }
    val value = text.toIntOrNull()?.takeIf { it in LogoutMinutes }
    ConfirmDialog(
        title = stringResource(R.string.signin_logout),
        body = stringResource(R.string.signin_logout_dialog_body, LogoutMinutes.first, LogoutMinutes.last),
        confirm = stringResource(R.string.users_save),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = { if (value != null) onSave(rules.copy(logoutMinutes = value)) },
        onDismiss = onDismiss,
    ) {
        SolarisField(
            text,
            { typed -> text = typed.filter(Char::isDigit).take(5) },
            label = stringResource(R.string.signin_logout_minutes),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        if (text.isNotEmpty() && value == null) DialogNote(stringResource(R.string.rules_number_body, LogoutMinutes.first, LogoutMinutes.last), error = true)
    }
}

/** "Administrators": who DSM makes sign in with a second step. */
@Composable
internal fun scopeName(scope: TwoFactorScope): String = stringResource(
    when (scope) {
        TwoFactorScope.Nobody -> R.string.signin_scope_nobody
        TwoFactorScope.Admins -> R.string.signin_scope_admins
        TwoFactorScope.Everyone -> R.string.signin_scope_everyone
        TwoFactorScope.Chosen -> R.string.signin_scope_chosen
    },
)
