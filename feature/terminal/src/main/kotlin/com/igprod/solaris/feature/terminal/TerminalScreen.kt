package com.igprod.solaris.feature.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.igprod.solaris.core.designsystem.component.ActionSheet
import com.igprod.solaris.core.designsystem.component.ArtIcon
import com.igprod.solaris.core.designsystem.component.ConfirmDialog
import com.igprod.solaris.core.designsystem.component.GlassCard
import com.igprod.solaris.core.designsystem.component.GradientButton
import com.igprod.solaris.core.designsystem.component.LoadingRows
import com.igprod.solaris.core.designsystem.component.MessageCard
import com.igprod.solaris.core.designsystem.component.ScreenMargin
import com.igprod.solaris.core.designsystem.component.SectionLabel
import com.igprod.solaris.core.designsystem.component.SheetAction
import com.igprod.solaris.core.designsystem.component.SolarisPage
import com.igprod.solaris.core.designsystem.component.SolarisTopBar
import com.igprod.solaris.core.designsystem.component.ToggleRow
import com.igprod.solaris.core.designsystem.component.failureText
import com.igprod.solaris.core.designsystem.component.innerPage
import com.igprod.solaris.core.designsystem.theme.SolarisColors
import com.igprod.solaris.core.designsystem.theme.SolarisType
import com.igprod.solaris.core.designsystem.theme.frost
import com.igprod.solaris.core.dsm.NasRepository
import com.igprod.solaris.core.pro.rememberProGate
import kotlinx.coroutines.launch
import org.connectbot.terminal.ModifierManager
import org.connectbot.terminal.Terminal
import org.connectbot.terminal.VTermKey
import com.igprod.solaris.core.designsystem.R as DesignR

/** As [SolarisPage]: the top bar starts this far under the status bar. */
private val TopBarTop = 15.5.dp
private val TerminalShape = RoundedCornerShape(18.dp)
private val KeyShape = RoundedCornerShape(12.dp)

// libvterm's modifier bits (vterm_keycodes.h), as termlib's keyboard sends them.
private const val MODIFIER_ALT = 2
private const val MODIFIER_CTRL = 4

/**
 * Terminal (Nasvue Pro): DSM's SSH service, then a shell on the NAS in use with its saved account. The
 * shell lives in [Shells], so Back leaves it running; Disconnect ends it.
 */
@Composable
fun TerminalRoute(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TerminalViewModel = LocalContext.current.let { context ->
        viewModel(factory = TerminalViewModel.factory(context, NasRepository.get(context)))
    },
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val saved by NasRepository.get(context).saved.collectAsStateWithLifecycle()
    val shell by Shells.session.collectAsStateWithLifecycle()
    // A shell of another saved NAS stays apart; connecting here ends it.
    val session = shell?.takeIf { it.nasId == saved?.id }
    val phase = session?.state?.collectAsStateWithLifecycle()?.value
    if (session != null && phase != null && phase !is ShellPhase.Ended) {
        ShellScreen(session, phase, contentPadding, onBack, onDisconnect = viewModel::disconnect, modifier)
        HostKeyDialog(session)
    } else {
        SetupScreen(
            state,
            nasName = saved?.name.orEmpty(),
            account = saved?.account.orEmpty(),
            end = (phase as? ShellPhase.Ended)?.end,
            contentPadding = contentPadding,
            onBack = onBack,
            viewModel = viewModel,
            modifier = modifier,
        )
    }
}

