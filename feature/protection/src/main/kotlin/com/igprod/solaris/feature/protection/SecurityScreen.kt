package com.igprod.solaris.feature.protection

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.ItemCard
import com.igprod.solaris.core.designsystem.component.ListRow
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MenuChoice
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.NoticeBar
import com.igprod.solaris.core.designsystem.component.RowDivider
import com.igprod.solaris.core.designsystem.component.SolarisChipTabs
import com.igprod.solaris.core.designsystem.component.SolarisFab
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.theme.themed
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.model.AccountProtection
import com.igprod.solaris.core.model.AutoBlock
import com.igprod.solaris.core.model.BlockedAddress
import com.igprod.solaris.core.model.DosProtection
import com.igprod.solaris.core.model.Failure
import com.igprod.solaris.core.model.LockRule
import com.igprod.solaris.core.model.LockedClient
import com.igprod.solaris.core.model.NasConnection
import com.igprod.solaris.core.model.NasCertificate
import com.igprod.solaris.core.model.NasHealth
import com.igprod.solaris.core.model.NasSecurity
import com.igprod.solaris.core.model.ScanCategory
import com.igprod.solaris.core.model.ScanSeverity
import com.igprod.solaris.core.model.SecurityScan
import com.igprod.solaris.core.model.SignInSettings
import com.igprod.solaris.core.model.TwoFactorScope
import com.igprod.solaris.core.pro.rememberProGate
import java.text.DateFormat
import java.util.Date
import com.igprod.solaris.core.designsystem.R as DesignR

/** The lists behind the rows of the page. */
internal enum class SecuritySection { Checks, Connections, Blocked, Accounts, SignIn, Dos, Certificates }

private val RowHeight = 74.dp
private val RowArt = 46.dp

private val HealthyGreen get() = themed(Color(0xFF2E9A34), Color(0xFF4CC95A))
private val WarningAmber get() = themed(Color(0xFFD9822B), Color(0xFFF0A04B))
private val CriticalRed get() = themed(Color(0xFFD7261E), Color(0xFFFF5A4F))

/** Security Advisor's words while it works. */
private const val SCANNING = "running"
private const val STOPPING = "stopping"
private const val UPDATING = "updating"

@Composable
fun SecurityRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenFirewall: () -> Unit = {},
    viewModel: SecurityViewModel = viewModel(factory = SecurityViewModel.factory(NasRepository.get(LocalContext.current))),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    SecurityScreen(state, contentPadding, onBack, onOpenFirewall, viewModel, modifier)
}

