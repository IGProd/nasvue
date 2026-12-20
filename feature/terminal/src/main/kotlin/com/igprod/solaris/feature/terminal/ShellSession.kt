package com.igprod.solaris.feature.terminal

import android.content.Context
import androidx.annotation.MainThread
import androidx.compose.ui.graphics.Color
import com.igprod.solaris.core.dsm.ShellLogin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.connectbot.sshlib.AuthResult
import org.connectbot.sshlib.ConnectResult
import org.connectbot.sshlib.KeyboardInteractiveCallback
import org.connectbot.sshlib.SshClient
import org.connectbot.sshlib.SshClientConfig
import org.connectbot.sshlib.SshSession
import org.connectbot.sshlib.transport.KtorTcpTransportFactory
import org.connectbot.sshlib.transport.TransportFactory
import org.connectbot.terminal.TerminalDimensions
import org.connectbot.terminal.TerminalEmulator
import org.connectbot.terminal.TerminalEmulatorFactory
import java.net.SocketTimeoutException

/** Where a session is: signing in, open, or over and why. */
sealed interface ShellPhase {
    data object Connecting : ShellPhase
    data object Open : ShellPhase
    data class Ended(val end: ShellEnd) : ShellPhase
}

/** Why a session did not start, or ended. */
sealed interface ShellEnd {
    /** The shell exited (`exit`), or the NAS closed the connection. */
    data object Closed : ShellEnd

    /** The owner did not trust the NAS's key: no password was sent. */
    data object KeyRefused : ShellEnd

    /** DSM refused the account or the password. */
    data object SignInRefused : ShellEnd

    /** Nothing answered at the address and port in time. */
    data class Unreachable(val host: String, val port: Int) : ShellEnd

    data class Failed(val reason: String?) : ShellEnd
}

/** The terminal's colours: always a dark screen, as terminals are, in the night palette of Nasvue. */
internal val TerminalGround = Color(0xFF10131C)
internal val TerminalInk = Color(0xFFE4E6EC)

/**
 * One SSH shell on a NAS, drawn by [emulator]. It runs on its own scope, apart from the screen: the owner
 * can open another screen and come back to it ([Shells]). Keys and pastes the emulator turns into bytes
 * go to the shell in order; the NAS's output goes back to the emulator.
 */