@Composable
private fun SetupScreen(
    state: TerminalUiState,
    nasName: String,
    account: String,
    end: ShellEnd?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    viewModel: TerminalViewModel,
    modifier: Modifier = Modifier,
) {
    val proGate = rememberProGate()
    var askOn by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.watch() }
    }
    SolarisPage(stringResource(R.string.terminal_title), onBack, modifier, contentPadding) {
        Spacer(Modifier.height(18.dp))
        GlassCard {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtIcon(DesignR.drawable.sol_ic_terminal, 54.dp, height = 49.dp)
                Spacer(Modifier.width(14.dp))
                Text(stringResource(R.string.terminal_intro, nasName, account), style = SolarisType.NoticeBody, color = SolarisColors.InkSecondary)
            }
        }
        SectionLabel(stringResource(R.string.terminal_section_ssh))
        val service = state.service
        when {
            service == null && state.serviceFailure != null -> MessageCard(
                failureText(state.serviceFailure),
                action = stringResource(DesignR.string.action_retry),
                onAction = viewModel::load,
            )
            service == null -> LoadingRows(stringResource(R.string.terminal_ssh_loading))
            else -> GlassCard {
                ToggleRow(
                    stringResource(R.string.terminal_ssh),
                    checked = service.enabled,
                    // SSH is a DSM setting and its one place in the app: free, as it was in Settings.
                    // The shell itself (Connect) is Nasvue Pro.
                    onCheckedChange = { wanted -> if (wanted) askOn = true else viewModel.setSsh(false) },
                    body = if (service.enabled) stringResource(R.string.terminal_ssh_on, service.port) else stringResource(R.string.terminal_ssh_off),
                    busy = state.switching,
                )
            }
        }
        state.switchFailure?.let { Warning(stringResource(R.string.terminal_ssh_failed) + " " + failureText(it)) }
        state.loginFailure?.let { Warning(failureText(it)) }
        if (state.demoShell) Warning(stringResource(R.string.terminal_demo))
        end?.let { Warning(endText(it, nasName, account)) }
        if (service?.enabled == true) {
            Spacer(Modifier.height(22.dp))
            GradientButton(
                stringResource(if (end != null) R.string.terminal_connect_again else R.string.terminal_connect),
                onClick = { proGate(viewModel::connect) },
                modifier = Modifier.padding(horizontal = ScreenMargin),
            )
        }
        Spacer(Modifier.height(120.dp))
    }
    if (askOn) {
        ConfirmDialog(
            title = stringResource(R.string.terminal_ssh_on_title),
            body = stringResource(R.string.terminal_ssh_on_body),
            confirm = stringResource(R.string.terminal_ssh_turn_on),
            dismiss = stringResource(DesignR.string.action_cancel),
            onConfirm = {
                askOn = false
                viewModel.setSsh(true)
            },
            onDismiss = { askOn = false },
        )
    }
}

@Composable
private fun Warning(text: String) {
    Text(
        text,
        style = SolarisType.ReadingLabel,
        color = SolarisColors.BadgeRed,
        modifier = Modifier.padding(horizontal = ScreenMargin + 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun endText(end: ShellEnd, nasName: String, account: String): String = when (end) {
    ShellEnd.Closed -> stringResource(R.string.terminal_end_closed)
    ShellEnd.KeyRefused -> stringResource(R.string.terminal_end_key)
    ShellEnd.SignInRefused -> stringResource(R.string.terminal_end_refused, account)
    is ShellEnd.Unreachable -> stringResource(R.string.terminal_end_unreachable, nasName, end.port)
    is ShellEnd.Failed -> stringResource(R.string.terminal_end_failed, end.reason ?: stringResource(R.string.terminal_end_unknown))
}

@Composable
private fun ShellScreen(
    session: ShellSession,
    phase: ShellPhase,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(session) {
        session.attach()
        onDispose { session.detach() }
    }
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val keys = remember(session) { StickyKeys() }
    var menuOpen by remember { mutableStateOf(false) }
    val open = phase == ShellPhase.Open
    val paste: () -> Unit = {
        scope.launch {
            val clip = clipboard.getClipEntry()?.clipData
            val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
            if (!text.isNullOrEmpty()) session.emulator.pasteText(text)
        }
    }
    val bottom = contentPadding.calculateBottomPadding()
    Box(modifier.fillMaxSize().innerPage()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = bottom)
                .consumeWindowInsets(PaddingValues(bottom = bottom))
                .imePadding(),
        ) {
            Spacer(Modifier.height(TopBarTop))
            SolarisTopBar(session.nasName, onBack, onMenu = { menuOpen = true })
            Text(
                if (open) stringResource(R.string.terminal_connected, session.account, session.nasName)
                else stringResource(R.string.terminal_connecting, session.nasName),
                style = SolarisType.RowMeta,
                color = SolarisColors.InkMuted,
                maxLines = 1,
                modifier = Modifier.padding(start = ScreenMargin + 6.dp, end = ScreenMargin, bottom = 8.dp),
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = ScreenMargin)
                    .clip(TerminalShape)
                    .background(TerminalGround)
                    .border(1.dp, frost(0.35f), TerminalShape),
            ) {
                Terminal(
                    terminalEmulator = session.emulator,
                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 8.dp),
                    initialFontSize = 12.sp,
                    backgroundColor = TerminalGround,
                    foregroundColor = TerminalInk,
                    keyboardEnabled = open,
                    modifierManager = keys,
                    onPasteRequest = paste,
                )
                if (!open) {
                    Text(
                        stringResource(R.string.terminal_connecting, session.nasName),
                        style = SolarisType.RowBody,
                        color = TerminalInk.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                }
            }
            KeyRow(session, keys, enabled = open)
            Spacer(Modifier.height(8.dp))
        }
    }
    if (menuOpen) {
        ActionSheet(
            title = stringResource(R.string.terminal_menu),
            actions = listOf(
                SheetAction(stringResource(R.string.terminal_paste), onClick = paste),
                SheetAction(stringResource(R.string.terminal_disconnect), danger = true, onClick = onDisconnect),
            ),
            onDismiss = { menuOpen = false },
        )
    }
}