@Composable
internal fun SecurityScreen(
    state: SecurityUiState,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpenFirewall: () -> Unit,
    viewModel: SecurityViewModel,
    modifier: Modifier = Modifier,
) {
    var section by rememberSaveable { mutableStateOf<SecuritySection?>(null) }
    // The category the results show; null shows every check.
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var unblocking by remember { mutableStateOf<BlockedAddress?>(null) }
    var disallowing by remember { mutableStateOf<BlockedAddress?>(null) }
    // Auto Block's page shows the block list or the allow list; the rule and the add dialogs are Pro.
    var allowList by rememberSaveable { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val proGate = rememberProGate()
    var certificateShown by remember { mutableStateOf<NasCertificate?>(null) }
    var certificateAsk by remember { mutableStateOf<CertificateAsk?>(null) }
    var editingAccounts by remember { mutableStateOf(false) }
    var unlocking by remember { mutableStateOf<LockedClient?>(null) }
    var ending by remember { mutableStateOf<NasConnection?>(null) }
    var editingLogout by remember { mutableStateOf(false) }
    BackHandler(enabled = section != null) { section = null }
    val security = state.security
    val menu = listOf(
        MenuChoice(stringResource(R.string.security_refresh)) { viewModel.load() },
    )
    val open = { shown: SecuritySection, chosen: String? ->
        section = shown
        category = chosen
        when (shown) {
            SecuritySection.Checks -> viewModel.openChecks()
            SecuritySection.Connections -> viewModel.openConnections()
            SecuritySection.Blocked -> viewModel.openBlocked()
            SecuritySection.Accounts, SecuritySection.Dos -> viewModel.openAccounts()
            SecuritySection.SignIn -> viewModel.openSignIn()
            SecuritySection.Certificates -> viewModel.openCertificates()
        }
    }

    Box(modifier.fillMaxSize()) {
        val shown = section
        if (shown == null || security == null) {
            SolarisPage(stringResource(R.string.security_title), onBack, contentPadding = contentPadding, menu = menu) {
                when {
                    security != null -> Overview(security, state, viewModel::scan, open, onOpenFirewall)
                    state.loading -> LoadingRows(stringResource(R.string.security_loading))
                    else -> MessageCard(
                        failureText(state.failure ?: Failure.Unknown),
                        action = stringResource(DesignR.string.action_retry),
                        onAction = viewModel::load,
                    )
                }
            }
        } else {
            val title = when (shown) {
                SecuritySection.Checks -> category?.let { categoryName(it) } ?: stringResource(R.string.security_results)
                SecuritySection.Connections -> stringResource(R.string.security_connections)
                SecuritySection.Blocked -> stringResource(R.string.security_blocked)
                SecuritySection.Accounts -> stringResource(R.string.security_accounts)
                SecuritySection.SignIn -> stringResource(R.string.signin_title)
                SecuritySection.Dos -> stringResource(R.string.security_dos)
                SecuritySection.Certificates -> stringResource(R.string.certificates_title)
            }
            SolarisPage(
                title,
                onBack = { section = null },
                contentPadding = contentPadding,
                menu = menu,
                floating = {
                    // The section's list grows from the round + button, where Users and Files keep theirs.
                    val add: Pair<Int, () -> Unit>? = when (shown) {
                        SecuritySection.Checks, SecuritySection.Connections, SecuritySection.Accounts, SecuritySection.SignIn, SecuritySection.Dos -> null
                        SecuritySection.Blocked -> R.string.security_add_address to { proGate { adding = true } }
                        SecuritySection.Certificates -> R.string.certificates_new to { proGate { certificateAsk = CertificateAsk.New } }
                    }
                    add?.let { (label, onClick) ->
                        SolarisFab(
                            onClick = onClick,
                            label = stringResource(label),
                            modifier = Modifier.align(Alignment.BottomEnd).offset(x = -(53.8.dp - 32.dp), y = -(119.dp - 32.dp)),
                        )
                    }
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (shown) {
                        SecuritySection.Checks -> Checks(state, category)
                        SecuritySection.Connections -> Connections(state, onEnd = { ending = it })
                        SecuritySection.Blocked -> Blocked(
                            state,
                            security.autoBlock,
                            allowList = allowList,
                            onList = { allowList = it },
                            onChangeRule = { proGate { editingRule = true } },
                            onUnblock = { unblocking = it },
                            onDisallow = { address -> proGate { disallowing = address } },
                        )
                        SecuritySection.Accounts -> Accounts(
                            state,
                            onChange = { proGate { editingAccounts = true } },
                            onUnlock = { unlocking = it },
                        )
                        SecuritySection.SignIn -> SignInPage(
                            state,
                            onScope = viewModel::saveTwoFactor,
                            onMember = viewModel::setTwoFactorMember,
                            onAdaptive = viewModel::saveAdaptiveMfa,
                            onSession = viewModel::saveSessionRules,
                            onLogout = { editingLogout = true },
                            onRetry = viewModel::openSignIn,
                        )
                        SecuritySection.Dos -> Dos(state, onSet = viewModel::setDos)
                        SecuritySection.Certificates -> Certificates(state, onOpen = { certificateShown = it })
                    }
                }
                Spacer(Modifier.height(120.dp))
            }
        }
        NoticeBar(
            state.notice?.let { notice ->
                // The subject first when there is one, then why it failed.
                val subject = listOfNotNull(notice.subject.ifEmpty { null })
                val failure = listOfNotNull(notice.failure?.let { failureText(it) })
                stringResource(notice.text, *(subject + failure).toTypedArray())
            },
            viewModel::noticeShown,
            Modifier.align(Alignment.BottomCenter).padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }

    certificateShown?.let { shown ->
        CertificateSheet(
            shown,
            others = state.certificates.orEmpty().filter { it.id != shown.id },
            proGate = proGate,
            onAsk = { ask ->
                certificateShown = null
                certificateAsk = ask
            },
            onDismiss = { certificateShown = null },
        )
    }
    certificateAsk?.let { ask -> CertificateDialog(ask, state, viewModel, onDone = { certificateAsk = null }) }
    val rule = security?.autoBlock
    if (editingRule && rule != null) {
        AutoBlockRuleDialog(
            rule,
            busy = RULE_KEY in state.working,
            onSave = {
                viewModel.saveRule(it)
                editingRule = false
            },
            onDismiss = { editingRule = false },
        )
    }
    if (adding) {
        AddAddressDialog(
            allow = allowList,
            busy = false,
            onAdd = { ip, days ->
                viewModel.addAddress(ip, allowList, days)
                adding = false
            },
            onDismiss = { adding = false },
        )
    }
    disallowing?.let { address ->
        ConfirmDialog(
            title = stringResource(R.string.security_disallow_title, address.ip),
            body = stringResource(R.string.security_disallow_body),
            confirm = stringResource(R.string.security_disallow),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.disallow(address)
                disallowing = null
            },
            onDismiss = { disallowing = null },
            danger = true,
        )
    }

    val accounts = state.accountProtection
    if (editingAccounts && accounts != null) {
        AccountProtectionDialog(
            accounts,
            busy = ACCOUNTS_KEY in state.working,
            onSave = {
                viewModel.saveAccountProtection(it)
                editingAccounts = false
            },
            onDismiss = { editingAccounts = false },
        )
    }
    val session = state.signIn?.session
    if (editingLogout && session != null) {
        LogoutDialog(
            session,
            onSave = {
                viewModel.saveSessionRules(it)
                editingLogout = false
            },
            onDismiss = { editingLogout = false },
        )
    }
    unlocking?.let { client ->
        ConfirmDialog(
            title = stringResource(R.string.security_unlock_title, client.name.ifEmpty { client.ip }),
            body = stringResource(R.string.security_unlock_body),
            confirm = stringResource(R.string.security_unlock),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.unlock(client)
                unlocking = null
            },
            onDismiss = { unlocking = null },
            danger = true,
        )
    }

    ending?.let { connection ->
        ConfirmDialog(
            title = stringResource(R.string.security_connection_end_title, connection.who),
            body = stringResource(R.string.security_connection_end_body, connectionService(connection), connection.from),
            confirm = stringResource(R.string.security_connection_end),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.end(connection)
                ending = null
            },
            onDismiss = { ending = null },
            danger = true,
        )
    }

    unblocking?.let { address ->
        ConfirmDialog(
            title = stringResource(R.string.security_unblock_title, address.ip),
            body = stringResource(R.string.security_unblock_body),
            confirm = stringResource(R.string.security_unblock),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                viewModel.unblock(address)
                unblocking = null
            },
            onDismiss = { unblocking = null },
            danger = true,
        )
    }
}