internal class ShellSession(
    private val login: ShellLogin,
    val port: Int,
    private val hostKeys: HostKeys,
) {
    val nasId: String get() = login.nasId
    val nasName: String get() = login.nasName
    val account: String get() = login.account

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val outgoing = Channel<ByteArray>(Channel.UNLIMITED)
    private val sizes = Channel<TerminalDimensions>(Channel.CONFLATED)
    private val phase = MutableStateFlow<ShellPhase>(ShellPhase.Connecting)
    private val question = MutableStateFlow<HostKeyCheck?>(null)
    @Volatile private var answer: CompletableDeferred<Boolean>? = null
    private var shown = 0
    private var discarded = false

    val state: StateFlow<ShellPhase> = phase.asStateFlow()

    /** The NAS's key the owner is asked about, while the connection waits for the answer. */
    val hostKeyQuestion: StateFlow<HostKeyCheck?> = question.asStateFlow()

    val emulator: TerminalEmulator = TerminalEmulatorFactory.create(
        defaultForeground = TerminalInk,
        defaultBackground = TerminalGround,
        onKeyboardInput = { bytes -> outgoing.trySend(bytes) },
        onResize = { size -> sizes.trySend(size) },
    )

    fun start() {
        Ed25519Signatures.install()
        scope.launch {
            val place = HostKeys.place(login.nasId, login.host, port)
            val verifier = AskingVerifier(hostKeys.known(place), ask = ::ask, keep = { key -> hostKeys.trust(place, key) })
            val ssh = SshClient(
                SshClientConfig {
                    host = login.host
                    port = this@ShellSession.port
                    hostKeyVerifier = verifier
                    transportFactory = TransportFactory {
                        withTimeoutOrNull(CONNECT_TIMEOUT_MS) { KtorTcpTransportFactory(login.host, this@ShellSession.port).create() }
                            ?: throw SocketTimeoutException("No answer on port ${this@ShellSession.port}")
                    }
                    // The key exchange waits for the owner's answer about a new key.
                    handshakeTimeoutMs = HANDSHAKE_TIMEOUT_MS
                    keepAliveIntervalMs = KEEP_ALIVE_MS
                },
            )
            val end = try {
                run(ssh)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ShellEnd.Failed(e.message)
            } finally {
                withContext(NonCancellable) { runCatching { ssh.disconnect() } }
            }
            phase.value = ShellPhase.Ended(end)
        }
    }

    /** Types [text] in the shell as it is, for the ready commands; Enter runs it. */
    fun send(text: String) {
        outgoing.trySend(text.toByteArray())
    }

    fun answerHostKey(trust: Boolean) {
        answer?.complete(trust)
    }

    /** The screen shows [emulator]; the emulator stays until the last screen lets it go ([detach]). */
    @MainThread
    fun attach() {
        shown++
    }

    @MainThread
    fun detach() {
        shown--
        if (discarded && shown == 0) emulator.close()
    }

    /** Ends the session for good: the connection closes, and the emulator once no screen shows it. */
    @MainThread
    fun discard() {
        if (discarded) return
        discarded = true
        answer?.complete(false)
        scope.cancel()
        phase.value = ShellPhase.Ended(ShellEnd.Closed)
        if (shown == 0) emulator.close()
    }

    private suspend fun ask(check: HostKeyCheck): Boolean {
        val reply = CompletableDeferred<Boolean>()
        answer = reply
        question.value = check
        return try {
            reply.await()
        } finally {
            question.value = null
            answer = null
        }
    }

    private suspend fun run(ssh: SshClient): ShellEnd {
        when (val connected = ssh.connect()) {
            ConnectResult.Success -> Unit
            is ConnectResult.HostKeyRejected -> return ShellEnd.KeyRefused
            is ConnectResult.TransportError -> return ShellEnd.Unreachable(login.host, port)
            is ConnectResult.AlgorithmMismatch -> return ShellEnd.Failed(connected.message)
            is ConnectResult.ProtocolError -> return ShellEnd.Failed(connected.message)
        }
        when (val signedIn = signIn(ssh)) {
            AuthResult.Success -> Unit
            is AuthResult.Failure -> return ShellEnd.SignInRefused
            is AuthResult.Error -> return ShellEnd.Failed(signedIn.message)
        }
        val shell = ssh.openSession() ?: return ShellEnd.Failed("DSM opened no session")
        try {
            val size = emulator.dimensions
            if (!shell.requestPty(TERMINAL_TYPE, size.columns, size.rows, size.widthPixels, size.heightPixels)) {
                return ShellEnd.Failed("DSM refused a terminal")
            }
            if (!shell.requestShell()) return ShellEnd.Failed("DSM refused a shell")
            phase.value = ShellPhase.Open
            pump(shell)
        } finally {
            shell.close()
        }
        return ShellEnd.Closed
    }

    /** Copies keys to the shell and its output to the screen until the shell ends. */
    private suspend fun pump(shell: SshSession) = coroutineScope {
        val keys = launch { for (bytes in outgoing) shell.write(bytes) }
        val resizes = launch {
            for (size in sizes) shell.resizeTerminal(size.columns, size.rows, size.widthPixels, size.heightPixels)
        }
        val errors = launch { for (chunk in shell.stderr) emulator.writeInput(chunk) }
        for (chunk in shell.stdout) emulator.writeInput(chunk)
        keys.cancel()
        resizes.cancel()
        errors.cancel()
    }

    /** The saved DSM password; DSM answers keyboard-interactive with the same password prompt when it asks that way. */
    private suspend fun signIn(ssh: SshClient): AuthResult {
        val first = ssh.authenticatePassword(login.account, login.password)
        if (first !is AuthResult.Failure || KEYBOARD_INTERACTIVE !in first.allowedMethods) return first
        return ssh.authenticateKeyboardInteractive(
            login.account,
            object : KeyboardInteractiveCallback {
                override suspend fun onInfoRequest(
                    name: String,
                    instruction: String,
                    prompts: List<KeyboardInteractiveCallback.Prompt>,
                    respond: suspend (responses: List<String>) -> Unit,
                ) {
                    respond(prompts.map { prompt -> if (prompt.echo) "" else login.password })
                }
            },
        )
    }

    private companion object {
        const val TERMINAL_TYPE = "xterm-256color"
        const val KEYBOARD_INTERACTIVE = "keyboard-interactive"
        const val CONNECT_TIMEOUT_MS = 15_000L
        const val HANDSHAKE_TIMEOUT_MS = 180_000L
        const val KEEP_ALIVE_MS = 30_000L
    }
}

/**
 * The terminal session of this run of the app. It outlives the Terminal screen, so the owner can look at
 * another screen and come back to the same shell; Disconnect, a new session or the end of the app ends it.
 */
internal object Shells {
    private val current = MutableStateFlow<ShellSession?>(null)

    val session: StateFlow<ShellSession?> = current.asStateFlow()

    @MainThread
    fun open(context: Context, login: ShellLogin, port: Int): ShellSession {
        current.value?.discard()
        return ShellSession(login, port, HostKeys(context)).also { session ->
            current.value = session
            session.start()
        }
    }

    @MainThread
    fun close() {
        current.value?.discard()
        current.value = null
    }
}