/** Esc, Tab, Ctrl, Alt, arrows and the signs a phone keyboard hides, above the keyboard. */
@Composable
private fun KeyRow(session: ShellSession, keys: StickyKeys, enabled: Boolean) {
    val emulator = session.emulator
    fun key(code: Int) {
        emulator.dispatchKey(keys.mask(), code)
        keys.clearTransients()
    }
    fun sign(char: Char) {
        emulator.dispatchCharacter(keys.mask(), char.code)
        keys.clearTransients()
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = ScreenMargin, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        KeyCap("Esc", enabled = enabled, onClick = { key(VTermKey.ESCAPE) })
        KeyCap("Tab", enabled = enabled, onClick = { key(VTermKey.TAB) })
        KeyCap("Ctrl", enabled = enabled, active = keys.ctrl, onClick = { keys.ctrl = !keys.ctrl })
        KeyCap("Alt", enabled = enabled, active = keys.alt, onClick = { keys.alt = !keys.alt })
        KeyCap("←", enabled = enabled, description = stringResource(R.string.terminal_key_left), onClick = { key(VTermKey.LEFT) })
        KeyCap("↓", enabled = enabled, description = stringResource(R.string.terminal_key_down), onClick = { key(VTermKey.DOWN) })
        KeyCap("↑", enabled = enabled, description = stringResource(R.string.terminal_key_up), onClick = { key(VTermKey.UP) })
        KeyCap("→", enabled = enabled, description = stringResource(R.string.terminal_key_right), onClick = { key(VTermKey.RIGHT) })
        listOf('|', '/', '~', '-').forEach { char -> KeyCap(char.toString(), enabled = enabled, onClick = { sign(char) }) }
        KeyCap("Home", enabled = enabled, onClick = { key(VTermKey.HOME) })
        KeyCap("End", enabled = enabled, onClick = { key(VTermKey.END) })
        KeyCap("PgUp", enabled = enabled, onClick = { key(VTermKey.PAGEUP) })
        KeyCap("PgDn", enabled = enabled, onClick = { key(VTermKey.PAGEDOWN) })
    }
}

@Composable
private fun KeyCap(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    active: Boolean = false,
    description: String? = null,
) {
    Box(
        Modifier
            .height(40.dp)
            .widthIn(min = 44.dp)
            .clip(KeyShape)
            .background(if (active) SolarisColors.Orange else SolarisColors.ChipFill)
            .border(1.dp, frost(0.6f), KeyShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = SolarisType.Chip,
            color = when {
                active -> Color.White
                enabled -> SolarisColors.Ink
                else -> SolarisColors.InkFaint
            },
            maxLines = 1,
        )
    }
}

@Composable
private fun HostKeyDialog(session: ShellSession) {
    val asked by session.hostKeyQuestion.collectAsStateWithLifecycle()
    val check = asked ?: return
    ConfirmDialog(
        title = stringResource(if (check.changed) R.string.terminal_key_changed_title else R.string.terminal_key_new_title),
        body = stringResource(
            if (check.changed) R.string.terminal_key_changed_body else R.string.terminal_key_new_body,
            session.nasName,
            check.type,
            check.fingerprint,
        ),
        confirm = stringResource(if (check.changed) R.string.terminal_key_trust_new else R.string.terminal_key_trust),
        dismiss = stringResource(DesignR.string.action_cancel),
        onConfirm = { session.answerHostKey(true) },
        onDismiss = { session.answerHostKey(false) },
        danger = check.changed,
    )
}

/** Ctrl and Alt of the key row: a tap holds one for the next key, typed or tapped, as phones have neither. */
internal class StickyKeys : ModifierManager {
    var ctrl by mutableStateOf(false)
    var alt by mutableStateOf(false)

    override fun isCtrlActive(): Boolean = ctrl

    override fun isAltActive(): Boolean = alt

    override fun isShiftActive(): Boolean = false

    override fun clearTransients() {
        ctrl = false
        alt = false
    }

    fun mask(): Int = (if (alt) MODIFIER_ALT else 0) or (if (ctrl) MODIFIER_CTRL else 0)
}