/** Security Advisor's state and its categories, then Auto Block and the firewall. */
@Composable
private fun Overview(
    security: NasSecurity,
    state: SecurityUiState,
    onScan: (Boolean) -> Unit,
    onOpen: (SecuritySection, String?) -> Unit,
    onOpenFirewall: () -> Unit,
) {
    val certificates = state.certificates
    val working = state.working
    val scan = security.scan
    val dot = stringResource(R.string.security_separator)
    if (scan == null) {
        MessageCard(stringResource(R.string.security_advisor_unknown))
    } else {
        val asked = SCAN_KEY in working
        ItemCard(
            art = when {
                scan.running || scan.neverRan -> DesignR.drawable.sol_ic_security
                scan.health == NasHealth.Healthy -> DesignR.drawable.sol_ic_check_green
                else -> DesignR.drawable.sol_ic_warning
            },
            title = stringResource(R.string.security_advisor),
            lines = listOfNotNull(scanLine(scan), scan.lastScan?.let { stringResource(R.string.security_last_scan, dateText(it)) }),
            status = scanStatus(scan),
            busy = asked || (scan.running && scan.status != SCANNING),
            onClick = { onOpen(SecuritySection.Checks, null) },
            pill = when {
                asked -> null
                scan.status == SCANNING -> stringResource(R.string.security_scan_stop) to { onScan(false) }
                !scan.running -> stringResource(R.string.security_scan_run) to { onScan(true) }
                else -> null
            },
            progress = (scan.progress / 100f).takeIf { scan.status == SCANNING },
        )
        if (scan.categories.isNotEmpty()) {
            Spacer(Modifier.height(11.5.dp))
            GlassCard {
                Column {
                    scan.categories.forEachIndexed { index, item ->
                        if (index > 0) RowDivider()
                        ListRow(
                            title = categoryName(item.id),
                            subtitle = categoryLine(item, scan.running, dot),
                            height = RowHeight,
                            onClick = { onOpen(SecuritySection.Checks, item.id) },
                            leading = { ArtIcon(categoryArt(item.id), RowArt) },
                        )
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(11.5.dp))
    GlassCard {
        Column {
            // Who is on the NAS now, as DSM's Resource Monitor > Connections lists them.
            state.connections?.let { connections ->
                ListRow(
                    title = stringResource(R.string.security_connections),
                    subtitle = AnnotatedString(connectionsLine(connections)),
                    height = RowHeight,
                    onClick = { onOpen(SecuritySection.Connections, null) },
                    leading = { ArtIcon(DesignR.drawable.sol_ic_user, RowArt) },
                )
                RowDivider()
            }
            ListRow(
                title = stringResource(R.string.security_auto_block),
                subtitle = autoBlockLine(security, dot),
                height = RowHeight,
                onClick = { onOpen(SecuritySection.Blocked, null) },
                leading = { ArtIcon(DesignR.drawable.sol_ic_security, RowArt) },
            )
            RowDivider()
            // Security > Protection beside Auto Block, on a NAS (and an account) that answers them.
            state.accountProtection?.let { accounts ->
                ListRow(
                    title = stringResource(R.string.security_accounts),
                    subtitle = accountsLine(accounts, state.locked, dot),
                    height = RowHeight,
                    onClick = { onOpen(SecuritySection.Accounts, null) },
                    leading = { ArtIcon(DesignR.drawable.sol_ic_users, RowArt) },
                )
                RowDivider()
            }
            // Control Panel > Security's sign-in settings, on a NAS (and an account) that answers them.
            state.signIn?.takeIf { it.twoFactor != null || it.session != null }?.let { signIn ->
                ListRow(
                    title = stringResource(R.string.signin_title),
                    subtitle = signInLine(signIn, dot),
                    height = RowHeight,
                    onClick = { onOpen(SecuritySection.SignIn, null) },
                    leading = { ArtIcon(DesignR.drawable.sol_ic_user, RowArt) },
                )
                RowDivider()
            }
            state.dos?.takeIf { it.isNotEmpty() }?.let { dos ->
                ListRow(
                    title = stringResource(R.string.security_dos),
                    subtitle = dosLine(dos),
                    height = RowHeight,
                    onClick = { onOpen(SecuritySection.Dos, null) },
                    leading = { ArtIcon(DesignR.drawable.sol_ic_network, RowArt) },
                )
                RowDivider()
            }
            // The firewall's profiles and rules are on the Network page (native, one place).
            ListRow(
                title = stringResource(R.string.security_firewall),
                subtitle = firewallLine(security, dot),
                height = RowHeight,
                onClick = onOpenFirewall,
                leading = { ArtIcon(DesignR.drawable.sol_ic_firewall, RowArt) },
            )
            RowDivider()
            ListRow(
                title = stringResource(R.string.certificates_title),
                subtitle = AnnotatedString(
                    when {
                        certificates == null -> stringResource(R.string.certificates_row)
                        else -> pluralStringResource(R.plurals.certificates_count, certificates.size, certificates.size) +
                            (certificates.firstOrNull { it.isDefault }?.let { dot + it.commonName } ?: "")
                    },
                ),
                height = RowHeight,
                onClick = { onOpen(SecuritySection.Certificates, null) },
                leading = { ArtIcon(DesignR.drawable.sol_badge_check, RowArt) },
            )
        }
    }
    Spacer(Modifier.height(16.dp))
}

/** Every check of the last scan, or those of [category]: problems first, then the ones that passed. */
@Composable
private fun Checks(state: SecurityUiState, category: String?) {
    val checks = state.checks
    val failure = state.checksFailure
    when {
        checks == null && failure != null -> MessageCard(failureText(failure))
        checks == null -> LoadingRows(stringResource(R.string.security_checks_loading))
        else -> {
            val shown = if (category == null) checks else checks.filter { it.category == category }
            if (shown.isEmpty()) MessageCard(stringResource(R.string.security_checks_none))
            shown.forEach { check ->
                val problem = !check.passed && !check.running && check.severity.problem
                ItemCard(
                    art = when {
                        check.passed -> DesignR.drawable.sol_ic_check_green
                        problem -> DesignR.drawable.sol_ic_warning
                        else -> DesignR.drawable.sol_ic_info
                    },
                    title = check.text,
                    lines = listOf(if (category == null) categoryName(check.category) else "", check.purpose),
                    status = when {
                        check.running -> null
                        check.passed -> stringResource(R.string.security_passed) to true
                        else -> severityWord(check.severity) to !problem
                    },
                    busy = check.running,
                    onClick = {},
                    maxLines = 3,
                )
            }
        }
    }
}

/**
 * Auto Block's rule with "Change rule" (Pro), then its block list (each with "Unblock") or its allow
 * list (each with "Remove", Pro); the page's + button adds an address (Pro).
 */
@Composable
private fun Blocked(
    state: SecurityUiState,
    autoBlock: AutoBlock?,
    allowList: Boolean,
    onList: (Boolean) -> Unit,
    onChangeRule: () -> Unit,
    onUnblock: (BlockedAddress) -> Unit,
    onDisallow: (BlockedAddress) -> Unit,
) {
    if (autoBlock != null) {
        val text = if (autoBlock.enabled) {
            val rule = pluralStringResource(R.plurals.security_auto_block_rule, autoBlock.attempts, autoBlock.attempts, autoBlock.withinMinutes)
            val length = if (autoBlock.expires) {
                pluralStringResource(R.plurals.security_auto_block_expires, autoBlock.expireDays, autoBlock.expireDays)
            } else {
                stringResource(R.string.security_auto_block_forever)
            }
            "$rule $length"
        } else {
            stringResource(R.string.security_auto_block_off_body)
        }
        MessageCard(text, action = stringResource(R.string.security_rule_change), onAction = onChangeRule)
    }
    SolarisChipTabs(
        tabs = listOf(stringResource(R.string.security_list_blocked), stringResource(R.string.security_list_allowed)),
        selected = if (allowList) 1 else 0,
        onSelect = { onList(it == 1) },
        modifier = Modifier.padding(horizontal = 10.5.dp),
        equalWidths = true,
    )
    val list = if (allowList) state.allowed else state.blocked
    val failure = if (allowList) state.allowedFailure else state.blockedFailure
    when {
        list == null && failure != null -> MessageCard(failureText(failure))
        list == null -> MessageCard(stringResource(if (allowList) R.string.security_allowed_loading else R.string.security_blocked_loading))
        list.isEmpty() -> MessageCard(stringResource(if (allowList) R.string.security_allowed_none else R.string.security_blocked_none))
        else -> list.forEach { address ->
            val busy = ipKey(address.ip) in state.working
            ItemCard(
                art = if (allowList) DesignR.drawable.sol_ic_check_green else DesignR.drawable.sol_ic_firewall,
                title = address.ip,
                lines = if (allowList) {
                    listOfNotNull(address.since?.let { stringResource(R.string.security_allowed_since, dateText(it)) })
                } else {
                    listOfNotNull(
                        address.since?.let { stringResource(R.string.security_blocked_since, dateText(it)) },
                        address.until?.let { stringResource(R.string.security_blocked_until, dateText(it)) }
                            ?: stringResource(R.string.security_blocked_forever),
                    )
                },
                status = null,
                busy = busy,
                onClick = {},
                pill = when {
                    busy -> null
                    allowList -> stringResource(R.string.security_disallow) to { onDisallow(address) }
                    else -> stringResource(R.string.security_unblock) to { onUnblock(address) }
                },
            )
        }
    }
}

/**
 * Account Protection: its rules, with "Change" (Pro), then the accounts and trusted clients it locked out, each with
 * "Unlock".
 */
@Composable
private fun Accounts(state: SecurityUiState, onChange: () -> Unit, onUnlock: (LockedClient) -> Unit) {
    val accounts = state.accountProtection
    if (accounts != null) {
        val text = if (accounts.enabled) {
            listOf(
                stringResource(R.string.security_accounts_untrusted, ruleText(accounts.untrusted)),
                stringResource(R.string.security_accounts_trusted, ruleText(accounts.trusted)),
            ).joinToString("\n")
        } else {
            stringResource(R.string.security_accounts_off_body)
        }
        MessageCard(text, action = stringResource(R.string.security_rule_change), onAction = onChange)
    }
    val list = state.locked
    val failure = state.lockedFailure
    when {
        list == null && failure != null -> MessageCard(failureText(failure))
        list == null -> MessageCard(stringResource(R.string.security_locked_loading))
        list.isEmpty() -> MessageCard(stringResource(R.string.security_locked_none))
        else -> list.forEach { client ->
            val busy = lockKey(client) in state.working
            ItemCard(
                art = if (client.trusted) DesignR.drawable.sol_ic_security else DesignR.drawable.sol_ic_user,
                title = client.name.ifEmpty { client.ip },
                lines = listOfNotNull(
                    stringResource(if (client.trusted) R.string.security_locked_trusted else R.string.security_locked_account, client.ip),
                    client.since?.let { stringResource(R.string.security_locked_since, dateText(it)) },
                    client.agent.ifEmpty { null },
                ),
                status = null,
                busy = busy,
                onClick = {},
                pill = if (busy) null else stringResource(R.string.security_unlock) to { onUnlock(client) },
            )
        }
    }
}

/** Who is connected now, newest first, each with "End" (DSM's "Kick") but this app's own connection. */
@Composable
private fun Connections(state: SecurityUiState, onEnd: (NasConnection) -> Unit) {
    val list = state.connections
    val failure = state.connectionsFailure
    when {
        list == null && failure != null -> MessageCard(failureText(failure))
        list == null -> LoadingRows(stringResource(R.string.security_connections_loading))
        list.isEmpty() -> MessageCard(stringResource(R.string.security_connections_none))
        else -> list.forEach { connection ->
            val busy = connectionKey(connection) in state.working
            ItemCard(
                art = if (connection.web) DesignR.drawable.sol_ic_network else DesignR.drawable.sol_ic_files,
                title = connection.who,
                lines = listOfNotNull(
                    stringResource(R.string.security_connection_from, connectionService(connection), connection.from),
                    connection.seconds?.let { stringResource(R.string.security_connection_for, durationText(it)) },
                    stringResource(R.string.security_connection_this_app).takeIf { connection.current },
                ),
                status = null,
                busy = busy,
                onClick = {},
                pill = if (busy || !connection.canEnd || connection.current) null else stringResource(R.string.security_connection_end) to { onEnd(connection) },
            )
        }
    }
}

/** "Synology Photos" for a web connection that names its app, "DSM" for one that does not, the service for others. */
@Composable
private fun connectionService(connection: NasConnection): String = when {
    !connection.web -> connection.type
    connection.description.isNotEmpty() -> connection.description
    else -> stringResource(R.string.security_connection_web)
}

/** "3 now: admin, sara" or "Nobody else". */
@Composable
private fun connectionsLine(connections: List<NasConnection>): String {
    val others = connections.filterNot { it.current }
    if (others.isEmpty()) return stringResource(R.string.security_connections_only_you)
    val accounts = connections.map { it.who }.distinct()
    return pluralStringResource(R.plurals.security_connections_count, connections.size, connections.size, accounts.joinToString(", "))
}

/** "2 h 5 min", "12 min", "under a minute"; days past 48 hours. */
@Composable
private fun durationText(seconds: Long): String {
    val minutes = seconds / 60
    val hours = minutes / 60
    return when {
        hours >= 48 -> pluralStringResource(R.plurals.security_duration_days, (hours / 24).toInt(), (hours / 24).toInt())
        hours > 0 -> stringResource(R.string.security_duration_hours, hours, minutes % 60)
        minutes > 0 -> stringResource(R.string.security_duration_minutes, minutes)
        else -> stringResource(R.string.security_duration_moment)
    }
}

/** DoS protection: a switch for each network interface (free, as every on/off switch). */
@Composable
private fun Dos(state: SecurityUiState, onSet: (adapter: String, on: Boolean) -> Unit) {
    MessageCard(stringResource(R.string.security_dos_body))
    val dos = state.dos.orEmpty()
    GlassCard {
        Column {
            dos.forEachIndexed { index, item ->
                if (index > 0) RowDivider()
                ToggleRow(
                    adapterName(item.adapter),
                    checked = item.on,
                    onCheckedChange = { onSet(item.adapter, it) },
                    busy = DOS_KEY in state.working,
                )
            }
        }
    }
}

/** "10 failed sign-ins within 1 minute lock it out for 30 minutes". */
@Composable
private fun ruleText(rule: LockRule): String = stringResource(
    R.string.security_accounts_rule,
    pluralStringResource(R.plurals.security_accounts_tries, rule.tries, rule.tries),
    pluralStringResource(R.plurals.security_accounts_minutes, rule.minutes, rule.minutes),
    pluralStringResource(R.plurals.security_accounts_minutes, rule.lockMinutes, rule.lockMinutes),
)

@Composable
private fun accountsLine(accounts: AccountProtection, locked: List<LockedClient>?, dot: String): AnnotatedString = buildAnnotatedString {
    if (!accounts.enabled) {
        withStyle(SpanStyle(color = WarningAmber)) { append(stringResource(R.string.security_off)) }
        return@buildAnnotatedString
    }
    append(stringResource(R.string.security_on))
    if (locked != null) {
        append(dot)
        append(if (locked.isEmpty()) stringResource(R.string.security_locked_none_short) else pluralStringResource(R.plurals.security_locked_count, locked.size, locked.size))
    }
}

/** "2-factor: Administrators • Sign-out after 15 min"; amber when DSM asks nobody for 2-factor. */
@Composable
private fun signInLine(signIn: SignInSettings, dot: String): AnnotatedString = buildAnnotatedString {
    signIn.twoFactor?.let { scope ->
        val text = stringResource(R.string.signin_line_two_factor, scopeName(scope))
        if (scope == TwoFactorScope.Nobody) withStyle(SpanStyle(color = WarningAmber)) { append(text) } else append(text)
    }
    signIn.session?.let { rules ->
        if (signIn.twoFactor != null) append(dot)
        append(stringResource(R.string.signin_line_logout, stringResource(R.string.security_duration_minutes, rules.logoutMinutes)))
    }
}

@Composable
private fun dosLine(dos: List<DosProtection>): AnnotatedString = buildAnnotatedString {
    val on = dos.filter { it.on }
    if (on.isEmpty()) {
        withStyle(SpanStyle(color = WarningAmber)) { append(stringResource(R.string.security_off)) }
    } else {
        append(stringResource(R.string.security_dos_on_for, on.map { adapterName(it.adapter) }.joinToString(", ")))
    }
}

/** DSM's names for its interfaces: eth0 is "LAN 1", bond0 "Bond 1", the same with Open vSwitch. */
@Composable
private fun adapterName(adapter: String): String {
    val bare = adapter.removePrefix("ovs_")
    val number = bare.dropWhile { !it.isDigit() }.toIntOrNull()
    return when {
        number != null && bare.startsWith("eth") -> stringResource(R.string.security_dos_lan, number + 1)
        number != null && bare.startsWith("bond") -> stringResource(R.string.security_dos_bond, number + 1)
        adapter == "pppoe" -> "PPPoE"
        else -> adapter
    }
}

@Composable
private fun scanLine(scan: SecurityScan): String = when {
    scan.status == SCANNING -> stringResource(R.string.security_scanning, scan.progress)
    scan.status == STOPPING -> stringResource(R.string.security_stopping)
    scan.status == UPDATING -> stringResource(R.string.security_updating)
    scan.neverRan -> stringResource(R.string.security_never)
    scan.problems == 0 -> stringResource(R.string.security_no_problem)
    else -> pluralStringResource(R.plurals.security_problems, scan.problems, scan.problems)
}

@Composable
private fun scanStatus(scan: SecurityScan): Pair<String, Boolean>? = when {
    scan.running -> null
    scan.neverRan -> stringResource(R.string.security_not_scanned) to false
    else -> healthWord(scan.health) to (scan.health == NasHealth.Healthy)
}

@Composable
private fun categoryLine(category: ScanCategory, running: Boolean, dot: String): AnnotatedString = buildAnnotatedString {
    when {
        running && category.progress < 100 -> append(stringResource(R.string.security_scanning, category.progress))
        category.total == 0 -> append(stringResource(R.string.security_category_empty))
        else -> {
            append(pluralStringResource(R.plurals.security_checks, category.total, category.total))
            append(dot)
            if (category.problems == 0) {
                append(stringResource(R.string.security_category_fine))
            } else {
                withStyle(SpanStyle(color = healthColour(category.health))) {
                    append(pluralStringResource(R.plurals.security_category_problems, category.problems, category.problems))
                }
            }
        }
    }
}

@Composable
private fun autoBlockLine(security: NasSecurity, dot: String): AnnotatedString = buildAnnotatedString {
    val autoBlock = security.autoBlock
    when {
        autoBlock == null -> append(stringResource(R.string.security_unknown))
        !autoBlock.enabled -> withStyle(SpanStyle(color = WarningAmber)) { append(stringResource(R.string.security_off)) }
        else -> {
            append(stringResource(R.string.security_on))
            security.blocked?.let { count ->
                append(dot)
                append(pluralStringResource(R.plurals.security_blocked_count, count, count))
            }
        }
    }
}

@Composable
private fun firewallLine(security: NasSecurity, dot: String): AnnotatedString = buildAnnotatedString {
    when (security.firewall) {
        null -> append(stringResource(R.string.security_unknown))
        false -> withStyle(SpanStyle(color = WarningAmber)) { append(stringResource(R.string.security_off)) }
        true -> {
            append(stringResource(R.string.security_on))
            if (security.firewallProfile.isNotEmpty()) {
                append(dot)
                append(security.firewallProfile)
            }
        }
    }
}

@Composable
private fun categoryName(id: String): String = when (id) {
    "malware" -> stringResource(R.string.security_category_malware)
    "systemCheck" -> stringResource(R.string.security_category_system)
    "userInfo" -> stringResource(R.string.security_category_account)
    "network" -> stringResource(R.string.security_category_network)
    "update" -> stringResource(R.string.security_category_update)
    "securitySetting" -> stringResource(R.string.security_category_settings)
    else -> id.replaceFirstChar { it.uppercase() }
}

@DrawableRes
private fun categoryArt(id: String): Int = when (id) {
    "malware" -> DesignR.drawable.sol_ic_security
    "userInfo" -> DesignR.drawable.sol_ic_user
    "network" -> DesignR.drawable.sol_ic_network
    "update" -> DesignR.drawable.sol_ic_sync
    "securitySetting" -> DesignR.drawable.sol_ic_firewall
    else -> DesignR.drawable.sol_ic_info
}

@Composable
private fun severityWord(severity: ScanSeverity): String = stringResource(
    when (severity) {
        ScanSeverity.Danger -> R.string.security_severity_danger
        ScanSeverity.Risk -> R.string.security_severity_risk
        ScanSeverity.Warning -> R.string.security_severity_warning
        ScanSeverity.OutOfDate -> R.string.security_severity_out_of_date
        ScanSeverity.Info -> R.string.security_severity_info
        ScanSeverity.Safe -> R.string.security_severity_safe
    },
)

@Composable
private fun healthWord(health: NasHealth): String = stringResource(
    when (health) {
        NasHealth.Healthy -> R.string.security_safe
        NasHealth.Warning -> R.string.security_needs_look
        NasHealth.Critical -> R.string.security_at_risk
    },
)

private fun healthColour(health: NasHealth): Color = when (health) {
    NasHealth.Healthy -> HealthyGreen
    NasHealth.Warning -> WarningAmber
    NasHealth.Critical -> CriticalRed
}

private fun dateText(seconds: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(seconds * 1000))
